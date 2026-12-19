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
    private static final String CHANNEL_ID = "jajaninfood_orders";
    private static final String CHANNEL_NAME = "Panggilan Pesanan";

    public static void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) return;
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Panggilan pesanan baru untuk mitra JAJANINfood");
            channel.enableVibration(true);
            channel.setVibrationPattern(new long[]{0, 700, 350, 700});
            channel.enableLights(true);
            channel.setLightColor(Color.rgb(0, 137, 128));
            channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            channel.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                    new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            manager.createNotificationChannel(channel);
        }
    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        Map<String, String> data = remoteMessage.getData();
        String orderId = data.get("order_id");
        if (!"new_order_call".equals(data.get("type")) || orderId == null || orderId.isEmpty()) return;
        String title = data.get("title");
        String body = data.get("body");
        if (title == null || title.trim().isEmpty()) title = "Panggilan pesanan baru";
        if (body == null || body.trim().isEmpty()) body = "Ada pesanan baru yang perlu diperiksa.";

        createNotificationChannel(this);
        // Start a foreground service so MIUI is less likely to kill the process after the app is backgrounded.
        Intent overlayService = new Intent(this, OrderOverlayService.class);
        overlayService.putExtra("order_id", orderId);
        overlayService.putExtra("order_title", title);
        overlayService.putExtra("order_body", body);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(overlayService);
            } else {
                startService(overlayService);
            }
        } catch (RuntimeException e) {
            Log.e("JAJANINfoodPush", "Could not start foreground overlay service", e);
            // Still attempt a direct overlay if the OS refuses the service start.
            OrderOverlay.show(this, orderId, title, body);
        }
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            Log.e("JAJANINfoodPush", "NotificationManager unavailable; overlay was still requested");
            return;
        }

        Intent callIntent = new Intent(this, IncomingOrderActivity.class);
        callIntent.putExtra("order_id", orderId);
        callIntent.putExtra("order_title", title);
        callIntent.putExtra("order_body", body);
        callIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int requestCode = orderId.hashCode();
        PendingIntent fullScreen = PendingIntent.getActivity(this, requestCode, callIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent openApp = new Intent(this, MainActivity.class);
        openApp.putExtra("order_id", orderId);
        openApp.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent content = PendingIntent.getActivity(this, requestCode + 1, openApp,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID) : new Notification.Builder(this);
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
                .setContentIntent(content)
                .setFullScreenIntent(fullScreen, true)
                .setVibrate(new long[]{0, 700, 350, 700})
                .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))
                .build();
        try {
            manager.notify(requestCode, notification);
        } catch (SecurityException e) {
            Log.e("JAJANINfoodPush", "Notification permission blocked the notification; overlay was already requested", e);
        }
    }

    @Override
    public void onNewToken(@NonNull String token) {
        // MainActivity refreshes the authenticated token registration when the app resumes.
    }
}
