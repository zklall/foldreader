package io.foldreader;

import org.json.JSONArray;
import org.json.JSONObject;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;

import java.io.*;
import java.net.URI;
import java.nio.charset.*;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

import static java.nio.charset.StandardCharsets.*;

final class Books {
    static final String INDEX = "annotations-v3";
    private static final int MB = 1024 * 1024;
    private static final int MAX_FILE = 150 * MB;
    private final File dir;
    private final JSONArray chapters = new JSONArray();
    private int total;
    private int extracted;
    private final Map<String, String> images = new HashMap<>();

    Books(File dir) { this.dir = dir; }

    interface PdfInfo { int count(File file) throws IOException; }

    // Publish only fully parsed books. The content ID keeps existing notes on re-import.
    static synchronized String add(File root, InputStream input, String name, String mime,
                                   List<String> subjects, PdfInfo pdf) throws Exception {
        File tmp = Files.createTempDirectory(root.toPath(), "import-").toFile();
        try {
            File original = new File(tmp, "source");
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            try (FileOutputStream out = new FileOutputStream(original)) {
                byte[] buf = new byte[32768];
                int size = 0;
                for (int n; (n = input.read(buf)) != -1;) {
                    if ((size += n) > MAX_FILE) throw new IOException("文件超过 150 MB");
                    hash.update(buf, 0, n);
                    out.write(buf, 0, n);
                }
            }
            StringBuilder id = new StringBuilder();
            for (byte b : hash.digest()) id.append(String.format(Locale.ROOT, "%02x", b));
            File dest = new File(root, id.toString());
            if (dest.isDirectory()) {
                if (!subjects.isEmpty()) {
                    File info = new File(dest,"info");
                    JSONObject old = new JSONObject(new String(Files.readAllBytes(info.toPath()), UTF_8));
                    old.put("sourceTags",new JSONArray(subjects));
                    File updated = new File(tmp,"info");
                    Files.write(updated.toPath(),old.toString().getBytes(UTF_8));
                    Files.move(updated.toPath(),info.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                }
                return id.toString();
            }
            byte[] head = new byte[5];
            try (DataInputStream in = new DataInputStream(new FileInputStream(original))) {
                in.readFully(head);
            }
            String title = name.replaceFirst("(?i)\\.(epub|pdf|txt)$", "");
            JSONObject meta = new JSONObject().put("id", id.toString()).put("title", title)
                    .put("sourceTags",new JSONArray(subjects))
                    .put("added", System.currentTimeMillis()).put("bytes", original.length());
            Books book = new Books(tmp);
            if (new String(head, US_ASCII).equals("%PDF-")) {
                meta.put("format", "PDF").put("pages", pdf.count(original));
            } else if (head[0] == 'P' && head[1] == 'K') {
                meta.put("format", "EPUB");
                book.epub(original, meta, false);
            } else if (name.toLowerCase(Locale.ROOT).endsWith(".txt") || "text/plain".equals(mime)) {
                if (original.length() > 16 * MB) throw new IOException("TXT 最大支持 16 MB");
                String text = decode(Files.readAllBytes(original.toPath())).trim();
                if (text.indexOf(0) >= 0 || text.matches("(?is)^<(?:!doctype|html|head|body).*"))
                    throw new IOException("没有收到有效的文本文件");
                meta.put("format", "TXT");
                book.chapter(title, text);
            } else throw new IOException("请选择 EPUB、PDF 或 TXT，下载时请确认已登录");
            if (book.total == 0 && meta.optInt("pages") <= 0)
                throw new IOException("未找到可阅读内容");
            meta.put("chapters", book.chapters).put("length", book.total);
            Files.write(new File(tmp, "info").toPath(), meta.toString().getBytes(UTF_8));
            if (!tmp.renameTo(dest)) throw new IOException("无法保存");
            return id.toString();
        } finally {
            if (tmp.exists()) remove(tmp);
        }
    }

    static void remove(File folder) {
        File[] files = folder.listFiles();
        if (files != null) for (File file : files) file.delete();
        folder.delete();
    }

    private static String decode(byte[] bytes) {
        if (bytes.length >= 2 && ((bytes[0] == -1 && bytes[1] == -2)
                || (bytes[0] == -2 && bytes[1] == -1))) return new String(bytes, UTF_16);
        try { return UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString().replaceFirst("^\uFEFF", ""); }
        catch (CharacterCodingException e) { return new String(bytes, Charset.forName("GB18030")); }
    }

    private void chapter(String name, String text) throws Exception {
        text = text.replace("\r\n", "\n").replace('\r', '\n').trim();
        int start = 0;
        while (start < text.length()) {
            if (chapters.length() >= 6000) throw new IOException("章节过多");
            int end = Math.min(text.length(), start + 16000);
            if (end < text.length()) {
                int line = text.lastIndexOf('\n', end);
                if (line > start + 8000) end = line + 1;
                if (Character.isHighSurrogate(text.charAt(end - 1))) end--;
            }
            String part = text.substring(start, end);
            Files.write(new File(dir, "part" + chapters.length()).toPath(), part.getBytes(UTF_8));
            chapters.put(new JSONObject().put("name", name).put("start", total).put("size", part.length()));
            total += part.length();
            start = end;
        }
    }

    private byte[] read(ZipFile zip, String path, int max) throws IOException {
        ZipEntry entry = zip.getEntry(path);
        if (entry == null || entry.getSize() > max) throw new IOException("EPUB 资源缺失或过大");
        try (InputStream in = zip.getInputStream(entry); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) != -1;) {
                if (out.size() + n > max || (extracted += n) > 96 * MB)
                    throw new IOException("EPUB 解压内容过大");
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    private Document xml(ZipFile zip, String path) throws IOException {
        return Jsoup.parse(decode(read(zip, path, 4 * MB)), "", Parser.xmlParser());
    }

    static String path(String from, String href) {
        URI base = new File("/" + from).toURI();
        URI target = base.resolve(href.replace(" ", "%20")).normalize();
        if (!"file".equals(target.getScheme()) || target.getPath() == null) return "";
        return target.getPath().replaceFirst("^/", "");
    }

    interface CoverSink { boolean save(byte[] bytes) throws IOException; }

    // Only follow explicit cover references and cover file names, never arbitrary illustrations.
    static boolean findCover(File dir, CoverSink sink) throws IOException {
        Books book = new Books(dir);
        try (ZipFile zip = new ZipFile(new File(dir,"source"))) {
            String opf = book.xml(zip, "META-INF/container.xml").select("rootfile").attr("full-path");
            Document pkg = book.xml(zip,opf);
            Set<String> candidates = new LinkedHashSet<>();
            String legacy = pkg.select("metadata meta[name=cover]").attr("content");
            for (Element item : pkg.select("manifest item")) {
                if (Arrays.asList(item.attr("properties").split("\\s+")).contains("cover-image")
                        || (!legacy.isEmpty() && legacy.equals(item.id())))
                    candidates.add(item.attr("href"));
            }
            for (Element link : pkg.select("guide reference[type=cover]"))
                candidates.add(link.attr("href"));
            for (Element item : pkg.select("manifest item")) {
                String href = item.attr("href");
                if (item.id().equalsIgnoreCase("cover") ||
                        href.matches("(?i)(.*/)?(front[-_]?)?cover([-_]?(image|page))?\\.(jpe?g|webp|png|gif|x?html?|svg)"))
                    candidates.add(href);
            }
            int attempts = 0;
            for (String href : candidates) {
                if (++attempts > 8) break;
                byte[] image;
                try {
                    String entry = path(opf,href);
                    if (entry.matches("(?i).*\\.(x?html?|svg)")) {
                        Document page = book.xml(zip,entry);
                        Element img = page.selectFirst("img[src],image");
                        if (img == null) continue;
                        String src = img.hasAttr("src") ? img.attr("src") :
                                img.hasAttr("href") ? img.attr("href") : img.attr("xlink:href");
                        entry = path(entry,src);
                    }
                    image = book.read(zip,entry,8*MB);
                } catch (IllegalArgumentException | IOException ignored) { continue; }
                if (sink.save(image)) return true;
            }
        }
        return false;
    }

    // Parse only text in local SVGs. Never pass book-supplied SVG markup to the reader.
    private String svgCharacter(ZipFile zip, String file, Map<String,String> cache) {
        if (cache.containsKey(file)) return cache.get(file);
        if (cache.size()>=10000) return "";
        String value = "";
        try {
            Document doc = Jsoup.parse(decode(read(zip,file,128*1024)), "", Parser.xmlParser());
            Element svg = doc.selectFirst("svg");
            if (svg!=null) {
                value = Glyphs.character(svg);
                if (value.isEmpty() && svg.select("text").size()==1)
                    value = Glyphs.character(svg.selectFirst("text"));
            }
        } catch (IOException ignored) { /* optional image */ }
        cache.put(file,value);
        return value;
    }

    private final Map<String,EpubSpacing> stylesheets=new HashMap<>();
    private int styleBytes;

    private void styles(ZipFile zip,String file,Document doc,EpubSpacing spacing) {
        int count=0;
        for (Element element:doc.select("style,link[rel~=^stylesheet$][href]")) {
            if (++count>32) break;
            if (element.normalName().equals("style")) {
                spacing.stylesheet(element.data());
                continue;
            }
            try {
                String href=element.attr("href");
                if (URI.create(href.replace(" ","%20")).isAbsolute() || href.startsWith("//")) continue;
                String key=path(file,href);
                EpubSpacing sheet=stylesheets.get(key);
                if (sheet==null) {
                    if (styleBytes>=4*MB || stylesheets.size()>=256) continue;
                    String css=decode(read(zip,key,512*1024));
                    styleBytes+=css.length()*2;
                    sheet=new EpubSpacing();
                    sheet.stylesheet(css);
                    stylesheets.put(key,sheet);
                }
                spacing.include(sheet);
            } catch (IOException | IllegalArgumentException ignored) { /* Optional local stylesheet. */ }
        }
    }

    private Document page(ZipFile zip, String file) throws IOException {
        Document doc = Jsoup.parse(decode(read(zip,file,4*MB)));
        doc.select("script,iframe,noscript").remove();
        for (Element obj : doc.select("object")) {
            String fallback = Glyphs.character(obj);
            String data = obj.attr("data");
            if (fallback.isEmpty() && obj.selectFirst("img")!=null)
                fallback = Glyphs.character(obj.selectFirst("img"));
            if (!fallback.isEmpty()) obj.replaceWith(new Element("img").attr("alt",fallback));
            else if (data.matches("(?i).+\\.svg")) obj.replaceWith(new Element("img").attr("src",data));
            else obj.remove();
        }
        return doc;
    }

    // Rebuild only the annotation index on first open after an upgrade. Keep old
    // indexes available when the original is missing or its text cannot be verified.
    static synchronized InputStream notes(File dir) throws Exception {
        File index = new File(dir,INDEX);
        if (!index.isFile()) {
            JSONObject info = new JSONObject(new String(Files.readAllBytes(new File(dir,"info").toPath()), UTF_8));
            if (!"EPUB".equals(info.optString("format"))) throw new IOException();
            try {
                new Books(dir).epub(new File(dir,"source"),info,true);
            } catch (Exception error) {
                for (String name:List.of("annotations-v2","annotations","notes")) {
                    File legacy = new File(dir,name);
                    if (legacy.isFile()) return new FileInputStream(legacy);
                }
                throw error;
            }
        }
        return new FileInputStream(index);
    }

    private void epub(File original, JSONObject meta, boolean indexOnly) throws Exception {
        Footnotes notes = new Footnotes();
        JSONArray glyphs = new JSONArray();
        JSONArray gaps = new JSONArray();
        Books styles = new Books(dir);
        Books vectors = new Books(dir); // Keep optional glyphs out of the original extraction budget.
        Map<String,String> svgCache = new HashMap<>();
        try (ZipFile zip = new ZipFile(original)) {
            String opf = xml(zip, "META-INF/container.xml").select("rootfile").attr("full-path");
            Document manifest = xml(zip, opf);
            String title = manifest.select("dc|title, title").text();
            if (!title.isEmpty()) meta.put("title", title);
            meta.put("author", manifest.select("dc|creator, creator").text());
            JSONArray tags = new JSONArray();
            for (Element tag : manifest.select("dc|subject, subject")) {
                if (tags.length() < 10 && !tag.text().isEmpty()) tags.put(tag.text());
            }
            meta.put("tags", tags);
            Map<String,String> items = new HashMap<>();
            for (Element item : manifest.select("manifest item"))
                items.put(item.id(), item.attr("href"));
            for (Element ref : manifest.select("spine itemref")) {
                String href = items.get(ref.attr("idref"));
                if (href == null) continue;
                String file = path(opf, href);
                EpubSpacing spacing=new EpubSpacing();
                Document doc = page(zip,file);
                styles.styles(zip,file,doc,spacing);
                doc.select("style").remove();
                String label = doc.select("h1,h2,h3").first() == null ? doc.title() :
                        doc.select("h1,h2,h3").first().text();
                if (label.isEmpty()) label = "第 " + (chapters.length() + 1) + " 节";
                Glyphs inline = new Glyphs();
                for (Element img : doc.select("img,image")) {
                    String key = null;
                    String character = Glyphs.character(img);
                    try {
                        String link = img.hasAttr("src") ? img.attr("src") : img.attr("xlink:href");
                        String src = path(file,link);
                        if (src.matches("(?i).+\\.(png|jpg|jpeg|webp|gif)")) {
                            key = images.get(src);
                            if (key==null) {
                                String name = "image" + images.size();
                                byte[] bytes = read(zip,src,8*MB);
                                if (!indexOnly) Files.write(new File(dir,name).toPath(), bytes);
                                images.put(src,name);
                                key = name;
                            }
                        } else if (character.isEmpty() && src.matches("(?i).+\\.svg")) {
                            character = vectors.svgCharacter(zip,src,svgCache);
                        }
                    } catch (IllegalArgumentException | IOException ignored) { /* use the fallback text */ }
                    if (img.closest("body")!=null) inline.add(img,key,character);
                }
                for (Element block : doc.select("br,p,div,li,blockquote,h1,h2,h3,h4,tr"))
                    block.after(new org.jsoup.nodes.TextNode("\n"));
                String text = Footnotes.plain(doc.body());
                spacing.collect(doc.body(),total,text,gaps);
                inline.collect(doc.body(),total,text,glyphs);
                notes.collect(file,doc.body(),total,text);
                if (indexOnly) total+=text.length();
                else chapter(label,text);
            }
            try {
                Books targets = new Books(dir); // Separate extraction budget for linked note pages.
                if (indexOnly && total!=meta.optInt("length")) throw new IOException("EPUB 正文长度不匹配");
                JSONArray index = notes.resolve(file->targets.page(zip,file));
                for (int i=0; i<glyphs.length(); i++) index.put(glyphs.get(i));
                for (int i=0; i<gaps.length(); i++) index.put(gaps.get(i));
                File temp = File.createTempFile("notes-", ".tmp", dir);
                try {
                    Files.write(temp.toPath(),index.toString().getBytes(UTF_8));
                    Files.move(temp.toPath(),new File(dir,INDEX).toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                } finally { temp.delete(); }
            } catch (Exception e) {
                if (indexOnly) throw e; // A missing optional index must not block a new import.
            }
        }
    }
}
