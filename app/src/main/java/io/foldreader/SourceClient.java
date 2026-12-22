package io.foldreader;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import java.io.*;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;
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
    private static final ExecutorService DETAILS = Executors.newSingleThreadExecutor();
    private volatile Batch batch;
    private Browse cursor;
    private static final ExecutorService DIRECTORY=Executors.newSingleThreadExecutor();
    private final PublicCatalogPage publicPages, directoryPages;
    private boolean fetchingDirectory;
    private final NativeCategories categories;
    private static final class Batch {
        final int ticket;
        final AtomicReferenceArray<SourceApi.Book> books;
        final boolean[] complete;
        volatile int selected = -1;
        Batch(int ticket, List<SourceApi.Book> results) {
            this.ticket = ticket;
            books = new AtomicReferenceArray<>(results.toArray(new SourceApi.Book[0]));
            complete = new boolean[results.size()];
        }
        boolean valid(int ticket, int index) {
            return this.ticket == ticket && index >= 0 && index < books.length();
        }
    }
    private boolean busy;
    private AlertDialog dialog;

    SourceClient(MainActivity activity, Consumer<String> js) {
        this.activity = activity;
        this.account = new SourceAccount(activity);
        publicPages=new PublicCatalogPage(activity);
        directoryPages=new PublicCatalogPage(activity);
        categories=new NativeCategories(publicPages);
        this.js = js;
    }

    boolean signedIn() { return temporary != null || account.saved(); }

    private void dismiss() {
        if (dialog != null) dialog.dismiss();
        dialog = null;
    }

    void close() { generation++; publicPages.cancel(); directoryPages.cancel(); batch = null; cursor = null; dismiss(); }

    // Fetch independently so a slow directory cannot block login or keyword searches.
    void refreshDirectory() {
        if (fetchingDirectory) return;
        fetchingDirectory=true;
        DIRECTORY.execute(()->{
            String rows="null";
            try {
                rows=CategoryDirectory.parse(directoryPages.load(NativeCategories.SITE+"/categories")).toString();
            } catch (Exception unavailable) {
                // Keep the previous good snapshot in the reader.
            }
            String result=rows;
            activity.runOnUiThread(()->{
                fetchingDirectory=false;
                if (!activity.isDestroyed()) js.accept("sourceDirectory.receive("+result+")");
            });
        });
    }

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

    void login(Browse.Request query) {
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
                        if (query!=null) search(query,false);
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

    private void progress(int job, int ticket, int index, String phase, long bytes, long total) {
        if (generation == job)
            js.accept("catalog.progress("+ticket+","+index+","+JSONObject.quote(phase)+","+bytes+","+total+")");
    }

    void search(Browse.Request request, boolean reuse) {
        if (busy) return;
        if (!signedIn()) { login(request); return; }
        int job = ++generation;
        busy = true;
        batch = null;
        if (!reuse || cursor==null || !cursor.origin.matches(request)) cursor=new Browse(request);
        Browse current=cursor;
        js.accept("catalog.searching("+job+","+JSONObject.quote(request.query)+","
                +JSONObject.quote(request.category)+","+JSONObject.quote(request.order)+","
                +request.page+","+request.limit+","+JSONObject.quote(request.language)+")");
        BaseActivity.IO.execute(() -> {
            try {
                Browse.Page page;
                if (request.directory()) {
                    page=current.categoryPage(request,categories);
                } else {
                    JSONArray saved = temporary == null ? account.read() : null;
                    SourceApi.Session session = session(saved);
                    try {
                        page=current.read(request,n->api.searchPage(session,request.query,n,request.order,request.apiLanguage()));
                    } catch (SourceApi.Unavailable | SourceApi.Rejected | java.net.UnknownHostException
                             | java.net.SocketTimeoutException | java.net.ConnectException e) {
                        if (saved == null || job != generation) throw e;
                        if (!(e instanceof SourceApi.Rejected)) progress(job,job,-1,"switch",0,0);
                        String host = e instanceof SourceApi.Rejected ? session.host : api.available(session.host);
                        if (job != generation) return;
                        progress(job,job,-1,"login",0,0);
                        SourceApi.Session renewed = api.login(host,saved.getString(0),saved.getString(1));
                        if (job != generation) return;
                        account.save(saved.getString(0),saved.getString(1),renewed);
                        progress(job,job,-1,"search",0,0);
                        page=current.read(request,n->api.searchPage(renewed,request.query,n,request.order,request.apiLanguage()));
                    }
                }
                Batch result = new Batch(job,page.books);
                JSONArray rows = new JSONArray();
                for (SourceApi.Book b : page.books) rows.put(b.display(!b.supported()));
                boolean more=page.more;
                finish(job, () -> {
                    batch = result;
                    js.accept("catalog.results("+job+","+rows+","+more+")");
                });
            } catch (Exception e) { failure(job,job,e); }
        });
    }

    private void failure(int job, int ticket, Exception e) {
        if (e instanceof SourceApi.Rejected && job == generation) { temporary = null; account.clear(); }
        finish(job, () -> {
            js.accept("catalog.failed("+ticket+","+(e instanceof SourceApi.Rejected)+")");
            activity.error(e);
        });
    }

    InputStream cover(int ticket, int index) throws IOException {
        Batch current = batch;
        if (current == null || !current.valid(ticket,index)) throw new FileNotFoundException();
        return Covers.preview(current.books.get(index).cover,activity.getCacheDir());
    }

    void details(int ticket, int index) {
        Batch current = batch;
        if (current == null || !current.valid(ticket,index)) return;
        current.selected = index;
        SourceApi.Book book = current.books.get(index);
        if (current.complete[index]) { showDetails(current,index,book,true); return; }
        DETAILS.execute(() -> {
            if (batch != current || current.selected != index) return;
            SourceApi.Book edition=book;
            try {
                JSONArray saved=temporary==null?account.read():null;
                SourceApi.Session session=session(saved);
                for (int attempt=0;attempt<2;attempt++) {
                    if (batch!=current || current.selected!=index) return;
                    try {
                        edition=api.resolve(session,edition);
                        if (batch!=current || current.selected!=index) return;
                        SourceApi.Book enriched=edition.verifiedDetail ? edition : api.details(session,edition);
                        activity.runOnUiThread(() -> showDetails(current,index,enriched,true));
                        return;
                    } catch (SourceApi.EditionMissing missing) {
                        // The directory record is still useful. Offer alternate editions once.
                        activity.runOnUiThread(() -> showDetails(current,index,book,true));
                        return;
                    } catch (SourceApi.Unavailable | SourceApi.Rejected | java.net.UnknownHostException
                             | java.net.SocketTimeoutException | java.net.ConnectException e) {
                        if (attempt>0 || saved==null || batch!=current || current.selected!=index) throw e;
                        String host=e instanceof SourceApi.Rejected ? session.host : api.available(session.host);
                        if (batch!=current || current.selected!=index) return;
                        session=api.login(host,saved.getString(0),saved.getString(1));
                        if (batch!=current) return;
                        // Serialize with account clear/save so logout cannot be undone by a late response.
                        SourceApi.Session renewed=session;
                        BaseActivity.IO.execute(()->{
                            if (batch!=current) return;
                            try { account.save(saved.getString(0),saved.getString(1),renewed); }
                            catch (Exception failure) { activity.error(failure); }
                        });
                    }
                }
            } catch (Exception e) {
                SourceApi.Book partial=edition;
                activity.runOnUiThread(() -> showDetails(current,index,partial,false));
            }
        });
    }

    private void showDetails(Batch current,int index,SourceApi.Book book,boolean complete) {
        if (batch != current || activity.isDestroyed()) return;
        current.books.set(index,book);
        current.complete[index] = complete;
        if (current.selected != index) return;
        try {
            js.accept("catalog.details("+current.ticket+","+index+","+book.display(true)+","+complete+")");
        } catch (org.json.JSONException e) { activity.error(e); }
    }

    void download(int ticket, int index) {
        Batch current = batch;
        if (busy || current == null || !current.valid(ticket,index) || current.selected != index) return;
        SourceApi.Book book = current.books.get(index);
        if (!book.supported()) return;
        int job = ++generation;
        busy = true;
        BaseActivity.IO.execute(() -> {
            try {
                String id = api.download(session(temporary == null ? account.read() : null),book,activity::save,
                        (bytes,total,complete) -> progress(job,ticket,index,complete ? "import" : "download",bytes,total));
                if (!book.cover.isEmpty()) progress(job,ticket,index,"cover",0,0);
                Covers.download(new File(activity.getFilesDir(),id),Collections.singletonList(book.cover),SourceApi.AGENT);
                finish(job, () -> js.accept("catalog.saved("+ticket+","+index+","+JSONObject.quote(id)+")"));
            } catch (Exception e) { failure(job,ticket,e); }
        });
    }
}
