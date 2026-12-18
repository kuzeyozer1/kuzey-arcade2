package fun.kuzeyarcade.fracture.client.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fun.kuzeyarcade.fracture.client.MenuState;
import fun.kuzeyarcade.fracture.client.Ui;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;

import java.util.*;

import static fun.kuzeyarcade.fracture.client.MenuState.*;
import static fun.kuzeyarcade.fracture.client.ui.FractureMenuScreen.item;
import static fun.kuzeyarcade.fracture.client.ui.FractureMenuScreen.send;

/** v2.1 tabs: the Recipe Journal (with the Legendary Forge) and Server Plugins (claims, clans, auction house, crates). */
final class PluginTabs {
    final FractureMenuScreen s;
    final ExtraTabs x;
    PluginTabs(FractureMenuScreen s) { this.s = s; this.x = s.extra; }

    static String recipeCat = "All", recipeSel = null, forgeSel = "stormcaller", sub = "plugins";
    static final List<String> SUBS = List.of("plugins", "claims", "clans", "auction", "crates");
    static final Map<String, String> SUB_NAMES = Map.of("plugins", "Plugins", "claims", "Land Claims", "clans", "Clans", "auction", "Auction House", "crates", "Crates");

    static int rarityColor(String r) {
        return switch (r) { case "legendary" -> Ui.GOLD; case "epic" -> Ui.PURPLE; case "rare" -> Ui.CYAN; default -> Ui.MUTED; };
    }

    static String name(String id) {
        if (id.startsWith("#")) return "Any " + id.substring(1).replaceAll(".*:", "").replace('_', ' ');
        ItemStack st = item(id);
        return st.isEmpty() ? id : st.getName().getString();
    }

    void slot(DrawContext c, int x0, int y0, int size, String id, int border) {
        Ui.panel(c, x0, y0, size, size, 0xC0100A1A, border);
        if (id == null || id.isEmpty()) return;
        ItemStack st = id.startsWith("#") ? item("minecraft:barrier") : item(id);
        float sc = (size - 4) / 16f;
        x.mini(c, st, x0 + 2, y0 + 2, sc);
        x.tip(x0, y0, size, size, name(id), id);
    }

    // ================================================================== RECIPE JOURNAL

    void recipes(DrawContext c, long now) {
        List<String> cats = List.of("All", "Fracture items", "Special recipes", "Legendary Forge");
        x.cats(c, "rc", cats, recipeCat, v -> { recipeCat = v; FractureMenuScreen.scrolls.put("recipes", 0); }, s.cx + 2, s.cy);
        if (recipeCat.equals("Legendary Forge")) { forge(c, now); return; }
        List<JsonObject> list = new ArrayList<>();
        for (JsonObject r : ExtraTabs.objs(arr("recipes"))) if (recipeCat.equals("All") || recipeCat.equals(str(r, "category", ""))) list.add(r);
        int top = s.cy + 18, h = s.ch - 18, lw = (int) (s.cw * 0.42), lx = s.cx + 2;
        if (recipeSel == null || ExtraTabs.find(arr("recipes"), "file", recipeSel) == null) recipeSel = list.isEmpty() ? null : str(list.get(0), "file", null);
        int sc = s.scrollBegin(c, "recipes", lx, top, lw, h, list.size() * 21);
        int y = top - sc;
        for (JsonObject r : list) {
            String file = str(r, "file", ""), id = str(r, "id", "");
            boolean sel = file.equals(recipeSel);
            int w = lw - 6;
            if (y + 20 >= top && y <= top + h) {
                float hv = s.hov("rcp" + file, lx, y, w, 19);
                Ui.panel(c, lx, y, w, 19, sel ? Ui.CARD_HI : Ui.lerp(Ui.CARD, Ui.CARD_HI, hv), sel ? Ui.PURPLE : Ui.lerp(Ui.LINE, Ui.PURPLE, hv));
                c.drawItem(item(id), lx + 2, y + 2);
                x.text(c, Ui.trim(x.tr(), name(id), w - 24), lx + 21, y + 6, id.startsWith("fracture-smp:") ? Ui.CYAN : Ui.TEXT);
                s.addHot(lx, y, w, 19, () -> recipeSel = file);
            }
            y += 21;
        }
        s.scrollEnd(c);

        int dx = lx + lw + 2, dw = s.cx + s.cw - dx - 2;
        s.card(c, dx, top, dw, h);
        JsonObject r = ExtraTabs.find(arr("recipes"), "file", recipeSel);
        if (r == null) { x.text(c, "Pick a recipe.", dx + 6, top + 6, Ui.DIM); return; }
        String id = str(r, "id", "");
        y = top + 6;
        c.drawItem(item(id), dx + 6, y);
        s.title(c, Ui.trim(x.tr(), name(id), dw - 34), dx + 26, y + 4);
        y += 20;
        x.chip(c, dx + 6, y, str(r, "category", ""), id.startsWith("fracture-smp:") ? Ui.CYAN : Ui.GOLD);
        if (bool(r, "shapeless")) x.chip(c, dx + 12 + x.tr().getWidth(str(r, "category", "")) + 8, y, "Any shape", Ui.GREEN);
        y += 18;
        // the crafting grid
        int cell = 22, gx = dx + Math.max(6, (dw - (cell * 3 + 2 * 2 + 40 + cell + 8)) / 2), gy = y;
        JsonArray grid = arr(r, "grid");
        for (int i = 0; i < 9; i++) {
            String g = i < grid.size() ? grid.get(i).getAsString() : "";
            slot(c, gx + (i % 3) * (cell + 2), gy + (i / 3) * (cell + 2), cell, g, Ui.LINE);
        }
        int ax = gx + cell * 3 + 4 + 10, ay = gy + cell + 2 + cell / 2 - 4;
        float pulse = (float) (Math.sin(now / 300.0) * 0.5 + 0.5);
        x.text(c, "➡", ax + (int) (pulse * 3), ay, Ui.lerp(Ui.MUTED, Ui.GOLD, pulse));
        int rx = ax + 26, ry = gy + cell + 2 - 2;
        Ui.panel(c, rx - 2, ry - 2, cell + 8, cell + 8, Ui.alpha(Ui.GOLD, 0.2f), Ui.GOLD);
        slot(c, rx, ry, cell + 4, id, Ui.GOLD);
        int cnt = num(r, "count", 1);
        if (cnt > 1) x.text(c, "x" + cnt, rx + cell + 8, ry + cell - 4, Ui.TEXT);
        y = gy + cell * 3 + 4 + 8;
        y = x.wrap(c, str(r, "desc", ""), dx + 6, y, dw - 12, Ui.MUTED, 4) + 4;
        x.text(c, "Craft it in any crafting table.", dx + 6, Math.min(y, top + h - 12), Ui.DIM);
    }

