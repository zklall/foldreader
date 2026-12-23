package io.foldreader;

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
                    (!category.isEmpty() && !CategoryDirectory.path(category).equals(category)) ||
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
        if (name.matches("tw|zh(?:[-_ ].*)?|zho|chi|cmn|.*chinese.*|.*中文.*|汉语|漢語|简体|繁體|繁体")) return "zh";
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
    private int next=1;
    private boolean more=true, uncertain;
    private final List<SourceApi.Book> items=new ArrayList<>();
    private final Set<String> seen=new HashSet<>();

    // Strict filters can yield short pages. Remember the real boundaries for back/forward.
    private final List<Integer> starts=new ArrayList<>(Collections.singletonList(0));
    private int pageSize;
    private CategoryMatches.Topic topic;

    boolean matchedSubset() { return topic!=null; }

    Browse(Request request) { origin=request; }

    Page search(Request request,SourceApi api,SourceApi.Session session,CategoryMatches matches) throws Exception {
        return search(request,api,session,matches,new NativeCategories(session,matches.web));
    }

    Page search(Request request,SourceApi api,SourceApi.Session session,CategoryMatches matches,
                NativeCategories nativePages) throws Exception {
        if (!request.directory())
            return read(request,n->api.searchPage(session,request.query,n,request.order,request.apiLanguage()));
        if (topic==null) {
            try {
                return categoryPage(request,nativePages);
            } catch (AccountCatalogPage.WebUnavailable blocked) {
                // Never splice two different rankings into a cursor or retry a throttled request.
                if (next!=1 || request.page!=1) throw blocked;
                topic=matches.lookup(request);
            }
        }
        return read(request,n->api.searchPage(session,topic.term,n,request.order,request.apiLanguage()));
    }

    Page categoryPage(Request request, NativeCategories source) throws Exception {
        return read(request,n->source.load(request,n));
    }

    Page read(Request request, Loader loader) throws Exception {
        if (!origin.matches(request)) throw new IOException("搜索条件已改变");
        boolean sparse=request.filtered() || matchedSubset();
        if (sparse && pageSize!=request.limit) {
            if (request.page!=1) throw new IOException("页码无效");
            starts.clear();
            starts.add(0);
            pageSize=request.limit;
        }
        int start=(request.page-1)*request.limit;
        if (sparse) {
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
            if (sparse && fetched>=(matchedSubset()?2:4)) break;
            Page chunk=loader.fetch(next);
            fetched++;
            int before=seen.size(), count=items.size();
            for (SourceApi.Book b : chunk.books) {
                if (b.readable() && seen.add(b.id) && (topic==null || topic.contains(b)) &&
                        (!request.filtered() || request.language.equals(languageCode(b.language)))) items.add(b);
            }
            more=chunk.more;
            uncertain=chunk.uncertain;
            next++;
            if (uncertain && !chunk.books.isEmpty() && before==seen.size()) more=false;
            if (items.size()>count) skipped=0;
            else if (more && !sparse && ++skipped>=4)
                throw new IOException("连续多页没有可读版本，请重试");
        }
        end=Math.min(items.size(),end);
        if (sparse) starts.add(end);
        return slice(start,end,request);
    }

    private Page slice(int start,int end,Request request) {
        List<SourceApi.Book> result=new ArrayList<>(items.subList(start,end));
        if (request.language.equals("prefer"))
            result.sort(Comparator.comparing(b->!languageCode(b.language).equals("zh")));
        return new Page(result, more || items.size()>end || request.page+1<starts.size());
    }
}
