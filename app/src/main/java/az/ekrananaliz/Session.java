package az.ekrananaliz;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Kadrları ardıcıl izləyir, yalnız yeni hadisələri verir. */
final class Session {
    static final class Note { int dir, ago; boolean live; String text; }
    final Reader reader = new Reader();
    int expiry = 3, payout = 80;
    Engine E; List<Candle> candles; String status = ""; boolean ok;
    private List<Candle> prev; private int base, done = -1, bad; private boolean first = true;
    private final Set<String> seen = new HashSet<>(); private final Map<String, Integer> res = new LinkedHashMap<>();
    private List<Note> out;

    void reset() { prev = null; candles = null; base = 0; done = -1; bad = 0; first = true; E = null; ok = false; seen.clear(); res.clear(); }
    int base() { return base; }

    List<Note> feed(int[] px, int w, int h) {
        out = new ArrayList<>(); boolean dark = true;
        for (int i = 0; i < px.length && dark; i += 7) if ((px[i] & 0xF8F8F8) != 0) dark = false;
        if (dark) { ok = false; status = "Ekran qara görünür: tətbiq ekranın oxunmasını bloklayır. Olymp Trade saytını Chrome-da açıb sınayın."; return out; }
        List<Candle> c = reader.read(px, w, h);
        if (c.size() < 30) {
            if (++bad > 1) { ok = false; status = c.isEmpty() ? "Şamlar tanınmadı. Şam qrafiki seçin, panel şamların üstündə olmasın, sahəni daraldın." : "Yalnız " + c.size() + " şam görünür. Qrafiki kiçildin: ən azı 30, yaxşısı 60 şam görünsün."; }
            return out;
        }
        int sh = 0;
        if (prev != null) { sh = Reader.align(prev, c); if (sh < 0) { if (++bad < 3) return out; reset(); sh = 0; } }
        bad = 0; ok = true; base = prev != null ? base + prev.size() + sh - c.size() : 0; prev = candles = c;
        E = new Engine(); int n = c.size() - 1; for (int i = 0; i < n; i++) E.push(c.get(i));
        int lastAbs = base + n - 1;
        if (lastAbs > done) {
            int from = first ? lastAbs - 12 : done;
            for (Engine.Event e : E.ev) if (base + e.i > from) note(e.dir, e.text, false, first ? lastAbs - base - e.i : 0);
            collect(); done = lastAbs; first = false; seen.clear();
        }
        live(c.get(n));
        status = c.size() + " şam oxunur." + (c.size() < 60 ? " 60+ şam daha dəqiq olar." : ""); return out;
    }
    private void note(int dir, String t, boolean live, int ago) { Note n = new Note(); n.dir = dir; n.text = t; n.live = live; n.ago = ago; out.add(n); }
    private void once(String id, int dir, String t) { if (seen.add(id)) note(dir, t + " Şam hələ bağlanmayıb.", true, 0); }
    private void live(Candle k) {
        double px = k.c, a = E.atr, p = E.c.get(E.c.size() - 1).c; Engine.Level r = E.near(px, true), s = E.near(px, false);
        if (r != null && r.p - px < .15 * a) once("r", 0, "Qiymət dirəncə toxunur.");
        if (s != null && px - s.p < .15 * a) once("s", 0, "Qiymət dəstəyə toxunur.");
        for (Engine.Level q : E.levels) if (q.n > 1) {
            if (p <= q.p && px > q.p + .15 * a) once("u", 1, "Qiymət dirənci keçir.");
            if (p >= q.p && px < q.p - .15 * a) once("d", -1, "Qiymət dəstəyin altına keçir.");
        }
        for (Engine.Zone z : E.ob) if (px >= z.lo && px <= z.hi) once("o" + z.dir, 0, "Qiymət " + (z.dir > 0 ? "alış" : "satış") + " order blokunun içindədir.");
        for (Engine.Zone z : E.fvg) if (px >= z.lo && px <= z.hi) once("f" + z.dir, 0, "Qiymət " + (z.dir > 0 ? "alış" : "satış") + " FVG-sinin içindədir.");
    }
    private void collect() {
        for (Engine.Signal s : E.sig) { String id = (base + s.i) + "/" + s.dir; if ((first || base + s.i > done) && !res.containsKey(id)) res.put(id, null); }
        for (Map.Entry<String, Integer> e : res.entrySet()) if (e.getValue() == null) {
            String[] q = e.getKey().split("/"); int i = Integer.parseInt(q[0]) - base;
            if (i >= 0 && i + expiry < E.c.size()) e.setValue((int) Math.signum(E.c.get(i + expiry).c - E.c.get(i).c) * Integer.parseInt(q[1]));
        }
    }
    String stats() {
        int n = 0, w = 0; for (Integer v : res.values()) if (v != null) { n++; if (v > 0) w++; }
        if (n == 0) return "";
        return String.format(Locale.US, "Yoxlama: %d siqnaldan %d-i (%d%%) %d şam sonra düz çıxdı. Zərərsizlik həddi %.1f%%.%s", n, w, Math.round(100.0 * w / n), expiry, 10000.0 / (100 + payout), n < 100 ? " Nümunə azdır." : "");
    }
}
