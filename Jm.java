package jm;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

public class Jm implements ClientModInitializer {
    public static KeyMapping OPEN;
    static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("atlasnova");
    static boolean hinted;
    static final java.util.Set<String> errs = new java.util.HashSet<>();

    static void err(String where, Throwable t) {
        if (errs.add(where)) LOG.error("Atlas Nova error in " + where, t);
    }

    // кэш миникарты
    static int[] mc = new int[0], mh = new int[0];
    static int lox = Integer.MIN_VALUE, loz, lw, lh, lstep, ltype = -1, lver = -1, lalpha;
    static long ltick = -99;

    @Override
    public void onInitializeClient() {
        Cfg.load();
        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("jmlite", "main"));
        OPEN = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.jmlite.open", InputConstants.Type.KEYSYM, InputConstants.KEY_J, cat));
        LOG.info("Atlas Nova loaded");
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                Data.tick(client);
                Fx.tick(client);
                if (!hinted && client.player != null && client.level != null) {
                    hinted = true;
                    client.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Atlas Nova загружен. J — открыть карту."));
                }
            } catch (Throwable t) { err("tick", t); }
            while (OPEN.consumeClick()) {
                try {
                    if (client.level != null && client.player != null && client.gui.screen() == null) client.gui.setScreen(new UI());
                } catch (Throwable t) { err("open", t); }
            }
        });
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("jmlite", "hud"), Jm::hud);
    }

    static void hud(GuiGraphicsExtractor g, DeltaTracker dt) {
        try { hud2(g); } catch (Throwable t) { err("hud", t); }
    }

    static void hud2(GuiGraphicsExtractor g) {
        Minecraft m = Minecraft.getInstance();
        if (m.level == null || m.player == null || m.options.hideGui) return;
        Fx.worldHud(g, m);
        if (!Cfg.mini) return;

        int sz = Cfg.size, cp = 2, step = 1 << Cfg.zoom;
        int mw = Cfg.shape == 2 ? sz * 3 / 2 : sz, mhh = sz;
        int gw = mw / cp, gh = mhh / cp;
        mw = gw * cp; mhh = gh * cp;
        int px = (int) Math.floor(m.player.getX()), pz = (int) Math.floor(m.player.getZ());
        int ox = Math.floorDiv(px, step) * step - (gw / 2) * step, oz = Math.floorDiv(pz, step) * step - (gh / 2) * step;
        int alpha = Cfg.opacity * 255 / 100;
        boolean moved = ox != lox || oz != loz || gw != lw || gh != lh || step != lstep || Cfg.type != ltype || alpha != lalpha;
        if (moved || (Data.version != lver && Data.tickNo - ltick >= 3)) {
            if (mc.length < gw * gh) { mc = new int[gw * gh]; mh = new int[gw * gh]; }
            Data.build(ox, oz, gw, gh, step, mc, mh, Cfg.type, alpha);
            lox = ox; loz = oz; lw = gw; lh = gh; lstep = step; ltype = Cfg.type; lver = Data.version; lalpha = alpha;
            ltick = Data.tickNo;
        }
        int W = m.getWindow().getGuiScaledWidth(), H = m.getWindow().getGuiScaledHeight();
        int x = (Cfg.pos % 2 == 0) ? Cfg.off : W - mw - Cfg.off;
        int y = (Cfg.pos < 2) ? Cfg.off : H - mhh - Cfg.off - (Cfg.coords ? 11 : 0);

        boolean circle = Cfg.shape == 1;
        if (!circle) g.fill(x - 1, y - 1, x + mw + 1, y + mhh + 1, 0xFF000000);
        for (int j = 0; j < gh; j++) {
            int i0 = 0, i1 = gw;
            if (circle) {
                double dy = (j + 0.5) - gh / 2.0, a = gw / 2.0 * Math.sqrt(Math.max(0, 1 - (dy * dy) / (gh * gh / 4.0)));
                i0 = (int) Math.round(gw / 2.0 - a); i1 = (int) Math.round(gw / 2.0 + a);
                g.fill(x + i0 * cp - 1, y + j * cp, x + i0 * cp, y + j * cp + cp, 0xFF000000);
                g.fill(x + i1 * cp, y + j * cp, x + i1 * cp + 1, y + j * cp + cp, 0xFF000000);
                if (j == 0 || j == gh - 1) g.fill(x + i0 * cp, y + (j == 0 ? j * cp - 1 : j * cp + cp), x + i1 * cp, y + (j == 0 ? j * cp : j * cp + cp + 1), 0xFF000000);
            }
            int i = i0;
            while (i < i1) {
                int c = mc[j * gw + i], k = i + 1;
                while (k < i1 && mc[j * gw + k] == c) k++;
                g.fill(x + i * cp, y + j * cp, x + k * cp, y + j * cp + cp, c);
                i = k;
            }
        }

        double ppb = (double) cp / step;
        int cx = x + mw / 2, cy = y + mhh / 2;
        double fx = m.player.getX(), fz = m.player.getZ();

        // путь
        java.util.ArrayList<int[]> path = Fx.path;
        if (path != null) {
            for (int i = 0; i < path.size(); i += 2) {
                int sx = cx + (int) Math.round((path.get(i)[0] + 0.5 - fx) * ppb), sy = cy + (int) Math.round((path.get(i)[2] + 0.5 - fz) * ppb);
                if (inside(sx, sy, x, y, mw, mhh, circle)) g.fill(sx, sy, sx + 2, sy + 2, 0xFF21E6C1);
            }
        }
        // метки
        for (Data.Marker mk : Data.marks) {
            if (!mk.dim.equals(Data.dim)) continue;
            int sx = cx + (int) Math.round((mk.x + 0.5 - fx) * ppb), sy = cy + (int) Math.round((mk.z + 0.5 - fz) * ppb);
            if (!inside(sx, sy, x + 4, y + 4, mw - 8, mhh - 8, circle)) {
                double dx = sx - cx, dz = sy - cy, l = Math.hypot(dx, dz), r = Math.min(mw, mhh) / 2.0 - 5;
                if (l < 0.001) continue;
                if (circle) { sx = cx + (int) (dx / l * r); sy = cy + (int) (dz / l * r); }
                else { sx = Math.max(x + 4, Math.min(x + mw - 4, sx)); sy = Math.max(y + 4, Math.min(y + mhh - 4, sy)); }
            }
            Fx.icon(g, mk, sx - 4, sy - 4, 8);
        }
        // мобы
        for (double[] mb : Fx.mobs) {
            int sx = cx + (int) Math.round((mb[0] - fx) * ppb), sy = cy + (int) Math.round((mb[1] - fz) * ppb);
            if (!inside(sx, sy, x + 2, y + 2, mw - 4, mhh - 4, circle)) continue;
            g.fill(sx - 2, sy - 2, sx + 2, sy + 2, 0xFF000000);
            g.fill(sx - 1, sy - 1, sx + 1, sy + 1, (int) mb[2]);
        }
        // игрок
        double yaw = Math.toRadians(m.player.getYRot());
        int tx = cx + (int) Math.round(-Math.sin(yaw) * 6), tz = cy + (int) Math.round(Math.cos(yaw) * 6);
        g.fill(cx - 3, cy - 3, cx + 3, cy + 3, 0xFF000000);
        g.fill(cx - 2, cy - 2, cx + 2, cy + 2, 0xFFFFFFFF);
        g.fill(tx - 1, tz - 1, tx + 1, tz + 1, 0xFFFF3030);
        if (Cfg.coords) {
            String t = px + " " + (int) Math.floor(m.player.getY()) + " " + pz;
            g.text(m.font, t, x + (mw - m.font.width(t)) / 2, y + mhh + 2, 0xFFFFFFFF, true);
        }
    }

    static boolean inside(int sx, int sy, int x, int y, int w, int h, boolean circle) {
        if (sx < x || sy < y || sx >= x + w || sy >= y + h) return false;
        if (!circle) return true;
        double dx = sx - (x + w / 2.0), dy = sy - (y + h / 2.0), r = Math.min(w, h) / 2.0;
        return dx * dx + dy * dy <= r * r;
    }
}
