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
import android.widget.ImageView;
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
    private String sellerStoreId;
    private Button sellerAcceptButton;
    private Button sellerRejectButton;
    private static final int TEAL = Color.rgb(0, 153, 145);
    private static final int DARK_TEAL = Color.rgb(0, 112, 106);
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
        driverCall = getIntent().getBooleanExtra("driver_call",
                title != null && title.toLowerCase().contains("tugas pengantaran"));
        if (title == null || title.isEmpty()) title = driverCall ? "PANGGILAN TUGAS DRIVER" : "PANGGILAN PESANAN BARU";
        if (body == null || body.isEmpty()) body = "Ada tugas yang menunggu respons Anda.";

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(22), dp(28), dp(22), dp(28));
        GradientDrawable pageBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{Color.rgb(0, 177, 166), Color.rgb(0, 105, 104)});
        root.setBackground(pageBg);

        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setGravity(Gravity.CENTER);
        brandRow.setOrientation(LinearLayout.HORIZONTAL);
        ImageView brandMark = new ImageView(this);
        brandMark.setImageResource(R.mipmap.ic_launcher);
        brandMark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        brandRow.addView(brandMark, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView brand = text("JAJANINfood", 23, Color.WHITE, true);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brandRow.addView(brand);
        root.addView(brandRow, matchWrap());

        TextView label = text(driverCall ? "PERMINTAAN ANTAR BARU" : "PESANAN BARU UNTUK TOKO", 13, YELLOW, true);
        label.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(24);
        root.addView(label, lp);

        TextView heading = text(driverCall ? "Ada tugas pengantaran!" : "Pesanan baru masuk!", 25, Color.WHITE, true);
        heading.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hp = matchWrap();
        hp.topMargin = dp(8);
        root.addView(heading, hp);

        TextView detail = text(body, 14, Color.rgb(224, 248, 245), false);
        detail.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams detailTop = matchWrap();
        detailTop.topMargin = dp(8);
        root.addView(detail, detailTop);

        LinearLayout infoCard = new LinearLayout(this);
        infoCard.setOrientation(LinearLayout.VERTICAL);
        infoCard.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable infoShape = new GradientDrawable();
        infoShape.setColor(Color.WHITE);
        infoShape.setCornerRadius(dp(24));
        infoCard.setBackground(infoShape);
        TextView summary = text(driverCall ? "RINGKASAN PENGANTARAN" : "RINGKASAN PESANAN", 12, TEAL, true);
        infoCard.addView(summary, matchWrap());
        assignmentDetails = text(driverCall ? "Memuat detail pengantaran..." : "Memuat detail pesanan...", 15, Color.rgb(28, 54, 67), false);
        assignmentDetails.setGravity(Gravity.START);
        assignmentDetails.setLineSpacing(dp(4), 1.0f);
        LinearLayout.LayoutParams detailParams = matchWrap();
        detailParams.topMargin = dp(10);
        infoCard.addView(assignmentDetails, detailParams);
        LinearLayout.LayoutParams infoParams = matchWrap();
        infoParams.topMargin = dp(22);
        root.addView(infoCard, infoParams);
        TextView hint = text(driverCall
                ? "Terima tugas untuk melanjutkan proses pengantaran."
                : "Periksa detail pesanan, lalu terima atau tolak.", 13,
                Color.rgb(207, 237, 231), false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tip = matchWrap();
        tip.topMargin = dp(24);
        root.addView(hint, tip);

        if (driverCall) {
            acceptButton = button("✓   TERIMA TUGAS", YELLOW, Color.rgb(0, 75, 70));
            LinearLayout.LayoutParams ap = matchWrap();
            ap.topMargin = dp(54);
            root.addView(acceptButton, ap);
            acceptButton.setOnClickListener(v -> respondDriver(true, null));

            rejectButton = button("✕   TOLAK TUGAS", Color.rgb(224, 53, 65), Color.WHITE);
            LinearLayout.LayoutParams rp = matchWrap();
            rp.topMargin = dp(12);
            root.addView(rejectButton, rp);
            rejectButton.setOnClickListener(v -> showRejectDialog());
        } else {
            sellerAcceptButton = button("✓   TERIMA PESANAN", YELLOW, Color.rgb(0, 75, 70));
            LinearLayout.LayoutParams sap = matchWrap();
            sap.topMargin = dp(30);
            root.addView(sellerAcceptButton, sap);
            sellerAcceptButton.setOnClickListener(v -> respondSeller("accept", null));

            sellerRejectButton = button("TOLAK PESANAN", Color.rgb(190, 55, 55), Color.WHITE);
            LinearLayout.LayoutParams srp = matchWrap();
            srp.topMargin = dp(12);
            root.addView(sellerRejectButton, srp);
            sellerRejectButton.setOnClickListener(v -> showSellerRejectDialog());
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(root);
        setContentView(scroll);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) startAlert();
        if (driverCall) loadDriverDetails(); else loadSellerDetails();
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
                text.append("PESANAN ").append(data.optString("order_code", "-")).append("\n\n");
                text.append("LOKASI PENJEMPUTAN\n");
                JSONArray stores = data.optJSONArray("pickup_stores");
                if (stores != null && stores.length() > 0) {
                    for (int i = 0; i < stores.length(); i++) {
                        JSONObject store = stores.getJSONObject(i);
                        text.append("• ").append(store.optString("store_name", "Toko")).append("\n")
                            .append(store.optString("address", "Alamat toko belum tersedia")).append("\n");
                    }
                } else {
                    text.append("Alamat toko belum tersedia.\n");
                }
                text.append("\nALAMAT TUJUAN\n")
                    .append(data.optString("customer_name", "Pelanggan")).append("\n")
                    .append(data.optString("customer_phone", "-")).append("\n")
                    .append(data.optString("delivery_address", "Alamat tujuan belum tersedia"));
                double lat = data.optDouble("delivery_latitude", 0);
                double lon = data.optDouble("delivery_longitude", 0);
                if (lat != 0 || lon != 0) text.append("\nKoordinat: ").append(lat).append(", ").append(lon);
                long deliveryFee = data.optLong("delivery_fee", -1);
                double storedDistance = data.optDouble("delivery_distance_km", -1);
                text.append("\n\nJARAK PENGANTARAN: ")
                    .append(storedDistance > 0 ? String.format(java.util.Locale.getDefault(), "%.1f km", storedDistance) : estimatePickupDistance(stores, lat, lon));
                text.append("\nONGKOS PENGANTARAN: ")
                    .append(deliveryFee >= 0 ? formatRupiah(deliveryFee) : "Belum tersedia");
                text.append("\n(Catatan: ongkos sesuai tagihan pesanan, bukan pernyataan pendapatan bersih driver.)");
                text.append("\n\nPEMBAYARAN: ").append(data.optString("payment_method", "-"))
                    .append("\nTOTAL PESANAN: ").append(formatRupiah(data.optLong("total_amount", 0)));
                JSONArray items = data.optJSONArray("items");
                if (items != null && items.length() > 0) {
                    text.append("\n\nRINGKASAN BARANG");
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject item = items.getJSONObject(i);
                        text.append("\n• ").append(item.optString("product_name", "Produk"))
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

    private void loadSellerDetails() {
        new Thread(() -> {
            String display;
            try {
                String token = getSharedPreferences("jajaninfood_auth", MODE_PRIVATE)
                        .getString("access_token", "");
                if (token.isEmpty()) throw new Exception("Login sebagai mitra diperlukan untuk memuat detail pesanan.");
                String raw = request(SUPABASE_URL + "/rest/v1/rpc/seller_my_order_calls_v2",
                        "POST", token, "{}");
                JSONArray rows = new JSONArray(raw);
                JSONObject found = null;
                for (int i = 0; i < rows.length(); i++) {
                    JSONObject row = rows.getJSONObject(i);
                    if (orderId != null && orderId.equals(row.optString("order_id"))) {
                        found = row;
                        break;
                    }
                }
                if (found == null) throw new Exception("Detail pesanan untuk toko ini tidak ditemukan.");
                sellerStoreId = found.optString("store_id", null);
                StringBuilder b = new StringBuilder();
                b.append("NOMOR PESANAN\n").append(found.optString("order_code", "-"));
                b.append("\n\nNAMA PEMBELI\n").append(found.optString("customer_name", "Pelanggan"));
                b.append("\n\nTOKO\n").append(found.optString("store_name", "Mitra"));
                b.append("\n\nALAMAT PENGIRIMAN\n").append(found.optString("delivery_address", "Belum tersedia"));
                b.append("\n\nTOTAL PRODUK TOKO\n").append(formatRupiah(found.optLong("store_subtotal", 0)));
                JSONArray items = found.optJSONArray("items");
                if (items != null) {
                    b.append("\n\nRINCIAN PRODUK");
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject item = items.getJSONObject(i);
                        b.append("\n• ").append(item.optString("product_name", "Produk"))
                         .append(" x").append(item.optInt("quantity", 1));
                    }
                }
                display = b.toString();
            } catch (Exception e) {
                display = e.getMessage() == null ? "Detail pesanan belum dapat dimuat." : e.getMessage();
            }
            final String result = display;
            runOnUiThread(() -> { if (assignmentDetails != null) assignmentDetails.setText(result); });
        }).start();
    }

    private void respondSeller(String action, String note) {
        if (orderId == null || sellerStoreId == null || sellerStoreId.isEmpty()) {
            Toast.makeText(this, "Detail toko belum tersedia. Muat ulang panggilan.", Toast.LENGTH_LONG).show();
            return;
        }
        if (sellerAcceptButton != null) sellerAcceptButton.setEnabled(false);
        if (sellerRejectButton != null) sellerRejectButton.setEnabled(false);
        stopAlert();
        new Thread(() -> {
            String error = null;
            try {
                String token = getSharedPreferences("jajaninfood_auth", MODE_PRIVATE)
                        .getString("access_token", "");
                if (token.isEmpty()) throw new Exception("Sesi login mitra tidak tersedia. Login kembali.");
                JSONObject payload = new JSONObject();
                payload.put("p_order_id", orderId);
                payload.put("p_store_id", sellerStoreId);
                payload.put("p_action", action);
                payload.put("p_note", note == null ? JSONObject.NULL : note);
                request(SUPABASE_URL + "/rest/v1/rpc/seller_respond_order",
                        "POST", token, payload.toString());
            } catch (Exception e) {
                error = e.getMessage() == null ? "Respons pesanan gagal diproses." : e.getMessage();
            }
            final String resultError = error;
            runOnUiThread(() -> {
                if (resultError != null) {
                    if (sellerAcceptButton != null) sellerAcceptButton.setEnabled(true);
                    if (sellerRejectButton != null) sellerRejectButton.setEnabled(true);
                    startAlert();
                    Toast.makeText(this, resultError, Toast.LENGTH_LONG).show();
                    return;
                }
                Toast.makeText(this, action.equals("accept") ? "Pesanan berhasil diterima." : "Pesanan ditolak.", Toast.LENGTH_LONG).show();
                int id = orderId.hashCode();
                ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(id);
                finish();
            });
        }).start();
    }

    private void showSellerRejectDialog() {
        EditText reason = new EditText(this);
        reason.setHint("Tuliskan alasan penolakan");
        reason.setMinLines(2);
        reason.setGravity(Gravity.TOP);
        reason.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        new AlertDialog.Builder(this)
            .setTitle("Tolak pesanan")
            .setMessage("Alasan penolakan wajib diisi.")
            .setView(reason)
            .setNegativeButton("BATAL", (d, w) -> {})
            .setPositiveButton("KIRIM PENOLAKAN", (d, w) -> {
                String note = reason.getText().toString().trim();
                if (note.isEmpty()) {
                    Toast.makeText(this, "Alasan penolakan wajib diisi.", Toast.LENGTH_LONG).show();
                    return;
                }
                respondSeller("reject", note);
            }).show();
    }

    private String estimatePickupDistance(JSONArray stores, double destinationLat, double destinationLon) {
        if (stores == null || stores.length() == 0 || destinationLat == 0 || destinationLon == 0)
            return "Belum tersedia";
        double totalKm = 0;
        double previousLat = Double.NaN, previousLon = Double.NaN;
        for (int i = 0; i < stores.length(); i++) {
            JSONObject store = stores.optJSONObject(i);
            if (store == null) continue;
            double lat = store.optDouble("latitude", 0), lon = store.optDouble("longitude", 0);
            if (lat == 0 || lon == 0) continue;
            if (!Double.isNaN(previousLat)) totalKm += haversineKm(previousLat, previousLon, lat, lon);
            previousLat = lat; previousLon = lon;
        }
        if (Double.isNaN(previousLat)) return "Belum tersedia";
        totalKm += haversineKm(previousLat, previousLon, destinationLat, destinationLon);
        return String.format(java.util.Locale.getDefault(), "%.1f km (perkiraan garis lurus)", totalKm);
    }

    private double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1), dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * r * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private String formatRupiah(long amount) {
        return "Rp" + String.format(java.util.Locale.getDefault(), "%,d", amount).replace(',', '.');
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
        b.setTextSize(16);
        b.setTextColor(foreground);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(background);
        shape.setCornerRadius(dp(28));
        shape.setStroke(dp(1), background == Color.TRANSPARENT ? Color.WHITE : background);
        b.setBackground(shape);
        b.setPadding(dp(20), dp(16), dp(20), dp(16));
        return b;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent == null) return;
        String incomingId = intent.getStringExtra("order_id");
        if (incomingId == null || incomingId.trim().isEmpty()) return;
        if (!incomingId.equals(orderId)) {
            stopAlert();
            setIntent(intent);
            recreate();
        } else {
            setIntent(intent);
        }
    }

    @Override protected void onDestroy() { stopAlert(); super.onDestroy(); }
    @Override public void onBackPressed() { closeCall(); }
}
