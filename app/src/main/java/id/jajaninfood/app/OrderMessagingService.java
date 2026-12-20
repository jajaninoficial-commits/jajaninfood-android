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

public class OrderMessagingService extends FirebaseMessagingService {
    private static final String CALL_CHANNEL_ID = "jajaninfood_orders";
    private static final String UPDATE_CHANNEL_ID = "jajaninfood_order_updates";
    private static final String CHANNEL_NAME = "Panggilan Pesanan";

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
            showIncomingCall(orderId, title, body);
        } else if ("order_update".equals(type) || "delivery_update".equals(type)
                || "driver_accepted".equals(type)) {
            showOrderUpdate(orderId, title, body);
        } else {
            Log.w("JAJANINfoodPush", "Ignored unsupported notification type: " + type);
        }
    }

    private void showIncomingCall(String orderId, String title, String body) {
        Intent overlayService = new Intent(this, OrderOverlayService.class);
        overlayService.putExtra("order_id", orderId);
        overlayService.putExtra("order_title", title);
        overlayService.putExtra("order_body", body);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(overlayService);
            else startService(overlayService);
        } catch (RuntimeException e) {
            Log.e("JAJANINfoodPush", "Could not start foreground overlay service", e);
            OrderOverlay.show(this, orderId, title, body);
        }

        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;

        Intent callIntent = new Intent(this, IncomingOrderActivity.class);
        callIntent.putExtra("order_id", orderId);
        callIntent.putExtra("order_title", title);
        callIntent.putExtra("order_body", body);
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
                .setVibrate(new long[]{0, 700, 350, 700})
                .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))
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
        // MainActivity refreshes the authenticated token registration when the app resumes.
    }
}
