package id.jajaninfood.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

public class OrderMessagingService extends FirebaseMessagingService {
    private static final String CALL_CHANNEL_ID = "jajaninfood_orders";
    private static final String UPDATE_CHANNEL_ID = "jajaninfood_order_updates";
    private static final String CHANNEL_NAME = "Panggilan Pesanan";
    private static final String SUPABASE_URL = "https://shnwuyyrfqgmlsrccoqx.supabase.co";
    private static final String SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InNobnd1eXlyZnFnbWxzcmNjb3F4Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTM3MjQxMTEsImV4cCI6MjEwOTMwMDExMX0.nF3_Na-dnM5_DwCTeC6IIyUL0dkKeysebPly8U5VcIE";

    public static void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) return;

            NotificationChannel callChannel = new NotificationChannel(
                    CALL_CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH);
            callChannel.setDescription("Panggilan pesanan baru untuk mitra dan driver JAJANINfood");
            callChannel.enableVibration(true);
            callChannel.setVibrationPattern(new long[]{0, 700, 350, 700});
            callChannel.enableLights(true);
            callChannel.setLightColor(Color.rgb(0, 137, 128));
            callChannel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            callChannel.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                    new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            manager.createNotificationChannel(callChannel);

            NotificationChannel updateChannel = new NotificationChannel(
                    UPDATE_CHANNEL_ID, "Pembaruan Pesanan", NotificationManager.IMPORTANCE_DEFAULT);
            updateChannel.setDescription("Informasi perubahan status pesanan JAJANINfood");
            updateChannel.enableVibration(true);
            updateChannel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
            updateChannel.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            manager.createNotificationChannel(updateChannel);
        }
    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        Map<String, String> data = remoteMessage.getData();
        String type = data.get("type");
        String orderId = data.get("order_id");
        if (orderId == null || orderId.trim().isEmpty()) return;

        String title = data.get("title");
        String body = data.get("body");
        if (title == null || title.trim().isEmpty()) title = "Pembaruan JAJANINfood";
        if (body == null || body.trim().isEmpty()) body = "Ada pembaruan pesanan.";

        createNotificationChannel(this);
        if ("new_order_call".equals(type) || "driver_assignment_call".equals(type)) {
            if (isDuplicateCall(orderId, type)) {
                Log.i("JAJANINfoodPush", "Duplicate call ignored for order " + orderId);
                return;
            }
            showIncomingCall(orderId, title, body, "driver_assignment_call".equals(type));
        } else if ("order_update".equals(type) || "delivery_update".equals(type)
                || "driver_accepted".equals(type)) {
            showOrderUpdate(orderId, title, body);
        } else {
            Log.w("JAJANINfoodPush", "Ignored unsupported notification type: " + type);
        }
    }

    private boolean isDuplicateCall(String orderId, String type) {
        android.content.SharedPreferences prefs = getSharedPreferences("jajaninfood_push_dedupe", MODE_PRIVATE);
        String key = "call_" + type + "_" + orderId;
        long now = System.currentTimeMillis();
        long previous = prefs.getLong(key, 0L);
        if (previous > 0L && now - previous >= 0L && now - previous < 45000L) return true;
        prefs.edit().putLong(key, now).apply();
        return false;
    }

    private void showIncomingCall(String orderId, String title, String body, boolean driverCall) {
        // Use one incoming-call surface: the full-screen call notification below.
        // Starting OrderOverlayService here created a second, competing call panel.

        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;

        Intent callIntent = new Intent(this, IncomingOrderActivity.class);
        callIntent.putExtra("order_id", orderId);
        callIntent.putExtra("order_title", title);
        callIntent.putExtra("order_body", body);
        callIntent.putExtra("driver_call", driverCall);
        callIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int requestCode = orderId.hashCode();
        PendingIntent fullScreen = PendingIntent.getActivity(this, requestCode, callIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CALL_CHANNEL_ID) : new Notification.Builder(this);
        Notification notification = builder
                .setSmallIcon(R.drawable.ic_stat_order)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setCategory(Notification.CATEGORY_CALL)
                .setPriority(Notification.PRIORITY_MAX)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(fullScreen)
                .setFullScreenIntent(fullScreen, true)
                .build();
        try {
            manager.notify(requestCode, notification);
        } catch (SecurityException e) {
            Log.e("JAJANINfoodPush", "Notification permission blocked the call notification", e);
        }
    }

    private void showOrderUpdate(String orderId, String title, String body) {
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;

        Intent openApp = new Intent(this, MainActivity.class);
        openApp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent content = PendingIntent.getActivity(this, orderId.hashCode() ^ title.hashCode(),
                openApp, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, UPDATE_CHANNEL_ID) : new Notification.Builder(this);
        Notification notification = builder
                .setSmallIcon(R.drawable.ic_stat_order)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setCategory(Notification.CATEGORY_STATUS)
                .setPriority(Notification.PRIORITY_DEFAULT)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setContentIntent(content)
                .build();
        try {
            manager.notify((orderId + title).hashCode(), notification);
        } catch (SecurityException e) {
            Log.e("JAJANINfoodPush", "Notification permission blocked the status update", e);
        }
    }

    @Override
    public void onNewToken(@NonNull String token) {
        String accessToken = getSharedPreferences("jajaninfood_auth", MODE_PRIVATE)
                .getString("access_token", "");
        if (accessToken.isEmpty()) {
            Log.i("JAJANINfoodPush", "New FCM token will register after the next authenticated app session");
            return;
        }
        new Thread(() -> registerRefreshedToken(token, accessToken)).start();
    }

    private void registerRefreshedToken(String token, String accessToken) {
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
            payload.put("token", token);
            payload.put("platform", "android");
            payload.put("app_version", "1.0.1");
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload.toString().getBytes(StandardCharsets.UTF_8));
            }
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                Log.w("JAJANINfoodPush", "Refreshed token registration returned HTTP " + status);
            } else {
                Log.i("JAJANINfoodPush", "Refreshed FCM token registered");
            }
        } catch (Exception e) {
            Log.w("JAJANINfoodPush", "Could not register refreshed FCM token", e);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
