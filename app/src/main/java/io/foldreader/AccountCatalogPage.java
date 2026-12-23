package io.foldreader;

import java.io.IOException;
import java.net.URI;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

/** Authenticated, server-rendered category pages. No cookies in a WebView or redirect to another host. */
final class AccountCatalogPage implements NativeCategories.Reader {
    private String blockedHost;
    private long blockedSince;

    static final class WebUnavailable extends IOException {
        WebUnavailable(String message) { super(message); }
    }

    static Connection request(SourceApi.Session account,String url) throws IOException {
        if (!account.host.equals(SourceLinks.host(url)) ||
                CategoryDirectory.path(URI.create(url).getRawPath()).isEmpty())
            throw new IOException("分类地址异常");
        return Jsoup.connect(url).userAgent(SourceApi.AGENT)
                .header("Cookie",account.cookies())
                .header("Accept","text/html")
                .followRedirects(false).ignoreHttpErrors(true)
                .timeout(16000).maxBodySize(3*1024*1024);
    }

    static String redirect(String url,String location) throws IOException {
        if (location==null) throw new IOException("原站分类跳转异常");
        URI from=URI.create(url);
        URI to;
        try {
            to=from.resolve(location);
        } catch (IllegalArgumentException invalid) {
            throw new IOException("原站分类跳转异常");
        }
        if (!from.getHost().equals(SourceLinks.host(to.toString())))
            throw new IOException("原站分类跳转异常");
        if ("/login".equals(to.getPath())) throw new WebUnavailable("分类网页要求单独登录");
        String path=CategoryDirectory.path(to.getRawPath());
        if (path.isEmpty() || !CategoryDirectory.id(from.getRawPath()).equals(CategoryDirectory.id(path)))
            throw new IOException("原站分类发生变化");
        // Canonical slugs can change. Retain the original sort, language and page only.
        return "https://"+from.getHost()+path+(from.getRawQuery()==null?"":"?"+from.getRawQuery());
    }

    @Override public Document load(SourceApi.Session account,String url) throws IOException {
        // Avoid submitting the same rejected web request on every sort and language change.
        if (account.host.equals(blockedHost) &&
                System.nanoTime()-blockedSince<java.util.concurrent.TimeUnit.MINUTES.toNanos(2))
            throw new WebUnavailable("原站暂时拒绝分类请求");
        for (int i=0;i<4;i++) {
            Connection.Response reply=request(account,url).execute();
            int status=reply.statusCode();
            if (status==301 || status==302 || status==303 || status==307 || status==308) {
                String next=redirect(url,reply.header("Location"));
                if (next.equals(url)) throw new IOException("原站未保留分类筛选条件");
                url=next;
                continue;
            }
            if (status==401) throw new WebUnavailable("分类网页要求单独登录");
            if (status==429) throw new IOException("请求受限，请稍后重试");
            if (status==403 || status==503) {
                blockedHost=account.host;
                blockedSince=System.nanoTime();
                throw new WebUnavailable("原站暂时拒绝分类请求");
            }
            if (status>=500) throw new SourceApi.Unavailable();
            if (status!=200) throw new IOException("原站分类暂不可用");
            Document page=reply.parse();
            if (page.selectFirst("form[action=/login],a[data-action=login][href^=/login]")!=null)
                throw new WebUnavailable("分类网页未识别当前登录");
            return page;
        }
        throw new IOException("原站分类跳转异常");
    }
}
