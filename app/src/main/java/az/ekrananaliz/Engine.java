package az.ekrananaliz;

import java.util.ArrayList;
import java.util.List;

/** Texniki analiz qaydaları. Hər şam yalnız keçmişə baxılaraq emal olunur. */
final class Engine {
    static final int K = 3;
    static final class Event { int i, dir; String text; }
    static final class Signal { int i, dir; }
    static final class Swing { int i; double p; boolean broken, swept; }
    static final class Level { double p; int n = 1, first, last, cool; }
    static final class Zone { int i, from, dir, t, r, end; double lo, hi; }
    static final class Line { int i1, i2, dir, cool, broken; double p1, p2; double at(int i) { return p1 + (p2 - p1) * (i - i1) / (i2 - i1); } }
    private static final class Pend { int dir; double p; String name; }
    static final class Verdict { int d; String head, text; }

    final List<Candle> c = new ArrayList<>();
    final List<Swing> hi = new ArrayList<>(), lo = new ArrayList<>();
    final List<Level> levels = new ArrayList<>();
    List<Zone> fvg = new ArrayList<>(), ob = new ArrayList<>();
    final List<Line> lines = new ArrayList<>();
    private List<Pend> pend = new ArrayList<>();
    final List<Event> ev = new ArrayList<>();
    final List<Signal> sig = new ArrayList<>();
    int trend, st; double atr, g, l, rsi = 50;

    private void say(int dir, String text, boolean signal) {
        Event e = new Event(); e.i = c.size() - 1; e.dir = dir; e.text = text; ev.add(e);
        if (!signal || dir == 0) return;
        for (Signal s : sig) if (s.i == e.i && s.dir == dir) return;
        Signal s = new Signal(); s.i = e.i; s.dir = dir; sig.add(s);
    }
    private static String ud(int s) { return s > 0 ? "yuxarı" : "aşağı"; }
    private static <T> T last(List<T> a) { return a.isEmpty() ? null : a.get(a.size() - 1); }

