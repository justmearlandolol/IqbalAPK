package id.iqbalride.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import android.util.Base64;

public class MainActivity extends Activity {
    private static final int CREATE_CSV = 41;
    private static final int FILE_PICKER = 42;
    private WebView webView;
    private String pendingCsv = "";
    private ValueCallback<Uri[]> uploadCallback;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFF101624);
        getWindow().setNavigationBarColor(0xFF101624);
        webView = new WebView(this);
        webView.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.getSettings().setDatabaseEnabled(true);
        webView.getSettings().setAllowFileAccess(false);
        webView.getSettings().setMediaPlaybackRequiresUserGesture(true);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);
        webView.addJavascriptInterface(new CsvBridge(), "AndroidCsv");
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (uploadCallback != null) uploadCallback.onReceiveValue(null);
                uploadCallback = callback;
                try {
                    startActivityForResult(params.createIntent(), FILE_PICKER);
                    return true;
                } catch (Exception e) {
                    uploadCallback = null;
                    return false;
                }
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String host = request.getUrl().getHost();
                if (host != null && (host.equals("iqbalride.vercel.app") || host.endsWith(".supabase.co") || host.equals("accounts.google.com") || host.endsWith("google.com"))) return false;
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                String js = "(()=>{if(window.__csvBridgeReady)return;window.__csvBridgeReady=true;const old=URL.createObjectURL;URL.createObjectURL=function(b){if(b&&b.type&&(/csv|text\\/plain/i).test(b.type)){b.text().then(t=>AndroidCsv.save(btoa(unescape(encodeURIComponent(t)))))}return old.call(this,b)}})()";
                view.evaluateJavascript(js, null);
            }
        });
        setContentView(webView);
        if (state == null) webView.loadUrl("https://iqbalride.vercel.app/");
        else webView.restoreState(state);
    }

    private class CsvBridge {
        @JavascriptInterface
        public void save(String encoded) {
            runOnUiThread(() -> {
                try {
                    byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
                    pendingCsv = new String(bytes, StandardCharsets.UTF_8);
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("text/csv");
                    intent.putExtra(Intent.EXTRA_TITLE, "iqbal-ride-tracker.csv");
                    startActivityForResult(intent, CREATE_CSV);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Gagal menyiapkan CSV", Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_PICKER && uploadCallback != null) {
            Uri[] result = resultCode == RESULT_OK && data != null && data.getData() != null ? new Uri[]{data.getData()} : null;
            uploadCallback.onReceiveValue(result);
            uploadCallback = null;
        }
        if (requestCode == CREATE_CSV && resultCode == RESULT_OK && data != null && data.getData() != null) {
            try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                out.write(pendingCsv.getBytes(StandardCharsets.UTF_8));
                Toast.makeText(this, "CSV berhasil disimpan", Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                Toast.makeText(this, "Gagal menyimpan CSV", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        webView.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }
}
