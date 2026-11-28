package jm;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

/** Данные карты: сканирование чанков, метки, рисунки, сохранение, скриншоты. */
public final class Data {
    public static final int NOH = -32768;

    public static final class Chunk {
        public final int[] c = new int[256];
        public final short[] h = new short[256];
        public long seen = -999;
    }

    public static final class Marker {
        public String name = "Метка", desc = "", photo = "", dim = "";
        public int x, y, z, icon, color = 0xFFD84A;
        public int[] pix;
        public boolean beacon = true;
    }

    public static HashMap<Long, Chunk> chunks = new HashMap<>();
    public static final ArrayList<Marker> marks = new ArrayList<>();
    public static HashMap<Long, Integer> draw = new HashMap<>();
    public static String world = "", dim = "";
    public static boolean dirtyMap, dirtyMarks, dirtyDraw;
    public static int version;
    public static long tickNo;
    public static volatile List<String> shots = new ArrayList<>();

    static int cursor;
    static final int[] rx, rz;
    static int shotWait = -1;
    static boolean f2prev;
    static volatile long lastShot = System.currentTimeMillis();
    static volatile Object[] pending;

    static {
        ArrayList<int[]> l = new ArrayList<>();
        int R = 8;
        for (int dx = -R; dx <= R; dx++) for (int dz = -R; dz <= R; dz++) if (dx * dx + dz * dz <= R * R) l.add(new int[]{dx, dz});
        l.sort(Comparator.comparingInt(a -> a[0] * a[0] + a[1] * a[1]));
        rx = new int[l.size()]; rz = new int[l.size()];
        for (int i = 0; i < rx.length; i++) { rx[i] = l.get(i)[0]; rz[i] = l.get(i)[1]; }
    }

