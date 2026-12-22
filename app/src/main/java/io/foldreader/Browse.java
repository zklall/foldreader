package io.foldreader;

import org.json.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.IOException;
import java.util.*;

/** One search cursor. Raw server pages and reader pages have different boundaries. */
final class Browse {
    static final class Request {
        final String query, category, order;
        final int page, limit;
        Request(String query, String category, String order, int page, int limit) {
            this.query=query.trim();
            this.category=category;
            this.order=order;
            this.page=page;
            this.limit=limit;
            if (this.query.isEmpty() == category.isEmpty() ||
                    (!category.isEmpty() && (!category.matches("[a-z0-9-]{1,64}") || !order.isEmpty())) ||
                    !Arrays.asList("","popular","date").contains(order) ||
                    page<1 || page>1000000 || !Arrays.asList(10,20,30,50).contains(limit))
                throw new IllegalArgumentException("搜索条件无效");
        }
        boolean matches(Request other) {
            return query.equals(other.query) && category.equals(other.category) && order.equals(other.order);
        }
    }

    static final class Page {
        final List<SourceApi.Book> books;
        final boolean more, uncertain;
        Page(List<SourceApi.Book> books, boolean more) { this(books,more,false); }
        Page(List<SourceApi.Book> books, boolean more, boolean uncertain) {
            this.books=books;
            this.more=more;
            this.uncertain=uncertain;
        }
    }

    interface Loader { Page fetch(int number) throws Exception; }

    final Request origin;
    private int next=1;
    private boolean more=true, uncertain;
    private final List<SourceApi.Book> items=new ArrayList<>();
    private final Set<String> seen=new HashSet<>();

    Browse(Request request) { origin=request; }

    Page read(Request request, Loader loader) throws Exception {
        int start=(request.page-1)*request.limit, end=start+request.limit;
        if (!origin.matches(request) || start>items.size()) throw new IOException("页码无效");
        // Deduplicate before slicing. Keep surplus rows for the next page, even on retry.
        int skipped=0;
        // Without pagination metadata, even a short response can have a successor.
        while (more && (items.size()<end || (uncertain && items.size()==end))) {
            Page chunk=loader.fetch(next);
            int before=seen.size(), count=items.size();
            for (SourceApi.Book b : chunk.books) {
                if (seen.add(b.id) && b.readable()) items.add(b);
            }
            more=chunk.more;
            uncertain=chunk.uncertain;
            next++;
            if (uncertain && !chunk.books.isEmpty() && seen.size()==before) more=false;
            if (items.size()>count) skipped=0;
            else if (more && ++skipped>=4)
                throw new IOException("连续多页没有可读版本，请重试");
        }
        return new Page(new ArrayList<>(items.subList(start,Math.min(items.size(),end))),
                more || items.size()>end);
    }

    // Public category listings are metadata only. Never send session cookies or
    // credentials to the public directory or follow links supplied by its HTML.
    static Page category(String slug,int page) throws Exception {
        if (!slug.matches("[a-z0-9-]{1,64}") || page<1) throw new IOException("分类无效");
        Document doc=Jsoup.connect("https://zlibrary.ad/zh/categories/"+slug+(page==1?"":"?page="+page))
                .userAgent(SourceApi.AGENT).timeout(16000).maxBodySize(2*1024*1024)
                .followRedirects(false).get();
        return parseCategory(doc,page);
    }

    static Page parseCategory(Document doc,int page) throws Exception {
        Element list=doc.selectFirst("#searchResultBox");
        Element active=doc.selectFirst(".page-item[aria-current=page]");
        if (list==null || (active!=null && !active.text().equals(Integer.toString(page))))
            throw new IOException("分类目录暂不可用");
        List<SourceApi.Book> books=new ArrayList<>();
        for (Element entry:list.select(".resItemBoxBooks[data-book_id]")) {
            String[] file=entry.select(".property__file .property_value").text().split(",",2);
            String cover=entry.select("img.cover").attr("data-src");
            JSONObject item=new JSONObject().put("id",entry.attr("data-book_id"))
                    .put("title",entry.select("[itemprop=name]").text())
                    .put("author",entry.select("[itemprop=author]").text())
                    .put("publisher",entry.select("[itemprop=publisher]").text())
                    .put("isbn",entry.select("[data-isbn]").attr("data-isbn"))
                    .put("language",entry.select(".property_language .property_value").text())
                    .put("year",entry.select(".property_year .property_value").text())
                    .put("extension",file[0].trim());
            if (file.length>1 && !file[1].trim().equals("1 byte")) item.put("filesizeString",file[1].trim());
            if ("isbncoverdb.com".equals(SourceLinks.host(cover))) item.put("cover",cover);
            books.add(new SourceApi.Book(item));
        }
        return new Page(books, !books.isEmpty() && doc.selectFirst("a[rel=next]")!=null);
    }
}
