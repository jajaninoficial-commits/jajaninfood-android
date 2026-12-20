package id.jajaninfood.app;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.TextView;

public final class OrderOverlay {
    private static final String TAG = "JAJANINfoodOverlay";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static ViewHolder current;

    private OrderOverlay() {}

    public static void show(Context context, String orderId, String title, String body) {
        final Context app = context.getApplicationContext();
        MAIN.post(() -> showOnMain(app, orderId, title, body));
    }

    private static void showOnMain(Context context, String orderId, String title, String body) {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(context)) {
            Log.w(TAG, "Overlay permission is not granted");
            return;
        }
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) {
            Log.e(TAG, "WindowManager unavailable");
            return;
        }
        hideOnMain();
        try {
            LinearLayout panel = new LinearLayout(context);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.rgb(0, 137, 132));
            bg.setCornerRadius(dp(context, 18));
            bg.setStroke(dp(context, 2), Color.rgb(255, 205, 45));
            panel.setBackground(bg);

            LinearLayout brandRow = new LinearLayout(context);
            brandRow.setGravity(Gravity.CENTER_VERTICAL);
            brandRow.setOrientation(LinearLayout.HORIZONTAL);
            ImageView brandLogo = new ImageView(context);
            brandLogo.setImageResource(R.mipmap.ic_launcher);
            brandLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            brandRow.addView(brandLogo, new LinearLayout.LayoutParams(dp(context, 34), dp(context, 34)));
            TextView heading = new TextView(context);
            heading.setText("JAJANINfood  •  PANGGILAN PESANAN BARU");
            heading.setTextColor(Color.rgb(255, 218, 82));
            heading.setTextSize(15);
            heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            headingParams.leftMargin = dp(context, 8);
            brandRow.addView(heading, headingParams);
            panel.addView(brandRow);

            TextView detail = new TextView(context);
            detail.setText((title == null ? "Pesanan baru masuk!" : title) + "\n" +
                    (body == null ? "Segera periksa pesanan." : body));
            detail.setTextColor(Color.WHITE);
            detail.setTextSize(14);
            detail.setPadding(0, dp(context, 7), 0, dp(context, 10));
            panel.addView(detail);

            LinearLayout actions = new LinearLayout(context);
            actions.setGravity(Gravity.END);
            Button open = new Button(context);
            open.setText("TERIMA / BUKA");
            open.setTextColor(Color.rgb(25, 55, 52));
            open.setBackgroundColor(Color.rgb(255, 205, 45));
            open.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            actions.addView(open);
            Button close = new Button(context);
            close.setText("TOLAK / TUTUP");
            close.setTextColor(Color.WHITE);
            close.setBackgroundColor(Color.rgb(224, 53, 65));
            close.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            actions.addView(close);
            panel.addView(actions);

            int type = Build.VERSION.SDK_INT >= 26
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
            wm.addView(panel, params);
            current = holder;

            open.setOnClickListener(v -> {
                Intent i = new Intent(context, IncomingOrderActivity.class);
                i.putExtra("order_id", orderId);
                i.putExtra("order_title", title);
                i.putExtra("order_body", body);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                try {
                    context.startActivity(i);
                } catch (Exception e) {
                    Log.e(TAG, "Could not open incoming order activity", e);
                }
                context.stopService(new Intent(context, OrderOverlayService.class));
                hideOnMain();
            });
            close.setOnClickListener(v -> {
                context.stopService(new Intent(context, OrderOverlayService.class));
                hideOnMain();
            });
            Log.i(TAG, "Floating order panel displayed");
        } catch (Exception e) {
            current = null;
            Log.e(TAG, "Could not display floating order panel", e);
        }
    }

    public static void hide(Context context) {
        MAIN.post(OrderOverlay::hideOnMain);
    }

    private static void hideOnMain() {
        ViewHolder holder = current;
        current = null;
        if (holder == null) return;
        try {
            holder.manager.removeView(holder.view);
        } catch (Exception e) {
            Log.w(TAG, "Could not remove floating order panel", e);
        }
    }

    private static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    private static final class ViewHolder {
        final WindowManager manager;
        final android.view.View view;
        ViewHolder(WindowManager manager, android.view.View view) {
            this.manager = manager;
            this.view = view;
        }
    }
}
