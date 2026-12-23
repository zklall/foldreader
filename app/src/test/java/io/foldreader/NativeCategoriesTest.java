package io.foldreader;

import java.io.IOException;
import java.util.*;
import org.json.*;
import org.jsoup.Jsoup;
import org.junit.Test;
import static org.junit.Assert.*;

public class NativeCategoriesTest {
    private static SourceApi.Session account() throws Exception {
        return new SourceApi.Session("z-library.gy","1","example_key");
    }

    private static final String CARD="""
        <div id="searchResultBox"><div class="book-item">
          <z-bookcard id="41" href="/book/41/a1b2c3/title" extension="EPUB" language="Chinese"
                year="2024" publisher="出版社" filesize="1 MB" isbn="9781234567890">
            <div slot="author">甲</div><div slot="title">城</div>
            <img data-src="https://example.invalid/cover.jpg">
          </z-bookcard>
        </div></div><script>var pagerOptions = { pagesTotal: 2, };</script>
        """;

    private static final String INDEX="""
        <a href="/category/123/Science-Fiction">Science Fiction</a>
        <a href="/category/825/Science-Fiction-Dystopian-Fiction">Dystopian Fiction</a>
        """;

    @Test public void nativeSelectionKeepsItsIdAcrossSortFilterAndPageWithoutReloadingIndex() throws Exception {
        List<String> calls=new ArrayList<>();
        SourceApi.Session session=account();
        NativeCategories source=new NativeCategories(session,(sent,url)->{
            assertSame(session,sent);
            calls.add(url);
            return Jsoup.parse("<z-dropdown onchange=\"switchSort(event, 'order')\"><label value=date checked>Recently Added</label></z-dropdown>"
                    +(calls.size()==1?CARD:CARD.replace("41","42")));
        });
        JSONArray choices=CategoryDirectory.parse(Jsoup.parse(INDEX));
        assertEquals("123",choices.getJSONObject(1).getString("parent"));
        String selected=choices.getJSONObject(1).getString("path");
        Browse.Request req=new Browse.Request("",selected,"date",1,10,"zh");
        Browse.Page page=new Browse(req).categoryPage(req,source);
        String first="https://z-library.gy/category/825/Science-Fiction-Dystopian-Fiction?order=date&languages%5B%5D=chinese&languages%5B%5D=traditional%20chinese";
        assertEquals(List.of(first,first+"&page=2"),calls);
        assertEquals(2,page.books.size());
        assertFalse(page.more);
        SourceApi.Book listing=page.books.get(0);
        assertEquals("城",listing.title);
        assertEquals("甲",listing.author);
        assertEquals("a1b2c3",listing.reference);
        assertFalse(listing.supported());
        assertFalse(listing.display(true).toString().contains("a1b2c3"));
    }

    @Test public void directoryUsesPublishedLinksOnlyAndDoesNotMergeEqualTitles() throws Exception {
        JSONArray choices=CategoryDirectory.parse(Jsoup.parse("""
                <a href="https://evil.invalid/category/3/Science-Fiction">bad</a>
                <a href="/category/22/Science-Fiction">科幻 (43)</a>
                <option value="https://z-library.biz/category/22/Science-Fiction">Science Fiction</option>
                <select name="category"><optgroup label="科幻"><option value="101">短篇</option></optgroup></select>
                <ul><li><a href="/category/50/History">历史</a>
                 <ul><li><a href="/category/63/stories?order=date">短篇</a></li></ul>
                </li></ul>
                """));
        assertEquals(4,choices.length());
        assertEquals("科幻",choices.getJSONObject(0).getString("name"));
        assertEquals("22",choices.getJSONObject(1).getString("parent"));
        assertEquals("/category/101",choices.getJSONObject(1).getString("path"));
        assertEquals("50",choices.getJSONObject(3).getString("parent"));
        assertEquals("/category/63/stories",choices.getJSONObject(3).getString("path"));
        Browse.Request req=new Browse.Request("","/category/22/Science-Fiction","popular",1,20,"prefer");
        assertEquals("https://z-library.gy/category/22/Science-Fiction?order=popular",NativeCategories.url(account(),req,1));
        for (String bad: List.of("science-fiction","/category/1/../other","/category/1/%2e%2e","/category/1/%2fother",
                "//bad.invalid/category/825/z","/category/1/test?order=date","https://evil.invalid/category/1/ok"))
            assertThrows(IllegalArgumentException.class,()->new Browse.Request("",bad,"date",1,20));
    }

    @Test public void nativeSectionsGroupShortSlugsAndExcludeNavigation() throws Exception {
        JSONArray choices=CategoryDirectory.parse(Jsoup.parse("""
                <nav><a href="/category/999">Unrelated</a></nav>
                <div class="subcategories-container">
                  <h3 class="category-name"><a href="/category/34">Science Fiction</a></h3>
                  <ul><li class="subcategory-name"><a href="/category/825/Dystopian-Fiction">
                    Dystopian Fiction&nbsp;<span class="books-count">(700)</span></a></li></ul>
                </div>
                <div class="subcategories-container">
                  <h3 class="category-name"><a href="/category/2">Astronomy</a></h3>
                  <ul><li><a href="/category/63/Galaxies">Galaxies - Astronomical Studies</a></li></ul>
                </div>
                """));
        assertEquals(4, choices.length());
        assertEquals("34", choices.getJSONObject(1).getString("parent"));
        assertEquals("Dystopian Fiction", choices.getJSONObject(1).getString("name"));
        assertEquals("/category/825/Dystopian-Fiction", choices.getJSONObject(1).getString("path"));
        assertEquals("2", choices.getJSONObject(3).getString("parent"));
        assertEquals("", choices.getJSONObject(3).getString("group"));
    }

