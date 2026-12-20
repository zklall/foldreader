package io.foldreader;

import java.io.*;
import java.net.URL;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReleasesTest {
    private static final String HASH = "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

    private JSONObject release() throws Exception {
        JSONObject apk = new JSONObject().put("name", "FoldReader-1.10.0.apk").put("id", 9)
                .put("state", "uploaded").put("digest", HASH).put("size", 3);
        return new JSONObject().put("tag_name", "v1.10.0").put("prerelease", false).put("draft", false)
                .put("assets", new JSONArray().put(new JSONObject().put("name", "other.apk")).put(apk));
    }

    @Test public void onlyUpgradeToStable() throws Exception {
        assertEquals(9, Releases.parse(release(), "1.9.7").id);
        assertNull(Releases.parse(release(), "1.10.0"));
        assertNull(Releases.parse(release(), "2.0.0"));
        assertNull(Releases.parse(release().put("prerelease",true), "1.0.0"));
        assertNull(Releases.parse(release().put("draft",true), "1.0.0"));
        assertThrows(IOException.class, () -> Releases.newer("1.4.0-rc", "1.3.0"));
    }

    @Test public void requireExactAssetAndDigest() throws Exception {
        for (String key : new String[]{"name", "digest", "size", "state", "id"}) {
            JSONObject release = release();
            release.getJSONArray("assets").getJSONObject(1).put(key,
                    key.equals("size") || key.equals("id") ? -1 : "invalid");
            assertThrows(IOException.class, () -> Releases.parse(release, "1.0.0"));
        }
    }

    @Test public void restrictRedirects() throws Exception {
        assertTrue(Releases.trusted(new URL("https://release-assets.githubusercontent.com/path")));
        for (String link : new String[]{"http://api.github.com/", "https://github.com.evil.test/",
                "https://github.com@evil.test/", "https://github.com:8443/", "https://evil.test@github.com/"})
            assertFalse(Releases.trusted(new URL(link)));
    }

    @Test public void rejectTruncatedOversizedAndChangedContent() throws Exception {
        Releases.Asset file = Releases.parse(release(), "1.0.0");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Releases.copyVerified(new ByteArrayInputStream("abc".getBytes()), bytes, file, p -> assertEquals(100,p));
        assertEquals("abc", bytes.toString());
        for (String body : new String[]{"", "ab", "abcd", "abd"})
            assertThrows(IOException.class, () -> Releases.copyVerified(
                    new ByteArrayInputStream(body.getBytes()), bytes, file, p -> {}));
    }
}
