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

    @Test public void accountPaginationAndCategoryMetadataSurviveDetails() throws Exception {
        SourceApi.Session session=new SourceApi.Session("z-library.gy","1","example_key");
        SourceApi api=new SourceApi((host,path,form,account)->{
            assertSame(session,account);
            if (path.startsWith("book/1/")) return new JSONObject().put("book",book(1));
            return new JSONObject().put("books",new JSONArray().put(book(1)
                    .put("categories",new JSONObject().put("825","Science Fiction - Dystopian Fiction"))))
                    .put("pagination",new JSONObject().put("total_pages",2).put("total_items",75).put("limit",50));
        });
        assertTrue(api.searchPage(session,"山水",1,"popular").more);
        Browse.Page last=api.searchPage(session,"山水",2,"popular");
        assertFalse(last.more);
        SourceApi.Book result=api.details(session,last.books.get(0));
        assertEquals(Set.of("825"),result.categoryIds);
        assertEquals(List.of("Science Fiction - Dystopian Fiction"),result.tags);
        assertFalse(result.display(true).has("categoryIds"));
    }

    @Test public void categoryIsMetadataOnlyUntilVerifiedByAccount() throws Exception {
        SourceApi.Session session=new SourceApi.Session("z-library.gy","1","example_key");
        String html="""
            <div id="searchResultBox">
              <z-bookcard id="5" isbn="9781234567890" filesize="2 MB" extension="EPUB">
                <div slot="title">山水</div><div slot="author">林</div>
                <img src="http://example.invalid/untrusted">
              </z-bookcard>
            </div><div class="pagination"><span class="active">2</span></div><a rel="next"></a>
            """;
        Browse.Page page=NativeCategories.parse(Jsoup.parse(html),2,"");
        assertTrue(page.more);
        assertThrows(IOException.class,()->NativeCategories.parse(Jsoup.parse(html),1,""));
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
        assertThrows(IllegalArgumentException.class,()->new Browse.Request("艺术","art","date",1,20));
        assertThrows(IllegalArgumentException.class,()->new Browse.Request("山水","","unknown",1,20));
        Browse cursor=new Browse(request(1,10));
        assertThrows(IOException.class,()->cursor.read(request(100,10),n->range(1,1,true)));
        assertThrows(IOException.class,()->cursor.read(request(1,10),n->{
            assertTrue(n<=4);
            return new Browse.Page(List.of(new SourceApi.Book(book(n).put("extension","djvu"))),true);
        }));
    }

    @Test public void chinesePreferenceIsStableAndDoesNotHideOtherLanguages() throws Exception {
        Browse.Request q=new Browse.Request("","/category/124/History","",1,20,"prefer");
        List<SourceApi.Book> rows=new ArrayList<>();
        for (String name:List.of("English","Chinese","Japanese","zh-Hant","繁體中文","Chinese Simplified"))
            rows.add(new SourceApi.Book(book(rows.size()+1).put("language",name)));
        Browse.Page page=new Browse(q).read(q,n->new Browse.Page(rows,false));
        List<String> ids=new ArrayList<>();
        for (SourceApi.Book b:page.books) ids.add(b.id);
        assertEquals(List.of("2","4","5","6","1","3"),ids);
        assertFalse(page.more);
        assertThrows(IllegalArgumentException.class,()->new Browse.Request("","/category/124/History","",1,20,"bad"));
    }

    @Test public void strictLanguagePagesResumeAfterSparseOrEmptyChunks() throws Exception {
        Browse.Request first=new Browse.Request("","/category/124/History","",1,10,"zh");
        Browse.Request second=new Browse.Request("","/category/124/History","",2,10,"zh");
        Browse.Request third=new Browse.Request("","/category/124/History","",3,10,"zh");
        Browse cursor=new Browse(first);
        List<Integer> calls=new ArrayList<>();
        Browse.Loader loader=n->{
            calls.add(n);
            String lang=n==3||n==9?"Chinese":"English";
            return new Browse.Page(List.of(new SourceApi.Book(book(n).put("language",lang))),n<9);
        };
        Browse.Page result=cursor.read(first,loader);
        assertEquals(1,result.books.size());
        assertEquals("3",result.books.get(0).id);
        assertTrue(result.more);
        Browse.Page empty=cursor.read(second,loader);
        assertTrue(empty.books.isEmpty());
        assertTrue(empty.more);
        assertEquals(8,calls.size());
        assertEquals("3",cursor.read(first,loader).books.get(0).id);
        Browse.Page last=cursor.read(third,loader);
        assertFalse(last.more);
        assertEquals("9",last.books.get(0).id);
        assertTrue(cursor.read(second,loader).more);
        assertEquals(2,cursor.read(new Browse.Request("","/category/124/History","",1,20,"zh"),loader).books.size());
        assertEquals(9,calls.size());
    }

    @Test public void editionLookupHandlesSeveralIsbnsAndKeepsTheRightLanguage() throws Exception {
        SourceApi.Session session=new SourceApi.Session("z-library.gy","1","example_key");
        JSONObject item=book(5).put("language","Chinese").put("isbn","9787536692930");
        item.remove("hash");
        SourceApi.Book listing=new SourceApi.Book(item);
        SourceApi api=new SourceApi((host,path,form,account)->{
            assertEquals("9787536692930",form.get("message"));
            JSONArray variants=new JSONArray()
                    .put(book(1).put("isbn","9787536692930").put("language","English"))
                    .put(book(2).put("isbn","9787536692930").put("extension","pdf"))
                    .put(book(3).put("isbn",new JSONArray().put("9781234567890").put("978-7-5366-9293-0")).put("language","zh-CN"));
            return new JSONObject().put("books",variants);
        });
        assertEquals("3",api.resolve(session,listing).id);
    }

    @Test public void shorterTitleIsOnlyAQueryHint() throws Exception {
        SourceApi.Session session=new SourceApi.Session("z-library.gy","1","example_key");
        JSONObject item=book(12).put("title","山水：卷一").put("author","林 (Lin)");
        item.remove("hash");
        SourceApi.Book listing=new SourceApi.Book(item);
        SourceApi api=new SourceApi((host,path,form,account)->{
            JSONArray rows=new JSONArray().put(book(10).put("title","山水：卷二"));
            if (form.get("message").equals("山水")) rows.put(book(13).put("title","山水：卷一"));
            return new JSONObject().put("books",rows);
        });
        assertEquals("13",api.resolve(session,listing).id);
    }

    @Test public void queryFilterIsSentWithOrderAndPage() throws Exception {
        SourceApi.Session session=new SourceApi.Session("z-library.gy","1","example_key");
        SourceApi api=new SourceApi((host,path,form,account)->{
            assertFalse(form.containsKey("languages"));
            assertEquals("chinese",form.get("languages[0]"));
            assertEquals("traditional chinese",form.get("languages[1]"));
            assertEquals("date",form.get("order"));
            assertEquals("3",form.get("page"));
            return new JSONObject().put("books",new JSONArray());
        });
        Browse.Request q=new Browse.Request("山水","","date",3,10,"zh");
        assertFalse(api.searchPage(session,q.query,q.page,q.order,q.apiLanguage()).more);
    }
}
