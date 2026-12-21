package io.foldreader;

import org.json.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

import java.io.*;
import java.nio.file.Files;
import java.util.Collections;
import java.util.zip.*;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.*;

public class FootnotesTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private void entry(ZipOutputStream out,String name,String text) throws IOException {
        out.putNextEntry(new ZipEntry(name));
        out.write(text.getBytes(UTF_8));
        out.closeEntry();
    }

    private File book(String body) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream out=new ZipOutputStream(bytes)) {
            entry(out,"META-INF/container.xml","<container><rootfile full-path='OPS/book.opf'/></container>");
            entry(out,"OPS/book.opf","""
                <package><manifest><item id="intro" href="intro.xhtml"/><item id="chapter" href="text/ch.xhtml"/></manifest>
                <spine><itemref idref="intro"/><itemref idref="chapter"/></spine></package>
                """);
            entry(out,"OPS/intro.xhtml","<p>序</p>");
            entry(out,"OPS/text/ch.xhtml",body);
            entry(out,"OPS/pin.png","image");
            entry(out,"OPS/注 释.xhtml","""
                <ol><li id="fn2"><a href="text/ch.xhtml#ref" role="doc-backlink">↩</a>
                  <strong>潮汐</strong>：海水涨落。<script>danger()</script></li>
                  <li><a name="fn3"></a>第三条</li></ol>
                """);
        }
        String id=Books.add(temp.getRoot(),new ByteArrayInputStream(bytes.toByteArray()),
                "notes.epub","", Collections.emptyList(),f->0);
        return new File(temp.getRoot(),id);
    }

    private String read(File dir,String file) throws Exception {
        return new String(Files.readAllBytes(new File(dir,file).toPath()), UTF_8);
    }

    @Test public void inlineAndLinkedReferencesKeepOriginalOffsetsAcrossUpgrade() throws Exception {
        File dir=book("""
            <p>夜🌙<a epub:type="noteref" href="#fn1"><sup>①</sup></a>来。</p>
            <p>潮<a href="../%E6%B3%A8%20%E9%87%8A.xhtml#fn2" role="doc-noteref">[2]</a>起。
              <a href="../注%20释.xhtml#fn3"><img src="../pin.png"/></a></p>
            <aside id="fn1" epub:type="footnote"><p>夜晚。<a href="#r">↩</a></p></aside>
            """);
        String before=read(dir,"info"), raw=read(dir,"part0")+read(dir,"part1");
        assertEquals(new JSONObject(before).getInt("length"),raw.length());
        String index=read(dir,"notes");
        JSONArray notes=new JSONArray(index);
        assertEquals(index,3,notes.length());
        assertEquals("夜晚。",notes.getJSONObject(0).getString("text"));
        assertEquals("OPS/注 释.xhtml#fn2",notes.getJSONObject(1).getString("target"));
        assertEquals("潮汐：海水涨落。",notes.getJSONObject(1).getString("text"));
        assertEquals("第三条",notes.getJSONObject(2).getString("text"));
        for(int i=0;i<notes.length();i++) {
            JSONObject n=notes.getJSONObject(i);
            assertTrue(raw.startsWith(n.getString("mark"),n.getInt("at")));
        }
        Files.delete(new File(dir,"notes").toPath());
        try (InputStream upgraded=Books.notes(dir)) {
            assertEquals(index,new String(upgraded.readAllBytes(),UTF_8));
        }
        assertEquals(before,read(dir,"info"));
        assertEquals(raw,read(dir,"part0")+read(dir,"part1"));
    }

    @Test public void ordinaryLinksAndMissingNotesStayPlainText() throws Exception {
        File dir=book("""
            <p><a href="#chapter">下一章</a><a href="#missing">①</a>
            <a href="https://example.org/x#fn2">[2]</a>
            <a href="bad%#note1">[3]</a></p><h2 id="chapter">下一章</h2>
            """);
        assertEquals("[]",read(dir,"notes"));
        assertTrue(read(dir,"part1").contains("①"));
    }

    @Test public void offsetsCountEarlierFragments() throws Exception {
        File dir=book("<p>"+"字".repeat(17000)+"<sup><a href='#fn1'>1</a></sup></p><p id='fn1'>解释</p>");
        assertEquals(17001,new JSONArray(read(dir,"notes")).getJSONObject(0).getInt("at"));
    }
}
