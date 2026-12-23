package io.foldreader;

import org.json.JSONArray;
import org.json.JSONObject;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.NodeVisitor;

import java.util.*;
import java.util.regex.*;

/** Keep scene breaks separate from the normalized text used by existing books and bookmarks. */
final class EpubSpacing {
    private static final Pattern WORD=Pattern.compile("[^\\s\\u00a0\\u3000\\u2000-\\u200b\\ufeff]+");
    private static final Pattern SELECTOR=Pattern.compile("[a-zA-Z0-9_-]*(?:[.#][\\w-]+)?");
    private static final Pattern LENGTH=Pattern.compile("([0-9]{0,4}\\.?[0-9]{1,4})(em|rem|px|pt)");
    private static final int LIMIT=20000;
    private final Map<String,Box> rules=new HashMap<>();

    // Interpret only numeric vertical spacing. Never apply book CSS or load its URLs in the reader.
    private static float em(String value) {
        if ("0".equals(value)) return 0;
        Matcher m=LENGTH.matcher(value);
        if (!m.matches()) return -1;
        float size=Float.parseFloat(m.group(1));
        if ("px".equals(m.group(2))) size/=16;
        if ("pt".equals(m.group(2))) size/=12;
        return Math.min(12,size);
    }

    private static final class Box {
        float top=-1,bottom=-1,padTop=-1,padBottom=-1,height=-1;
        void merge(Box other) {
            if (other==null) return;
            if (other.top>=0) top=other.top;
            if (other.bottom>=0) bottom=other.bottom;
            if (other.padTop>=0) padTop=other.padTop;
            if (other.padBottom>=0) padBottom=other.padBottom;
            if (other.height>=0) height=other.height;
        }
        void parse(String declarations) {
            for (String field:declarations.toLowerCase(Locale.ROOT).split(";")) {
                int colon=field.indexOf(':');
                if (colon<0) continue;
                String key=field.substring(0,colon).trim();
                String value=field.substring(colon+1).replace("!important","").trim();
                if (key.equals("margin") || key.equals("padding")) {
                    String[] parts=value.split("\\s+");
                    if (parts.length==0 || parts.length>4) continue;
                    float above=em(parts[0]), below=em(parts.length>2?parts[2]:parts[0]);
                    if (key.equals("margin")) { top=above; bottom=below; }
                    else { padTop=above; padBottom=below; }
                } else if (key.equals("margin-top")) top=em(value);
                else if (key.equals("margin-bottom")) bottom=em(value);
                else if (key.equals("padding-top")) padTop=em(value);
                else if (key.equals("padding-bottom")) padBottom=em(value);
                else if (key.equals("height") || key.equals("min-height")) height=em(value);
            }
        }
    }

    void include(EpubSpacing sheet) {
        for (Map.Entry<String,Box> entry:sheet.rules.entrySet()) {
            if (rules.size()>=4096) break;
            rules.computeIfAbsent(entry.getKey(),k->new Box()).merge(entry.getValue());
        }
    }

    void stylesheet(String css) {
        if (css.length()>512*1024) return;
        css=css.replaceAll("(?s)/\\*.*?\\*/","");
        for (String rule:css.split("}")) {
            int open=rule.indexOf('{');
            if (open<0 || open>1024 || rule.length()>8192) continue;
            Box box=new Box();
            box.parse(rule.substring(open+1));
            if (box.top<0 && box.bottom<0 && box.padTop<0 && box.padBottom<0 && box.height<0) continue;
            for (String selector:rule.substring(0,open).split(",")) {
                String key=selector.trim();
                if (rules.size()>=4096) return;
                if (!key.isEmpty() && SELECTOR.matcher(key).matches())
                    rules.computeIfAbsent(key,k->new Box()).merge(box);
            }
        }
    }

    private Box style(Element el) {
        Box box=new Box();
        String tag=el.normalName();
        box.merge(rules.get(tag));
        for (String name:el.classNames()) {
            box.merge(rules.get("."+name));
            box.merge(rules.get(tag+"."+name));
        }
        if (el.hasAttr("id")) {
            box.merge(rules.get("#"+el.id()));
            box.merge(rules.get(tag+"#"+el.id()));
        }
        if (el.hasAttr("style")) box.parse(el.attr("style"));
        box.top=Math.max(0,box.top)+Math.max(0,box.padTop);
        box.bottom=Math.max(0,box.bottom)+Math.max(0,box.padBottom);
        return box;
    }

    private static final class Block {
        final int cursor,lines;
        final Box box;
        Block(int cursor,int lines,Box box) {
            this.cursor=cursor;
            this.lines=lines;
            this.box=box;
        }
    }

    void collect(Element body,int start,String text,JSONArray gaps) {
        if (text.isEmpty() || gaps.length()>=LIMIT) return;
        body.traverse(new NodeVisitor() {
            final Deque<Block> blocks=new ArrayDeque<>();
            int cursor,lines,breaks;
            boolean boundary=true;
            float space;

            @Override public void head(Node node,int depth) {
                if (node instanceof Element el) {
                    if (el.normalName().equals("br")) {
                        // A single break ends a line of text. Each additional break is a blank line.
                        if (boundary) lines++;
                        else breaks++;
                    }
                    if (el.isBlock()) {
                        boundary=true;
                        Box box=style(el);
                        blocks.push(new Block(cursor,lines+breaks,box));
                        space=Math.max(space,box.top);
                    }
                } else if (node instanceof TextNode part) {
                    // Formatting whitespace between XHTML tags is not a blank line.
                    Matcher words=WORD.matcher(part.getWholeText());
                    while (words.find() && cursor<text.length()) {
                        String word=words.group();
                        int at=text.indexOf(word,cursor);
                        if (at<0) { cursor=text.length(); return; }
                        int count=lines+Math.max(0,breaks-1);
                        if (cursor>0 && (count>0 || space>=1.25f) && gaps.length()<LIMIT) {
                            Map<String,Object> mark=new HashMap<>();
                            mark.put("at",start+at);
                            mark.put("gap",Math.min(6,count));
                            mark.put("em",space);
                            gaps.put(new JSONObject(mark));
                        }
                        cursor=at+word.length();
                        boundary=false;
                        lines=breaks=0;
                        space=0;
                    }
                }
            }

            @Override public void tail(Node node,int depth) {
                if (!(node instanceof Element el) || !el.isBlock()) return;
                Block block=blocks.pop();
                if (cursor==block.cursor) {
                    space=Math.max(space,block.box.height);
                    if (lines+breaks==block.lines && (el.normalName().equals("p") ||
                            (el.normalName().equals("div") && el.childrenSize()==0 && !el.ownText().isEmpty())))
                        lines++;
                }
                space=Math.max(space,block.box.bottom);
                boundary=true;
            }
        });
    }
}
