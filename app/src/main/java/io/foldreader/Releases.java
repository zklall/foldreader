package io.foldreader;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.function.IntConsumer;
import static java.nio.charset.StandardCharsets.UTF_8;

final class Releases {
    static final String REPO = "zklall/foldreader";
    private static final String API = "https://api.github.com/repos/" + REPO + "/releases/";
    private static final long LIMIT = 100L * 1024 * 1024;

    static final class Asset {
        final String version;
        final long id, size;
        final String digest;

        Asset(String version, JSONObject file) throws Exception {
            this.version = version;
            id = file.getLong("id");
            size = file.getLong("size");
            digest = file.optString("digest");
            if (id <= 0 || size <= 0 || size > LIMIT || !digest.matches("sha256:[0-9a-f]{64}"))
                throw new IOException("安装包信息不完整");
        }
    }

    static boolean newer(String next, String current) throws IOException {
        String format = "[0-9]{1,8}\\.[0-9]{1,8}\\.[0-9]{1,8}";
        if (!next.matches(format) || !current.matches(format)) throw new IOException("无法识别版本号");
        String[] a = next.split("\\."), b = current.split("\\.");
        for (int i = 0; i < 3; i++) {
            int diff = Integer.parseInt(a[i]) - Integer.parseInt(b[i]);
            if (diff != 0) return diff > 0;
        }
        return false;
    }

    static Asset parse(JSONObject release, String current) throws Exception {
        if (release.getBoolean("draft") || release.getBoolean("prerelease")) return null;
        String version = release.getString("tag_name").replaceFirst("^v", "");
        if (!newer(version, current)) return null;
        JSONArray files = release.getJSONArray("assets");
        for (int i = 0; i < files.length(); i++) {
            JSONObject file = files.getJSONObject(i);
            if (("FoldReader-" + version + ".apk").equals(file.optString("name"))
                    && "uploaded".equals(file.optString("state"))) return new Asset(version, file);
        }
        throw new IOException("新版 APK 暂未上传");
    }

    static boolean trusted(URL url) {
        String host = url.getHost().toLowerCase(Locale.ROOT);
        return "https".equals(url.getProtocol()) && url.getUserInfo() == null
                && (url.getPort() == -1 || url.getPort() == 443)
                && (host.equals("api.github.com") || host.equals("github.com")
                || host.equals("release-assets.githubusercontent.com")
                || host.equals("objects.githubusercontent.com"));
    }

    private static HttpURLConnection open(String path, String token, boolean binary) throws Exception {
        URL url = new URL(API + path);
        for (int hop = 0; hop <= 4 && trusted(url); hop++) {
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent", "FoldReader-Android");
            c.setRequestProperty("Accept", binary ? "application/octet-stream" : "application/vnd.github+json");
            if (hop == 0) c.setRequestProperty("Authorization", "Bearer " + token);
            try {
                int status = c.getResponseCode();
                if (status == 200) return c;
                if (status == 429 || "0".equals(c.getHeaderField("X-RateLimit-Remaining")))
                    throw new IOException("请求过多，请稍后再试");
                if (status == 401 || status == 403 || status == 404)
                    throw new IOException("无法访问发布页，请检查 GitHub 授权");
                if (status != 301 && status != 302 && status != 303 && status != 307 && status != 308)
                    throw new IOException("获取更新失败（" + status + "）");
                url = new URL(url, c.getHeaderField("Location"));
            } catch (Exception e) {
                c.disconnect();
                throw e;
            }
            c.disconnect();
        }
        throw new IOException("下载地址异常");
    }

    static Asset latest(String token, String current) throws Exception {
        HttpURLConnection c = open("latest", token, false);
        try (InputStream in = c.getInputStream(); ByteArrayOutputStream data = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) != -1;) {
                if (data.size() + n > 1024 * 1024) throw new IOException("版本信息过大");
                data.write(buffer, 0, n);
            }
            return parse(new JSONObject(new String(data.toByteArray(), UTF_8)), current);
        } finally { c.disconnect(); }
    }

    static void download(String token, Asset asset, File target, IntConsumer progress) throws Exception {
        HttpURLConnection c = open("assets/" + asset.id, token, true);
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(target)) {
            copyVerified(in, out, asset, progress);
        } finally { c.disconnect(); }
    }

    static void copyVerified(InputStream in, OutputStream out, Asset asset, IntConsumer progress) throws Exception {
        MessageDigest hash = MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[32768];
        long total = 0;
        int percent = 0;
        for (int n; (n = in.read(buffer)) != -1;) {
            total += n;
            if (total > asset.size) throw new IOException("安装包大小异常");
            hash.update(buffer, 0, n);
            out.write(buffer, 0, n);
            int p = (int) (total * 100 / asset.size);
            if (p > percent) progress.accept(percent = p);
        }
        StringBuilder digest = new StringBuilder("sha256:");
        for (byte b : hash.digest()) digest.append(String.format(Locale.ROOT, "%02x", b & 255));
        if (total != asset.size || !asset.digest.contentEquals(digest))
            throw new IOException("安装包校验失败");
    }
}
