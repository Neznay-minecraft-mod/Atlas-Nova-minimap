package jm;

import java.awt.image.BufferedImage;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Все функции: значки, поиск пути + стрелки, метки в мире, миниатюры скринов. */
public final class Fx {
    // ---------------------------------------------------------------- значки 8x8
    public static final String[][] IC = {
        {"...##...", "..####..", ".######.", "########", ".######.", ".##..##.", ".##..##.", ".######."},
        {"...##...", "...##...", "########", ".######.", "..####..", ".######.", ".##..##.", ".#....#."},
        {".##..##.", "########", "########", "########", ".######.", "..####..", "...##...", "........"},
        {".######.", "########", "#.####.#", "#.####.#", "########", ".######.", "..#..#..", "..####.."},
        {"##....##", "###..###", ".######.", "..####..", "..####..", ".######.", "###..###", "##....##"},
        {"#####...", "######..", "#######.", "######..", "#####...", "#.......", "#.......", "#......."},
        {".######.", "##....##", "#..#...#", "...#....", "...#....", "...#....", "...#....", "...#...."},
        {".....###", "....###.", "...###..", "#.###...", ".###....", "..##....", ".#.#....", "#......."},
        {"..####..", ".######.", "########", "########", ".######.", "..####..", "...##...", "........"},
        {"..####..", ".######.", "########", ".######.", "########", "...##...", "...##...", "...##..."},
        {".######.", "########", "#......#", "########", "###..###", "###..###", "########", "........"},
        {"........", "##......", "##.#####", "########", "########", "########", "#......#", "#......#"},
        {".######.", "##....##", "#.#..#.#", "#.#..#.#", "#.#..#.#", "#.#..#.#", "##....##", ".######."},
        {".####...", "##..##..", "##..##..", ".####...", "..##....", "..###...", "..##....", "..###..."},
        {"...##...", "..####..", "...##...", "#..##..#", "#..##..#", "########", ".######.", "..####.."},
        {".#####..", "##...##.", ".....##.", "...###..", "..##....", "..##....", "........", "..##...."},
        {"#..##..#", ".#.##.#.", "..####..", "########", "########", "..####..", ".#.##.#.", "#..##..#"},
        {"..####..", ".###....", "###.....", "###.....", "###.....", ".###....", "..####..", "........"},
        {"...#....", "..##..#.", "..###.#.", ".#######", "########", "########", ".######.", "..####.."},
        {"...##...", "...##...", "..####..", ".######.", "########", "########", ".######.", "..####.."},
        {"..####..", "..#..#..", "########", "########", "########", "########", "########", "########"},
        {"#.#..#.#", "########", ".######.", ".######.", ".######.", ".##..##.", ".##..##.", "########"},
        {"..####..", ".##.###.", "########", "#.######", "########", "###.###.", ".######.", "..####.."},
        {"...#....", "...##...", "...###..", "...####.", "........", "########", ".######.", "..####.."},
        {"...##...", "..####..", ".######.", "########", "...##...", "...##...", "...##...", "...##..."},
        {"....###.", "...###..", "..###...", ".######.", "...###..", "..##....", ".##.....", "#......."},
    };
    // значки интерфейса
    public static final String[] GEAR = {"...##...", ".######.", "###..###", "##....##", "##....##", "###..###", ".######.", "...##..."};
    public static final String[] PENCIL = {"......##", ".....###", "....###.", "...###..", "..###...", ".###....", "###.....", "##......"};
    public static final String[] RULER = {"........", "########", "#.#.#.#.", "#.#.#.#.", "########", "........", "........", "........"};
    public static final String[] GO = {"....#...", "....##..", "#######.", "########", "#######.", "....##..", "....#...", "........"};
    public static final String[] GHOST = {"..####..", ".######.", "##.##.##", "########", "########", "########", "########", "#.#..#.#"};
    public static final String[] CAM = {"..###...", "########", "#.####.#", "#.#..#.#", "#.#..#.#", "#.####.#", "########", "........"};
    public static final String[] PIN = {"..####..", ".######.", ".##..##.", ".######.", "..####..", "...##...", "...##...", "...#...."};

    public static void bits(GuiGraphicsExtractor g, String[] r, int x, int y, int s, int col, boolean ol) {
        if (ol) {
            for (int j = 0; j < 8; j++) {
                int i = 0;
                while (i < 8) {
                    if (r[j].charAt(i) != '#') { i++; continue; }
                    int k = i;
                    while (k < 8 && r[j].charAt(k) == '#') k++;
                    g.fill(x + i * s - 1, y + j * s - 1, x + k * s + 1, y + j * s + s + 1, 0xFF000000);
                    i = k;
                }
            }
        }
        for (int j = 0; j < 8; j++) {
            int i = 0;
            while (i < 8) {
                if (r[j].charAt(i) != '#') { i++; continue; }
                int k = i;
                while (k < 8 && r[j].charAt(k) == '#') k++;
                g.fill(x + i * s, y + j * s, x + k * s, y + j * s + s, col);
                i = k;
            }
        }
    }

