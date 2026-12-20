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

// The remote browser has no JavaScript bridge and cannot access the reader's local files.
public final class SourceActivity extends BaseActivity {
    private WebView web;
    private TextView domain;
    private ProgressBar progress;
    private String home;
    private boolean loadingBook;

    private TextView action(String label, View.OnClickListener listener) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(Color.parseColor("#184F48"));
        t.setTextSize(16);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14),0,dp(14),0);
        t.setOnClickListener(listener);
        return t;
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
        home = getIntent().getStringExtra("host");
        if (!secure(home)) { finish(); return; }
        String query = getIntent().getStringExtra("query").trim();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(action("关闭", v -> finish()), -2,-1);
        domain = action("", v -> web.reload());
        domain.setTextSize(14);
        domain.setMaxLines(2);
        bar.addView(domain,new LinearLayout.LayoutParams(0,-1,1));
        bar.addView(action("首页", v -> web.loadUrl(home)), -2,-1);
        root.addView(bar,-1,dp(54));
        progress = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        root.addView(progress,-1,dp(3));
        web = new WebView(this);
        root.addView(web,new LinearLayout.LayoutParams(-1,0,1));
        display(root);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest r) {
                return !secure(r.getUrl().toString());
            }
            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                domain.setText(Uri.parse(url).getHost());
            }
            @Override public void onPageFinished(WebView view, String url) {
                CookieManager.getInstance().flush();
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) toast("无法打开，请检查网络或更换已确认的书源域名");
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int value) {
                if (!loadingBook) progress.setProgress(value == 100 ? 0 : value);
            }
        });
        web.setDownloadListener((url, ua, disposition, mime, length) -> {
            if (!secure(url)) { toast("仅支持 HTTPS 直链，可用浏览器下载后导入"); return; }
            if (loadingBook) { toast("正在下载，请稍候"); return; }
            String name = URLUtil.guessFileName(url,disposition,mime);
            String ref = web.getUrl();
            try (InputStream input = getAssets().open("subjects.js");
                 BufferedReader r = new BufferedReader(new InputStreamReader(input, "UTF-8"))) {
                StringBuilder script = new StringBuilder();
                for (String line; (line = r.readLine()) != null;) script.append(line).append('\n');
                web.evaluateJavascript(script.toString(), result -> {
                    if (!isFinishing() && !isDestroyed())
                        confirmDownload(url,ua,name,ref,parseSubjects(result));
                });
            } catch (IOException e) {
                confirmDownload(url,ua,name,ref,new ArrayList<>());
            }
        });
        web.loadUrl(query.isEmpty() ? home : home + "/s/" + Uri.encode(query));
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

    private void confirmDownload(String url, String ua, String name, String ref, List<String> subjects) {
        String labels = subjects.isEmpty() ? "" : "\n\n书源标签 · " +
                String.join("、", subjects.subList(0,Math.min(4,subjects.size()))) +
                (subjects.size() > 4 ? "…" : "");
        new AlertDialog.Builder(this).setTitle("下载到本地书架")
            .setMessage(name + "\n" + Uri.parse(url).getHost() + labels + "\n\n仅下载你有权使用的书籍。")
            .setNegativeButton("取消",null)
            .setPositiveButton("下载", (d,i) -> {
                loadingBook = true;
                progress.setIndeterminate(true);
                domain.setText("下载中，请稍候");
                IO.execute(() -> download(url,ua,name,ref,subjects));
            }).show();
    }

    private void download(String url, String agent, String name, String ref, List<String> subjects) {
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
                    save(conn.getInputStream(),name,mime,subjects);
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
                if (!isDestroyed() && web.getUrl() != null) domain.setText(Uri.parse(web.getUrl()).getHost());
            });
        }
    }

    @Override public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else finish();
    }
    @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }
}
