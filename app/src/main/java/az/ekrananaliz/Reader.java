package az.ekrananaliz;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Ekran piksellərindən şamları çıxarır. Android-dən asılı deyil. */
final class Reader {
    static final int BASE = 10000;
    int[] up, down;          // istifadəçinin seçdiyi rənglər, null olarsa yaşıl/qırmızı
    int gap = 3;             // şam üzərindən keçən nazik xəttin buraxıla bilən qalınlığı
    double pitch;

    private static final class Run { int t, b, c, n; }
    private static final class Seg { int x1, x2, c, t, b; }

    private static int d2(int r, int g, int b, int[] c) { return (r - c[0]) * (r - c[0]) + (g - c[1]) * (g - c[1]) + (b - c[2]) * (b - c[2]); }

    int cls(int p) {
        int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
        if (up != null) { int u = d2(r, g, b, up), n = d2(r, g, b, down); return Math.min(u, n) > 4200 ? 0 : u < n ? 1 : 2; }
        int M = Math.max(r, Math.max(g, b)), m = Math.min(r, Math.min(g, b));
        double d = M - m;
        if (M < 75 || d < .35 * M) return 0;
        double h = M == r ? ((g - b) / d + 6) % 6 : M == g ? (b - r) / d + 2 : (r - g) / d + 4;
        h *= 60;
        return h >= 80 && h <= 185 ? 1 : h >= 335 || h <= 28 ? 2 : 0;
    }

    private static double med(List<Integer> a) { Integer[] s = a.toArray(new Integer[0]); Arrays.sort(s); return s[s.length >> 1]; }

    /** Boş siyahı: qrafik tanınmadı. */
    List<Candle> read(int[] px, int W, int H) {
        List<Candle> none = new ArrayList<>(), out = new ArrayList<>();
        byte[] m = new byte[W * H];
        for (int i = 0; i < m.length; i++) m[i] = (byte) cls(px[i]);
        for (int y = 0; y < H; y++) { int n = 0; for (int x = 0; x < W; x++) if (m[y * W + x] != 0) n++; if (n > W * .5) Arrays.fill(m, y * W, y * W + W, (byte) 0); }
        Run[] cols = new Run[W];
        for (int x = 0; x < W; x++) {
            Run best = null, cur = null; int g = 0;
            for (int y = 0; y < H; y++) {
                int v = m[y * W + x];
                if (v != 0) {
                    if (cur == null || v != cur.c) { if (cur != null && (best == null || cur.n > best.n)) best = cur; cur = new Run(); cur.t = y; cur.c = v; }
                    cur.b = y; cur.n++; g = 0;
                } else if (cur != null && ++g > gap) { if (best == null || cur.n > best.n) best = cur; cur = null; g = 0; }
            }
            if (cur != null && (best == null || cur.n > best.n)) best = cur;
            cols[x] = best;
        }
        List<Seg> seg = new ArrayList<>(); Seg q = null;
        for (int x = 0; x <= W; x++) {
            Run k = x < W ? cols[x] : null;
            if (k != null && q != null && k.c == q.c && k.t <= q.b + 4 && k.b >= q.t - 4) { q.x2 = x; q.t = k.t; q.b = k.b; }
            else {
                if (q != null && q.x2 - q.x1 >= 2) seg.add(q);
                q = null;
                if (k != null) { q = new Seg(); q.x1 = q.x2 = x; q.c = k.c; q.t = k.t; q.b = k.b; }
            }
        }
        if (seg.size() < 8) return none;
        int[] ws = new int[seg.size()]; for (int i = 0; i < ws.length; i++) ws[i] = seg.get(i).x2 - seg.get(i).x1 + 1;
        Arrays.sort(ws); int w0 = ws[(int) Math.floor(ws.length * .4)];
        for (Seg s : seg) {
            int w = s.x2 - s.x1 + 1; if (w < w0 * .55) continue;
            int n = Math.max(1, (int) Math.round((double) w / w0)); if (n > 6) continue;
            for (int j = 0; j < n; j++) {
                int a = (int) Math.round(s.x1 + (double) w * j / n), z = (int) Math.round(s.x1 + (double) w * (j + 1) / n) - 1, cw = z - a + 1, t = H, b = 0;
                double mid = (a + z) / 2.0; List<Integer> T = new ArrayList<>(), B = new ArrayList<>();
                for (int x = a; x <= z; x++) {
                    Run k = cols[x]; if (k == null) continue;
                    t = Math.min(t, k.t); b = Math.max(b, k.b);
                    if (Math.abs(x - mid) > Math.max(.9, cw * .2) && (cw < 5 || (x > a && x < z))) { T.add(k.t); B.add(k.b); }
                }
                if (T.isEmpty()) continue;
                double bt = med(T), bb = med(B); boolean u = s.c == 1;
                out.add(new Candle(mid, BASE - (u ? bb + 1 : bt), BASE - t, BASE - b - 1, BASE - (u ? bt : bb + 1)));
            }
        }
        if (out.size() < 8) return none;
        double[] gp = new double[out.size() - 1]; for (int i = 0; i < gp.length; i++) gp[i] = out.get(i + 1).x - out.get(i).x;
        double[] sg = gp.clone(); Arrays.sort(sg); pitch = sg[sg.length >> 1]; int ok = 0;
        for (double v : gp) if (Math.abs(v / pitch - Math.round(v / pitch)) < .25 && v > pitch * .7) ok++;
        if (ok < .7 * gp.length) return none;
        // Xəttin altında itən nazik şamın yerini doldur ki, sayma sürüşməsin
        List<Candle> full = new ArrayList<>();
        for (int i = 0; i < out.size(); i++) {
            if (i > 0) { Candle a = out.get(i - 1); int miss = (int) Math.round(gp[i - 1] / pitch) - 1;
                if (miss <= 3) for (int j = 1; j <= miss; j++) full.add(new Candle(a.x + pitch * j, a.c, a.c, a.c, a.c)); }
            full.add(out.get(i));
        }
        return full;
    }

    /** Yeni kadrda neçə yeni şam var; -1: qrafik tamam başqadır. */
    static int align(List<Candle> A, List<Candle> B) {
        int bs = -1; double br = -2;
        for (int s = 0; s <= 5; s++) {
            int N = Math.min(40, Math.min(A.size() - 1, B.size() - 1 - s)); if (N < 15) continue;
            double[] X = new double[3 * N], Y = new double[3 * N]; double mx = 0, my = 0;
            for (int q = 1; q <= N; q++) {
                Candle a = A.get(A.size() - 1 - q), b = B.get(B.size() - 1 - s - q); int i = 3 * (q - 1);
                X[i] = a.c; X[i + 1] = a.h; X[i + 2] = a.l; Y[i] = b.c; Y[i + 1] = b.h; Y[i + 2] = b.l;
            }
            for (int i = 0; i < X.length; i++) { mx += X[i] / X.length; my += Y[i] / Y.length; }
            double xy = 0, xx = 0, yy = 0;
            for (int i = 0; i < X.length; i++) { double u = X[i] - mx, v = Y[i] - my; xy += u * v; xx += u * u; yy += v * v; }
            double r = xx > 0 && yy > 0 ? xy / Math.sqrt(xx * yy) : 0;
            if (r > br + 1e-6) { br = r; bs = s; }
        }
        return br > .985 ? bs : -1;
    }
}
