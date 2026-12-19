package id.jajaninfood.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

public class OrderOverlayService extends Service {
    private static final String TAG = "JAJANINfoodOverlay";
    private static final String CHANNEL_ID = "jajaninfood_overlay_service";
    private static final int NOTIFICATION_ID = 7301;
    private static final long MAX_DISPLAY_MS = 60000L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable stopTask = this::stopSelf;

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        String orderId = intent.getStringExtra("order_id");
        if (orderId == null || orderId.isEmpty()) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        String title = intent.getStringExtra("order_title");
        String body = intent.getStringExtra("order_body");
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID) : new Notification.Builder(this);
        Notification notification = builder
                .setSmallIcon(R.drawable.ic_stat_order)
                .setContentTitle("JAJANINfood • Pesanan masuk")
                .setContentText("Panel pesanan sedang aktif")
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
        handler.removeCallbacks(stopTask);
        handler.postDelayed(stopTask, MAX_DISPLAY_MS);
        return START_NOT_STICKY;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID, "Layanan panel pesanan", NotificationManager.IMPORTANCE_LOW);
                channel.setDescription("Menjaga panel pesanan JAJANINfood tetap tampil sementara");
                manager.createNotificationChannel(channel);
            }
        }
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        OrderOverlay.hide(this);
        stopForeground(true);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
