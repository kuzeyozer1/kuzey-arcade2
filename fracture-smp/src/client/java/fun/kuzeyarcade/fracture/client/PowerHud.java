package fun.kuzeyarcade.fracture.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fun.kuzeyarcade.fracture.client.ui.FractureMenuScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

import static fun.kuzeyarcade.fracture.client.MenuState.*;

/** Bottom-right panel: coins, hearts/lives, bounty and your two power cooldowns (R and V). */
public final class PowerHud {
    private PowerHud() {}
    public static JsonObject hud = new JsonObject();
    static long got = 0;
    public static boolean enabled = true;

    public static void update(String json) {
        try { hud = JsonParser.parseString(json).getAsJsonObject(); got = System.currentTimeMillis(); } catch (Exception ignored) {}
    }

    public static void render(DrawContext c, RenderTickCounter tick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!enabled || mc.player == null || mc.options.hudHidden || mc.currentScreen instanceof FractureMenuScreen || hud.size() == 0) return;
        if (System.currentTimeMillis() - got > 5000) return;
        TextRenderer tr = mc.textRenderer;
        int sw = c.getScaledWindowWidth(), sh = c.getScaledWindowHeight();
        long now = System.currentTimeMillis();
        long since = now - got; // cooldowns count down smoothly between updates

        StringBuilder top = new StringBuilder();
        if (hud.has("coins")) top.append("◆ ").append(lng(hud, "coins", 0)).append("   ");
        if (hud.has("hearts")) top.append("❤ ").append(num(hud, "hearts", 0)).append("   ");
        if (hud.has("lives")) top.append("♥ ").append(num(hud, "lives", 0)).append(num(hud, "lives", 0) == 1 ? " life   " : " lives   ");
        if (hud.has("streak")) top.append("⚔ ").append(num(hud, "streak", 0)).append("   ");
        if (hud.has("bounty")) top.append("☠ ").append(lng(hud, "bounty", 0));
        String topS = top.toString().trim();

        JsonObject pw = obj(hud, "power");
        boolean hasPower = pw.size() > 0;
        String target = str(hud, "target", "");
        int w = Math.max(tr.getWidth(topS) + 12, hasPower ? 150 : 0);
        if (!target.isEmpty()) w = Math.max(w, tr.getWidth("☠ Target: " + target) + 12);
        if (topS.isEmpty() && !hasPower && target.isEmpty()) return;
        int h = (topS.isEmpty() ? 0 : 14) + (hasPower ? 40 : 0) + (target.isEmpty() ? 0 : 12) + 4;
        int x = sw - w - 4, y = sh - h - 4;
        Ui.panel(c, x, y, w, h, 0xC0120D1C, 0xFF3A2D55);
        int yy = y + 4;
        if (!topS.isEmpty()) {
            int col = num(hud, "lives", 3) == 1 && hud.has("lives") ? Ui.RED : Ui.GOLD;
            c.drawText(tr, topS, x + 6, yy + 1, col, true);
            yy += 14;
        }
        if (!target.isEmpty()) { c.drawText(tr, "☠ Target: " + target, x + 6, yy, Ui.RED, true); yy += 12; }
        if (hasPower) {
            int color = 0xFF000000 | num(pw, "color", 0xB04CFF);
            String name = str(pw, "name", "");
            if (pw.has("energy")) name += "  " + "◆".repeat(Math.max(0, num(pw, "energy", 0))) + "◇".repeat(Math.max(0, 5 - num(pw, "energy", 0)));
            c.drawText(tr, Ui.trim(tr, name, w - 12), x + 6, yy, color, true);
            yy += 11;
            slot(c, tr, x + 6, yy, w - 12, FractureClient.keyName(1), str(pw, "r", ""), lng(pw, "rCd", 0) - since, lng(pw, "rMax", 1), color);
            yy += 13;
            slot(c, tr, x + 6, yy, w - 12, FractureClient.keyName(2), str(pw, "v", ""), lng(pw, "vCd", 0) - since, lng(pw, "vMax", 1), color);
        }
    }

    static void slot(DrawContext c, TextRenderer tr, int x, int y, int w, String key, String name, long cd, long max, int color) {
        boolean ready = cd <= 0;
        Ui.panel(c, x, y, 12, 11, ready ? Ui.alpha(color, 0.6f) : 0xFF2A2238, ready ? color : 0xFF3A2D55);
        c.drawText(tr, key, x + 6 - tr.getWidth(key) / 2, y + 2, 0xFFFFFFFF, false);
        String right = ready ? "READY" : (cd / 1000 + 1) + "s";
        c.drawText(tr, Ui.trim(tr, name, w - 20 - tr.getWidth(right) - 4), x + 16, y + 2, ready ? 0xFFFFFFFF : 0xFF9A90B5, false);
        c.drawText(tr, right, x + w - tr.getWidth(right), y + 2, ready ? Ui.GREEN : 0xFF9A90B5, false);
        if (!ready) Ui.bar(c, x + 16, y + 10, w - 16, 1, 1f - cd / (float) Math.max(1, max), 0xFF5A4A7A, color);
    }
}
