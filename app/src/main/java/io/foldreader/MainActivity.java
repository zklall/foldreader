package io.foldreader;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.view.View;
import android.webkit.*;
import android.widget.FrameLayout;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.util.Consumer;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.window.java.layout.WindowInfoTrackerCallbackAdapter;
import androidx.window.layout.*;
import org.json.*;
import java.io.*;
import java.nio.file.Files;
import static java.nio.charset.StandardCharsets.UTF_8;

public final class MainActivity extends BaseActivity {
    private static final String HOST = "reader.invalid";
    private FrameLayout root;
    private WebView library;
    private Updates updates;
    private SourceClient sourceClient;
    private WindowInfoTrackerCallbackAdapter tracker;
    private boolean reading;
    private String pageInsets = "";
    private Rect foldBounds;
    private final Consumer<WindowLayoutInfo> onLayout = info -> {
        foldBounds = null;
        for (DisplayFeature feature : info.getDisplayFeatures()) {
            if (!(feature instanceof FoldingFeature)) continue;
            foldBounds = new Rect(feature.getBounds());
        }
        sendFold();
    };

    private void sendFold() {
        String hinge = "null";
        if (foldBounds != null) {
            Rect r = new Rect(foldBounds);
            int[] pos = new int[2];
            library.getLocationInWindow(pos);
            r.offset(-pos[0], -pos[1]);
            hinge = "[" + r.left + "," + r.top + "," + r.right + "," + r.bottom + "]";
        }
        js("window.fold?.(" + hinge + ")");
    }

