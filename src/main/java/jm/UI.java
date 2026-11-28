package jm;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Большая карта (J): боковые кнопки, настройки, рисование, метки, 3D, призрак, галерея. */
public class UI extends Screen {
    static final int[][] ZL = {{16, 3}, {8, 3}, {4, 3}, {2, 3}, {1, 3}, {1, 5}, {1, 8}};
    static final int[] PRESET = {0xFFFFFF, 0x000000, 0xFF3B30, 0xFF9500, 0xFFD60A, 0x34C759, 0x00C7BE, 0x32ADE6,
            0x007AFF, 0x5856D6, 0xAF52DE, 0xFF2D55, 0x8E5A2B, 0x8E8E93, 0xE8D9B0, 0x1C3D2E};
    static final String[] TIPS = {"Настройки", "Метка", "Карандаш", "Расстояние", "Путь (стрелки)", "Призрак", "Форма миникарты", "Скриншоты"};

    GuiGraphicsExtractor g;
    Minecraft mcx;
    double cwx, cwz;
    int zi = 4;
    float tilt;
    double yaw;
    boolean lmb, rmb, both, moved, pressMap;
    double pressX, pressY;
    int mx, my, tool;
    boolean ghost, kw, ka, ks, kd, kshift;
    double gx, gz;
    long lastNs = System.nanoTime();
    boolean pSet, pGal, pick;
    int selShot = -1, gpage;
    String tip = "";

    // сетка 2D
    int[] gc = new int[0], gHt = new int[0];
    int gw, gH, gox, goz, gstep, gver = -1, gtype = -1;
    long gtick = -99;
    boolean gdirty = true;
    // 3D
    final int N3 = 48;
    int[] c3 = new int[N3 * N3], h3 = new int[N3 * N3], order = new int[N3 * N3];
    int o3x = Integer.MIN_VALUE, o3z, s3, v3 = -1, hBase;
    long t3 = -99;
    double lastYaw = Double.NaN;

    // палитра
    int penRGB = 0xFF4040, tab, brush = 1;
    float hh, ss = 1, vv = 1;
    boolean eraser;
    int svx, svy, hux, huy, cvx, cvy, dragId;
    double lpx = Double.NaN, lpz;

    // редактор метки
    Data.Marker ed, hov;
    boolean iconDraw;
    final Field fName = new Field(24), fDesc = new Field(80);

    // измерение
    boolean mA;
    double ax, az;
    final ArrayList<double[]> segs = new ArrayList<>();

    final ArrayList<int[]> hot = new ArrayList<>();

    static final class Field { String s = ""; boolean f; final int max; Field(int m) { max = m; } }

    public UI() {
        super(Component.literal(""));
        Minecraft m = Minecraft.getInstance();
        cwx = m.player.getX();
        cwz = m.player.getZ();
        Data.syncShots(m);
    }

    public boolean isPauseScreen() { return false; }

    public void onClose() {
        Cfg.save();
        Data.saveAll(true);
        super.onClose();
    }

