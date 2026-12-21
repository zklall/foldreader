package io.foldreader;

import org.json.JSONArray;
import org.json.JSONObject;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;

import java.io.IOException;
import java.net.URI;
import java.util.*;
import java.util.regex.Pattern;

/** A side index over Books' plain UTF-16 text. No EPUB markup reaches the WebView. */
final class Footnotes {
    interface Pages { Document read(String file) throws IOException; }

    private static final Pattern MARK = Pattern.compile(
            "(?i)[\\[【〔(（]?(?:注|註|注释|注釋)?[0-9０-９①-⑳㉑-㊿⁰¹²³⁴⁵⁶⁷⁸⁹*＊†‡※]{1,6}[\\]】〕)）]?");
    private static final Pattern NOTE_ID = Pattern.compile(
            "(?i)(?:^|[._/-])(?:footnotes?|endnotes?|notes?|fn|nt|en|ftn|注)[-_.:]?\\d*\\b");
    private static final Pattern RETURN = Pattern.compile("(?i)(?:backlink|noteback|noteref|fnref|footnoteref|_ftnref)");
    private static final int MAX_REFS = 10000;
    private final List<Ref> refs = new ArrayList<>();

    private static final class Ref {
        final String file, id, mark;
        int at;
        String text;
        Ref(String file, String id, String mark) {
            this.file = file;
            this.id = id;
            this.mark = mark;
        }
    }

    private static boolean isNote(Element a, String mark, String id, String file) {
        String type = a.attr("epub:type") + " " + a.attr("role") + " " + a.className();
        type = type.toLowerCase(Locale.ROOT);
        if (type.contains("backlink") || RETURN.matcher(id).find()) return false;
        if (type.contains("noteref") || type.contains("footnote") || type.contains("endnote")) return true;
        if (a.closest("sup") != null || a.selectFirst("sup") != null) return true;
        if (NOTE_ID.matcher(id).find() || NOTE_ID.matcher(file).find()) return true;
        // Avoid treating numbered chapter links and ordinary cross-references as footnotes.
        return MARK.matcher(mark).matches() && (!mark.matches("[0-9]+") || id.matches("(?i)n\\d+"));
    }

    static String plain(Element body) {
        return body.wholeText().replaceAll("[ \\t]*\\n\\s*", "\n")
                .replace("\r\n", "\n").replace('\r','\n').trim();
    }

    void collect(String file, Element body, int start, String original) {
        // Mark the first non-space character in a disposable DOM. Use the same whitespace
        // normalization as import, including br, block separators and image placeholders.
        String token = "\uE000";
        while (original.contains(token)) token += "\uE001";
        List<Ref> local = new ArrayList<>();
        for (Element a : body.select("a[href]")) {
            if (refs.size() + local.size() >= MAX_REFS) break;
            String href = a.attr("href").trim();
            if (!href.contains("#") || href.length() > 2048) continue;
            try {
                URI uri = URI.create(href.replace(" ", "%20"));
                String id = uri.getFragment();
                if (uri.isAbsolute() || uri.getAuthority()!=null || id==null || id.isEmpty()) continue;
                String target = Books.path(file, href);
                String mark = a.wholeText().trim();
                if (mark.isEmpty() || mark.length()>48 || mark.contains("\n")
                        || !isNote(a,mark,id,target)) continue;
                TextNode first = a.nodeStream(TextNode.class)
                        .filter(n -> !n.getWholeText().trim().isEmpty()).findFirst().orElse(null);
                if (first == null) continue;
                String text = first.getWholeText();
                int at = text.indexOf(text.trim());
                first.text(text.substring(0,at) + token + text.substring(at));
                local.add(new Ref(target,id,mark));
            } catch (IllegalArgumentException ignored) { /* malformed internal href */ }
        }
        if (local.isEmpty()) return;
        String marked = plain(body);
        if (!marked.replace(token, "").equals(original)) return;
        int cursor=0;
        for (int i=0; i<local.size(); i++) {
            Ref ref = local.get(i);
            int index = marked.indexOf(token,cursor);
            if (index<0) break;
            cursor = index+token.length();
            int offset = index-i*token.length();
            if (!original.startsWith(ref.mark,offset)) continue;
            ref.at = start + offset;
            refs.add(ref);
        }
    }

    private static String content(Element target) {
        Element block = target;
        while (!block.is("aside,li,p,dd,div,section,blockquote") && block.parent()!=null
                && !block.parent().is("body,html")) block=block.parent();
        if (block.text().isEmpty() && block.nextElementSibling()!=null)
            block=block.nextElementSibling();
        Element copy=block.clone();
        for (Element a : copy.select("a")) {
            if (RETURN.matcher(a.attr("href")+" "+a.attr("role")+" "+a.attr("epub:type")).find()
                    || a.text().matches("[↩↵↑⤴︎↲]+|返回(正文)?")) a.remove();
        }
        String text=copy.text().trim();
        return text.length()>16000 ? "" : text;
    }

    JSONArray resolve(Pages pages) throws Exception {
        Map<String,List<Ref>> byFile = new LinkedHashMap<>();
        for (Ref ref : refs) byFile.computeIfAbsent(ref.file,k->new ArrayList<>()).add(ref);
        int remaining=2_000_000;
        for (Map.Entry<String,List<Ref>> entry : byFile.entrySet()) {
            Document doc;
            try { doc=pages.read(entry.getKey()); }
            catch (IOException | IllegalArgumentException badPage) { continue; }
            Map<String,Element> targets=new HashMap<>();
            for (Element el : doc.select("[id],a[name]")) {
                if (el.hasAttr("id")) targets.putIfAbsent(el.id(),el);
                if (el.hasAttr("name")) targets.putIfAbsent(el.attr("name"),el);
            }
            Map<String,String> resolved=new HashMap<>();
            for (Ref ref : entry.getValue()) {
                Element target=targets.get(ref.id);
                if (target==null) continue;
                String text=resolved.computeIfAbsent(ref.id,k->content(target));
                if (text.isEmpty() || text.equals(ref.mark) || text.length()>remaining) continue;
                ref.text=text;
                remaining-=text.length();
            }
        }
        JSONArray index = new JSONArray();
        for (Ref ref : refs) if (ref.text!=null)
            index.put(new JSONObject().put("at",ref.at).put("mark",ref.mark)
                    .put("target",ref.file+"#"+ref.id).put("text",ref.text));
        return index;
    }
}