    void forge(DrawContext c, long now) {
        List<JsonObject> list = ExtraTabs.objs(arr("legendary"));
        int top = s.cy + 18, h = s.ch - 18, lw = (int) (s.cw * 0.42), lx = s.cx + 2;
        int y = top;
        for (JsonObject w : list) {
            String id = str(w, "id", "");
            boolean sel = id.equals(forgeSel), forged = bool(w, "forged");
            int ww = lw - 6, col = 0xFF000000 | num(w, "color", 0xFFFFFF);
            float hv = s.hov("lg" + id, lx, y, ww, 32);
            Ui.panel(c, lx, y, ww, 32, sel ? Ui.CARD_HI : Ui.lerp(Ui.CARD, Ui.CARD_HI, hv), sel ? col : Ui.lerp(Ui.LINE, col, hv));
            c.drawItem(item("fracture-smp:" + id), lx + 3, y + 8);
            x.text(c, Ui.trim(x.tr(), str(w, "title", id), ww - 26), lx + 23, y + 5, col);
            String st = forged ? "Held by " + (str(w, "holder", "").isEmpty() ? "?" : str(w, "holder", "")) : bool(w, "ready") ? "Ready to forge!" : "Not forged yet";
            x.text(c, Ui.trim(x.tr(), st, ww - 26), lx + 23, y + 17, forged ? Ui.RED : bool(w, "ready") ? Ui.GREEN : Ui.DIM);
            s.addHot(lx, y, ww, 32, () -> forgeSel = id);
            y += 34;
            if (y > top + h - 30) break;
        }
        int dx = lx + lw + 2, dw = s.cx + s.cw - dx - 2;
        s.card(c, dx, top, dw, h);
        JsonObject w = ExtraTabs.find(arr("legendary"), "id", forgeSel);
        if (w == null) return;
        int col = 0xFF000000 | num(w, "color", 0xFFFFFF);
        y = top + 6;
        float bob = (float) Math.sin(now / 400.0) * 2;
        Ui.panel(c, dx + 6, y, 36, 36, Ui.alpha(col, 0.18f), col);
        x.mini(c, item("fracture-smp:" + forgeSel), dx + 8, y + 2 + bob, 2f);
        c.drawText(x.tr(), Ui.trim(x.tr(), str(w, "title", ""), dw - 56), dx + 48, y + 4, col, true);
        x.text(c, "★ LEGENDARY · one per server", dx + 48, y + 16, Ui.GOLD);
        x.text(c, str(w, "passive", ""), dx + 48, y + 27, Ui.GREEN);
        y += 42;
        x.text(c, "✦ " + str(w, "ability", "") + "  (" + num(w, "cooldown", 0) + "s)", dx + 6, y, Ui.CYAN); y += 10;
        y = x.wrap(c, str(w, "abilityDesc", ""), dx + 10, y, dw - 16, Ui.MUTED, 2);
        x.text(c, "⚔ On hit", dx + 6, y + 2, Ui.RED); y += 12;
        y = x.wrap(c, str(w, "hit", ""), dx + 10, y, dw - 16, Ui.MUTED, 2) + 4;
        c.fill(dx + 6, y, dx + dw - 6, y + 1, Ui.LINE); y += 5;
        boolean forged = bool(w, "forged");
        if (forged) {
            x.text(c, "Forged by " + str(w, "owner", "?"), dx + 6, y, Ui.MUTED); y += 11;
            x.text(c, "Now held by " + (str(w, "holder", "").isEmpty() ? "?" : str(w, "holder", "")), dx + 6, y, Ui.RED); y += 11;
            x.wrap(c, "Only one exists. Defeat the holder to take it!", dx + 6, y + 2, dw - 12, Ui.DIM, 2);
            return;
        }
        x.text(c, "Forge ingredients (from your inventory):", dx + 6, y, Ui.TEXT); y += 12;
        int ix = dx + 6;
        for (JsonObject n : ExtraTabs.objs(arr(w, "needs"))) {
            int have = num(n, "have", 0), need = num(n, "n", 1);
            boolean ok = have >= need;
            slot(c, ix + 5, y, 20, str(n, "id", ""), ok ? Ui.GREEN : Ui.RED);
            String t = Math.min(have, need) + "/" + need;
            x.text(c, t, ix + 15 - x.tr().getWidth(t) / 2, y + 22, ok ? Ui.GREEN : Ui.RED);
            ix += 34;
        }
        y += 34;
        boolean ready = bool(w, "ready");
        s.button(c, "forge" + forgeSel, dx + 6, Math.min(y, top + h - 22), dw - 12, 18, ready ? "⚒ FORGE " + str(w, "title", "").toUpperCase() : "Collect the ingredients first", ready ? 1 : 0, ready,
            () -> { send("forge " + forgeSel); Ui.ping(0.6f); });
    }