    // ------------------------------------------------------------------ helpers
    void hot(int x, int y, int w, int h, int id, int arg) { hot.add(new int[]{x, y, w, h, id, arg}); }
    void txt(String s, int x, int y, int c) { g.text(this.font, s, x, y, c, true); }
    void rect(int x, int y, int w, int h, int c) { g.fill(x, y, x + w, y + h, c); }
    boolean in(int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    void panel(int x, int y, int w, int h) { rect(x, y, w, h, 0xEE12151A); g.outline(x, y, w, h, 0xFF2A2F38); hot(x, y, w, h, 0, 0); }

    void btn(int x, int y, int w, int h, String s, int id, int arg, boolean on) {
        boolean hv = in(x, y, w, h);
        rect(x, y, w, h, on ? 0xFF2D6CDF : hv ? 0xFF3A3F47 : 0xFF23272E);
        g.outline(x, y, w, h, 0xFF000000);
        txt(s, x + (w - font.width(s)) / 2, y + (h - 8) / 2, 0xFFFFFFFF);
        hot(x, y, w, h, id, arg);
    }

    void field(Field f, int x, int y, int w, int idx) {
        rect(x, y, w, 14, 0xFF0B0D10);
        g.outline(x, y, w, 14, f.f ? 0xFF2D6CDF : 0xFF3A3F47);
        String s = f.s;
        while (font.width(s) > w - 8) s = s.substring(1);
        txt(s + (f.f && (System.currentTimeMillis() / 500) % 2 == 0 ? "_" : ""), x + 4, y + 3, 0xFFFFFFFF);
        hot(x, y, w, 14, 9, idx);
    }

    double ppb() { return (double) ZL[zi][1] / ZL[zi][0]; }
    double sx2w(double x) { return cwx + (x - width / 2.0) / ppb(); }
    double sy2w(double y) { return cwz + (y - height / 2.0) / ppb(); }
    int w2sx(double wx) { return (int) Math.round((wx - cwx) * ppb() + width / 2.0); }
    int w2sy(double wz) { return (int) Math.round((wz - cwz) * ppb() + height / 2.0); }

    void line(int x1, int y1, int x2, int y2, int c) {
        int dx = x2 - x1, dy = y2 - y1, n = Math.max(Math.abs(dx), Math.abs(dy));
        if (n == 0 || n > 3000) return;
        for (int i = 0; i <= n; i += 2) { int x = x1 + dx * i / n, y = y1 + dy * i / n; g.fill(x, y, x + 1, y + 1, c); }
    }

    // ------------------------------------------------------------------ render
    public void extractRenderState(GuiGraphicsExtractor gr, int mouseX, int mouseY, float pt) {
        try { draw(gr, mouseX, mouseY); } catch (Throwable t) { Jm.err("screen", t); }
    }

    void draw(GuiGraphicsExtractor gr, int mouseX, int mouseY) {
        g = gr; mx = mouseX; my = mouseY; hot.clear(); tip = "";
        mcx = this.minecraft;
        if (mcx == null || mcx.player == null) return;
        long ns = System.nanoTime();
        float dt = Math.min(0.1f, (ns - lastNs) / 1e9f);
        lastNs = ns;
        if (ghost) {
            double sp = (kshift ? 70 : 25) * dt / Math.max(0.3, ppb() * 2);
            sp = (kshift ? 60 : 22) * dt * (zi < 3 ? 3 : 1);
            if (kw) gz -= sp; if (ks) gz += sp; if (ka) gx -= sp; if (kd) gx += sp;
            cwx = gx; cwz = gz;
        }
        rect(0, 0, width, height, 0xFF0A0C0F);
        hov = null;
        if (pGal) { gallery(); return; }
        if (tilt >= 0.03f) render3D(); else render2D();
        sidebar();
        if (pSet) settings();
        if (tool == 2) palette(30, 4, true);
        if (ed != null) editor();
        tooltip();
        status();
    }

    void render2D() {
        int step = ZL[zi][0], cp = ZL[zi][1];
        double ppb = ppb();
        int gw2 = width / cp + 3, gh2 = height / cp + 3;
        int ox = Math.floorDiv((int) Math.floor(cwx - width / (2 * ppb)), step) * step;
        int oz = Math.floorDiv((int) Math.floor(cwz - height / (2 * ppb)), step) * step;
        if (gdirty || ox != gox || oz != goz || gw2 != gw || gh2 != gH || step != gstep || Cfg.type != gtype
                || (Data.version != gver && Data.tickNo - gtick >= 8)) {
            gw = gw2; gH = gh2;
            if (gc.length < gw * gH) { gc = new int[gw * gH]; gHt = new int[gw * gH]; }
            Data.build(ox, oz, gw, gH, step, gc, gHt, Cfg.type, 255);
            gox = ox; goz = oz; gstep = step; gver = Data.version; gtick = Data.tickNo; gtype = Cfg.type; gdirty = false;
        }
        int offX = (int) Math.round((ox - cwx) * ppb + width / 2.0), offY = (int) Math.round((oz - cwz) * ppb + height / 2.0);
        for (int j = 0; j < gH; j++) {
            int y0 = offY + j * cp;
            if (y0 + cp < 0 || y0 > height) continue;
            int i = 0;
            while (i < gw) {
                int c = gc[j * gw + i], k = i + 1;
                while (k < gw && gc[j * gw + k] == c) k++;
                int x0 = offX + i * cp, x1 = offX + k * cp;
                if (x1 > 0 && x0 < width) g.fill(Math.max(0, x0), y0, Math.min(width, x1), y0 + cp, c);
                i = k;
            }
        }
        // путь
        ArrayList<int[]> path = Fx.path;
        if (path != null) for (int[] n : path) {
            int sx = w2sx(n[0] + 0.5), sy = w2sy(n[2] + 0.5);
            if (sx > 0 && sy > 0 && sx < width && sy < height) rect(sx - 1, sy - 1, 3, 3, 0xFF21E6C1);
        }
        // измерение
        for (double[] s : segs) segLine(s[0], s[1], s[2], s[3]);
        if (mA && tool == 3) segLine(ax, az, sx2w(mx), sy2w(my));
        // метки
        for (Data.Marker m : Data.marks) {
            if (!m.dim.equals(Data.dim)) continue;
            int sx = w2sx(m.x + 0.5), sy = w2sy(m.z + 0.5);
            if (sx < -10 || sy < -10 || sx > width + 10 || sy > height + 10) continue;
            Fx.icon(g, m, sx - 8, sy - 8, 16);
            if (Cfg.labels && ppb >= 0.5) txt(m.name, sx - font.width(m.name) / 2, sy + 10, 0xFFFFFFFF);
            if (Math.abs(sx - mx) <= 8 && Math.abs(sy - my) <= 8) hov = m;
        }
        // мобы
        for (double[] mb : Fx.mobs) {
            int sx = w2sx(mb[0]), sy = w2sy(mb[1]);
            if (sx < 0 || sy < 0 || sx > width || sy > height) continue;
            rect(sx - 3, sy - 3, 6, 6, 0xFF000000);
            rect(sx - 2, sy - 2, 4, 4, (int) mb[2]);
        }
        // призрак и игрок
        if (ghost) {
            int sx = w2sx(gx), sy = w2sy(gz);
            Fx.bits(g, Fx.GHOST, sx - 8, sy - 8, 2, 0xCCFFFFFF, true);
        }
        playerIcon(w2sx(mcx.player.getX()), w2sy(mcx.player.getZ()));
    }

    void playerIcon(int sx, int sy) {
        double yw = Math.toRadians(mcx.player.getYRot());
        int tx = sx + (int) Math.round(-Math.sin(yw) * 8), tz = sy + (int) Math.round(Math.cos(yw) * 8);
        rect(sx - 4, sy - 4, 8, 8, 0xFF000000);
        rect(sx - 3, sy - 3, 6, 6, 0xFFFFFFFF);
        rect(tx - 2, tz - 2, 4, 4, 0xFFFF3030);
    }

    void segLine(double x1, double z1, double x2, double z2) {
        int a = w2sx(x1), b = w2sy(z1), c = w2sx(x2), d = w2sy(z2);
        line(a, b, c, d, 0xFFFFE066);
        rect(a - 2, b - 2, 4, 4, 0xFFFFE066); rect(c - 2, d - 2, 4, 4, 0xFFFFE066);
        String s = Math.round(Math.hypot(x2 - x1, z2 - z1)) + " бл.";
        txt(s, (a + c) / 2 - font.width(s) / 2, (b + d) / 2 - 11, 0xFFFFFFFF);
    }

    void render3D() {
        int n = N3, step = ZL[zi][0], cp = ZL[zi][1] + 3;
        int ox = Math.floorDiv((int) Math.floor(cwx), step) * step - (n / 2) * step;
        int oz = Math.floorDiv((int) Math.floor(cwz), step) * step - (n / 2) * step;
        if (gdirty || ox != o3x || oz != o3z || step != s3 || Cfg.type != gtype || (Data.version != v3 && Data.tickNo - t3 >= 8)) {
            Data.build(ox, oz, n, n, step, c3, h3, Cfg.type, 255);
            o3x = ox; o3z = oz; s3 = step; v3 = Data.version; t3 = Data.tickNo; gtype = Cfg.type; gdirty = false; gstep = -1;
            hBase = Integer.MAX_VALUE;
            for (int h : h3) if (h != Data.NOH && h < hBase) hBase = h;
            if (hBase == Integer.MAX_VALUE) hBase = 0;
        }
        double a = tilt * 1.2, ca = Math.cos(a), sa = Math.sin(a), cy = Math.cos(yaw), sy = Math.sin(yaw);
        if (lastYaw != yaw || order[0] == order[1]) {
            long[] keys = new long[n * n];
            for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
                double u = i - n / 2.0, v = j - n / 2.0, rv = u * sy + v * cy;
                keys[j * n + i] = ((long) Math.round((rv + 100) * 1000) << 16) | (j * n + i);
            }
            Arrays.sort(keys);
            for (int q = 0; q < keys.length; q++) order[q] = (int) (keys[q] & 0xFFFF);
            lastYaw = yaw;
        }
        int hc = h3[(n / 2) * n + n / 2];
        if (hc == Data.NOH) hc = hBase;
        double hs = cp / (double) step * sa * 0.8;
        int fi = (int) Math.round(sy), fj = (int) Math.round(cy);
        for (int q = 0; q < n * n; q++) {
            int idx = order[q], h = h3[idx];
            if (h == Data.NOH) continue;
            int c = c3[idx], i = idx % n, j = idx / n;
            double u = (ox + i * step - cwx) / step + 0.5, v = (oz + j * step - cwz) / step + 0.5;
            double ru = u * cy - v * sy, rv = u * sy + v * cy;
            double px = width / 2.0 + ru * cp, py = height / 2.0 + rv * cp * ca - (h - hc) * hs;
            int x0 = (int) Math.round(px - cp / 2.0), y0 = (int) Math.round(py - cp * ca / 2.0);
            int tw = cp + 1, th = (int) Math.ceil(cp * ca) + 1;
            int ni = i + fi, nj = j + fj, nh = hBase;
            if (ni >= 0 && nj >= 0 && ni < n && nj < n && h3[nj * n + ni] != Data.NOH) nh = h3[nj * n + ni];
            int side = (int) Math.min(60, Math.max(0, (h - nh) * hs));
            if (side > 0) {
                int dk = (0xFF << 24) | (((c >> 16 & 255) * 65 / 100) << 16) | (((c >> 8 & 255) * 65 / 100) << 8) | ((c & 255) * 65 / 100);
                g.fill(x0, y0 + th, x0 + tw, y0 + th + side, dk);
            }
            g.fill(x0, y0, x0 + tw, y0 + th, c);
        }
        // игрок
        double u = (mcx.player.getX() - cwx) / step, v = (mcx.player.getZ() - cwz) / step;
        double ru = u * cy - v * sy, rv = u * sy + v * cy;
        int px = (int) (width / 2.0 + ru * cp), py = (int) (height / 2.0 + rv * cp * ca - (mcx.player.getY() - hc) * hs);
        rect(px - 3, py - 8, 6, 8, 0xFF000000); rect(px - 2, py - 7, 4, 6, 0xFFFF3030);
        txt("3D: зажми ЛКМ+ПКМ и тяни вверх — вернуться в 2D, влево/вправо — поворот", 34, height - 24, 0xCCFFFFFF);
    }

