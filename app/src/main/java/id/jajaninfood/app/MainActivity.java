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
    private boolean jajaninPageReady = false;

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
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                jajaninPageReady = false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (isJajaninOrigin(Uri.parse(url))) {
                    jajaninPageReady = true;
                    // Hide only the legacy floating merchant logo/menu from the website.
                    // Keep the bottom navigation, checkout controls, and order-call UI intact.
                    String hideLegacyFloatingLogo = "(function(){"
                            + "var id='jajanin-disable-floating-logo';"
                            + "if(!document.getElementById(id)){"
                            + "var s=document.createElement('style');s.id=id;"
                            + "s.textContent='#jajanin-floating-store-panel,#jajanin-floating-merchant-menu{display:none!important;visibility:hidden!important;pointer-events:none!important}#jajanin-j-splash-overlay{display:none!important;visibility:hidden!important;opacity:0!important;pointer-events:none!important}#buyer-profile-editor .buyer-profile-accordion-trigger{pointer-events:auto!important;touch-action:manipulation!important;position:relative!important;z-index:2!important}';"
                            + "(document.head||document.documentElement).appendChild(s);"
                            + "}"
                             + "})()";
                    view.evaluateJavascript(hideLegacyFloatingLogo, null);
                    view.evaluateJavascript("(function(){function removeSplash(){var x=document.getElementById('jajanin-j-splash-overlay');if(x){x.style.setProperty('display','none','important');x.style.setProperty('pointer-events','none','important');x.remove();}}removeSplash();document.addEventListener('click',function(e){var b=e.target.closest('.buyer-profile-accordion-trigger');if(!b)return;var id=b.getAttribute('aria-controls');var p=id&&document.getElementById(id);if(!p)return;e.preventDefault();e.stopPropagation();var open=p.hidden;p.hidden=!open;b.setAttribute('aria-expanded',String(open));var c=b.closest('.buyer-profile-section-card');if(c)c.classList.toggle('is-open',open);},true);})()", null);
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
        if (webView == null || pendingOrderId == null || !jajaninPageReady) return;
        final String orderId = pendingOrderId;
        pendingOrderId = null;
        String safeId = JSONObject.quote(orderId);
        webView.evaluateJavascript("(function(){window.dispatchEvent(new CustomEvent('jajaninfood:incoming-order',{detail:{order_id:" + safeId + "}}));})()", null);
    }

    private void promptNotificationPermission() {
        if (permissionWizardStartedThisSession || isFinishing()) return;
        boolean notificationsAllowed = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        NotificationManager notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        boolean fullScreenAllowed = Build.VERSION.SDK_INT < 34
                || (notificationManager != null && notificationManager.canUseFullScreenIntent());
        boolean overlayAllowed = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
        if (notificationsAllowed && fullScreenAllowed && overlayAllowed) return;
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
            if (accessToken == null || accessToken.trim().isEmpty()) return;
            getSharedPreferences("jajaninfood_auth", MODE_PRIVATE).edit()
                    .putString("access_token", accessToken).apply();
            FirebaseMessaging.getInstance().getToken().addOnSuccessListener(fcmToken ->
                    new Thread(() -> sendPushTokenRegistration(fcmToken, accessToken)).start());
            runOnUiThread(() -> syncMerchantFloatingMenuFromSession(accessToken));
        }

        @JavascriptInterface
        public void onSupabaseLogout() {
            String previousSession = getSharedPreferences("jajaninfood_auth", MODE_PRIVATE)
                    .getString("access_token", "");
            if (!previousSession.isEmpty()) {
                FirebaseMessaging.getInstance().getToken().addOnSuccessListener(fcmToken ->
                        new Thread(() -> unregisterPushToken(fcmToken, previousSession)).start());
            }
            getSharedPreferences("jajaninfood_auth", MODE_PRIVATE).edit()
                    .remove("access_token").apply();
            runOnUiThread(MainActivity.this::stopFloatingMenu);
        }

        @JavascriptInterface
        public void setStoreOpenFromProfile(boolean open) {
            runOnUiThread(() -> {
                Intent service = new Intent(MainActivity.this, FloatingMenuService.class);
                service.setAction(FloatingMenuService.ACTION_SET_STORE_OPEN);
                service.putExtra("is_open", open);
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service);
                    else startService(service);
                    // Re-read the authoritative store state and refresh buyer catalog
                    // after the native service has had time to commit the RPC.
                    if (webView != null) {
                        // End the temporary loading state and show the requested action.
                        // The following page refresh reconciles this with the server status.
                        String desired = open ? "true" : "false";
                        webView.postDelayed(() -> {
                            webView.evaluateJavascript("(function(){var b=document.getElementById('jajanin-native-store-toggle');if(!b)return;b.setAttribute('data-native-open'," + desired + ");b.removeAttribute('data-pending');b.disabled=false;b.textContent=" + JSONObject.quote(open ? "TUTUP TOKO" : "BUKA TOKO") + ";b.setAttribute('data-next-open'," + (!open) + ");})()", null);
                            refreshStoreUiAfterNativeToggle(0);
                        }, 2200);
                    }
                    Toast.makeText(MainActivity.this, open ? "Memproses buka toko..." : "Memproses tutup toko...", Toast.LENGTH_SHORT).show();
                } catch (RuntimeException e) {
                    Toast.makeText(MainActivity.this, "Panel mitra belum aktif. Aktifkan izin layar mengambang.", Toast.LENGTH_LONG).show();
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


    private void refreshStoreUiAfterNativeToggle(int attempt) {
        if (webView == null || !jajaninPageReady || attempt >= 5) return;
        String refresh = "(async function(){try{"
                + "if(typeof window.jajaninRefreshStoreStatus==='function'){await window.jajaninRefreshStoreStatus();}"
                + "else {if(typeof window.jajaninLoadOwnStore==='function')await window.jajaninLoadOwnStore();"
                + "if(typeof window.jajaninLoadPublicCatalog==='function')await window.jajaninLoadPublicCatalog();}"
                + "if(typeof window.__jajaninNativeStoreControlsRefresh==='function')window.__jajaninNativeStoreControlsRefresh();"
                + "}catch(e){console.warn('Refresh status toko Android:',e);}})()";
        webView.evaluateJavascript(refresh, null);
        if (attempt < 4) webView.postDelayed(() -> refreshStoreUiAfterNativeToggle(attempt + 1), 2400);
    }

    private void injectNativeStoreControls(WebView view) {
        // Android-only control injection. The website itself is not modified.
        // Locate the existing Status Toko card by its visible explanatory sentence,
        // then add the native toggle inside that card without changing its layout.
        String script = "(function(){"
            + "if(window.__jajaninNativeStoreControlsInstalled)return;"
            + "window.__jajaninNativeStoreControlsInstalled=true;"
            + "function norm(s){return (s||'').replace(/\\s+/g,' ').trim().toLowerCase();}"
            + "function findCard(){"
            + "var phrase='status toko ditampilkan otomatis dari sistem jajaninfood';"
            + "var nodes=[].slice.call(document.querySelectorAll('div,section,article'));"
            + "var found=nodes.filter(function(n){var t=norm(n.innerText||n.textContent);return t.indexOf(phrase)>=0&&/(online|offline)/.test(t)&&t.length<2600;});"
            + "found.sort(function(a,b){return (a.innerText||a.textContent).length-(b.innerText||b.textContent).length;});"
            + "if(found.length)return found[0];"
            + "var h=[].slice.call(document.querySelectorAll('h1,h2,h3,h4,[role=heading]')).find(function(n){return /status toko/i.test(n.innerText||n.textContent||'');});"
            + "for(var p=h,k=0;p&&k<10;p=p.parentElement,k++){var t=norm(p.innerText||p.textContent);if(/(online|offline|toko buka|toko tutup)/.test(t)&&t.length<3200)return p;}"
            + "return null;}"
            + "function refresh(){var card=findCard();if(!card)return false;"
            + "var wrap=card.querySelector('#jajanin-native-store-controls');"
            + "if(!wrap){wrap=document.createElement('div');wrap.id='jajanin-native-store-controls';"
            + "wrap.style.cssText='display:flex;flex-direction:column;gap:8px;margin:12px 0 4px;padding:10px;border:1px solid #9adbd2;border-radius:12px;background:#f0fffb';"
            + "var label=document.createElement('div');label.textContent='KONTROL BUKA / TUTUP TOKO';label.style.cssText='font-weight:700;font-size:13px;color:#087c74';wrap.appendChild(label);"
            + "var note=document.createElement('div');note.textContent='Kontrol toko khusus aplikasi Android.';note.style.cssText='font-size:12px;color:#58716d';wrap.appendChild(note);"
            + "var b=document.createElement('button');b.type='button';b.id='jajanin-native-store-toggle';b.style.cssText='width:100%;border:0;border-radius:10px;padding:13px 10px;background:#ffd12e;color:#173b36;font-weight:800;font-size:14px';wrap.appendChild(b);"
            + "b.addEventListener('click',function(){var next=b.getAttribute('data-next-open')==='true';if(!confirm((next?'Buka':'Tutup')+' toko sekarang?'))return;"
            + "b.disabled=true;b.textContent='MENYIMPAN...';b.setAttribute('data-pending',String(next));"
            + "try{window.JAJANINfoodNative.setStoreOpenFromProfile(next);}catch(e){b.disabled=false;updateButton(card,b);}});"
            + "card.appendChild(wrap);}"
            + "var button=wrap.querySelector('#jajanin-native-store-toggle');if(!button)return false;"
            + "updateButton(card,button);return true;}"
            + "function updateButton(card,b){var t=norm(card.innerText||card.textContent);"
            + "var isOpen=/online/.test(t)&&!/offline/.test(t);var nativeOpen=b.getAttribute('data-native-open');"
            + "if(nativeOpen!==null){if(String(isOpen)===nativeOpen)b.removeAttribute('data-native-open');else isOpen=nativeOpen==='true';}"
            + "var pending=b.getAttribute('data-pending');"
            + "if(pending!==null&&String(isOpen)===pending)b.removeAttribute('data-pending');"
            + "var waiting=b.hasAttribute('data-pending');b.disabled=waiting;"
            + "b.textContent=waiting?'MENYIMPAN...':(isOpen?'TUTUP TOKO':'BUKA TOKO');"
            + "b.setAttribute('data-next-open',String(!isOpen));"
            + "b.style.background=isOpen?'#ffd12e':'#d8f5e9';}"
            + "window.__jajaninNativeStoreControlsRefresh=refresh;"
            + "refresh();window.setInterval(refresh,2000);"
            + "})();";
        view.evaluateJavascript(script, null);
    }

    private void startSupabaseSessionMonitor() {
        if (webView == null) return;
        // SPA login does not reload the page; watch localStorage for the new session.
        String script = "(function(){if(window.__jajaninSessionMonitor)return;"
                + "window.__jajaninSessionMonitor=true;var last='';var initialized=false;"
                + "function check(){try{var token='';for(var i=0;i<localStorage.length;i++){"
                + "var k=localStorage.key(i);if(k&&k.endsWith('-auth-token')){"
                + "var s=JSON.parse(localStorage.getItem(k)||'{}');"
                + "if(s&&s.access_token){token=s.access_token;break;}}}"
                + "if(token&&token!==last){last=token;"
                + "if(window.JAJANINfoodNative&&window.JAJANINfoodNative.onSupabaseSession)"
                + "window.JAJANINfoodNative.onSupabaseSession(token);}"
                + "else if(!token&&(!initialized||last)){last='';"
                + "if(window.JAJANINfoodNative&&window.JAJANINfoodNative.onSupabaseLogout)"
                + "window.JAJANINfoodNative.onSupabaseLogout();}"
                + "initialized=true;}"
                + "catch(e){}}check();window.setInterval(check,1200);})()";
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

    private void unregisterPushToken(String fcmToken, String accessToken) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(SUPABASE_URL + "/rest/v1/rpc/unregister_device_push_token");
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(12000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("apikey", SUPABASE_ANON_KEY);
            connection.setRequestProperty("Authorization", "Bearer " + accessToken);
            JSONObject payload = new JSONObject();
            payload.put("p_token", fcmToken);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload.toString().getBytes(StandardCharsets.UTF_8));
            }
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                android.util.Log.w("JAJANINfoodPush", "Token unregistration returned HTTP " + status);
            }
        } catch (Exception e) {
            android.util.Log.w("JAJANINfoodPush", "Could not unregister device token after logout", e);
        } finally {
            if (connection != null) connection.disconnect();
        }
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
                Toast.makeText(this, "Layar mengambang belum diizinkan. Notifikasi panggilan tetap tersedia.", Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, "Layar mengambang JAJANINfood aktif.", Toast.LENGTH_SHORT).show();
                syncFloatingMenuFromSavedStoreState();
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