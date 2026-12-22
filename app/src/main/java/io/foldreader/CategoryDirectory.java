package io.foldreader;

import java.io.IOException;
import java.net.URI;
import java.util.*;
import java.util.regex.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/** Validate native category routes separately from their display names. */
final class CategoryDirectory {
    private static final Pattern PATH=Pattern.compile("/category/([1-9][0-9]{0,9})(?:/[^/?#\\\\]{1,600})?/?");
    private static final Pattern SEPARATOR=Pattern.compile("\\s+[-–—>/›»]\\s+");
    private static final String LINKS="a[href*=/category/],option[value*=/category/],"+
            "select[name*=categor] option[value],select[id*=categor] option[value]";

    static String path(String input) {
        try {
            URI u=URI.create(input.trim().replace(" ","%20"));
            if (u.isAbsolute() && !SourceLinks.host(input).equals("z-library.biz")) return "";
            if (!u.isAbsolute() && u.getRawAuthority()!=null) return "";
            String value=u.getPath();
            if (value==null || !PATH.matcher(value).matches() || value.contains("..") ||
                    value.indexOf('%')>=0 || value.matches(".*\\p{Cntrl}.*")) return "";
            String raw=u.getRawPath();
            if (!PATH.matcher(raw).matches() || raw.toLowerCase(Locale.ROOT).contains("%2f")) return "";
            return URI.create(raw).toASCIIString();
        } catch (Exception invalid) { return ""; }
    }

    static String id(String path) {
        Matcher m=PATH.matcher(path);
        return m.matches()?m.group(1):"";
    }

    private static String link(Element node) {
        String raw=node.attr(node.tagName().equals("option")?"value":"href");
        if (node.tagName().equals("option") && raw.matches("[1-9][0-9]{0,9}")) return "/category/"+raw;
        return path(raw);
    }

    private static String label(String value) {
        return value.replace('\u00a0',' ').replaceAll("\\s+"," ")
                .replaceFirst("\\s*\\([\\d ,]+\\)$","").trim();
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");
    }

    private static final class Entry {
        String id,path,name,parent="",group="";
        Entry(String path,String name) {
            this.path=path;
            this.name=name;
            id=id(path);
        }
    }

    private static void inspectParent(Entry item,Element node) {
        for (Element p=node;p!=null;p=p.parent()) {
            String parent=p.attr("data-parent-id");
            if (parent.isEmpty()) parent=p.attr("data-parent");
            if (parent.matches("[1-9][0-9]{0,9}") && !parent.equals(item.id)) {
                item.parent=parent;
                return;
            }
            if (p.tagName().equals("optgroup")) {
                item.group=label(p.attr("label"));
                return;
            }
            if (p.tagName().equals("li") && p.parent()!=null && p.parent().parent()!=null) {
                Element outer=p.parent().parent();
                if (!outer.tagName().equals("li")) continue;
                Element a=outer.selectFirst("a[href*=/category/]");
                if (a!=null && !id(link(a)).equals(item.id)) item.parent=id(link(a));
                else item.group=label(outer.ownText());
                return;
            }
        }
    }

    static JSONArray parse(Document doc) throws Exception {
        Map<String,Entry> entries=new LinkedHashMap<>();
        // On the native index a heading and its list are siblings. Child slugs
        // need not include the parent, and dashes can be part of a title.
        boolean nativeIndex=doc.selectFirst(".subcategories-container h3.category-name a[href*=/category/]")!=null;
        String links=nativeIndex
                ? ".subcategories-container h3.category-name a[href*=/category/],.subcategories-container li a[href*=/category/]"
                : LINKS;
        for (Element node:doc.select(links)) {
            String path=link(node);
            String name=label(node.text());
            if (path.isEmpty() || name.isEmpty() || name.length()>220) continue;
            Entry item=new Entry(path,name);
            if (nativeIndex) {
                Element heading=node.closest(".subcategories-container").selectFirst("h3.category-name a[href*=/category/]");
                if (heading!=null && heading!=node) item.parent=id(link(heading));
            } else inspectParent(item,node);
            Entry previous=entries.get(item.id);
            if (previous==null) entries.put(item.id,item);
            else {
                if (previous.path.length()<path.length()) previous.path=path;
                if (previous.parent.isEmpty()) previous.parent=item.parent;
                if (previous.group.isEmpty()) previous.group=item.group;
            }
            if (entries.size()>5000) throw new IOException("分类目录过大");
        }
        if (entries.isEmpty()) throw new IOException("未能读取原站分类");
        Map<String,String> names=new HashMap<>();
        for (Entry entry:entries.values()) {
            names.merge(key(entry.name),entry.id,(a,b)->"");
            String[] parts=URI.create(entry.path).getPath().split("/");
            if (parts.length==4) names.putIfAbsent(key(parts[3]),entry.id);
        }
        JSONArray rows=new JSONArray();
        for (Entry item:entries.values()) {
            // Some indexes are flat and carry the ancestry in the option text.
            Matcher sep=SEPARATOR.matcher(item.name);
            int split=-1;
            while (sep.find()) split=sep.start();
            if (!nativeIndex && split>0 && item.group.isEmpty()) item.group=item.name.substring(0,split);
            if (!entries.containsKey(item.parent)) item.parent=names.getOrDefault(key(item.group),"");
            if (item.parent.equals(item.id)) item.parent="";
            if (!nativeIndex && item.parent.isEmpty() && item.group.isEmpty()) {
                String[] segments=URI.create(item.path).getPath().split("/");
                if (segments.length==4) {
                    String slug=segments[3];
                    // Require an exact parent prefix AND the child's visible name as suffix.
                    // This is only for grouping links already present in the index.
                    for (int i=slug.lastIndexOf('-');i>0;i=slug.lastIndexOf('-',i-1)) {
                        if (!key(slug.substring(i+1)).equals(key(item.name))) continue;
                        String parent=names.getOrDefault(key(slug.substring(0,i)),"");
                        if (!parent.equals(item.id)) item.parent=parent;
                        break;
                    }
                }
            }
            if (item.parent.isEmpty() && key(item.name).equals(key(item.group))) item.group="";
            rows.put(new JSONObject().put("id",item.id).put("path",item.path).put("name",item.name)
                    .put("parent",item.parent).put("group",item.parent.isEmpty()?item.group:""));
        }
        return rows;
    }
}
