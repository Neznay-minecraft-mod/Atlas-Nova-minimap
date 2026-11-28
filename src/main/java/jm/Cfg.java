package jm;

import java.io.*;
import java.nio.file.*;
import java.util.Properties;

/** Все настройки мода в одном файле. */
public final class Cfg {
    public static boolean mini = true, worldMarks = true, labels = true, coords = true, scan = true, arrows = true, mobs = true;
    public static int pos = 1, off = 6, size = 120, shape = 0, zoom = 0, type = 0, opacity = 100;

    public static final String[] TYPES = {"Обычная", "Древняя", "Ночная", "Чертёж"};
    public static final String[] POS = {"Лево-верх", "Право-верх", "Лево-низ", "Право-низ"};
    public static final String[] SHAPES = {"Квадрат", "Круг", "Прямоугольник"};
    public static final String[] NAMES = {"Миникарта", "Положение", "Размер", "Форма", "Масштаб", "Тип карты",
            "Прозрачность", "Метки в мире", "Подписи меток", "Координаты", "Сканирование", "Стрелки пути", "Отступ", "Мобы на карте"};

    static String b(boolean v) { return v ? "Вкл" : "Выкл"; }

    public static String val(int i) {
        switch (i) {
            case 0: return b(mini);
            case 1: return POS[pos];
            case 2: return size + " px";
            case 3: return SHAPES[shape];
            case 4: return "1:" + (1 << zoom);
            case 5: return TYPES[type];
            case 6: return opacity + "%";
            case 7: return b(worldMarks);
            case 8: return b(labels);
            case 9: return b(coords);
            case 10: return b(scan);
            case 11: return b(arrows);
            case 13: return b(mobs);
            default: return off + " px";
        }
    }

    static int wrap(int v, int d, int n) { return ((v + d) % n + n) % n; }

    public static void change(int i, int d) {
        switch (i) {
            case 0: mini = !mini; break;
            case 1: pos = wrap(pos, d, 4); break;
            case 2: size = Math.max(80, Math.min(240, size + 20 * d)); break;
            case 3: shape = wrap(shape, d, 3); break;
            case 4: zoom = wrap(zoom, d, 4); break;
            case 5: type = wrap(type, d, 4); break;
            case 6: opacity = Math.max(30, Math.min(100, opacity + 10 * d)); break;
            case 7: worldMarks = !worldMarks; break;
            case 8: labels = !labels; break;
            case 9: coords = !coords; break;
            case 10: scan = !scan; break;
            case 11: arrows = !arrows; if (!arrows) { } break;
            case 13: mobs = !mobs; break;
            default: off = Math.max(0, Math.min(60, off + 4 * d));
        }
    }

    static Path file() { return Data.root().resolve("settings.properties"); }

    public static void load() {
        try {
            Path f = file();
            if (!Files.exists(f)) return;
            Properties p = new Properties();
            try (InputStream in = Files.newInputStream(f)) { p.load(in); }
            mini = bool(p, "mini", mini); worldMarks = bool(p, "worldMarks", worldMarks);
            labels = bool(p, "labels", labels); coords = bool(p, "coords", coords);
            scan = bool(p, "scan", scan); arrows = bool(p, "arrows", arrows); mobs = bool(p, "mobs", mobs);
            pos = num(p, "pos", pos); off = num(p, "off", off); size = num(p, "size", size);
            shape = num(p, "shape", shape); zoom = num(p, "zoom", zoom); type = num(p, "type", type);
            opacity = num(p, "opacity", opacity);
            pos = Math.max(0, Math.min(3, pos)); shape = Math.max(0, Math.min(2, shape));
            zoom = Math.max(0, Math.min(3, zoom)); type = Math.max(0, Math.min(3, type));
        } catch (Throwable t) { }
    }

    public static void save() {
        try {
            Files.createDirectories(Data.root());
            Properties p = new Properties();
            p.setProperty("mini", "" + mini); p.setProperty("worldMarks", "" + worldMarks);
            p.setProperty("labels", "" + labels); p.setProperty("coords", "" + coords);
            p.setProperty("scan", "" + scan); p.setProperty("arrows", "" + arrows); p.setProperty("mobs", "" + mobs);
            p.setProperty("pos", "" + pos); p.setProperty("off", "" + off); p.setProperty("size", "" + size);
            p.setProperty("shape", "" + shape); p.setProperty("zoom", "" + zoom); p.setProperty("type", "" + type);
            p.setProperty("opacity", "" + opacity);
            try (OutputStream o = Files.newOutputStream(file())) { p.store(o, "Journey Lite Map"); }
        } catch (Throwable t) { }
    }

    static boolean bool(Properties p, String k, boolean d) { String s = p.getProperty(k); return s == null ? d : s.equals("true"); }
    static int num(Properties p, String k, int d) { try { return Integer.parseInt(p.getProperty(k)); } catch (Throwable t) { return d; } }
}
