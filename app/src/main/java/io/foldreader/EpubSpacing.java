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
    private static final Pattern LENGTH=Pattern.compile("([0-9]{0,4}\\.?[0-9]{1,8})(em|rem|px|pt)");
    private static final Pattern TITLE_CLASS=Pattern.compile(
            "(?i)(?:chapter|chap|ch|content|section|part|volume)?[-_]?title[-_]?\\d*");
    private static final Pattern CHAPTER=Pattern.compile(
            "第[零〇一二两三四五六七八九十百千万廿卅0-9０-９]+[章回卷节部篇](?:[\\s　：:·—].{1,60})?");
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

    private static float ratio(String value) {
        if (value.matches("[0-9]{1,3}(?:\\.[0-9]{1,6})?%"))
            return Float.parseFloat(value.substring(0,value.length()-1))/100;
        if (value.matches("[0-9]{1,2}(?:\\.[0-9]{1,8})?")) return Float.parseFloat(value);
        return em(value);
    }

    private static final class Box {
        float top=-1,bottom=-1,padTop=-1,padBottom=-1,height=-1;
        float scale=-1,leading=-1;
        int weight=-1;
        String align;
        void merge(Box other) {
            if (other==null) return;
            if (other.top>=0) top=other.top;
            if (other.bottom>=0) bottom=other.bottom;
            if (other.padTop>=0) padTop=other.padTop;
            if (other.padBottom>=0) padBottom=other.padBottom;
            if (other.height>=0) height=other.height;
            if (other.scale>0) scale=other.scale;
            if (other.leading>0) leading=other.leading;
            if (other.weight>0) weight=other.weight;
            if (other.align!=null) align=other.align;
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
                else if (key.equals("font-size")) scale=ratio(value);
                else if (key.equals("line-height")) leading=ratio(value);
                else if (key.equals("text-align") && value.matches("left|right|center|start|end")) align=value;
                else if (key.equals("font-weight")) {
                    if (value.equals("normal")) weight=400;
                    else if (value.equals("bold") || value.equals("bolder")) weight=700;
                    else if (value.matches("[1-9]00")) weight=Integer.parseInt(value);
                }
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
            if (box.top<0 && box.bottom<0 && box.padTop<0 && box.padBottom<0 && box.height<0
                    && box.scale<0 && box.leading<0 && box.weight<0 && box.align==null) continue;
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
        for (String name:el.classNames()) box.merge(rules.get("."+name));
        for (String name:el.classNames()) box.merge(rules.get(tag+"."+name));
        if (el.hasAttr("id")) {
            box.merge(rules.get("#"+el.id()));
            box.merge(rules.get(tag+"#"+el.id()));
        }
        if (el.hasAttr("style")) box.parse(el.attr("style"));
        if (box.top>=0 || box.padTop>=0) box.top=Math.max(0,box.top)+Math.max(0,box.padTop);
        if (box.bottom>=0 || box.padBottom>=0) box.bottom=Math.max(0,box.bottom)+Math.max(0,box.padBottom);
        return box;
    }

    private static int headingLevel(Element el,Box box,boolean opening) {
        String tag=el.normalName();
        if (tag.matches("h[1-6]")) return tag.charAt(1)-'0';
        if ("heading".equalsIgnoreCase(el.attr("role")))
            return el.attr("aria-level").matches("[1-6]")?Integer.parseInt(el.attr("aria-level")):2;
        if (!tag.equals("p") && !tag.equals("div")) return 0;
        if (tag.equals("div") && el.children().stream().anyMatch(Element::isBlock)) return 0;
        for (String name:el.classNames()) if (TITLE_CLASS.matcher(name).matches()) return 2;
        if (!opening || tag.equals("div") && !el.children().isEmpty()) return 0;
        String title=el.text().replaceAll("[\\s　]+"," ").trim();
        if (title.isEmpty() || title.length()>80) return 0;
        return CHAPTER.matcher(title).matches() || "center".equals(box.align) && box.scale>1 ? 2:0;
    }

    // Keep the title at its original text offset. Only typed presentation values
    // go into the index, never HTML, selectors, URLs, or arbitrary CSS.
    private static final class Block {
        final int cursor,lines,level;
        final Box box;
        Block(int cursor,int lines,Box box,int level) {
            this.cursor=cursor;
            this.lines=lines;
            this.box=box;
            this.level=level;
        }

        JSONObject heading(int at) {
            Map<String,Object> mark=new HashMap<>();
            mark.put("at",at);
            mark.put("heading",level);
            mark.put("scale",box.scale>0?Math.max(0.85f,Math.min(2.5f,box.scale)):1.3f);
            mark.put("weight",box.weight>0?box.weight:700);
            mark.put("align",box.align==null?"center":box.align);
            mark.put("leading",box.leading>0?Math.max(1.1f,Math.min(2.5f,box.leading)):1.4f);
            mark.put("above",Math.max(0,box.top));
            mark.put("below",box.bottom>=0?box.bottom:1);
            return new JSONObject(mark);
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
                        int level=headingLevel(el,box,cursor==0);
                        blocks.push(new Block(cursor,lines+breaks,box,level));
                        if (level==0) space=Math.max(space,box.top);
                    }
                } else if (node instanceof TextNode part) {
                    // Formatting whitespace between XHTML tags is not a blank line.
                    Matcher words=WORD.matcher(part.getWholeText());
                    while (words.find() && cursor<text.length()) {
                        String word=words.group();
                        int at=text.indexOf(word,cursor);
                        if (at<0) { cursor=text.length(); return; }
                        Block block=blocks.peek();
                        if (block!=null && block.level>0 && cursor==block.cursor && gaps.length()<LIMIT)
                            gaps.put(block.heading(start+at));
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
                if (block.level==0) space=Math.max(space,block.box.bottom);
                boundary=true;
            }
        });
    }
}