    // ------------------------------------------------------------------ боковые кнопки
    void sidebar() {
        for (int i = 0; i < 8; i++) {
            int x = 4, y = 4 + i * 24;
            boolean on = (i >= 1 && i <= 4 && tool == i) || (i == 0 && pSet) || (i == 5 && ghost);
            boolean hv = in(x, y, 20, 20);
            rect(x, y, 20, 20, on ? 0xFF2D6CDF : hv ? 0xEE3A3F47 : 0xEE1B1E24);
            g.outline(x, y, 20, 20, 0xFF000000);
            switch (i) {
                case 0: Fx.bits(g, Fx.GEAR, x + 2, y + 2, 2, 0xFFFFFFFF, false); break;
                case 1: Fx.bits(g, Fx.PIN, x + 2, y + 2, 2, 0xFFFFC843, false); break;
                case 2: Fx.bits(g, Fx.PENCIL, x + 2, y + 2, 2, 0xFFFFFFFF, false); break;
                case 3: Fx.bits(g, Fx.RULER, x + 2, y + 2, 2, 0xFFFFE066, false); break;
                case 4: Fx.bits(g, Fx.GO, x + 2, y + 2, 2, 0xFF21E6C1, false); break;
                case 5: Fx.bits(g, Fx.GHOST, x + 2, y + 2, 2, 0xFFDDDDFF, false); break;
                case 6:
                    if (Cfg.shape == 0) rect(x + 4, y + 4, 12, 12, 0xFFFFFFFF);
                    else if (Cfg.shape == 1) { rect(x + 7, y + 4, 6, 12, 0xFFFFFFFF); rect(x + 5, y + 6, 10, 8, 0xFFFFFFFF); rect(x + 4, y + 8, 12, 4, 0xFFFFFFFF); }
                    else rect(x + 3, y + 6, 14, 8, 0xFFFFFFFF);
                    break;
                default: Fx.bits(g, Fx.CAM, x + 2, y + 2, 2, 0xFFFFFFFF, false);
            }
            hot(x, y, 20, 20, 1, i);
            if (hv) tip = TIPS[i];
        }
    }

