package id.jajaninfood.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

public class OrderOverlayService extends Service {
    private static final String TAG = "JAJANINfoodOverlay";
    private static final String CHANNEL_ID = "jajaninfood_overlay_service";
    private static final int NOTIFICATION_ID = 7301;
    private static final String PREFS = "jajaninfood_order_overlay";
    private static final String KEY_ID = "order_id";
    private static final String KEY_TITLE = "order_title";
    private static final String KEY_BODY = "order_body";

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        String orderId = intent == null ? prefs.getString(KEY_ID, null) : intent.getStringExtra(KEY_ID);
        String title = intent == null ? prefs.getString(KEY_TITLE, null) : intent.getStringExtra(KEY_TITLE);
        String body = intent == null ? prefs.getString(KEY_BODY, null) : intent.getStringExtra(KEY_BODY);

        if (orderId == null || orderId.isEmpty()) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        prefs.edit().putString(KEY_ID, orderId).putString(KEY_TITLE, title).putString(KEY_BODY, body).apply();

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID) : new Notification.Builder(this);
        Notification notification = builder
                .setSmallIcon(R.drawable.ic_stat_order)
                .setContentTitle("JAJANINfood • Pesanan masuk")
                .setContentText("Panel pesanan aktif — tekan TUTUP untuk menutup")
                .setCategory(Notification.CATEGORY_SERVICE)
                .setOngoing(true)
                .build();
        try {
            startForeground(NOTIFICATION_ID, notification);
        } catch (RuntimeException e) {
            Log.e(TAG, "Unable to start foreground overlay service", e);
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        OrderOverlay.show(this, orderId, title, body);
        return START_STICKY;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID, "Layanan panel pesanan", NotificationManager.IMPORTANCE_LOW);
                channel.setDescription("Menjaga panel pesanan JAJANINfood tetap tampil sampai mitra menutupnya");
                manager.createNotificationChannel(channel);
            }
        }
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // Keep the latest order so START_STICKY can restore the overlay if the
        // device vendor removes the app task while the foreground service is active.
        Log.w(TAG, "App task removed; keeping pending order for service recovery");
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        // Do not erase the pending order here. Android/MIUI may destroy and
        // recreate a sticky service; onStartCommand(null) must be able to restore it.
        Log.w(TAG, "Overlay service destroyed; pending order data retained for recovery");
        OrderOverlay.hide(this);
        stopForeground(true);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
