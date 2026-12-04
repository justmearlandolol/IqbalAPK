package id.iqbalride.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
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
    static final String EXTRA_PREFILL_TODAY = "id.iqbalride.app.extra.PREFILL_TODAY";

    private static final String APP_URL = "https://iqbalride.vercel.app";
    private static final int CREATE_CSV = 41;
    private static final int FILE_PICKER = 42;
    private static final int REQUEST_NOTIFICATION_PERMISSION = 43;

    private WebView webView;
    private String pendingCsv = "";
    private ValueCallback<Uri[]> uploadCallback;
    private boolean pendingPrefill = false;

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
        webView.addJavascriptInterface(new IqbalRideBridge(), "IqbalRideBridge");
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
                if (url != null && url.startsWith(APP_URL)) {
                    runPendingPrefill();
                }
            }
        });
        setContentView(webView);
        if (state == null) webView.loadUrl(APP_URL);
        else webView.restoreState(state);

        // Weekday reminder: request permissions and (re)arm the next alarm.
        // Scheduling is idempotent — safe to call on every app start.
        requestNotificationPermissionIfNeeded();
        requestExactAlarmPermissionIfNeeded();
        ReminderScheduler.scheduleNext(this);

        // Notification "Yes bru" action may have launched us with a prefill request.
        pendingPrefill = getIntent().getBooleanExtra(EXTRA_PREFILL_TODAY, false);
        runPendingPrefill();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getBooleanExtra(EXTRA_PREFILL_TODAY, false)) {
            pendingPrefill = true;
            runPendingPrefill();
        }
    }

    /**
     * Asks the website to prefill today's Quick Record. The website queues
     * the request until the page is loaded and the user is authenticated
     * (see {@code window.iqbalRidePrefillToday} in iqbal.html). Nothing is
     * submitted automatically; the user reviews and submits manually.
     */
    private void runPendingPrefill() {
        if (!pendingPrefill || webView == null) return;
        String url = webView.getUrl();
        if (url == null || !url.startsWith(APP_URL)) return;
        pendingPrefill = false;
        webView.evaluateJavascript(
                "if(window.iqbalRidePrefillToday){window.iqbalRidePrefillToday();}", null);
    }

    private boolean isAppUrl(String url) {
        return url != null && url.startsWith(APP_URL);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) return;
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                REQUEST_NOTIFICATION_PERMISSION);
    }

    private void requestExactAlarmPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;
        AlarmManager alarmManager =
                (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null || alarmManager.canScheduleExactAlarms()) return;
        SharedPreferences prefs = ReminderScheduler.prefs(this);
        if (prefs.getBoolean(ReminderScheduler.KEY_EXACT_ALARM_ASKED, false)) return;
        prefs.edit().putBoolean(ReminderScheduler.KEY_EXACT_ALARM_ASKED, true).apply();
        try {
            Intent request = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
            request.setData(Uri.parse("package:" + getPackageName()));
            startActivity(request);
        } catch (Exception ignored) {
            // If the settings screen is unavailable, the scheduler falls back
            // to inexact alarms — the reminder still works, less precisely.
        }
    }

    private class CsvBridge {
        @JavascriptInterface
        public void save(String encoded) {
            // Origin allowlist: only the app website may use the bridge.
            if (!isAppUrl(webView.getUrl())) return;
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

    /**
     * Minimal native bridge for the website. Exposes no tokens and no
     * sensitive data — it only lets the page detect the native app context.
     */
    private class IqbalRideBridge {
        @JavascriptInterface
        public boolean isNativeApp() {
            return true;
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
