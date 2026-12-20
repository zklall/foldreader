package io.foldreader;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.widget.EditText;
import androidx.core.content.FileProvider;
import org.json.JSONObject;
import java.io.*;
import java.util.Arrays;
import java.util.function.Consumer;

final class Updates {
    private final MainActivity activity;
    private final UpdateAccess access;
    private final Consumer<String> js;
    private final String current;
    private Releases.Asset asset;
    private String state = "idle", message = "";
    private int progress;
    private File ready;
    private boolean awaitingPermission;

    Updates(MainActivity activity, Consumer<String> js) {
        this.activity = activity;
        this.js = js;
        access = new UpdateAccess(activity);
        try {
            current = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException impossible) { throw new IllegalStateException(impossible); }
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
        js.accept("window.updateView?.(" + JSONObject.quote(current) + "," + access.configured()
                + "," + JSONObject.quote(phase) + "," + JSONObject.quote(detail) + ","
                + JSONObject.quote(asset == null ? "" : asset.version) + "," + progress + ")");
    }

    private void failed(Exception e) {
        String m = e.getMessage();
        ui(() -> show("error", m != null && m.matches("^[一-龥].*") ? m :
                e instanceof java.security.GeneralSecurityException ? "请重新授权 GitHub" : "更新失败，请检查网络后重试"));
    }

    @JavascriptInterface public void open() {
        ui(() -> {
            if (busy() || ready != null) show(state, message);
            else check(null);
        });
    }

    private void check(String token) {
        if (busy()) return;
        asset = null;
        ready = null;
        progress = 0;
        if (token == null && !access.configured()) { show("idle", ""); return; }
        show("checking", "");
        BaseActivity.IO.execute(() -> {
            try {
                Releases.Asset next = Releases.latest(token == null ? access.read() : token, current);
                if (token != null) access.save(token);
                ui(() -> { asset = next; show(next == null ? "latest" : "available", ""); });
            } catch (Exception e) { failed(e); }
        });
    }

    @JavascriptInterface public void authorize() {
        ui(() -> {
            if (busy()) return;
            EditText field = new EditText(activity);
            field.setHint("github_pat_…");
            field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
            field.setSaveEnabled(false);
            AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("GitHub 授权")
                    .setMessage("仅选 " + Releases.REPO + "\nContents · Read-only")
                    .setView(field).setNegativeButton("取消", null)
                    .setNeutralButton("创建令牌", null).setPositiveButton("验证", null).create();
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            dialog.show();
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                try {
                    activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                            "https://github.com/settings/personal-access-tokens/new?name=FoldReader&contents=read")));
                } catch (RuntimeException e) { activity.toast("未找到浏览器"); }
            });
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String token = field.getText().toString().trim();
                if (!token.matches("github_pat_[a-zA-Z0-9_]{20,255}")) {
                    field.setError("请填写 GitHub 细粒度令牌");
                    return;
                }
                field.setText("");
                dialog.dismiss();
                check(token);
            });
        });
    }

    @JavascriptInterface public void disconnect() {
        ui(() -> {
            if (busy()) return;
            access.clear();
            check(null);
        });
    }

    @JavascriptInterface public void download() {
        ui(() -> {
            if (asset == null || busy() || ready != null) return;
            Releases.Asset next = asset;
            progress = 0;
            show("loading", "");
            BaseActivity.IO.execute(() -> {
                File target = null;
                try {
                    File dir = new File(activity.getCacheDir(), "updates");
                    if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("无法创建更新目录");
                    File[] old = dir.listFiles();
                    if (old != null) for (File f : old) f.delete();
                    target = File.createTempFile("FoldReader-", ".apk", dir);
                    Releases.download(access.read(), next, target, p -> ui(() -> {
                        progress = p;
                        show("loading", "");
                    }));
                    verifyPackage(target, next.version);
                    File apk = target;
                    ui(() -> { ready = apk; show("ready", ""); });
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
        if (!ready.isFile() || ready.length() != asset.size) {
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
