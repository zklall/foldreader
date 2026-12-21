package io.foldreader;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.*;

public class SourceApiTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private static final String HOST = "z-library.gy";
    private static final String LOGIN = "{\"success\":1,\"user\":{\"id\":42,\"remix_userkey\":\"example_key_9876\"}}";

    @Test public void profileSearchAndFileAreBoundToOneSession() throws Exception {
        List<String> calls = new ArrayList<>();
        SourceApi api = new SourceApi((host,path,form,s) -> {
            calls.add(path);
            assertEquals(HOST,host);
            if (path.equals("user/login")) {
                assertNull(s);
                assertEquals("reader@example.invalid",form.get("email"));
                assertEquals("a & + b",form.get("password"));
                return SourceApi.response(200,LOGIN,path);
            }
            assertEquals("remix_userid=42; remix_userkey=example_key_9876",s.cookies());
            if (path.equals("user/profile")) return new JSONObject("{\"user\":{\"id\":\"42\"}}");
            if (path.equals("book/search")) {
                assertEquals("测试书",form.get("message"));
                assertFalse(form.containsKey("password"));
                return new JSONObject("""
                    {"books":[{"title":"测试书","author":"例","extension":"TXT","id":5,"hash":"abc42","tags":["科幻"]},
                              {"id":2,"hash":"../unsafe","extension":"epub","title":"bad"}]}
                    """);
            }
            assertEquals("book/5/abc42/file",path);
            return new JSONObject("{\"file\":{\"downloadLink\":\"https://files.example.invalid/book.txt\"}}");
        });
        SourceApi.Session session=api.login(HOST,"reader@example.invalid","a & + b");
        List<SourceApi.Book> books=api.search(session,"测试书");
        assertEquals(1,books.size());
        SourceApi.Book book=books.get(0);
        assertEquals("https://files.example.invalid/book.txt",api.file(session,book));
        assertEquals(Arrays.asList("user/login","user/profile","book/search","book/5/abc42/file"),calls);
        String body="测试书正文第一章。";
        SourceApi.Importer importer=(in,name,mime,tags)->Books.add(tmp.getRoot(),in,name,mime,tags,file->0);
        String id=SourceApi.importBody(new ByteArrayInputStream(body.getBytes(UTF_8)),"text/plain",book,importer);
        File saved=new File(tmp.getRoot(),id);
        assertEquals(body,new String(Files.readAllBytes(new File(saved,"part0").toPath()),UTF_8));
        String metadata = new String(Files.readAllBytes(new File(saved,"info").toPath()),UTF_8);
        assertEquals("科幻",new JSONObject(metadata).getJSONArray("sourceTags").getString(0));
        for (String type : new String[]{"text/html","application/json"})
            assertThrows(IOException.class,()->SourceApi.importBody(new ByteArrayInputStream(body.getBytes(UTF_8)),type,book,importer));
    }

    @Test public void reportActualBytesAndFinishBeforeImportWithOrWithoutLength() throws Exception {
        byte[] text="一叶小舟，渡过青山。".getBytes(UTF_8);
        for (long size : new long[]{text.length,-1}) {
            List<Long> counts=new ArrayList<>();
            List<Boolean> done=new ArrayList<>();
            InputStream in=SourceApi.track(new ByteArrayInputStream(text),size,(n,total,end)->{
                assertEquals(size,total);
                counts.add(n);
                done.add(end);
            });
            assertEquals(text[0]&255,in.read());
            byte[] rest=new byte[text.length];
            assertEquals(text.length-1,in.read(rest));
            assertEquals(-1,in.read(rest));
            assertEquals(-1,in.read());
            assertEquals(Long.valueOf(0),counts.get(0));
            assertEquals(Long.valueOf(1),counts.get(1));
            assertEquals(Long.valueOf(text.length),counts.get(counts.size()-1));
            assertTrue(done.get(done.size()-1));
            assertEquals(1,Collections.frequency(done,true));
        }
    }

    @Test public void truncatedDownloadNeverReachesShelf() throws Exception {
        byte[] data="只收到部分正文".getBytes(UTF_8);
        List<Long> received=new ArrayList<>();
        InputStream in=SourceApi.track(new ByteArrayInputStream(data),data.length+20,(n,total,end)->{
            assertFalse(end);
            received.add(n);
        });
        assertThrows(IOException.class,()->Books.add(tmp.getRoot(),in,"test.txt","text/plain",
                Collections.emptyList(),file->0));
        assertEquals(Arrays.asList(0L,(long)data.length),received);
        assertEquals(0,tmp.getRoot().list().length);
    }

    @Test public void noLoginToArbitraryHostOrSecondAttemptAfterRejection() throws Exception {
        List<String> sent=new ArrayList<>();
        SourceApi api=new SourceApi((host,path,form,session)->{
            sent.add(host);
            if (path.equals("info")) {
                assertNull(form);assertNull(session);
                if (host.equals(HOST)) throw new SourceApi.Unavailable();
                return new JSONObject("{\"service\":{},\"books\":[]}");
            }
            throw new SourceApi.Rejected("登录未通过");
        });
        assertThrows(IOException.class,()->api.login("wrong.invalid","x","y"));
        assertTrue(sent.isEmpty());
        String host=api.available("");
        assertEquals("z-library.qa",host);
        assertThrows(SourceApi.Rejected.class,()->api.login(host,"x","y"));
        assertEquals(Arrays.asList(HOST,host,host),sent);
        sent.clear();
        assertEquals("z-library.qa", api.available(HOST));
        assertEquals(Collections.singletonList("z-library.qa"),sent);
    }

    @Test public void rejectUnverifiedOrCrossAccountSession() {
        SourceApi api=new SourceApi((h,p,f,s)->p.equals("user/login")?new JSONObject(LOGIN):
                new JSONObject("{\"user\":{\"id\":43}}"));
        assertThrows(SourceApi.Rejected.class,()->api.login(HOST,"test@example.invalid","sample"));
        assertThrows(IOException.class,()->new SourceApi.Session(HOST,"42","bad;cookie=abc"));
        assertThrows(IOException.class,()->new SourceApi.Session("evil.invalid","42","example_key_9876"));
    }

    @Test public void htmlRedirectAndServiceErrorsCannotSucceed() {
        for (int status : new int[]{200,307,503,517})
            assertThrows(SourceApi.Unavailable.class,()->SourceApi.response(status,"<html>Checking your browser</html>","info"));
        for (int status : new int[]{401,403,429})
            assertThrows(IOException.class,()->SourceApi.response(status,LOGIN,"user/login"));
        assertThrows(SourceApi.Rejected.class,()->SourceApi.response(400,
                "{\"success\":0,\"error\":\"Access denied\"}","book/search"));
        assertThrows(SourceApi.Rejected.class,()->SourceApi.response(200,
                "{\"success\":0,\"error\":\"bad password\"}","user/login"));
    }
    @Test public void openingDetailsNeverRequestsAFileOrExposesPrivateFields() throws Exception {
        List<String> requested = new ArrayList<>();
        SourceApi api = new SourceApi((host,path,form,session) -> {
            requested.add(path);
            assertNull(form);
            return new JSONObject("""
                {"book":{"id":8,"title":"暮色","description":"<p>简介</p><script>ignored()</script>",
                         "publisher":"文艺出版社","year":2021,"pages":328,"language":"Chinese",
                         "tags":["文学","随笔"],"cover":"https://images.example.invalid/a.jpg"}}
                """);
        });
        SourceApi.Book item = new SourceApi.Book(new JSONObject("""
                {"id":8,"hash":"privatehash","title":"暮色","extension":"epub","author":"李明",
                 "filesizeString":"1.5 MB","categories":[{"name":"文学"}]}
                """));
        SourceApi.Session session = new SourceApi.Session(HOST,"42","example_key_9876");
        SourceApi.Book enriched = api.details(session,item);
        assertEquals(Collections.singletonList("book/8/privatehash"),requested);
        JSONObject display = enriched.display(true);
        assertEquals("简介",display.getString("description"));
        assertEquals("李明", display.getString("author"));
        assertEquals("1.5 MB", display.getString("size"));
        assertEquals("328",display.getString("pages"));
        assertEquals("EPUB",display.getString("format"));
        assertEquals(Arrays.asList("文学","随笔"),enriched.tags);
        assertTrue(display.getBoolean("cover"));
        assertFalse(display.toString().contains("images.example.invalid"));
        assertFalse(display.toString().contains("privatehash"));
        assertFalse(item.display(false).has("description"));
        SourceApi wrong = new SourceApi((h,p,f,t) -> new JSONObject().put("book",new JSONObject().put("id",9)));
        assertThrows(IOException.class, () -> wrong.details(session,item));
    }
}
