package io.foldreader;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class SourceLinksTest {
    private static SourceLinks links(String query, boolean login) {
        return new SourceLinks(query, login, "", Collections.emptyList());
    }

    @Test public void loginOnlySwitchesBetweenKnownSites() {
        SourceLinks routes = links("https://example.org/", true);
        assertEquals("https://z-lib.sk/login", routes.next());
        assertEquals("https://z-lib.fm/login", routes.next());
        assertEquals("https://z-lib.ps/login", routes.next());
        for (String site : SourceLinks.BACKUP) assertEquals("https://" + site + "/login", routes.next());
        assertNull(routes.next());
        assertNull(routes.fallback());
    }

    @Test public void emptySearchOpensHome() {
        for (String q : new String[]{null,"  ",".",".."})
            assertEquals("https://z-lib.sk/", links(q,false).next());
    }

    @Test public void searchIsOnePathSegmentOnEveryAttempt() {
        assertEquals("https://z-lib.sk/s/%E7%A7%91%E5%B9%BB", links(" 科幻 ", false).next());
        SourceLinks routes = links("C++ / #?", false);
        assertEquals("https://z-lib.sk/s/C%2B%2B%20%2F%20%23%3F", routes.next());
        assertEquals("https://z-lib.fm/s/C%2B%2B%20%2F%20%23%3F", routes.next());
        assertEquals("https://z-lib.sk/s/https%3A%2F%2Fexample.org", links("https://example.org", false).next());
    }

    @Test public void freshAndCachedHostsAreDeduplicatedAndBounded() {
        SourceLinks routes = new SourceLinks("",false,"z-lib.fm",Arrays.asList("z-lib.new","z-lib.sk","example.org"));
        assertEquals("https://z-lib.fm/", routes.next());
        assertEquals("https://z-lib.new/", routes.next());
        assertEquals("https://z-lib.sk/", routes.next());
        assertEquals("https://z-lib.ps/", routes.next());
        assertNull(routes.next());
        routes.include(Arrays.asList("z-lib.new","z-library.new"));
        assertEquals("https://z-library.new/",routes.next());
        assertNull(routes.next());
        assertEquals("https://z-lib.sk/",new SourceLinks("",false,"z-lib.old", Collections.emptyList()).next());
    }

    @Test public void switchingToANewDirectoryEntryPreservesTheOriginalRequest() {
        SourceLinks routes = links("new book", false);
        for (int i=0; i<SourceLinks.BUILTIN.size()+SourceLinks.BACKUP.size(); i++) assertNotNull(routes.next());
        assertNull(routes.next());
        routes.include(SourceDirectory.parseDirectory(
                "<section id='useful_link_tab'><a href='https://z-library.new/'>site</a></section>"));
        assertEquals("https://z-library.new/s/new%20book",routes.next());
        assertNull(routes.next());
    }

    @Test public void discoveringASiteNeverGrantsItPasswordAccess() {
        Set<String> consent = Collections.singleton("z-lib.sk");
        long day = 86400000L, now = 30*day;
        assertTrue(SourceAccount.authorized("z-lib.sk",consent,0,now));
        assertFalse(SourceAccount.authorized("z-lib.fm",consent,0,now));
        assertFalse(SourceAccount.authorized("zh.z-lib.sk",consent,0,now));
        assertFalse(SourceAccount.authorized("z-lib.new",consent,0,now));
        assertFalse(SourceAccount.authorized("z-lib.new",consent,now+1,now));
        assertTrue(SourceAccount.authorized("z-lib.new",consent,now-day,now));
        assertFalse(SourceAccount.authorized("z-lib.new",consent,now-14*day,now));
    }

    @Test public void aMissingPathCanOnlyFallBackOnce() {
        SourceLinks routes = links("book", false);
        for (String url; (url = routes.next()) != null;) routes.missingRoute(url);
        assertEquals("https://z-lib.sk/", routes.fallback());
        routes.missingRoute("https://z-lib.sk/");
        assertNull(routes.fallback());
    }

    @Test public void rejectUntrustedRedirects() {
        SourceLinks routes = links("",false);
        for (String url : new String[]{"http://z-lib.sk/","https://z-lib.sk@evil.org/","https://evil.org@z-lib.sk/",
                "https://evil.z-lib.sk/", "https://z-lib.sk.example.org/", "https://z-lib.sk:8443",
                "https://example.org/https://z-lib.sk","https://z-lib.new/","javascript:alert(1)"})
            assertEquals("",routes.site(url));
        assertEquals("z-lib.sk",routes.site("https://zh.z-lib.sk/book/1"));
        assertEquals("z-lib.sk",routes.site("https://z-lib.sk:443/"));
    }

    @Test public void onlyReadScopedRootLinks() {
        String html = """
            <a href="https://z-lib.bad/">advertisement</a>
            <div id="useful_link_tab">
              <a href="https://z-lib.fm/">Library</a><a href="https://z-lib.fm">again</a>
              <a href="https://z-library.new/">new</a><a href="https://z-library.xyz/a">path</a>
              <a href="https://z-lib.bad/?x=1">query</a><a href="https://example.org/">other</a>
              <a href="https://name@z-lib.bad/">user</a><a href="http://z-lib.abc/">HTTP</a>
            </div>""";
        assertEquals(Arrays.asList("z-lib.fm","z-library.new"),SourceDirectory.parseDirectory(html));
        assertTrue(SourceDirectory.parseDirectory("<title>Access denied</title>").isEmpty());
        assertTrue(SourceDirectory.parseList("z-lib.fm\nevil.org").isEmpty());
        assertTrue(SourceDirectory.parseList("https://z-lib.sk/").isEmpty());
    }

    @Test public void refreshAndCacheHaveFiniteLifetimes() {
        long day = 86400000L, now = 30*day;
        assertTrue(SourceDirectory.due(now,0,0,false));
        assertFalse(SourceDirectory.due(now,now-day/2,now-day/2,false));
        assertTrue(SourceDirectory.due(now,now-day/2,now-day/2,true));
        assertFalse(SourceDirectory.due(now,0,now-1000,true));
        assertTrue(SourceDirectory.cached(now,now-14*day,"z-lib.new").isEmpty());
        assertEquals(Collections.singletonList("z-lib.new"),SourceDirectory.cached(now,now-day,"z-lib.new"));
    }

    @Test public void neverSwitchOnLoginOrRateLimitErrors() {
        for (int code : new int[]{401,403,429}) assertFalse(SourceLinks.retryStatus(code));
        for (int code : new int[]{404,408,410,500,502,504}) assertTrue(SourceLinks.retryStatus(code));
    }

    @Test public void oldDirectoryCannotSuppressDistinctBackups() {
        List<String> result = SourceDirectory.combine(SourceLinks.BUILTIN, SourceLinks.BACKUP);
        assertEquals(SourceLinks.BACKUP, result);
        SourceLinks old = new SourceLinks("", false, "", SourceLinks.BUILTIN);
        for (String site : SourceLinks.BACKUP) {
            assertEquals(site, old.site("https://" + site + "/"));
            assertFalse(SourceAccount.authorized(site,new HashSet<>(SourceLinks.BUILTIN),0,123456));
        }
        assertEquals(SourceLinks.BACKUP, SourceDirectory.combine(Collections.emptyList(),SourceLinks.BACKUP));
        List<String> merged = SourceDirectory.combine(Arrays.asList("z-lib.one","z-lib.two","z-lib.sk"), result);
        assertEquals(6, merged.size());
        assertEquals("z-lib.one", merged.get(0));
        assertEquals(merged, SourceDirectory.parseList(String.join("\n", merged)));
    }

    @Test public void verificationMustFinishBeforeLogin() {
        for (int status : new int[]{200,403,503,517})
            assertEquals(SourcePage.VERIFY, SourcePage.classify(status, "2"));
        assertEquals(SourcePage.LIBRARY, SourcePage.classify(200, "1"));
        for (int status : new int[]{503,517,502}) {
            assertEquals(SourcePage.NEXT, SourcePage.classify(status, "0"));
            assertEquals(SourcePage.NEXT, SourcePage.classify(status, "1"));
        }
        for (int status : new int[]{401,403,429})
            assertEquals(SourcePage.SHOW_ONLY, SourcePage.classify(status, "1"));
        assertEquals(SourcePage.NEXT, SourcePage.classify(200, null));
    }

    @Test public void externalRetryOnlyRebuildsOriginalRoute() {
        assertEquals("https://z-lib.sk/login", SourceLinks.browserEntry("z-lib.sk", "ignore", true));
        assertEquals("https://z-lib.sk/s/x%2Fy", SourceLinks.browserEntry("z-lib.sk", "x/y", false));
        assertThrows(IllegalArgumentException.class,
                () -> SourceLinks.browserEntry("z-lib.sk@evil.org", "x", false));
    }
}
