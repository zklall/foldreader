package io.foldreader;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URLEncoder;
import java.util.*;

/** One bounded sequence per explicit home, login or search action. Never store arbitrary URLs. */
final class SourceLinks {
    static final List<String> BUILTIN = Collections.unmodifiableList(
            Arrays.asList("z-lib.sk", "z-lib.fm", "z-lib.ps"));
    // Offline copy of the public list. Never extend the account's initial consent to these sites.
    static final List<String> BACKUP = Collections.unmodifiableList(
            Arrays.asList("z-library.gy", "z-library.qa", "z-library.sk", "z-lib.gd", "z-library.website"));
    private final String path;
    private final Set<String> tried = new HashSet<>();
    private final LinkedHashSet<String> hosts = new LinkedHashSet<>();
    private String preferred;
    private String homeFallback;
    private boolean usedHome;

    SourceLinks(String query, boolean login, String last, List<String> refreshed) {
        path = route(query, login);
        include(refreshed);
        hosts.addAll(BUILTIN);
        if (BUILTIN.containsAll(refreshed)) include(BACKUP);
        if (hosts.contains(last)) preferred = last;
    }

    void include(List<String> candidates) {
        for (String host : candidates) {
            if (validDomain(host) && hosts.size() < 12) hosts.add(host);
        }
    }

    static boolean validDomain(String host) {
        return host != null && host.matches("z-lib(?:rary)?\\.[a-z]{2,12}");
    }

    static String host(String url) {
        try {
            URI u = new URI(url);
            if (!"https".equals(u.getScheme()) || u.getHost() == null || u.getRawUserInfo() != null
                    || (u.getPort() != -1 && u.getPort() != 443)) return "";
            return u.getHost().toLowerCase(Locale.ROOT);
        } catch (Exception e) { return ""; }
    }

    // Accept an approved site or its language/www subdomain, never a substring match.
    String site(String url) {
        String name = host(url);
        if (hosts.contains(name)) return name;
        int dot = name.indexOf('.');
        if (dot > 0 && name.substring(0, dot).matches("www|[a-z]{2}(-[a-z]{2})?")
                && hosts.contains(name.substring(dot + 1))) return name.substring(dot + 1);
        return "";
    }

    String next() {
        if (preferred != null && tried.add(preferred)) return "https://" + preferred + "/" + path;
        for (String name : hosts) {
            if (tried.add(name)) return "https://" + name + "/" + path;
        }
        return null;
    }

    static String browserEntry(String host, String query, boolean login) {
        if (!validDomain(host)) throw new IllegalArgumentException();
        return "https://" + host + "/" + route(query, login);
    }

    void missingRoute(String url) {
        String name = site(url);
        if (!usedHome && !path.isEmpty() && homeFallback == null && !name.isEmpty())
            homeFallback = "https://" + name + "/";
    }

    String fallback() {
        usedHome = true;
        String url = homeFallback;
        homeFallback = null;
        return url;
    }

    static boolean retryStatus(int code) {
        return code == 404 || code == 410 || code == 408 || (code >= 500 && code < 600);
    }

    private static String route(String query, boolean login) {
        if (login) return "login";
        String text = query == null ? "" : query.trim();
        if (text.isEmpty() || text.equals(".") || text.equals("..")) return "";
        try {
            return "s/" + URLEncoder.encode(text, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
