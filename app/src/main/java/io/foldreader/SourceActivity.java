package io.foldreader;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.net.URI;
import java.net.URL;
import java.net.HttpURLConnection;
import java.util.Locale;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// The remote browser has no JavaScript bridge and cannot access the reader's local files.
public final class SourceActivity extends BaseActivity {
    private WebView web;
    private TextView domain;
    private ProgressBar progress;
    private boolean loadingBook;
    private SourceSignIn signIn;

    private static final java.util.concurrent.ExecutorService DIRECTORY_IO =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private android.content.SharedPreferences prefs;
    private FrameLayout viewer;
    private SourceLinks routes;
    private boolean refreshing, waiting, opening;
    private String query;
    private boolean login;
    private String pageScript, lastProblem, browserHost;
    private int attempts;
    private final Runnable timeout = () -> { if (opening) failed(web, "连接超时"); };

    private ImageButton action(int drawable, String label, View.OnClickListener listener) {
        ImageButton button = new ImageButton(this);
        button.setContentDescription(label);
        button.setTooltipText(label);
        button.setBackgroundResource(android.R.drawable.list_selector_background);
        button.setImageResource(drawable);
        button.setOnClickListener(listener);
        return button;
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    static boolean secure(String url) {
        try {
            URI uri = new URI(url);
            return "https".equals(uri.getScheme()) && uri.getHost() != null
                    && uri.getRawUserInfo() == null && !uri.getHost().equalsIgnoreCase("reader.invalid");
        } catch (Exception e) { return false; }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("source-directory", MODE_PRIVATE);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                getAssets().open("source-page.js"), "UTF-8"))) {
            StringBuilder script = new StringBuilder();
            for (String line; (line = reader.readLine()) != null;) script.append(line).append('\n');
            pageScript = script.toString();
        } catch (IOException e) { toast("无法读取书源配置"); finish(); return; }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(action(R.drawable.close, "关闭", v -> finish()), dp(48),-1);
        domain = new TextView(this);
        domain.setTextColor(Color.parseColor("#202B28"));
        domain.setGravity(Gravity.CENTER);
        domain.setTextDirection(View.TEXT_DIRECTION_LTR);
        domain.setTextSize(14);
        domain.setMaxLines(2);
        bar.addView(domain,new LinearLayout.LayoutParams(0,-1,1));
        bar.addView(action(R.drawable.switch_site, "切换书源", v -> {
            if (!loadingBook && !waiting) {
                if (web == null) begin(query, login);
                else { lastProblem = "已切换全部入口"; advance(); }
            }
        }), dp(48),-1);
        bar.addView(action(R.drawable.refresh, "刷新", v -> {
            if (loadingBook) return;
            if (web == null || (opening && !web.isShown())) begin(query, login);
            else web.reload();
        }), dp(48),-1);
        bar.addView(action(R.drawable.home, "首页", v -> begin("", false)), dp(48),-1);
        root.addView(bar,-1,dp(54));
        progress = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        root.addView(progress,-1,dp(3));
        viewer = new FrameLayout(this);
        root.addView(viewer,new LinearLayout.LayoutParams(-1,0,1));
        display(root);
        begin(getIntent().getStringExtra("query"), getIntent().getBooleanExtra("login", false));
    }

    private List<String> cached() {
        return SourceDirectory.cached(System.currentTimeMillis(), prefs.getLong("saved", 0),
                prefs.getString("sites", ""));
    }

    private void refreshDirectory(boolean exhausted) {
        long now = System.currentTimeMillis();
        if (refreshing || !SourceDirectory.due(now, prefs.getLong("saved", 0),
                prefs.getLong("attempt", 0), exhausted)) return;
        refreshing = true;
        prefs.edit().putLong("attempt", now).apply();
        DIRECTORY_IO.execute(() -> {
            List<String> names = SourceDirectory.fetch();
            if (!names.isEmpty()) {
                prefs.edit().putLong("saved", System.currentTimeMillis())
                        .putString("sites", String.join("\n", names)).apply();
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                refreshing = false;
                routes.include(names);
                if (waiting) advance();
            });
        });
    }

    private void begin(String query, boolean login) {
        if (loadingBook) return;
        this.query = query;
        this.login = login;
        attempts = 0;
        lastProblem = "未连接";
        browserHost = null;
        routes = new SourceLinks(query, login, prefs.getString("last", ""), cached());
        refreshDirectory(false);
        advance();
    }

    private void disposeWeb() {
        viewer.removeCallbacks(timeout);
        opening = false;
        if (signIn != null) signIn.close();
        WebView previous = web;
        web = null;
        viewer.removeAllViews();
        if (previous != null) {
            previous.stopLoading();
            previous.destroy();
        }
    }

    private void advance() {
        waiting = false;
        disposeWeb();
        String entry = routes.next();
        if (entry == null) {
            refreshDirectory(true);
            if (refreshing) {
                waiting = true;
                domain.setText("正在检查书源…");
                progress.setIndeterminate(true);
                return;
            }
            entry = routes.fallback();
        }
        progress.setIndeterminate(false);
        progress.setProgress(0);
        if (entry == null) {
            domain.setText("已尝试 " + attempts + " 个入口");
            LinearLayout options = new LinearLayout(this);
            options.setOrientation(LinearLayout.VERTICAL);
            options.setGravity(Gravity.CENTER);
            TextView issue = new TextView(this);
            issue.setText(lastProblem);
            issue.setPadding(0, 0, 0, dp(12));
            issue.setTextColor(Color.parseColor("#202B28"));
            options.addView(issue);
            Button retry = new Button(this);
            retry.setText("重新连接");
            retry.setOnClickListener(v -> begin(query, login));
            options.addView(retry);
            if (browserHost != null) {
                Button external = new Button(this);
                external.setText("在浏览器打开 " + browserHost);
                external.setOnClickListener(v -> {
                    // Reconstruct the initial request. Do not forward cookies, form data or redirects.
                    Uri url = Uri.parse(SourceLinks.browserEntry(browserHost, query, login));
                    try { startActivity(new Intent(Intent.ACTION_VIEW, url)); }
                    catch (android.content.ActivityNotFoundException e) { toast("未找到浏览器"); }
                });
                options.addView(external);
            }
            viewer.addView(options, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            return;
        }
        attempts++;
        if (browserHost == null) browserHost = SourceLinks.host(entry);
        opening = true;
        domain.setText(SourceLinks.host(entry));
        web = new WebView(this);
        web.setVisibility(View.INVISIBLE);
        viewer.addView(web, new FrameLayout.LayoutParams(-1, -1));
        viewer.postDelayed(timeout, 12000);
        signIn = new SourceSignIn(this, web, login);
        configure(web);
        web.loadUrl(entry);
    }

    // Always change WebViews outside Chromium callbacks. Events from earlier attempts are stale.
    private void failed(WebView view, String problem) {
        if (view != web || !opening) return;
        lastProblem = problem;
        if (signIn != null) signIn.close();
        opening = false;
        viewer.removeCallbacks(timeout);
        viewer.post(() -> {
            if (web == view && !isFinishing() && !isDestroyed()) advance();
        });
    }

    private void reveal(WebView view, String site) {
        if (view != web || !opening) return;
        opening = false;
        viewer.removeCallbacks(timeout);
        view.setVisibility(View.VISIBLE);
        if (!site.isEmpty()) prefs.edit().putString("last", site).apply();
    }

    private void configure(WebView browser) {
        WebSettings settings = browser.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager.getInstance().setAcceptThirdPartyCookies(browser,false);
        browser.setWebViewClient(new WebViewClient() {
            private int httpStatus = 200;
            private int navigation;
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest r) {
                if (view != web) return true;
                String url = r.getUrl().toString();
                if (!r.isForMainFrame()) return !secure(url);
                if (!routes.site(url).isEmpty()) return false;
                if (opening) failed(view, "未验证的跳转");
                else toast("已阻止跳转到未验证的站点");
                return true;
            }
            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                if (view != web) return;
                if (routes.site(url).isEmpty()) {
                    view.stopLoading();
                    if (opening) failed(view, "未验证的跳转");
                    else toast("已阻止跳转到未验证的站点");
                    return;
                }
                navigation++;
                httpStatus = 200;
                domain.setText(SourceLinks.host(url));
                if (opening && view.getVisibility() == View.VISIBLE) {
                    viewer.removeCallbacks(timeout);
                    viewer.postDelayed(timeout, 12000);
                }
            }
            @Override public void onPageFinished(WebView view, String url) {
                if (view != web || url == null || !url.equals(view.getUrl())) return;
                CookieManager.getInstance().flush();
                if (!opening) {
                    if (view.isShown() && !routes.site(url).isEmpty()) signIn.inspect(url);
                    return;
                }
                String site = routes.site(url);
                if (site.isEmpty()) { failed(view, "未验证的跳转"); return; }
                int generation = navigation;
                view.evaluateJavascript(pageScript, result -> {
                    if (view != web || !opening || generation != navigation || !url.equals(view.getUrl())) return;
                    switch (SourcePage.classify(httpStatus, result)) {
                        case LIBRARY:
                            reveal(view, site);
                            signIn.inspect(url);
                            break;
                        case VERIFY:
                            // Keep the page interactive. Only a subsequent, verified library page may sign in.
                            viewer.removeCallbacks(timeout);
                            view.setVisibility(View.VISIBLE);
                            browserHost = site;
                            break;
                        case SHOW_ONLY:
                            signIn.close();
                            reveal(view, "");
                            if (httpStatus == 403) toast("站点拒绝访问（403）");
                            break;
                        case NEXT:
                            failed(view, httpStatus == 200 ? "无法识别书源页面" :
                                    "站点响应异常（" + httpStatus + "）");
                            break;
                    }
                });
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (v != web || !r.isForMainFrame()) return;
                if (opening) failed(v, e.getErrorCode() == ERROR_HOST_LOOKUP ? "域名解析失败" :
                        e.getErrorCode() == ERROR_TIMEOUT ? "连接超时" : "网络连接失败");
                else toast("无法连接书源，请稍后重试");
            }
            @Override public void onReceivedSslError(WebView v, SslErrorHandler handler,
                    android.net.http.SslError error) {
                handler.cancel();
                if (v == web && opening && java.util.Objects.equals(error.getUrl(), v.getUrl())) failed(v, "安全证书异常");
            }
            @Override public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse response) {
                if (v != web || !r.isForMainFrame()) return;
                if (!opening) { signIn.close(); return; }
                httpStatus = response.getStatusCode();
                if (httpStatus == 401 || httpStatus == 429) {
                    signIn.close();
                    reveal(v, "");
                } else if (httpStatus == 404 || httpStatus == 410) {
                    routes.missingRoute(r.getUrl().toString());
                    failed(v, "页面不存在（" + httpStatus + "）");
                }
                // A 503 can contain a working browser check. Classify the document after loading.
            }
        });
        browser.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int value) {
                if (v == web && !loadingBook) progress.setProgress(value == 100 ? 0 : value);
            }
        });
        browser.setDownloadListener((url, ua, disposition, mime, length) -> {
            if (browser != web || opening) return;
            if (!secure(url)) { toast("仅支持 HTTPS 直链，可用浏览器下载后导入"); return; }
            if (loadingBook) { toast("正在下载，请稍候"); return; }
            String name = URLUtil.guessFileName(url,disposition,mime);
            String ref = web.getUrl();
            try (InputStream input = getAssets().open("subjects.js");
                 BufferedReader r = new BufferedReader(new InputStreamReader(input, "UTF-8"))) {
                StringBuilder script = new StringBuilder();
                for (String line; (line = r.readLine()) != null;) script.append(line).append('\n');
                Matcher match = Pattern.compile("/(?:dl|download)/(\\d{1,20})(?:/|$)").matcher(Uri.parse(url).getPath());
                String id = match.find() ? match.group(1) : "";
                web.evaluateJavascript("(" + script + ")(" + JSONObject.quote(id) + ")", result -> {
                    if (browser == web && !isFinishing() && !isDestroyed())
                        confirmDownload(url,ua,name,ref,parseMetadata(result));
                });
            } catch (IOException e) {
                confirmDownload(url,ua,name,ref,new Metadata());
            }
        });
    }

    static List<String> parseSubjects(String result) {
        List<String> subjects = new ArrayList<>();
        if (result == null || result.length() > 24000) return subjects;
        try {
            JSONArray array = new JSONArray(result);
            for (int i = 0; i < array.length() && subjects.size() < 32; i++) {
                if (!(array.opt(i) instanceof String)) continue;
                String s = array.getString(i).trim();
                if (!s.isEmpty() && s.length() <= 80 && !subjects.contains(s)
                        && !s.matches("(?s).*[\\p{Cntrl}<>\\u202a-\\u202e].*")) subjects.add(s);
            }
        } catch (org.json.JSONException ignored) {}
        return subjects;
    }

    static final class Metadata {
        List<String> subjects = new ArrayList<>();
        final List<String> covers = new ArrayList<>();
    }

    static Metadata parseMetadata(String json) {
        Metadata data = new Metadata();
        if (json == null || json.length() > 42000) return data;
        try {
            JSONObject obj = new JSONObject(json);
            JSONArray tags = obj.optJSONArray("subjects");
            if (tags != null) data.subjects = parseSubjects(tags.toString());
            JSONArray images = obj.optJSONArray("covers");
            if (images != null) for (int i=0; i<images.length() && data.covers.size()<4; i++) {
                String url = images.optString(i, "");
                if (url.length() <= 2048 && secure(url) && !data.covers.contains(url)) data.covers.add(url);
            }
        } catch (org.json.JSONException ignored) {}
        return data;
    }

    private void confirmDownload(String url, String ua, String name, String ref, Metadata data) {
        List<String> subjects = data.subjects;
        String labels = subjects.isEmpty() ? "" : "\n\n书源标签 · " +
                String.join("、", subjects.subList(0,Math.min(4,subjects.size()))) +
                (subjects.size() > 4 ? "…" : "");
        new AlertDialog.Builder(this).setIcon(R.drawable.download).setTitle("下载到书架")
            .setMessage(name + "\n" + Uri.parse(url).getHost() + labels)
            .setNegativeButton("取消",null)
            .setPositiveButton("下载", (d,i) -> {
                loadingBook = true;
                progress.setIndeterminate(true);
                domain.setText("下载中…");
                IO.execute(() -> download(url,ua,name,ref,data));
            }).show();
    }

    private void download(String url, String agent, String name, String ref, Metadata data) {
        try {
            for (int hops = 0; hops <= 6 && secure(url); hops++) {
                HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                try {
                    conn.setInstanceFollowRedirects(false);
                    conn.setConnectTimeout(18000);
                    conn.setReadTimeout(45000);
                    conn.setRequestProperty("User-Agent",agent);
                    // Resolve fresh cookies per hop, never forward a previous host's credentials.
                    String cookie = CookieManager.getInstance().getCookie(url);
                    if (cookie != null) conn.setRequestProperty("Cookie",cookie);
                    if (secure(ref) && URI.create(ref).getAuthority().equals(URI.create(url).getAuthority()))
                        conn.setRequestProperty("Referer",ref);
                    int status = conn.getResponseCode();
                    if (status >= 300 && status < 400) {
                        url = new URL(conn.getURL(),conn.getHeaderField("Location")).toString();
                        continue;
                    }
                    if (status != 200) throw new IOException("下载失败，请检查登录状态或下载额度");
                    String type = conn.getContentType();
                    String mime = type == null ? "" : type.split(";")[0].toLowerCase(Locale.ROOT);
                    if (mime.contains("html")) throw new IOException("书源返回了网页，请重新登录或检查下载额度");
                    String id = save(conn.getInputStream(),name,mime,data.subjects);
                    Covers.download(new File(getFilesDir(),id),data.covers,agent);
                    runOnUiThread(() -> { setResult(RESULT_OK,new Intent()); finish(); });
                    return;
                } finally { conn.disconnect(); }
            }
            throw new IOException("无法跟随下载链接");
        } catch (Exception e) {
            error(e);
            runOnUiThread(() -> {
                loadingBook = false;
                progress.setIndeterminate(false);
                if (!isDestroyed() && web != null && web.getUrl() != null) domain.setText(Uri.parse(web.getUrl()).getHost());
            });
        }
    }

    @Override public void onBackPressed() {
        if (web != null && !opening && web.canGoBack()) web.goBack(); else finish();
    }
    @Override protected void onDestroy() { disposeWeb(); super.onDestroy(); }
}
