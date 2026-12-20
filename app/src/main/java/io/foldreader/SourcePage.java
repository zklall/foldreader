package io.foldreader;

/** Decide what to do before a page can be remembered or offered credentials. */
enum SourcePage {
    LIBRARY, VERIFY, SHOW_ONLY, NEXT;

    static SourcePage classify(int status, String result) {
        if ("2".equals(result) && (status == 200 || status == 403 || status == 503 || status == 517))
            return VERIFY;
        if (status >= 400 && !SourceLinks.retryStatus(status)) return SHOW_ONLY;
        if (status == 200 && "1".equals(result)) return LIBRARY;
        return NEXT;
    }
}
