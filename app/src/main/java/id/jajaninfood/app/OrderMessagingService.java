package id.jajaninfood.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;

import androidx.annotation.NonNull;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

public class OrderMessagingService extends FirebaseMessagingService {
    private static final String CHANNEL_ID = "jajaninfood_orders";
    private static final String CHANNEL_NAME = "Panggilan Pesanan";

    public static void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager =
                    (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) return;

            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Pemberitahuan pesanan baru untuk mitra JAJANINfood");
            channel.enableVibration(true);
            channel.setVibrationPattern(new long[] {0, 700, 350, 700});
            channel.setLightColor(Color.rgb(0, 137, 128));
            channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            manager.createNotificationChannel(channel);
        }
    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        Map<String, String> data = remoteMessage.getData();
        String title = data.get("title");
        String body = data.get("body");
        if (title == null || title.trim().isEmpty()) title = "Pesanan baru";
        if (body == null || body.trim().isEmpty()) body = "Ada pesanan baru yang perlu diperiksa.";

        createNotificationChannel(this);
        NotificationManager manager =
                (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;

        Intent openApp = new Intent(this, MainActivity.class);
        openApp.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        String orderId = data.get("order_id");
        if (orderId != null) openApp.putExtra("order_id", orderId);

        int requestCode = orderId == null ? (int) System.currentTimeMillis() : orderId.hashCode();
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, requestCode, openApp,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        Notification notification = builder
                .setSmallIcon(R.drawable.ic_stat_order)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setCategory(Notification.CATEGORY_CALL)
                .setPriority(Notification.PRIORITY_MAX)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setDefaults(Notification.DEFAULT_ALL)
                .setVibrate(new long[] {0, 700, 350, 700})
                .build();

        int notificationId = orderId == null ? requestCode : orderId.hashCode();
        manager.notify(notificationId, notification);
    }

    @Override
    public void onNewToken(@NonNull String token) {
        // Token registration to the JAJANINfood backend will be added with the
        // authenticated seller-session integration; never log or expose this token.
    }
}
