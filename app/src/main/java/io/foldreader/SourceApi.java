package io.foldreader;

import org.json.*;
import org.jsoup.Connection;
import org.jsoup.Jsoup;

import java.io.*;
import java.net.*;
import java.util.*;

/** Direct Android client. Neither browser navigation nor a remote list can add credential recipients. */
final class SourceApi {
    static final String AGENT = "FoldReader-Android";
    static final List<String> HOSTS = Collections.unmodifiableList(Arrays.asList(
            "z-library.gy", "z-library.qa", "z-lib.gd"));
    static final class Rejected extends IOException {
        Rejected(String message) { super(message); }
    }
    static final class Unavailable extends IOException {
        Unavailable() { super("无法连接登录服务"); }
    }
    static final class Session {
        final String host, id, key;
        Session(String host, String id, String key) throws IOException {
            if (!HOSTS.contains(host) || !id.matches("[1-9][0-9]{0,19}") ||
                    !key.matches("[A-Za-z0-9._~+=/-]{8,512}")) throw new IOException("登录凭据无效");
            this.host = host;
            this.id = id;
            this.key = key;
        }
        String cookies() { return "remix_userid=" + id + "; remix_userkey=" + key; }
    }

    interface Transport {
        JSONObject call(String host, String path, Map<String,String> form, Session session) throws Exception;
    }
    private final Transport transport;
    SourceApi() { this(SourceApi::request); }
    SourceApi(Transport transport) { this.transport = transport; }

    private static JSONObject request(String host, String path, Map<String,String> form, Session session)
            throws Exception {
        if (!HOSTS.contains(host) || (session != null && !session.host.equals(host)))
            throw new IOException("登录地址异常");
        Connection c = Jsoup.connect("https://" + host + "/eapi/" + path)
                .userAgent(AGENT).header("Accept","application/json").followRedirects(false)
                .timeout(path.equals("info") ? 6000 : 18000).maxBodySize(2 * 1024 * 1024)
                .ignoreContentType(true).ignoreHttpErrors(true);
        if (form != null) c.method(Connection.Method.POST).data(form);
        if (session != null) c.header("Cookie", session.cookies());
        Connection.Response response = c.execute();
        return response(response.statusCode(), response.body(), path);
    }

    static JSONObject response(int status, String body, String path) throws Exception {
        if (status == 429) throw new IOException("请求受限，请稍后重试");
        if (status == 403) throw new IOException("站点拒绝访问");
        if (status == 401) throw new Rejected("请重新登录");
        if (status >= 500 || (status >= 300 && status < 400) || !body.trim().startsWith("{"))
            throw new Unavailable();
        JSONObject obj = new JSONObject(body);
        if (status == 200 && (obj.optInt("success") == 1 || obj.optBoolean("success"))) return obj;
        String reason = obj.optString("error").toLowerCase(Locale.ROOT);
        if (reason.contains("captcha") || reason.contains("verification") || reason.contains("confirm"))
            throw new IOException("账号需要验证");
        if (reason.contains("limit") || reason.contains("quota")) throw new IOException("已达到服务限额");
        if (reason.equals("access denied") && path.equals("user/login")) throw new IOException("站点拒绝登录");
        if (path.equals("user/login")) throw new Rejected("登录未通过，请检查账号和密码");
        if (path.equals("user/profile") || reason.equals("access denied")) throw new Rejected("请重新登录");
        throw new IOException("书源未能完成请求");
    }

    String available(String failedHost) throws IOException {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        names.addAll(HOSTS);
        if (names.remove(failedHost)) names.add(failedHost);
        for (String host : names) {
            try {
                JSONObject info = transport.call(host, "info", null, null);
                if (info.optJSONObject("service") != null && info.has("books")) return host;
            } catch (Unavailable | SocketTimeoutException | UnknownHostException | SocketException | javax.net.ssl.SSLException ignored) {
                // Only public availability checks may move to a different host.
            } catch (IOException e) { throw e; }
            catch (Exception ignored) { }
        }
        throw new Unavailable();
    }

