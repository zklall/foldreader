package io.foldreader;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.JSONArray;

/** A subset of account search results. A title or a tag alone cannot prove membership. */
final class CategoryMatches {
    interface Assets { InputStream open() throws IOException; }
    private final Assets assets;
    private JSONArray directory;
    final AccountCatalogPage web=new AccountCatalogPage();

    CategoryMatches(Assets assets) { this.assets=assets; }

    static final class Topic {
        final String term;
        final Set<String> ids;
        Topic(String term,Set<String> ids) {
            this.term=term;
            this.ids=ids;
        }
        boolean contains(SourceApi.Book book) {
            return !Collections.disjoint(ids,book.categoryIds);
        }
    }

    Topic lookup(Browse.Request request) throws Exception {
        if (directory==null) {
            // Use the exact same ID hierarchy as the offline category picker.
            StringBuilder script=new StringBuilder();
            try (Reader in=new InputStreamReader(assets.open(),StandardCharsets.UTF_8)) {
                char[] data=new char[4096];
                int n;
                while ((n=in.read(data))!=-1) script.append(data,0,n);
            }
            String marker="const nativeCategories=";
            int start=script.indexOf(marker);
            if (start<0) throw new IOException("本地分类目录异常");
            directory=new JSONArray(script.substring(start+marker.length()));
        }
        String id=CategoryDirectory.id(request.category);
        String term="";
        Set<String> ids=new HashSet<>();
        for (int i=0;i<directory.length();i++) {
            JSONArray row=directory.getJSONArray(i);
            if (row.getString(0).equals(id)) {
                boolean translated=request.language.equals("zh") ||
                        (request.language.equals("prefer") && row.getString(1).isEmpty());
                term=translated?row.optString(5,row.getString(2)):row.getString(2);
                ids.add(id);
            }
            if (id.equals(row.getString(1))) ids.add(row.getString(0));
        }
        if (term.isEmpty()) throw new IOException("本地目录中没有此分类");
        return new Topic(term,ids);
    }
}
