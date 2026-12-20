package io.foldreader;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import org.json.JSONArray;

/** The local UI passes only actions and searches. Secrets remain in native code. */
final class SourceClient {
    private final MainActivity activity;
    private final SourceAccount account;
    private final Consumer<String> js;
    private final SourceApi api = new SourceApi();
    private volatile int generation;
    private volatile SourceApi.Session temporary;
    private boolean busy;
    private AlertDialog dialog;

    SourceClient(MainActivity activity, Consumer<String> js) {
        this.activity = activity;
        this.account = new SourceAccount(activity);
        this.js = js;
    }

    boolean signedIn() { return temporary != null || account.saved(); }

    private void dismiss() {
        if (dialog != null) dialog.dismiss();
        dialog = null;
    }

    void close() { generation++; dismiss(); }

    void clear() {
        activity.runOnUiThread(() -> {
            close();
            temporary = null;
            busy = true;
            BaseActivity.IO.execute(() -> {
                account.clear();
                activity.runOnUiThread(() -> { busy = false; js.accept("render()"); });
            });
        });
    }

    private void finish(int job, Runnable result) {
        activity.runOnUiThread(() -> {
            if (generation != job || activity.isFinishing() || activity.isDestroyed()) return;
            busy = false;
            result.run();
        });
    }

    private EditText field(String hint, int variation) {
        EditText input = new EditText(activity);
        input.setHint(hint);
        input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT | variation);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setSaveEnabled(false);
        return input;
    }

    void login(String query) {
        if (busy) return;
        dismiss();
        LinearLayout fields = new LinearLayout(activity);
        fields.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * activity.getResources().getDisplayMetrics().density);
        fields.setPadding(pad,0,pad,0);
        EditText email = field("邮箱",InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText password = field("密码",InputType.TYPE_TEXT_VARIATION_PASSWORD);
        fields.addView(email);
        fields.addView(password);
        CheckBox remember = new CheckBox(activity);
        remember.setText("记住登录");
        remember.setChecked(true);
        fields.addView(remember);
        AlertDialog form = new AlertDialog.Builder(activity).setTitle("登录 Z-Library").setView(fields)
                .setNegativeButton("取消",null).setPositiveButton("登录",null).create();
        dialog = form;
        form.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        form.setOnDismissListener(d -> { password.setText(""); if (dialog == form) dialog = null; });
        form.show();
        Button submit = form.getButton(AlertDialog.BUTTON_POSITIVE);
        submit.setOnClickListener(v -> {
            if (busy) return;
            String user = email.getText().toString().trim();
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(user).matches() || password.length() == 0) {
                activity.toast("请输入邮箱和密码");
                return;
            }
            String secret = password.getText().toString();
            boolean save = remember.isChecked();
            int job = ++generation;
            busy = true;
            password.setText("");
            submit.setEnabled(false);
            submit.setText("登录中…");
            email.setEnabled(false);
            password.setEnabled(false);
            remember.setEnabled(false);
            form.setOnDismissListener(d -> {
                if (busy && generation == job) { generation++; busy = false; }
                if (dialog == form) dialog = null;
            });
            BaseActivity.IO.execute(() -> {
                try {
                    String host = api.available("");
                    if (generation != job) return;
                    SourceApi.Session session = api.login(host, user, secret);
                    if (generation != job) return;
                    if (save) account.save(user,secret,session);
                    else account.clear();
                    finish(job, () -> {
                        temporary = save ? null : session;
                        dismiss();
                        js.accept("render()");
                        if (!query.isEmpty()) search(query);
                        else activity.toast("已登录");
                    });
                } catch (Exception e) {
                    finish(job, () -> {
                        submit.setEnabled(true);
                        submit.setText("登录");
                        email.setEnabled(true);
                        password.setEnabled(true);
                        remember.setEnabled(true);
                        password.requestFocus();
                        activity.error(e);
                    });
                }
            });
        });
    }

    private SourceApi.Session session(JSONArray saved) throws Exception {
        if (saved == null) {
            SourceApi.Session current = temporary;
            if (current == null) throw new SourceApi.Rejected("请重新登录");
            return current;
        }
        return new SourceApi.Session(saved.getString(2),saved.getString(3),saved.getString(4));
    }

    void search(String query) {
        if (busy) return;
        if (!signedIn()) { login(query); return; }
        int job = ++generation;
        busy = true;
        activity.toast("正在搜索");
        BaseActivity.IO.execute(() -> {
            try {
                JSONArray saved = temporary == null ? account.read() : null;
                SourceApi.Session session = session(saved);
                List<SourceApi.Book> books;
                try {
                    books = api.search(session,query);
                } catch (SourceApi.Unavailable | SourceApi.Rejected | java.net.UnknownHostException
                         | java.net.SocketTimeoutException | java.net.ConnectException e) {
                    if (saved == null || job != generation) throw e;
                    String host = e instanceof SourceApi.Rejected ? session.host : api.available(session.host);
                    if (job != generation) return;
                    session = api.login(host,saved.getString(0),saved.getString(1));
                    if (job != generation) return;
                    account.save(saved.getString(0),saved.getString(1),session);
                    books = api.search(session,query);
                }
                List<SourceApi.Book> results = books;
                finish(job, () -> showResults(query,results));
            } catch (Exception e) { failure(job,e); }
        });
    }

    private void failure(int job, Exception e) {
        if (e instanceof SourceApi.Rejected && job == generation) { temporary = null; account.clear(); }
        finish(job, () -> { js.accept("render()"); activity.error(e); });
    }

    private void showResults(String query, List<SourceApi.Book> books) {
        if (books.isEmpty()) { activity.toast("未找到可阅读的版本"); return; }
        String[] rows = new String[books.size()];
        for (int i=0;i<books.size();i++) {
            SourceApi.Book b = books.get(i);
            rows[i] = b.title + "\n" + b.author + " · " + b.format.toUpperCase(java.util.Locale.ROOT);
        }
        dismiss();
        dialog = new AlertDialog.Builder(activity).setTitle(query)
                .setItems(rows,(d,index) -> confirm(books.get(index))).setNegativeButton("关闭",null).show();
    }

    private void confirm(SourceApi.Book book) {
        dialog = new AlertDialog.Builder(activity).setTitle(book.title)
                .setMessage(book.author + " · " + book.format.toUpperCase(java.util.Locale.ROOT))
                .setNegativeButton("取消",null).setPositiveButton("下载到书架",(d,i) -> download(book)).show();
    }

    private void download(SourceApi.Book book) {
        if (busy) return;
        int job = ++generation;
        busy = true;
        activity.toast("正在下载");
        BaseActivity.IO.execute(() -> {
            try {
                String id = api.download(session(temporary == null ? account.read() : null),book,activity::save);
                Covers.download(new File(activity.getFilesDir(),id),Collections.singletonList(book.cover),SourceApi.AGENT);
                finish(job, () -> js.accept("imported()"));
            } catch (Exception e) { failure(job,e); }
        });
    }
}
