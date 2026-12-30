package az.ekrananaliz;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** Səviyyələri qrafikin üstündə çəkir. Rənglər qəsdən yaşıl/qırmızı deyil: ekran oxuyucusu onları şam saymasın. */
final class DrawView extends View {
    static final class Shape { boolean box, dash; float x1, y1, x2, y2; int color; String tag; }
    private List<Shape> shapes = new ArrayList<>(); private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final int[] loc = new int[2]; private final float d;
    DrawView(Context c) { super(c); d = getResources().getDisplayMetrics().density; }
    void set(List<Shape> s) { shapes = s; invalidate(); }

    static List<Shape> build(Session s, Rect r) {
        List<Shape> out = new ArrayList<>(); if (!s.ok || s.E == null) return out;
        List<Candle> c = s.candles; Engine E = s.E; int n = c.size(); double px = c.get(n - 1).c, pit = (c.get(n - 1).x - c.get(0).x) / (n - 1);
        List<Engine.Zone> f = E.fvg, o = E.ob;
        for (Engine.Zone z : f.subList(Math.max(0, f.size() - 3), f.size())) zone(out, z, c, r, 0xFF6F9FE8, "FVG");
        for (Engine.Zone z : o.subList(Math.max(0, o.size() - 2), o.size())) zone(out, z, c, r, 0xFFE8D84A, z.dir > 0 ? "OB alış" : "OB satış");
        List<Engine.Level> lv = new ArrayList<>(); for (Engine.Level l : E.levels) if (l.n > 1) lv.add(l);
        lv.sort((a, b) -> Double.compare(Math.abs(a.p - px), Math.abs(b.p - px)));
        for (Engine.Level l : lv.subList(0, Math.min(4, lv.size()))) add(out, false, true, x(c, l.first, pit), r.width(), y(l.p), y(l.p), l.p > px ? 0xFFC77DFF : 0xFF4FB3FF, l.p > px ? "Dirənc" : "Dəstək", r);
        for (Engine.Line t : E.lines) if (t.broken == 0) add(out, false, false, x(c, t.i1, pit), x(c, n + 2, pit), y(t.p1), y(t.at(n + 2)), 0xFFFFFFFF, null, r);
        return out;
    }
    private static double x(List<Candle> c, int i, double pit) { int n = c.size(); return i < n ? c.get(Math.max(0, i)).x : c.get(n - 1).x + (i - n + 1) * pit; }
    private static double y(double p) { return Reader.BASE - p; }
    private static void zone(List<Shape> out, Engine.Zone z, List<Candle> c, Rect r, int col, String tag) { add(out, true, false, c.get(z.i).x, r.width(), y(z.hi), y(z.lo), col, tag, r); }
    private static void add(List<Shape> out, boolean box, boolean dash, double x1, double x2, double y1, double y2, int col, String tag, Rect r) {
        Shape s = new Shape(); s.box = box; s.dash = dash; s.x1 = (float) x1 + r.left; s.x2 = (float) x2 + r.left; s.y1 = (float) y1 + r.top; s.y2 = (float) y2 + r.top; s.color = col; s.tag = tag; out.add(s);
    }
    @Override protected void onDraw(Canvas k) {
        getLocationOnScreen(loc); k.save(); k.translate(-loc[0], -loc[1]); List<Float> used = new ArrayList<>();
        for (Shape s : shapes) {
            p.setColor(s.color); p.setStrokeWidth(2); p.setStyle(Paint.Style.STROKE); p.setPathEffect(s.dash ? new DashPathEffect(new float[]{8 * d, 5 * d}, 0) : null);
            if (s.box) k.drawRect(s.x1, s.y1, s.x2, Math.max(s.y2, s.y1 + 2), p); else k.drawLine(s.x1, s.y1, s.x2, s.y2, p);
            if (s.tag == null) continue;
            float ty = s.y1 - 3 * d; boolean clash = false; for (float u : used) if (Math.abs(u - ty) < 12 * d) clash = true; if (clash) continue; used.add(ty);
            p.setPathEffect(null); p.setStyle(Paint.Style.FILL); p.setTextSize(11 * d); k.drawText(s.tag, s.x2 - p.measureText(s.tag) - 4 * d, ty, p);
        }
        k.restore();
    }
}
