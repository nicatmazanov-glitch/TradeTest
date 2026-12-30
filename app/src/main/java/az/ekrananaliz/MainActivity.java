package az.ekrananaliz;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int[] EXP = {1, 3, 5};
    private TextView msg; private Spinner exp; private EditText pay; private SharedPreferences sp;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); sp = getSharedPreferences("s", MODE_PRIVATE);
        int d = (int) (getResources().getDisplayMetrics().density * 20);
        LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setPadding(d, d, d, d);
        text(v, "Ekran Analizi", 26, Color.WHITE);
        text(v, "1. Olymp Trade-də şam qrafiki açın, 60-a yaxın şam görünsün.\n\n2. Aşağıdakı düyməni basın, icazələri verin və bütün ekranı paylaşın.\n\n3. Olymp Trade-ə keçin. Üzən paneldə “Sahə” basıb yalnız şamların olduğu yeri barmaqla seçin.\n\nPaneli şamların üstündə saxlamayın, başlığından tutub sürüşdürün.", 16, 0xFFD5DCE2);
        text(v, "Neçə şam sonra yoxlansın", 14, 0xFF93A2AE);
        exp = new Spinner(this); exp.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{"1 şam", "3 şam", "5 şam"})); exp.setSelection(sp.getInt("expPos", 1)); v.addView(exp);
        text(v, "Ödəniş faizi", 14, 0xFF93A2AE);
        pay = new EditText(this); pay.setInputType(InputType.TYPE_CLASS_NUMBER); pay.setText(String.valueOf(sp.getInt("pay", 80))); v.addView(pay);
        Button go = new Button(this); go.setText("Paneli başlat"); go.setAllCaps(false); go.setOnClickListener(x -> start()); v.addView(go);
        Button stop = new Button(this); stop.setText("Dayandır"); stop.setAllCaps(false); stop.setOnClickListener(x -> stopService(new Intent(this, CaptureService.class))); v.addView(stop);
        msg = text(v, "", 15, 0xFFE2B04A);
        text(v, "Tətbiqin internet icazəsi yoxdur, görüntü telefondan çıxmır. Hesaba girmir, əməliyyat açmır. Avtomatik analizdir, maliyyə məsləhəti deyil.", 13, 0xFF93A2AE);
        ScrollView s = new ScrollView(this); s.setBackgroundColor(0xFF10161C); s.setFitsSystemWindows(true); s.addView(v); setContentView(s);
    }
    private TextView text(LinearLayout p, String t, int size, int color) {
        TextView v = new TextView(this); v.setText(t); v.setTextSize(size); v.setTextColor(color); v.setPadding(0, size / 2, 0, size / 2); p.addView(v); return v;
    }
    private void start() {
        int p = 80; try { p = Integer.parseInt(pay.getText().toString()); } catch (NumberFormatException e) { /* 80 qalır */ }
        p = Math.max(1, Math.min(500, p));
        sp.edit().putInt("expPos", exp.getSelectedItemPosition()).putInt("expiry", EXP[exp.getSelectedItemPosition()]).putInt("pay", p).apply();
        if (!Settings.canDrawOverlays(this)) {
            msg.setText("“Digər tətbiqlərin üzərində göstər” icazəsini açın, sonra geri qayıdıb yenidən “Paneli başlat” basın.");
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))); return;
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2); return; }
        ask();
    }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { super.onRequestPermissionsResult(code, p, r); if (code == 2) ask(); }
    private void ask() {
        MediaProjectionManager m = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        startActivityForResult(Build.VERSION.SDK_INT >= 34 ? m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()) : m.createScreenCaptureIntent(), 1);
    }
    @Override protected void onActivityResult(int req, int code, Intent data) {
        super.onActivityResult(req, code, data); if (req != 1) return;
        if (code != RESULT_OK || data == null) { msg.setText("Ekran icazəsi verilmədi. İcazəsiz qrafiki oxumaq mümkün deyil."); return; }
        startForegroundService(new Intent(this, CaptureService.class).putExtra("code", code).putExtra("data", data));
        msg.setText("Panel açıldı. İndi Olymp Trade-ə keçin."); moveTaskToBack(true);
    }
}
