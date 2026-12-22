package io.foldreader;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.function.IntConsumer;
import static java.nio.charset.StandardCharsets.UTF_8;

final class Releases {
    private static final String BASE = "https://github.com/zklall/foldreader/releases/";
    private static final String TAG = BASE + "tag/v";
    private static final long LIMIT = 100L * 1024 * 1024;

    static final class Asset {
        final String version, digest;

        Asset(String version, String checksum) throws IOException {
            this.version = version;
            String line = checksum.trim();
            if (line.length() < 64 || !line.substring(64).equals("  " + filename(version))
                    || !line.substring(0, 64).matches("[0-9a-f]{64}"))
                throw new IOException("安装包校验信息异常");
            digest = line.substring(0, 64);
        }
    }

    static boolean newer(String next, String current) throws IOException {
        String format = "[0-9]{1,8}(?:\\.[0-9]{1,8}){2,3}";
        if (!next.matches(format) || !current.matches(format)) throw new IOException("无法识别版本号");
        String[] a = next.split("\\."), b = current.split("\\.");
        // A three-part release has revision zero.
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int candidate = i < a.length ? Integer.parseInt(a[i]) : 0;
            int installed = i < b.length ? Integer.parseInt(b[i]) : 0;
            if (candidate != installed) return candidate > installed;
        }
        return false;
    }

    static String upgradeVersion(String location, String current) throws IOException {
        if (location == null || !location.startsWith(TAG)) throw new IOException("无法识别更新地址");
        String version = location.substring(TAG.length());
        return newer(version, current) ? version : null;
    }

    private static String filename(String version) { return "FoldReader-" + version + ".apk"; }

    private static String apkUrl(String version) {
        return BASE + "download/v" + version + "/" + filename(version);
    }

    static boolean trusted(URL url) {
        String host = url.getHost().toLowerCase(Locale.ROOT);
        return "https".equals(url.getProtocol()) && url.getUserInfo() == null
                && (url.getPort() == -1 || url.getPort() == 443)
                && (host.equals("github.com") || host.equals("release-assets.githubusercontent.com")
                || host.equals("objects.githubusercontent.com"));
    }

    static final class RateLimited extends IOException {
        final long retryAt;

        RateLimited(String retryAfter, long now) {
            super("GitHub 暂时限流");
            retryAt = retryTime(retryAfter, now);
        }

        private static long retryTime(String header, long now) {
            if (header != null) {
                if (header.matches("[0-9]{1,9}")) return now + Math.max(1, Long.parseLong(header)) * 1000;
                try {
                    long date = ZonedDateTime.parse(header, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli();
                    if (date > now) return date;
                } catch (DateTimeParseException ignored) { }
            }
            return now + 60000;
        }
    }

    static void checkStatus(int status, String retryAfter) throws IOException {
        if (status == 200 || status == 301 || status == 302 || status == 303 || status == 307 || status == 308) return;
        if (status == 429 || (status == 403 && retryAfter != null))
            throw new RateLimited(retryAfter, System.currentTimeMillis());
        if (status == 404) throw new IOException("暂时无法获取更新文件");
        throw new IOException("获取更新失败（" + status + "）");
    }

    private static HttpURLConnection open(String path, boolean head) throws IOException {
        URL url = new URL(path);
        for (int hop = 0; hop <= 4 && trusted(url); hop++) {
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setRequestMethod(head ? "HEAD" : "GET");
            c.setRequestProperty("User-Agent", "FoldReader-Android");
            c.setRequestProperty("Accept-Encoding", "identity");
            try {
                int status = c.getResponseCode();
                checkStatus(status, c.getHeaderField("Retry-After"));
                if (status == 200 || head) return c;
                String location = c.getHeaderField("Location");
                if (location == null) throw new IOException("下载地址异常");
                url = new URL(url, location);
            } catch (IOException | RuntimeException e) {
                c.disconnect();
                throw e;
            }
            c.disconnect();
        }
        throw new IOException("下载地址异常");
    }

    static Asset latest(String current) throws IOException {
        // GitHub redirects /latest to the stable tag. Do not fetch the HTML or use the REST quota.
        HttpURLConnection link = open(BASE + "latest", true);
        String version;
        try {
            version = upgradeVersion(link.getHeaderField("Location"), current);
        } finally { link.disconnect(); }
        if (version == null) return null;

        HttpURLConnection c = open(apkUrl(version) + ".sha256", false);
        try (InputStream in = c.getInputStream(); ByteArrayOutputStream data = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[512];
            for (int n; (n = in.read(buffer)) != -1;) {
                if (data.size() + n > buffer.length) throw new IOException("校验信息过大");
                data.write(buffer, 0, n);
            }
            return new Asset(version, new String(data.toByteArray(), UTF_8));
        } finally { c.disconnect(); }
    }

    static long download(Asset asset, File target, IntConsumer progress) throws Exception {
        HttpURLConnection c = open(apkUrl(asset.version), false);
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(target)) {
            return copyVerified(in, out, asset, c.getContentLengthLong(), progress);
        } finally { c.disconnect(); }
    }

    static long copyVerified(InputStream in, OutputStream out, Asset asset, long size, IntConsumer progress) throws Exception {
        if (size == 0 || size > LIMIT) throw new IOException("安装包大小异常");
        MessageDigest hash = MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[32768];
        long total = 0;
        int percent = 0;
        for (int n; (n = in.read(buffer)) != -1;) {
            total += n;
            if (total > LIMIT || (size > 0 && total > size)) throw new IOException("安装包大小异常");
            hash.update(buffer, 0, n);
            out.write(buffer, 0, n);
            int p = size > 0 ? (int) (total * 100 / size) : 0;
            if (p > percent) progress.accept(percent = p);
        }
        StringBuilder digest = new StringBuilder();
        for (byte b : hash.digest()) digest.append(String.format(Locale.ROOT, "%02x", b & 255));
        if (total == 0 || (size > 0 && total != size) || !asset.digest.contentEquals(digest))
            throw new IOException("安装包校验失败");
        if (percent < 100) progress.accept(100);
        return total;
    }
}
