package io.foldreader;

import java.io.IOException;
import java.util.*;
import java.util.regex.*;
import org.json.JSONObject;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/** Public category metadata only. Login and file requests always use SourceApi. */
final class NativeCategories {
    static final String SITE="https://z-library.biz";
    static final String DYSTOPIAN="/category/825/Science-Fiction-Dystopian-Fiction";
    private static final Pattern PATH=Pattern.compile("/category/[1-9][0-9]{0,7}/([a-zA-Z0-9_-]{1,150})/?");
    private static final Pattern BOOK=Pattern.compile("/book/([1-9][0-9]{0,19})/([a-zA-Z0-9_-]{1,128})(?:/.*)?");
    private static final Pattern PAGES=Pattern.compile("pagesTotal[\"']?\\s*:\\s*([0-9]{1,8})");
    interface Reader { Document load(String url) throws Exception; }
    private final Reader reader;
    private final Map<String,String> paths=new HashMap<>();

    NativeCategories(Reader reader) {
        this.reader=reader;
        paths.put("dystopian-fiction",DYSTOPIAN);
    }

    private void index(Document doc) {
        for (Element a:doc.select("a[href*=/category/],option[value*=/category/]")) {
            String path=a.attr(a.tagName().equals("option")?"value":"href");
            if (path.startsWith(SITE+"/")) path=path.substring(SITE.length());
            Matcher m=PATH.matcher(path);
            if (m.matches()) paths.put(m.group(1).toLowerCase(Locale.ROOT),path);
        }
    }

    private String match(String slug) {
        String path=paths.get(slug);
        if (path!=null) return path;
        // Only map known equivalents. Never guess an ID or silently search by title.
        String alternative=switch(slug) {
            case "detective-fiction" -> "mystery-thriller-suspense-detective";
            case "literary-fiction" -> "fiction-literary";
            case "children-s-literature" -> "childrens-books";
            case "nonfiction" -> "non-fiction";
            case "classics" -> "fiction-classics";
            case "historical-fiction" -> "fiction-historical";
            default -> "";
        };
        return paths.get(alternative);
    }

    String path(String slug) throws Exception {
        if (match(slug)==null) {
            try {
                index(reader.load(SITE+"/categories"));
            } catch (IOException e) {
                if (!slug.equals("science-fiction")) throw e;
            }
            // The dystopian page also publishes a breadcrumb for its parent.
            if (slug.equals("science-fiction") && match(slug)==null) index(reader.load(SITE+DYSTOPIAN));
        }
        if (match(slug)==null) throw new IOException("原站未提供这个分类的入口");
        return match(slug);
    }

    static String url(String path,Browse.Request request,int n) throws IOException {
        if (!PATH.matcher(path).matches() || !request.directory() || n<1) throw new IOException("分类无效");
        List<String> params=new ArrayList<>();
        if (!request.order.isEmpty()) params.add("order="+request.order);
        if (request.filtered()) params.add("languages%5B%5D="+request.apiLanguage());
        if (n>1) params.add("page="+n);
        return SITE+path+(params.isEmpty()?"":"?"+String.join("&",params));
    }

    Browse.Page load(String path,Browse.Request request,int n) throws Exception {
        Document doc=reader.load(url(path,request,n));
        index(doc);
        return parse(doc,n,request.order);
    }

    static Browse.Page parse(Document doc,int page,String order) throws Exception {
        Element list=doc.selectFirst("#searchResultBox");
        if (list==null) throw new IOException("原站分类暂不可用");
        Element selected=doc.selectFirst("select[name=order] option[selected],.active > a[data-type=popular],.active > a[data-type=date]");
        if (!order.isEmpty() && selected!=null &&
                !order.equals(selected.attr(selected.tagName().equals("option")?"value":"data-type")))
            throw new IOException("原站没有应用所选排序");
        Element active=doc.selectFirst(".pagination [aria-current=page],.pagination .active");
        if (active!=null && active.text().matches("[0-9]+") && !active.text().equals(String.valueOf(page)))
            throw new IOException("分类页码不匹配");
        List<SourceApi.Book> books=new ArrayList<>();
        for (Element card:list.select("z-bookcard")) {
            String id=card.attr("id");
            String href=card.attr("href");
            if (href.startsWith(SITE+"/")) href=href.substring(SITE.length());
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