    void settings() {
        int x = 30, y = 4, w = 210, h = 20 + Cfg.NAMES.length * 14 + 4;
        panel(x, y, w, h);
        txt("Настройки (ЛКМ/ПКМ — менять)", x + 6, y + 5, 0xFFFFFFFF);
        for (int i = 0; i < Cfg.NAMES.length; i++) {
            int ry = y + 18 + i * 14;
            if (in(x + 2, ry, w - 4, 14)) rect(x + 2, ry, w - 4, 14, 0x55FFFFFF);
            txt(Cfg.NAMES[i], x + 6, ry + 3, 0xFFDDDDDD);
            String v = Cfg.val(i);
            txt(v, x + w - 6 - font.width(v), ry + 3, 0xFF8AB4FF);
            hot(x + 2, ry, w - 4, 14, 2, i);
        }
    }

    // ------------------------------------------------------------------ палитра
    int palette(int x, int y, boolean brushRow) {
        int w = 150, h = 4 + 14 + 4 + 76 + 4 + (brushRow ? 22 : 0);
        panel(x, y, w, h);
        btn(x + 4, y + 4, 70, 14, "Палитра", 5, 0, tab == 0);
        btn(x + 76, y + 4, 70, 14, "Свой цвет", 5, 1, tab == 1);
        int cy = y + 22;
        if (tab == 0) {
            for (int i = 0; i < 16; i++) {
                int sx = x + 4 + (i % 4) * 18, sy = cy + (i / 4) * 18;
                rect(sx, sy, 16, 16, 0xFF000000 | PRESET[i]);
                g.outline(sx, sy, 16, 16, penRGB == PRESET[i] ? 0xFFFFFFFF : 0xFF000000);
                hot(sx, sy, 16, 16, 8, PRESET[i]);
            }
            rect(x + 84, cy, 62, 62, 0xFF000000 | penRGB);
            g.outline(x + 84, cy, 62, 62, 0xFFFFFFFF);
        } else {
            svx = x + 4; svy = cy; hux = x + 108; huy = cy;
            for (int j = 0; j < 18; j++) for (int i = 0; i < 25; i++)
                rect(svx + i * 4, svy + j * 4, 4, 4, 0xFF000000 | Mth.hsvToRgb(hh, i / 24f, 1f - j / 17f));
            for (int j = 0; j < 18; j++) rect(hux, huy + j * 4, 16, 4, 0xFF000000 | Mth.hsvToRgb(j / 18f, 1f, 1f));
            g.outline(svx + (int) (ss * 96) - 2, svy + (int) ((1 - vv) * 68) - 2, 5, 5, 0xFFFFFFFF);
            g.outline(hux - 1, huy + (int) (hh * 72) - 1, 18, 3, 0xFFFFFFFF);
            rect(x + 128, cy, 18, 18, 0xFF000000 | penRGB);
            g.outline(x + 128, cy, 18, 18, 0xFFFFFFFF);
            hot(svx, svy, 100, 72, 6, 0);
            hot(hux, huy, 16, 72, 7, 0);
        }
        if (brushRow) {
            int by = y + h - 20;
            txt("Кисть", x + 6, by + 5, 0xFFDDDDDD);
            btn(x + 40, by, 14, 14, "-", 12, -1, false);
            txt("" + brush, x + 60, by + 3, 0xFFFFFFFF);
            btn(x + 72, by, 14, 14, "+", 12, 1, false);
            btn(x + 92, by, 54, 14, "Ластик", 14, 0, eraser);
        }
        return h;
    }

