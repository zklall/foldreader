package io.foldreader;

import android.app.Activity;
import android.graphics.pdf.PdfRenderer;
import android.os.*;
import android.view.*;
import android.widget.Toast;
import java.io.*;
import java.util.concurrent.*;

abstract class BaseActivity extends Activity {
    static final ExecutorService IO = Executors.newSingleThreadExecutor();

    void configureInsets(View root) {
        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            });
        }
    }

    void display(View root) {
        configureInsets(root);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::onBackPressed);
        }
    }

    static PdfRenderer openPdf(File file) throws IOException {
        ParcelFileDescriptor fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        try { return new PdfRenderer(fd); }
        catch (Exception e) { fd.close(); throw new IOException("无法打开 PDF，请检查是否加密"); }
    }

    String save(InputStream stream, String name, String mime) throws Exception {
        return save(stream, name, mime, java.util.Collections.emptyList());
    }

    String save(InputStream stream, String name, String mime, java.util.List<String> subjects) throws Exception {
        try (InputStream input = stream) {
            return Books.add(getFilesDir(), input, name, mime, subjects, file -> {
                try (PdfRenderer pdf = openPdf(file)) { return pdf.getPageCount(); }
            });
        }
    }

    void toast(String message) {
        runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_LONG).show());
    }

    void error(Exception e) {
        String message = e.getMessage();
        toast(message != null && message.matches("^[一-龥].*") ? message : "读取失败，请检查网络、文件格式或登录状态");
    }
}
