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
        final String query, category, order, language;
        final int page, limit;
        Request(String query, String category, String order, int page, int limit) {
            this(query,category,order,page,limit,"");
        }
        Request(String query, String category, String order, int page, int limit, String language) {
            this.language=language;
            this.query=query.trim();
            this.category=category;
            this.order=order;
            this.page=page;
            this.limit=limit;
            if (this.query.isEmpty() != directory() ||
                    (!category.isEmpty() && !category.matches("[a-z0-9-]{1,64}")) ||
                    !Arrays.asList("","popular","date").contains(order) ||
                    !Arrays.asList("","prefer","zh","en","ja","fr","de","es","ru").contains(language) ||
                    page<1 || page>1000000 || !Arrays.asList(10,20,30,50).contains(limit))
                throw new IllegalArgumentException("搜索条件无效");
        }
        boolean matches(Request other) {
            return query.equals(other.query) && category.equals(other.category) && order.equals(other.order)
                    && language.equals(other.language);
        }
        boolean directory() { return !category.isEmpty(); }
        boolean filtered() { return !language.isEmpty() && !language.equals("prefer"); }
        String apiLanguage() {
            return filtered() ? languages.get(language) : "";
        }
    }

    private static final Map<String,String> languages=Map.of(
            "zh","chinese","en","english","ja","japanese","fr","french","de","german","es","spanish","ru","russian");

    static String languageCode(String raw) {
        String name=raw.trim().toLowerCase(Locale.ROOT);
        if (name.isEmpty()) return "";
        if (name.matches("zh(?:[-_ ].*)?|zho|chi|cmn|.*chinese.*|.*中文.*|汉语|漢語|简体|繁體|繁体")) return "zh";
        if (name.equals("eng") || name.equals("英语")) return "en";
        if (name.equals("jpn") || name.equals("日语")) return "ja";
        for (Map.Entry<String,String> entry:languages.entrySet()) {
            if (name.equals(entry.getKey()) || name.startsWith(entry.getValue())) return entry.getKey();
        }
        return name;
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
    private Loader directoryLoader;
    private int next=1;
    private boolean more=true, uncertain;
    private final List<SourceApi.Book> items=new ArrayList<>();
    private final Set<String> seen=new HashSet<>();

    // Strict filters can yield short pages. Remember the real boundaries for back/forward.
    private final List<Integer> starts=new ArrayList<>(Collections.singletonList(0));
    private int pageSize;

    Browse(Request request) { origin=request; }

    Page categoryPage(Request request, NativeCategories source) throws Exception {
        // Pin the source for this cursor. Never mix two sites across pages or
        // return an unsorted fallback for an explicitly sorted request.
        if (directoryLoader==null) {
            try {
                String path=source.path(request.category);
                Page first=source.load(path,request,1);
                directoryLoader=n->n==1?first:source.load(path,request,n);
            } catch (IOException unavailable) {
                if (!request.order.isEmpty() || request.category.equals("dystopian-fiction")) throw unavailable;
                directoryLoader=n->category(request.category,n);
            }
        }
        return read(request,directoryLoader);
    }

    Page read(Request request, Loader loader) throws Exception {
        if (!origin.matches(request)) throw new IOException("搜索条件已改变");
        if (request.filtered() && pageSize!=request.limit) {
            if (request.page!=1) throw new IOException("页码无效");
            starts.clear();
            starts.add(0);
            pageSize=request.limit;
        }
        int start=(request.page-1)*request.limit;
        if (request.filtered()) {
            if (request.page>starts.size()) throw new IOException("页码无效");
            start=starts.get(request.page-1);
            if (request.page<starts.size()) return slice(start,starts.get(request.page),request);
        }
        if (start>items.size()) throw new IOException("页码无效");
        int end=start+request.limit;
        // Deduplicate before slicing. Keep surplus rows for the next page, even on retry.
        int skipped=0, fetched=0;
        // Without pagination metadata, even a short response can have a successor.
        while (more && (items.size()<end || (uncertain && items.size()==end))) {
            // Bound work when a language is rare. Continue on the next tap, even after zero hits.
            if (request.filtered() && fetched>=4) break;
            Page chunk=loader.fetch(next);
            fetched++;
            int before=seen.size(), count=items.size();
            for (SourceApi.Book b : chunk.books) {
                if (b.readable() && seen.add(b.id) &&
                        (!request.filtered() || request.language.equals(languageCode(b.language)))) items.add(b);
            }
            more=chunk.more;
            uncertain=chunk.uncertain;
            next++;
            if (uncertain && !chunk.books.isEmpty() && before==seen.size()) more=false;
            if (items.size()>count) skipped=0;
            else if (more && !request.filtered() && ++skipped>=4)
                throw new IOException("连续多页没有可读版本，请重试");
        }
        end=Math.min(items.size(),end);
        if (request.filtered()) starts.add(end);
        return slice(start,end,request);
    }

    private Page slice(int start,int end,Request request) {
        List<SourceApi.Book> result=new ArrayList<>(items.subList(start,end));
        if (request.language.equals("prefer"))
            result.sort(Comparator.comparing(b->!languageCode(b.language).equals("zh")));
        return new Page(result, more || items.size()>end || request.page+1<starts.size());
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
