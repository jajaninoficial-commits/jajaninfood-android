package id.jajaninfood.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.util.DisplayMetrics;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Persistent native JAJANINfood quick-menu bubble.
 * It is independent from the WebView, so it can remain visible above other apps.
 */
public class FloatingMenuService extends Service {
    private static final String TAG = "JAJANINfoodMenu";
    private static final String CHANNEL_ID = "jajaninfood_floating_menu";
    private static final int NOTIFICATION_ID = 7302;

    private WindowManager windowManager;
    private View menuRoot;
    private WindowManager.LayoutParams windowParams;
    private LinearLayout expandedMenu;
    private static final String PREFS = "jajaninfood_floating_menu";
    private static final String KEY_X = "bubble_x";
    private static final String KEY_Y = "bubble_y";

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        Intent openApp = new Intent(this, MainActivity.class);
        openApp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(this, 7302, openApp,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID) : new Notification.Builder(this);
        Notification notification = builder
                .setSmallIcon(R.drawable.ic_stat_order)
                .setContentTitle("JAJANINfood • Menu mengambang aktif")
                .setContentText("Ketuk ikon J untuk membuka menu cepat di atas aplikasi lain.")
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .build();
        try {
            startForeground(NOTIFICATION_ID, notification);
            showBubble();
        } catch (RuntimeException e) {
            Log.e(TAG, "Unable to start floating menu", e);
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID, "Menu mengambang JAJANINfood", NotificationManager.IMPORTANCE_LOW);
                channel.setDescription("Menjaga tombol menu cepat JAJANINfood tampil di atas aplikasi lain.");
                manager.createNotificationChannel(channel);
            }
        }
    }

    private void showBubble() {
        if (menuRoot != null) return;
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (windowManager == null) return;

        FrameLayout root = new FrameLayout(this);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);

        ImageView bubble = new ImageView(this);
        // Use the app launcher asset, which carries the official JAJANINfood logo.
        bubble.setImageResource(R.mipmap.ic_launcher);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.WHITE);
        circle.setStroke(dp(3), Color.rgb(255, 196, 0));
        bubble.setBackground(circle);
        bubble.setPadding(dp(8), dp(8), dp(8), dp(8));
        bubble.setElevation(dp(8));
        bubble.setContentDescription("Menu mengambang JAJANINfood");
        column.addView(bubble, new LinearLayout.LayoutParams(dp(58), dp(58)));

        expandedMenu = new LinearLayout(this);
        expandedMenu.setOrientation(LinearLayout.VERTICAL);
        expandedMenu.setPadding(dp(10), dp(10), dp(10), dp(10));
        GradientDrawable menuBg = new GradientDrawable();
        menuBg.setColor(Color.rgb(0, 137, 128));
        menuBg.setCornerRadius(dp(16));
        menuBg.setStroke(dp(2), Color.rgb(255, 196, 0));
        expandedMenu.setBackground(menuBg);
        expandedMenu.setElevation(dp(10));
        LinearLayout.LayoutParams menuParams = new LinearLayout.LayoutParams(dp(190), -2);
        menuParams.topMargin = dp(8);

        TextView title = new TextView(this);
        title.setText("JAJANINfood");
        title.setTextColor(Color.WHITE);
        title.setTextSize(15);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        expandedMenu.addView(title);

        Button open = makeButton("BUKA APLIKASI", Color.rgb(255, 205, 45), Color.rgb(25, 55, 52));
        expandedMenu.addView(open);
        Button hide = makeButton("SEMBUNYIKAN", Color.rgb(0, 105, 98), Color.WHITE);
        expandedMenu.addView(hide);
        expandedMenu.setVisibility(View.GONE);
        column.addView(expandedMenu, menuParams);
        root.addView(column);

        int type = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        windowParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        windowParams.gravity = Gravity.TOP | Gravity.END;
        android.content.SharedPreferences positionPrefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        windowParams.x = positionPrefs.getInt(KEY_X, dp(12));
        windowParams.y = positionPrefs.getInt(KEY_Y, dp(220));
        clampPosition();

        bubble.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY;
            private float downX, downY;
            private boolean dragged;

            @Override
            public boolean onTouch(View view, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = windowParams.x;
                        startY = windowParams.y;
                        downX = event.getRawX();
                        downY = event.getRawY();
                        dragged = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (event.getRawX() - downX);
                        int dy = (int) (event.getRawY() - downY);
                        if (Math.abs(dx) > dp(5) || Math.abs(dy) > dp(5)) dragged = true;
                        if (dragged) {
                            windowParams.x = Math.max(0, startX - dx);
                            windowParams.y = Math.max(0, startY + dy);
                            clampPosition();
                            try { windowManager.updateViewLayout(menuRoot, windowParams); }
                            catch (RuntimeException e) { Log.w(TAG, "Bubble position update failed", e); }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!dragged) {
                            expandedMenu.setVisibility(expandedMenu.getVisibility() == View.VISIBLE
                                    ? View.GONE : View.VISIBLE);
                        } else {
                            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                                    .putInt(KEY_X, windowParams.x)
                                    .putInt(KEY_Y, windowParams.y).apply();
                        }
                        return true;
                    default:
                        return true;
                }
            }
        });

        open.setOnClickListener(v -> {
            Intent launch = new Intent(this, MainActivity.class);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            try { startActivity(launch); }
            catch (RuntimeException e) { Log.e(TAG, "Unable to open JAJANINfood", e); }
            expandedMenu.setVisibility(View.GONE);
        });
        hide.setOnClickListener(v -> stopSelf());

        menuRoot = root;
        try {
            windowManager.addView(menuRoot, windowParams);
            Log.i(TAG, "Native floating menu displayed");
        } catch (RuntimeException e) {
            menuRoot = null;
            Log.e(TAG, "Unable to attach floating menu window", e);
        }
    }

    private void clampPosition() {
        DisplayMetrics metrics = new DisplayMetrics();
        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Rect bounds = windowManager.getCurrentWindowMetrics().getBounds();
            metrics.widthPixels = bounds.width();
            metrics.heightPixels = bounds.height();
        } else {
            windowManager.getDefaultDisplay().getMetrics(metrics);
        }
        windowParams.x = Math.max(0, Math.min(windowParams.x, metrics.widthPixels - dp(58)));
        windowParams.y = Math.max(0, Math.min(windowParams.y, metrics.heightPixels - dp(58)));
    }

    private Button makeButton(String label, int background, int foreground) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(12);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(foreground);
        button.setAllCaps(false);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(background);
        shape.setCornerRadius(dp(10));
        button.setBackground(shape);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(44));
        params.topMargin = dp(6);
        button.setLayoutParams(params);
        return button;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void removeBubble() {
        if (windowManager != null && menuRoot != null) {
            try { windowManager.removeView(menuRoot); }
            catch (RuntimeException e) { Log.w(TAG, "Unable to remove floating menu", e); }
        }
        menuRoot = null;
        expandedMenu = null;
    }

    @Override
    public void onDestroy() {
        removeBubble();
        stopForeground(true);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