    public static void icon(GuiGraphicsExtractor g, Data.Marker m, int x, int y, int px) {
        if (m.pix != null) {
            int cell = Math.max(1, px / 16);
            for (int j = 0; j < 16; j++) {
                int i = 0;
                while (i < 16) {
                    int c = m.pix[j * 16 + i];
                    if ((c >>> 24) == 0) { i++; continue; }
                    int k = i + 1;
                    while (k < 16 && m.pix[j * 16 + k] == c) k++;
                    g.fill(x + i * cell, y + j * cell, x + k * cell, y + j * cell + cell, c);
                    i = k;
                }
            }
        } else {
            bits(g, IC[Math.floorMod(m.icon, IC.length)], x, y, Math.max(1, px / 8), 0xFF000000 | m.color, true);
        }
    }

    // ---------------------------------------------------------------- миниатюры скринов
    public static final ConcurrentHashMap<String, int[]> thumbs = new ConcurrentHashMap<>();
    static final Set<String> loading = ConcurrentHashMap.newKeySet();
    public static final int TW = 96, TH = 54;

    public static int[] thumb(String name) {
        int[] t = thumbs.get(name);
        if (t != null) return t;
        if (loading.add(name)) {
            Thread th = new Thread(() -> {
                int[] o = new int[TW * TH];
                try {
                    BufferedImage im = ImageIO.read(Data.root().resolve("shots").resolve(name).toFile());
                    if (im != null) {
                        for (int y = 0; y < TH; y++)
                            for (int x = 0; x < TW; x++)
                                o[y * TW + x] = im.getRGB(x * im.getWidth() / TW, y * im.getHeight() / TH) | 0xFF000000;
                    }
                } catch (Throwable e) { }
                thumbs.put(name, o);
            }, "jm-img");
            th.setDaemon(true);
            th.start();
        }
        return null;
    }

    /** sub = шаг выборки (1,2,3), cell = размер ячейки в пикселях. */
    public static void drawThumb(GuiGraphicsExtractor g, int[] t, int x, int y, int sub, int cell) {
        int w = TW / sub, h = TH / sub;
        for (int j = 0; j < h; j++) {
            int i = 0;
            while (i < w) {
                int c = t[(j * sub) * TW + i * sub];
                int k = i + 1;
                while (k < w && t[(j * sub) * TW + k * sub] == c) k++;
                g.fill(x + i * cell, y + j * cell, x + k * cell, y + j * cell + cell, c);
                i = k;
            }
        }
    }

    // ---------------------------------------------------------------- проекция метки на экран
    public static float[] proj(Minecraft mc, double x, double y, double z) {
        var p = mc.player;
        double dx = x - p.getX(), dy = y - p.getEyeY(), dz = z - p.getZ();
        double yaw = Math.toRadians(p.getYRot()), pit = Math.toRadians(p.getXRot());
        double sy = Math.sin(yaw), cy = Math.cos(yaw), sp = Math.sin(pit), cp = Math.cos(pit);
        double fx = -sy * cp, fy = -sp, fz = cy * cp;
        double rx = -cy, rz = -sy;
        double ux = -rz * fy, uy = rz * fx - rx * fz, uz = rx * fy;
        double d = dx * fx + dy * fy + dz * fz;
        if (d < 0.3) return null;
        double r = dx * rx + dz * rz, u = dx * ux + dy * uy + dz * uz;
        double t = Math.tan(Math.toRadians(mc.options.fov().get()) / 2);
        int W = mc.getWindow().getGuiScaledWidth(), H = mc.getWindow().getGuiScaledHeight();
        double asp = (double) W / H;
        return new float[]{(float) (W / 2.0 + (r / (d * t * asp)) * (W / 2.0)), (float) (H / 2.0 - (u / (d * t)) * (H / 2.0))};
    }

    /** Метки в мире: картинка + название + расстояние на месте метки. */
    public static void worldHud(GuiGraphicsExtractor g, Minecraft mc) {
        if (!Cfg.worldMarks) return;
        int W = mc.getWindow().getGuiScaledWidth(), H = mc.getWindow().getGuiScaledHeight();
        for (Data.Marker m : Data.marks) {
            if (!m.dim.equals(Data.dim)) continue;
            float[] s = proj(mc, m.x + 0.5, m.y + 1.2, m.z + 0.5);
            if (s == null || s[0] < -20 || s[0] > W + 20 || s[1] < -20 || s[1] > H + 20) continue;
            int dist = (int) Math.hypot(m.x + 0.5 - mc.player.getX(), m.z + 0.5 - mc.player.getZ());
            int sz = dist < 20 ? 16 : 12;
            icon(g, m, (int) s[0] - sz / 2, (int) s[1] - sz / 2, sz);
            if (Cfg.labels) {
                String t = m.name + " " + dist + "m";
                g.text(mc.font, t, (int) s[0] - mc.font.width(t) / 2, (int) s[1] - sz / 2 - 11, 0xFFFFFFFF, true);
            }
        }
    }

