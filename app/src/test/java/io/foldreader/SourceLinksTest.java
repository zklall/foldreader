package io.foldreader;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class SourceLinksTest {
    @Test public void loginHasFixedOrigin() {
        assertEquals("https://z-lib.sk/login", SourceLinks.start("", true));
        assertEquals(SourceLinks.LOGIN, SourceLinks.start("https://example.org/", true));
    }

    @Test public void emptySearchOpensHome() {
        assertEquals("https://z-lib.sk/", SourceLinks.start(null, false));
        assertEquals(SourceLinks.HOME, SourceLinks.start("  ", false));
        assertEquals(SourceLinks.HOME, SourceLinks.start("..", false));
    }

    @Test public void searchIsOnePathSegment() {
        assertEquals("https://z-lib.sk/s/%E7%A7%91%E5%B9%BB", SourceLinks.start(" 科幻 ", false));
        assertEquals("https://z-lib.sk/s/C%2B%2B%20%2F%20%23%3F", SourceLinks.start("C++ / #?", false));
        assertEquals("https://z-lib.sk/s/https%3A%2F%2Fexample.org", SourceLinks.start("https://example.org", false));
    }
}