    // ================================================================== SERVER PLUGINS

    void plugins(DrawContext c, long now) {
        int px = s.cx + 2;
        for (String k : SUBS) px += s.pill(c, "ps" + k, px, s.cy, SUB_NAMES.get(k), k.equals(sub), Ui.CYAN, () -> sub = k) + 3;
        switch (sub) {
            case "claims" -> claims(c, now);
            case "clans" -> clans(c, now);
            case "auction" -> auction(c, now);
            case "crates" -> crates(c, now);
            default -> pluginList(c, now);
        }
    }

    void pluginList(DrawContext c, long now) {
        boolean op = bool(data, "op");
        List<JsonObject> list = ExtraTabs.objs(arr("plugins"));
        int top = s.cy + 18, h = s.ch - 18, cols = 2, colW = (s.cw - 4 - 6 - 4) / cols, rowH = 62;
        int sc = s.scrollBegin(c, "plugins", s.cx + 2, top, s.cw - 4, h, (list.size() + 1) / 2 * rowH);
        for (int i = 0; i < list.size(); i++) {
            JsonObject p = list.get(i);
            int x0 = s.cx + 2 + (i % cols) * (colW + 4), y0 = top + (i / cols) * rowH - sc;
            if (y0 + rowH < top || y0 > top + h) continue;
            String id = str(p, "id", "");
            boolean on = bool(p, "on");
            float hv = s.hov("pl" + id, x0, y0, colW, rowH - 4);
            Ui.panel(c, x0, y0, colW, rowH - 4, Ui.lerp(Ui.CARD, Ui.CARD_HI, hv), on ? Ui.alpha(Ui.GREEN, 0.6f + hv * 0.4f) : Ui.lerp(Ui.LINE, Ui.PURPLE, hv));
            c.drawItem(item(str(p, "icon", "barrier")), x0 + 4, y0 + 4);
            x.text(c, Ui.trim(x.tr(), str(p, "title", id), colW - 60), x0 + 24, y0 + 4, on ? Ui.TEXT : Ui.MUTED);
            x.text(c, str(p, "category", ""), x0 + 24, y0 + 14, Ui.DIM);
            if (op) s.toggle(c, "pt" + id, x0 + colW - 30, y0 + 5, on, () -> { send("plugin " + (on ? "off " : "on ") + id.toLowerCase()); p.addProperty("on", !on); });
            else x.chip(c, x0 + colW - 30, y0 + 4, on ? "ON" : "OFF", on ? Ui.GREEN : Ui.DIM);
            x.wrap(c, str(p, "desc", ""), x0 + 4, y0 + 25, colW - 8, Ui.MUTED, 2);
            x.text(c, Ui.trim(x.tr(), str(p, "how", ""), colW - 8), x0 + 4, y0 + 46, Ui.CYAN);
            x.tip(x0, y0 + 24, colW, 20, str(p, "title", ""), str(p, "desc", ""));
        }
        s.scrollEnd(c);
    }

    // ------------------------------------------------------------------ land claims