    void setPen(int rgb) {
        penRGB = rgb & 0xFFFFFF;
        float[] hsv = new float[3];
        java.awt.Color.RGBtoHSB(penRGB >> 16 & 255, penRGB >> 8 & 255, penRGB & 255, hsv);
        hh = hsv[0] >= 1f ? 0.99f : hsv[0]; ss = hsv[1]; vv = hsv[2];
    }

    void updateDrag(double x, double y) {
        if (dragId == 6) { ss = Mth.clamp((float) (x - svx) / 96f, 0f, 1f); vv = 1f - Mth.clamp((float) (y - svy) / 68f, 0f, 1f); penRGB = Mth.hsvToRgb(hh, ss, vv) & 0xFFFFFF; eraser = false; }
        else if (dragId == 7) { hh = Mth.clamp((float) (y - huy) / 72f, 0f, 0.99f); penRGB = Mth.hsvToRgb(hh, ss, vv) & 0xFFFFFF; eraser = false; }
        else if (dragId == 13 && ed != null) {
            int cx = (int) Math.floor((x - cvx) / 6), cy = (int) Math.floor((y - cvy) / 6);
            if (cx >= 0 && cy >= 0 && cx < 16 && cy < 16) {
                if (ed.pix == null) ed.pix = new int[256];
                ed.pix[cy * 16 + cx] = eraser ? 0 : (0xFF000000 | penRGB);
                Data.dirtyMarks = true;
            }
        }
    }

    // ------------------------------------------------------------------ редактор метки
    void editor() {
        int w = 206, x = width - w - 6, y = 4, h = 252;
        panel(x, y, w, h);
        txt("Метка  " + ed.x + " " + ed.y + " " + ed.z, x + 6, y + 5, 0xFFFFFFFF);
        Fx.icon(g, ed, x + w - 30, y + 2, 24);
        txt("Название", x + 6, y + 18, 0xFF9AA0A8);
        field(fName, x + 6, y + 28, w - 12, 0);
        txt("Описание", x + 6, y + 44, 0xFF9AA0A8);
        field(fDesc, x + 6, y + 54, w - 12, 1);
        for (int i = 0; i < Fx.IC.length; i++) {
            int sx = x + 6 + (i % 9) * 22, sy = y + 72 + (i / 9) * 22;
            boolean sel = ed.pix == null && ed.icon == i;
            rect(sx, sy, 20, 20, sel ? 0xFF2D6CDF : in(sx, sy, 20, 20) ? 0xFF3A3F47 : 0xFF23272E);
            Fx.bits(g, Fx.IC[i], sx + 2, sy + 2, 2, 0xFF000000 | ed.color, true);
            hot(sx, sy, 20, 20, 3, i);
        }
        int[] cols = {0xFFD84A, 0xFF5A4F, 0xFF9F43, 0x4CD964, 0x2EC4B6, 0x4DA3FF, 0x8E7CFF, 0xFF6EC7, 0xFFFFFF, 0xB0B0B0, 0x8E5A2B, 0x202020};
        for (int i = 0; i < cols.length; i++) {
            int sx = x + 6 + i * 16, sy = y + 140;
            rect(sx, sy, 14, 14, 0xFF000000 | cols[i]);
            g.outline(sx, sy, 14, 14, ed.color == cols[i] ? 0xFFFFFFFF : 0xFF000000);
            hot(sx, sy, 14, 14, 4, cols[i]);
        }
        btn(x + 6, y + 160, 98, 16, iconDraw ? "Рисую значок…" : "Свой значок", 10, 4, iconDraw);
        btn(x + 108, y + 160, 92, 16, "Сброс значка", 10, 6, false);
        String ph = ed.photo.isEmpty() ? "нет" : ed.photo;
        if (ph.length() > 22) ph = ph.substring(0, 22);
        txt("Фото: " + ph, x + 6, y + 182, 0xFFDDDDDD);
        btn(x + 6, y + 194, 98, 16, "Выбрать фото", 10, 5, false);
        btn(x + 108, y + 194, 92, 16, "Убрать фото", 10, 7, false);
        btn(x + 6, y + 214, 98, 16, "Маяк: " + (ed.beacon ? "вкл" : "выкл"), 10, 3, ed.beacon);
        btn(x + 108, y + 214, 92, 16, "Идти сюда", 10, 2, false);
        btn(x + 6, y + 234, 98, 14, "Удалить", 10, 0, false);
        btn(x + 108, y + 234, 92, 14, "Готово", 10, 1, false);
        if (iconDraw) {
            int px = x - 156;
            int ph2 = palette(px, 4, false);
            int cx = px, cy = 4 + ph2 + 4;
            panel(cx, cy, 150, 118);
            cvx = cx + 27; cvy = cy + 4;
            for (int j = 0; j < 16; j++) for (int i = 0; i < 16; i++) {
                int c = ed.pix == null ? 0 : ed.pix[j * 16 + i];
                rect(cvx + i * 6, cvy + j * 6, 6, 6, (c >>> 24) != 0 ? c : (((i + j) & 1) == 0 ? 0xFF2B2F36 : 0xFF23262C));
            }
            hot(cvx, cvy, 96, 96, 13, 0);
            btn(cx + 4, cy + 102, 142, 12, eraser ? "Ластик: вкл" : "Ластик: выкл", 14, 0, eraser);
        }
    }

