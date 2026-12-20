package io.foldreader;

import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import java.io.IOException;
import java.net.URI;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Fetch public metadata only. No user query, WebView cookies or account identifiers. */
final class SourceDirectory {
    static final String DIRECTORY = "https://go-to-library.sk/";
    private static final String MAINTAINED =
            "https://raw.githubusercontent.com/zklall/foldreader/main/config/source-hosts.txt";
    private static final long DAY = TimeUnit.DAYS.toMillis(1);
    private static final long RETRY = TimeUnit.MINUTES.toMillis(15);
    private static final int LIMIT = 6;

    private SourceDirectory() {}

    static boolean due(long now, long success, long attempt, boolean exhausted) {
        if (attempt > 0 && now >= attempt && now - attempt < RETRY) return false;
        return exhausted || success <= 0 || now < success || now - success >= DAY;
    }

    static List<String> cached(long now, long saved, String value) {
        if (saved <= 0 || now < saved || now - saved >= 14 * DAY) return Collections.emptyList();
        return parseList(value);
    }

    static List<String> parseList(String body) {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        for (String line : body.split("\n")) {
            String name = line.trim();
            if (!name.isEmpty() && !SourceLinks.validDomain(name)) return Collections.emptyList();
            if (!name.isEmpty()) names.add(name);
            if (names.size() > LIMIT) return Collections.emptyList();
        }
        return new ArrayList<>(names);
    }

    static List<String> parseDirectory(String html) {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        for (Element link : Jsoup.parse(html).select("#useful_link_tab a[href]")) {
            String href = link.attr("href").trim();
            String host = SourceLinks.host(href);
            if (!SourceLinks.validDomain(host)) continue;
            URI uri = URI.create(href);
            if (!uri.getRawPath().isEmpty() && !"/".equals(uri.getRawPath())) continue;
            if (uri.getRawQuery() != null || uri.getRawFragment() != null) continue;
            names.add(host);
            if (names.size() >= LIMIT) break;
        }
        return new ArrayList<>(names);
    }

    static List<String> fetch() {
        for (String url : new String[]{DIRECTORY, MAINTAINED}) {
            try {
                Connection session = Jsoup.newSession().followRedirects(false)
                        .timeout(4000).maxBodySize(512 * 1024);
                Connection.Response response = session.newRequest(url).execute();
                // Some directories initialize a session with a single same-URL redirect.
                if (DIRECTORY.equals(url) && response.statusCode() == 307
                        && DIRECTORY.equals(response.header("Location")))
                    response = session.newRequest(url).execute();
                if (response.statusCode() != 200 || !url.equals(response.url().toString())) continue;
                String body = response.body();
                List<String> names = DIRECTORY.equals(url) ? parseDirectory(body)
                        : body.length() <= 512 ? parseList(body) : Collections.emptyList();
                if (!names.isEmpty()) return names;
            } catch (IOException | RuntimeException ignored) {
                // The last valid list and bundled sites stay available while offline.
            }
        }
        return Collections.emptyList();
    }
}