    void push(Candle src) {
        Candle k = new Candle(src.x, src.o, src.h, src.l, src.c); int i = c.size(); Candle p = last(c); c.add(k);
        double tr = p != null ? Math.max(k.h - k.l, Math.max(Math.abs(k.h - p.c), Math.abs(k.l - p.c))) : k.h - k.l;
        atr = i < 14 ? (atr * i + tr) / (i + 1) : (atr * 13 + tr) / 14;
        k.ema = p != null ? p.ema + (k.c - p.ema) * 2 / 51 : k.c;
        if (p != null) { double d = k.c - p.c; g = (g * 13 + Math.max(d, 0)) / 14; l = (l * 13 + Math.max(-d, 0)) / 14; rsi = g + l > 0 ? 100 * g / (g + l) : 50; }
        if (i < 20) return;
        confirm(k); checkLevels(k, p, i); checkLines(k, i); checkZones(ob, true, k, i); checkZones(fvg, false, k, i);
        fvg = trim(fvg, i, 200, 12); ob = trim(ob, i, 300, 10);
        structure(k, i); pivots(i); newFvg(i); patterns(k, p);
    }
    private static List<Zone> trim(List<Zone> a, int i, int age, int max) {
        List<Zone> r = new ArrayList<>(); for (Zone z : a) if (z.end == 0 && i - z.i < age) r.add(z);
        return r.size() > max ? new ArrayList<>(r.subList(r.size() - max, r.size())) : r;
    }
    private void confirm(Candle k) {
        List<Pend> old = pend; pend = new ArrayList<>();
        for (Pend b : old) if (b.dir > 0 ? k.c > b.p : k.c < b.p)
            say(b.dir, b.name + " qırılışı təsdiqləndi: ikinci şam da " + (b.dir > 0 ? "yuxarıda" : "aşağıda") + " bağlandı. " + (b.dir > 0 ? "Yuxarı" : "Aşağı") + " hərəkət davam edə bilər.", true);
        else say(0, b.name + " yalançı qırıldı: qiymət geri qayıtdı.", false);
    }
    private void brk(Level L, int dir, String name, int i) {
        L.cool = i + 6; say(dir, name + " qırıldı, təsdiq gözlənilir.", false);
        Pend b = new Pend(); b.dir = dir; b.p = L.p; b.name = name; pend.add(b);
    }
    private void checkLevels(Candle k, Candle p, int i) {
        double a = atr;
        for (Level L : levels) {
            if (L.n < 2 || i < L.cool) continue;
            if (p.c <= L.p && k.c > L.p + .1 * a) brk(L, 1, "Dirənc", i);
            else if (p.c >= L.p && k.c < L.p - .1 * a) brk(L, -1, "Dəstək", i);
            else if (p.c > L.p && k.l <= L.p + .15 * a && k.c > L.p + .25 * a && k.c > k.o) { L.cool = i + 6; say(1, "Dəstək işlədi: qiymət yuxarı reaksiya verdi.", true); }
            else if (p.c < L.p && k.h >= L.p - .15 * a && k.c < L.p - .25 * a && k.c < k.o) { L.cool = i + 6; say(-1, "Dirənc saxladı: qiymət aşağı reaksiya verdi.", true); }
        }
        levels.removeIf(L -> i - L.last >= 300);
    }
    private void checkLines(Candle k, int i) {
        double a = atr;
        for (Line T : lines) {
            if (T.broken > 0 || i < T.cool) continue;
            double y = T.at(i); int s = T.dir; String nm = s > 0 ? "Yüksələn" : "Enən";
            if ((k.c - y) * s < -.1 * a) { T.broken = i; say(-s, nm + " trend xətti qırıldı: trend zəifləyir.", true); }
            else if ((s > 0 ? k.l <= y + .15 * a : k.h >= y - .15 * a) && (k.c - y) * s > .25 * a && (k.c - k.o) * s > 0) { T.cool = i + 6; say(s, nm + " trend xəttindən reaksiya gəldi: trend qorunur.", true); }
        }
        lines.removeIf(T -> T.broken > 0 && i - T.broken >= 15);
    }
    private void checkZones(List<Zone> arr, boolean block, Candle k, int i) {
        for (Zone z : arr) {
            if (z.end > 0 || i <= z.from) continue;
            int s = z.dir; String zn = (s > 0 ? "Alış " : "Satış ") + (block ? "order bloku" : "FVG-si");
            double edge = s > 0 ? z.hi : z.lo, far = s > 0 ? z.lo : z.hi;
            if ((k.c - far) * s < 0) { z.end = i; say(-s, block ? zn + " pozuldu: " + ud(-s) + " təzyiq arta bilər." : zn + " tam dolduruldu, artıq işləmir.", false); continue; }
            boolean touch = s > 0 ? k.l <= edge : k.h >= edge;
            if (touch && z.t == 0) z.t = i;
            if (touch && z.r == 0 && (k.c - edge) * s > 0 && (k.c - k.o) * s > 0) { z.r = i; say(s, zn + " reaksiya verdi: qiymət " + (s > 0 ? "yuxarı qalxa" : "aşağı gedə") + " bilər.", true); }
            else if (touch && z.t == i) say(0, "Qiymət " + (s > 0 ? "alış " : "satış ") + (block ? "order blokuna" : "FVG-sinə") + " qayıtdı, reaksiya izlənilir.", false);
        }
    }
    private void structure(Candle k, int i) {
        Swing[] w = {last(hi), last(lo)};
        for (int n = 0; n < 2; n++) {
            Swing S = w[n]; int s = n == 0 ? 1 : -1; if (S == null || S.broken) continue;
            if ((k.c - S.p) * s > 0) {
                S.broken = true; boolean ch = st == -s; st = s; String sw = s > 0 ? "son zirvə" : "son dib";
                say(s, ch ? "Struktur dəyişdi (CHoCH): " + sw + " " + ud(s) + " keçildi. " + (s > 0 ? "Düşüş bitib, yüksəliş" : "Yüksəliş bitib, düşüş") + " başlaya bilər."
                        : "Struktur qırılışı (BOS): " + sw + " " + ud(s) + " keçildi. " + (s > 0 ? "Yüksəliş" : "Düşüş") + " davam edir.", true);
                newOb(S.i, i, s);
            } else if (!S.swept && (s > 0 ? k.h > S.p + .05 * atr : k.l < S.p - .05 * atr) && (S.p - k.c) * s > .15 * atr) {
                S.swept = true;
                say(-s, (s > 0 ? "Yuxarı" : "Aşağı") + " likvidlik götürüldü: fitil keçdi, şam geri bağlandı. " + (s > 0 ? "Aşağı" : "Yuxarı") + " dönüş ola bilər.", true);
            }
        }
    }
    private void newOb(int from, int i, int s) {
        int m = from; for (int j = from; j <= i; j++) if (s > 0 ? c.get(j).l < c.get(m).l : c.get(j).h > c.get(m).h) m = j;
        for (int j = Math.min(m + 1, i - 1); j >= Math.max(0, m - 5); j--) {
            Candle q = c.get(j); if ((q.c - q.o) * s >= 0) continue;
            if (q.h - q.l > 2.5 * atr) return;
            for (Zone o : ob) if (o.i == j && o.dir == s) return;
            Zone z = new Zone(); z.i = j; z.from = i; z.lo = q.l; z.hi = q.h; z.dir = s; ob.add(z);
            say(0, (s > 0 ? "Alış" : "Satış") + " order bloku yarandı.", false); return;
        }
    }
    private void pivots(int i) {
        int m = i - K; if (m < K) return; boolean H = true, L = true; Candle q = c.get(m);
        for (int j = m - K; j <= i; j++) {
            if (j == m) continue; Candle x = c.get(j);
            if (x.h > q.h || (x.h == q.h && j < m)) H = false;
            if (x.l < q.l || (x.l == q.l && j < m)) L = false;
        }
        if (H) { swing(hi, m, q.h); level(q.h, m); newLine(hi, -1, i); }
        if (L) { swing(lo, m, q.l); level(q.l, m); newLine(lo, 1, i); }
        int h = hi.size(), n = lo.size(); if (!(H || L) || h < 2 || n < 2) return;
        double h1 = hi.get(h - 2).p, h2 = hi.get(h - 1).p, l1 = lo.get(n - 2).p, l2 = lo.get(n - 1).p;
        int t = h2 > h1 && l2 > l1 ? 1 : h2 < h1 && l2 < l1 ? -1 : 0;
        if (t != trend) { trend = t; say(t, t > 0 ? "Trend yuxarıdır: zirvələr və diblər yüksəlir." : t < 0 ? "Trend aşağıdır: zirvələr və diblər enir." : "Trend aydın deyil: bazar yan gedir.", false); }
    }
    private static void swing(List<Swing> a, int i, double p) { Swing s = new Swing(); s.i = i; s.p = p; a.add(s); }
    private void level(double p, int m) {
        for (Level L : levels) if (Math.abs(L.p - p) < .4 * atr) {
            L.p = (L.p * L.n + p) / (L.n + 1); L.n++; L.last = m;
            if (L.n == 2) say(0, (L.p > last(c).c ? "Dirənc" : "Dəstək") + " çəkildi (2 toxunuş).", false);
            return;
        }
        Level L = new Level(); L.p = p; L.first = L.last = m; levels.add(L);
    }
    private void newLine(List<Swing> arr, int s, int i) {
        if (arr.size() < 2) return; Swing A = arr.get(arr.size() - 2), B = arr.get(arr.size() - 1);
        if ((B.p - A.p) * s <= 0 || B.i - A.i < 5) return;
        Line T = new Line(); T.i1 = A.i; T.p1 = A.p; T.i2 = B.i; T.p2 = B.p; T.dir = s;
        for (int j = A.i; j <= i; j++) if ((c.get(j).c - T.at(j)) * s < 0) return;
        lines.removeIf(x -> x.dir == s); lines.add(T); say(0, (s > 0 ? "Yüksələn" : "Enən") + " trend xətti çəkildi.", false);
    }
    private void newFvg(int i) {
        Candle A = c.get(i - 2), B = c.get(i); Zone z = new Zone(); z.i = i - 1; z.from = i;
        if (B.l - A.h > .3 * atr) { z.lo = A.h; z.hi = B.l; z.dir = 1; } else if (A.l - B.h > .3 * atr) { z.lo = B.h; z.hi = A.l; z.dir = -1; } else return;
        fvg.add(z); say(0, (z.dir > 0 ? "Alış" : "Satış") + " FVG-si yarandı. Qiymət bura qayıda bilər.", false);
    }
    private void patterns(Candle k, Candle p) {
        double a = atr, b = Math.abs(k.c - k.o), r = k.h - k.l; if (r < .8 * a) return;
        int s = (int) Math.signum(k.c - k.o); double up = k.h - Math.max(k.o, k.c), dn = Math.min(k.o, k.c) - k.l;
        if (s != 0 && (p.c - p.o) * s < 0 && b > Math.abs(p.c - p.o) && b > .7 * a && (k.c - p.o) * s > 0) say(s, (s > 0 ? "Alıcı" : "Satıcı") + " udma şamı yarandı.", false);
        else if (dn > .6 * r && up < .2 * r) say(1, "Uzun aşağı fitilli şam: alıcılar aşağını qəbul etmədi.", false);
        else if (up > .6 * r && dn < .2 * r) say(-1, "Uzun yuxarı fitilli şam: satıcılar yuxarını qəbul etmədi.", false);
    }
    Level near(double px, boolean above) {
        Level b = null;
        for (Level L : levels) if (L.n > 1 && (above ? L.p > px : L.p <= px) && (b == null || (above ? L.p < b.p : L.p > b.p))) b = L;
        return b;
    }
    Verdict verdict(double px) {
        int i = c.size() - 1, x = trend * 2 + st * 2; Level r = near(px, true), s = near(px, false);
        x += (int) Math.signum(px - c.get(i).ema); x += rsi > 55 ? 1 : rsi < 45 ? -1 : 0;
        Signal q = last(sig); if (q != null && i - q.i <= 5) x += q.dir * 2;
        if (r != null && r.p - px < .5 * atr) x--; if (s != null && px - s.p < .5 * atr) x++;
        Verdict v = new Verdict(); v.d = x >= 4 ? 1 : x <= -4 ? -1 : 0; Swing H = last(hi), L = last(lo);
        StringBuilder t = new StringBuilder(trend > 0 ? "Trend yuxarı." : trend < 0 ? "Trend aşağı." : "Trend yan.");
        if (v.d > 0) { if (r != null) t.append(" Növbəti maneə: dirənc."); if (L != null) t.append(L.p < px ? " Son dibin altında bağlanış bu ssenarini pozar." : " Qiymət son dibin altındadır, ssenari zəifləyib."); }
        else if (v.d < 0) { if (s != null) t.append(" Növbəti maneə: dəstək."); if (H != null) t.append(H.p > px ? " Son zirvənin üstündə bağlanış bu ssenarini pozar." : " Qiymət son zirvənin üstündədir, ssenari zəifləyib."); }
        else t.append(" Qırılışı gözləmək daha aydındır.");
        t.append(" RSI ").append(Math.round(rsi)).append('.');
        v.head = v.d > 0 ? "↑ Yüksəliş davam edə bilər" : v.d < 0 ? "↓ Düşüş davam edə bilər" : "→ Siqnallar qarışıqdır"; v.text = t.toString(); return v;
    }
}