    void openEditor(Data.Marker m) {
        ed = m; fName.s = m.name; fDesc.s = m.desc; fName.f = fDesc.f = false;
        iconDraw = false; pSet = false;
    }

    void closeEditor() { ed = null; iconDraw = false; fName.f = fDesc.f = false; Data.saveAll(true); }

    void addMarker(int x, int z) {
        Data.Marker m = new Data.Marker();
        m.x = x; m.z = z;
        int h = Data.height(x, z);
        m.y = h == Data.NOH ? (int) Math.floor(mcx.player.getY()) : h + 1;
        m.dim = Data.dim;
        m.name = "Метка " + (Data.marks.size() + 1);
        Data.marks.add(m);
        Data.dirtyMarks = true;
        openEditor(m);
    }

    // ------------------------------------------------------------------ галерея
    void gallery() {
        rect(0, 0, width, height, 0xF0101216);
        txt("Скриншоты (F2 — копируются сюда автоматически)", 12, 8, 0xFFFFFFFF);
        List<String> sh = Data.shots;
        int per = 8, pages = Math.max(1, (sh.size() + per - 1) / per);
        gpage = Math.max(0, Math.min(pages - 1, gpage));
        for (int k = 0; k < per; k++) {
            int idx = gpage * per + k;
            if (idx >= sh.size()) break;
            int x = 12 + (k % 4) * 104, y = 28 + (k / 4) * 70;
            int[] t = Fx.thumb(sh.get(idx));
            rect(x - 1, y - 1, 98, 56, idx == selShot ? 0xFF2D6CDF : 0xFF000000);
            if (t != null) Fx.drawThumb(g, t, x, y, 3, 3); else txt("…", x + 40, y + 22, 0xFFFFFFFF);
            hot(x, y, 96, 54, 11, idx);
        }
        txt("Стр. " + (gpage + 1) + "/" + pages + "  (всего: " + sh.size() + ")", 12, 28 + 2 * 70 + 4, 0xFFAAAAAA);
        btn(12, 28 + 2 * 70 + 18, 40, 14, "<", 16, -1, false);
        btn(56, 28 + 2 * 70 + 18, 40, 14, ">", 16, 1, false);
        btn(100, 28 + 2 * 70 + 18, 70, 14, "Закрыть", 15, 0, false);
        int px = 12 + 4 * 104 + 10;
        if (selShot >= 0 && selShot < sh.size()) {
            int[] t = Fx.thumb(sh.get(selShot));
            int cell = (width - px - 8) >= 192 ? 2 : 1;
            if (t != null) Fx.drawThumb(g, t, px, 28, 1, cell);
            txt(sh.get(selShot), px, 28 + 54 * cell + 4, 0xFFAAAAAA);
            if (ed != null) btn(px, 28 + 54 * cell + 18, 120, 14, "Прикрепить к метке", 17, 0, false);
        }
        if (pick) txt("Выбери скриншот для метки", 12, height - 14, 0xFFFFE066);
    }

    // ------------------------------------------------------------------ подсказки
    void tooltip() {
        if (!tip.isEmpty()) {
            int w = font.width(tip) + 8;
            rect(mx + 10, my + 4, w, 14, 0xEE000000);
            txt(tip, mx + 14, my + 7, 0xFFFFFFFF);
            return;
        }
        if (hov == null || tilt >= 0.03f || in(width - 212, 0, 212, 260) && ed != null) return;
        Data.Marker m = hov;
        ArrayList<String> lines = new ArrayList<>();
        String d = m.desc;
        while (d.length() > 28) { lines.add(d.substring(0, 28)); d = d.substring(28); }
        if (!d.isEmpty()) lines.add(d);
        int dist = (int) Math.hypot(m.x + 0.5 - mcx.player.getX(), m.z + 0.5 - mcx.player.getZ());
        int[] th = m.photo.isEmpty() ? null : Fx.thumb(m.photo);
        int w = Math.max(font.width(m.name), 150) + 10, h = 24 + lines.size() * 10 + (m.photo.isEmpty() ? 0 : 50);
        int x = Math.min(mx + 12, width - w - 4), y = Math.min(my + 12, height - h - 4);
        rect(x, y, w, h, 0xEE0E1014);
        g.outline(x, y, w, h, 0xFF2A2F38);
        txt(m.name, x + 5, y + 4, 0xFFFFFFFF);
        txt(m.x + " " + m.y + " " + m.z + "  (" + dist + " бл.)", x + 5, y + 14, 0x66FFFFFF);
        for (int i = 0; i < lines.size(); i++) txt(lines.get(i), x + 5, y + 25 + i * 10, 0x88FFFFFF);
        if (th != null) Fx.drawThumb(g, th, x + 5, y + 26 + lines.size() * 10, 2, 2);
    }

