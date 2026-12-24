package fun.kuzeyarcade.fracture.client.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fun.kuzeyarcade.fracture.client.FractureClient;
import fun.kuzeyarcade.fracture.client.PowerHud;
import fun.kuzeyarcade.fracture.client.Ui;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.util.Formatting;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static fun.kuzeyarcade.fracture.client.MenuState.*;
import static fun.kuzeyarcade.fracture.client.ui.FractureMenuScreen.item;
import static fun.kuzeyarcade.fracture.client.ui.FractureMenuScreen.send;

/** The v2 tabs: profiles, kits, SMP modes, shop, daily & quests, bounties, cosmetics, info and settings. */
final class ExtraTabs {
    final FractureMenuScreen s;
    ExtraTabs(FractureMenuScreen s) { this.s = s; }

    // remembered between openings
    static String kitCat = "All", kitSel = null, modeSel = "LIFESTEAL", shopCat = "All", cosKind = "trail", profSel = null;
    static int newKitCd = 10, bountyIdx = 0, manhuntIdx = 0;
    static long bountyAmt = 100;
    static final int[] CDS = {-1, 0, 5, 10, 30, 60, 180, 1440};

    // tooltip for this frame
    List<String> tip;
    int tipX, tipY;

    TextRenderer tr() { return s.tr(); }
    static JsonObject prof() { return obj(data, "profile"); }

    // ================================================================== helpers

    void text(DrawContext c, String t, int x, int y, int col) { c.drawText(tr(), t, x, y, col, false); }

    void right(DrawContext c, String t, int rx, int y, int col) { c.drawText(tr(), t, rx - tr().getWidth(t), y, col, false); }

    int wrap(DrawContext c, String str, int x, int y, int w, int col, int maxLines) {
        int n = 0;
        for (OrderedText l : tr().wrapLines(StringVisitable.plain(str), w)) {
            if (n++ >= maxLines) break;
            c.drawText(tr(), l, x, y, col, false);
            y += 10;
        }
        return y;
    }

    void mini(DrawContext c, ItemStack st, float x, float y, float sc) {
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(x, y);
        c.getMatrices().scale(sc, sc);
        c.drawItem(st, 0, 0);
        c.getMatrices().popMatrix();
    }

    static ItemStack stack(JsonObject o) {
        ItemStack st = item(str(o, "id", "minecraft:barrier")).copy();
        if (st.isEmpty()) return st;
        st.setCount(Math.max(1, num(o, "n", 1)));
        if (bool(o, "glint")) st.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return st;
    }

    void tip(int x, int y, int w, int h, String... lines) {
        if (s.mouseX >= x && s.mouseX < x + w && s.mouseY >= y && s.mouseY < y + h) {
            if (s.clip != null && (s.mouseY < s.clip[1] || s.mouseY >= s.clip[3])) return;
            tip = List.of(lines); tipX = s.mouseX; tipY = s.mouseY;
        }
    }

    void drawTip(DrawContext c) {
        if (tip == null || tip.isEmpty()) return;
        int w = 0;
        for (String l : tip) w = Math.max(w, tr().getWidth(l));
        w += 10;
        int h = tip.size() * 10 + 6;
        int x = Math.min(tipX + 10, s.vw - w - 4), y = Math.max(4, Math.min(tipY - 4, s.vh - h - 4));
        c.getMatrices().pushMatrix();
        Ui.panel(c, x, y, w, h, 0xF0140C22, Ui.PURPLE);
        int yy = y + 4;
        for (int i = 0; i < tip.size(); i++) { c.drawText(tr(), tip.get(i), x + 5, yy, i == 0 ? Ui.TEXT : Ui.MUTED, false); yy += 10; }
        c.getMatrices().popMatrix();
    }

    static String time(long ms) {
        long sec = Math.max(0, ms / 1000);
        if (sec >= 3600) return sec / 3600 + "h " + String.format("%02dm", (sec % 3600) / 60);
        if (sec >= 60) return sec / 60 + "m " + String.format("%02ds", sec % 60);
        return sec + "s";
    }

    static String coins(long n) { return "◆ " + String.format("%,d", n); }

    static String cdText(int min) {
        if (min < 0) return "Once";
        if (min == 0) return "No cooldown";
        if (min % 1440 == 0) return "Every " + min / 1440 + "d";
        if (min % 60 == 0) return "Every " + min / 60 + "h";
        return "Every " + min + "m";
    }

    static JsonObject find(JsonArray a, String key, String val) {
        if (val == null) return null;
        for (JsonElement e : a) if (e.isJsonObject() && val.equals(str(e.getAsJsonObject(), key, null))) return e.getAsJsonObject();
        return null;
    }

    static List<JsonObject> objs(JsonArray a) {
        List<JsonObject> out = new ArrayList<>();
        for (JsonElement e : a) if (e.isJsonObject()) out.add(e.getAsJsonObject());
        return out;
    }

    void chip(DrawContext c, int x, int y, String t, int col) {
        int w = tr().getWidth(t) + 8;
        Ui.panel(c, x, y, w, 12, Ui.alpha(col, 0.25f), col);
        c.drawText(tr(), t, x + 4, y + 2, Ui.TEXT, false);
    }

    int cats(DrawContext c, String prefix, List<String> cats, String sel, java.util.function.Consumer<String> pick, int x, int y) {
        for (String cat : cats) x += s.pill(c, prefix + cat, x, y, cat, cat.equals(sel), Ui.PURPLE, () -> pick.accept(cat)) + 3;
        return x;
    }

    // ================================================================== KITS

    static boolean kitPack = false;

