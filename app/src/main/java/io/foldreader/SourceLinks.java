package io.foldreader;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;

/** Only the search text comes from the local UI. The app owns the entry point. */
final class SourceLinks {
    static final String HOME = "https://z-lib.sk/";
    static final String LOGIN = HOME + "login";

    private SourceLinks() {}

    static String start(String query, boolean login) {
        if (login) return LOGIN;
        String text = query == null ? "" : query.trim();
        if (text.isEmpty() || text.equals(".") || text.equals("..")) return HOME;
        try {
            return HOME + "s/" + URLEncoder.encode(text, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
