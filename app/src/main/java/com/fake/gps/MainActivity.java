package com.fake.gps;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    /** Виртуальный адрес интерфейса; он же Referer для серверов карт. */
    private static final String BASE = "https://com.fake.gps/";
    private static final int EXPORT = 1, IMPORT = 2;

    private WebView web;
    private String pendingImport;
    private boolean picking;
    private boolean pageReady;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setUserAgentString("FakeGPS/1.0 (com.fake.gps; Android)");
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                return url.startsWith(BASE) ? asset(url.substring(BASE.length())) : null;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                // внешние ссылки — в браузер, чтобы чужие страницы не получили доступ к Bridge
                if ("https".equals(request.getUrl().getScheme())) {
                    open(new Intent(Intent.ACTION_VIEW, request.getUrl()));
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                pageReady = true;
                handleGeo(getIntent());
                deliverImport();
            }

            @Override
            public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                // процесс WebView упал или выгружен системой — пересоздаём экран вместо падения
                pageReady = false;
                recreate();
                return true;
            }
        });
        setContentView(web);
        web.loadUrl(BASE + "index.html");

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 0);
        }
    }

    private WebResourceResponse asset(String path) {
        int q = path.indexOf('?');
        if (q >= 0) path = path.substring(0, q);
        String type = path.endsWith(".js") ? "text/javascript"
                : path.endsWith(".css") ? "text/css"
                : path.endsWith(".html") ? "text/html" : "application/octet-stream";
        try {
            return new WebResourceResponse(type, "UTF-8", getAssets().open(path));
        } catch (IOException e) {
            return new WebResourceResponse("text/plain", "UTF-8", null);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (pageReady) handleGeo(intent);
    }

    /** Ссылки вида geo:55.03,82.92 или geo:0,0?q=55.03,82.92 */
    private void handleGeo(Intent intent) {
        Uri data = intent.getData();
        if (data == null || !"geo".equals(data.getScheme())) return;
        String text = data.getSchemeSpecificPart();
        Matcher m = Pattern.compile("(-?\\d+(?:\\.\\d+)?),\\s*(-?\\d+(?:\\.\\d+)?)").matcher(text);
        double lat = 0, lng = 0;
        while (m.find()) {
            lat = Double.parseDouble(m.group(1));
            lng = Double.parseDouble(m.group(2));
            if (lat != 0 || lng != 0) break;
        }
        if ((lat != 0 || lng != 0) && Math.abs(lat) <= 90 && Math.abs(lng) <= 180) js("App.goTo(" + lat + "," + lng + ")");
        intent.setData(null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        resumeMocking();
        if (pageReady) js("App.refresh()");
    }

    /** Если приложение было закрыто системой или смахнуто без «Стоп», продолжаем подмену. */
    private void resumeMocking() {
        if (MockService.running || !"1".equals(Store.get(this, "active")) || !Mocker.isAllowed(this)) return;
        Compat.startService(this, new Intent(this, MockService.class).setAction(MockService.START));
    }

    @Override
    protected void onPause() {
        web.onPause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        super.onStop();
        // смена значка может закрыть экран, поэтому не во время выбора файла
        if (!picking && !isChangingConfigurations()) Style.applyIcon(this);
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (pageReady) js("App.refresh()");
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("App.back()", result -> {
            if (!"true".equals(result)) moveTaskToBack(true);
        });
    }

    private void js(String code) {
        web.evaluateJavascript(code, null);
    }

    private void open(Intent i) {
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, Lang.text(this, R.string.no_app), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        picking = false;
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        try {
            if (request == EXPORT) {
                // данные лежат в хранилище: экран мог быть пересоздан, пока открыт выбор файла
                String content = Store.get(this, "export");
                if (content.isEmpty()) return;
                // "wt" обрезает старый файл при перезаписи
                try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                    out.write(content.getBytes("UTF-8"));
                }
                Toast.makeText(this, Lang.text(this, R.string.saved), Toast.LENGTH_SHORT).show();
            } else if (request == IMPORT) {
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                    byte[] chunk = new byte[8192];
                    int n;
                    while ((n = in.read(chunk)) > 0 && buf.size() < 2_000_000) buf.write(chunk, 0, n);
                }
                pendingImport = buf.toString("UTF-8");
                deliverImport();
            }
        } catch (IOException | RuntimeException e) {
            Toast.makeText(this, Lang.text(this, R.string.file_error), Toast.LENGTH_LONG).show();
        }
    }

    private void deliverImport() {
        if (!pageReady || pendingImport == null) return;
        js("App.imported(" + JSONObject.quote(pendingImport) + ")");
        pendingImport = null;
    }

    /** Методы, доступные из JavaScript. Вызываются не в главном потоке. */
    private class Bridge {
        @JavascriptInterface
        public String load(String key) {
            return Store.get(MainActivity.this, key);
        }

        @JavascriptInterface
        public void save(String key, String value) {
            Store.set(MainActivity.this, key, value);
            if ("settings".equals(key)) send(MockService.RELOAD);
        }

        @JavascriptInterface
        public String state() {
            return MockService.state;
        }

        @JavascriptInterface
        public boolean canMock() {
            return MockService.running || Mocker.isAllowed(MainActivity.this);
        }

        @JavascriptInterface
        public void start(String session) {
            runOnUiThread(() -> Compat.startService(MainActivity.this,
                    new Intent(MainActivity.this, MockService.class)
                            .setAction(MockService.START)
                            .putExtra("session", session)));
        }

        @JavascriptInterface
        public void stop() {
            send(MockService.STOP);
        }

        @JavascriptInterface
        public void pause() {
            send(MockService.PAUSE);
        }

        @JavascriptInterface
        public void speed(double metersPerSecond) {
            runOnUiThread(() -> {
                if (MockService.running) {
                    startService(new Intent(MainActivity.this, MockService.class)
                            .setAction(MockService.SPEED).putExtra("speed", metersPerSecond));
                }
            });
        }

        @JavascriptInterface
        public void joystick() {
            runOnUiThread(() -> {
                if (!Settings.canDrawOverlays(MainActivity.this)) {
                    Toast.makeText(MainActivity.this,
                            Lang.text(MainActivity.this, R.string.overlay_needed), Toast.LENGTH_LONG).show();
                    open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                } else {
                    send(MockService.JOYSTICK);
                }
            });
        }

        @JavascriptInterface
        public void developerSettings() {
            runOnUiThread(() -> open(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)));
        }

        @JavascriptInterface
        public void batterySettings() {
            runOnUiThread(() -> open(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));
        }

        @JavascriptInterface
        public void aboutPhone() {
            runOnUiThread(() -> open(new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)));
        }

        @JavascriptInterface
        public void share(String text) {
            runOnUiThread(() -> open(Intent.createChooser(
                    new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
                    Lang.text(MainActivity.this, R.string.share_title))));
        }

        @JavascriptInterface
        public void exportFile(String content) {
            runOnUiThread(() -> {
                Store.set(MainActivity.this, "export", content);
                pick(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE, "fakegps.json"), EXPORT);
            });
        }

        @JavascriptInterface
        public void importFile() {
            runOnUiThread(() -> pick(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*"), IMPORT));
        }

        @JavascriptInterface
        public boolean systemDark() {
            return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
        }

        @JavascriptInterface
        public String systemLang() {
            return Lang.system(MainActivity.this);
        }

        @JavascriptInterface
        public String palette() {
            return Style.palette(MainActivity.this);
        }

        @JavascriptInterface
        @SuppressWarnings("deprecation")
        public void systemBars(boolean dark, String background) {
            runOnUiThread(() -> {
                Window w = getWindow();
                int color;
                try {
                    color = Color.parseColor(background);
                } catch (IllegalArgumentException e) {
                    color = dark ? Color.BLACK : Color.WHITE;
                }
                w.setStatusBarColor(color);
                int flags = dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 26) {
                    w.setNavigationBarColor(color);
                    if (!dark) flags |= 0x10; // SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                }
                w.getDecorView().setSystemUiVisibility(flags);
            });
        }
    }

    private void pick(Intent intent, int code) {
        try {
            startActivityForResult(intent, code);
            picking = true;
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, Lang.text(this, R.string.no_app), Toast.LENGTH_LONG).show();
        }
    }

    private void send(String action) {
        runOnUiThread(() -> {
            if (MockService.running) {
                startService(new Intent(this, MockService.class).setAction(action));
            }
        });
    }
}