    @Test public void childOnlyDirectoryDoesNotInventAParentLink() throws Exception {
        JSONArray choices=CategoryDirectory.parse(Jsoup.parse(
                "<a href='/category/825/Science-Fiction-Dystopian-Fiction'>Science Fiction - Dystopian Fiction</a>"));
        assertEquals(1,choices.length());
        assertEquals("Science Fiction",choices.getJSONObject(0).getString("group"));
        assertEquals("825",choices.getJSONObject(0).getString("id"));
        assertThrows(IOException.class,()->CategoryDirectory.parse(Jsoup.parse("<title>Checking your browser</title>")));
    }

    @Test public void failedOrderedRequestCannotBecomeKeywordOrUnsortedResults() throws Exception {
        NativeCategories source=new NativeCategories(account(),(sent,url)->{throw new IOException("offline");});
        Browse.Request req=new Browse.Request("","/category/123/Science-Fiction","popular",1,20);
        assertThrows(IOException.class,()->new Browse(req).categoryPage(req,source));
        assertThrows(IOException.class,()->NativeCategories.parse(Jsoup.parse(
                "<select name=order><option value=popular selected>Most Popular</option></select>"+CARD),1,"date"));
        assertThrows(IOException.class,()->NativeCategories.parse(Jsoup.parse("<title>Checking your browser</title>"),1,"date"));
    }

    @Test public void authenticatedRequestNeverForwardsSessionToAnotherOrigin() throws Exception {
        var session=account();
        String url="https://z-library.gy/category/825?order=popular&languages%5B%5D=chinese&page=2";
        var outgoing=AccountCatalogPage.request(session,url).request();
        assertEquals(session.cookies(),outgoing.header("Cookie"));
        assertFalse(outgoing.followRedirects());
        assertEquals(url,outgoing.url().toString());
        assertEquals(url.replace("825?", "825/Dystopian-Fiction?"),
                AccountCatalogPage.redirect(url,"/category/825/Dystopian-Fiction?order=date"));
        for(String target:List.of("https://z-library.biz/category/825","https://z-library.qa/category/825",
                "http://z-library.gy/category/825","https://example.invalid/category/825",
                "https://z-library.gy:444/category/825","https://z-library.gy/category/825/../1")) {
            assertThrows(IOException.class,()->AccountCatalogPage.request(session,target));
            assertThrows(IOException.class,()->AccountCatalogPage.redirect(url,target));
        }
        assertThrows(IOException.class,()->AccountCatalogPage.redirect(url,"/category/34"));
        assertThrows(AccountCatalogPage.WebUnavailable.class,()->AccountCatalogPage.redirect(url,"/login?redirectUrl=x"));
    }

    @Test public void categoryContentMustMatchRequestedId() throws Exception {
        var req=new Browse.Request("","/category/825/Dystopian-Fiction","",1,20);
        var other=new NativeCategories(account(),(s,url)->Jsoup.parse(
                "<form id=searchForm action='/category/34/Science-Fiction/s/'></form>"+CARD));
        assertThrows(IOException.class,()->other.load(req,1));
        var same=new NativeCategories(account(),(s,url)->Jsoup.parse(
                "<form id=searchForm action='/category/825/Dystopian-Fiction/s/'></form>"+CARD));
        assertEquals(1,same.load(req,1).books.size());
    }

    @Test public void onlyVerifiedSortAndChineseEditionsReachTheReader() throws Exception {
        String control="<z-dropdown onchange=\"switchSort(event, 'order')\"><label value=popular checked>Most Popular</label>"
                +"<label value=date>Recently Added</label></z-dropdown>";
        String html=control+"<div id=searchResultBox>";
        int i=0;
        for(String lang:List.of("English","Traditional Chinese","Chinese","Japanese","tw","")) {
            html+="<z-bookcard id='"+(++i)+"' language='"+lang+"' title='Book' extension=epub></z-bookcard>";
        }
        var doc=Jsoup.parse(html+"</div><script>var pagerOptions={pagesTotal:1}</script>");
        var req=new Browse.Request("","/category/825/Dystopian-Fiction","popular",1,20,"zh");
        var result=new Browse(req).categoryPage(req,new NativeCategories(account(),(session,url)->doc));
        assertEquals(3,result.books.size());
        assertEquals("2",result.books.get(0).id);
        assertEquals("3",result.books.get(1).id);
        assertEquals("5",result.books.get(2).id);
        assertThrows(IOException.class,()->NativeCategories.parse(doc,1,"date"));
        assertThrows(IOException.class,()->NativeCategories.parse(Jsoup.parse(CARD),1,"popular"));
        assertThrows(IOException.class,()->NativeCategories.parse(
                Jsoup.parse(control.replace("value=popular checked","value=popular").replace("value=date","value=date checked")+CARD),1,"popular"));
    }

    @Test public void publicBookReferenceRequiresConfirmationFromAccountService() throws Exception {
        SourceApi.Book listing=NativeCategories.parse(Jsoup.parse(CARD),1,"").books.get(0);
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
