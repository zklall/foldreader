package io.foldreader;

import java.io.IOException;
import java.util.*;
import org.json.*;
import org.jsoup.Jsoup;
import org.junit.Test;
import static org.junit.Assert.*;

public class NativeCategoriesTest {
    private static final String CARD="""
        <div id="searchResultBox"><div class="book-item">
          <z-bookcard id="41" href="/book/41/a1b2c3/title" extension="EPUB" language="Chinese"
                year="2024" publisher="出版社" filesize="1 MB" isbn="9781234567890">
            <div slot="author">甲</div><div slot="title">城</div>
            <img data-src="https://example.invalid/cover.jpg">
          </z-bookcard>
        </div></div><script>var pagerOptions = { pagesTotal: 2, };</script>
        """;

    @Test public void parentCategoryCarriesLanguageAndOrderAcrossPages() throws Exception {
        List<String> calls=new ArrayList<>();
        NativeCategories source=new NativeCategories(url->{
            calls.add(url);
            if (url.endsWith("/categories")) return Jsoup.parse("""
                    <a href="/category/123/Science-Fiction">Science Fiction</a>
                    <a href="/category/825/Science-Fiction-Dystopian-Fiction">Dystopian Fiction</a>
                    """);
            return Jsoup.parse(calls.size()==2?CARD:CARD.replace("41","42"));
        });
        Browse.Request req=new Browse.Request("","science-fiction","date",1,10,"zh");
        Browse.Page page=new Browse(req).categoryPage(req,source);
        String first="https://z-library.biz/category/123/Science-Fiction?order=date&languages%5B%5D=chinese";
        assertEquals(List.of(NativeCategories.SITE+"/categories",first,first+"&page=2"),calls);
        assertEquals(2,page.books.size());
        assertFalse(page.more);
        SourceApi.Book listing=page.books.get(0);
        assertEquals("城",listing.title);
        assertEquals("甲",listing.author);
        assertEquals("a1b2c3",listing.reference);
        assertFalse(listing.supported());
        assertFalse(listing.display(true).toString().contains("a1b2c3"));
    }

    @Test public void directoryUsesPublishedLinksOnlyAndCachesThem() throws Exception {
        List<String> calls=new ArrayList<>();
        NativeCategories source=new NativeCategories(url->{
            calls.add(url);
            return Jsoup.parse("""
                <a href="https://evil.invalid/category/3/Science-Fiction">bad</a>
                <a href="/category/123/Science-Fiction">Science Fiction</a>
                <option value="/category/124/History">History</option>
                """);
        });
        assertEquals("/category/123/Science-Fiction",source.path("science-fiction"));
        assertEquals("/category/124/History",source.path("history"));
        assertEquals(List.of("https://z-library.biz/categories"),calls);
        Browse.Request req=new Browse.Request("","science-fiction","popular",1,20,"prefer");
        assertEquals("https://z-library.biz/category/123/Science-Fiction?order=popular",
                NativeCategories.url(source.path(req.category),req,1));
        assertThrows(IOException.class,()->NativeCategories.url("/category/1/../other",req,1));
        assertThrows(IllegalArgumentException.class,()->new Browse.Request("科幻","science-fiction","date",1,20));
    }

    @Test public void childCannotStandInForMissingParent() {
        NativeCategories source=new NativeCategories(url->Jsoup.parse(
                "<a href='/category/825/Science-Fiction-Dystopian-Fiction'>Dystopian Fiction</a>"));
        assertThrows(IOException.class,()->source.path("science-fiction"));
    }

    @Test public void failedOrderedRequestCannotBecomeKeywordOrUnsortedResults() throws Exception {
        NativeCategories source=new NativeCategories(url->{throw new IOException("offline");});
        Browse.Request req=new Browse.Request("","science-fiction","popular",1,20);
        assertThrows(IOException.class,()->new Browse(req).categoryPage(req,source));
        assertThrows(IOException.class,()->NativeCategories.parse(Jsoup.parse(
                "<select name=order><option value=popular selected>Most Popular</option></select>"+CARD),1,"date"));
        assertThrows(IOException.class,()->NativeCategories.parse(Jsoup.parse("<title>Checking your browser</title>"),1,"date"));
    }

    @Test public void publicBookReferenceRequiresConfirmationFromAccountService() throws Exception {
        SourceApi.Book listing=NativeCategories.parse(Jsoup.parse(CARD),1,"date").books.get(0);
        SourceApi.Session account=new SourceApi.Session("z-library.gy","1","example_key");
        SourceApi api=new SourceApi((host,path,form,session)->{
            assertSame(account,session);
            assertEquals(account.host,host);
            assertEquals("book/41/a1b2c3",path);
            return new JSONObject().put("book",new JSONObject().put("id",41).put("hash","verified")
                    .put("title","城").put("author","甲").put("extension","epub").put("description","简介"));
        });
        SourceApi.Book resolved=api.resolve(account,listing);
        assertTrue(resolved.verifiedDetail);
        assertEquals("verified",resolved.hash);
        assertEquals("简介",resolved.description);
        SourceApi wrong=new SourceApi((host,path,form,s)->path.equals("book/search")?
                new JSONObject().put("books",new JSONArray()):
                new JSONObject().put("book",new JSONObject().put("id",41).put("hash","bad")
                        .put("title","另一本书").put("extension","epub")));
        assertThrows(SourceApi.EditionMissing.class,()->wrong.resolve(account,listing));
    }
}