    // ---------------------------------------------------------------- путь A*
    static final class N {
        final int x, y, z; final float g, h; final N par; boolean closed;
        N(int x, int y, int z, float g, float h, N par) { this.x = x; this.y = y; this.z = z; this.g = g; this.h = h; this.par = par; }
        float f() { return g + h; }
    }

    public static volatile ArrayList<int[]> path;
    static int[] goal;
    static int prog;
    static long tk, lastCalc;
    static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1}, DZ = {0, 0, 1, -1, 1, -1, 1, -1};
    static boolean underOk;

    public static void setGoal(int x, int y, int z) {
        goal = new int[]{x, y, z};
        lastCalc = -1000;
    }

    public static void clearPath() { goal = null; path = null; prog = 0; }
    public static boolean hasGoal() { return goal != null; }

    static boolean free(ClientLevel lv, BlockPos.MutableBlockPos p, int x, int y, int z) {
        p.set(x, y, z);
        BlockState s = lv.getBlockState(p);
        return s.getCollisionShape(lv, p).isEmpty() && s.getFluidState().isEmpty();
    }

    static boolean stand(ClientLevel lv, BlockPos.MutableBlockPos p, int x, int y, int z) {
        if (lv.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) return false;
        if (!free(lv, p, x, y, z) || !free(lv, p, x, y + 1, z)) return false;
        p.set(x, y - 1, z);
        BlockState g = lv.getBlockState(p);
        if (g.getCollisionShape(lv, p).isEmpty() || !g.getFluidState().isEmpty()) return false;
        if (g.is(Blocks.MAGMA_BLOCK) || g.is(Blocks.CACTUS)) return false;
        return true;
    }

    static boolean under(ClientLevel lv, int x, int y, int z) {
        return y < lv.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 3;
    }

    static long nk(int x, int y, int z) { return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | ((y + 2048) & 0xFFF); }

    static void compute(Minecraft mc) {
        lastCalc = tk;
        ClientLevel lv = mc.level;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int sx = (int) Math.floor(mc.player.getX()), sz = (int) Math.floor(mc.player.getZ()), sy = (int) Math.floor(mc.player.getY() + 0.01);
        int st = Integer.MIN_VALUE;
        for (int dy : new int[]{0, -1, -2, -3, 1}) if (stand(lv, p, sx, sy + dy, sz)) { st = sy + dy; break; }
        if (st == Integer.MIN_VALUE) { path = null; return; }
        boolean ceil = Data.dim.contains("nether");
        underOk = ceil || under(lv, sx, st, sz);
        int gx = goal[0], gy = goal[1], gz = goal[2];
        PriorityQueue<N> open = new PriorityQueue<>((a, b) -> Float.compare(a.f(), b.f()));
        HashMap<Long, N> all = new HashMap<>();
        N s0 = new N(sx, st, sz, 0, (float) Math.hypot(gx - sx, gz - sz), null);
        open.add(s0); all.put(nk(sx, st, sz), s0);
        N best = s0;
        int iter = 0;
        while (!open.isEmpty() && iter++ < 3500) {
            N c = open.poll();
            if (c.closed || all.get(nk(c.x, c.y, c.z)) != c) continue;
            c.closed = true;
            if (Math.abs(c.x - gx) <= 1 && Math.abs(c.z - gz) <= 1 && Math.abs(c.y - gy) <= 4) { best = c; break; }
            if (c.h < best.h) best = c;
            for (int d = 0; d < 8; d++) {
                int nx = c.x + DX[d], nz = c.z + DZ[d], ny = Integer.MIN_VALUE;
                float cost = d >= 4 ? 1.41f : 1f;
                if (d >= 4) {
                    if (stand(lv, p, nx, c.y, nz) && free(lv, p, c.x + DX[d], c.y, c.z) && free(lv, p, c.x + DX[d], c.y + 1, c.z)
                            && free(lv, p, c.x, c.y, c.z + DZ[d]) && free(lv, p, c.x, c.y + 1, c.z + DZ[d])) ny = c.y;
                } else {
                    if (stand(lv, p, nx, c.y, nz)) ny = c.y;
                    else if (free(lv, p, c.x, c.y + 2, c.z) && stand(lv, p, nx, c.y + 1, nz)) { ny = c.y + 1; cost += 0.4f; }
                    else for (int dy = -1; dy >= -3; dy--) if (stand(lv, p, nx, c.y + dy, nz)) { ny = c.y + dy; cost += 0.4f; break; }
                }
                if (ny == Integer.MIN_VALUE) continue;
                if (!underOk && under(lv, nx, ny, nz)) continue;
                float g = c.g + cost;
                long k = nk(nx, ny, nz);
                N old = all.get(k);
                if (old != null && old.g <= g) continue;
                N n = new N(nx, ny, nz, g, (float) Math.hypot(gx - nx, gz - nz) + Math.abs(gy - ny) * 0.3f, c);
                all.put(k, n);
                open.add(n);
            }
        }
        ArrayList<int[]> res = new ArrayList<>();
        for (N n = best; n != null; n = n.par) res.add(new int[]{n.x, n.y, n.z});
        Collections.reverse(res);
        path = res;
        prog = 0;
    }

    static void progress(Minecraft mc) {
        ArrayList<int[]> p = path;
        if (p == null || p.isEmpty()) return;
        int best = prog;
        double bd = Double.MAX_VALUE;
        double px = mc.player.getX(), pz = mc.player.getZ();
        for (int i = Math.max(0, prog - 25); i <= Math.min(p.size() - 1, prog + 25); i++) {
            double dx = p.get(i)[0] + 0.5 - px, dz = p.get(i)[2] + 0.5 - pz;
            double d = dx * dx + dz * dz;
            if (d < bd) { bd = d; best = i; }
        }
        prog = best;
    }

    /** Мобы вокруг: {x, z, цвет}. Игроки не показываются. */
    public static volatile ArrayList<double[]> mobs = new ArrayList<>();

    static void scanMobs(Minecraft mc) {
        ArrayList<double[]> l = new ArrayList<>();
        if (Cfg.mobs) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof Mob) || e.isInvisible() || !e.isAlive()) continue;
                int col = e instanceof Enemy ? 0xFFFF3B30 : 0xFF4CD964;
                l.add(new double[]{e.getX(), e.getZ(), col});
                if (l.size() >= 300) break;
            }
        }
        mobs = l;
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) return;
        tk++;
        if (tk % 2 == 0) scanMobs(mc);
        if (goal != null) {
            double dx = goal[0] + 0.5 - mc.player.getX(), dz = goal[2] + 0.5 - mc.player.getZ();
            if (Math.hypot(dx, dz) < 2.0 && Math.abs(goal[1] - mc.player.getY()) < 5) { clearPath(); return; }
            if (tk - lastCalc >= 50) compute(mc);
            progress(mc);
        }
        if (tk % 8 == 0 && Cfg.arrows && path != null) arrows(mc);
        if (tk % 10 == 0 && Cfg.worldMarks) beams(mc);
    }

    /** Стрелки пути из частиц (работает на любых серверах, видно только тебе). */
    static void arrows(Minecraft mc) {
        ArrayList<int[]> p = path;
        int n = p.size();
        for (int i = prog + 1; i < Math.min(n - 1, prog + 22); i += 2) {
            int[] a = p.get(i), b = p.get(Math.min(n - 1, i + 2));
            double dx = b[0] - a[0], dz = b[2] - a[2], l = Math.hypot(dx, dz);
            if (l < 0.01) continue;
            dx /= l; dz /= l;
            double cx = a[0] + 0.5, cz = a[2] + 0.5, y = a[1] + 0.06, px = -dz, pz = dx;
            double tx = cx + dx * 0.35, tz = cz + dz * 0.35;
            mc.level.addParticle(ParticleTypes.END_ROD, tx, y, tz, 0, 0, 0);
            mc.level.addParticle(ParticleTypes.END_ROD, cx - dx * 0.1, y, cz - dz * 0.1, 0, 0, 0);
            mc.level.addParticle(ParticleTypes.END_ROD, cx - dx * 0.35, y, cz - dz * 0.35, 0, 0, 0);
            mc.level.addParticle(ParticleTypes.END_ROD, tx - dx * 0.25 + px * 0.22, y, tz - dz * 0.25 + pz * 0.22, 0, 0, 0);
            mc.level.addParticle(ParticleTypes.END_ROD, tx - dx * 0.25 - px * 0.22, y, tz - dz * 0.25 - pz * 0.22, 0, 0, 0);
        }
    }

    /** Лучи-маяки над метками. */
    static void beams(Minecraft mc) {
        int c = 0;
        for (Data.Marker m : Data.marks) {
            if (!m.beacon || !m.dim.equals(Data.dim)) continue;
            if (Math.hypot(m.x - mc.player.getX(), m.z - mc.player.getZ()) > 96) continue;
            for (int k = 0; k < 14; k++) mc.level.addParticle(ParticleTypes.END_ROD, m.x + 0.5, m.y + 1 + k * 1.6, m.z + 0.5, 0, 0, 0);
            if (++c >= 4) break;
        }
    }
}
