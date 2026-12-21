package io.foldreader;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Recover EPUB inline characters without changing the stored text or its UTF-16 offsets. */
final class Glyphs {
    private static final Pattern CHAR = Pattern.compile(
            "[\\p{script=Han}々〇〆ぁ-ゖァ-ヺ][\\uFE00-\\uFE0F\\x{E0100}-\\x{E01EF}]?");
    private static final Pattern SMALL = Pattern.compile(
            "(?i)(?:gaiji|glyph|inline[-_]?char|(?:^|[ :])(?:1(?:\\.\\d+)?|0?\\.\\d+)em\\b)");
    private final List<Entry> entries = new ArrayList<>();

    private static final class Entry {
        final TextNode node;
        final String mark, character, image;
        final boolean left, right;

        Entry(TextNode node, String mark, String character, String image, boolean left, boolean right) {
            this.node = node;
            this.mark = mark;
            this.character = character;
            this.image = image;
            this.left = left;
            this.right = right;
        }
    }

    static String character(Element el) {
        for (String key : new String[]{"alt", "aria-label", "title"}) {
            String value = el.attr(key).trim();
            if (CHAR.matcher(value).matches()) return value;
        }
        String text = el.text().trim();
        return CHAR.matcher(text).matches() ? text : "";
    }

    // Stop at the paragraph boundary. An illustration on its own line must stay a block.
    private static String neighbor(Node node, boolean left) {
        while (node != null) {
            Node next = left ? node.previousSibling() : node.nextSibling();
            if (next instanceof TextNode) return ((TextNode) next).getWholeText().trim();
            if (next instanceof Element) {
                Element el = (Element) next;
                return el.isBlock() ? "" : el.text().trim();
            }
            if (next != null) break;
            node = node.parent();
            if (node instanceof Element && ((Element)node).isBlock()) break;
        }
        return "";
    }

    void add(Element img, String key, String character) {
        String mark = key == null ? "" : "[[" + key + "]]";
        TextNode node = new TextNode(mark.isEmpty() ? "" : "\n" + mark + "\n");
        String left = neighbor(img,true), right = neighbor(img,false);
        boolean inline = !left.isEmpty() || !right.isEmpty();
        String hints = img.className()+" "+img.attr("style")+" "+img.attr("height")+" "+img.attr("width");
        boolean quoted = !left.isEmpty() && !right.isEmpty()
                && "‘“「『".indexOf(left.charAt(left.length()-1)) >= 0
                && "’”」』".indexOf(right.charAt(0)) >= 0;
        boolean picture = key != null && (quoted || SMALL.matcher(hints).find());
        if (entries.size()<10000 && img.closest("a[href]")==null
                && (inline || key==null) && (!character.isEmpty() || picture)) {
            entries.add(new Entry(node,mark,character,key,!left.isEmpty(),!right.isEmpty()));
        }
        img.before(node);
    }

    void collect(Element body, int start, String original, JSONArray index) throws JSONException {
        if (entries.isEmpty() || index.length()>=10000) return;
        String token = "\uE002";
        while (original.contains(token)) token += "\uE003";
        for (Entry e : entries)
            e.node.text(e.mark.isEmpty() ? token : "\n" + token + e.mark + "\n");
        String marked = Footnotes.plain(body);
        for (Entry e : entries)
            e.node.text(e.mark.isEmpty() ? "" : "\n" + e.mark + "\n");
        if (!marked.replace(token,"").equals(original)) return;
        int cursor = 0, count = 0;
        for (Entry e : entries) {
            int marker = marked.indexOf(token,cursor);
            if (marker<0 || index.length()>=10000) break;
            int at = marker - count*token.length();
            count++;
            cursor = marker + token.length();
            if (!original.startsWith(e.mark,at)) continue;
            int end = at+e.mark.length();
            if (!e.mark.isEmpty()) {
                if (e.left && at>0 && original.charAt(at-1)=='\n') at--;
                if (e.right && end<original.length() && original.charAt(end)=='\n') end++;
            }
            JSONObject item = new JSONObject().put("at",start+at).put("mark",original.substring(at,end))
                    .put("glyph",e.character);
            if (at==original.length()) item.put("after",true);
            if (e.character.isEmpty()) item.put("image",e.image);
            index.put(item);
        }
    }
}
