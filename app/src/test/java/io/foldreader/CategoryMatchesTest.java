package io.foldreader;

import org.json.*;
import org.junit.Test;
import java.util.*;
import java.io.*;
import static org.junit.Assert.*;

public class CategoryMatchesTest {
    private final CategoryMatches directory=new CategoryMatches(()->new FileInputStream("src/main/assets/categories.js"));

    private static Browse.Request request(String id,int page) {
        return new Browse.Request("","/category/"+id,"popular",page,10,"zh");
    }

    private static JSONObject book(int id, String category, String lang) throws Exception {
        return new JSONObject().put("id",id).put("title","科幻").put("hash","example")
                .put("extension","epub").put("language",lang)
                .put("categories",new JSONObject().put(category,"科幻"));
    }

    @Test public void acceptsOnlyPublishedCategoryIds() throws Exception {
        var parent=directory.lookup(request("34",1));
        var child=directory.lookup(request("825",1));
        assertEquals("科幻",parent.term);
        assertEquals("反乌托邦小说",child.term);
        assertTrue(parent.ids.containsAll(Set.of("34","825","575")));
        assertEquals(Set.of("825"),child.ids);
        assertFalse(child.contains(new SourceApi.Book(book(1,"34","Chinese"))));
        assertFalse(parent.contains(new SourceApi.Book(book(2,"14","Chinese"))));
        assertFalse(parent.contains(new SourceApi.Book(book(3,"34","Chinese").put("categories",new JSONArray().put("科幻")))));
        assertThrows(IOException.class,()->directory.lookup(request("9999999",1)));
    }

    @Test public void noUnrelatedEditionsOrReorderingOnSparsePages() throws Exception {
        var session=new SourceApi.Session("z-library.gy","1","example_key");
        List<Integer> pages=new ArrayList<>();
        var api=new SourceApi((host,path,form,s)->{
            assertSame(session,s);
            assertEquals(session.host,host);
            assertEquals("book/search",path);
            assertEquals("科幻",form.get("message"));
            assertEquals("popular",form.get("order"));
            assertEquals("chinese",form.get("languages[0]"));
            int n=Integer.parseInt(form.get("page"));
            pages.add(n);
            return new JSONObject().put("books",new JSONArray().put(book(100-n,"825","Traditional Chinese"))
                    .put(book(101-n,"825","Traditional Chinese")).put(book(200+n,"14","Chinese"))
                    .put(book(300+n,"34","English"))).put("pagination",new JSONObject().put("total_pages",3));
        });
        var web=new NativeCategories(session,(s,url)->{
            assertTrue(pages.isEmpty());
            throw new AccountCatalogPage.WebUnavailable("网页不可用");
        });
        var cursor=new Browse(request("34",1));
        var first=cursor.search(request("34",1),api,session,directory,web);
        assertTrue(cursor.matchedSubset());
        assertTrue(first.more);
        assertEquals(List.of("99","100","98"),first.books.stream().map(b->b.id).toList());
        var last=cursor.search(request("34",2),api,session,directory,web);
        assertEquals("97",last.books.get(0).id);
        assertEquals(1,last.books.size());
        assertFalse(last.more);
        assertEquals(first.books,cursor.search(request("34",1),api,session,directory,web).books);
        assertEquals(List.of(1,2,3),pages);
    }

    @Test public void neverMaskExpiredSessionOrRateLimit() throws Exception {
        var session=new SourceApi.Session("z-library.gy","1","example_key");
        var api=new SourceApi((host,path,form,s)->{throw new AssertionError("Unexpected API request");});
        var q=request("34",1);
        for (IOException failure:List.of(new SourceApi.Rejected("请重新登录"),new IOException("请求受限"))) {
            var cursor=new Browse(q);
            var web=new NativeCategories(session,(s,url)->{throw failure;});
            assertSame(failure,assertThrows(IOException.class,()->cursor.search(q,api,session,directory,web)));
            assertFalse(cursor.matchedSubset());
        }
    }
}
