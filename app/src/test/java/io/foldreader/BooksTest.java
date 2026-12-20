package io.foldreader;

import org.json.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.zip.*;

import static java.nio.charset.StandardCharsets.UTF_8;

public class BooksTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private File ingest(byte[] bytes, String name) throws Exception {
        String id = Books.add(temp.getRoot(),new ByteArrayInputStream(bytes),name,"",java.util.Collections.emptyList(),file->8);
        return new File(temp.getRoot(),id);
    }
    private void entry(ZipOutputStream zip,String name,String value) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(value.getBytes(UTF_8));
        zip.closeEntry();
    }

    @Test public void epubSpineOrderMetadataImagesAndInertText() throws Exception {
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        try(ZipOutputStream zip = new ZipOutputStream(stream)) {
            entry(zip,"META-INF/container.xml","<container><rootfile full-path='OPS/book.opf'/></container>");
            entry(zip,"OPS/book.opf","""
              <package><metadata><dc:title>山</dc:title><dc:creator>林</dc:creator><dc:subject>地理</dc:subject></metadata>
              <manifest><item id="second" href="text/b.xhtml"/><item id="first" href="text/a%20b.xhtml"/></manifest>
              <spine><itemref idref="first"/><itemref idref="second"/></spine></package>
              """);
            entry(zip,"OPS/text/a b.xhtml","<h2>开篇</h2><script>bad()</script><p>正文</p><img src='../cover.png'/>");
            entry(zip,"OPS/text/b.xhtml","<p>后记</p>");
            entry(zip,"OPS/cover.png","test image");
        }
        File dir=ingest(stream.toByteArray(),"book.epub");
        JSONObject b=new JSONObject(new String(Files.readAllBytes(new File(dir,"info").toPath()),UTF_8));
        assertEquals("山",b.getString("title"));
        assertEquals("林",b.getString("author"));
        assertEquals("地理",b.getJSONArray("tags").get(0));
        assertEquals("开篇\n正文\n[[image0]]",new String(Files.readAllBytes(new File(dir,"part0").toPath()),UTF_8));
        assertEquals("后记",new String(Files.readAllBytes(new File(dir,"part1").toPath()),UTF_8));
        assertTrue(new File(dir,"image0").isFile());
    }
    @Test public void dedupAndChineseText() throws Exception {
        byte[] bytes="离线阅读测试".getBytes(Charset.forName("GB18030"));
        File a=ingest(bytes,"demo.txt");
        assertEquals(a,ingest(bytes,"again.txt"));
        assertEquals("离线阅读测试",new String(Files.readAllBytes(new File(a,"part0").toPath()),UTF_8));
        Books.remove(a);
        assertFalse(a.exists());
    }
    @Test public void rejectBadFilesAndCleanUp() {
        assertThrows(IOException.class,()->ingest("<html>Login required".getBytes(UTF_8),"fake.txt"));
        assertThrows(IOException.class,()->ingest("PK error".getBytes(UTF_8),"missing.epub"));
        assertEquals(0,temp.getRoot().list().length);
    }
    @Test public void downloadAddsSubjectsToExistingBookWithoutLosingData() throws Exception {
        byte[] text = "我的书籍测试".getBytes(UTF_8);
        File folder = ingest(text,"旧书名.txt");
        java.util.List<String> labels = SourceActivity.parseSubjects(
                "[\"科幻\",\"科幻\",\"<b>\",null,\"Science fiction\"]");
        assertEquals(2,labels.size());
        Books.add(temp.getRoot(),new ByteArrayInputStream(text),"new.txt","",labels,file->8);
        ingest(text,"again.txt");
        JSONObject meta=new JSONObject(new String(Files.readAllBytes(new File(folder,"info").toPath()),UTF_8));
        assertEquals("旧书名",meta.getString("title"));
        assertEquals("科幻",meta.getJSONArray("sourceTags").getString(0));
        assertEquals("Science fiction",meta.getJSONArray("sourceTags").getString(1));
        assertTrue(SourceActivity.parseSubjects("invalid").isEmpty());
    }
    @Test public void safeDownloadUrl(){
        assertTrue(SourceActivity.secure("https://example.org/d/2"));
        assertFalse(SourceActivity.secure("http://example.org/d/2"));
        assertFalse(SourceActivity.secure("https://example.org@other.org/"));
        assertFalse(SourceActivity.secure("file:///data/"));
    }
    @Test public void pagedPdfMetadata() throws Exception {
        File dir=ingest("%PDF-1.7".getBytes(UTF_8),"sample.pdf");
        JSONObject b=new JSONObject(new String(Files.readAllBytes(new File(dir,"info").toPath()),UTF_8));
        assertEquals(8,b.getInt("pages"));
    }
}