    void kits(DrawContext c, long now) {
        JsonArray own = arr("kits");
        JsonObject pack = obj("unstableKits");
        JsonArray packKits = arr(pack, "kits");
        JsonArray all = new JsonArray();
        all.addAll(own); all.addAll(packKits);
        boolean op = bool(data, "op"), on = bool(data, "kitsOn") || !data.has("kitsOn");
        int lw = (int) (s.cw * 0.57), lx = s.cx + 2;
        List<JsonObject> list = new ArrayList<>();
        int top;
        if (!kitPack) {
            List<String> cats = new ArrayList<>(List.of("All"));
            for (JsonObject k : objs(own)) { String ct = str(k, "category", "Custom"); if (!cats.contains(ct)) cats.add(ct); }
            if (!cats.contains(kitCat)) kitCat = "All";
            int x = lx, y = s.cy;
            int total = num(pack, "total", 0);
            if (total > 0) x += s.pill(c, "kcPack", x, y, "★ Unstable " + total, false, Ui.GOLD, () -> { kitPack = true; kitSel = null; FractureMenuScreen.scrolls.put("kits", 0); }) + 3;
            for (String cat : cats) {
                int w = s.tr().getWidth(cat) + 10;
                if (x + w > lx + lw) { x = lx; y += 17; }
                x += s.pill(c, "kc" + cat, x, y, cat, cat.equals(kitCat), Ui.PURPLE, () -> { kitCat = cat; FractureMenuScreen.scrolls.put("kits", 0); }) + 3;
            }
            for (JsonObject k : objs(own)) if (kitCat.equals("All") || kitCat.equals(str(k, "category", ""))) list.add(k);
            top = y + 18;
        } else {
            // two rows: back + groups, then the page buttons
            String cur = str(pack, "cat", "LAW");
            int x = lx;
            x += s.pill(c, "kpBack", x, s.cy, "◀ Fracture", false, Ui.PURPLE, () -> { kitPack = false; kitSel = null; FractureMenuScreen.scrolls.put("kits", 0); }) + 3;
            int y = s.cy;
            for (JsonObject g : objs(arr(pack, "cats"))) {
                String gid = str(g, "id", ""), label = shortGroup(str(g, "name", gid)) + " " + num(g, "count", 0);
                int w = s.tr().getWidth(label) + 10;
                if (x + w > lx + lw) { x = lx; y += 17; }
                x += s.pill(c, "kp" + gid, x, y, label, gid.equals(cur), Ui.GOLD, () -> { send("kit browse " + gid + " 0"); kitSel = null; FractureMenuScreen.scrolls.put("kits", 0); }) + 3;
            }
            int page = num(pack, "page", 0), pages = num(pack, "pages", 1);
            if (pages > 1) {
                String lab = "Page " + (page + 1) + "/" + pages;
                int pw = s.tr().getWidth(lab) + 10;
                int px = lx + lw - pw - 44;
                if (x + 6 > px) { y += 17; px = lx + lw - pw - 44; }
                s.pill(c, "kpPrev", px, y, "◀", false, Ui.PURPLE, () -> { if (page > 0) { send("kit browse " + cur + " " + (page - 1)); FractureMenuScreen.scrolls.put("kits", 0); } });
                s.pill(c, "kpPage", px + 20, y, lab, true, Ui.GOLD, () -> {});
                s.pill(c, "kpNext", px + 22 + pw, y, "▶", false, Ui.PURPLE, () -> { if (page < pages - 1) { send("kit browse " + cur + " " + (page + 1)); FractureMenuScreen.scrolls.put("kits", 0); } });
            }
            list.addAll(objs(packKits));
            top = y + 18;
        }
        if (find(all, "id", kitSel) == null) kitSel = list.isEmpty() ? null : str(list.get(0), "id", null);

        int h = s.cy + s.ch - top, colW = (lw - 10) / 2, rowH = 38;
        int sc = s.scrollBegin(c, "kits", lx, top, lw, h, (list.size() + 1) / 2 * rowH);
        if (list.isEmpty()) text(c, kitPack ? "Loading kits..." : "No kits here yet.", lx + 6, top + 6, Ui.DIM);
        for (int i = 0; i < list.size(); i++) {
            int x = lx + (i % 2) * (colW + 4), y = top + (i / 2) * rowH - sc;
            if (y + rowH < top || y > top + h) continue;
            kitCard(c, list.get(i), x, y, colW);
        }
        s.scrollEnd(c);

        int dx = lx + lw + 4, dw = s.cx + s.cw - dx - 2;
        s.card(c, dx, s.cy, dw, s.ch);
        JsonObject k = find(all, "id", kitSel);
        int y = s.cy + 6;
        if (!on) {
            Ui.panel(c, dx + 4, y, dw - 8, 14, 0xC0501020, Ui.RED);
            text(c, "Kits are turned off", dx + 8, y + 3, Ui.TEXT);
            y += 18;
        }
        if (k != null) {
            String id = str(k, "id", "");
            c.drawItem(item(str(k, "icon", "chest")), dx + 6, y);
            s.title(c, Ui.trim(tr(), str(k, "name", id), dw - 34), dx + 26, y + 4);
            y += 20;
            text(c, str(k, "category", "") + "  ·  " + (bool(k, "random") ? "Random loot · " : "") + cdText(num(k, "cooldown", 0)), dx + 6, y, Ui.DIM);
            y += 12;
            y = wrap(c, str(k, "desc", ""), dx + 6, y, dw - 12, Ui.MUTED, 3) + 3;
            JsonArray items = arr(k, "items");
            int per = Math.max(1, (dw - 12) / 18);
            for (int j = 0; j < items.size(); j++) {
                int ix = dx + 6 + (j % per) * 18, iy = y + (j / per) * 18;
                c.fill(ix, iy, ix + 17, iy + 17, 0x50000000);
                ItemStack st = stack(items.get(j).getAsJsonObject());
                c.drawItem(st, ix, iy);
                c.drawStackOverlay(tr(), st, ix, iy);
                tip(ix, iy, 17, 17, st.getName().getString() + (st.getCount() > 1 ? " x" + st.getCount() : ""));
            }
            y += (items.size() + per - 1) / per * 18 + 2;
            int more = num(k, "count", items.size()) - items.size();
            if (more > 0) { text(c, "+" + more + " more items", dx + 6, y, Ui.DIM); y += 10; }
            if (bool(k, "random")) { text(c, "Random items every time!", dx + 6, y, Ui.GOLD); y += 10; }
            y += 2;
            long wait = lng(k, "wait", 0);
            boolean locked = bool(k, "locked");
            String label; boolean can = on && !locked && wait == 0;
            if (!on) label = "Kits are off";
            else if (locked) label = "🔒 Locked by an admin";
            else if (wait < 0) label = "Already claimed (once only)";
            else if (wait > 0) label = "Ready in " + time(wait);
            else label = "⚡ CLAIM KIT";
            if (FractureMenuScreen.pickKitForBot) { // choosing a kit for new bots, not claiming it
                String nm = str(k, "name", id), ic = str(k, "icon", "minecraft:chest");
                s.button(c, "kitClaim", dx + 6, y, dw - 12, 22, "✔ USE FOR MY BOTS", 3, true, () -> {
                    FractureMenuScreen.botKit = id; FractureMenuScreen.botKitName = nm; FractureMenuScreen.botKitIcon = ic;
                    FractureMenuScreen.pickKitForBot = false; s.switchTo("BOTS"); Ui.ping(1.4f);
                });
            } else
            s.button(c, "kitClaim", dx + 6, y, dw - 12, 22, label, can ? 1 : 0, can, () -> { send("kit " + id); Ui.ping(1.4f); });
            y += 28;
            if (op && !bool(k, "pack")) {
                int bw = (dw - 16) / 2;
                s.button(c, "kitLock", dx + 6, y, bw, 16, locked ? "Unlock" : "Lock", 0, true, () -> send("kit " + (locked ? "unlock " : "lock ") + id));
                s.button(c, "kitDel", dx + 10 + bw, y, bw, 16, "Delete", 2, true, () -> { send("kit delete " + id); kitSel = null; });
                y += 20;
                int cd = num(k, "cooldown", 0), idx = 0;
                for (int i = 0; i < CDS.length; i++) if (CDS[i] <= cd) idx = i;
                int ii = idx;
                s.stepper(c, "kitCd", dx + 6, y, "Cooldown", cdShort(cd),
                    () -> send("kit cooldown " + id + " " + CDS[Math.max(0, ii - (CDS[ii] == cd ? 1 : 0))]),
                    () -> send("kit cooldown " + id + " " + CDS[Math.min(CDS.length - 1, ii + 1)]));
                y += 20;
            }
        } else text(c, "Pick a kit on the left.", dx + 6, y, Ui.DIM);

        if (op) {
            y = Math.max(y, s.cy + s.ch - 62);
            c.fill(dx + 6, y - 3, dx + dw - 6, y - 2, Ui.LINE);
            text(c, "✚ Save my inventory as a kit", dx + 6, y + 1, Ui.TEXT);
            y += 13;
            s.kitField.setVisible(true);
            s.kitField.setX(dx + 6); s.kitField.setY(y); s.kitField.setWidth(dw - 58);
            s.button(c, "kitSave", dx + dw - 48, y, 42, 16, "Save", 3, !s.kitField.getText().isBlank(), this::saveKit);
            y += 20;
            int ci = 0;
            for (int i = 0; i < CDS.length; i++) if (CDS[i] == newKitCd) ci = i;
            int cii = ci;
            s.cycler(c, "kitNewCd", dx + 6, y, dw - 12, "Cooldown", cdText(newKitCd), ItemStack.EMPTY, () -> newKitCd = CDS[(cii + 1) % CDS.length]);
        } else {
            int yy = s.cy + s.ch - 26;
            wrap(c, "Kits are free. Each kit has its own cooldown.", dx + 6, yy, dw - 12, Ui.DIM, 2);
        }
    }

    static String shortGroup(String n) {
        return switch (n) { case "The LAW" -> "LAW"; case "Cindercrest" -> "Cinder"; case "Mafia & Null" -> "Mafia"; case "Prison Break" -> "Prison"; case "PvP & SMP" -> "PvP"; case "Everyone else" -> "Other"; default -> n; };
    }

    static String cdShort(int min) { return min < 0 ? "once" : min == 0 ? "none" : min % 60 == 0 ? min / 60 + "h" : min + "m"; }

