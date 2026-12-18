package id.jajaninfood.app;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class OrderOverlay {
    private static ViewHolder current;
    private OrderOverlay() {}

    public static void show(Context context, String orderId, String title, String body) {
        if (!Settings.canDrawOverlays(context)) return;
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) return;
        hide(context);
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.rgb(0, 112, 105));
        bg.setCornerRadius(dp(context, 18));
        bg.setStroke(dp(context, 2), Color.rgb(255, 205, 45));
        panel.setBackground(bg);

        TextView heading = new TextView(context);
        heading.setText("JAJANINfood • PESANAN BARU");
        heading.setTextColor(Color.rgb(255, 218, 82));
        heading.setTextSize(14);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        panel.addView(heading);

        TextView detail = new TextView(context);
        detail.setText((title == null ? "Panggilan pesanan baru" : title) + "\n" +
                (body == null ? "Segera periksa pesanan." : body));
        detail.setTextColor(Color.WHITE);
        detail.setTextSize(13);
        detail.setPadding(0, dp(context, 7), 0, dp(context, 10));
        panel.addView(detail);

        LinearLayout actions = new LinearLayout(context);
        actions.setGravity(Gravity.END);
        Button open = new Button(context);
        open.setText("BUKA");
        open.setTextColor(Color.rgb(25, 55, 52));
        open.setBackgroundColor(Color.rgb(255, 205, 45));
        actions.addView(open);
        Button close = new Button(context);
        close.setText("TUTUP");
        close.setTextColor(Color.WHITE);
        close.setBackgroundColor(Color.TRANSPARENT);
        actions.addView(close);
        panel.addView(actions);

        int type = android.os.Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                android.graphics.PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        params.y = dp(context, 36);
        ViewHolder holder = new ViewHolder(wm, panel);
        current = holder;
        try { wm.addView(panel, params); } catch (Exception e) { current = null; return; }

        open.setOnClickListener(v -> {
            Intent i = new Intent(context, IncomingOrderActivity.class);
            i.putExtra("order_id", orderId);
            i.putExtra("order_title", title);
            i.putExtra("order_body", body);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            context.startActivity(i);
            hide(context);
        });
        close.setOnClickListener(v -> hide(context));
        holder.handler.postDelayed(() -> hide(context), 60000);
    }

    public static void hide(Context context) {
        ViewHolder holder = current;
        current = null;
        if (holder == null) return;
        holder.handler.removeCallbacksAndMessages(null);
        try { holder.manager.removeView(holder.view); } catch (Exception ignored) {}
    }

    private static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    private static final class ViewHolder {
        final WindowManager manager;
        final android.view.View view;
        final Handler handler = new Handler(Looper.getMainLooper());
        ViewHolder(WindowManager manager, android.view.View view) { this.manager = manager; this.view = view; }
    }
}