    void claims(DrawContext c, long now) {
        JsonObject cl = obj("claims");
        int top = s.cy + 18, h = s.ch - 18;
        int cell = Math.min(24, (h - 22) / 9), gw = cell * 9;
        int gx = s.cx + 4, gy = top + 4;
        Map<String, JsonObject> cells = new HashMap<>();
        for (JsonObject o : ExtraTabs.objs(arr(cl, "cells"))) cells.put(num(o, "dx", 0) + "," + num(o, "dz", 0), o);
        int ccx = num(cl, "cx", 0), ccz = num(cl, "cz", 0);
        Ui.panel(c, gx - 2, gy - 2, gw + 4, gw + 4, 0xE0100A1A, Ui.LINE);
        for (int dz = -4; dz <= 4; dz++) for (int dx = -4; dx <= 4; dx++) {
            int x0 = gx + (dx + 4) * cell, y0 = gy + (dz + 4) * cell;
            JsonObject o = cells.get(dx + "," + dz);
            String kind = o == null ? "" : str(o, "kind", "");
            int fill = switch (kind) { case "me" -> 0xC02A9A6A; case "friend" -> 0xC0287A9A; case "other" -> 0xC09A2A3A; default -> (dx + dz) % 2 == 0 ? 0x60302840 : 0x60282034; };
            float hv = s.hov("cc" + dx + "," + dz, x0, y0, cell, cell);
            c.fill(x0 + 1, y0 + 1, x0 + cell - 1, y0 + cell - 1, Ui.lerp(fill, 0xFFFFFFFF, hv * 0.25f));
            int cx2 = ccx + dx, cz2 = ccz + dz;
            String owner = o == null ? "Wilderness" : str(o, "name", "?") + "'s land";
            String action = kind.equals("me") ? "Click to unclaim" : o == null ? "Click to claim" : "";
            x.tip(x0, y0, cell, cell, "Chunk " + cx2 + ", " + cz2, owner, action);
            if (kind.equals("me")) s.addHot(x0, y0, cell, cell, () -> { send("unclaim chunk " + cx2 + " " + cz2); Ui.ping(0.8f); });
            else if (o == null) s.addHot(x0, y0, cell, cell, () -> { send("claim chunk " + cx2 + " " + cz2); Ui.ping(1.6f); });
        }
        // you are here
        int mx = gx + 4 * cell + cell / 2, my = gy + 4 * cell + cell / 2;
        float pulse = (float) (Math.sin(now / 250.0) * 0.5 + 0.5);
        c.fill(mx - 2, my - 2, mx + 2, my + 2, Ui.lerp(Ui.GOLD, 0xFFFFFFFF, pulse));
        int ly = gy + gw + 6;
        int lx = gx;
        for (Object[] l : new Object[][]{{"Yours", 0xFF2A9A6A}, {"Allowed", 0xFF287A9A}, {"Other", 0xFF9A2A3A}}) {
            c.fill(lx, ly + 1, lx + 7, ly + 8, (Integer) l[1]); x.text(c, (String) l[0], lx + 10, ly, Ui.MUTED); lx += 14 + x.tr().getWidth((String) l[0]) + 6;
        }

        int dx = gx + gw + 10, dw = s.cx + s.cw - dx - 2;
        s.card(c, dx, top, dw, h);
        int y = top + 6;
        s.title(c, "⛨ Your land", dx + 6, y); y += 16;
        int owned = num(cl, "owned", 0), limit = num(cl, "limit", 9);
        x.text(c, owned + " / " + limit + " chunks", dx + 6, y, Ui.TEXT);
        Ui.bar(c, dx + 6, y + 11, dw - 12, 4, limit == 0 ? 0 : owned / (float) limit, Ui.GREEN, Ui.CYAN);
        y += 20;
        String here = str(cl, "here", "");
        x.text(c, Ui.trim(x.tr(), "Standing in: " + (here.isEmpty() ? "Wilderness" : here + "'s land"), dw - 12), dx + 6, y, here.isEmpty() ? Ui.GREEN : Ui.GOLD); y += 14;
        int bw = dw - 12;
        s.button(c, "clHere", dx + 6, y, bw, 15, "Claim this chunk", 3, here.isEmpty() && owned < limit, () -> { send("claim"); Ui.ping(1.6f); }); y += 18;
        s.button(c, "clUn", dx + 6, y, bw, 15, "Unclaim this chunk", 2, here.equals(str(data, "me", "")), () -> send("unclaim")); y += 18;
        s.button(c, "clShow", dx + 6, y, bw, 15, "Show borders (10s)", 0, true, () -> send("claim show")); y += 18;
        s.button(c, "clBuy", dx + 6, y, bw, 15, "Buy +1 chunk  " + ExtraTabs.coins(lng(cl, "price", 300)), 0, true, () -> send("claim buy")); y += 20;
        x.wrap(c, "Trusted players and clanmates can build on your land. Click the map to claim nearby chunks.", dx + 6, y, dw - 12, Ui.DIM, 4);
    }

    // ------------------------------------------------------------------ clans