    void saveKit() {
        String n = s.kitField.getText().trim().toLowerCase().replace(' ', '_').replaceAll("[^a-z0-9_]", "");
        if (n.isEmpty()) return;
        send("kit create " + n + " " + newKitCd);
        s.kitField.setText("");
        kitSel = n; kitCat = "All";
        Ui.ping(1.6f);
    }

    void kitCard(DrawContext c, JsonObject k, int x, int y, int w) {
        String id = str(k, "id", "");
        boolean sel = id.equals(kitSel);
        float hv = s.hov("kit" + id, x, y, w, 34);
        Ui.panel(c, x, y, w, 34, sel ? Ui.CARD_HI : Ui.lerp(Ui.CARD, Ui.CARD_HI, hv), sel ? Ui.PURPLE : Ui.lerp(Ui.LINE, Ui.PURPLE, hv));
        c.drawItem(item(str(k, "icon", "chest")), x + 4, y + 4);
        text(c, Ui.trim(tr(), str(k, "name", id), w - 28), x + 24, y + 4, Ui.TEXT);
        long wait = lng(k, "wait", 0);
        String st; int col;
        if (bool(k, "locked")) { st = "LOCKED"; col = Ui.RED; }
        else if (wait < 0) { st = "Used"; col = Ui.DIM; }
        else if (wait > 0) { st = "⌛ " + time(wait); col = Ui.GOLD; }
        else { st = "READY"; col = Ui.GREEN; }
        text(c, st, x + 24, y + 14, col);
        JsonArray items = arr(k, "items");
        int max = Math.max(0, (w - 8) / 11);
        for (int j = 0; j < Math.min(max, items.size()); j++) mini(c, stack(items.get(j).getAsJsonObject()), x + 4 + j * 11, y + 23.5f, 0.6f);
        s.addHot(x, y, w, 34, () -> kitSel = id);
    }

    // ================================================================== MODES

    void modes(DrawContext c, long now) {
        JsonArray all = arr("modes");
        boolean op = bool(data, "op");
        JsonObject p = prof();
        int lw = (int) (s.cw * 0.45), lx = s.cx + 2;
        List<JsonObject> list = objs(all);
        List<JsonObject> presets = objs(arr("presets"));
        int H = presets.isEmpty() ? 0 : 13 + presets.size() * 22; String last = null;
        for (JsonObject m : list) { if (!str(m, "category", "").equals(last)) { H += 13; last = str(m, "category", ""); } H += 22; }
        int sc = s.scrollBegin(c, "modes", lx, s.cy, lw, s.ch, H);
        int y = s.cy - sc; last = null;
        if (!presets.isEmpty()) { text(c, "QUICK PRESETS", lx + 3, y + 3, Ui.CYAN); y += 13; }
        for (JsonObject pr : presets) {
            String id = "preset:" + str(pr, "id", "");
            boolean sel = id.equals(modeSel), active = bool(pr, "active");
            int w = lw - 6;
            float hv = s.hov("mode" + id, lx, y, w, 20);
            Ui.panel(c, lx, y, w, 20, sel ? Ui.CARD_HI : Ui.lerp(Ui.CARD, Ui.CARD_HI, hv), sel ? Ui.CYAN : active ? Ui.alpha(Ui.GREEN, 0.7f) : Ui.lerp(Ui.LINE, Ui.CYAN, hv));
            c.drawItem(item(str(pr, "icon", "barrier")), lx + 2, y + 2);
            text(c, Ui.trim(tr(), str(pr, "title", id), w - 56), lx + 21, y + 6, active ? Ui.TEXT : Ui.MUTED);
            if (active) chip(c, lx + w - 40, y + 4, "ACTIVE", Ui.GREEN);
            s.addHot(lx, y, w, 20, () -> modeSel = id);
            y += 22;
        }
        for (JsonObject m : list) {
            String cat = str(m, "category", "");
            if (!cat.equals(last)) { text(c, cat.toUpperCase(), lx + 3, y + 3, Ui.GOLD); y += 13; last = cat; }
            String id = str(m, "id", ""), title = str(m, "title", id);
            boolean on = bool(m, "on"), sel = id.equals(modeSel);
            int w = lw - 6;
            float hv = s.hov("mode" + id, lx, y, w, 20);
            Ui.panel(c, lx, y, w, 20, sel ? Ui.CARD_HI : Ui.lerp(Ui.CARD, Ui.CARD_HI, hv), sel ? Ui.PURPLE : on ? Ui.alpha(Ui.GREEN, 0.7f) : Ui.lerp(Ui.LINE, Ui.PURPLE, hv));
            c.drawItem(item(str(m, "icon", "barrier")), lx + 2, y + 2);
            text(c, Ui.trim(tr(), title, w - 56), lx + 21, y + 6, on ? Ui.TEXT : Ui.MUTED);
            s.addHot(lx, y, w, 20, () -> modeSel = id);
            if (op) s.toggle(c, "mt" + id, lx + w - 30, y + 4, on, () -> { send("mode " + (on ? "off " : "on ") + id); m.addProperty("on", !on); });
            else if (on) chip(c, lx + w - 26, y + 4, "ON", Ui.GREEN);
            y += 22;
        }
        s.scrollEnd(c);

        int dx = lx + lw + 2, dw = s.cx + s.cw - dx - 2;
        s.card(c, dx, s.cy, dw, s.ch);
        if (modeSel.startsWith("preset:")) {
            JsonObject pr = find(arr("presets"), "id", modeSel.substring(7));
            if (pr == null) { modeSel = "LIFESTEAL"; return; }
            y = s.cy + 6;
            c.drawItem(item(str(pr, "icon", "barrier")), dx + 6, y);
            s.title(c, Ui.trim(tr(), str(pr, "title", ""), dw - 40), dx + 26, y + 4);
            y += 20;
            y = wrap(c, str(pr, "desc", ""), dx + 6, y, dw - 12, Ui.MUTED, 4) + 4;
            text(c, "Turns on:", dx + 6, y, Ui.TEXT); y += 12;
            List<String> ms = FractureMenuScreen.strings(arr(pr, "modes"));
            if (ms.isEmpty()) { text(c, "Nothing. Every mode goes off.", dx + 10, y, Ui.DIM); y += 12; }
            for (String mt : ms) { text(c, "• " + mt, dx + 10, y, Ui.GREEN); y += 11; }
            text(c, "Every other mode is turned off.", dx + 6, y + 2, Ui.DIM); y += 16;
            String pid = str(pr, "id", "");
            if (op) s.button(c, "applyPreset", dx + 6, y, dw - 12, 16, bool(pr, "active") ? "This preset is active" : "Apply this preset", 1, !bool(pr, "active"), () -> { send("preset " + pid); Ui.ping(1.4f); });
            else text(c, "Only an admin can apply presets.", dx + 6, y, Ui.DIM);
            return;
        }
        JsonObject m = find(all, "id", modeSel);
        if (m == null) { text(c, "Pick a mode.", dx + 6, s.cy + 6, Ui.DIM); return; }
        String id = str(m, "id", "");
        boolean on = bool(m, "on");
        y = s.cy + 6;
        c.drawItem(item(str(m, "icon", "barrier")), dx + 6, y);
        s.title(c, Ui.trim(tr(), str(m, "title", id), dw - 70), dx + 26, y + 4);
        chip(c, dx + dw - 34, y + 3, on ? "ON" : "OFF", on ? Ui.GREEN : Ui.DIM);
        y += 20;
        y = wrap(c, str(m, "desc", ""), dx + 6, y, dw - 12, Ui.MUTED, 5) + 3;
        if (op) {
            s.button(c, "modeOn", dx + 6, y, dw - 12, 16, on ? "Turn this mode OFF" : "Turn this mode ON", on ? 2 : 3, true,
                () -> { send("mode " + (on ? "off " : "on ") + id); m.addProperty("on", !on); Ui.ping(on ? 0.8f : 1.5f); });
            y += 20;
        } else if (!on) { text(c, "Only an admin can turn modes on.", dx + 6, y, Ui.DIM); y += 12; }
        c.fill(dx + 6, y, dx + dw - 6, y + 1, Ui.LINE);
        y += 5;
        int bw = dw - 12;
        switch (id) {
            case "LIFESTEAL" -> {
                int hearts = num(p, "hearts", -1);
                text(c, "♥ Hearts: " + (hearts < 0 ? "-" : hearts + " / " + num(p, "maxHearts", 20)), dx + 6, y, Ui.RED); y += 12;
                s.button(c, "withdraw", dx + 6, y, bw, 16, "Withdraw 1 heart as an item", 0, on && hearts > 1, () -> send("withdraw"));
                y += 20;
                y = revives(c, dx, y, dw);
            }
            case "LAST_LIFE" -> {
                int lives = num(p, "lives", -1);
                int col = lives >= 3 ? Ui.GREEN : lives == 2 ? Ui.GOLD : lives == 1 ? Ui.RED : Ui.DIM;
                text(c, "Lives left: " + (lives < 0 ? "-" : lives), dx + 6, y, col); y += 12;
                y = revives(c, dx, y, dw);
            }
            case "ONE_HEART" -> { text(c, "Be careful. Every hit counts.", dx + 6, y, Ui.MUTED); y += 12; y = revives(c, dx, y, dw); }
            case "GEM_POWERS" -> y = power(c, "gems", str(p, "gem", ""), dx, y, dw, on);
            case "GLITCH_POWERS" -> {
                y = power(c, "glitches", str(p, "glitch", ""), dx, y, dw, on);
                if (op) s.button(c, "reroll", dx + 6, y, bw, 16, "Reroll my glitch", 0, on, () -> send("glitch reroll " + str(data, "me", "@s")));
            }
            case "ELEMENTAL" -> {
                text(c, "Pick your element:", dx + 6, y, Ui.TEXT); y += 12;
                int x = dx + 6;
                for (JsonObject e : objs(arr("elements"))) {
                    String eid = str(e, "id", ""), name = str(e, "name", eid).replace(" Element", "");
                    int w = tr().getWidth(name) + 10;
                    if (x + w > dx + dw - 6) { x = dx + 6; y += 16; }
                    x += s.pill(c, "el" + eid, x, y, name, eid.equals(str(p, "element", "")), 0xFF000000 | num(e, "color", Ui.PURPLE), () -> send("element " + eid)) + 3;
                }
                y += 18;
                y = power(c, "elements", str(p, "element", ""), dx, y, dw, on);
            }
            case "ORBITAL_WARS" -> {
                wrap(c, "Everyone may fire orbital strikes, with half the cooldown.", dx + 6, y, dw - 12, Ui.MUTED, 2); y += 22;
                s.button(c, "owLink", dx + 6, y, bw, 16, "Link an orbital rod", 1, on, () -> send("orbital link"));
                y += 20;
                s.button(c, "owGo", dx + 6, y, bw, 16, "Open Orbitals tab", 0, true, () -> s.switchTo("ORBITALS"));
            }
            case "BOUNTY_HUNTERS" -> {
                String t = str(data, "myTarget", "");
                text(c, "Your target: " + (t.isEmpty() ? "none yet" : t), dx + 6, y, t.isEmpty() ? Ui.DIM : Ui.RED); y += 12;
                text(c, "Kill streak: " + num(p, "streak", 0) + "  (best " + num(p, "bestStreak", 0) + ")", dx + 6, y, Ui.MUTED); y += 14;
                s.button(c, "bhGo", dx + 6, y, bw, 16, "Open Bounties", 0, true, () -> s.switchTo("BOUNTIES"));
            }
            case "MANHUNT" -> {
                List<String> runners = strings(arr("runners"));
                text(c, "Runners: " + (runners.isEmpty() ? "none" : String.join(", ", runners)), dx + 6, y, Ui.GOLD); y += 13;
                if (op) {
                    List<String> players = strings(arr("players"));
                    if (!players.isEmpty()) {
                        String pl = players.get(manhuntIdx % players.size());
                        s.cycler(c, "mhP", dx + 6, y, bw, "Player", pl, ItemStack.EMPTY, () -> manhuntIdx++);
                        y += 18;
                        int hw = (bw - 4) / 2;
                        s.button(c, "mhAdd", dx + 6, y, hw, 16, "Make runner", 3, on && !runners.contains(pl), () -> send("manhunt runner " + pl));
                        s.button(c, "mhRm", dx + 10 + hw, y, hw, 16, "Remove", 2, runners.contains(pl), () -> send("manhunt remove " + pl));
                        y += 20;
                    }
                }
                int hw = (bw - 4) / 2;
                s.button(c, "mhB2", dx + 6, y, hw, 16, "2 hunter bots", 0, on, () -> send("manhunt bots 2"));
                s.button(c, "mhB4", dx + 10 + hw, y, hw, 16, "4 hunter bots", 2, on, () -> send("manhunt bots 4"));
                y += 20;
                wrap(c, "Solo? Become a runner and race hunter bots to the dragon.", dx + 6, y, dw - 12, Ui.DIM, 2);
            }
            case "TRUST_TEAMS" -> {
                wrap(c, "Players who trust each other can't hurt each other. Trust someone from their profile.", dx + 6, y, dw - 12, Ui.MUTED, 3); y += 32;
                s.button(c, "ttGo", dx + 6, y, bw, 16, "Open Profiles", 1, true, () -> s.switchTo("PROFILES"));
            }
            case "MACE_WARS" -> wrap(c, "Everyone gets a mace and wind charges. Mace kills pay double coins.", dx + 6, y, dw - 12, Ui.MUTED, 3);
            case "RANDOM_ITEMS" -> wrap(c, "A random item drops into everyone's inventory on a timer.", dx + 6, y, dw - 12, Ui.MUTED, 3);
            default -> {}
        }
        // power source picker when several power modes are on
        List<String> sources = strings(arr(p, "sources"));
        if (sources.size() > 1 && (id.equals("GEM_POWERS") || id.equals("GLITCH_POWERS") || id.equals("ELEMENTAL"))) {
            int yy = s.cy + s.ch - 20;
            text(c, "R/V use:", dx + 6, yy + 3, Ui.MUTED);
            int x = dx + 8 + tr().getWidth("R/V use:");
            for (String src : sources) x += s.pill(c, "src" + src, x, yy, src, src.equals(str(p, "powerSource", "")), Ui.CYAN, () -> send("power " + src)) + 3;
        }
    }