    void status() {
        String s;
        if (ghost) s = "Призрак: WASD — идти, Shift — быстрее, Enter — поставить метку";
        else switch (tool) {
            case 1: s = "ЛКМ — поставить метку (ПКМ — двигать карту)"; break;
            case 2: s = "ЛКМ — рисовать, ПКМ — двигать карту"; break;
            case 3: s = "ЛКМ — точка A, потом точка B. ПКМ — очистить"; break;
            case 4: s = "ЛКМ по метке или по карте — стрелки пути. ПКМ — убрать путь"; break;
            default: s = "ЛКМ/ПКМ — двигать, колесо — масштаб, ЛКМ+ПКМ и вниз — 3D";
        }
        if (tilt < 0.03f) s += "   X:" + (int) Math.floor(sx2w(mx)) + " Z:" + (int) Math.floor(sy2w(my));
        txt(s, 34, height - 12, 0xCCFFFFFF);
    }

    // ------------------------------------------------------------------ ввод
    void act(int[] r, double x, double y, int b) {
        int id = r[4], a = r[5];
        switch (id) {
            case 1:
                if (a == 0) pSet = !pSet;
                else if (a == 5) { ghost = !ghost; if (ghost) { gx = mcx.player.getX(); gz = mcx.player.getZ(); } }
                else if (a == 6) { Cfg.shape = (Cfg.shape + 1) % 3; Cfg.save(); }
                else if (a == 7) { pGal = true; pick = false; Data.syncShots(mcx); }
                else { tool = tool == a ? 0 : a; if (tool != 3) mA = false; if (tool == 2) pSet = false; }
                break;
            case 2: Cfg.change(a, b == 1 ? -1 : 1); Cfg.save(); gdirty = true; break;
            case 3: ed.icon = a; ed.pix = null; Data.dirtyMarks = true; break;
            case 4: ed.color = a; Data.dirtyMarks = true; break;
            case 5: tab = a; break;
            case 6: dragId = 6; updateDrag(x, y); break;
            case 7: dragId = 7; updateDrag(x, y); break;
            case 8: setPen(a); eraser = false; break;
            case 9: fName.f = a == 0; fDesc.f = a == 1; break;
            case 10:
                if (a == 0) { Data.marks.remove(ed); Data.dirtyMarks = true; closeEditor(); }
                else if (a == 1) closeEditor();
                else if (a == 2) { Fx.setGoal(ed.x, ed.y, ed.z); tool = 0; closeEditor(); }
                else if (a == 3) { ed.beacon = !ed.beacon; Data.dirtyMarks = true; }
                else if (a == 4) iconDraw = !iconDraw;
                else if (a == 5) { pGal = true; pick = true; Data.syncShots(mcx); }
                else if (a == 6) { ed.pix = null; Data.dirtyMarks = true; }
                else if (a == 7) { ed.photo = ""; Data.dirtyMarks = true; }
                break;
            case 11:
                selShot = a;
                if (pick && ed != null && a < Data.shots.size()) { ed.photo = Data.shots.get(a); Data.dirtyMarks = true; pGal = false; pick = false; }
                break;
            case 12: brush = Math.max(1, Math.min(8, brush + a)); break;
            case 13: dragId = 13; updateDrag(x, y); break;
            case 14: eraser = !eraser; break;
            case 15: pGal = false; pick = false; break;
            case 16: gpage += a; break;
            case 17:
                if (ed != null && selShot >= 0 && selShot < Data.shots.size()) { ed.photo = Data.shots.get(selShot); Data.dirtyMarks = true; pGal = false; pick = false; }
                break;
            default: break;
        }
    }

    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double x = e.x(), y = e.y();
        int b = e.button();
        if (b == 0) lmb = true;
        if (b == 1) rmb = true;
        if (lmb && rmb) both = true;
        fName.f = false; fDesc.f = false;
        for (int i = hot.size() - 1; i >= 0; i--) {
            int[] r = hot.get(i);
            if (x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[3] + r[1]) { if (r[4] != 0) act(r, x, y, b); return true; }
        }
        if (pGal) return true;
        pressMap = true; moved = false; pressX = x; pressY = y; lpx = Double.NaN;
        if (tool == 2 && b == 0 && tilt < 0.03f && !both) paint(sx2w(x), sy2w(y));
        return true;
    }

    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        double x = e.x(), y = e.y();
        if (dragId != 0) { updateDrag(x, y); return true; }
        if (!pressMap) return true;
        if (Math.abs(x - pressX) + Math.abs(y - pressY) > 4) moved = true;
        int b = e.button();
        boolean flat = tilt < 0.03f;
        if (lmb && rmb) {
            tilt = Mth.clamp(tilt + (float) dy * 0.006f, 0f, 1f);
            if (tilt < 0.03f) tilt = 0f;
            yaw += dx * 0.01;
            gdirty = true;
            moved = true;
        } else if (tool == 2 && b == 0 && flat) {
            paint(sx2w(x), sy2w(y));
        } else if (moved && (b == 1 || b == 0)) {
            if (flat) { cwx -= dx / ppb(); cwz -= dy / ppb(); }
            else {
                int cp = ZL[zi][1] + 3, step = ZL[zi][0];
                double a = tilt * 1.2, ru = dx / cp, rv = dy / (cp * Math.max(0.15, Math.cos(a)));
                double cy = Math.cos(yaw), sy = Math.sin(yaw);
                double u = ru * cy + rv * sy, v = -ru * sy + rv * cy;
                cwx -= u * step; cwz -= v * step;
            }
            if (ghost) { gx = cwx; gz = cwz; }
        }
        return true;
    }

    public boolean mouseReleased(MouseButtonEvent e) {
        int b = e.button();
        if (pressMap && !moved && !both && dragId == 0) mapClick(e.x(), e.y(), b);
        if (b == 0) lmb = false;
        if (b == 1) rmb = false;
        if (!lmb && !rmb) { both = false; pressMap = false; moved = false; lpx = Double.NaN; }
        dragId = 0;
        return true;
    }

    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        zi = Math.max(0, Math.min(ZL.length - 1, zi + (sy > 0 ? 1 : -1)));
        gdirty = true;
        return true;
    }

    void mapClick(double x, double y, int b) {
        if (tilt >= 0.03f || pGal) return;
        if (b == 1) {
            if (tool == 3) { segs.clear(); mA = false; }
            else if (tool == 4) Fx.clearPath();
            return;
        }
        if (b != 0 || tool == 2) return;
        double wx = sx2w(x), wz = sy2w(y);
        if (tool == 4) {
            if (hov != null) Fx.setGoal(hov.x, hov.y, hov.z);
            else {
                int bx = (int) Math.floor(wx), bz = (int) Math.floor(wz), h = Data.height(bx, bz);
                Fx.setGoal(bx, h == Data.NOH ? (int) mcx.player.getY() : h + 1, bz);
            }
            return;
        }
        if (tool == 3) {
            if (!mA) { mA = true; ax = wx; az = wz; }
            else { segs.add(new double[]{ax, az, wx, wz}); mA = false; }
            return;
        }
        if (hov != null) { openEditor(hov); return; }
        if (tool == 1) addMarker((int) Math.floor(wx), (int) Math.floor(wz));
    }

    void paint(double wx, double wz) {
        int s = Math.max(brush, ZL[zi][0]);
        double ax2 = Double.isNaN(lpx) ? wx : lpx, az2 = Double.isNaN(lpx) ? wz : lpz;
        int n = (int) Math.max(1, Math.ceil(Math.hypot(wx - ax2, wz - az2)));
        int argb = 0xFF000000 | penRGB;
        for (int i = 0; i <= n; i++) {
            int cx = (int) Math.floor(ax2 + (wx - ax2) * i / n) - s / 2, cz = (int) Math.floor(az2 + (wz - az2) * i / n) - s / 2;
            for (int dx = 0; dx < s; dx++) for (int dz = 0; dz < s; dz++) {
                long k = Data.pk(cx + dx, cz + dz);
                if (eraser) Data.draw.remove(k); else Data.draw.put(k, argb);
            }
        }
        lpx = wx; lpz = wz;
        Data.dirtyDraw = true; gdirty = true; Data.version++;
    }

    public boolean keyPressed(KeyEvent e) {
        int k = e.key();
        if (fName.f || fDesc.f) {
            Field f = fName.f ? fName : fDesc;
            if (k == 259 && !f.s.isEmpty()) { f.s = f.s.substring(0, f.s.length() - 1); syncFields(); }
            else if (k == 257 || k == 256) { fName.f = false; fDesc.f = false; }
            return true;
        }
        if (k == 256) {
            if (pGal) { pGal = false; pick = false; }
            else if (ed != null) closeEditor();
            else if (pSet) pSet = false;
            else onClose();
            return true;
        }
        if (k == 74) { onClose(); return true; }
        if (k == 257 && ghost) { addMarker((int) Math.floor(gx), (int) Math.floor(gz)); return true; }
        if (k == 87 || k == 265) kw = true;
        if (k == 83 || k == 264) ks = true;
        if (k == 65 || k == 263) ka = true;
        if (k == 68 || k == 262) kd = true;
        if (k == 340 || k == 344) kshift = true;
        return true;
    }

    public boolean keyReleased(KeyEvent e) {
        int k = e.key();
        if (k == 87 || k == 265) kw = false;
        if (k == 83 || k == 264) ks = false;
        if (k == 65 || k == 263) ka = false;
        if (k == 68 || k == 262) kd = false;
        if (k == 340 || k == 344) kshift = false;
        return true;
    }

    public boolean charTyped(CharacterEvent e) {
        if (!(fName.f || fDesc.f)) return true;
        Field f = fName.f ? fName : fDesc;
        int cp = e.codepoint();
        if (cp >= 32 && f.s.length() < f.max) { f.s += new String(Character.toChars(cp)); syncFields(); }
        return true;
    }

    void syncFields() {
        if (ed == null) return;
        ed.name = fName.s; ed.desc = fDesc.s;
        Data.dirtyMarks = true;
    }
}