    void clans(DrawContext c, long now) {
        JsonObject cl = obj("clans");
        JsonObject mine = obj(cl, "mine");
        boolean in = mine.has("name");
        int top = s.cy + 18, h = s.ch - 18, lw = (int) (s.cw * 0.55), lx = s.cx + 2;
        s.card(c, lx, top, lw, h);
        int y = top + 6, bw = lw - 12;
        if (in) {
            int col = colorOf(str(mine, "color", "aqua"));
            Ui.panel(c, lx + 6, y, bw, 30, Ui.alpha(col, 0.15f), col);
            c.drawText(x.tr(), "[" + str(mine, "tag", "") + "] " + str(mine, "name", ""), lx + 12, y + 5, col, true);
            x.text(c, "Leader: " + str(mine, "leader", "") + "  ·  " + num(mine, "size", 1) + "/" + num(cl, "max", 10) + " members", lx + 12, y + 17, Ui.MUTED);
            y += 36;
            x.text(c, "⚔ " + num(mine, "kills", 0) + " kills   ⛨ " + num(mine, "land", 0) + " chunks   ◆ " + lng(mine, "bank", 0) + " in the bank", lx + 6, y, Ui.TEXT); y += 13;
            int mx = lx + 6;
            for (JsonElement e : arr(mine, "members")) {
                String n = e.getAsString();
                int w = x.tr().getWidth(n) + 8;
                if (mx + w > lx + lw - 6) { mx = lx + 6; y += 15; }
                x.chip(c, mx, y, n, n.equals(str(mine, "leader", "")) ? Ui.GOLD : col);
                mx += w + 3;
            }
            y += 18;
            boolean leader = bool(cl, "leader");
            if (leader) {
                x.text(c, "Invite an online player:", lx + 6, y, Ui.MUTED); y += 11;
                int ix = lx + 6;
                for (JsonElement e : arr("players")) {
                    String n = e.getAsString();
                    if (n.equals(str(data, "me", ""))) continue;
                    boolean member = false;
                    for (JsonElement m : arr(mine, "members")) if (m.getAsString().equals(n)) member = true;
                    if (member) continue;
                    int w = x.tr().getWidth("+ " + n) + 10;
                    if (ix + w > lx + lw - 6) break;
                    ix += s.pill(c, "ci" + n, ix, y, "+ " + n, false, Ui.GREEN, () -> { send("clan invite " + n); Ui.ping(1.5f); }) + 3;
                }
                y += 18;
                x.text(c, "Colour:", lx + 6, y + 2, Ui.MUTED);
                int cx2 = lx + 46;
                for (JsonElement e : arr(cl, "colors")) {
                    String cn = e.getAsString();
                    int cc = colorOf(cn);
                    boolean sel = cn.equals(str(mine, "color", ""));
                    float hv = s.hov("cc" + cn, cx2, y, 11, 11);
                    Ui.panel(c, cx2, y, 11, 11, cc, sel ? 0xFFFFFFFF : Ui.lerp(0xFF000000, 0xFFFFFFFF, hv * 0.6f));
                    s.addHot(cx2, y, 11, 11, () -> send("clan color " + cn));
                    cx2 += 13;
                    if (cx2 > lx + lw - 16) break;
                }
                y += 16;
            }
            int half = (bw - 4) / 2;
            s.button(c, "cdep", lx + 6, y, half, 15, "Deposit ◆100", 0, lng(ExtraTabs.prof(), "coins", 0) >= 100, () -> send("clan deposit 100"));
            if (leader) s.button(c, "cwd", lx + 10 + half, y, half, 15, "Withdraw ◆100", 0, lng(mine, "bank", 0) >= 100, () -> send("clan withdraw 100"));
            y += 18;
            s.button(c, "cleave", lx + 6, Math.min(y, top + h - 20), half, 15, "Leave clan", 2, true, () -> send("clan leave"));
            if (leader) s.button(c, "cdis", lx + 10 + half, Math.min(y, top + h - 20), half, 15, "Disband", 2, true, () -> send("clan disband"));
        } else {
            s.title(c, "⚑ Start a clan", lx + 6, y); y += 16;
            x.wrap(c, "Clanmates get a coloured [TAG] in chat, can't hurt each other and can build on each other's land.", lx + 6, y, bw, Ui.MUTED, 3);
            y += 32;
            var nf = s.clanField; var tf = s.tagField;
            nf.setVisible(true); nf.setX(lx + 6); nf.setY(y); nf.setWidth(bw - 64);
            tf.setVisible(true); tf.setX(lx + bw - 52); tf.setY(y); tf.setWidth(58);
            y += 20;
            long cost = lng(cl, "cost", 250);
            boolean ok = nf.getText().matches("[A-Za-z0-9_]{3,16}") && tf.getText().matches("[A-Za-z0-9]{2,5}");
            s.button(c, "ccreate", lx + 6, y, bw, 16, "Create clan" + (cost > 0 && bool(data, "coinsOn") ? "  " + ExtraTabs.coins(cost) : ""), 1, ok, () -> createClan());
            y += 22;
            List<String> inv = FractureMenuScreen.strings(arr(cl, "invites"));
            if (!inv.isEmpty()) {
                x.text(c, "Invites:", lx + 6, y, Ui.GOLD); y += 12;
                for (String n : inv) {
                    x.text(c, n, lx + 8, y + 3, Ui.TEXT);
                    s.button(c, "cj" + n, lx + lw - 60, y, 54, 14, "Join", 3, true, () -> { send("clan join " + n); Ui.ping(1.6f); });
                    y += 17;
                    if (y > top + h - 16) break;
                }
            } else x.text(c, "No invites yet.", lx + 6, y, Ui.DIM);
        }

        // clan leaderboard
        int dx = lx + lw + 4, dw = s.cx + s.cw - dx - 2;
        s.card(c, dx, top, dw, h);
        s.title(c, "🏆 Top clans", dx + 6, top + 6);
        List<JsonObject> all = ExtraTabs.objs(arr(cl, "all"));
        int sc = s.scrollBegin(c, "clans", dx + 2, top + 22, dw - 4, h - 24, all.size() * 24);
        y = top + 22 - sc;
        int rank = 1;
        for (JsonObject o : all) {
            int col = colorOf(str(o, "color", "aqua"));
            Ui.panel(c, dx + 4, y, dw - 10, 22, Ui.CARD_HI, Ui.alpha(col, 0.6f));
            x.text(c, "#" + rank++, dx + 8, y + 7, rank <= 4 ? Ui.GOLD : Ui.DIM);
            x.text(c, Ui.trim(x.tr(), "[" + str(o, "tag", "") + "] " + str(o, "name", ""), dw - 40), dx + 28, y + 3, col);
            x.text(c, Ui.trim(x.tr(), num(o, "size", 1) + " members · " + num(o, "kills", 0) + " kills", dw - 40), dx + 28, y + 12, Ui.DIM);
            y += 24;
        }
        if (all.isEmpty()) x.text(c, "No clans yet. Be the first!", dx + 8, top + 24, Ui.DIM);
        s.scrollEnd(c);
    }