    static List<String> strings(JsonArray a) { return FractureMenuScreen.strings(a); }

    int revives(DrawContext c, int dx, int y, int dw) {
        List<String> out = strings(arr("eliminated"));
        if (out.isEmpty()) { text(c, "Nobody is eliminated.", dx + 6, y, Ui.DIM); return y + 12; }
        text(c, "Eliminated (needs a Revive Beacon):", dx + 6, y, Ui.TEXT); y += 12;
        for (String n : out) {
            if (y > s.cy + s.ch - 20) break;
            text(c, n, dx + 8, y + 4, Ui.MUTED);
            s.button(c, "rev" + n, dx + dw - 58, y, 52, 14, "Revive", 3, !n.equals(str(data, "me", "")), () -> send("revive " + n));
            y += 16;
        }
        return y;
    }

    int power(DrawContext c, String listKey, String mine, int dx, int y, int dw, boolean on) {
        JsonObject pw = find(arr(listKey), "id", mine);
        JsonObject p = prof();
        if (pw == null) {
            text(c, on ? "You get one when you join or respawn." : "Turn the mode on to get a power.", dx + 6, y, Ui.DIM);
            return y + 12;
        }
        int col = 0xFF000000 | num(pw, "color", Ui.PURPLE);
        c.drawItem(item(str(pw, "icon", "amethyst_shard")), dx + 6, y);
        text(c, str(pw, "name", mine), dx + 26, y + 4, col);
        y += 18;
        if (listKey.equals("gems")) {
            int e = num(p, "gemEnergy", 3);
            StringBuilder b = new StringBuilder("Energy ");
            for (int i = 0; i < 5; i++) b.append(i < e ? "●" : "○");
            text(c, b.toString(), dx + 6, y, e > 1 ? Ui.GREEN : Ui.RED); y += 11;
            if (str(p, "carriedGem", "").isEmpty()) { text(c, "Carry your gem to use it!", dx + 6, y, Ui.GOLD); y += 11; }
        }
        text(c, "Passive: " + str(pw, "passive", ""), dx + 6, y, Ui.CYAN); y += 11;
        y = wrap(c, "[" + FractureClient.keyName(1) + "] " + str(pw, "r", ""), dx + 6, y, dw - 12, Ui.MUTED, 2);
        y = wrap(c, "[" + FractureClient.keyName(2) + "] " + str(pw, "v", ""), dx + 6, y, dw - 12, Ui.MUTED, 2);
        return y + 4;
    }

