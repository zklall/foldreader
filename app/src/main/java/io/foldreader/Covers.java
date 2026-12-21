package io.foldreader;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.SystemClock;

import java.io.*;
import java.net.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;

final class Covers {
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    private static final String REMOTE = "source-cover.jpg";
    private static final String LOCAL = "epub-cover.jpg";
    private static final String ABSENT = "no-epub-cover-v1";

    // A changed source cover gets a fresh WebView URL. Never expose remote URLs to the shelf.
    static String version(File dir, boolean epub) {
        File remote = new File(dir, REMOTE);
        if (remote.length() > 0) return "z" + remote.lastModified();
        return epub && !new File(dir, ABSENT).exists() ? "epub" : "";
    }

    // Executed only by the reader's local resource handler, including for older EPUB imports.
    static synchronized InputStream open(File dir) throws IOException {
        File remote = new File(dir, REMOTE);
        if (remote.length() > 0) return new FileInputStream(remote);
        File local = new File(dir, LOCAL);
        File absent = new File(dir, ABSENT);
        if (local.length() == 0 && !absent.exists()) {
            boolean found = Books.findCover(dir, bytes -> store(local,bytes));
            if (!found) absent.createNewFile();
        }
        return new FileInputStream(local);
    }

    // Fetch only after the book is safely imported. A missing image never fails a download.
    static void download(File dir, List<String> candidates, String agent) {
        long deadline = SystemClock.elapsedRealtime() + 5500;
        for (String url : candidates) {
            if (SystemClock.elapsedRealtime() >= deadline) return;
            try {
                byte[] image = fetch(url,agent,deadline);
                if (image != null && store(new File(dir,REMOTE),image)) return;
            } catch (IOException | RuntimeException ignored) {
                // Try the next image, leaving any previous valid cover in place.
            }
        }
    }

    private static final class PreviewCache {
        static final android.util.LruCache<String,byte[]> images =
                new android.util.LruCache<String,byte[]>(4 * 1024 * 1024) {
                    @Override protected int sizeOf(String url, byte[] bytes) { return bytes.length; }
                };
    }

    static InputStream preview(String url, File cache) throws IOException {
        byte[] bytes = PreviewCache.images.get(url);
        if (bytes == null) {
            byte[] raw = fetch(url,SourceApi.AGENT,SystemClock.elapsedRealtime()+5500);
            if (raw == null) throw new FileNotFoundException();
            File tmp = File.createTempFile("preview-", ".jpg", cache);
            try {
                if (!store(tmp,raw,480)) throw new FileNotFoundException();
                bytes = Files.readAllBytes(tmp.toPath());
                PreviewCache.images.put(url,bytes);
            } finally { tmp.delete(); }
        }
        return new ByteArrayInputStream(bytes);
    }

    private static boolean publicImage(String url) throws IOException {
        if (url.length() > 2048 || !SourceActivity.secure(url)) return false;
        URI uri = URI.create(url);
        if (uri.getPort()!=-1 && uri.getPort()!=443) return false;
        String path = uri.getPath().toLowerCase(Locale.ROOT);
        if (path.matches(".*/(dl|download|logout|login)(/.*)?")) return false;
        for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
            if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                    || address.isSiteLocalAddress() || address.isMulticastAddress()
                    || (address instanceof Inet6Address && (address.getAddress()[0] & 0xfe) == 0xfc))
                return false;
        }
        return true;
    }

    private static byte[] fetch(String url, String agent, long deadline) throws IOException {
        for (int hop=0; hop<3 && publicImage(url); hop++) {
            long left = deadline - SystemClock.elapsedRealtime();
            if (left <= 0) return null;
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            try {
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout((int)Math.min(left,2200));
                conn.setReadTimeout((int)Math.min(left,2600));
                conn.setUseCaches(false);
                // CDN metadata is untrusted. Do not forward account cookies or the book page URL.
                conn.setRequestProperty("User-Agent",agent);
                conn.setRequestProperty("Accept","image/jpeg,image/png,image/webp,image/gif");
                int status = conn.getResponseCode();
                if (status>=300 && status<400) {
                    String target = conn.getHeaderField("Location");
                    if (target==null) return null;
                    url = new URL(conn.getURL(),target).toString();
                    continue;
                }
                if (status!=200 || conn.getContentLengthLong()>MAX_BYTES) return null;
                String type = conn.getContentType();
                if (type!=null && type.toLowerCase(Locale.ROOT).startsWith("text/")) return null;
                try (InputStream input = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[16384];
                    for (int n;(n=input.read(buf))!=-1;) {
                        if (out.size()+n>MAX_BYTES || SystemClock.elapsedRealtime()>=deadline) return null;
                        out.write(buf,0,n);
                    }
                    return out.toByteArray();
                }
            } finally { conn.disconnect(); }
        }
        return null;
    }

    // Downsample before decoding and discard metadata. Only normalized pixels reach the WebView.
    private static boolean store(File target, byte[] bytes) throws IOException {
        return store(target,bytes,1200);
    }

    private static boolean store(File target, byte[] bytes, int maxSide) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
        int w = options.outWidth, h = options.outHeight;
        if (w<48 || h<64 || w>h*2L || h>w*4L || (long)w*h>100_000_000L) return false;
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (Math.max(w,h)/options.inSampleSize>maxSide) options.inSampleSize *= 2;
        Bitmap image = BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
        if (image == null) return false;
        File temp = null;
        Bitmap opaque = image;
        try {
            if (image.hasAlpha()) {
                opaque = Bitmap.createBitmap(image.getWidth(),image.getHeight(),Bitmap.Config.ARGB_8888);
                opaque.eraseColor(Color.WHITE);
                new Canvas(opaque).drawBitmap(image,0,0,null);
            }
            temp = File.createTempFile("cover-", ".part",target.getParentFile());
            try (FileOutputStream out = new FileOutputStream(temp)) {
                if (!opaque.compress(Bitmap.CompressFormat.JPEG,92,out)) return false;
            }
            Files.move(temp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE);
            return true;
        } finally {
            if (temp!=null) temp.delete();
            if (opaque!=image) opaque.recycle();
            image.recycle();
        }
    }
}
