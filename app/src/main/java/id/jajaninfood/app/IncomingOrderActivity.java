package id.jajaninfood.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.InputType;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ScrollView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class IncomingOrderActivity extends Activity {
    private Ringtone ringtone;
    private Vibrator vibrator;
    private String orderId;
    private boolean driverCall;
    private Button acceptButton;
    private Button rejectButton;
    private TextView assignmentDetails;
    private static final int TEAL = Color.rgb(0, 137, 128);
    private static final int YELLOW = Color.rgb(255, 205, 45);
    private static final String SUPABASE_URL = "https://shnwuyyrfqgmlsrccoqx.supabase.co";
    private static final String SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InNobnd1eXlyZnFnbWxzcmNjb3F4Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTM3MjQxMTEsImV4cCI6MjEwOTMwMDExMX0.nF3_Na-dnM5_DwCTeC6IIyUL0dkKeysebPly8U5VcIE";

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
        driverCall = title != null && title.toLowerCase().contains("tugas pengantaran");
        if (title == null || title.isEmpty()) title = driverCall ? "PANGGILAN TUGAS DRIVER" : "PANGGILAN PESANAN BARU";
        if (body == null || body.isEmpty()) body = "Ada tugas yang menunggu respons Anda.";

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(28), dp(40), dp(28), dp(40));
        root.setBackgroundColor(Color.rgb(0, 91, 88));

        TextView brand = text("JAJANINfood", 25, Color.WHITE, true);
        brand.setGravity(Gravity.CENTER);
        root.addView(brand, matchWrap());

        TextView label = text(driverCall ? "PANGGILAN DRIVER" : "PANGGILAN PESANAN", 14, YELLOW, true);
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

        if (driverCall) {
            assignmentDetails = text("Memuat alamat penjemputan dan tujuan...", 14, Color.WHITE, false);
            assignmentDetails.setGravity(Gravity.START);
            assignmentDetails.setPadding(dp(14), dp(14), dp(14), dp(14));
            GradientDrawable infoShape = new GradientDrawable();
            infoShape.setColor(Color.rgb(0, 112, 105));
            infoShape.setCornerRadius(dp(14));
            assignmentDetails.setBackground(infoShape);
            LinearLayout.LayoutParams infoParams = matchWrap();
            infoParams.topMargin = dp(18);
            root.addView(assignmentDetails, infoParams);
        }

        TextView hint = text(driverCall
                ? "Terima tugas untuk melanjutkan proses pengantaran."
                : "Periksa pesanan dan berikan respons melalui aplikasi mitra.", 13,
                Color.rgb(207, 237, 231), false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tip = matchWrap();
        tip.topMargin = dp(24);
        root.addView(hint, tip);

        if (driverCall) {
            acceptButton = button("TERIMA TUGAS", YELLOW, Color.rgb(28, 55, 53));
            LinearLayout.LayoutParams ap = matchWrap();
            ap.topMargin = dp(54);
            root.addView(acceptButton, ap);
            acceptButton.setOnClickListener(v -> respondDriver(true, null));

            rejectButton = button("TOLAK TUGAS", Color.TRANSPARENT, Color.WHITE);
            LinearLayout.LayoutParams rp = matchWrap();
            rp.topMargin = dp(12);
            root.addView(rejectButton, rp);
            rejectButton.setOnClickListener(v -> showRejectDialog());
        } else {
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
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(root);
        setContentView(scroll);
        startAlert();
        if (driverCall) loadDriverDetails();
    }

    private void loadDriverDetails() {
        new Thread(() -> {
            String display;
            try {
                String token = getSharedPreferences("jajaninfood_auth", MODE_PRIVATE)
                        .getString("access_token", "");
                if (token.isEmpty()) throw new Exception("Buka aplikasi JAJANINfood dan login untuk memuat detail tugas.");
                JSONObject payload = new JSONObject();
                payload.put("p_order_id", orderId);
                String raw = request(SUPABASE_URL + "/rest/v1/rpc/courier_get_assignment_detail",
                        "POST", token, payload.toString());
                JSONObject data = new JSONObject(raw);
                StringBuilder text = new StringBuilder();
                text.append("PESANAN ").append(data.optString("order_code", "-")).append("\\n\\n");
                text.append("LOKASI PENJEMPUTAN\\n");
                JSONArray stores = data.optJSONArray("pickup_stores");
                if (stores != null && stores.length() > 0) {
                    for (int i = 0; i < stores.length(); i++) {
                        JSONObject store = stores.getJSONObject(i);
                        text.append("• ").append(store.optString("store_name", "Toko")).append("\\n")
                            .append(store.optString("address", "Alamat toko belum tersedia")).append("\\n");
                    }
                } else {
                    text.append("Alamat toko belum tersedia.\\n");
                }
                text.append("\\nALAMAT TUJUAN\\n")
                    .append(data.optString("customer_name", "Pelanggan")).append("\\n")
                    .append(data.optString("customer_phone", "-")).append("\\n")
                    .append(data.optString("delivery_address", "Alamat tujuan belum tersedia"));
                double lat = data.optDouble("delivery_latitude", 0);
                double lon = data.optDouble("delivery_longitude", 0);
                if (lat != 0 || lon != 0) text.append("\\nKoordinat: ").append(lat).append(", ").append(lon);
                text.append("\\n\\nPEMBAYARAN: ").append(data.optString("payment_method", "-"))
                    .append("\\nTOTAL: Rp").append(data.optLong("total_amount", 0));
                JSONArray items = data.optJSONArray("items");
                if (items != null && items.length() > 0) {
                    text.append("\\n\\nRINGKASAN BARANG");
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject item = items.getJSONObject(i);
                        text.append("\\n• ").append(item.optString("product_name", "Produk"))
                            .append(" x").append(item.optInt("quantity", 1));
                    }
                }
                display = text.toString();
            } catch (Exception e) {
                display = e.getMessage() == null ? "Detail tugas belum dapat dimuat." : e.getMessage();
            }
            final String result = display;
            runOnUiThread(() -> {
                if (assignmentDetails != null) assignmentDetails.setText(result);
            });
        }).start();
    }

    private void showRejectDialog() {
        EditText reason = new EditText(this);
        reason.setHint("Tuliskan alasan penolakan");
        reason.setMinLines(2);
        reason.setGravity(Gravity.TOP);
        reason.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        new AlertDialog.Builder(this)
            .setTitle("Tolak tugas pengantaran")
            .setMessage("Alasan wajib diisi agar admin dapat menindaklanjuti.")
            .setView(reason)
            .setNegativeButton("BATAL", (d,w) -> {})
            .setPositiveButton("KIRIM PENOLAKAN", (d,w) -> {
                String note = reason.getText().toString().trim();
                if (note.isEmpty()) {
                    Toast.makeText(this, "Alasan penolakan wajib diisi.", Toast.LENGTH_LONG).show();
                    return;
                }
                respondDriver(false, note);
            }).show();
    }

    private void respondDriver(boolean accept, String reason) {
        if (orderId == null || orderId.trim().isEmpty()) {
            Toast.makeText(this, "ID pesanan tidak ditemukan.", Toast.LENGTH_LONG).show();
            return;
        }
        setDriverButtonsEnabled(false);
        stopAlert();
        new Thread(() -> {
            String error = null;
            try {
                SharedPreferences prefs = getSharedPreferences("jajaninfood_auth", MODE_PRIVATE);
                String token = prefs.getString("access_token", "");
                if (token.isEmpty()) throw new Exception("Sesi login belum tersedia. Buka aplikasi dan login kembali.");

                String query = SUPABASE_URL + "/rest/v1/delivery_assignments?select=id&order_id=eq."
                        + Uri.encode(orderId) + "&status=eq.assigned";
                String rows = request(query, "GET", token, null);
                JSONArray arr = new JSONArray(rows);
                if (arr.length() == 0) throw new Exception("Tugas sudah tidak tersedia atau sudah diterima driver lain.");
                String assignmentId = arr.getJSONObject(0).getString("id");

                JSONObject payload = new JSONObject();
                payload.put("p_assignment_id", assignmentId);
                String rpc = accept ? "courier_accept_assignment" : "courier_reject_assignment";
                if (!accept) payload.put("p_reason", reason);
                request(SUPABASE_URL + "/rest/v1/rpc/" + rpc, "POST", token, payload.toString());
            } catch (Exception e) {
                error = e.getMessage() == null ? "Permintaan gagal diproses." : e.getMessage();
            }
            final String resultError = error;
            runOnUiThread(() -> {
                if (resultError != null) {
                    setDriverButtonsEnabled(true);
                    startAlert();
                    Toast.makeText(this, resultError, Toast.LENGTH_LONG).show();
                    return;
                }
                Toast.makeText(this, accept ? "Tugas berhasil diterima." : "Tugas ditolak. Sistem mencari driver berikutnya.", Toast.LENGTH_LONG).show();
                int id = orderId.hashCode();
                ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(id);
                if (accept) {
                    Intent i = new Intent(this, MainActivity.class);
                    i.putExtra("order_id", orderId);
                    i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                }
                finish();
            });
        }).start();
    }

    private String request(String address, String method, String token, String body) throws Exception {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(address).openConnection();
            c.setRequestMethod(method);
            c.setConnectTimeout(12000);
            c.setReadTimeout(12000);
            c.setRequestProperty("apikey", SUPABASE_ANON_KEY);
            c.setRequestProperty("Authorization", "Bearer " + token);
            c.setRequestProperty("Accept", "application/json");
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                try (OutputStream out = c.getOutputStream()) {
                    out.write(body.getBytes(StandardCharsets.UTF_8));
                }
            }
            int code = c.getResponseCode();
            InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            if (in != null) {
                byte[] buffer = new byte[4096];
                int n;
                while ((n = in.read(buffer)) != -1) bytes.write(buffer, 0, n);
                in.close();
            }
            String response = bytes.toString("UTF-8");
            if (code < 200 || code >= 300) throw new Exception("Server menolak permintaan (" + code + "): " + response);
            return response;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private void setDriverButtonsEnabled(boolean enabled) {
        if (acceptButton != null) acceptButton.setEnabled(enabled);
        if (rejectButton != null) rejectButton.setEnabled(enabled);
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
