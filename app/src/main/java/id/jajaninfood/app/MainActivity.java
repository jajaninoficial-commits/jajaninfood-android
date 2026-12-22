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
import android.webkit.JsResult;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;

import com.google.firebase.messaging.FirebaseMessaging;

import org.json.JSONArray;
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
    private boolean permissionWizardStartedThisSession = false;
    private String pendingOrderId;
    private Boolean pendingNativeStoreOpenAfterPermission = null;
    private boolean pendingRefreshAfterOverlayPermission = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // The native merchant bubble is started only after the signed-in store is verified as open.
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
                    // Hide only the legacy floating merchant logo/menu from the website.
                    // Keep the bottom navigation, checkout controls, and order-call UI intact.
                    String hideLegacyFloatingLogo = "(function(){"
                            + "var id='jajanin-disable-floating-logo';"
                            + "if(!document.getElementById(id)){"
                            + "var s=document.createElement('style');s.id=id;"
                            + "s.textContent='#jajanin-floating-store-panel,#jajanin-floating-merchant-menu{display:none!important;visibility:hidden!important;pointer-events:none!important}';"
                            + "(document.head||document.documentElement).appendChild(s);"
                            + "}"
                             + "})()";
                    view.evaluateJavascript(hideLegacyFloatingLogo, null);
                    injectNativeStoreControls(view);
                    registerPushTokenFromWebSession();
                    startSupabaseSessionMonitor();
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
            public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
                new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setPositiveButton("YA", (dialog, which) -> result.confirm())
                        .setNegativeButton("BATAL", (dialog, which) -> result.cancel())
                        .setOnCancelListener(dialog -> result.cancel())
                        .show();
                return true;
            }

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
        String savedToken = getSharedPreferences("jajaninfood_auth", MODE_PRIVATE)
                .getString("access_token", "");
        if (!savedToken.isEmpty()) syncMerchantFloatingMenuFromSession(savedToken);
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
        if (permissionWizardStartedThisSession || isFinishing()) return;
        permissionWizardStartedThisSession = true;
        new AlertDialog.Builder(this)
            .setTitle("Pengaturan izin JAJANINfood")
            .setMessage("Agar pesanan tidak terlewat, mari aktifkan izin yang dibutuhkan aplikasi.\n\n1. Notifikasi pesanan masuk\n2. Panggilan pesanan layar penuh\n3. Logo dan menu mengambang saat Anda membuka aplikasi lain\n\nSetiap izin akan diperiksa dan Anda dapat mengaktifkannya melalui Pengaturan Android.")
            .setNegativeButton("NANTI", (d, w) -> { })
            .setPositiveButton("MULAI", (d, w) -> requestNotificationPermissionStep())
            .show();
    }

    private void requestNotificationPermissionStep() {
        if (Build.VERSION.SDK_INT < 33 ||
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            promptCallPermissions();
            return;
        }
        if (shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            new AlertDialog.Builder(this)
                .setTitle("1. Izinkan notifikasi pesanan")
                .setMessage("Notifikasi diperlukan agar informasi pesanan baru tetap muncul ketika JAJANINfood tidak sedang dibuka.")
                .setNegativeButton("LEWATI", (d, w) -> promptCallPermissions())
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
                    .setTitle("2. Aktifkan panggilan pesanan layar penuh")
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
                .setTitle("3. Aktifkan layar mengambang")
                .setMessage("Izinkan JAJANINfood tampil di atas aplikasi lain agar pemberitahuan pesanan terlihat saat Anda membuka WhatsApp, YouTube, atau aplikasi lain.")
                .setNegativeButton("LEWATI", (d, w) -> { specialPermissionStep = 4; showPermissionWizardSummary(); })
                .setPositiveButton("AKTIFKAN", (d, w) -> {
                    try {
                        startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName())), OVERLAY_SETTINGS_REQUEST);
                    } catch (Exception e) { specialPermissionStep = 4; showPermissionWizardSummary(); }
                }).show();
        }
        if (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)) {
            showPermissionWizardSummary();
        }
    }

    private void showPermissionWizardSummary() {
        boolean notifications = Build.VERSION.SDK_INT < 33 ||
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        boolean fullScreen = Build.VERSION.SDK_INT < 34 || (manager != null && manager.canUseFullScreenIntent());
        boolean overlay = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
        String message = "Status izin JAJANINfood saat ini:\n\n"
                + "Notifikasi: " + (notifications ? "AKTIF" : "BELUM AKTIF") + "\n"
                + "Panggilan layar penuh: " + (fullScreen ? "AKTIF" : "BELUM AKTIF") + "\n"
                + "Layar mengambang: " + (overlay ? "AKTIF" : "BELUM AKTIF") + "\n\n"
                + "Izin yang belum aktif dapat diubah kapan saja melalui Pengaturan Android > Aplikasi > JAJANINfood > Izin atau Akses khusus.";
        new AlertDialog.Builder(this)
                .setTitle("Pemeriksaan izin selesai")
                .setMessage(message)
                .setPositiveButton("SELESAI", (d, w) -> {
                    if (overlay) syncFloatingMenuFromSavedStoreState();
                })
                .show();
    }

    private void syncFloatingMenuFromSavedStoreState() {
        String token = getSharedPreferences("jajaninfood_auth", MODE_PRIVATE)
                .getString("access_token", "");
        if (!token.isEmpty()) syncMerchantFloatingMenuFromSession(token);
    }

    private void setFloatingMenuEnabled(boolean enabled) {
        if (enabled) syncFloatingMenuFromSavedStoreState();
        else stopFloatingMenu();
    }

    private void stopFloatingMenu() {
        try { stopService(new Intent(this, FloatingMenuService.class)); }
        catch (RuntimeException e) {
            android.util.Log.w("JAJANINfoodMenu", "Unable to stop floating menu", e);
        }
    }

    private final class StoreOverlayBridge {
        @JavascriptInterface
        public void onSupabaseSession(String accessToken) {
            final String token = accessToken == null ? "" : accessToken.trim();
            if (token.isEmpty()) {
                getSharedPreferences("jajaninfood_auth", MODE_PRIVATE).edit().remove("access_token").apply();
                runOnUiThread(() -> stopFloatingMenu());
                return;
            }
            getSharedPreferences("jajaninfood_auth", MODE_PRIVATE).edit()
                    .putString("access_token", token).apply();
            runOnUiThread(() -> syncMerchantFloatingMenuFromSession(token));
        }

        @JavascriptInterface
        public void onWebsiteStoreStatusChanged(boolean open) {
            runOnUiThread(() -> {
                getSharedPreferences("jajaninfood_floating_menu", MODE_PRIVATE).edit()
                        .putBoolean("store_open", open).apply();
                if (!open) {
                    stopFloatingMenu();
                    return;
                }
                if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(MainActivity.this)) {
                    pendingRefreshAfterOverlayPermission = true;
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("Aktifkan panel mengambang")
                            .setMessage("Toko sudah dibuka di website. Izinkan JAJANINfood tampil di atas aplikasi lain agar panel toko Android ikut muncul.")
                            .setNegativeButton("NANTI", (dialog, which) -> pendingRefreshAfterOverlayPermission = false)
                            .setPositiveButton("BUKA PENGATURAN", (dialog, which) -> {
                                try {
                                    startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:" + getPackageName())), OVERLAY_SETTINGS_REQUEST);
                                } catch (RuntimeException e) {
                                    pendingRefreshAfterOverlayPermission = false;
                                    Toast.makeText(MainActivity.this, "Pengaturan izin layar mengambang tidak dapat dibuka.", Toast.LENGTH_LONG).show();
                                }
                            })
                            .setOnCancelListener(dialog -> pendingRefreshAfterOverlayPermission = false)
                            .show();
                    return;
                }
                startFloatingMenuIfAllowed();
            });
        }

        @JavascriptInterface
        public void setStoreOpenFromProfile(boolean open) {
            runOnUiThread(() -> {
                if (open && Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(MainActivity.this)) {
                    pendingNativeStoreOpenAfterPermission = true;
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("Aktifkan panel mengambang")
                            .setMessage("JAJANINfood perlu izin Tampil di atas aplikasi lain agar panel toko muncul setelah toko dibuka. Aktifkan izin tersebut, lalu aplikasi akan melanjutkan proses buka toko.")
                            .setNegativeButton("BATAL", (dialog, which) -> pendingNativeStoreOpenAfterPermission = null)
                            .setPositiveButton("BUKA PENGATURAN", (dialog, which) -> {
                                try {
                                    startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:" + getPackageName())), OVERLAY_SETTINGS_REQUEST);
                            } catch (RuntimeException e) {
                                    pendingNativeStoreOpenAfterPermission = null;
                                    Toast.makeText(MainActivity.this, "Pengaturan izin layar mengambang tidak dapat dibuka.", Toast.LENGTH_LONG).show();
                                }
                            })
                            .setOnCancelListener(dialog -> pendingNativeStoreOpenAfterPermission = null)
                            .show();
                    return;
                }
                startNativeStoreOpenRequest(open);
            });
        }

        @JavascriptInterface
        public String getStoreOpenStatus() {
            android.content.SharedPreferences prefs = getSharedPreferences("jajaninfood_floating_menu", MODE_PRIVATE);
            return prefs.contains("store_open") ? String.valueOf(prefs.getBoolean("store_open", false)) : "";
        }

        @JavascriptInterface
        public void refreshStoreStatus() {
            // Website sudah menyimpan perubahan ke Supabase. Minta panel native
            // membaca ulang seller_stores.is_open agar status langsung sama.
            runOnUiThread(() -> {
                Intent service = new Intent(MainActivity.this, FloatingMenuService.class);
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service);
                    else startService(service);
                } catch (RuntimeException e) {
                    android.util.Log.w("JAJANINfoodMenu", "Unable to refresh native store status", e);
                }
            });
        }

        @JavascriptInterface
        public void setStoreState(boolean storeActive, int visibleProductCount) {
            // The native Android panel is controlled by the authenticated merchant
            // session and Supabase store ownership, never by website UI state.
            // Keep this bridge for backward compatibility with older website builds.
            android.util.Log.d("JAJANINfoodMenu", "Website store-state hint ignored; native session sync is authoritative.");
        }
    }

    private void startNativeStoreOpenRequest(boolean open) {
        Intent service = new Intent(this, FloatingMenuService.class);
        service.setAction(FloatingMenuService.ACTION_SET_STORE_OPEN);
        service.putExtra("is_open", open);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service);
            else startService(service);
            Toast.makeText(this, open ? "Memproses buka toko..." : "Memproses tutup toko...", Toast.LENGTH_SHORT).show();
        } catch (RuntimeException e) {
            android.util.Log.e("JAJANINfoodMenu", "Unable to start store panel service", e);
            Toast.makeText(this, "Panel toko gagal dijalankan. Periksa izin layar mengambang dan coba lagi.", Toast.LENGTH_LONG).show();
        }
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

    private void setNativeMerchantPanelEnabled(boolean enabled) {
        if (enabled) startFloatingMenuIfAllowed();
        else stopFloatingMenu();
    }

    private void startFloatingMenuIfAllowed() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) return;
        Intent service = new Intent(this, FloatingMenuService.class);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service);
            else startService(service);
        } catch (RuntimeException e) {
            android.util.Log.w("JAJANINfoodMenu", "Unable to start merchant floating logo", e);
        }
    }


    private void injectNativeStoreControls(WebView view) {
        // Android must expose its own store switch even when the website markup changes.
        // The website section has a stable ID; do not depend on translated or descriptive text.
        String script = "(function(){"
            + "var attempts=0;"
            + "function norm(s){return (s||'').replace(/\\s+/g,' ').trim().toLowerCase();}"
            + "function add(){try{"
            + "var bridge=window.JAJANINfoodNative;"
            + "if(!bridge||!bridge.setStoreOpenFromProfile||!bridge.getStoreOpenStatus)return false;"
            + "if(!window.__jajaninAndroidLogoutGuard){window.__jajaninAndroidLogoutGuard=true;function blockLogout(ev,el){try{if(bridge.getStoreOpenStatus()!=='true'||!el)return false;var label=norm((el.innerText||el.value||'')+' '+(el.id||'')+' '+(el.className||'')+' '+(el.getAttribute('name')||'')+' '+(el.getAttribute('data-action')||'')+' '+(el.getAttribute('aria-label')||'')+' '+(el.getAttribute('title')||'')+' '+(el.getAttribute('href')||''));if(!/\\b(logout|log out|signout|sign out|keluar)\\b/.test(label))return false;ev.preventDefault();ev.stopImmediatePropagation();alert('Toko masih BUKA. Tutup toko terlebih dahulu sebelum keluar dari akun.');return true;}catch(e){return false;}}document.addEventListener('click',function(ev){var el=ev.target&&ev.target.closest?ev.target.closest('button,a,[role=button],input[type=submit],[data-action],[id]'):null;blockLogout(ev,el);},true);document.addEventListener('submit',function(ev){var form=ev.target;if(!form)return;var hint=norm((form.action||'')+' '+(form.id||'')+' '+(form.className||''));if(/\\b(logout|signout|keluar)\\b/.test(hint)||form.querySelector('[id*=logout],[class*=logout],[data-action*=logout]'))blockLogout(ev,form);},true);}"
            + "var panel=document.getElementById('jajanin-store-mode-panel')||document.querySelector('section[aria-label=\\\"Pengaturan status toko\\\"]');"
            + "if(!panel){var heads=Array.from(document.querySelectorAll('h1,h2,h3,h4,h5,strong,b,div,span'));"
            + "var heading=heads.find(function(el){var t=norm(el.innerText||el.textContent);return t.indexOf('status toko')>=0&&t.length<=48;});"
            + "if(heading){panel=heading.closest('section,article')||heading.parentElement?.parentElement||heading.parentElement;}}"
            + "if(!panel){var dashboard=document.getElementById('seller-dashboard');"
            + "if(dashboard&&dashboard.offsetParent!==null){panel=document.getElementById('jajanin-native-store-panel');"
            + "if(!panel){panel=document.createElement('section');panel.id='jajanin-native-store-panel';"
            + "panel.setAttribute('aria-label','Pengaturan status toko Android');"
            + "panel.style.cssText='box-sizing:border-box;display:block;width:100%;margin:12px 0;padding:14px;border:1px solid #8ed8ce;border-radius:14px;background:#effcf9';"
            + "var heading=document.createElement('div');heading.textContent='🏪 STATUS TOKO ANDROID';"
            + "heading.style.cssText='font-weight:800;font-size:14px;color:#087c74;margin-bottom:8px';panel.appendChild(heading);"
            + "dashboard.insertBefore(panel,dashboard.children.length>1?dashboard.children[1]:null);}}}"
            + "if(!panel)return false;"
            + "var wrap=panel.querySelector('#jajanin-native-store-controls');"
            + "if(!wrap){"
            + "wrap=document.createElement('div');wrap.id='jajanin-native-store-controls';"
            + "wrap.style.cssText='box-sizing:border-box;display:flex;flex-direction:column;gap:8px;width:100%;margin:12px 0;padding:12px;border:1px solid #8ed8ce;border-radius:13px;background:#effcf9';"
            + "var label=document.createElement('div');label.textContent='KONTROL TOKO ANDROID';"
            + "label.style.cssText='font-weight:800;font-size:13px;color:#087c74;line-height:1.4';wrap.appendChild(label);"
            + "var note=document.createElement('div');note.id='jajanin-native-store-note';"
            + "note.textContent='Tombol khusus aplikasi Android. Status toko disimpan ke server.';"
            + "note.style.cssText='font-size:12px;color:#526b67;line-height:1.45';wrap.appendChild(note);"
            + "var b=document.createElement('button');b.type='button';b.id='jajanin-native-store-toggle';"
            + "b.style.cssText='box-sizing:border-box;display:block;width:100%;min-height:48px;padding:12px 14px;border:0;border-radius:11px;background:#d8f5e9;color:#12443c;font-weight:800;font-size:15px;line-height:1.3;touch-action:manipulation';"
            + "b.onclick=function(){var open=b.getAttribute('data-next-open')==='true';"
            + "if(!confirm((open?'Buka':'Tutup')+' toko sekarang?'))return;"
            + "b.disabled=true;b.textContent='MENYIMPAN STATUS TOKO…';"
            + "try{var websiteSwitch=panel.querySelector('#jajanin-store-switches .jajanin-store-switch-btn.'+(open?'is-closed':'is-open'));"
            + "if(websiteSwitch){websiteSwitch.click();window.setTimeout(function(){b.disabled=false;update();},2200);return;}"
            + "bridge.setStoreOpenFromProfile(open);}catch(e){b.disabled=false;update();alert('Perintah status toko gagal dikirim.');return;}"
            + "window.setTimeout(function(){b.disabled=false;update();},1800);};"
            + "wrap.appendChild(b);"
            + "var switches=panel.querySelector('#jajanin-store-switches');"
            + "if(switches&&switches.parentNode===panel)panel.insertBefore(wrap,switches);else panel.appendChild(wrap);"
            + "}"
            + "function update(){try{var b=wrap.querySelector('#jajanin-native-store-toggle');if(!b)return;"
            + "var saved=bridge.getStoreOpenStatus();"
            + "var openButton=panel.querySelector('#jajanin-store-switches .jajanin-store-switch-btn.is-open');"
            + "var switchText=norm((panel.querySelector('#jajanin-store-switches')||{}).innerText||'');"
            + "var isOpen=saved==='true'?true:saved==='false'?false:(!!openButton||(/online/.test(switchText)&&!/offline/.test(switchText)));"
            + "b.setAttribute('data-next-open',String(!isOpen));"
            + "b.textContent=isOpen?'TUTUP TOKO':'BUKA TOKO';"
            + "b.style.background=isOpen?'#ffe18a':'#d8f5e9';"
            + "var note=wrap.querySelector('#jajanin-native-store-note');"
            + "if(note)note.textContent=isOpen?'Toko sedang buka. Tekan TUTUP TOKO untuk menghentikan pesanan baru.':'Toko sedang tutup. Tekan BUKA TOKO agar produk tersedia bagi pembeli.';"
            + "}catch(e){}}"
            + "update();"
            + "if(!window.__jajaninNativeStoreTogglePoll){window.__jajaninNativeStoreTogglePoll=window.setInterval(function(){"
            + "if(!document.documentElement.contains(panel)){window.clearInterval(window.__jajaninNativeStoreTogglePoll);window.__jajaninNativeStoreTogglePoll=0;return;}"
            + "update();},1000);}"
            + "// Avoid observing mutations made by update() itself; polling prevents a WebView mutation loop."

            + "return true;"
            + "}catch(e){return false;}}"
            + "if(!add()){var timer=window.setInterval(function(){attempts++;if(add()||attempts>=90)window.clearInterval(timer);},500);}"
            + "})();";
        view.evaluateJavascript(script, null);
    }

    private void startSupabaseSessionMonitor() {
        if (webView == null) return;
        // SPA login does not reload the page; watch localStorage for the new session.
        String script = "(function(){if(window.__jajaninSessionMonitor)return;"
                + "window.__jajaninSessionMonitor=true;var last=null;"
                + "function check(){try{var token='';for(var i=0;i<localStorage.length;i++){"
                + "var k=localStorage.key(i);if(k&&k.endsWith('-auth-token')){"
                + "var session=JSON.parse(localStorage.getItem(k)||'{}');"
                + "if(session&&session.access_token){token=session.access_token;break;}}}"
                + "if(token!==last){last=token;if(window.JAJANINfoodNative&&window.JAJANINfoodNative.onSupabaseSession)"
                + "window.JAJANINfoodNative.onSupabaseSession(token);}"
                + "}catch(e){}}check();window.setInterval(check,500);})()";
        webView.evaluateJavascript(script, null);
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
                Toast.makeText(this, "Notifikasi belum diizinkan. Anda masih dapat melanjutkan pengaturan panggilan dan layar mengambang.", Toast.LENGTH_LONG).show();
                promptCallPermissions();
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
                pendingNativeStoreOpenAfterPermission = null;
                pendingRefreshAfterOverlayPermission = false;
                Toast.makeText(this, "Izin layar mengambang belum aktif. Panel toko belum dapat ditampilkan.", Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, "Izin layar mengambang aktif.", Toast.LENGTH_SHORT).show();
                if (pendingNativeStoreOpenAfterPermission != null) {
                    boolean requestedOpen = pendingNativeStoreOpenAfterPermission;
                    pendingNativeStoreOpenAfterPermission = null;
                    startNativeStoreOpenRequest(requestedOpen);
                } else if (pendingRefreshAfterOverlayPermission) {
                    pendingRefreshAfterOverlayPermission = false;
                    syncFloatingMenuFromSavedStoreState();
                } else {
                    syncFloatingMenuFromSavedStoreState();
                }
            }
            showPermissionWizardSummary();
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