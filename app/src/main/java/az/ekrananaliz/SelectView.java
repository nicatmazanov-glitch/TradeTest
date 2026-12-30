package az.ekrananaliz;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;

/** Sahə seçimi (sürüşdürmə) və ya rəng seçimi (toxunuş). */
@SuppressLint("ViewConstructor")
final class SelectView extends View {
    interface Done { void rect(Rect r); void tap(int x, int y); }
    private final boolean pick; private final Done done; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final float d; private float x0, y0, x1, y1; private boolean drag; private final int[] loc = new int[2];
    SelectView(Context c, boolean pick, Done done) { super(c); this.pick = pick; this.done = done; d = getResources().getDisplayMetrics().density; }
    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        x1 = e.getX(); y1 = e.getY();
        if (e.getAction() == MotionEvent.ACTION_DOWN) { x0 = x1; y0 = y1; drag = true; }
        else if (e.getAction() == MotionEvent.ACTION_CANCEL) drag = false;
        else if (e.getAction() == MotionEvent.ACTION_UP && drag) {
            drag = false; getLocationOnScreen(loc);
            if (pick) done.tap((int) x1 + loc[0], (int) y1 + loc[1]);
            else { Rect r = new Rect((int) Math.min(x0, x1), (int) Math.min(y0, y1), (int) Math.max(x0, x1), (int) Math.max(y0, y1)); r.offset(loc[0], loc[1]); done.rect(r.width() < 80 * d || r.height() < 50 * d ? null : r); }
        }
        invalidate(); return true;
    }
    @Override protected void onDraw(Canvas k) {
        if (pick) return; // rəng seçəndə ekranın rəngi dəyişməsin
        float l = drag ? Math.min(x0, x1) : 0, t = drag ? Math.min(y0, y1) : 0, r = drag ? Math.max(x0, x1) : 0, b = drag ? Math.max(y0, y1) : 0; int w = getWidth(), h = getHeight();
        p.setStyle(Paint.Style.FILL); p.setColor(0x99000000); k.drawRect(0, 0, w, t, p); k.drawRect(0, b, w, h, p); k.drawRect(0, t, l, b, p); k.drawRect(r, t, w, b, p);
        if (drag) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2 * d); p.setColor(0xFF6F9FE8); k.drawRect(l, t, r, b, p); return; }
        p.setColor(0xFFFFFFFF); p.setTextSize(18 * d); p.setTextAlign(Paint.Align.CENTER); k.drawText("Şamların olduğu sahəni", w / 2f, h / 2f, p); k.drawText("barmaqla çərçivəyə alın", w / 2f, h / 2f + 26 * d, p);
    }
}
