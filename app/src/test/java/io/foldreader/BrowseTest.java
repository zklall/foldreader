package io.foldreader;

import java.io.IOException;
import java.util.*;
import org.json.*;
import org.jsoup.Jsoup;
import org.junit.Test;
import static org.junit.Assert.*;

public class BrowseTest {
    private static Browse.Request request(int page,int limit) {
        return new Browse.Request("山水","","popular",page,limit);
    }

    private static JSONObject book(int id) throws Exception {
        return new JSONObject().put("id",id).put("hash","example")
                .put("extension","epub").put("title","山水").put("author","林");
    }

    private static Browse.Page range(int first,int last,boolean more) throws Exception {
        List<SourceApi.Book> books=new ArrayList<>();
        for (int i=first;i<=last;i++) books.add(new SourceApi.Book(book(i)));
        return new Browse.Page(books,more);
    }

    @Test public void deduplicatesAndRefillsAcrossPagesAndRecoversFromNetworkFailure() throws Exception {
        Browse cursor=new Browse(request(1,10));
        List<Integer> calls=new ArrayList<>();
        Browse.Loader loader=n->{
            calls.add(n);
            if (n==1) {
                Browse.Page first=range(1,8,true);
                first.books.add(new SourceApi.Book(book(100).put("extension","mobi")));
                return first;
            }
            if (calls.size()==2) throw new IOException("offline");
            return n==2 ? range(8,15,true) : range(15,24,false);
        };
        assertThrows(IOException.class,()->cursor.read(request(1,10),loader));
        for (int i=1;i<=3;i++) {
            Browse.Page result=cursor.read(request(i,10),loader);
            assertEquals(i==3?4:10,result.books.size());
            assertEquals(i<3,result.more);
            for (int j=0;j<result.books.size();j++)
                assertEquals(Integer.toString((i-1)*10+j+1),result.books.get(j).id);
        }
        assertEquals(20,cursor.read(request(1,20),loader).books.size());
        assertEquals(24,cursor.read(request(1,50),loader).books.size());
        assertEquals("11",cursor.read(request(2,10),loader).books.get(0).id);
        assertEquals(Arrays.asList(1,2,2,3),calls);
    }

    @Test public void usesSourceOrderAndContinuesShortPagesWithoutMetadata() throws Exception {
        SourceApi.Session session=new SourceApi.Session("z-library.gy","1","example_key");
        SourceApi api=new SourceApi((host,path,form,account)->{
            assertSame(session,account);
            assertEquals("book/search",path);
            assertEquals("山水",form.get("message"));
            assertEquals("popular",form.get("order"));
            assertEquals("epub",form.get("extensions[0]"));
            int n=Integer.parseInt(form.get("page"));
            assertTrue(n<=3);
            JSONArray items=new JSONArray();
            // Simulate a source that caps the response at five and repeats the last page.
            for (int i=1;i<=5;i++) items.put(book(i+(n==1?0:5)));
            return new JSONObject().put("books",items);
        });
        Browse cursor=new Browse(request(1,10));
        Browse.Page page=cursor.read(request(1,10),n->api.searchPage(session,"山水",n,"popular"));
        assertEquals(10,page.books.size());
        assertFalse(page.more);
    }

    @Test public void honorsExplicitPagination() throws Exception {
        SourceApi.Session session=new SourceApi.Session("z-library.gy","1","example_key");
        SourceApi api=new SourceApi((host,path,form,account)->{
            assertEquals("date",form.get("order"));
            return new JSONObject().put("books",new JSONArray().put(book(1)))
                    .put("pagination",new JSONObject().put("totalPages",3));
        });
        assertTrue(api.searchPage(session,"山水",2,"date").more);
        assertFalse(api.searchPage(session,"山水",3,"date").more);
    }

    @Test public void categoryIsMetadataOnlyUntilVerifiedByAccount() throws Exception {
        SourceApi.Session session=new SourceApi.Session("z-library.gy","1","example_key");
        String html="""
            <div id="searchResultBox">
              <div class="resItemBoxBooks" data-book_id="5">
                <h3 itemprop="name">山水</h3><a itemprop="author">林</a>
                <div data-isbn="9781234567890"></div>
                <img class="cover" data-src="https://example.invalid/untrusted">
                <div class="property__file"><span class="property_value">EPUB, 2 MB</span></div>
              </div>
            </div><span class="page-item" aria-current="page">2</span><a rel="next"></a>
            """;
        Browse.Page page=Browse.parseCategory(Jsoup.parse(html),2);
        assertTrue(page.more);
        assertThrows(IOException.class,()->Browse.parseCategory(Jsoup.parse(html),1));
        SourceApi.Book listing=page.books.get(0);
        assertTrue(listing.readable());
        assertFalse(listing.supported());
        assertEquals("",listing.cover);
        assertEquals("2 MB",listing.size);
        assertFalse(listing.display(false).getBoolean("resolved"));
        JSONObject wrong=book(5).put("isbn","9781234567891");
        SourceApi mismatch=new SourceApi((h,p,f,s)->new JSONObject().put("books",new JSONArray().put(wrong)));
        assertThrows(IOException.class,()->mismatch.resolve(session,listing));
        SourceApi match=new SourceApi((h,p,f,s)->{
            assertEquals("9781234567890",f.get("message"));
            return new JSONObject().put("books",new JSONArray().put(wrong)
                    .put(book(6).put("isbn","978-1234567890")));
        });
        SourceApi.Book resolved=match.resolve(session,listing);
        assertEquals("6",resolved.id);
        assertTrue(resolved.supported());
        assertFalse(resolved.display(true).has("hash"));
    }

    @Test public void invalidOrUnboundedRequestsAreRejected() throws Exception {
        assertThrows(IllegalArgumentException.class,()->request(-1,10));
        assertThrows(IllegalArgumentException.class,()->request(1,999));
        assertThrows(IllegalArgumentException.class,()->new Browse.Request("","../","",1,20));
        assertThrows(IllegalArgumentException.class,()->new Browse.Request("","art","date",1,20));
        assertThrows(IllegalArgumentException.class,()->new Browse.Request("山水","","unknown",1,20));
        Browse cursor=new Browse(request(1,10));
        assertThrows(IOException.class,()->cursor.read(request(100,10),n->range(1,1,true)));
        assertThrows(IOException.class,()->cursor.read(request(1,10),n->{
            assertTrue(n<=4);
            return new Browse.Page(List.of(new SourceApi.Book(book(n).put("extension","djvu"))),true);
        }));
    }
}
