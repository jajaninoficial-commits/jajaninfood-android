package id.jajaninfood.app;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class IncomingOrderActivity extends Activity {
    private Ringtone ringtone;
    private Vibrator vibrator;
    private String orderId;
    private static final int TEAL = Color.rgb(0, 137, 128);
    private static final int YELLOW = Color.rgb(255, 205, 45);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                    | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON);
        orderId = getIntent().getStringExtra("order_id");
        String title = getIntent().getStringExtra("order_title");
        String body = getIntent().getStringExtra("order_body");
        if (title == null || title.isEmpty()) title = "PANGGILAN PESANAN BARU";
        if (body == null || body.isEmpty()) body = "Ada pesanan baru yang menunggu respons toko.";

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(28), dp(40), dp(28), dp(40));
        root.setBackgroundColor(Color.rgb(0, 91, 88));

        TextView brand = text("JAJANINfood", 25, Color.WHITE, true);
        brand.setGravity(Gravity.CENTER);
        root.addView(brand, matchWrap());

        TextView label = text("PANGGILAN PESANAN", 14, YELLOW, true);
        label.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(42);
        root.addView(label, lp);

        TextView heading = text(title, 23, Color.WHITE, true);
        heading.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hp = matchWrap();
        hp.topMargin = dp(18);
        root.addView(heading, hp);

        TextView detail = text(body, 16, Color.WHITE, false);
        detail.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dp = matchWrap();
        dp.topMargin = dp(18);
        root.addView(detail, dp);

        TextView hint = text("Segera periksa pesanan di aplikasi mitra.", 13,
                Color.rgb(207, 237, 231), false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tip = matchWrap();
        tip.topMargin = dp(24);
        root.addView(hint, tip);

        Button open = button("BUKA PESANAN", YELLOW, Color.rgb(28, 55, 53));
        LinearLayout.LayoutParams op = matchWrap();
        op.topMargin = dp(54);
        root.addView(open, op);
        open.setOnClickListener(v -> openOrder());

        Button later = button("NANTI", Color.TRANSPARENT, Color.WHITE);
        LinearLayout.LayoutParams lp2 = matchWrap();
        lp2.topMargin = dp(12);
        root.addView(later, lp2);
        later.setOnClickListener(v -> closeCall());

        setContentView(root);
        startAlert();
    }

    private void startAlert() {
        try {
            Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            ringtone = RingtoneManager.getRingtone(this, sound);
            if (ringtone != null) {
                if (Build.VERSION.SDK_INT >= 28) ringtone.setLooping(true);
                ringtone.play();
            }
        } catch (Exception ignored) {}
        try {
            vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator != null && vibrator.hasVibrator()) {
                long[] pattern = {0, 700, 350, 700, 800};
                if (Build.VERSION.SDK_INT >= 26)
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0));
                else vibrator.vibrate(pattern, 0);
            }
        } catch (Exception ignored) {}
    }

    private void stopAlert() {
        try { if (ringtone != null && ringtone.isPlaying()) ringtone.stop(); } catch (Exception ignored) {}
        try { if (vibrator != null) vibrator.cancel(); } catch (Exception ignored) {}
    }

    private void openOrder() {
        stopAlert();
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        if (orderId != null) i.putExtra("order_id", orderId);
        startActivity(i);
        finish();
    }

    private void closeCall() {
        stopAlert();
        int id = orderId == null ? 0 : orderId.hashCode();
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(id);
        finish();
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private Button button(String value, int background, int foreground) {
        Button b = new Button(this);
        b.setText(value);
        b.setTextSize(15);
        b.setTextColor(foreground);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(background);
        shape.setCornerRadius(dp(16));
        shape.setStroke(dp(1), background == Color.TRANSPARENT ? Color.WHITE : background);
        b.setBackground(shape);
        b.setPadding(dp(20), dp(10), dp(20), dp(10));
        return b;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override protected void onDestroy() { stopAlert(); super.onDestroy(); }
    @Override public void onBackPressed() { closeCall(); }
}