    // ================================================================== SHOP

    void shop(DrawContext c, long now) {
        JsonArray all = arr("shop");
        long bal = lng(prof(), "coins", 0);
        List<String> cats = new ArrayList<>(List.of("All"));
        for (JsonObject it : objs(all)) { String ct = str(it, "category", ""); if (!cats.contains(ct)) cats.add(ct); }
        if (!cats.contains(shopCat)) shopCat = "All";
        cats(c, "sc", cats, shopCat, v -> { shopCat = v; FractureMenuScreen.scrolls.put("shop", 0); }, s.cx + 2, s.cy);
        right(c, "Balance: " + coins(bal), s.cx + s.cw - 4, s.cy + 3, Ui.GOLD);
        if (!bool(data, "coinsOn")) { text(c, "Coins are turned off on this server.", s.cx + 6, s.cy + 24, Ui.DIM); return; }
        List<JsonObject> list = new ArrayList<>();
        for (JsonObject it : objs(all)) if (shopCat.equals("All") || shopCat.equals(str(it, "category", ""))) list.add(it);
        int top = s.cy + 18, h = s.ch - 18, cols = 3, colW = (s.cw - 4 - 6 - (cols - 1) * 4) / cols, rowH = 42;
        int sc = s.scrollBegin(c, "shop", s.cx + 2, top, s.cw - 4, h, (list.size() + cols - 1) / cols * rowH);
        for (int i = 0; i < list.size(); i++) {
            int x = s.cx + 2 + (i % cols) * (colW + 4), y = top + (i / cols) * rowH - sc;
            if (y + rowH < top || y > top + h) continue;
            JsonObject it = list.get(i);
            String id = str(it, "id", "");
            long price = lng(it, "price", 0);
            float hv = s.hov("shop" + id, x, y, colW, 38);
            Ui.panel(c, x, y, colW, 38, Ui.lerp(Ui.CARD, Ui.CARD_HI, hv), Ui.lerp(Ui.LINE, Ui.GOLD, hv * 0.8f));
            c.drawItem(item(str(it, "icon", "chest")), x + 4, y + 4 - (int) (hv * 1.5f));
            text(c, Ui.trim(tr(), str(it, "name", id), colW - 28), x + 24, y + 4, Ui.TEXT);
            text(c, str(it, "category", ""), x + 24, y + 14, Ui.DIM);
            text(c, coins(price), x + 5, y + 26, price <= bal ? Ui.GOLD : Ui.RED);
            s.button(c, "buy" + id, x + colW - 36, y + 22, 32, 13, "Buy", 3, price <= bal, () -> { send("shop buy " + id); Ui.ping(1.8f); });
        }
        s.scrollEnd(c);
    }

    // ================================================================== DAILY & QUESTS

    void quests(DrawContext c, long now) {
        JsonObject d = obj(data, "daily");
        JsonArray table = arr(d, "table");
        int day = num(d, "day", 0), streak = num(d, "streak", 0);
        long wait = lng(d, "wait", 0);
        int x0 = s.cx + 2, w0 = s.cw - 4, y = s.cy;
        s.card(c, x0, y, w0, 76);
        s.title(c, "Daily reward", x0 + 6, y + 6);
        right(c, "Streak: " + streak + " day" + (streak == 1 ? "" : "s"), x0 + w0 - 6, y + 6, Ui.GOLD);
        int n = Math.max(1, table.size()), bw = (w0 - 12 - (n - 1) * 4) / n;
        for (int i = 0; i < table.size(); i++) {
            int bx = x0 + 6 + i * (bw + 4), by = y + 20;
            boolean done = i < day, today = i == day;
            int border = done ? Ui.GREEN : today ? (wait == 0 ? Ui.pulse(now, Ui.GOLD, Ui.RED) : Ui.GOLD) : Ui.LINE;
            Ui.panel(c, bx, by, bw, 30, done ? 0xC0103020 : today ? Ui.CARD_HI : Ui.CARD, border);
            String l = "Day " + (i + 1);
            text(c, l, bx + (bw - tr().getWidth(l)) / 2, by + 4, done ? Ui.GREEN : Ui.MUTED);
            String r = done ? "✔" : "◆" + table.get(i).getAsLong();
            text(c, r, bx + (bw - tr().getWidth(r)) / 2, by + 16, done ? Ui.GREEN : Ui.GOLD);
            if (i == 6) tip(bx, by, bw, 30, "Day 7", "◆ " + table.get(i).getAsLong() + " + an Orbital Core");
        }
        boolean can = wait <= 0;
        s.button(c, "daily", x0 + 6, y + 55, w0 - 12, 16, can ? "⚡ CLAIM TODAY'S REWARD" : "Next reward in " + time(wait), can ? 1 : 0, can,
            () -> { send("daily"); Ui.ping(2f); });

        y += 80;
        JsonArray qs = arr("quests");
        int qh = 18 + Math.max(1, qs.size()) * 22;
        s.card(c, x0, y, w0, qh);
        s.title(c, "Today's quests", x0 + 6, y + 6);
        right(c, "New quests in " + time(lng(data, "questReset", 0)), x0 + w0 - 6, y + 6, Ui.DIM);
        int qy = y + 20;
        if (qs.isEmpty()) text(c, "No quests right now.", x0 + 8, qy + 2, Ui.DIM);
        for (JsonObject q : objs(qs)) {
            int prog = num(q, "progress", 0), goal = Math.max(1, num(q, "goal", 1));
            boolean done = bool(q, "done");
            text(c, (done ? "✔ " : "• ") + str(q, "text", ""), x0 + 8, qy, done ? Ui.GREEN : Ui.TEXT);
            right(c, coins(lng(q, "reward", 0)), x0 + w0 - 8, qy, Ui.GOLD);
            int barW = w0 - 70;
            Ui.bar(c, x0 + 8, qy + 11, barW, 5, Math.min(1f, prog / (float) goal), done ? Ui.GREEN : Ui.PURPLE, done ? Ui.GREEN : Ui.CYAN);
            text(c, Math.min(prog, goal) + "/" + goal, x0 + 12 + barW, qy + 9, Ui.DIM);
            qy += 22;
        }

        y += qh + 4;
        JsonArray ach = arr("achievements");
        int doneCount = 0;
        for (JsonObject a : objs(ach)) if (bool(a, "done")) doneCount++;
        int ah = s.cy + s.ch - y;
        s.card(c, x0, y, w0, ah);
        s.title(c, "Achievements " + doneCount + "/" + ach.size(), x0 + 6, y + 6);
        text(c, "Unlock them for coins and secret cosmetics", x0 + 12 + tr().getWidth("Achievements " + doneCount + "/" + ach.size()), y + 6, Ui.DIM);
        int per = Math.max(1, (w0 - 12) / 24), ax = x0 + 6, ay = y + 20;
        for (int i = 0; i < ach.size(); i++) {
            JsonObject a = ach.get(i).getAsJsonObject();
            int bx = ax + (i % per) * 24, by = ay + (i / per) * 24;
            if (by + 22 > y + ah) break;
            boolean done = bool(a, "done");
            Ui.panel(c, bx, by, 22, 22, done ? 0xC0183824 : 0x80100A18, done ? Ui.GREEN : Ui.LINE);
            if (done) c.drawItem(item(str(a, "icon", "barrier")), bx + 3, by + 3);
            else { mini(c, item(str(a, "icon", "barrier")), bx + 5, by + 5, 0.75f); c.fill(bx + 1, by + 1, bx + 21, by + 21, 0x90100A18); text(c, "?", bx + 9, by + 7, Ui.DIM); }
            String rew = str(a, "reward", "");
            tip(bx, by, 22, 22, str(a, "name", "") + (done ? "  ✔" : ""), str(a, "desc", ""), "Reward: " + coins(lng(a, "coins", 0)) + (rew.isEmpty() ? "" : " + " + rew));
        }
    }

