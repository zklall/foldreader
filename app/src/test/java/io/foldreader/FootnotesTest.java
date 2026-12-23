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
            entry(out,"OPS/titles.css","""
                h2 { font-size:1.5em; text-align:center; font-weight:normal; margin:2em 0; }
                .h21 { font-size:1.3em; padding-top:6em; background:url(ignored.png); }
                .calibre4 { font-size:1.375em; font-weight:bold; text-align:center; margin:1em 0; }
                .contenttitle1 { font-size:1.66667em; font-weight:800; text-align:center; margin:1em 0; line-height:1.5em; }
                """);
            entry(out,"OPS/book.css","/* spacer */ .break {margin-bottom: 30pt}");
            entry(out,"OPS/glyph.svg","<svg><text>姦</text></svg>");
            entry(out,"OPS/chart.svg","<svg><text>甲</text><text>乙</text></svg>");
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

    private void checkGap(File dir,String target,int lines,double em) throws Exception {
        String raw=read(dir,"part0")+read(dir,"part1");
        int at=raw.indexOf(target);
        assertTrue(target,at>0);
        JSONArray refs=new JSONArray(read(dir,Books.INDEX));
        for(int i=0;i<refs.length();i++){
            JSONObject ref=refs.getJSONObject(i);
            if(ref.has("gap") && ref.getInt("at")==at){
                assertEquals(target,lines,ref.getInt("gap"));
                assertEquals(target,em,ref.getDouble("em"),.01);
                return;
            }
        }
        fail(target+" missing at "+at+" in "+refs);
    }

    @Test public void intentionalWhitespaceSurvivesWithoutChangingSourceOrNoteOffsets() throws Exception {
        File dir=book("""
             <div><p>开头🌙</p>

                 <p>普通段落<br/></p></div>
             <p></p><p>&nbsp;</p><p>　</p>
             <p>另一天<a href='#fn1'>①</a></p>
             <p><br/></p>
             <p>下雨<br/>小雨<br/><br/>天晴<br/> <br/><br/>夜里</p>
             <p id='fn1'>说明</p>
             """);
        JSONArray index=new JSONArray(read(dir,Books.INDEX));
        assertEquals(index.toString(),5,index.length());
        checkGap(dir,"另一天",3,0);
        checkGap(dir,"下雨",1,0);
        checkGap(dir,"天晴",1,0);
        checkGap(dir,"夜里",2,0);
        String raw=read(dir,"part0")+read(dir,"part1");
        assertEquals(raw.indexOf('①'),index.getJSONObject(0).getInt("at"));
        assertEquals("说明",index.getJSONObject(0).getString("text"));
        assertFalse(raw.contains("\n\n"));
    }

    @Test public void localStyleRulesAndEmptySpacersSetMinimumDistance() throws Exception {
        File dir=book("""
             <head>
               <link rel="stylesheet" href="../book.css"/>
               <link rel="stylesheet" href="https://example.invalid/remote.css"/>
               <style>p.scene, .after { margin: 3em 0 0; padding:0; } .tiny { margin-top: .5em; }</style>
             </head>
             <body>
               <p>一</p><p class="tiny">常规</p>
               <p class="scene">三</p>
               <p style="padding-top: 32px">四</p>
               <p class="break">五</p><p>六</p>
               <div style="height:4em"></div><p>七</p>
               <p class="scene" style="margin:0">八</p>
             </body>
             """);
        JSONArray index=new JSONArray(read(dir,Books.INDEX));
        assertEquals(index.toString(),4,index.length());
        checkGap(dir,"三",0,3);
        checkGap(dir,"四",0,2);
        checkGap(dir,"六",0,2.5);
        checkGap(dir,"七",0,4);
    }

    @Test public void upgradeRebuildsSpacingWithoutChangingAnyStoredTextOrMetadata() throws Exception {
        File dir=book("<p>开篇</p><p></p><p>重逢<img alt='姦' src='missing.svg'/><a href='#fn1'>①</a></p><p id='fn1'>注释</p>");
        String before=read(dir,"info"), raw=read(dir,"part1");
        JSONArray current=new JSONArray(read(dir,Books.INDEX));
        assertEquals(3,current.length());
        current.remove(2);
        Files.write(new File(dir,"annotations").toPath(),current.toString().getBytes(UTF_8));
        Files.delete(new File(dir,Books.INDEX).toPath());
        try (InputStream rebuilt=Books.notes(dir)) {
            assertEquals(3,new JSONArray(new String(rebuilt.readAllBytes(),UTF_8)).length());
        }
        checkGap(dir,"重逢",1,0);
        assertEquals(before,read(dir,"info"));
        assertEquals(raw,read(dir,"part1"));
        Files.delete(new File(dir,Books.INDEX).toPath());
        Files.delete(new File(dir,"source").toPath());
        try (InputStream legacy=Books.notes(dir)) {
            assertEquals(current.toString(),new String(legacy.readAllBytes(),UTF_8));
        }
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
        String index=read(dir,Books.INDEX);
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
        Files.move(new File(dir,Books.INDEX).toPath(),new File(dir,"notes").toPath());
        try (InputStream upgraded=Books.notes(dir)) {
            assertEquals(index,new String(upgraded.readAllBytes(),UTF_8));
        }
        assertEquals(before,read(dir,"info"));
        assertEquals(raw,read(dir,"part0")+read(dir,"part1"));
    }

    @Test public void preservesSourceChapterTypographyAndLeavesBodyUntouched() throws Exception {
        File dir=book("""
            <head><link rel="stylesheet" href="../titles.css"/></head>
            <body><h2 class="h21"><span>第十章</span></h2>
            <p>第一段。</p><p>第二段。</p>
            <h1 class="calibre4">第十一章</h1><p>第三段。</p>
            <p class="contenttitle1"><a id="chapter12"></a>第十二章</p><p>第四段。</p>
            <p>第十三章的故事还没开始。</p></body>
            """);
        String text=read(dir,"part0")+read(dir,"part1");
        JSONArray index=new JSONArray(read(dir,Books.INDEX));
        assertEquals(index.toString(),3,index.length());
        String[] titles={"第十章","第十一章","第十二章"};
        int[] level={2,1,2}, weight={400,700,800};
        double[] scale={1.3,1.375,1.66667}, top={8,1,1}, bottom={2,1,1};
        for(int i=0;i<titles.length;i++) {
            JSONObject h=index.getJSONObject(i);
            assertEquals(text.indexOf(titles[i]),h.getInt("at"));
            assertEquals(level[i],h.getInt("heading"));
            assertEquals(scale[i],h.getDouble("scale"),.00001);
            assertEquals(weight[i],h.getInt("weight"));
            assertEquals("center",h.getString("align"));
            assertEquals(top[i],h.getDouble("above"),.001);
            assertEquals(bottom[i],h.getDouble("below"),.001);
        }
        assertEquals(1.5,index.getJSONObject(2).getDouble("leading"),.001);
    }

    @Test public void headingUpgradeKeepsPartsAndFallsBackToLastReleaseIndex() throws Exception {
        File dir=book("<p style='font-size:140%;font-weight:bold'>第十章</p><p>夜晚①。</p>");
        String before=read(dir,"info"),raw=read(dir,"part1"),index=read(dir,Books.INDEX);
        JSONObject title=new JSONArray(index).getJSONObject(0);
        assertEquals(1,title.getInt("at"));
        assertEquals(1.4,title.getDouble("scale"),.001);
        File previous=new File(dir,"annotations-v2");
        Files.write(previous.toPath(),"[]".getBytes(UTF_8));
        Files.delete(new File(dir,Books.INDEX).toPath());
        try(InputStream updated=Books.notes(dir)){
            assertEquals(index,new String(updated.readAllBytes(),UTF_8));
        }
        assertEquals(before,read(dir,"info"));
        assertEquals(raw,read(dir,"part1"));
        Files.delete(new File(dir,Books.INDEX).toPath());
        Files.delete(new File(dir,"source").toPath());
        try(InputStream fallback=Books.notes(dir)){
            assertEquals("[]",new String(fallback.readAllBytes(),UTF_8));
        }
    }

    @Test public void ordinaryLinksAndMissingNotesStayPlainText() throws Exception {
        File dir=book("""
            <p><a href="#chapter">下一章</a><a href="#missing">①</a>
            <a href="https://example.org/x#fn2">[2]</a>
            <a href="bad%#note1">[3]</a></p><h2 id="chapter">下一章</h2>
            """);
        JSONArray index=new JSONArray(read(dir,Books.INDEX));
        assertEquals(1,index.length());
        assertEquals(2,index.getJSONObject(0).getInt("heading"));
        assertFalse(index.getJSONObject(0).has("mark"));
        assertTrue(read(dir,"part1").contains("①"));
    }

    @Test public void offsetsCountEarlierFragments() throws Exception {
        File dir=book("<p>"+"字".repeat(17000)+"<sup><a href='#fn1'>1</a></sup></p><p id='fn1'>解释</p>");
        assertEquals(17001,new JSONArray(read(dir,Books.INDEX)).getJSONObject(0).getInt("at"));
    }

    @Test public void restoresOnlyExplicitGlyphsAndKeepsOldOffsets() throws Exception {
        File dir=book("""
            <p>原文姦，字符引用&#x59E6;。空引号‘’。</p>
            <p>第一处‘<img src='../glyph.svg'/>’，第二处‘<object>姦</object>’。</p>
            <p>第三处‘<img src='../pin.png' alt='姦'/>’<a href='#fn1'>①</a>。</p>
            <p>第四处‘<img alt='姦' src='missing.jpg'/>’，第五处‘<img src='../pin.png'/>’。</p>
            <p>第六处<img alt='𠀀' src='missing.svg'/></p>
            <p>插图</p><img src='../pin.png' alt='图'/><p id='fn1'>说明。</p>
            """);
        String before=read(dir,"info"), raw=read(dir,"part0")+read(dir,"part1");
        assertTrue(raw.contains("原文姦，字符引用姦。空引号‘’。"));
        assertTrue(raw.contains("第一处‘’，第二处‘’。"));
        String index=read(dir,Books.INDEX);
        JSONArray refs=new JSONArray(index);
        assertEquals(index,7,refs.length());
        assertEquals(raw.indexOf('①'),refs.getJSONObject(0).getInt("at"));
        StringBuilder display=new StringBuilder(raw);
        for(int i=refs.length()-1;i>0;i--){
            JSONObject item=refs.getJSONObject(i);
            int at=item.getInt("at");
            String mark=item.getString("mark");
            assertTrue(raw.startsWith(mark,at));
            display.replace(at,at+mark.length(),item.has("image")?item.getString("image"):item.getString("glyph"));
        }
        assertTrue(display.toString(),display.toString().contains("第一处‘姦’，第二处‘姦’。"));
        assertTrue(display.toString(),display.toString().contains("第三处‘姦’①。"));
        assertTrue(display.toString(),display.toString().contains("第四处‘姦’，第五处‘image0’。"));
        assertTrue(display.toString().contains("第六处𠀀"));
        Files.write(new File(dir,"notes").toPath(),"[]".getBytes(UTF_8));
        Files.delete(new File(dir,Books.INDEX).toPath());
        try (InputStream upgraded=Books.notes(dir)) {
            assertEquals(index,new String(upgraded.readAllBytes(),UTF_8));
        }
        assertEquals(before,read(dir,"info"));
        assertEquals(raw,read(dir,"part0")+read(dir,"part1"));
    }

    @Test public void objectFallbackAndRepeatedLocalVectors() throws Exception {
        File dir=book("""
            <p>‘<object data='../glyph.svg'></object>’‘<img src='../glyph.svg'/>’
            ‘<object><img alt='姦'/></object>’‘<img src='../chart.svg'/>’</p>
            """);
        JSONArray refs=new JSONArray(read(dir,Books.INDEX));
        assertEquals(3,refs.length());
        for (int i=0; i<refs.length(); i++) assertEquals("姦",refs.getJSONObject(i).getString("glyph"));
    }

    @Test public void missingOriginalKeepsOldNotes() throws Exception {
        File dir=book("<p>测试<a href='#fn1'>①</a></p><p id='fn1'>说明。</p>");
        String index=read(dir,Books.INDEX);
        Files.move(new File(dir,Books.INDEX).toPath(),new File(dir,"notes").toPath());
        Files.delete(new File(dir,"source").toPath());
        try (InputStream fallback=Books.notes(dir)) {
            assertEquals(index,new String(fallback.readAllBytes(),UTF_8));
        }
    }
}