    Session login(String host, String email, String password) throws Exception {
        if (!HOSTS.contains(host)) throw new IOException("登录地址异常");
        Map<String,String> form = new LinkedHashMap<>();
        form.put("email", email);
        form.put("password", password);
        JSONObject user = transport.call(host,"user/login",form,null).getJSONObject("user");
        Session session = new Session(host,user.optString("id"),user.getString("remix_userkey"));
        JSONObject profile = transport.call(host,"user/profile",null,session).getJSONObject("user");
        if (!session.id.equals(profile.optString("id")) ||
                (profile.has("email") && !email.equalsIgnoreCase(profile.optString("email"))))
            throw new Rejected("登录账号不匹配");
        return session;
    }

    static final class Book {
        final String id, hash, title, author, format, cover;
        final List<String> tags = new ArrayList<>();
        Book(JSONObject item) {
            id = item.optString("id");
            hash = item.optString("hash");
            title = item.optString("title","").trim();
            author = item.optString("author","");
            format = item.optString("extension").toLowerCase(Locale.ROOT);
            cover = item.optString("cover");
            for (String name : new String[]{"tags","categories","subjects"}) {
                JSONArray list = item.optJSONArray(name);
                if (list == null) continue;
                for (int i=0; i<list.length() && tags.size()<32; i++) {
                    String tag = list.optJSONObject(i) != null ? list.optJSONObject(i).optString("name")
                            : list.optString(i,"");
                    if (!tag.isEmpty() && tag.length() <= 80 && !tags.contains(tag)) tags.add(tag);
                }
            }
        }
        boolean supported() {
            return id.matches("[1-9][0-9]{0,19}") && hash.matches("[A-Za-z0-9_-]{1,128}")
                    && !title.isEmpty() && format.matches("epub|pdf|txt");
        }
    }

    List<Book> search(Session session, String query) throws Exception {
        Map<String,String> form = new LinkedHashMap<>();
        form.put("message", query);
        form.put("page", "1");
        form.put("limit", "50");
        JSONObject reply = transport.call(session.host,"book/search",form,session);
        JSONArray items = reply.getJSONArray("books");
        List<Book> books = new ArrayList<>();
        for (int i=0; i<items.length() && books.size()<50; i++) {
            if (items.optJSONObject(i)==null) continue;
            Book b = new Book(items.getJSONObject(i));
            if (b.supported()) books.add(b);
        }
        return books;
    }

    String file(Session session, Book book) throws Exception {
        if (!book.supported()) throw new IOException("书籍信息异常");
        JSONObject file = transport.call(session.host, "book/" + book.id + "/" + book.hash + "/file",
                null,session).getJSONObject("file");
        String url = file.getString("downloadLink");
        if (SourceLinks.host(url).isEmpty()) throw new IOException("下载链接异常");
        return url;
    }

    interface Importer {
        String read(InputStream data, String filename, String mime, List<String> tags) throws Exception;
    }

    static String importBody(InputStream in, String type, Book book, Importer importer) throws Exception {
        String mime = String.valueOf(type).split(";")[0].toLowerCase(Locale.ROOT);
        if (mime.contains("html") || mime.contains("json")) throw new IOException("未收到电子书文件");
        return importer.read(in, book.title + "." + book.format, mime, book.tags);
    }

    String download(Session session, Book book, Importer importer) throws Exception {
        String link = file(session,book);
        for (int i=0; i<5; i++) {
            String host = SourceLinks.host(link);
            if (host.isEmpty()) throw new IOException("下载链接异常");
            for (InetAddress a : InetAddress.getAllByName(host)) {
                if (a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress()
                        || a.isAnyLocalAddress() || a.isMulticastAddress()
                        || (a instanceof Inet6Address && (a.getAddress()[0] & 0xfe) == 0xfc))
                    throw new IOException("下载地址异常");
            }
            HttpURLConnection c = (HttpURLConnection)new URL(link).openConnection();
            try {
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(16000);
                c.setReadTimeout(45000);
                c.setRequestProperty("User-Agent", AGENT);
                if (session.host.equals(host)) c.setRequestProperty("Cookie", session.cookies());
                int code = c.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String target = c.getHeaderField("Location");
                    if (target == null) throw new IOException("下载链接异常");
                    link = new URL(c.getURL(),target).toString();
                    continue;
                }
                if (code != 200) throw new IOException("下载失败（" + code + "）");
                try (InputStream in = c.getInputStream()) {
                    return importBody(in,c.getContentType(),book,importer);
                }
            } finally { c.disconnect(); }
        }
        throw new IOException("下载跳转过多");
    }
}