    // ================================================================== BOUNTIES

    void bounties(DrawContext c, long now) {
        JsonObject p = prof();
        JsonArray list = arr("bounties");
        int lw = (int) (s.cw * 0.48), lx = s.cx + 2;
        s.card(c, lx, s.cy, lw, s.ch);
        s.title(c, "☠ Wanted", lx + 6, s.cy + 6);
        int top = s.cy + 22, h = s.ch - 24;
        int sc = s.scrollBegin(c, "bounties", lx + 1, top, lw - 2, h, list.size() * 18);
        if (list.isEmpty()) text(c, "No bounties. Peaceful... for now.", lx + 8, top + 4, Ui.DIM);
        int y = top - sc, rank = 1;
        for (JsonObject b : objs(list)) {
            float hv = s.hov("bty" + rank, lx + 4, y, lw - 10, 16);
            Ui.panel(c, lx + 4, y, lw - 10, 16, Ui.lerp(0x60201020, Ui.CARD_HI, hv), rank == 1 ? Ui.GOLD : Ui.LINE);
            text(c, "#" + rank, lx + 8, y + 4, rank == 1 ? Ui.GOLD : Ui.DIM);
            c.fill(lx + 28, y + 6, lx + 32, y + 10, bool(b, "online") ? Ui.GREEN : Ui.DIM);
            text(c, str(b, "name", "?"), lx + 36, y + 4, Ui.TEXT);
            right(c, coins(lng(b, "amount", 0)), lx + lw - 10, y + 4, Ui.GOLD);
            y += 18; rank++;
        }
        s.scrollEnd(c);

        int dx = lx + lw + 4, dw = s.cx + s.cw - dx - 2;
        s.card(c, dx, s.cy, dw, s.ch);
        y = s.cy + 6;
        s.title(c, "Place a bounty", dx + 6, y);
        y += 16;
        List<String> players = new ArrayList<>(strings(arr("players")));
        players.remove(str(data, "me", ""));
        boolean coinsOn = bool(data, "coinsOn");
        if (players.isEmpty()) { text(c, "Nobody else is online.", dx + 6, y + 2, Ui.DIM); y += 16; }
        else {
            String target = players.get(bountyIdx % players.size());
            s.cycler(c, "btyP", dx + 6, y, dw - 12, "Player", target, ItemStack.EMPTY, () -> bountyIdx++);
            y += 20;
            s.stepper(c, "btyA", dx + 6, y, "Amount", "◆" + bountyAmt,
                () -> bountyAmt = Math.max(50, bountyAmt - (bountyAmt > 500 ? 250 : 50)),
                () -> bountyAmt = Math.min(100000, bountyAmt + (bountyAmt >= 500 ? 250 : 50)));
            y += 20;
            long bal = lng(p, "coins", 0);
            s.button(c, "btyGo", dx + 6, y, dw - 12, 20, "Put " + coins(bountyAmt) + " on " + target, 2, coinsOn && bal >= bountyAmt,
                () -> { send("bounty " + target + " " + bountyAmt); Ui.ping(0.7f); });
            y += 26;
        }
        c.fill(dx + 6, y, dx + dw - 6, y + 1, Ui.LINE);
        y += 6;
        long mine = lng(p, "bounty", 0);
        text(c, "Bounty on you: " + (mine > 0 ? coins(mine) : "none"), dx + 6, y, mine > 0 ? Ui.RED : Ui.MUTED); y += 12;
        text(c, "Kill streak: " + num(p, "streak", 0) + "  (best " + num(p, "bestStreak", 0) + ")", dx + 6, y, Ui.MUTED); y += 12;
        String t = str(data, "myTarget", "");
        if (!t.isEmpty()) { text(c, "Your hunt target: " + t, dx + 6, y, Ui.GOLD); y += 12; }
        y += 4;
        wrap(c, "Kill a wanted player to claim their bounty. A 3+ kill streak puts a bounty on you automatically.", dx + 6, y, dw - 12, Ui.DIM, 4);
    }

    // ================================================================== PROFILES

    void profiles(DrawContext c, long now) {
        JsonArray all = arr("profiles");
        if (find(all, "name", profSel) == null) {
            profSel = str(data, "me", null);
            if (find(all, "name", profSel) == null && !all.isEmpty()) profSel = str(all.get(0).getAsJsonObject(), "name", null);
        }
        int lw = 140, lx = s.cx + 2;
        s.card(c, lx, s.cy, lw, s.ch);
        s.title(c, "Players (" + all.size() + ")", lx + 6, s.cy + 6);
        int top = s.cy + 22, h = s.ch - 24;
        int sc = s.scrollBegin(c, "profiles", lx + 1, top, lw - 2, h, all.size() * 22);
        int y = top - sc;
        for (JsonObject o : objs(all)) {
            String n = str(o, "name", "?");
            boolean sel = n.equals(profSel);
            float hv = s.hov("pr" + n, lx + 4, y, lw - 10, 20);
            Ui.panel(c, lx + 4, y, lw - 10, 20, sel ? Ui.CARD_HI : Ui.lerp(0x00000000, Ui.CARD_HI, hv), sel ? Ui.PURPLE : 0);
            c.fill(lx + 8, y + 8, lx + 12, y + 12, bool(o, "online") ? Ui.GREEN : Ui.DIM);
            text(c, Ui.trim(tr(), n + (bool(o, "me") ? " (you)" : ""), lw - 34), lx + 16, y + 2, bool(o, "out") ? Ui.DIM : Ui.TEXT);
            String ti = str(o, "title", "");
            text(c, ti.isEmpty() ? (bool(o, "online") ? "online" : "offline") : ti, lx + 16, y + 11, ti.isEmpty() ? Ui.DIM : Ui.GOLD);
            s.addHot(lx + 4, y, lw - 10, 20, () -> profSel = n);
            y += 22;
        }
        s.scrollEnd(c);

        int dx = lx + lw + 4, dw = s.cx + s.cw - dx - 2;
        s.card(c, dx, s.cy, dw, s.ch);
        JsonObject o = find(all, "name", profSel);
        if (o == null) { text(c, "No players yet.", dx + 8, s.cy + 8, Ui.DIM); return; }
        String n = str(o, "name", "?");
        boolean me = bool(o, "me"), online = bool(o, "online"), priv = bool(o, "private");
        y = s.cy + 8;
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(dx + 8, y);
        c.getMatrices().scale(1.5f, 1.5f);
        c.drawText(tr(), Ui.trim(tr(), n, (int) ((dw - 16) / 1.5f)), 0, 0, Ui.TEXT, true);
        c.getMatrices().popMatrix();
        y += 15;
        String ti = str(o, "title", "");
        String status = (online ? "● online" : "○ offline") + (bool(o, "out") ? "  ·  ELIMINATED" : "");
        text(c, (ti.isEmpty() ? "" : "[" + ti + "]  ") + status, dx + 8, y, bool(o, "out") ? Ui.RED : online ? Ui.GREEN : Ui.DIM);
        y += 14;
        if (priv) {
            text(c, "This profile is private.", dx + 8, y + 4, Ui.DIM);
            y += 18;
        } else {
            int kills = num(o, "kills", 0), deaths = num(o, "deaths", 0);
            String kd = deaths == 0 ? String.valueOf(kills) : String.format("%.2f", kills / (double) deaths);
            long cn = lng(o, "coins", -1);
            String[][] tiles = {{"Kills", "" + kills}, {"Deaths", "" + deaths}, {"K/D", kd},
                {"Bot kills", "" + num(o, "botKills", 0)}, {"Strikes", "" + num(o, "strikes", 0)}, {"Events won", "" + num(o, "eventsWon", 0)},
                {"Best streak", "" + num(o, "bestStreak", 0)}, {"Achievements", "" + num(o, "achievements", 0)}, {"Coins", cn < 0 ? "?" : "◆" + cn}};
            int tw = (dw - 16 - 8) / 3;
            for (int i = 0; i < tiles.length; i++) {
                int tx = dx + 8 + (i % 3) * (tw + 4), ty = y + (i / 3) * 28;
                Ui.panel(c, tx, ty, tw, 25, Ui.CARD_HI, Ui.LINE);
                text(c, tiles[i][1], tx + (tw - tr().getWidth(tiles[i][1])) / 2, ty + 3, Ui.TEXT);
                text(c, tiles[i][0], tx + (tw - tr().getWidth(tiles[i][0])) / 2, ty + 14, Ui.DIM);
            }
            y += 86;
            List<String> bits = new ArrayList<>();
            if (num(o, "hearts", -1) >= 0) bits.add("♥ " + num(o, "hearts", 0));
            if (num(o, "lives", -1) >= 0) bits.add(num(o, "lives", 0) + " lives");
            for (String k : List.of("gem", "element", "glitch")) if (!str(o, k, "").isEmpty()) bits.add(k + ": " + str(o, k, ""));
            if (num(o, "streak", 0) > 0) bits.add("streak " + num(o, "streak", 0));
            if (!bits.isEmpty()) { text(c, Ui.trim(tr(), String.join("  ·  ", bits), dw - 16), dx + 8, y, Ui.CYAN); y += 12; }
        }
        long bty = lng(o, "bounty", 0);
        if (bty > 0) { text(c, "Wanted: " + coins(bty), dx + 8, y, Ui.RED); y += 12; }
        if (!me) {
            boolean iTrust = bool(o, "iTrust");
            if (bool(o, "trustsMe")) { text(c, "✔ Trusts you", dx + 8, y, Ui.GREEN); y += 12; }
            y = Math.max(y + 2, s.cy + s.ch - 44);
            int bw = (dw - 16 - 8) / 3;
            s.button(c, "prTrust", dx + 8, y, bw, 16, iTrust ? "Untrust" : "Trust", iTrust ? 2 : 3, online, () -> { send((iTrust ? "untrust " : "trust ") + n); o.addProperty("iTrust", !iTrust); });
            s.button(c, "prTpa", dx + 12 + bw, y, bw, 16, "Ask to TP", 0, online, () -> send("tpa " + n));
            s.button(c, "prBty", dx + 16 + bw * 2, y, bw, 16, "Bounty ◆100", 2, online && bool(data, "coinsOn"), () -> send("bounty " + n + " 100"));
            y += 20;
            if (bool(o, "out")) s.button(c, "prRev", dx + 8, y, dw - 16, 16, "Revive (uses a Revive Beacon)", 1, online, () -> send("revive " + n));
        } else {
            y = Math.max(y + 2, s.cy + s.ch - 24);
            s.button(c, "prSet", dx + 8, y, dw - 16, 16, "Edit privacy and alerts in Settings", 0, true, () -> s.switchTo("SETTINGS"));
        }
    }

