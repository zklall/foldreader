package io.foldreader;

import android.app.Activity;
import android.webkit.*;
import java.io.IOException;
import java.net.URI;
import java.util.concurrent.*;
import org.json.JSONTokener;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

/** Render only the public directory. No JavaScript bridge, account or local file access. */
final class PublicCatalogPage implements NativeCategories.Reader {
    private final Activity activity;
    private volatile CompletableFuture<String> pending;
    PublicCatalogPage(Activity activity) { this.activity=activity; }

    void cancel() {
        CompletableFuture<String> job=pending;
        if (job!=null) job.cancel(false);
    }

    @Override public Document load(String url) throws Exception {
        CompletableFuture<String> job=new CompletableFuture<>();
        pending=job;
        activity.runOnUiThread(()->{
            if (job.isDone() || activity.isDestroyed() || activity.isFinishing()) {
                job.cancel(false);
                return;
            }
            WebView view=new WebView(activity);
            job.whenComplete((result,error)->new android.os.Handler(activity.getMainLooper()).post(()->{
                view.stopLoading();
                view.destroy();
            }));
            WebSettings settings=view.getSettings();
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setBlockNetworkImage(true);
            settings.setJavaScriptEnabled(true);
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            CookieManager.getInstance().setAcceptThirdPartyCookies(view,false);
            view.setWebViewClient(new WebViewClient() {
                private boolean permitted(String next) {
                    if (!"z-library.biz".equals(SourceLinks.host(next))) return false;
                    String path=URI.create(next).getPath();
                    return path.equals("/categories") || path.equals("/categories/") || path.startsWith("/category/");
                }
                @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r) {
                    return !permitted(r.getUrl().toString());
                }
                @Override public void onPageStarted(WebView v,String next,android.graphics.Bitmap favicon) {
                    if (!permitted(next)) job.completeExceptionally(new IOException("原站分类跳转异常"));
                }
                @Override public void onPageFinished(WebView v,String next) {
                    if (job.isDone() || !permitted(next) || !next.equals(v.getUrl())) return;
                    android.net.Uri requested=android.net.Uri.parse(url), actual=android.net.Uri.parse(next);
                    String expected=requested.getPath().replaceAll("/$","");
                    String received=actual.getPath().replaceAll("/$","");
                    String id=CategoryDirectory.id(expected);
                    if (!expected.equals(received) && (id.isEmpty() || !id.equals(CategoryDirectory.id(received)))) {
                        job.completeExceptionally(new IOException("原站分类发生变化"));
                        return;
                    }
                    for (String key:new String[]{"order","page"}) {
                        String value=requested.getQueryParameter(key);
                        if (value!=null && !value.equals(actual.getQueryParameter(key))) {
                            job.completeExceptionally(new IOException("原站未保留分类筛选条件"));
                            return;
                        }
                    }
                    snapshot(v,next,0);
                }
                private void snapshot(WebView v,String next,int attempt) {
                    if (job.isDone() || !next.equals(v.getUrl())) return;
                    v.evaluateJavascript("""
                        (()=>{
                          if(location.pathname.replace(/[/]$/,'')==='/categories'){
                            const selector='a[href*="/category/"],option[value*="/category/"],select[name*="categor"] option,select[id*="categor"] option'
                            if(!document.querySelector(selector))return null
                            const root=document.body.cloneNode(true)
                            root.querySelectorAll('script,style,svg,img,noscript,iframe,template').forEach(n=>n.remove())
                            return root.innerHTML.length<=3000000?root.innerHTML:null
                          }
                          if(!document.querySelector('#searchResultBox z-bookcard,.notFound,.not-found'))return null
                          return document.documentElement.outerHTML.length<=3000000?document.documentElement.outerHTML:null
                        })()
                        """,data->{
                        if (job.isDone() || !next.equals(v.getUrl())) return;
                        if (data!=null && !"null".equals(data)) job.complete(data);
                        else if (attempt<15) new android.os.Handler(activity.getMainLooper()).postDelayed(
                                ()->snapshot(v,next,attempt+1),400);
                    });
                }
                @Override public void onReceivedHttpError(WebView v,WebResourceRequest r,WebResourceResponse response) {
                    if (r.isForMainFrame() && response.getStatusCode()!=503)
                        job.completeExceptionally(new IOException("原站分类暂不可用"));
                }
                @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e) {
                    if (r.isForMainFrame()) job.completeExceptionally(new IOException("无法连接原站分类"));
                }
            });
            view.loadUrl(url);
        });
        try {
            String html=(String)new JSONTokener(job.get(16,TimeUnit.SECONDS)).nextValue();
            return Jsoup.parse(html,url);
        } catch (TimeoutException | ExecutionException e) {
            throw new IOException("原站分类暂不可用",e);
        } finally {
            job.cancel(false);
            pending=null;
        }
    }
}
