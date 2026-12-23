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
        if (status == 404 && path.startsWith("book/")) throw new RequestFailed();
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
        throw new RequestFailed();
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
        final String id, hash, title, author, format, cover, reference;
        final boolean verifiedDetail;
        final String publisher, year, language, size, pages, isbn, description;
        final List<String> tags = new ArrayList<>();
        final Set<String> categoryIds = new LinkedHashSet<>();

        Book(JSONObject item) { this(item,null); }

        private static String value(JSONObject obj, String fallback, String... fields) {
            for (String field : fields) {
                Object raw = obj.opt(field);
                if (!(raw instanceof String || raw instanceof Number)) continue;
                String text = raw.toString().trim();
                if (!text.isEmpty() && !"null".equalsIgnoreCase(text)) return text;
            }
            return fallback;
        }

        Book(JSONObject item, Book original) { this(item,original,""); }

        Book(JSONObject item, Book original, String reference) {
            this(item,original,reference,original!=null);
        }

        private Book(JSONObject item, Book original, String reference, boolean verifiedDetail) {
            this.reference=reference;
            this.verifiedDetail=verifiedDetail;
            id = original == null ? value(item,"","id") : original.id;
            hash = original == null ? value(item,"","hash") : original.hash;
            format = original == null ? value(item,"","extension").toLowerCase(Locale.ROOT) : original.format;
            title = value(item, original == null ? "" : original.title, "title");
            author = value(item, original == null ? "" : original.author, "author");
            cover = value(item, original == null ? "" : original.cover, "cover","coverUrl");
            publisher = value(item, original == null ? "" : original.publisher, "publisher");
            year = value(item, original == null ? "" : original.year, "year");
            language = value(item, original == null ? "" : original.language, "language");
            size = value(item, original == null ? "" : original.size, "filesizeString","filesize","fileSize");
            pages = value(item, original == null ? "" : original.pages, "pages","pagesTotal");
            Set<String> codes=new LinkedHashSet<>();
            for (String field:new String[]{"isbn","isbn13","isbn10"}) {
                Object raw=item.opt(field);
                if (raw!=null && raw!=JSONObject.NULL) codes.addAll(isbns(raw.toString()));
            }
            isbn = codes.isEmpty()?value(item,original==null?"":original.isbn,"isbn","isbn13","isbn10")
                    :String.join(", ",codes);
            String html = value(item, "", "description","annotation","summary");
            description = html.isEmpty() ? (original == null ? "" : original.description)
                    : Jsoup.parseBodyFragment(html).body().wholeText().trim();
            if (original != null) {
                tags.addAll(original.tags);
                categoryIds.addAll(original.categoryIds);
            }
            // Account search returns an object keyed by the site's numeric category IDs.
            JSONObject categories=item.optJSONObject("categories");
            if (categories!=null) {
                for (Iterator<String> it=categories.keys();it.hasNext();) {
                    String key=it.next();
                    if (!key.matches("[1-9][0-9]{0,9}")) continue;
                    categoryIds.add(key);
                    if (categories.opt(key) instanceof String) addTag(categories.optString(key).trim());
                }
            }
            JSONArray groups=item.optJSONArray("categories");
            if (groups!=null) {
                for (int i=0;i<groups.length();i++) {
                    JSONObject group=groups.optJSONObject(i);
                    if (group!=null && group.optString("id").matches("[1-9][0-9]{0,9}"))
                        categoryIds.add(group.optString("id"));
                }
            }
            for (String name : new String[]{"tags","categories","subjects","terms"}) {
                JSONArray list = item.optJSONArray(name);
                if (list == null) continue;
                for (int i=0; i<list.length() && tags.size()<32; i++) {
                    String tag = list.optJSONObject(i) != null ? value(list.optJSONObject(i),"","name","title")
                            : list.opt(i) instanceof String ? list.optString(i,"").trim() : "";
                    addTag(tag);
                }
            }
        }

        private void addTag(String tag) {
            if (!tag.isEmpty() && tag.length() <= 80 && tags.size()<32 && !tags.contains(tag)) tags.add(tag);
        }

        // Only presentation fields cross into the local reader. Keep IDs, hashes and URLs native.
        JSONObject display(boolean detail) throws JSONException {
            JSONObject data = new JSONObject().put("title",title).put("author",author)
                    .put("resolved",supported()).put("format",format.toUpperCase(Locale.ROOT)).put("cover",!cover.isEmpty())
                    .put("year",year).put("publisher",publisher).put("size",size).put("language",language);
            if (detail) data.put("tags",new JSONArray(tags)).put("pages",pages).put("isbn",isbn)
                    .put("description",description.substring(0,Math.min(description.length(),12000)));
            return data;
        }
        boolean readable() {
            return id.matches("[1-9][0-9]{0,19}") && !title.isEmpty() && format.matches("epub|pdf|txt");
        }
        boolean supported() {
            return readable() && hash.matches("[A-Za-z0-9_-]{1,128}");
        }
    }

    List<Book> search(Session session, String query) throws Exception {
        return searchPage(session,query,1,"").books;
    }

    Browse.Page searchPage(Session session,String query,int page,String order) throws Exception {
        return searchPage(session,query,page,order,"");
    }

    Browse.Page searchPage(Session session,String query,int page,String order,String language) throws Exception {
        Map<String,String> form=new LinkedHashMap<>();
        form.put("message",query);
        if (!language.isEmpty()) form.put("languages[0]",language);
        if ("chinese".equals(language)) form.put("languages[1]","traditional chinese");
        form.put("page",Integer.toString(page));
        form.put("limit","50");
        if (!order.isEmpty()) form.put("order",order);
        form.put("extensions[0]","epub");
        form.put("extensions[1]","pdf");
        form.put("extensions[2]","txt");
        JSONObject reply=transport.call(session.host,"book/search",form,session);
        JSONArray items=reply.getJSONArray("books");
        List<Book> books=new ArrayList<>();
        for (int i=0; i<items.length(); i++) {
            if (items.optJSONObject(i)==null) continue;
            Book book=new Book(items.getJSONObject(i));
            if (book.supported()) books.add(book);
        }
        JSONObject meta=reply.optJSONObject("pagination");
        if (meta==null) meta=reply;
        int pages=meta.optInt("total_pages",meta.optInt("totalPages",meta.optInt("pages",-1)));
        int total=meta.optInt("total_items",meta.optInt("total",-1));
        int limit=meta.optInt("limit",50);
        boolean uncertain=!meta.has("hasNext") && pages<0 && total<0;
        boolean more=meta.optBoolean("hasNext",pages>=0 ? page<pages
                : total<0 || (long)page*limit<total);
        return new Browse.Page(books,items.length()>0 && more,uncertain);
    }

    private static String normal(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");
    }

    private static final class RequestFailed extends IOException {
        RequestFailed() { super("书源未能完成请求"); }
    }

    static final class EditionMissing extends IOException {
        EditionMissing() { super("未找到对应版本"); }
    }

    private static final java.util.regex.Pattern ISBN = java.util.regex.Pattern.compile(
            "(?<![0-9])(?:97[89][- ]?)?(?:[0-9][- ]?){9}[0-9Xx](?![0-9])");

    private static Set<String> isbns(String raw) {
        Set<String> values=new LinkedHashSet<>();
        java.util.regex.Matcher m=ISBN.matcher(raw);
        while (m.find()) values.add(normal(m.group()));
        return values;
    }

    private static String baseTitle(String title) {
        String shortTitle=title.split("[（(：:【]|\\s+[–—-]\\s+",2)[0].trim();
        return shortTitle.isEmpty()?title:shortTitle;
    }

    private static boolean sameEdition(Book listing,Set<String> numbers,Book candidate) {
        if (!candidate.format.equals(listing.format)) return false;
        if (!listing.language.isEmpty() && !candidate.language.isEmpty()
                && !Browse.languageCode(listing.language).equals(Browse.languageCode(candidate.language))) return false;
        Set<String> other=isbns(candidate.isbn);
        if (!numbers.isEmpty() && !other.isEmpty()) return !Collections.disjoint(numbers,other);
        if (!normal(listing.title).equals(normal(candidate.title))) return false;
        String author=normal(baseTitle(listing.author));
        return listing.id.equals(candidate.id) ||
                (!author.isEmpty() && author.equals(normal(baseTitle(candidate.author))));
    }

    // Look up the exact edition on the account service. A shorter title is only
    // a search hint, never proof that a different edition can be downloaded.
    Book resolve(Session session,Book listing) throws Exception {
        if (listing.supported()) return listing;
        Set<String> numbers=isbns(listing.isbn);
        // A public link is only a hint. Confirm identity with the logged-in API before enabling download.
        if (listing.reference.matches("[A-Za-z0-9_-]{1,128}") && listing.readable()) {
            JSONObject response=null;
            try {
                response=transport.call(session.host,"book/"+listing.id+"/"+listing.reference,null,session);
            } catch (RequestFailed missing) {
                // Some public links have expired. Search by ISBN or title below.
            }
            JSONObject data=response==null?null:response.optJSONObject("book");
            if (data!=null && listing.id.equals(data.optString("id"))) {
                Book verified=new Book(data,null,"",true);
                if (verified.supported() && sameEdition(listing,numbers,verified)) return verified;
            }
        }
        Set<String> queries=new LinkedHashSet<>();
        if (!numbers.isEmpty()) queries.add(numbers.iterator().next());
        queries.add(listing.title);
        queries.add(baseTitle(listing.title));
        for (String query:queries) {
            for (Book candidate:search(session,query)) {
                if (sameEdition(listing,numbers,candidate)) return candidate;
            }
        }
        throw new EditionMissing();
    }

    Book details(Session session, Book book) throws Exception {
        if (!book.supported()) throw new IOException("书籍信息异常");
        JSONObject item = transport.call(session.host, "book/" + book.id + "/" + book.hash,
                null,session).getJSONObject("book");
        if (item.has("id") && !book.id.equals(item.optString("id"))) throw new IOException("版本不匹配");
        return new Book(item,book);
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

    interface Progress {
        void report(long bytes, long total, boolean complete);
    }

    // Count the same stream the importer consumes. A short response must not become a partial TXT.
    static InputStream track(InputStream input, long total, Progress progress) {
        progress.report(0,total,false);
        return new FilterInputStream(input) {
            private long received, lastReport;
            private boolean finished;

            private void count(int n) throws IOException {
                if (finished || n == 0) return;
                if (n < 0) {
                    if (total > 0 && received != total) throw new IOException("下载不完整，请重试");
                    finished = true;
                    progress.report(received,total,true);
                    return;
                }
                received += n;
                long now = System.nanoTime();
                // Limit callbacks across the WebView bridge on fast connections.
                if (received == n || now - lastReport >= 160_000_000L) {
                    lastReport = now;
                    progress.report(received,total,false);
                }
            }
            @Override public int read() throws IOException {
                int value = in.read();
                count(value < 0 ? -1 : 1);
                return value;
            }
            @Override public int read(byte[] b, int off, int len) throws IOException {
                int n = in.read(b,off,len);
                count(n);
                return n;
            }
        };
    }

    String download(Session session, Book book, Importer importer, Progress progress) throws Exception {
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
                    // Transparent decompression can make the wire length differ from the book size.
                    long total = c.getContentEncoding() == null ? c.getContentLengthLong() : -1;
                    return importBody(track(in,total,progress),c.getContentType(),book,importer);
                }
            } finally { c.disconnect(); }
        }
        throw new IOException("下载跳转过多");
    }
}
