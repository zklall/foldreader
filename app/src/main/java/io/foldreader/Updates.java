package io.foldreader;

import android.content.Intent;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import androidx.core.content.FileProvider;
import org.json.JSONObject;
import java.io.*;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

final class Updates {
    private final MainActivity activity;
    private static final ExecutorService NETWORK = Executors.newSingleThreadExecutor();
    private final Consumer<String> js;
    private final String current;
    private Releases.Asset asset;
    private String state = "idle", message = "";
    private int progress;
    private File ready;
    private long readySize, cacheUntil;
    // Accessed only on the main thread, including after an Activity recreation.
    private static long retryAt;
    private boolean awaitingPermission;

    Updates(MainActivity activity, Consumer<String> js) {
        this.activity = activity;
        this.js = js;
        NETWORK.execute(() -> removeLegacyAccess(activity.getApplicationContext()));
        try {
            current = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException impossible) { throw new IllegalStateException(impossible); }
    }

    // Delete only the updater credentials left by v1.4.0. Never decrypt them.
    private static void removeLegacyAccess(android.content.Context context) {
        String alias = "foldreader-updates";
        context.deleteSharedPreferences(alias);
        try {
            KeyStore keys = KeyStore.getInstance("AndroidKeyStore");
            keys.load(null);
            if (keys.containsAlias(alias)) keys.deleteEntry(alias);
        } catch (java.security.GeneralSecurityException | IOException ignored) {
            // A locked keystore can be retried on the next launch.
        }
    }

    // Confine UI state to the main thread, including all requests from the local WebView.
    private void ui(Runnable run) {
        activity.runOnUiThread(() -> {
            if (!activity.isFinishing() && !activity.isDestroyed()) run.run();
        });
    }

    private boolean busy() { return state.equals("checking") || state.equals("loading"); }

    private void show(String phase, String detail) {
        state = phase;
        message = detail;
        js.accept("window.updateView?.(" + JSONObject.quote(phase) + "," + JSONObject.quote(detail) + ","
                + JSONObject.quote(asset == null ? "" : asset.version) + "," + progress + ")");
    }

    private void failed(Exception e) {
        String m = e.getMessage();
        ui(() -> {
            if (e instanceof Releases.RateLimited) {
                retryAt = ((Releases.RateLimited) e).retryAt;
                if (limited()) return;
            }
            show("error", m != null && m.matches("^[一-龥].*") ? m : "更新失败，请检查网络后重试");
        });
    }

    private boolean limited() {
        long wait = retryAt - System.currentTimeMillis();
        if (wait <= 0) return false;
        String delay = wait < 60000 ? (wait + 999) / 1000 + " 秒" : (wait + 59999) / 60000 + " 分钟";
        show("error", "GitHub 暂时限流，请在 " + delay + "后重试");
        return true;
    }

    @JavascriptInterface public String version() { return current; }

    @JavascriptInterface public void check() {
        ui(() -> {
            if (busy() || ready != null || ((state.equals("latest") || state.equals("available"))
                    && android.os.SystemClock.elapsedRealtime() < cacheUntil)) { show(state, message); return; }
            if (limited()) return;
            asset = null;
            progress = 0;
            show("checking", "");
            NETWORK.execute(() -> {
                try {
                    Releases.Asset next = Releases.latest(current);
                    ui(() -> {
                        asset = next;
                        cacheUntil = android.os.SystemClock.elapsedRealtime() + 60000;
                        show(next == null ? "latest" : "available", "");
                    });
                } catch (Exception e) { failed(e); }
            });
        });
    }

    @JavascriptInterface public void download() {
        ui(() -> {
            if (asset == null || busy() || ready != null || limited()) return;
            Releases.Asset next = asset;
            progress = 0;
            show("loading", "");
            NETWORK.execute(() -> {
                File target = null;
                try {
                    File dir = new File(activity.getCacheDir(), "updates");
                    if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("无法创建更新目录");
                    File[] old = dir.listFiles();
                    if (old != null) for (File f : old) f.delete();
                    target = File.createTempFile("FoldReader-", ".apk", dir);
                    long size = Releases.download(next, target, p -> ui(() -> {
                        progress = p;
                        show("loading", "");
                    }));
                    verifyPackage(target, next.version);
                    File apk = target;
                    ui(() -> { ready = apk; readySize = size; show("ready", ""); });
                } catch (Exception e) {
                    if (target != null) target.delete();
                    failed(e);
                }
            });
        });
    }

    @SuppressWarnings("deprecation")
    private void verifyPackage(File apk, String version) throws Exception {
        PackageManager pm = activity.getPackageManager();
        boolean modern = Build.VERSION.SDK_INT >= 28;
        int flags = modern ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo installed = pm.getPackageInfo(activity.getPackageName(), flags);
        PackageInfo next = pm.getPackageArchiveInfo(apk.getPath(), flags);
        if (next == null || !installed.packageName.equals(next.packageName) || !version.equals(next.versionName)
                || (modern ? next.getLongVersionCode() <= installed.getLongVersionCode()
                           : next.versionCode <= installed.versionCode))
            throw new IOException("包名或版本不匹配");
        Signature[] a = modern ? installed.signingInfo.getApkContentsSigners() : installed.signatures;
        Signature[] b = modern ? next.signingInfo.getApkContentsSigners() : next.signatures;
        if (a == null || a.length == 0 || !Arrays.equals(a, b)) throw new IOException("安装包签名不匹配");
    }

    @JavascriptInterface public void install() { ui(() -> launchInstaller(false)); }

    private void launchInstaller(boolean returning) {
        if (ready == null) return;
        if (!ready.isFile() || ready.length() != readySize) {
            ready = null;
            show("error", "安装包已清理，请重新下载");
            return;
        }
        try {
            if (!activity.getPackageManager().canRequestPackageInstalls()) {
                if (returning) { show("ready", "请允许折页安装应用"); return; }
                awaitingPermission = true;
                activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + activity.getPackageName())));
                return;
            }
            Uri uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".updates", ready);
            activity.startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            show("ready", "");
        } catch (RuntimeException e) {
            awaitingPermission = false;
            show("ready", "无法打开系统安装程序");
        }
    }

    void onResume() {
        if (awaitingPermission) {
            awaitingPermission = false;
            launchInstaller(true);
        }
    }
}