    // ================================================================== COSMETICS

    void cosmetics(DrawContext c, long now) {
        JsonObject p = prof();
        String[][] kinds = {{"trail", "Trails"}, {"kill", "Kill effects"}, {"title", "Titles"}, {"chat", "Chat colours"}};
        int x = s.cx + 2;
        for (String[] k : kinds) x += s.pill(c, "ck" + k[0], x, s.cy, k[1], cosKind.equals(k[0]), Ui.PURPLE, () -> { cosKind = k[0]; FractureMenuScreen.scrolls.put("cos", 0); }) + 3;
        long bal = lng(p, "coins", 0);
        right(c, coins(bal), s.cx + s.cw - 4, s.cy + 3, Ui.GOLD);
        List<JsonObject> list = new ArrayList<>();
        boolean anyEq = false;
        for (JsonObject o : objs(arr("cosmetics"))) if (cosKind.equals(str(o, "kind", ""))) { list.add(o); anyEq |= bool(o, "equipped"); }
        JsonObject none = new JsonObject();
        none.addProperty("id", "none_" + cosKind); none.addProperty("name", "None"); none.addProperty("icon", "minecraft:barrier");
        none.addProperty("owned", true); none.addProperty("equipped", !anyEq); none.addProperty("price", 0);
        list.add(0, none);

        int top = s.cy + 18, h = s.ch - 18 - 30, cols = 3, colW = (s.cw - 4 - 6 - (cols - 1) * 4) / cols, rowH = 36;
        int sc = s.scrollBegin(c, "cos", s.cx + 2, top, s.cw - 4, h, (list.size() + cols - 1) / cols * rowH);
        JsonArray ach = arr("achievements");
        for (int i = 0; i < list.size(); i++) {
            int cxx = s.cx + 2 + (i % cols) * (colW + 4), y = top + (i / cols) * rowH - sc;
            if (y + rowH < top || y > top + h) continue;
            JsonObject o = list.get(i);
            String id = str(o, "id", ""), name = str(o, "name", id);
            boolean owned = bool(o, "owned"), eq = bool(o, "equipped");
            long price = lng(o, "price", 0);
            float hv = s.hov("cos" + id, cxx, y, colW, 32);
            Ui.panel(c, cxx, y, colW, 32, eq ? 0xC0183824 : Ui.lerp(Ui.CARD, Ui.CARD_HI, hv), eq ? Ui.GREEN : Ui.lerp(Ui.LINE, Ui.PURPLE, hv));
            c.drawItem(item(str(o, "icon", "barrier")), cxx + 4, y + 8);
            text(c, Ui.trim(tr(), name, colW - 28), cxx + 24, y + 5, cosKind.equals("chat") ? chatColor(str(o, "id", "").replace("chat_", ""), now, Ui.TEXT) : Ui.TEXT);
            String st; int col;
            if (eq) { st = "✔ Equipped"; col = Ui.GREEN; }
            else if (owned) { st = "Click to equip"; col = Ui.CYAN; }
            else if (price < 0) { st = "★ Achievement"; col = Ui.PURPLE; }
            else { st = coins(price); col = price <= bal ? Ui.GOLD : Ui.RED; }
            text(c, st, cxx + 24, y + 17, col);
            if (owned && !eq) s.addHot(cxx, y, colW, 32, () -> { send("cosmetic " + id); Ui.ping(1.5f); });
            else if (!owned && price > 0 && price <= bal) s.addHot(cxx, y, colW, 32, () -> { send("shop buy " + id); Ui.ping(1.8f); });
            if (!owned && price < 0) {
                String how = "Earn it from an achievement";
                for (JsonObject a : objs(ach)) if (name.equals(str(a, "reward", ""))) how = "Achievement: " + str(a, "name", "") + " - " + str(a, "desc", "");
                tip(cxx, y, colW, 32, name, how);
            } else if (!owned) tip(cxx, y, colW, 32, name, "Click to buy for " + coins(price));
        }
        s.scrollEnd(c);

        // chat preview
        int py = s.cy + s.ch - 26;
        Ui.panel(c, s.cx + 2, py, s.cw - 4, 26, 0xC0080510, Ui.LINE);
        text(c, "Preview", s.cx + 8, py + 3, Ui.DIM);
        String ti = str(p, "title", ""), me = str(data, "me", "You");
        int tx = s.cx + 8, ty = py + 14;
        if (!ti.isEmpty()) { String t = "[" + ti + "] "; text(c, t, tx, ty, Ui.GOLD); tx += tr().getWidth(t); }
        String pre = "<" + me + "> ";
        text(c, pre, tx, ty, Ui.TEXT); tx += tr().getWidth(pre);
        String msg = "gg! that orbital strike was crazy";
        String cc = str(p, "chatColor", "");
        if (cc.equals("rainbow")) {
            for (int i = 0; i < msg.length(); i++) {
                String ch = String.valueOf(msg.charAt(i));
                int col = 0xFF000000 | java.awt.Color.HSBtoRGB(((now / 1500f) + i * 0.05f) % 1f, 0.75f, 1f);
                text(c, ch, tx, ty, col); tx += tr().getWidth(ch);
            }
        } else text(c, msg, tx, ty, chatColor(cc, now, Ui.TEXT));
        String tr2 = str(p, "trail", ""), ke = str(p, "killEffect", "");
        right(c, "Trail: " + (tr2.isEmpty() ? "none" : tr2) + "  ·  Kill: " + (ke.isEmpty() ? "none" : ke), s.cx + s.cw - 8, py + 3, Ui.DIM);
    }