    public static Path root() { return FabricLoader.getInstance().getConfigDir().resolve("jm"); }
    static String safe(String s) { return s.replaceAll("[^A-Za-z0-9._-]", "_"); }
    static Path wdir() { return root().resolve("world").resolve(safe(world)); }
    public static long key(int cx, int cz) { return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL); }
    public static long pk(int x, int z) { return ((long) x << 32) ^ (z & 0xFFFFFFFFL); }

    static String worldKey(Minecraft mc) {
        try {
            if (mc.getCurrentServer() != null) return mc.getCurrentServer().ip;
            if (mc.getSingleplayerServer() != null) return "sp_" + mc.getSingleplayerServer().getWorldData().getLevelName();
        } catch (Throwable t) { }
        return "unknown";
    }

    // ------------------------------------------------------------ tick
    public static void tick(Minecraft mc) {
        tickNo++;
        if (mc.level == null || mc.player == null) {
            if (!world.isEmpty()) unload();
            return;
        }
        if (world.isEmpty() || tickNo % 20 == 0) {
            String w = worldKey(mc), d = mc.level.dimension().toString();
            if (!w.equals(world) || !d.equals(dim)) { unload(); world = w; dim = d; load(); }
        }
        Object[] pd = pending;
        if (pd != null) {
            pending = null;
            if (dim.equals(pd[0])) {
                @SuppressWarnings("unchecked") HashMap<Long, Chunk> m = (HashMap<Long, Chunk>) pd[1];
                for (Map.Entry<Long, Chunk> e : m.entrySet()) chunks.putIfAbsent(e.getKey(), e.getValue());
                version++;
            }
        }
        if (Cfg.scan && !world.isEmpty()) scan(mc);
        if (tickNo % 6000 == 0) saveAll(true);
        boolean d = mc.options.keyScreenshot.isDown();
        if (d && !f2prev) shotWait = 60;
        f2prev = d;
        if (shotWait >= 0 && --shotWait == 0) { shotWait = -1; syncShots(mc); }
    }

    // ------------------------------------------------------------ scanning
    static void scan(Minecraft mc) {
        ClientLevel lv = mc.level;
        int pcx = ((int) Math.floor(mc.player.getX())) >> 4, pcz = ((int) Math.floor(mc.player.getZ())) >> 4;
        int py = (int) Math.floor(mc.player.getY());
        int budget = 2;
        for (int t = 0; t < 8 && budget > 0; t++) {
            cursor = (cursor + 1) % rx.length;
            int cx = pcx + rx[cursor], cz = pcz + rz[cursor];
            long k = key(cx, cz);
            Chunk ex = chunks.get(k);
            if (ex != null && tickNo - ex.seen < 80) continue;
            LevelChunk lc = lv.getChunkSource().getChunkNow(cx, cz);
            if (lc == null) continue;
            if (ex == null) { ex = new Chunk(); chunks.put(k, ex); }
            scanChunk(lv, lc, ex, cx, cz, py);
            ex.seen = tickNo; budget--; version++; dirtyMap = true;
        }
    }

    static void scanChunk(ClientLevel lv, LevelChunk lc, Chunk out, int cx, int cz, int py) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int minY = lv.getMinY();
        boolean ceil = dim.contains("nether");
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int wx = (cx << 4) + dx, wz = (cz << 4) + dz, y;
                if (ceil) {
                    y = Math.min(py + 4, lv.getMaxY() - 1);
                    while (y > minY) {
                        p.set(wx, y, wz);
                        if (!lc.getBlockState(p).isAir()) {
                            p.set(wx, y + 1, wz);
                            if (lc.getBlockState(p).isAir()) break;
                        }
                        y--;
                    }
                } else {
                    y = lc.getHeight(Heightmap.Types.WORLD_SURFACE, dx, dz);
                }
                int col = 0, tries = 0, surf = y;
                boolean found = false, water = false;
                while (y > minY && tries++ < 16) {
                    p.set(wx, y, wz);
                    BlockState s = lc.getBlockState(p);
                    if (s.isAir()) { y--; continue; }
                    if (s.getFluidState().is(FluidTags.WATER)) {
                        int d = 0, yy = y;
                        while (yy > minY && d < 20) {
                            p.set(wx, yy, wz);
                            if (!lc.getBlockState(p).getFluidState().is(FluidTags.WATER)) break;
                            d++; yy--;
                        }
                        float f = Math.max(0.4f, 1f - d * 0.05f);
                        col = ((int) (0x3A * f) << 16) | ((int) (0x6B * f) << 8) | (int) (0xD8 * f);
                        water = true; found = true; surf = y;
                        break;
                    }
                    MapColor mc = s.getMapColor(lv, p);
                    if (mc == MapColor.NONE) { y--; continue; }
                    col = mc.col; found = true; surf = y;
                    break;
                }
                int i = (dz << 4) | dx;
                if (!found) { out.c[i] = 0; out.h[i] = 0; }
                else { out.c[i] = 0x2000000 | (water ? 0x1000000 : 0) | (col & 0xFFFFFF); out.h[i] = (short) surf; }
            }
        }
    }

    // ------------------------------------------------------------ sampling
    static long ck = Long.MIN_VALUE;
    static Chunk cc;

    static Chunk chunkAt(int wx, int wz) {
        long k = key(wx >> 4, wz >> 4);
        if (k != ck) { ck = k; cc = chunks.get(k); }
        return cc;
    }
    static int rc(int wx, int wz) { Chunk c = chunkAt(wx, wz); return c == null ? 0 : c.c[((wz & 15) << 4) | (wx & 15)]; }
    static int rh(int wx, int wz) { Chunk c = chunkAt(wx, wz); return (c == null || c.c[((wz & 15) << 4) | (wx & 15)] == 0) ? NOH : c.h[((wz & 15) << 4) | (wx & 15)]; }
    public static int height(int wx, int wz) { return rh(wx, wz); }

    static int lerp(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }
    static int cl(float v) { return Math.max(0, Math.min(255, (int) v)); }

    static int tone(int rgb, int type, boolean water, int sh, boolean ed) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        float f = sh > 0 ? 1.12f : sh < 0 ? 0.8f : 1f;
        float l = Math.min(1f, (r * 0.3f + g * 0.59f + b * 0.11f) / 255f * f);
        switch (type) {
            case 1:
                if (ed) return 0;
                if (water) return 0xD6CAA3;
                return lerp(0x9C7F4F, 0xEBDDB4, l);
            case 2:
                return (cl(r * f * 0.4f) << 16) | (cl(g * f * 0.45f) << 8) | cl(b * f * 0.7f + 10);
            case 3:
                if (ed) return 0xBFE8FF;
                if (water) return 0x0A2744;
                return lerp(0x10426E, 0x2F7BB8, l);
            default:
                return (cl(r * f) << 16) | (cl(g * f) << 8) | cl(b * f);
        }
    }

    static int unknown(int type) {
        switch (type) { case 1: return 0xA89873; case 2: return 0x05070A; case 3: return 0x071B30; default: return 0x14181C; }
    }

    static int blend(int base, int d) {
        int a = (d >>> 24) & 255;
        if (a == 255) return d & 0xFFFFFF;
        return lerp(base, d & 0xFFFFFF, a / 255f);
    }

    /** Строит сетку цветов (ARGB) и высот. Только из главного потока. */
    public static void build(int ox, int oz, int w, int h, int step, int[] oc, int[] oh, int type, int alpha) {
        ck = Long.MIN_VALUE;
        boolean edge = type == 1 || type == 3;
        int unk = (alpha << 24) | unknown(type);
        boolean hasDraw = !draw.isEmpty();
        for (int j = 0; j < h; j++) {
            int wz = oz + j * step;
            for (int i = 0; i < w; i++) {
                int wx = ox + i * step, idx = j * w + i;
                int c = rc(wx, wz);
                if (c == 0) {
                    int col = unk;
                    if (hasDraw) { Integer d = draw.get(pk(wx, wz)); if (d != null) col = (alpha << 24) | blend(unknown(type), d); }
                    oc[idx] = col; oh[idx] = NOH; continue;
                }
                int y = rh(wx, wz);
                oh[idx] = y;
                boolean water = (c & 0x1000000) != 0;
                int sh = 0;
                if (!water) { int hn = rh(wx - step, wz - step); if (hn != NOH) sh = Integer.compare(y, hn); }
                boolean ed = false;
                if (edge) {
                    int ce = rc(wx + step, wz);
                    if (ce != 0 && (((ce & 0x1000000) != 0) != water || Math.abs(rh(wx + step, wz) - y) >= 3)) ed = true;
                    int cs = rc(wx, wz + step);
                    if (!ed && cs != 0 && (((cs & 0x1000000) != 0) != water || Math.abs(rh(wx, wz + step) - y) >= 3)) ed = true;
                }
                int col = tone(c & 0xFFFFFF, type, water, sh, ed);
                if (hasDraw) { Integer d = draw.get(pk(wx, wz)); if (d != null) col = blend(col, d); }
                oc[idx] = (alpha << 24) | (col & 0xFFFFFF);
            }
        }
    }

    // ------------------------------------------------------------ persistence
    static void load() {
        try {
            Path dir = wdir();
            Files.createDirectories(dir);
            Path mf = dir.resolve("marks.dat");
            marks.clear();
            if (Files.exists(mf)) {
                try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(mf)))) {
                    int n = in.readInt();
                    for (int i = 0; i < n; i++) {
                        Marker m = new Marker();
                        m.name = in.readUTF(); m.desc = in.readUTF(); m.photo = in.readUTF(); m.dim = in.readUTF();
                        m.x = in.readInt(); m.y = in.readInt(); m.z = in.readInt(); m.icon = in.readInt(); m.color = in.readInt();
                        m.beacon = in.readBoolean();
                        if (in.readBoolean()) { m.pix = new int[256]; for (int k = 0; k < 256; k++) m.pix[k] = in.readInt(); }
                        marks.add(m);
                    }
                }
            }
            Path df = dir.resolve("draw_" + safe(dim) + ".dat");
            draw = new HashMap<>();
            if (Files.exists(df)) {
                try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(df)))) {
                    int n = in.readInt();
                    for (int i = 0; i < n; i++) draw.put(in.readLong(), in.readInt());
                }
            }
            chunks = new HashMap<>();
            ck = Long.MIN_VALUE;
            Path mp = dir.resolve("map_" + safe(dim) + ".dat");
            final String d = dim;
            if (Files.exists(mp)) {
                Thread t = new Thread(() -> {
                    HashMap<Long, Chunk> m = new HashMap<>();
                    try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(mp))))) {
                        int n = in.readInt();
                        for (int i = 0; i < n; i++) {
                            long k = in.readLong();
                            Chunk c = new Chunk();
                            for (int q = 0; q < 256; q++) c.c[q] = in.readInt();
                            for (int q = 0; q < 256; q++) c.h[q] = in.readShort();
                            m.put(k, c);
                        }
                    } catch (Throwable e) { }
                    pending = new Object[]{d, m};
                }, "jm-load");
                t.setDaemon(true);
                t.start();
            }
        } catch (Throwable t) { }
        dirtyMap = dirtyMarks = dirtyDraw = false;
        version++;
    }

    public static void saveAll(boolean async) {
        if (world.isEmpty()) return;
        try {
            final Path dir = wdir();
            final String d = dim;
            Files.createDirectories(dir);
            if (dirtyMarks) { writeMarks(dir); dirtyMarks = false; }
            if (dirtyDraw) { writeDraw(dir, d, new HashMap<>(draw)); dirtyDraw = false; }
            if (dirtyMap) {
                final HashMap<Long, Chunk> snap = new HashMap<>(chunks);
                dirtyMap = false;
                Runnable r = () -> writeMap(dir, d, snap);
                if (async) { Thread t = new Thread(r, "jm-save"); t.setDaemon(true); t.start(); } else r.run();
            }
        } catch (Throwable t) { }
    }

    static void unload() {
        saveAll(true);
        chunks = new HashMap<>(); draw = new HashMap<>(); marks.clear();
        ck = Long.MIN_VALUE; world = ""; dim = ""; version++;
        Fx.clearPath();
    }

    static void writeMarks(Path dir) throws IOException {
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(dir.resolve("marks.dat"))))) {
            o.writeInt(marks.size());
            for (Marker m : marks) {
                o.writeUTF(m.name); o.writeUTF(m.desc); o.writeUTF(m.photo); o.writeUTF(m.dim);
                o.writeInt(m.x); o.writeInt(m.y); o.writeInt(m.z); o.writeInt(m.icon); o.writeInt(m.color);
                o.writeBoolean(m.beacon);
                o.writeBoolean(m.pix != null);
                if (m.pix != null) for (int k = 0; k < 256; k++) o.writeInt(m.pix[k]);
            }
        }
    }

    static void writeDraw(Path dir, String d, HashMap<Long, Integer> m) throws IOException {
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(dir.resolve("draw_" + safe(d) + ".dat"))))) {
            o.writeInt(m.size());
            for (Map.Entry<Long, Integer> e : m.entrySet()) { o.writeLong(e.getKey()); o.writeInt(e.getValue()); }
        }
    }

    static void writeMap(Path dir, String d, HashMap<Long, Chunk> m) {
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(dir.resolve("map_" + safe(d) + ".dat")))))) {
            o.writeInt(m.size());
            for (Map.Entry<Long, Chunk> e : m.entrySet()) {
                o.writeLong(e.getKey());
                for (int q = 0; q < 256; q++) o.writeInt(e.getValue().c[q]);
                for (int q = 0; q < 256; q++) o.writeShort(e.getValue().h[q]);
            }
        } catch (Throwable t) { }
    }

    // ------------------------------------------------------------ screenshots (F2)
    public static void syncShots(Minecraft mc) {
        final Path game = mc.gameDirectory.toPath();
        Thread t = new Thread(() -> {
            try {
                Path src = game.resolve("screenshots"), dst = root().resolve("shots");
                Files.createDirectories(dst);
                long mx = lastShot;
                if (Files.isDirectory(src)) {
                    try (var s = Files.list(src)) {
                        for (Path p : (Iterable<Path>) s::iterator) {
                            String n = p.getFileName().toString();
                            if (!n.toLowerCase().endsWith(".png")) continue;
                            long lm = Files.getLastModifiedTime(p).toMillis();
                            if (lm <= lastShot) continue;
                            mx = Math.max(mx, lm);
                            Path q = dst.resolve(n);
                            if (!Files.exists(q)) Files.copy(p, q);
                        }
                    }
                }
                lastShot = mx;
                ArrayList<String> l = new ArrayList<>();
                try (var s = Files.list(dst)) {
                    for (Path p : (Iterable<Path>) s::iterator) if (p.toString().toLowerCase().endsWith(".png")) l.add(p.getFileName().toString());
                }
                l.sort(Comparator.reverseOrder());
                shots = l;
            } catch (Throwable e) { }
        }, "jm-shots");
        t.setDaemon(true);
        t.start();
    }
}