    void createClan() {
        String n = s.clanField.getText().trim(), t = s.tagField.getText().trim();
        if (n.isEmpty() || t.isEmpty()) return;
        send("clan create " + n + " " + t);
        s.clanField.setText(""); s.tagField.setText("");
        Ui.ping(1.4f);
    }

    static int colorOf(String n) {
        return switch (n) {
            case "red" -> 0xFFFF5555; case "gold" -> 0xFFFFAA00; case "yellow" -> 0xFFFFFF55; case "green" -> 0xFF55FF55; case "dark_green" -> 0xFF00AA00;
            case "blue" -> 0xFF5555FF; case "dark_aqua" -> 0xFF00AAAA; case "light_purple" -> 0xFFFF55FF; case "dark_purple" -> 0xFFAA00AA;
            case "white" -> 0xFFFFFFFF; case "gray" -> 0xFFAAAAAA; default -> 0xFF55FFFF;
        };
    }

    // ------------------------------------------------------------------ auction house

    void auction(DrawContext c, long now) {
        JsonObject ah = obj("auction");
        long bal = lng(ExtraTabs.prof(), "coins", 0);
        int top = s.cy + 18;
        // sell bar
        Ui.panel(c, s.cx + 2, top, s.cw - 4, 24, Ui.CARD, Ui.LINE);
        String hand = str(ah, "hand", "");
        if (hand.isEmpty()) x.text(c, "Hold an item to sell it here.", s.cx + 8, top + 8, Ui.DIM);
        else {
            c.drawItem(item(hand), s.cx + 5, top + 4);
            x.text(c, Ui.trim(x.tr(), str(ah, "handName", ""), s.cw - 190), s.cx + 24, top + 8, Ui.TEXT);
        }
        var pf = s.priceField;
        pf.setVisible(true); pf.setX(s.cx + s.cw - 140); pf.setY(top + 4); pf.setWidth(70);
        boolean ok = !hand.isEmpty() && pf.getText().matches("[0-9]{1,8}") && !pf.getText().equals("0");
        s.button(c, "ahsell", s.cx + s.cw - 66, top + 4, 60, 16, "Sell", 3, ok, () -> sell());
        int listTop = top + 28, h = s.ch - 18 - 28;
        x.text(c, "Tax " + num(ah, "tax", 5) + "% · max " + num(ah, "max", 6) + " listings · they run 3 days", s.cx + 4, listTop - 1, Ui.DIM);
        x.right(c, "Balance: " + ExtraTabs.coins(bal), s.cx + s.cw - 4, listTop - 1, Ui.GOLD);
        listTop += 11; h -= 11;
        List<JsonObject> list = ExtraTabs.objs(arr(ah, "listings"));
        if (list.isEmpty()) { x.text(c, "Nothing for sale yet. Be the first seller!", s.cx + 6, listTop + 6, Ui.DIM); return; }
        int cols = 3, colW = (s.cw - 4 - 6 - (cols - 1) * 4) / cols, rowH = 44;
        int sc = s.scrollBegin(c, "ah", s.cx + 2, listTop, s.cw - 4, h, (list.size() + cols - 1) / cols * rowH);
        for (int i = 0; i < list.size(); i++) {
            JsonObject l = list.get(i);
            int x0 = s.cx + 2 + (i % cols) * (colW + 4), y0 = listTop + (i / cols) * rowH - sc;
            if (y0 + rowH < listTop || y0 > listTop + h) continue;
            long id = lng(l, "id", 0), price = lng(l, "price", 0);
            boolean mineL = bool(l, "mine");
            float hv = s.hov("ah" + id, x0, y0, colW, rowH - 4);
            Ui.panel(c, x0, y0, colW, rowH - 4, Ui.lerp(Ui.CARD, Ui.CARD_HI, hv), mineL ? Ui.alpha(Ui.CYAN, 0.7f) : Ui.lerp(Ui.LINE, Ui.GOLD, hv * 0.8f));
            JsonObject st = new JsonObject();
            st.addProperty("id", str(l, "item", "")); st.addProperty("n", num(l, "n", 1)); st.addProperty("glint", bool(l, "glint"));
            c.drawItem(ExtraTabs.stack(st), x0 + 4, y0 + 4);
            c.drawStackOverlay(x.tr(), ExtraTabs.stack(st), x0 + 4, y0 + 4);
            x.text(c, Ui.trim(x.tr(), str(l, "name", ""), colW - 26), x0 + 24, y0 + 4, Ui.TEXT);
            x.text(c, Ui.trim(x.tr(), "by " + str(l, "seller", "") + " · " + ExtraTabs.time(lng(l, "left", 0)), colW - 26), x0 + 24, y0 + 14, Ui.DIM);
            x.text(c, ExtraTabs.coins(price), x0 + 5, y0 + 27, price <= bal || mineL ? Ui.GOLD : Ui.RED);
            if (mineL) s.button(c, "ahc" + id, x0 + colW - 46, y0 + 24, 42, 13, "Cancel", 2, true, () -> send("ah cancel " + id));
            else s.button(c, "ahb" + id, x0 + colW - 40, y0 + 24, 36, 13, "Buy", 3, price <= bal, () -> { send("ah buy " + id); Ui.ping(1.8f); });
            List<String> tipL = new ArrayList<>(List.of(num(l, "n", 1) + "x " + str(l, "name", ""), "Seller: " + str(l, "seller", ""), "Price: " + ExtraTabs.coins(price)));
            for (JsonElement e : arr(l, "ench")) tipL.add("✦ " + e.getAsString());
            x.tip(x0, y0, 22, 22, tipL.toArray(new String[0]));
        }
        s.scrollEnd(c);
    }

