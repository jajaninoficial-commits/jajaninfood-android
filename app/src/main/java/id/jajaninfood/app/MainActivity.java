package id.jajaninfood.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;

import com.google.firebase.messaging.FirebaseMessaging;

import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    private static final String HOME_URL = "https://jajaninfood.my.id/";
    private static final String HOME_HOST = "jajaninfood.my.id";
    private static final int LOCATION_PERMISSION_REQUEST = 4101;
    private static final int FILE_CHOOSER_REQUEST = 4102;
    private static final String SUPABASE_URL = "https://shnwuyyrfqgmlsrccoqx.supabase.co";
    static final String SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InNobnd1eXlyZnFnbWxzcmNjb3F4Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTM3MjQxMTEsImV4cCI6MjEwOTMwMDExMX0.nF3_Na-dnM5_DwCTeC6IIyUL0dkKeysebPly8U5VcIE";

    private WebView webView;
    private ProgressBar progressBar;
    private GeolocationPermissions.Callback pendingLocationCallback;
    private String pendingLocationOrigin;
    private ValueCallback<Uri[]> pendingFileCallback;
    private static final int OVERLAY_SETTINGS_REQUEST = 4104;
    private static final int FULL_SCREEN_SETTINGS_REQUEST = 4105;
    private int specialPermissionStep = 0;
    private String pendingOrderId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        OrderMessagingService.createNotificationChannel(this);
        getWindow().setStatusBarColor(Color.rgb(0, 137, 128));
        getWindow().setNavigationBarColor(Color.rgb(0, 105, 98));

        FrameLayout root = new FrameLayout(this);
        webView = new WebView(this);
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setIndeterminate(false);
        progressBar.setMax(100);
        progressBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.rgb(255, 193, 7)));
        progressBar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(220, 240, 236)));
        FrameLayout.LayoutParams webParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        FrameLayout.LayoutParams progressParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(3));
        root.addView(webView, webParams);
        root.addView(progressBar, progressParams);
        setContentView(root);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setGeolocationEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSupportMultipleWindows(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setTextZoom(100);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settings.setSafeBrowsingEnabled(true);
        }

        webView.addJavascriptInterface(new StoreOverlayBridge(), "JAJANINfoodNative");
        webView.setBackgroundColor(Color.WHITE);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (isJajaninOrigin(Uri.parse(url))) {
                    installMerchantLogoutGuard();
                    registerPushTokenFromWebSession();
                    deliverIncomingOrderToWeb();
                    promptNotificationPermission();
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return routeUrl(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return routeUrl(Uri.parse(url));
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
                progressBar.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(
                    String origin, GeolocationPermissions.Callback callback) {
                Uri uri = Uri.parse(origin);
                if (!isJajaninOrigin(uri)) {
                    callback.invoke(origin, false, false);
                    return;
                }
                if (hasLocationPermission()) {
                    callback.invoke(origin, true, false);
                } else {
                    pendingLocationOrigin = origin;
                    pendingLocationCallback = callback;
                    requestPermissions(new String[] {
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    }, LOCATION_PERMISSION_REQUEST);
                }
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                    FileChooserParams params) {
                if (pendingFileCallback != null) pendingFileCallback.onReceiveValue(null);
                pendingFileCallback = callback;
                Intent intent;
                try {
                    intent = params.createIntent();
                    startActivityForResult(intent, FILE_CHOOSER_REQUEST);
                    return true;
                } catch (RuntimeException e) {
                    pendingFileCallback = null;
                    callback.onReceiveValue(null);
                    return false;
                }
            }
        });

        handleIncomingOrderIntent(getIntent());
        if (savedInstanceState != null && webView.restoreState(savedInstanceState) != null) {
            // Keep the restored page and its navigation history.
        } else {
            webView.loadUrl(HOME_URL);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingOrderIntent(intent);
        deliverIncomingOrderToWeb();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Retry registration when returning to the app (for example after sign-in
        // or notification permission prompts). The backend validates the current
        // Supabase session before associating this device with a merchant account.
        if (webView != null && webView.getUrl() != null) {
            Uri current = Uri.parse(webView.getUrl());
            if (isJajaninOrigin(current)) {
                webView.post(this::registerPushTokenFromWebSession);
            }
        }
        syncFloatingMenuFromSavedStoreState();
    }

    private void handleIncomingOrderIntent(Intent intent) {
        if (intent == null) return;
        String orderId = intent.getStringExtra("order_id");
        if (orderId != null && !orderId.trim().isEmpty()) {
            pendingOrderId = orderId;
            Toast.makeText(this, "Ada panggilan pesanan baru. Silakan periksa pesanan.", Toast.LENGTH_LONG).show();
        }
    }

    private void deliverIncomingOrderToWeb() {
        if (webView == null || pendingOrderId == null) return;
        final String orderId = pendingOrderId;
        pendingOrderId = null;
        String safeId = JSONObject.quote(orderId);
        webView.evaluateJavascript("(function(){window.dispatchEvent(new CustomEvent('jajaninfood:incoming-order',{detail:{order_id:" + safeId + "}}));})()", null);
    }

    private void promptNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) {
            promptCallPermissions();
            return;
        }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            promptCallPermissions();
            return;
        }
        if (shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            new AlertDialog.Builder(this)
                .setTitle("Izinkan notifikasi pesanan")
                .setMessage("JAJANINfood perlu izin notifikasi agar pesanan baru tetap dapat diberitahukan saat aplikasi tidak sedang dibuka.")
                .setNegativeButton("NANTI", (d, w) -> { })
                .setPositiveButton("IZINKAN", (d, w) ->
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 4103))
                .show();
        } else {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 4103);
        }
    }

    private void promptCallPermissions() {
        if (isFinishing()) return;
        if (Build.VERSION.SDK_INT < 34 && specialPermissionStep == 0) specialPermissionStep = 2;
        if (Build.VERSION.SDK_INT >= 34 && specialPermissionStep == 0) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null && !nm.canUseFullScreenIntent()) {
                specialPermissionStep = 1;
                new AlertDialog.Builder(this)
                    .setTitle("Aktifkan panggilan pesanan")
                    .setMessage("Agar panggilan pesanan dapat muncul memenuhi layar saat aplikasi lain dibuka atau layar terkunci, izinkan JAJANINfood menampilkan notifikasi layar penuh.")
                    .setNegativeButton("NANTI", (d, w) -> { specialPermissionStep = 2; promptCallPermissions(); })
                    .setPositiveButton("AKTIFKAN", (d, w) -> {
                        try {
                            startActivityForResult(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                    Uri.parse("package:" + getPackageName())), FULL_SCREEN_SETTINGS_REQUEST);
                        } catch (Exception e) { specialPermissionStep = 2; promptCallPermissions(); }
                    }).show();
                return;
            }
            specialPermissionStep = 2;
        }
        if (Build.VERSION.SDK_INT >= 23 && specialPermissionStep == 2 && !Settings.canDrawOverlays(this)) {
            specialPermissionStep = 3;
            new AlertDialog.Builder(this)
                .setTitle("Aktifkan layar mengambang")
                .setMessage("Izinkan JAJANINfood tampil di atas aplikasi lain agar pemberitahuan pesanan terlihat saat Anda membuka WhatsApp, YouTube, atau aplikasi lain.")
                .setNegativeButton("NANTI", (d, w) -> specialPermissionStep = 4)
                .setPositiveButton("AKTIFKAN", (d, w) -> {
                    try {
                        startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName())), OVERLAY_SETTINGS_REQUEST);
                    } catch (Exception e) { specialPermissionStep = 4; }
                }).show();
        }
    }

    private void syncFloatingMenuFromSavedStoreState() {
        String token = getSharedPreferences("jajaninfood_auth", MODE_PRIVATE)
                .getString("access_token", "");
        if (!token.isEmpty()) syncMerchantFloatingMenuFromSession(token);
        else stopFloatingMenu();
    }

    private void setFloatingMenuEnabled(boolean enabled) {
        // The database is authoritative. A closed store must keep the J panel visible.
        syncFloatingMenuFromSavedStoreState();
    }

    private void syncMerchantFloatingMenuFromSession(String accessToken) {
        if (accessToken == null || accessToken.trim().isEmpty()) {
            stopFloatingMenu();
            return;
        }
        getSharedPreferences("jajaninfood_auth", MODE_PRIVATE).edit()
                .putString("access_token", accessToken).apply();
        startFloatingMenuIfAllowed();
    }

    private void stopFloatingMenu() {
        try { stopService(new Intent(this, FloatingMenuService.class)); }
        catch (RuntimeException e) {
            android.util.Log.w("JAJANINfoodMenu", "Unable to stop floating menu", e);
        }
    }

    private final class StoreOverlayBridge {
        @JavascriptInterface
        public void setStoreState(boolean storeActive, int visibleProductCount) {
            // The authenticated Supabase session controls the native panel.
            // Store open/closed state is read from seller_stores by FloatingMenuService.
            runOnUiThread(() -> syncFloatingMenuFromSavedStoreState());
        }

        @JavascriptInterface
        public void checkLogoutAllowed(String callbackName) {
            checkMerchantLogoutAllowed(callbackName);
        }
    }

    // APK-only logout guard: verify the authoritative Supabase store state before
    // allowing the WebView's existing logout function to sign out the merchant.
    private void checkMerchantLogoutAllowed(String callbackName) {
        if (callbackName == null || !callbackName.matches("[A-Za-z0-9_]{1,80}")) return;
        final String token = getSharedPreferences("jajaninfood_auth", MODE_PRIVATE)
                .getString("access_token", "");
        new Thread(() -> {
            boolean allowed = false;
            String message = "Status toko belum dapat diverifikasi. Periksa koneksi, lalu coba lagi.";
            try {
                if (token.isEmpty()) throw new Exception("Sesi mitra belum dapat diverifikasi. Silakan muat ulang aplikasi.");
                String userRaw = supabaseGet("/auth/v1/user", token);
                String ownerId = new JSONObject(userRaw).optString("id", "");
                if (ownerId.isEmpty()) throw new Exception("Akun mitra belum dapat diverifikasi.");

                String storesRaw = supabaseGet(
                        "/rest/v1/seller_stores?select=id,is_open&owner_id=eq." + ownerId, token);
                org.json.JSONArray stores = new org.json.JSONArray(storesRaw);
                boolean hasOpenStore = false;
                for (int i = 0; i < stores.length(); i++) {
                    JSONObject store = stores.optJSONObject(i);
                    if (store != null && store.optBoolean("is_open", false)) {
                        hasOpenStore = true;
                        break;
                    }
                }
                allowed = !hasOpenStore;
                message = allowed ? "" : "Matikan toko terlebih dahulu sebelum keluar. Jika masih ada pesanan aktif, selesaikan pesanan sampai tuntas sebelum mematikan toko.";
            } catch (Exception e) {
                android.util.Log.w("JAJANINfoodLogout", "Logout ditahan karena status toko tidak dapat diverifikasi", e);
            }

            final boolean canLogout = allowed;
            final String resultMessage = message;
            runOnUiThread(() -> {
                if (webView == null) return;
                String callback = "if(typeof window." + callbackName + "==='function'){window."
                        + callbackName + "(" + canLogout + "," + JSONObject.quote(resultMessage) + ");}";
                webView.evaluateJavascript(callback, null);
            });
        }).start();
    }

    private String supabaseGet(String path, String accessToken) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(SUPABASE_URL + path).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(12000);
            connection.setRequestProperty("apikey", SUPABASE_ANON_KEY);
            connection.setRequestProperty("Authorization", "Bearer " + accessToken);
            connection.setRequestProperty("Accept", "application/json");
            int status = connection.getResponseCode();
            java.io.InputStream input = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[2048];
            int count;
            while (input != null && (count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            String body = output.toString("UTF-8");
            if (status < 200 || status >= 300) throw new Exception("Supabase HTTP " + status);
            return body;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private void installMerchantLogoutGuard() {
        if (webView == null) return;
        String script =
                "(function(){"
                + "function install(){"
                + "if(window.__jajaninNativeLogoutGuard||typeof window.jajaninLogout!=='function')return false;"
                + "var original=window.jajaninLogout;"
                + "window.jajaninLogout=async function(){"
                + "var verdict=await new Promise(function(resolve){"
                + "var finished=false;var finish=function(ok,msg){if(finished)return;finished=true;resolve({ok:!!ok,msg:msg||''});};"
                + "window.__jajaninLogoutDecision=finish;"
                + "try{if(!window.JAJANINfoodNative||typeof window.JAJANINfoodNative.checkLogoutAllowed!=='function'){finish(false,'Pemeriksaan status toko di aplikasi belum tersedia.');return;}"
                + "window.JAJANINfoodNative.checkLogoutAllowed('__jajaninLogoutDecision');"
                + "}catch(e){finish(false,'Status toko belum dapat diverifikasi. Periksa koneksi, lalu coba lagi.');}"
                + "window.setTimeout(function(){finish(false,'Pemeriksaan status toko terlalu lama. Periksa koneksi, lalu coba lagi.');},15000);"
                + "});"
                + "if(!verdict.ok){window.alert(verdict.msg||'Matikan toko terlebih dahulu sebelum keluar.');return;}"
                + "return original.apply(this,arguments);"
                + "};window.__jajaninNativeLogoutGuard=true;return true;"
                + "}"
                + "if(!install()){var tries=0;var timer=window.setInterval(function(){tries++;if(install()||tries>=50)window.clearInterval(timer);},200);}"
                + "})();";
        webView.evaluateJavascript(script, null);
    }

    private void startFloatingMenuIfAllowed() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) return;
        Intent service = new Intent(this, FloatingMenuService.class);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service);
            else startService(service);
        } catch (RuntimeException e) {
            android.util.Log.e("JAJANINfoodMenu", "Floating menu service could not start", e);
        }
    }

    private void registerPushTokenFromWebSession() {
        if (webView == null) return;
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(fcmToken -> {
            String script = "(function(){try{for(const k of Object.keys(localStorage)){if(k.endsWith('-auth-token')){const s=JSON.parse(localStorage.getItem(k));if(s&&s.access_token)return JSON.stringify({access_token:s.access_token});}}}catch(e){}return '';})()";
            runOnUiThread(() -> webView.evaluateJavascript(script, result -> {
                try {
                    Object decoded = new JSONTokener(result == null ? "\\\"\\\"" : result).nextValue();
                    if (!(decoded instanceof String) || ((String) decoded).isEmpty()) return;
                    JSONObject session = new JSONObject((String) decoded);
                    String accessToken = session.optString("access_token", "");
                    if (accessToken.isEmpty()) return;
                    getSharedPreferences("jajaninfood_auth", MODE_PRIVATE).edit()
                            .putString("access_token", accessToken).apply();
                    new Thread(() -> sendPushTokenRegistration(fcmToken, accessToken)).start();
                    syncMerchantFloatingMenuFromSession(accessToken);
                } catch (Exception ignored) {
                    // No authenticated Supabase session is available in this WebView yet.
                }
            }));
        });
    }

    private void sendPushTokenRegistration(String fcmToken, String accessToken) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(SUPABASE_URL + "/functions/v1/register-device-token");
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("apikey", SUPABASE_ANON_KEY);
            connection.setRequestProperty("Authorization", "Bearer " + accessToken);
            JSONObject payload = new JSONObject();
            payload.put("token", fcmToken);
            payload.put("platform", "android");
            payload.put("app_version", "1.0.1");
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload.toString().getBytes(StandardCharsets.UTF_8));
            }
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                android.util.Log.w("JAJANINfoodPush", "Token registration returned HTTP " + status);
            }
        } catch (Exception e) {
            android.util.Log.w("JAJANINfoodPush", "Token registration could not complete", e);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private boolean isJajaninOrigin(Uri uri) {
        String host = uri.getHost();
        return "https".equalsIgnoreCase(uri.getScheme()) &&
                (HOME_HOST.equalsIgnoreCase(host) ||
                 (host != null && host.toLowerCase().endsWith("." + HOME_HOST)));
    }

    private boolean routeUrl(Uri uri) {
        if (isJajaninOrigin(uri)) return false;
        openExternal(uri);
        return true;
    }

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void openExternal(Uri uri) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException ignored) {
            // No compatible application is installed.
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 4103) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                Toast.makeText(this, "Notifikasi pesanan JAJANINfood diizinkan.", Toast.LENGTH_SHORT).show();
                promptCallPermissions();
            } else {
                new AlertDialog.Builder(this)
                    .setTitle("Notifikasi belum diizinkan")
                    .setMessage("Tanpa izin notifikasi, pemberitahuan pesanan baru mungkin tidak muncul saat Anda berada di aplikasi lain.")
                    .setNegativeButton("NANTI", (d, w) -> { })
                    .setPositiveButton("BUKA PENGATURAN", (d, w) -> {
                        Intent settings = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                        settings.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                        startActivity(settings);
                    }).show();
            }
        } else if (requestCode == LOCATION_PERMISSION_REQUEST && pendingLocationCallback != null) {
            boolean granted = hasLocationPermission();
            pendingLocationCallback.invoke(pendingLocationOrigin, granted, false);
            pendingLocationCallback = null;
            pendingLocationOrigin = null;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FULL_SCREEN_SETTINGS_REQUEST) {
            specialPermissionStep = 2;
            promptCallPermissions();
        } else if (requestCode == OVERLAY_SETTINGS_REQUEST) {
            specialPermissionStep = 4;
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Layar mengambang belum diizinkan. Notifikasi panggilan tetap tersedia.", Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, "Layar mengambang JAJANINfood aktif.", Toast.LENGTH_SHORT).show();
                syncFloatingMenuFromSavedStoreState();
            }
        }
        if (requestCode == FILE_CHOOSER_REQUEST && pendingFileCallback != null) {
            Uri[] result = resultCode == RESULT_OK && data != null
                    ? WebChromeClient.FileChooserParams.parseResult(resultCode, data) : null;
            pendingFileCallback.onReceiveValue(result);
            pendingFileCallback = null;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) webView.saveState(outState);
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (pendingFileCallback != null) pendingFileCallback.onReceiveValue(null);
        if (pendingLocationCallback != null) pendingLocationCallback.invoke(pendingLocationOrigin, false, false);
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}