    static int chatColor(String name, long now, int def) {
        if (name.equals("rainbow")) return 0xFF000000 | java.awt.Color.HSBtoRGB((now / 1500f) % 1f, 0.75f, 1f);
        Formatting f = Formatting.byName(name);
        return f != null && f.getColorValue() != null ? 0xFF000000 | f.getColorValue() : def;
    }

    // ================================================================== INFO

    void info(DrawContext c, long now) {
        JsonObject info = obj(data, "info");
        int x0 = s.cx + 2, w0 = s.cw - 4;
        s.card(c, x0, s.cy, w0, s.ch);
        String name = str(info, "serverName", "Fracture SMP");
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(x0 + 8, s.cy + 8);
        c.getMatrices().scale(1.6f, 1.6f);
        Ui.gradientText(c, tr(), name, 0, 0, Ui.PURPLE, Ui.RED, now, true);
        c.getMatrices().popMatrix();
        String motd = str(info, "motd", "").replaceAll("§.", "");
        int y = s.cy + 24;
        if (!motd.isBlank()) { text(c, Ui.trim(tr(), motd, w0 - 16), x0 + 8, y, Ui.MUTED); }
        y += 14;
        int half = (w0 - 20) / 2, rx = x0 + 12 + half;
        s.title(c, "Rules", x0 + 8, y);
        int ly = y + 16, i = 1;
        for (String r : strings(arr(info, "rules"))) {
            if (ly > s.cy + s.ch - 12) break;
            text(c, i + ".", x0 + 8, ly, Ui.GOLD);
            ly = wrap(c, r, x0 + 22, ly, half - 16, Ui.TEXT, 3) + 3;
            i++;
        }
        s.title(c, "Active modes", rx, y);
        int my = y + 16, mx = rx;
        boolean any = false;
        for (JsonObject m : objs(arr("modes"))) {
            if (!bool(m, "on")) continue;
            any = true;
            String t = str(m, "title", "");
            int w = tr().getWidth(t) + 8;
            if (mx + w > rx + half) { mx = rx; my += 15; }
            chip(c, mx, my, t, Ui.GREEN);
            mx += w + 3;
        }
        if (!any) text(c, "Plain survival - no modes on.", rx, my, Ui.DIM);
        my += 20;
        s.title(c, "Earn coins ◆", rx, my);
        my += 15;
        for (String l : List.of("Defeat players and bots", "Win events and duels", "Claim your daily reward", "Finish quests and achievements", "Claim bounties"))
        { text(c, "• " + l, rx, my, Ui.MUTED); my += 10; }
        my += 6;
        s.title(c, "Keys", rx, my);
        my += 15;
        text(c, FractureClient.MENU_KEY.getBoundKeyLocalizedText().getString() + "  this menu", rx, my, Ui.MUTED); my += 10;
        text(c, FractureClient.keyName(1) + " / " + FractureClient.keyName(2) + "  power abilities", rx, my, Ui.MUTED);
        right(c, str(info, "version", "Fracture SMP"), x0 + w0 - 6, s.cy + s.ch - 12, Ui.DIM);
    }

    // ================================================================== SETTINGS

    void settings(DrawContext c, long now) {
        JsonObject set = obj(prof(), "settings");
        int half = (s.cw - 8) / 2, x0 = s.cx + 2, x1 = x0 + half + 4;
        s.card(c, x0, s.cy, half, s.ch);
        s.title(c, "On this server", x0 + 6, s.cy + 6);
        text(c, "Saved on your profile", x0 + 6, s.cy + 18, Ui.DIM);
        String[][] rows = {{"toasts", "Coin & quest pop-ups"}, {"trail", "Show my trail"}, {"killEffect", "My kill effects"},
            {"bountyAlerts", "Bounty alerts"}, {"privateProfile", "Private profile"}};
        int y = s.cy + 34;
        for (String[] r : rows) {
            boolean on = set.has(r[0]) ? bool(set, r[0]) : !r[0].equals("privateProfile");
            text(c, r[1], x0 + 8, y + 2, Ui.TEXT);
            s.toggle(c, "set" + r[0], x0 + half - 34, y, on, () -> { send("setting " + r[0] + (on ? " off" : " on")); set.addProperty(r[0], !on); });
            y += 20;
        }

        s.card(c, x1, s.cy, half, s.ch);
        s.title(c, "In this game", x1 + 6, s.cy + 6);
        text(c, "Saved on your computer", x1 + 6, s.cy + 18, Ui.DIM);
        y = s.cy + 34;
        boolean tight = s.ch < 250; // small window or big GUI scale: pack the rows closer
        Object[][] client = {{"Menu sounds", Ui.sounds, (Runnable) () -> Ui.sounds = !Ui.sounds},
            {"Menu animations", FractureMenuScreen.animations, (Runnable) () -> FractureMenuScreen.animations = !FractureMenuScreen.animations},
            {"Power HUD", PowerHud.enabled, (Runnable) () -> PowerHud.enabled = !PowerHud.enabled}};
        for (Object[] r : client) {
            text(c, (String) r[0], x1 + 8, y + 2, Ui.TEXT);
            s.toggle(c, "cl" + r[0], x1 + half - 34, y, (Boolean) r[1], () -> { ((Runnable) r[2]).run(); saveClient(); });
            y += tight ? 17 : 20;
        }
        y += tight ? 2 : 6;
        s.title(c, "Keys", x1 + 6, y);
        y += tight ? 13 : 16;
        String[][] keys = {{"Open menu", FractureClient.MENU_KEY.getBoundKeyLocalizedText().getString()}, {"Ability 1", FractureClient.keyName(1)}, {"Ability 2", FractureClient.keyName(2)}};
        for (String[] k : keys) {
            text(c, k[0], x1 + 8, y + 3, Ui.MUTED);
            int w = tr().getWidth(k[1]) + 10;
            Ui.panel(c, x1 + half - 8 - w, y, w, 14, Ui.CARD_HI, Ui.PURPLE);
            text(c, k[1], x1 + half - 3 - w, y + 3, Ui.TEXT);
            y += tight ? 16 : 18;
        }
        int lines = (s.cy + s.ch - 3 - (y + 2)) / 10; // only as many lines as fit in the card
        if (lines >= 1) wrap(c, lines >= 2 ? "Change keys in Options > Controls > Key Binds > Fracture SMP." : "Options > Controls > Key Binds", x1 + 8, y + 2, half - 16, Ui.DIM, Math.min(3, lines));
    }

    // ================================================================== client settings file

    static Path clientFile() { return FabricLoader.getInstance().getConfigDir().resolve("fracture-smp-client.json"); }

    static void loadClient() {
        try {
            if (!Files.exists(clientFile())) return;
            JsonObject o = JsonParser.parseString(Files.readString(clientFile())).getAsJsonObject();
            if (o.has("sounds")) Ui.sounds = o.get("sounds").getAsBoolean();
            if (o.has("animations")) FractureMenuScreen.animations = o.get("animations").getAsBoolean();
            if (o.has("hud")) PowerHud.enabled = o.get("hud").getAsBoolean();
        } catch (Exception ignored) {}
    }

    static void saveClient() {
        JsonObject o = new JsonObject();
        o.addProperty("sounds", Ui.sounds);
        o.addProperty("animations", FractureMenuScreen.animations);
        o.addProperty("hud", PowerHud.enabled);
        try { Files.writeString(clientFile(), o.toString()); } catch (Exception ignored) {}
    }

    /** Called once when the game starts. */
    public static void init() { loadClient(); }
}