    @Override void configureInsets(View view) {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
            Insets cutout = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.displayCutout());
            Insets bars = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars());
            Insets stable = Insets.max(bars, cutout);
            Insets base = stable;
            if (reading) {
                // Both reader modes draw behind the system bars. Their visibility
                // affects only the overlay, never the WebView's measured height.
                Insets caption = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.captionBar());
                base = Insets.of(stable.left, caption.top, stable.right, caption.bottom);
                String next = Math.max(0,stable.top-base.top) + "," + Math.max(0,stable.bottom-base.bottom)
                        + "," + Math.max(0,cutout.top-base.top) + "," + Math.max(0,cutout.bottom-base.bottom);
                if (!next.equals(pageInsets)) {
                    pageInsets = next;
                    js("window.readerInsets?.(" + next + ")");
                }
            }
            Insets safe = Insets.max(base, insets.getInsets(WindowInsetsCompat.Type.ime()));
            v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void applyPaper(int rgb) {
        int color = Color.BLACK | rgb;
        root.setBackgroundColor(color);
        library.setBackgroundColor(color);
        if (Build.VERSION.SDK_INT < 35) {
            getWindow().setStatusBarColor(color);
            getWindow().setNavigationBarColor(color);
        } else {
            getWindow().setNavigationBarContrastEnforced(false);
        }
        boolean light = ColorUtils.calculateLuminance(color) > .5;
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), library);
        bars.setAppearanceLightStatusBars(light);
        bars.setAppearanceLightNavigationBars(light);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        tracker = new WindowInfoTrackerCallbackAdapter(WindowInfoTracker.getOrCreate(this));
        root = new FrameLayout(this);
        library = new WebView(this);
        library.addOnLayoutChangeListener((v,l,t,r,b,oldL,oldT,oldR,oldB) -> {
            if (foldBounds != null && (l != oldL || t != oldT)) sendFold();
        });
        root.addView(library);
        display(root);
        applyPaper(0xfaf9f4);
        WebSettings settings = library.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        updates = new Updates(this, this::js);
        sourceClient = new SourceClient(this, this::js);
        library.addJavascriptInterface(updates, "Update");
        library.addJavascriptInterface(new Bridge(), "Device");
        library.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                return true;
            }
            @Override public void onPageFinished(WebView view, String url) {
                sendFold();
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                Uri uri = req.getUrl();
                if (HOST.equals(uri.getAuthority()) && "https".equals(uri.getScheme())) {
                    try { return serve(uri.getPath()); } catch (Exception ignored) {}
                }
                return new WebResourceResponse("text/plain", "utf-8", 404, "Missing", null, null);
            }
        });
        library.loadUrl("https://" + HOST + "/index.html");
    }

    private WebResourceResponse serve(String path) throws Exception {
        if (path.matches("/preview/[0-9]{1,10}/[0-9]{1,2}")) {
            String[] parts = path.split("/");
            return new WebResourceResponse("image/jpeg",null,200,"OK",
                    java.util.Collections.singletonMap("Cache-Control","no-store"),
                    sourceClient.cover(Integer.parseInt(parts[2]),Integer.parseInt(parts[3])));
        }
        if (path.equals("/misans.woff2")) {
            return new WebResourceResponse("font/woff2", null, getAssets().open("misans.woff2"));
        }
        if (path.matches("/[a-z]+\\.(js|css|html|svg)")) {
            String type = path.endsWith(".svg") ? "image/svg+xml" :
                    path.endsWith(".js") ? "application/javascript" :
                    path.endsWith(".css") ? "text/css" : "text/html";
            return new WebResourceResponse(type, "UTF-8", getAssets().open(path.substring(1)));
        }
        if (path.matches("/[a-f0-9]{64}/notes")) {
            File dir = new File(getFilesDir(),path.substring(1,65));
            return new WebResourceResponse("application/json","UTF-8",Books.notes(dir));
        }
        if (path.matches("/[a-f0-9]{64}/(part|page|image)[0-9]{1,8}")) {
            File dir = new File(getFilesDir(), path.substring(1,65));
            String key = path.substring(66);
            if (key.startsWith("page"))
                return pdfPage(new File(dir,"source"), Integer.parseInt(key.substring(4)));
            return new WebResourceResponse(key.startsWith("part") ? "text/plain" : "image/jpeg",
                    null, new FileInputStream(new File(dir,key)));
        }
        if (path.matches("/[a-f0-9]{64}/cover")) {
            File dir = new File(getFilesDir(), path.substring(1,65));
            return new WebResourceResponse("image/jpeg", null, Covers.open(dir));
        }
        throw new FileNotFoundException();
    }

    private static synchronized WebResourceResponse pdfPage(File file, int index) throws Exception {
        try (PdfRenderer pdf = openPdf(file); PdfRenderer.Page page = pdf.openPage(index)) {
            double scale = Math.min(1600.0/page.getWidth(), 2400.0/page.getHeight());
            Bitmap b = Bitmap.createBitmap(Math.max(1,(int)(page.getWidth()*scale)),
                    Math.max(1,(int)(page.getHeight()*scale)), Bitmap.Config.ARGB_8888);
            try {
                b.eraseColor(Color.WHITE);
                page.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                b.compress(Bitmap.CompressFormat.JPEG,92,out);
                return new WebResourceResponse("image/jpeg",null,new ByteArrayInputStream(out.toByteArray()));
            } finally { b.recycle(); }
        }
    }

    private void js(String expression) {
        runOnUiThread(() -> { if (!isDestroyed()) library.evaluateJavascript(expression, null); });
    }

    private final class Bridge {
        @JavascriptInterface public String books() {
            JSONArray items = new JSONArray();
            File[] files = getFilesDir().listFiles();
            if (files != null) for (File file : files) {
                if (!file.getName().matches("[a-f0-9]{64}")) continue;
                try {
                    JSONObject book = new JSONObject(new String(Files.readAllBytes(
                            new File(file, "info").toPath()), UTF_8));
                    book.put("cover",Covers.version(file, "EPUB".equals(book.optString("format"))));
                    items.put(book);
                }
                catch (Exception ignored) {}
            }
            return items.toString();
        }
        @JavascriptInterface public void readerPaper(int rgb, boolean active) {
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                applyPaper(rgb);
                if (reading != active) {
                    reading = active;
                    pageInsets = "";
                    ViewCompat.requestApplyInsets(root);
                }
            });
        }
        @JavascriptInterface public void readerMode(boolean reflow, boolean immersive) {
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                // Text books handle pinches by repaginating. PDF pages are rendered images.
                library.getSettings().setSupportZoom(!reflow);
                WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), library);
                if (immersive) {
                    bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    bars.hide(WindowInsetsCompat.Type.systemBars());
                } else {
                    bars.show(WindowInsetsCompat.Type.systemBars());
                    bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_DEFAULT);
                }
            });
        }
        @JavascriptInterface public void pick() {
            runOnUiThread(() -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1));
        }
        @JavascriptInterface public void sourceCategories() {
            runOnUiThread(sourceClient::refreshDirectory);
        }
        @JavascriptInterface public void source(String query, boolean login, String category, String order,
                                                 int page, int limit, boolean reuse, String language) {
            runOnUiThread(() -> {
                if (login) sourceClient.login(null);
                else if (query!=null && category!=null && order!=null && language!=null) {
                    try { sourceClient.search(new Browse.Request(query,category,order,page,limit,language),reuse); }
                    catch (IllegalArgumentException e) { toast("搜索条件无效"); }
                }
            });
        }
        @JavascriptInterface public void sourceDetails(int batch, int index) {
            runOnUiThread(() -> sourceClient.details(batch,index));
        }
        @JavascriptInterface public void sourceDownload(int batch, int index) {
            runOnUiThread(() -> sourceClient.download(batch,index));
        }
        @JavascriptInterface public boolean signedIn() { return sourceClient.signedIn(); }
        @JavascriptInterface public void clearSession() {
            sourceClient.clear();
            runOnUiThread(() -> {
                WebStorage.getInstance().getOrigins(origins -> {
                    for (Object origin : origins.keySet()) {
                        if (!("https://" + HOST).equals(origin)) WebStorage.getInstance().deleteOrigin(origin.toString());
                    }
                });
                CookieManager.getInstance().removeAllCookies(done -> {
                    CookieManager.getInstance().flush();
                    library.clearCache(true);
                    toast("书源登录已清除");
                });
            });
        }
        @JavascriptInterface public void remove(String id) {
            if (id.matches("[a-f0-9]{64}")) Books.remove(new File(getFilesDir(),id));
        }
        @JavascriptInterface public void exit() { runOnUiThread(MainActivity.this::finish); }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != 1 || result != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null || !"content".equals(uri.getScheme())) return;
        js("busy(true)");
        IO.execute(() -> {
            ContentResolver cr = getContentResolver();
            try {
                String name = "本地书籍";
                try (Cursor c = cr.query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
                    if (c != null && c.moveToFirst() && !c.isNull(0)) name = c.getString(0);
                }
                save(cr.openInputStream(uri),name,cr.getType(uri));
                js("imported()");
            } catch (Exception e) { error(e); }
            finally { js("busy(false)"); }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        updates.onResume();
    }
    @Override protected void onStart() {
        super.onStart();
        tracker.addWindowLayoutInfoListener(this, this::runOnUiThread, onLayout);
    }
    @Override protected void onStop() {
        tracker.removeWindowLayoutInfoListener(onLayout);
        super.onStop();
    }
    @Override public void onBackPressed() { js("window.back ? window.back() : Device.exit()"); }
    @Override protected void onDestroy() { sourceClient.close(); library.destroy(); super.onDestroy(); }
}