    void sell() {
        String p = s.priceField.getText().trim();
        if (!p.matches("[0-9]{1,8}")) return;
        send("ah sell " + p);
        s.priceField.setText("");
        Ui.ping(1.5f);
    }

    // ------------------------------------------------------------------ crates

    static int seenSeq = -1;
    static long reelStart = 0;
    static String reelCrate = "";
    static int reelIndex = 0, reelSeed = 0, lastTick = -1;
    static String crateSel = "common";
    static final long REEL_MS = 3600;

    /** Spins the reel when a crate opens while the Crates page is showing; otherwise just remembers the count. */
    void watchCrates(boolean showing) {
        if (MenuState.updatedAt == 0) return;
        JsonObject cr = obj("crates");
        int seq = num(cr, "seq", 0);
        if (seenSeq < 0 || !showing) { seenSeq = seq; return; }
        if (seq != seenSeq) {
            seenSeq = seq; reelStart = System.currentTimeMillis(); reelCrate = str(cr, "last", ""); reelIndex = num(cr, "lastIndex", 0); reelSeed = seq; lastTick = -1;
        }
    }

    void crates(DrawContext c, long now) {
        JsonObject cr = obj("crates");
        List<JsonObject> crates = ExtraTabs.objs(arr(cr, "crates"));
        int top = s.cy + 18, n = Math.max(1, crates.size()), cw = (s.cw - 4 - (n - 1) * 4) / n, chh = 92;
        for (int i = 0; i < crates.size(); i++) {
            JsonObject k = crates.get(i);
            String id = str(k, "id", "");
            int col = 0xFF000000 | num(k, "color", 0xFFFFFF);
            int x0 = s.cx + 2 + i * (cw + 4);
            boolean sel = id.equals(crateSel);
            float hv = s.hov("cr" + id, x0, top, cw, chh);
            Ui.panel(c, x0, top, cw, chh, sel ? Ui.CARD_HI : Ui.lerp(Ui.CARD, Ui.CARD_HI, hv), sel ? col : Ui.lerp(Ui.LINE, col, hv));
            c.fillGradient(x0 + 1, top + 1, x0 + cw - 1, top + 30, Ui.alpha(col, 0.25f), 0);
            float bob = (float) Math.sin(now / 350.0 + i) * (1.5f + hv * 1.5f);
            x.mini(c, item(str(k, "icon", "chest")), x0 + cw / 2f - 12, top + 4 + bob, 1.5f);
            String nm = str(k, "name", id);
            c.drawText(x.tr(), nm, x0 + (cw - x.tr().getWidth(nm)) / 2, top + 30, col, true);
            int keys = num(k, "keys", 0);
            String kt = "🗝 " + keys + " key" + (keys == 1 ? "" : "s");
            x.text(c, kt, x0 + (cw - x.tr().getWidth(kt)) / 2, top + 42, keys > 0 ? Ui.TEXT : Ui.DIM);
            boolean spinning = now - reelStart < REEL_MS + 1500;
            s.button(c, "co" + id, x0 + 4, top + 54, cw - 8, 15, "Open", 1, keys > 0 && !spinning, () -> { send("crate open " + id); crateSel = id; });
            s.button(c, "cb" + id, x0 + 4, top + 72, cw - 8, 15, "Buy key " + ExtraTabs.coins(lng(k, "price", 0)), 0, true, () -> send("crate buy " + id));
            s.addHot(x0, top, cw, 52, () -> crateSel = id);
        }
        int y = top + chh + 4;
        long free = lng(cr, "freeWait", 0);
        s.button(c, "cfree", s.cx + 2, y, 150, 15, free <= 0 ? "🎁 Claim free Common key" : "Free key in " + ExtraTabs.time(free), free <= 0 ? 3 : 0, free <= 0, () -> { send("crate free"); Ui.ping(1.6f); });
        y += 19;

        JsonObject showCrate = ExtraTabs.find(arr(cr, "crates"), "id", now - reelStart < REEL_MS + 2500 ? reelCrate : crateSel);
        if (showCrate == null) return;
        List<JsonObject> rewards = ExtraTabs.objs(arr(showCrate, "rewards"));
        int areaH = s.cy + s.ch - y;
        if (now - reelStart < REEL_MS + 2500 && !rewards.isEmpty()) { reel(c, now, rewards, y, areaH); return; }
        // the prize list
        x.text(c, "Possible prizes in the " + str(showCrate, "name", "") + ":", s.cx + 4, y, Ui.MUTED);
        y += 11;
        int cols = 2, colW = (s.cw - 4 - 4) / cols;
        for (int i = 0; i < rewards.size(); i++) {
            JsonObject r = rewards.get(i);
            int x0 = s.cx + 2 + (i % cols) * (colW + 4), y0 = y + (i / cols) * 17;
            if (y0 + 16 > s.cy + s.ch) break;
            int rc = rarityColor(str(r, "rarity", "common"));
            c.fill(x0, y0, x0 + 2, y0 + 15, rc);
            x.mini(c, item(str(r, "icon", "barrier")), x0 + 4, y0, 0.9f);
            x.text(c, Ui.trim(x.tr(), str(r, "name", ""), colW - 60), x0 + 22, y0 + 4, Ui.TEXT);
            x.right(c, dbl(r, "chance", 0) + "%", x0 + colW - 4, y0 + 4, rc);
        }
    }

