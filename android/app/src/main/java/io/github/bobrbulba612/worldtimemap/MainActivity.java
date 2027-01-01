package io.github.bobrbulba612.worldtimemap;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    private static final String SITE = "https://worldatlas-spring.onrender.com";
    private static final String START = SITE + "/app/index.html";
    private WebView web;
    private ValueCallback<Uri[]> picker;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.setFitsSystemWindows(true);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        // по этой метке страница понимает, что нужен вход по коду
        s.setUserAgentString(s.getUserAgentString() + " WorldTimeMapDesktop/1.0");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                if (url.toString().startsWith(SITE + "/")) return false;
                open(url);
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (!request.isForMainFrame()) return;
                view.loadData("<body style='font:18px sans-serif;text-align:center;padding-top:40vh'>Connecting…</body>",
                    "text/html; charset=utf-8", null);
                view.postDelayed(() -> view.loadUrl(START), 5000);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (picker != null) picker.onReceiveValue(null);
                picker = callback;
                try {
                    startActivityForResult(params.createIntent(), 1);
                } catch (ActivityNotFoundException e) {
                    picker = null;
                    return false;
                }
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "WTMNative");
        web.loadUrl(START);
    }

    /** Страница передаёт избранные города и домашний пояс для виджетов. */
    private class Bridge {
        @android.webkit.JavascriptInterface
        public void save(String json) {
            android.content.SharedPreferences prefs = CityWidget.prefs(MainActivity.this);
            if (json.equals(prefs.getString("data", null))) return;
            prefs.edit().putString("data", json).apply();
            CityWidget.updateAll(MainActivity.this);
        }

        @android.webkit.JavascriptInterface
        public void addWidget(String name, String zone) {
            runOnUiThread(() -> {
                if (!CityWidget.requestPin(MainActivity.this, name, zone)) {
                    android.widget.Toast.makeText(MainActivity.this,
                        "Удерживайте рабочий стол → Виджеты → WorldTimeMap", android.widget.Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    private void open(Uri url) {
        String scheme = url.getScheme();
        if (!"https".equals(scheme) && !"tg".equals(scheme)) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, url));
        } catch (ActivityNotFoundException ignored) {
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request != 1 || picker == null) return;
        picker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
        picker = null;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
}
