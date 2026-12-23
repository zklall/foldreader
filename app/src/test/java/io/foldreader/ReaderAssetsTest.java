package io.foldreader;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.json.JSONArray;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReaderAssetsTest {
    private static final Path assets = Path.of("src/main/assets");

    private static String asset(String name) throws Exception {
        return new String(Files.readAllBytes(assets.resolve(name)), StandardCharsets.UTF_8);
    }

    @Test public void everyEntrypointDependencyCanBeServedByAndroid() throws Exception {
        var page = Jsoup.parse(asset("index.html"));
        var files = page.select("script[src], link[rel=stylesheet][href]");
        assertFalse(files.isEmpty());
        for (Element node : files) {
            String name = node.attr(node.hasAttr("src") ? "src" : "href");
            assertTrue(name, MainActivity.isUiAsset("/"+name));
            assertTrue(name, Files.isRegularFile(assets.resolve(name)));
        }
        assertFalse(MainActivity.isUiAsset("/../categories.js"));
    }

    @Test public void everyBundledCategoryHasAnAcceptedRouteAndMatchingId() throws Exception {
        String script = asset("categories.js");
        JSONArray items = new JSONArray(script.substring(script.indexOf("const nativeCategories=[")
                +"const nativeCategories=".length()));
        assertEquals(843,items.length());
        java.util.Set<String> labels=new java.util.HashSet<>();
        for (int i=0;i<items.length();i++) {
            JSONArray item = items.getJSONArray(i);
            String path = item.getString(3);
            assertEquals(path,CategoryDirectory.path(path));
            assertEquals(item.getString(0),CategoryDirectory.id(path));
            assertFalse(item.getString(4).isEmpty());
            String label=item.getString(5);
            assertTrue(path+" needs a Chinese name",label.matches(".*[一-鿿].*"));
            assertTrue(path+" duplicates a sibling name",labels.add(item.getString(1)+"/"+label));
        }
    }
}