    /** The spinning prize reel after opening a crate. */
    void reel(DrawContext c, long now, List<JsonObject> rewards, int y, int areaH) {
        int cell = 30, n = 40, win = 34;
        Random r = new Random(reelSeed * 31L);
        int[] strip = new int[n];
        for (int i = 0; i < n; i++) strip[i] = r.nextInt(rewards.size());
        strip[win] = Math.min(reelIndex, rewards.size() - 1);
        float t = Math.min(1f, (now - reelStart) / (float) REEL_MS);
        float ease = 1 - (float) Math.pow(1 - t, 4);
        float jitter = (new Random(reelSeed).nextFloat() - 0.5f) * cell * 0.6f;
        float offset = ease * (win * cell + jitter * (1 - t));
        int h = Math.min(areaH - 4, 70), x0 = s.cx + 2, w = s.cw - 4, mid = x0 + w / 2;
        Ui.panel(c, x0, y, w, h, 0xF0100A1A, Ui.GOLD);
        c.enableScissor(x0 + 1, y + 1, x0 + w - 1, y + h - 1);
        for (int i = 0; i < n; i++) {
            float cxp = mid + i * cell - offset;
            if (cxp < x0 - cell || cxp > x0 + w + cell) continue;
            JsonObject rw = rewards.get(strip[i]);
            int rc = rarityColor(str(rw, "rarity", "common"));
            int bx = (int) (cxp - cell / 2f) + 1, by = y + 8;
            boolean winner = t >= 1 && i == win;
            Ui.panel(c, bx, by, cell - 2, cell - 2, Ui.alpha(rc, winner ? 0.5f : 0.18f), rc);
            x.mini(c, item(str(rw, "icon", "barrier")), bx + 3, by + 3, 1.4f);
        }
        c.disableScissor();
        // centre marker
        c.fill(mid - 1, y + 2, mid + 1, y + 8, Ui.GOLD);
        c.fill(mid - 1, y + cell + 6, mid + 1, y + cell + 12, Ui.GOLD);
        int tick = (int) (offset / cell);
        if (tick != lastTick && t < 1) { lastTick = tick; Ui.ping(1.2f + t * 0.8f); }
        JsonObject prize = rewards.get(strip[win]);
        if (t >= 1) {
            if (lastTick != -2) { lastTick = -2; Ui.ping(2f); }
            int rc = rarityColor(str(prize, "rarity", "common"));
            String msg = "You won: " + str(prize, "name", "") + "!";
            float pop = Math.min(1f, (now - reelStart - REEL_MS) / 250f);
            c.getMatrices().pushMatrix();
            c.getMatrices().translate(mid, y + cell + 22);
            float sc = 0.6f + 0.4f * pop;
            c.getMatrices().scale(sc, sc);
            c.drawText(x.tr(), msg, -x.tr().getWidth(msg) / 2, -4, rc, true);
            c.getMatrices().popMatrix();
            String rar = str(prize, "rarity", "common").toUpperCase();
            x.text(c, rar, mid - x.tr().getWidth(rar) / 2, y + cell + 32, Ui.alpha(rc, 0.8f));
        } else {
            String sp = "Spinning...";
            x.text(c, sp, mid - x.tr().getWidth(sp) / 2, y + cell + 18, Ui.MUTED);
        }
    }
}
