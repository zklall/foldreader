package io.foldreader;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.LinearLayout;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.LinkedHashSet;
import java.util.Set;
import static java.nio.charset.StandardCharsets.UTF_8;

/** One login attempt per explicitly opened source window. Never replay a failed submission. */
final class SourceSignIn {
    private final SourceActivity activity;
    private final WebView web;
    private final SourceAccount account;
    private final boolean explicit;
    private final String script;
    private boolean attempted, redirected, done;
    private String resume;
    private AlertDialog dialog;

    SourceSignIn(SourceActivity activity, WebView web, boolean explicit) {
        this.activity = activity;
        this.web = web;
        this.explicit = explicit;
        account = new SourceAccount(activity);
        StringBuilder code = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                activity.getAssets().open("signin.js"), UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) code.append(line).append('\n');
        } catch (IOException e) { done = true; }
        script = "(" + code + ")";
    }

    void close() {
        done = true;
        if (dialog != null) dialog.dismiss();
    }

    private boolean current(String url) {
        return !done && !activity.isDestroyed() && !activity.isFinishing() && web.isAttachedToWindow()
                && url.equals(web.getUrl());
    }

    void inspect(String url) {
        if (!current(url) || (attempted && resume == null) || (!explicit && !account.saved())) return;
        inspect(url, true);
    }

    private void inspect(String url, boolean retry) {
        if (!current(url)) return;
        String host = SourceLinks.host(url);
        if (host.isEmpty()) return;
        String origin = JSONObject.quote("https://" + host);
        web.evaluateJavascript(script + "(" + origin + ",null)", result -> {
            if (!current(url)) return;
            if ("\"member\"".equals(result)) {
                done = true;
                if (resume != null && !url.equals(resume)) web.loadUrl(resume);
            } else if ("\"guest\"".equals(result) && !redirected && !attempted && account.saved()) {
                redirected = true;
                resume = url;
                web.loadUrl("https://" + host + "/login");
            } else if ("\"form\"".equals(result) && !attempted) {
                attempted = true;
                if (!account.saved()) offer(url, host);
                else if (!account.approved(host)) confirmHost(url, host);
                else submit(url, host);
            } else if ("\"none\"".equals(result) && retry && !attempted) {
                web.postDelayed(() -> inspect(url, false), 850);
            } else if (!attempted) {
                done = true;
            }
        });
    }

    private EditText field(String hint, int variation) {
        EditText value = new EditText(activity);
        value.setHint(hint);
        value.setSingleLine();
        value.setInputType(InputType.TYPE_CLASS_TEXT | variation);
        value.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        value.setSaveEnabled(false);
        return value;
    }

    private void offer(String url, String host) {
        LinearLayout fields = new LinearLayout(activity);
        fields.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * activity.getResources().getDisplayMetrics().density);
        fields.setPadding(pad, 0, pad, 0);
        EditText email = field("邮箱", InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText password = field("密码", InputType.TYPE_TEXT_VARIATION_PASSWORD);
        fields.addView(email);
        fields.addView(password);
        Set<String> sites = new LinkedHashSet<>();
        sites.add(host);
        sites.addAll(SourceLinks.BUILTIN);
        dialog = new AlertDialog.Builder(activity).setTitle("记住登录")
                .setMessage("本机加密保存，自动登录以下站点\n" + String.join(" · ", sites))
                .setView(fields).setNegativeButton("仅网页登录", null)
                .setPositiveButton("记住并登录", null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String user = email.getText().toString().trim();
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(user).matches() || password.length() == 0) { activity.toast("请输入邮箱和密码"); return; }
            if (!current(url)) { dialog.dismiss(); return; }
            String secret = password.getText().toString();
            password.setText("");
            dialog.dismiss();
            BaseActivity.IO.execute(() -> {
                try {
                    account.save(user, secret, host);
                    activity.runOnUiThread(() -> submit(url, host));
                } catch (Exception e) { activity.toast("无法加密保存，请使用网页登录"); }
            });
        });
    }

    private void confirmHost(String url, String host) {
        dialog = new AlertDialog.Builder(activity).setTitle("信任新域名？")
                .setMessage(host + "\n允许在此站点使用已保存的账号和密码自动登录 14 天。")
                .setNegativeButton("取消", null).setPositiveButton("信任并登录", (d, i) -> {
                    if (!current(url)) return;
                    account.approve(host);
                    submit(url, host);
                }).show();
    }

    private void submit(String url, String host) {
        if (!current(url)) return;
        BaseActivity.IO.execute(() -> {
            try {
                String args = JSONObject.quote("https://" + host) + "," + account.read(host);
                activity.runOnUiThread(() -> {
                    if (!current(url)) return;
                    web.evaluateJavascript(script + "(" + args + ")", result -> {
                        if (current(url) && !"\"sent\"".equals(result)) activity.toast("请在网页完成登录");
                    });
                });
            } catch (Exception e) { activity.toast("无法读取已保存的账号，请清除登录后重试"); }
        });
    }
}
