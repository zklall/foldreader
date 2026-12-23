package io.foldreader;

import java.io.IOException;
import java.util.*;
import java.util.regex.*;
import org.json.JSONObject;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/** Native category numbers stay independent of titles, hosts, and account credentials. */
final class NativeCategories {
    private static final Pattern BOOK=Pattern.compile("/book/([1-9][0-9]{0,19})/([a-zA-Z0-9_-]{1,128})(?:/.*)?");
    private static final Pattern PAGES=Pattern.compile("pagesTotal[\"']?\\s*:\\s*([0-9]{1,8})");
    interface Reader { Document load(SourceApi.Session session,String url) throws Exception; }
    private final SourceApi.Session session;
    private final Reader reader;

    NativeCategories(SourceApi.Session session,Reader reader) {
        this.session=session;
        this.reader=reader;
    }

    static String url(SourceApi.Session session,Browse.Request request,int n) throws IOException {
        String path=request.category;
        if (!request.directory() || !CategoryDirectory.path(path).equals(path) || n<1)
            throw new IOException("分类无效");
        List<String> params=new ArrayList<>();
        if (!request.order.isEmpty()) params.add("order="+request.order);
        if (request.filtered()) params.add("languages%5B%5D="+request.apiLanguage());
        if (request.language.equals("zh")) params.add("languages%5B%5D=traditional%20chinese");
        if (n>1) params.add("page="+n);
        return "https://"+session.host+path+(params.isEmpty()?"":"?"+String.join("&",params));
    }

    Browse.Page load(Browse.Request request,int n) throws Exception {
        Document doc=reader.load(session,url(session,request,n));
        // A successful response can still be a different category after a site change.
        Element form=doc.selectFirst("form#searchForm[action]");
        if (form!=null) {
            Matcher linked=Pattern.compile("(?:^|/)category/([0-9]+)(?:/|$)").matcher(form.attr("action"));
            if (linked.find() && !linked.group(1).equals(CategoryDirectory.id(request.category)))
                throw new IOException("原站返回了其他分类");
        }
        return parse(doc,n,request.order);
    }

    static Browse.Page parse(Document doc,int page,String order) throws Exception {
        Element list=doc.selectFirst("#searchResultBox");
        if (list==null) throw new IOException("原站分类暂不可用");
        Element selected=doc.selectFirst("z-dropdown[onchange*=order] label[checked],select[name=order] option[selected],"
                +".active > a[data-type=popular],.active > a[data-type=date]");
        if (!order.isEmpty() && (selected==null ||
                !order.equals(selected.attr(selected.hasAttr("value")?"value":"data-type"))))
            throw new AccountCatalogPage.WebUnavailable("原站没有应用所选排序");
        Element active=doc.selectFirst(".pagination [aria-current=page],.pagination .active");
        if (active!=null && active.text().matches("[0-9]+") && !active.text().equals(String.valueOf(page)))
            throw new IOException("分类页码不匹配");
        List<SourceApi.Book> books=new ArrayList<>();
        for (Element card:list.select("z-bookcard")) {
            String id=card.attr("id");
            String href=card.attr("href");
            String host=SourceLinks.host(href);
            if (SourceApi.HOSTS.contains(host) || host.equals("z-library.biz"))
                href=java.net.URI.create(href).getRawPath();
            Matcher link=BOOK.matcher(href);
            String ref="";
            if (link.matches()) {
                if (id.matches("[0-9]+") && !id.equals(link.group(1))) continue;
                id=link.group(1);
                ref=link.group(2);
            }
            String title=card.select("[slot=title]").text();
            String author=card.select("[slot=author]").text();
            String cover=card.select("img[data-src]").attr("data-src");
            if (cover.isEmpty()) cover=card.select("img[src]").attr("src");
            if (cover.isEmpty()) cover=card.attr("cover");
            JSONObject item=new JSONObject().put("id",id).put("title",title.isEmpty()?card.attr("title"):title)
                    .put("author",author.isEmpty()?card.attr("author"):author)
                    .put("filesizeString",card.attr("filesize"));
            for (String key:List.of("language","extension","year","publisher","isbn"))
                item.put(key,card.attr(key));
            if (!SourceLinks.host(cover).isEmpty()) item.put("cover",cover);
            books.add(new SourceApi.Book(item,null,ref));
        }
        if (books.isEmpty() && doc.selectFirst(".notFound,.not-found")==null)
            throw new IOException("原站没有返回可识别的书目");
        Matcher pages=PAGES.matcher(doc.data());
        boolean known=pages.find();
        boolean next=known ? page<Integer.parseInt(pages.group(1)) :
                doc.selectFirst("a[rel=next],a[href*=\"page="+(page+1)+"\"]")!=null;
        return new Browse.Page(books,!books.isEmpty() && (next || !known),!known && !next);
    }
}
