package io.foldreader;

import java.io.*;
import java.net.URL;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReleasesTest {
    private static final String TAG = "https://github.com/zklall/foldreader/releases/tag/v1.10.0";
    private static final String HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String CHECKSUM = HASH + "  FoldReader-1.10.0.apk\n";

    @Test public void onlyUpgradeToStableTagInThisRepo() throws Exception {
        assertEquals("1.10.0", Releases.upgradeVersion(TAG, "1.9.7"));
        assertNull(Releases.upgradeVersion(TAG, "1.10.0"));
        assertNull(Releases.upgradeVersion(TAG, "2.0.0"));
        for (String bad : new String[]{null, TAG + "-rc", TAG + "/../latest", TAG + "?x=1",
                TAG.replace("https:", "http:"), TAG.replace("zklall", "other")})
            assertThrows(IOException.class, () -> Releases.upgradeVersion(bad, "1.0.0"));
    }

    @Test public void compareOptionalRevisionNumerically() throws Exception {
        String tag = TAG.replace("1.10.0", "1.9.3");
        assertEquals("1.9.3", Releases.upgradeVersion(tag, "1.9.2"));
        assertEquals("1.9.3.1", Releases.upgradeVersion(tag + ".1", "1.9.3"));
        assertEquals("1.9.3.10", Releases.upgradeVersion(tag + ".10", "1.9.3.9"));
        assertEquals("1.10.0", Releases.upgradeVersion(TAG, "1.9.3.10"));
        assertNull(Releases.upgradeVersion(tag, "1.9.3.1"));
        assertNull(Releases.upgradeVersion(tag + ".0", "1.9.3"));
        assertNull(Releases.upgradeVersion(tag + ".1", "1.9.3.1"));
        assertEquals(HASH, new Releases.Asset("1.9.3.1", CHECKSUM.replace("1.10.0","1.9.3.1")).digest);
        for (String bad : new String[]{"1.9", "1.9.3.", "1.9.3.-1", "1.9.3.1.2", "1.9.3.123456789", "1.9.3.1-rc"})
            assertThrows(IOException.class, () -> Releases.newer(bad, "1.9.3"));
    }

    @Test public void requireExactAssetAndDigest() throws Exception {
        assertEquals(HASH, new Releases.Asset("1.10.0", CHECKSUM).digest);
        for (String bad : new String[]{"", HASH, CHECKSUM.replace("1.10.0", "1.9.0"),
                CHECKSUM.replace("ba78", "xxx0"), CHECKSUM + CHECKSUM})
            assertThrows(IOException.class, () -> new Releases.Asset("1.10.0", bad));
    }

    @Test public void distinguishLimitsFromRedirectsAndAccessErrors() throws Exception {
        Releases.checkStatus(302, null);
        Releases.checkStatus(302, "0");
        assertThrows(Releases.RateLimited.class, () -> Releases.checkStatus(429, null));
        assertThrows(Releases.RateLimited.class, () -> Releases.checkStatus(403, "30"));
        for (int code : new int[]{403, 404, 503}) {
            IOException e = assertThrows(IOException.class, () -> Releases.checkStatus(code, null));
            assertFalse(e instanceof Releases.RateLimited);
        }
    }

    @Test public void retryAfterSupportsSecondsDatesAndFallback() {
        assertEquals(31000, new Releases.RateLimited("30", 1000).retryAt);
        assertEquals(120000, new Releases.RateLimited("Thu, 01 Jan 1970 00:02:00 GMT", 1000).retryAt);
        for (String header : new String[]{null, "invalid", "999999999999999999999"})
            assertEquals(61000, new Releases.RateLimited(header, 1000).retryAt);
    }

    @Test public void restrictRedirects() throws Exception {
        assertTrue(Releases.trusted(new URL("https://release-assets.githubusercontent.com/path")));
        for (String link : new String[]{"https://api.github.com/", "http://github.com/", "https://github.com.evil.test/",
                "https://github.com@evil.test/", "https://github.com:8443/", "https://evil.test@github.com/"})
            assertFalse(Releases.trusted(new URL(link)));
    }

    @Test public void rejectTruncatedOversizedAndChangedContent() throws Exception {
        Releases.Asset file = new Releases.Asset("1.10.0", CHECKSUM);
        for (long length : new long[]{3, -1}) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            assertEquals(3, Releases.copyVerified(new ByteArrayInputStream("abc".getBytes()), bytes,
                    file, length, p -> assertEquals(100, p)));
            assertEquals("abc", bytes.toString());
            for (String body : new String[]{"", "ab", "abcd", "abd"})
                assertThrows(IOException.class, () -> Releases.copyVerified(
                        new ByteArrayInputStream(body.getBytes()), bytes, file, length, p -> {}));
        }
        for (long length : new long[]{0, 2, 4, 104857601})
            assertThrows(IOException.class, () -> Releases.copyVerified(new ByteArrayInputStream("abc".getBytes()),
                    new ByteArrayOutputStream(), file, length, p -> {}));
    }
}
