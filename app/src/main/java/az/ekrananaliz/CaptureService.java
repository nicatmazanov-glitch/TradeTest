package az.ekrananaliz;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class CaptureService extends Service {
    private static final int WHITE = 0xFFE8EDF0, DIM = 0xFF93A2AE, BLUE = 0xFF6F9FE8, YELLOW = 0xFFE2B04A;
    private final Handler ui = new Handler(Looper.getMainLooper()); private HandlerThread th; private Handler cap;
    private WindowManager wm; private MediaProjection mp; private VirtualDisplay vd; private float d;
    // Yalnız "cap" axınında istifadə olunur
    private ImageReader ir; private Image latest; private final Session ses = new Session(); private Rect rect;
    // Yalnız əsas axında istifadə olunur
    private DrawView draw; private SelectView sel; private LinearLayout panel, body, log; private TextView head, text, stat; private WindowManager.LayoutParams pp; private Rect uiRect; private boolean lines = true, mini, dead; private int sw, sh; private int[] pick1;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent in, int flags, int id) {
        if (in == null) { stopSelf(); return START_NOT_STICKY; }
        NotificationManager nm = getSystemService(NotificationManager.class); nm.createNotificationChannel(new NotificationChannel("a", "Canlı analiz", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "a").setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("Ekran analizi işləyir").setContentText("Dayandırmaq üçün tətbiqi açın")
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE)).setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION); else startForeground(1, n);
        if (mp != null) return START_NOT_STICKY; // artıq işləyir
        Intent data = in.getParcelableExtra("data"); if (data == null) { stopSelf(); return START_NOT_STICKY; }
        mp = getSystemService(MediaProjectionManager.class).getMediaProjection(in.getIntExtra("code", 0), data); if (mp == null) { stopSelf(); return START_NOT_STICKY; }
        wm = getSystemService(WindowManager.class); d = getResources().getDisplayMetrics().density;
        SharedPreferences sp = getSharedPreferences("s", MODE_PRIVATE); ses.expiry = sp.getInt("expiry", 3); ses.payout = sp.getInt("pay", 80); ses.reader.gap = 5;
        th = new HandlerThread("cap"); th.start(); cap = new Handler(th.getLooper());
        mp.registerCallback(new MediaProjection.Callback() { @Override public void onStop() { stopSelf(); } }, ui);
        DisplayMetrics m = real(); sw = m.widthPixels; sh = m.heightPixels; ir = newReader(sw, sh);
        vd = mp.createVirtualDisplay("analiz", sw, sh, m.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, ir.getSurface(), null, null);
        draw = new DrawView(this); WindowManager.LayoutParams dp = full(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE); dp.alpha = .75f; // 0.8-dən yuxarı olsa Android toxunuşları bloklayır
        wm.addView(draw, dp); makePanel(); cap.postDelayed(loop, 1000); return START_NOT_STICKY;
    }
    @SuppressWarnings("deprecation") private DisplayMetrics real() { DisplayMetrics m = new DisplayMetrics(); wm.getDefaultDisplay().getRealMetrics(m); return m; }
    private ImageReader newReader(int w, int h) {
        ImageReader r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3);
        r.setOnImageAvailableListener(x -> { if (x != ir) return; Image n = x.acquireLatestImage(); if (n != null) { if (latest != null) latest.close(); latest = n; } }, cap); return r;
    }
    private WindowManager.LayoutParams full(int extra) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | extra, PixelFormat.TRANSLUCENT);
        if (Build.VERSION.SDK_INT >= 28) p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        return p;
    }

    // ---------- Oxuma dövrü ----------
    private final Runnable loop = new Runnable() { @Override public void run() { try { step(); } catch (IllegalStateException | IndexOutOfBoundsException e) { /* ölçü dəyişən an köhnə kadr: növbəti saniyə təkrar */ } cap.postDelayed(this, 1000); } };
    private int[] grab(Rect r) {
        if (latest == null || r.left < 0 || r.top < 0 || r.right > latest.getWidth() || r.bottom > latest.getHeight()) return null;
        Image.Plane pl = latest.getPlanes()[0]; ByteBuffer b = pl.getBuffer(); int rs = pl.getRowStride(), ps = pl.getPixelStride(), w = r.width(), h = r.height(); int[] out = new int[w * h]; byte[] row = new byte[w * ps];
        for (int y = 0; y < h; y++) {
            b.position((r.top + y) * rs + r.left * ps); int n = Math.min(row.length, b.remaining()); b.get(row, 0, n);
            for (int x = 0; x < w; x++) { int o = x * ps; out[y * w + x] = (row[o] & 255) << 16 | (row[o + 1] & 255) << 8 | (row[o + 2] & 255); }
        }
        return out;
    }
    private void step() {
        Rect r = rect; if (r == null) return; int[] px = grab(r); if (px == null) return;
        List<Session.Note> notes = ses.feed(px, r.width(), r.height()); boolean ok = ses.ok; String status = ses.status, stats = ses.stats();
        Engine.Verdict v = ok ? ses.E.verdict(ses.candles.get(ses.candles.size() - 1).c) : null; List<DrawView.Shape> sh = DrawView.build(ses, r);
        ui.post(() -> { if (dead || r != uiRect) return;
            boolean over = overlaps(r);
            if (v != null) { head.setText(v.head); head.setTextColor(v.d == 0 ? YELLOW : WHITE); text.setText(v.text); }
            else { head.setText("Oxunmur"); head.setTextColor(YELLOW); text.setText(""); }
            stat.setText((over ? "Panel şamların üstündədir, kənara çəkin. " : "") + status + (stats.isEmpty() ? "" : "\n" + stats));
            draw.set(lines ? sh : new java.util.ArrayList<>()); for (Session.Note n : notes) addLog(n); });
    }
    private boolean overlaps(Rect r) { int[] l = new int[2]; panel.getLocationOnScreen(l); return Rect.intersects(r, new Rect(l[0], l[1], l[0] + panel.getWidth(), l[1] + panel.getHeight())); }

    // ---------- Üzən panel ----------
    private TextView tv(String t, int size, int col) { TextView v = new TextView(this); v.setText(t); v.setTextSize(size); v.setTextColor(col); return v; }
    private void btn(LinearLayout p, String t, View.OnClickListener l) { TextView b = tv(t, 14, BLUE); b.setGravity(Gravity.CENTER); int q = (int) (10 * d); b.setPadding(q, q, q, q); b.setOnClickListener(l); p.addView(b); }
    private void makePanel() {
        int q = (int) (10 * d); panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); GradientDrawable bg = new GradientDrawable(); bg.setColor(0xF518212A); bg.setCornerRadius(10 * d); bg.setStroke((int) d, 0xFF2B3742); panel.setBackground(bg);
        LinearLayout top = new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL); head = tv("☰ Sahəni seçin", 15, YELLOW); head.setPadding(q, q, q, q); top.addView(head, new LinearLayout.LayoutParams(0, -2, 1));
        TextView min = tv("–", 20, WHITE), x = tv("×", 20, WHITE); for (TextView b : new TextView[]{min, x}) { b.setGravity(Gravity.CENTER); top.addView(b, new LinearLayout.LayoutParams((int) (42 * d), (int) (42 * d))); }
        panel.addView(top);
        body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL); body.setPadding(q, 0, q, q / 2);
        text = tv("“Sahə” basın və yalnız şamların olduğu yeri çərçivəyə alın.", 13, WHITE); stat = tv("", 11, DIM); body.addView(text); body.addView(stat);
        ScrollView sc = new ScrollView(this); log = new LinearLayout(this); log.setOrientation(LinearLayout.VERTICAL); sc.addView(log); body.addView(sc, new LinearLayout.LayoutParams(-1, (int) (130 * d)));
        LinearLayout bar = new LinearLayout(this); btn(bar, "Sahə", v -> select()); btn(bar, "Rəng", v -> pick()); btn(bar, "Xətlər", v -> { lines = !lines; if (!lines) draw.set(new java.util.ArrayList<>()); }); body.addView(bar); panel.addView(body);
        pp = new WindowManager.LayoutParams((int) (300 * d), -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        pp.gravity = Gravity.TOP | Gravity.START; pp.x = (int) (12 * d); pp.y = (int) (60 * d);
        min.setOnClickListener(v -> { mini = !mini; body.setVisibility(mini ? View.GONE : View.VISIBLE); min.setText(mini ? "+" : "–"); wm.updateViewLayout(panel, pp); }); x.setOnClickListener(v -> stopSelf());
        dragBy(head); wm.addView(panel, pp);
    }
    @SuppressLint("ClickableViewAccessibility") private void dragBy(View h) {
        h.setOnTouchListener(new View.OnTouchListener() { float dx, dy;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) { dx = pp.x - e.getRawX(); dy = pp.y - e.getRawY(); }
                else if (e.getAction() == MotionEvent.ACTION_MOVE) { pp.x = (int) Math.max(0, Math.min(sw - panel.getWidth(), e.getRawX() + dx)); pp.y = (int) Math.max(0, Math.min(sh - 60 * d, e.getRawY() + dy)); wm.updateViewLayout(panel, pp); }
                return true; } });
    }
    private void addLog(Session.Note n) {
        String t = n.ago > 0 ? n.ago + " şam əvvəl" : new SimpleDateFormat("HH:mm", Locale.US).format(new Date());
        TextView v = tv(t + "  " + (n.dir > 0 ? "↑ " : n.dir < 0 ? "↓ " : "• ") + n.text, 13, n.live ? DIM : WHITE); v.setPadding(0, (int) (4 * d), 0, (int) (4 * d)); log.addView(v, 0); while (log.getChildCount() > 60) log.removeViewAt(60);
    }
    private void closeSel() { if (sel != null) { wm.removeView(sel); sel = null; } panel.setVisibility(View.VISIBLE); }
    private void apply(Rect r) { uiRect = r; draw.set(new java.util.ArrayList<>()); log.removeAllViews(); head.setText("Oxunur…"); text.setText(""); stat.setText("");
        cap.post(() -> rect = null); cap.postDelayed(() -> { ses.reset(); rect = r; }, 600); } // seçim pərdəsi ekrandan çəkilsin
    private void select() {
        if (sel != null) return; panel.setVisibility(View.INVISIBLE); draw.set(new java.util.ArrayList<>());
        sel = new SelectView(this, false, new SelectView.Done() { @Override public void rect(Rect r) { closeSel(); if (r == null) { text.setText("Sahə çox kiçikdir. “Sahə” basıb yenidən seçin."); return; } r.intersect(0, 0, sw, sh); apply(r); } @Override public void tap(int x, int y) { } });
        wm.addView(sel, full(0));
    }
    private void pick() {
        if (sel != null) return; pick1 = null; draw.set(new java.util.ArrayList<>()); panel.setVisibility(View.INVISIBLE); toast("Yüksələn şamın gövdəsinə toxunun");
        sel = new SelectView(this, true, new SelectView.Done() { @Override public void rect(Rect r) { } @Override public void tap(int x, int y) { cap.post(() -> { int[] c = grab(new Rect(x, y, x + 1, y + 1)); ui.post(() -> picked(c)); }); } });
        wm.addView(sel, full(0));
    }
    private void picked(int[] c) {
        if (dead || sel == null) return; if (c == null) { closeSel(); return; } int[] k = {c[0] >> 16 & 255, c[0] >> 8 & 255, c[0] & 255};
        if (pick1 == null) { pick1 = k; toast("İndi enən şamın gövdəsinə toxunun"); return; }
        int[] a = pick1; closeSel(); int s = 0; for (int i = 0; i < 3; i++) s += (a[i] - k[i]) * (a[i] - k[i]);
        if (s < 1500) { text.setText("İki rəng çox oxşardır. “Rəng” basıb yenidən seçin."); return; }
        cap.post(() -> { ses.reader.up = a; ses.reader.down = k; }); if (uiRect != null) apply(uiRect); else text.setText("Rənglər seçildi. İndi “Sahə” basın.");
    }
    private void toast(String t) { android.widget.Toast.makeText(this, t, android.widget.Toast.LENGTH_LONG).show(); }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c); if (vd == null || dead) return; DisplayMetrics m = real(); if (m.widthPixels == sw && m.heightPixels == sh) return;
        sw = m.widthPixels; sh = m.heightPixels; int w = sw, h = sh; uiRect = null; closeSel(); draw.set(new java.util.ArrayList<>()); pp.x = (int) (12 * d); pp.y = (int) (12 * d); wm.updateViewLayout(panel, pp);
        head.setText("☰ Sahəni seçin"); text.setText("Ekran döndü. “Sahə” basıb yenidən seçin."); stat.setText("");
        cap.post(() -> { rect = null; ses.reset(); if (latest != null) { latest.close(); latest = null; } ImageReader old = ir; ir = newReader(w, h); vd.resize(w, h, m.densityDpi); vd.setSurface(ir.getSurface()); old.close(); });
    }
    @Override public void onDestroy() {
        dead = true; ui.removeCallbacksAndMessages(null); if (wm != null) { if (sel != null) wm.removeView(sel); if (panel != null) wm.removeView(panel); if (draw != null) wm.removeView(draw); }
        if (vd != null) vd.release(); if (mp != null) mp.stop();
        if (cap != null) { cap.removeCallbacks(loop); cap.post(() -> { cap.removeCallbacksAndMessages(null); if (latest != null) latest.close(); if (ir != null) ir.close(); th.quitSafely(); }); }
        super.onDestroy();
    }
}
