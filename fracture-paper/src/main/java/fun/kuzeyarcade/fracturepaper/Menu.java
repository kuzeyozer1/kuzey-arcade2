package fun.kuzeyarcade.fracturepaper;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.*;

/** The /fracture chest menu. */
public final class Menu {
    private Menu() {}

    static final Material GLASS = Material.BLACK_STAINED_GLASS_PANE;

    static ItemStack head(OfflinePlayer who, String name, String... lore) {
        ItemStack h = Gui.icon(Material.PLAYER_HEAD, name, lore);
        SkullMeta m = (SkullMeta) h.getItemMeta();
        m.setOwningPlayer(who);
        h.setItemMeta(m);
        return h;
    }

    static void back(Gui g, int slot) { g.set(slot, Gui.icon(Material.OAK_DOOR, "<gray>← Back to menu"), c -> main(c.p())); }

    static String onOff(boolean b) { return b ? "<green>ON" : "<red>OFF"; }

    // ================================================================ main

    public static void main(Player p) {
        Profile pr = Store.I.profile(p);
        Gui g = new Gui(6, "<gradient:#7b5cff:#3fd0ff><b>" + T.esc(Cfg.serverName) + "</b></gradient>");
        List<String> active = new ArrayList<>();
        for (Modes.Mode m : Modes.Mode.values()) if (Modes.on(m)) active.add(m.title);
        g.set(4, head(p, "<yellow><b>" + p.getName(), "Coins: <gold>" + pr.coins + " " + T.COIN, "Kills: <white>" + pr.kills + "</white>  Deaths: <white>" + pr.deaths,
            Modes.on(Modes.Mode.LIFESTEAL) ? "Hearts: <red>" + pr.hearts : "", "Modes: <aqua>" + (active.isEmpty() ? "none" : String.join(", ", active))), c -> profile(c.p()));

        g.set(10, Gui.icon(Material.END_CRYSTAL, "<light_purple><b>SMP Modes", "Lifesteal, Gem Powers, Glitch,", "Orbital Wars and 8 more.", "Presets for one-click setups.", "", "<green>Click to open"), c -> modes(c.p()));
        g.set(11, Gui.icon(Material.AMETHYST_CLUSTER, "<aqua><b>My Powers", "Your gem, element or glitch.", "<yellow>F</yellow> = ability 1, <yellow>Sneak+F</yellow> = ability 2", "", "<green>Click to open"), c -> powers(c.p()));
        g.set(12, Gui.icon(Material.CHEST, "<gold><b>Kits", Kits.KITS.size() + " kits with cooldowns.", "", "<green>Click to open"), c -> kits(c.p()));
        g.set(13, Gui.icon(Material.EMERALD, "<green><b>Shop", "Spend your coins.", "You have <gold>" + pr.coins + " " + T.COIN, "", "<green>Click to open"), c -> shop(c.p()));
        g.set(14, Gui.icon(Material.CLOCK, "<yellow><b>Daily & Quests", Economy.dailyWait(pr) > 0 ? "Daily ready in " + T.time(Economy.dailyWait(pr)) : "<green>Your daily reward is ready!", "3 new quests every day.", "", "<green>Click to open"), c -> daily(c.p()));
        g.set(15, Gui.icon(Material.GOLD_INGOT, "<gold><b>Achievements", pr.achievements.size() + "/" + Economy.ACHIEVEMENTS.size() + " unlocked.", "Unlock titles for your name.", "", "<green>Click to open"), c -> profile(c.p()));
        g.set(16, Gui.icon(Material.TARGET, "<red><b>Bounties", "Put coins on someone's head.", "", "<green>Click to open"), c -> bounties(c.p()));

        g.set(19, Gui.icon(Material.BEACON, "<aqua><b>Server Plugins", Plugins.Plugin.values().length + " plugins, all switchable.", "", "<green>Click to open"), c -> plugins(c.p()));
        g.set(20, Gui.icon(Material.GRASS_BLOCK, "<green><b>Land Claims", "You own " + Claims.owned(p.getUniqueId().toString()) + "/" + Claims.limit(p) + " chunks.", "Map of the land around you.", "", "<green>Click to open"), c -> claims(c.p()));
        Clans.Clan clan = Clans.of(p);
        g.set(21, Gui.icon(Material.WHITE_BANNER, "<yellow><b>Clans", clan == null ? "You're not in a clan." : "Clan: " + Clans.tagOf(clan) + " " + clan.name, "", "<green>Click to open"), c -> clans(c.p()));
        g.set(22, Gui.icon(Material.GOLD_BLOCK, "<gold><b>Auction House", Store.I.auctions.size() + " items for sale.", "", "<green>Click to open"), c -> Auction.open(c.p(), 0, false));
        g.set(23, Gui.icon(Material.ENDER_CHEST, "<light_purple><b>Crates", "Spin for loot. Free key every 20h.", "", "<green>Click to open"), c -> Crates.menu(c.p()));
        g.set(24, Gui.glow(Gui.icon(Material.NETHERITE_SWORD, "<gradient:#ffcf40:#ff4a1a><b>Legendary Forge</b></gradient>", "Six one-of-a-kind weapons.", "", "<green>Click to open")), c -> Legendary.menu(c.p()));
        g.set(25, Gui.icon(Material.KNOWLEDGE_BOOK, "<yellow><b>Recipe Journal", Recipes.DEFS.size() + " special recipes.", "", "<green>Click to open"), c -> Recipes.open(c.p()));

        g.set(28, Gui.icon(Material.GOLDEN_HELMET, "<gold><b>Leaderboards", "Richest players and top killers.", "", "<green>Click to open"), c -> boards(c.p()));
        g.set(29, Gui.icon(Material.RED_BED, "<red><b>Homes & Teleport", pr.homes.size() + "/" + Cfg.maxHomes + " homes set.", "", "<green>Click to open"), c -> homes(c.p()));
        g.set(30, Gui.icon(Material.GOLDEN_CARROT, "<gold><b>Trust", "Trusted players can't hurt you", "(Trust Teams mode).", "", "<green>Click to open"), c -> trust(c.p()));
        g.set(31, Gui.icon(Material.ENDER_EYE, "<dark_purple><b>Ender Chest", "Open it anywhere.", "", "<green>Click to open"), c -> { if (Plugins.on(Plugins.Plugin.ENDER_CHEST)) c.p().openInventory(c.p().getEnderChest()); else T.bad(c.p(), "The portable ender chest is off."); });
        g.set(32, Gui.icon(Material.BOOK, "<white><b>Info & Rules", "Rules and every command.", "", "<green>Click to open"), c -> info(c.p()));
        if (Modes.anyElimination() && Items.countId(p, "revive_beacon") > 0)
            g.set(33, Gui.glow(Gui.icon(Material.BEACON, "<aqua><b>Revive a player", "Use a Revive Beacon.", "", "<green>Click to open")), c -> revive(c.p()));
        g.set(34, Gui.icon(Material.COMPARATOR, "<gray><b>Settings", "F key powers: " + onOff(pr.fKey), "", "<green>Click to switch"), c -> { Profile x = Store.I.profile(c.p()); x.fKey = !x.fKey; main(c.p()); });

        if (p.isOp()) g.set(43, Gui.icon(Material.SPYGLASS, "<aqua><b>Staff Tools", "Vanish, staff mode, mute, freeze,", "temp-ban, World Edit and the grief log.", "<gray>Only ops see this.", "", "<green>Click to open"), c -> Tools.menu(c.p()));
        g.set(49, Gui.icon(Material.BARRIER, "<red>Close"), c -> c.p().closeInventory());
        g.fill(GLASS);
        g.show(p);
    }

    // ================================================================ modes

    public static void modes(Player p) {
        boolean op = p.isOp();
        Gui g = new Gui(6, "<dark_gray>SMP Modes" + (op ? " · click to switch" : ""));
        Modes.Mode[] ms = Modes.Mode.values();
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23};
        for (int i = 0; i < ms.length; i++) {
            Modes.Mode m = ms[i];
            boolean on = Modes.on(m);
            List<String> lore = new ArrayList<>();
            lore.add("<dark_gray>" + m.category);
            lore.addAll(Gui.wrap(m.desc));
            lore.add("");
            lore.add("Status: " + onOff(on));
            if (op) lore.add("<yellow>Click to turn " + (on ? "off" : "on"));
            ItemStack icon = Gui.icon(m.icon, 1, (on ? "<green><b>" : "<white>") + m.title, lore);
            if (on) Gui.glow(icon);
            g.set(slots[i], icon, op ? c -> { Modes.toggle(m, !Modes.on(m)); modes(c.p()); } : null);
        }
        g.set(31, Gui.icon(Material.NETHER_STAR, "<gold><b>Quick presets ▼", "One click sets a whole mix of modes."));
        int[] ps = {37, 38, 39, 41, 42, 43};
        for (int i = 0; i < Modes.PRESETS.size(); i++) {
            Modes.Preset pr = Modes.PRESETS.get(i);
            List<String> lore = new ArrayList<>(Gui.wrap(pr.desc()));
            if (op) { lore.add(""); lore.add("<yellow>Click to use this preset"); }
            g.set(ps[i], Gui.icon(pr.icon(), 1, "<gold>" + pr.title(), lore), op ? c -> { Modes.preset(pr.id()); modes(c.p()); } : null);
        }
        back(g, 45);
        g.fill(GLASS);
        g.show(p);
    }

    // ================================================================ powers

    public static void powers(Player p) {
        Profile pr = Store.I.profile(p);
        Gui g = new Gui(5, "<dark_gray>My Powers");
        Powers.Power pw = Powers.active(p);
        if (pw == null) g.set(4, Gui.icon(Material.GRAY_DYE, "<gray>No power right now", "An op can turn on Gem Powers,", "Glitch Powers or Elemental SMP."));
        else {
            List<String> lore = new ArrayList<>();
            lore.add("Passive: <white>" + pw.passive());
            lore.add("<yellow>F</yellow>: " + pw.a1().name() + " <dark_gray>(" + pw.a1().cooldown() + "s) <gray>" + pw.a1().desc());
            lore.add("<yellow>Sneak+F</yellow>: " + pw.a2().name() + " <dark_gray>(" + pw.a2().cooldown() + "s) <gray>" + pw.a2().desc());
            if (pw.kind().equals("gem")) lore.add("Energy: <aqua>" + pr.gemEnergy + "/5");
            if (pw.kind().equals("glitch")) lore.add("Re-rolls in " + T.time(Math.max(0, pr.glitchRolled + Cfg.glitchRerollMinutes * 60_000L - System.currentTimeMillis())));
            if (Powers.sources(p).size() > 1) { lore.add(""); lore.add("<yellow>Click to switch power source"); }
            g.set(4, Gui.glow(Gui.icon(pw.icon(), 1, T.hex(pw.color()) + "<b>" + pw.name(), lore)), c -> { Powers.cycleSource(c.p()); powers(c.p()); });
            g.set(11, Gui.icon(Material.BLAZE_POWDER, "<yellow>Use: " + pw.a1().name(), pw.a1().desc()), c -> { c.p().closeInventory(); Powers.use(c.p(), 1); });
            g.set(15, Gui.icon(Material.BREEZE_ROD, "<yellow>Use: " + pw.a2().name(), pw.a2().desc()), c -> { c.p().closeInventory(); Powers.use(c.p(), 2); });
        }
        g.set(13, Gui.icon(Material.LEVER, "<white>F key powers: " + onOff(pr.fKey), "When off, F swaps hands as normal", "and you use /ability 1 or /ability 2."), c -> { Profile x = Store.I.profile(c.p()); x.fKey = !x.fKey; powers(c.p()); });
        if (Modes.on(Modes.Mode.ELEMENTAL)) {
            g.set(22, Gui.icon(Material.NETHER_STAR, "<white>Pick your element ▼", "Changing puts both abilities", "on full cooldown."));
            int[] slots = {28, 29, 30, 32, 33, 34};
            for (int i = 0; i < Powers.ELEMENTS.size(); i++) {
                Powers.Power e = Powers.ELEMENTS.get(i);
                boolean mine = e.id().equals(pr.element);
                ItemStack icon = Gui.icon(e.icon(), 1, T.hex(e.color()) + "<b>" + e.name() + (mine ? " ✔" : ""), List.of("Passive: <white>" + e.passive(), "F: " + e.a1().name(), "Sneak+F: " + e.a2().name()));
                if (mine) Gui.glow(icon);
                g.set(slots[i], icon, c -> {
                    Profile x = Store.I.profile(c.p());
                    if (e.id().equals(x.element)) return;
                    x.element = e.id();
                    x.powerSource = "element";
                    x.cooldowns.put("element:1", System.currentTimeMillis() + e.a1().cooldown() * 1000L);
                    x.cooldowns.put("element:2", System.currentTimeMillis() + e.a2().cooldown() * 1000L);
                    T.good(c.p(), "Your element is now " + e.name() + ".");
                    powers(c.p());
                });
            }
        }
        back(g, 36);
        g.fill(GLASS);
        g.show(p);
    }

    // ================================================================ kits

    public static void kits(Player p) {
        Gui g = new Gui(6, "<dark_gray>Kits");
        for (int i = 0; i < Kits.KITS.size() && i < 45; i++) {
            Kits.Kit k = Kits.KITS.get(i);
            long wait = p.isOp() ? 0 : Kits.waitMs(p, k);
            List<String> lore = new ArrayList<>();
            lore.add("<dark_gray>" + k.category + " · " + (k.cooldown < 0 ? "once" : k.cooldown == 0 ? "no wait" : "every " + T.time(k.cooldown * 60_000L)));
            lore.addAll(Gui.wrap(k.desc));
            lore.add("");
            if (!k.random) for (int j = 0; j < Math.min(6, k.items.size()); j++) lore.add("<white>• " + T.pretty(k.items.get(j).getType().name()) + (k.items.get(j).getAmount() > 1 ? " x" + k.items.get(j).getAmount() : ""));
            if (!k.random && k.items.size() > 6) lore.add("<dark_gray>+" + (k.items.size() - 6) + " more");
            lore.add("");
            lore.add(wait == 0 ? "<green>Click to claim!" : wait == Long.MAX_VALUE ? "<red>Already claimed" : "<red>Ready in " + T.time(wait));
            ItemStack icon = Gui.icon(k.icon, 1, (wait == 0 ? "<green>" : "<gray>") + "<b>" + k.name, lore);
            if (wait == 0) Gui.glow(icon);
            g.set(i, icon, c -> { String err = Kits.claim(c.p(), k.id); if (err != null) T.bad(c.p(), err); kits(c.p()); });
        }
        back(g, 45);
        if (p.isOp()) {
            boolean ev = Store.I.kitsForEveryone, rp = Store.I.kitsReplaceInventory;
            g.set(51, Gui.icon(ev ? Material.LIME_DYE : Material.GRAY_DYE, 1, "<yellow><b>Kits for everyone",
                    List.of("Off = only operators can claim kits.", "Ops never wait for cooldowns.", "", "Status: " + onOff(ev), "<yellow>Click to switch")),
                    c -> { Store.I.kitsForEveryone = !Store.I.kitsForEveryone; Store.save(); kits(c.p()); });
            g.set(52, Gui.icon(rp ? Material.LIME_DYE : Material.GRAY_DYE, 1, "<yellow><b>Kit replaces inventory",
                    List.of("On = claiming a kit clears your", "inventory, armour and offhand first.", "", "Status: " + onOff(rp), "<yellow>Click to switch")),
                    c -> { Store.I.kitsReplaceInventory = !Store.I.kitsReplaceInventory; Store.save(); kits(c.p()); });
        }
        if (p.isOp()) g.set(53, Gui.icon(Material.WRITABLE_BOOK, "<yellow>Make your own kit", "Fill your inventory, then type", "<white>/kit create <name> <minutes>", "<white>/kit delete <name>"));
        g.fill(GLASS);
        g.show(p);
    }

    // ================================================================ shop

    public static void shop(Player p) {
        Gui g = new Gui(6, "<dark_gray>Shop · " + Economy.coins(p) + " " + T.COIN);
        int i = 0;
        for (Economy.ShopItem s : Economy.SHOP) {
            boolean can = Economy.coins(p) >= s.price();
            ItemStack icon = s.make().get();
            var m = icon.getItemMeta();
            List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
            lore.add(T.i("<dark_gray>" + s.cat()));
            lore.add(T.i("<gold>" + s.price() + " " + T.COIN));
            lore.add(T.i(can ? "<green>Click to buy" : "<red>Not enough coins"));
            m.displayName(T.i("<white>" + s.name()));
            m.lore(lore);
            icon.setItemMeta(m);
            g.set(i++, icon, c -> { String err = Economy.buy(c.p(), s.id()); if (err != null) T.bad(c.p(), err); shop(c.p()); });
        }
        g.set(i, Gui.icon(Material.GRASS_BLOCK, "<white>Extra claim chunk", "<gold>" + Cfg.claimChunkPrice + " " + T.COIN, "Raises your claim limit by 1.", "<green>Click to buy"), c -> {
            if (!Economy.pay(c.p(), Cfg.claimChunkPrice)) T.bad(c.p(), "Not enough coins.");
            else { Store.I.profile(c.p()).extraClaims++; T.good(c.p(), "Claim limit is now " + Claims.limit(c.p()) + "."); }
            shop(c.p());
        });
        back(g, 45);
        g.set(49, Gui.icon(Material.SUNFLOWER, "<gold>Your coins: " + Economy.coins(p) + " " + T.COIN, "Earn coins: kills, quests, daily", "rewards, crates and the auction house."));
        g.fill(GLASS);
        g.show(p);
    }

    // ================================================================ daily & quests

    public static void daily(Player p) {
        Profile pr = Store.I.profile(p);
        Gui g = new Gui(5, "<dark_gray>Daily & Quests");
        long wait = Economy.dailyWait(pr);
        int today = (int) ((wait > 0 ? pr.dailyStreak - 1 : (System.currentTimeMillis() - pr.lastDaily > 48L * 3600_000 ? 0 : pr.dailyStreak)) % 7);
        for (int d = 0; d < 7; d++) {
            boolean got = wait > 0 ? d <= today : d < today;
            Material m = got ? Material.LIME_STAINED_GLASS_PANE : d == today && wait == 0 ? Material.GOLD_BLOCK : Material.GRAY_STAINED_GLASS_PANE;
            g.set(10 + d, Gui.icon(m, d + 1, (got ? "<green>" : "<white>") + "Day " + (d + 1), List.of("<gold>+" + Economy.DAILY[d] + " " + T.COIN, d == 6 ? "+ an Energy Shard" : "")));
        }
        g.set(4, Gui.glow(Gui.icon(wait == 0 ? Material.CHEST : Material.CLOCK, wait == 0 ? "<green><b>Claim today's reward!" : "<gray>Next reward in " + T.time(wait), "Streak: <white>" + pr.dailyStreak + " days", "Miss 2 days and it resets.")),
            c -> { String err = Economy.daily(c.p()); if (err != null) T.bad(c.p(), err); daily(c.p()); });
        int s = 29;
        for (Profile.Quest q : Economy.quests(p)) {
            Economy.QuestType t = Economy.quest(q.id);
            if (t == null) continue;
            int bars = (int) Math.round(10.0 * q.progress / q.goal);
            g.set(s, Gui.icon(q.done ? Material.LIME_DYE : Material.PAPER, (q.done ? "<green>✔ " : "<white>") + String.format(t.text(), q.goal),
                "<green>" + "|".repeat(bars) + "<dark_gray>" + "|".repeat(10 - bars) + " <white>" + q.progress + "/" + q.goal, "Reward: <gold>" + q.reward + " " + T.COIN));
            s += 2;
        }
        g.set(22, Gui.icon(Material.WRITABLE_BOOK, "<yellow>Today's quests ▼", "New quests every day (UTC)."));
        back(g, 36);
        g.fill(GLASS);
        g.show(p);
    }

    // ================================================================ profile & achievements

    public static void profile(Player p) {
        Profile pr = Store.I.profile(p);
        Gui g = new Gui(5, "<dark_gray>Profile & Achievements");
        g.set(4, head(p, "<yellow><b>" + p.getName() + (pr.title.isEmpty() ? "" : " <gray>" + T.esc(pr.title)), "Coins: <gold>" + pr.coins, "Kills: <white>" + pr.kills + "</white> · Deaths: <white>" + pr.deaths,
            "Best streak now: <white>" + pr.streak, "Mobs slain: <white>" + pr.mobKills, "Blocks mined: <white>" + pr.blocksMined, "Bounty on you: <red>" + pr.bounty));
        int s = 18;
        for (Economy.Achievement a : Economy.ACHIEVEMENTS) {
            boolean has = pr.achievements.contains(a.id());
            boolean using = a.name().equals(pr.title);
            ItemStack icon = Gui.icon(has ? a.icon() : Material.GRAY_DYE, (has ? "<gold>" : "<gray>") + a.name() + (using ? " <green>(title)" : ""), a.desc(), "Reward: <gold>" + a.reward() + " " + T.COIN,
                has ? "<yellow>Click to wear the title" : "<red>Locked");
            if (has) Gui.glow(icon);
            g.set(s++, icon, has ? c -> { Profile x = Store.I.profile(c.p()); x.title = a.name(); Clans.refresh(c.p()); profile(c.p()); } : null);
        }
        g.set(40, Gui.icon(Material.NAME_TAG, "<white>Remove title"), c -> { Store.I.profile(c.p()).title = ""; Clans.refresh(c.p()); profile(c.p()); });
        back(g, 36);
        g.fill(GLASS);
        g.show(p);
    }

    // ================================================================ bounties & boards

    public static void bounties(Player p) {
        Profile pr = Store.I.profile(p);
        Gui g = new Gui(5, "<dark_gray>Bounties");
        int s = 9;
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (s >= 36) break;
            Profile op = Store.I.profile(o);
            boolean me = o == p;
            g.set(s++, head(o, (op.bounty > 0 ? "<red>" : "<white>") + o.getName(), "Bounty: <gold>" + op.bounty + " " + T.COIN, me ? "<gray>That's you!" : "<yellow>Left: +100 · Right: +500"),
                me ? null : c -> { String err = Economy.placeBounty(c.p(), o, c.right() ? 500 : 100); if (err != null) T.bad(c.p(), err); bounties(c.p()); });
        }
        Player target = pr.bountyTarget.isEmpty() ? null : Economy.online(pr.bountyTarget);
        g.set(4, Gui.icon(Material.TARGET, "<red><b>Bounties", "Kill a player with a bounty to", "take all of it. Bounty Hunters mode", "gives you a secret target.",
            Modes.on(Modes.Mode.BOUNTY_HUNTERS) ? "Your target: <yellow>" + (target == null ? "none yet" : target.getName()) : ""));
        back(g, 36);
        g.fill(GLASS);
        g.show(p);
    }

    public static void boards(Player p) {
        Gui g = new Gui(5, "<dark_gray>Leaderboards");
        g.set(1, Gui.icon(Material.GOLD_BLOCK, "<gold><b>Richest ▼"));
        g.set(5, Gui.icon(Material.DIAMOND_SWORD, "<red><b>Top killers ▼"));
        int r = 0;
        for (var e : Economy.top(Comparator.comparingLong(x -> x.coins), 9)) {
            g.set(9 + (r / 4) * 9 + r % 4, head(Bukkit.getOfflinePlayer(UUID.fromString(e.getKey())), "<gold>#" + (r + 1) + " <white>" + e.getValue().name, "<gold>" + e.getValue().coins + " " + T.COIN));
            r++;
        }
        r = 0;
        for (var e : Economy.top(Comparator.comparingInt(x -> x.kills), 9)) {
            g.set(13 + (r / 4) * 9 + r % 4, head(Bukkit.getOfflinePlayer(UUID.fromString(e.getKey())), "<red>#" + (r + 1) + " <white>" + e.getValue().name, "<red>" + e.getValue().kills + " kills"));
            r++;
        }
        back(g, 36);
        g.fill(GLASS);
        g.show(p);
    }

    // ================================================================ plugins

    public static void plugins(Player p) {
        boolean op = p.isOp();
        Gui g = new Gui(5, "<dark_gray>Server Plugins" + (op ? " · click to switch" : ""));
        int s = 10;
        for (Plugins.Plugin pl : Plugins.Plugin.values()) {
            if (s % 9 == 8) s += 2;
            boolean on = pl.on();
            List<String> lore = new ArrayList<>();
            lore.add("<dark_gray>" + pl.category);
            lore.addAll(Gui.wrap(pl.desc));
            lore.add("<aqua>" + pl.how);
            lore.add("");
            lore.add("Status: " + onOff(on));
            if (op) lore.add("<yellow>Click to turn " + (on ? "off" : "on"));
            ItemStack icon = Gui.icon(pl.icon, 1, (on ? "<green><b>" : "<gray>") + pl.title, lore);
            if (on) Gui.glow(icon);
            g.set(s++, icon, op ? c -> { Plugins.toggle(pl); plugins(c.p()); } : null);
        }
        back(g, 36);
        g.fill(GLASS);
        g.show(p);
    }

    // ================================================================ claims map

    public static void claims(Player p) {
        if (!Plugins.on(Plugins.Plugin.LAND_CLAIMS)) { T.bad(p, "Land claims are off."); return; }
        Gui g = new Gui(6, "<dark_gray>Land Claims · " + Claims.owned(p.getUniqueId().toString()) + "/" + Claims.limit(p));
        Chunk here = p.getLocation().getChunk();
        String me = p.getUniqueId().toString();
        for (int row = 0; row < 5; row++) for (int col = 0; col < 9; col++) {
            int dx = col - 4, dz = row - 2;
            int cxn = here.getX() + dx, czn = here.getZ() + dz;
            String key = p.getWorld().getName() + "|" + cxn + "|" + czn;
            Claims.Claim c = Store.I.claims.get(key);
            boolean center = dx == 0 && dz == 0;
            Material m; String name; List<String> lore = new ArrayList<>();
            if (c == null) { m = center ? Material.LIGHT_GRAY_STAINED_GLASS : Material.GRAY_STAINED_GLASS_PANE; name = "<gray>Wilderness"; lore.add("<green>Click to claim"); }
            else if (c.owner.equals(me)) { m = center ? Material.LIME_STAINED_GLASS : Material.LIME_STAINED_GLASS_PANE; name = "<green>Your land"; lore.add("Trusted: " + c.trusted.size()); lore.add("<red>Click to unclaim"); }
            else if (Clans.sameIds(me, c.owner) || c.trusted.contains(me)) { m = Material.LIGHT_BLUE_STAINED_GLASS_PANE; name = "<aqua>" + c.ownerName + "'s land"; lore.add("You can build here."); }
            else { m = Material.RED_STAINED_GLASS_PANE; name = "<red>" + c.ownerName + "'s land"; lore.add("Protected."); }
            lore.add(0, "<dark_gray>Chunk " + cxn + ", " + czn + (center ? " · <yellow>you are here" : ""));
            ItemStack icon = center ? head(p, name, lore.toArray(new String[0])) : Gui.icon(m, 1, name, lore);
            g.set(row * 9 + col, icon, cl -> {
                Chunk ch = cl.p().getWorld().getChunkAt(cxn, czn);
                Claims.Claim cc = Store.I.claims.get(Claims.key(ch));
                String err = cc == null ? Claims.claim(cl.p(), ch, false) : cc.owner.equals(cl.p().getUniqueId().toString()) ? Claims.unclaim(cl.p(), ch) : "That's " + cc.ownerName + "'s land.";
                if (err != null) T.bad(cl.p(), err);
                claims(cl.p());
            });
        }
        back(g, 45);
        g.set(47, Gui.icon(Material.SPYGLASS, "<white>Show borders", "Particles around claimed chunks", "near you for 10 seconds."), c -> { c.p().closeInventory(); Claims.show(c.p()); });
        g.set(49, Gui.icon(Material.MAP, "<white>Key", "<green>Green</green>: yours", "<aqua>Blue</aqua>: clan or trusted", "<red>Red</red>: someone else's", "<gray>Gray</gray>: wilderness", "North is up.", "",
            Cfg.claimFreeChunks + " free chunks, then " + Cfg.claimChunkPrice + " " + T.COIN + " each.", "/claim trust <player> to share."));
        g.set(51, Gui.icon(Material.LAVA_BUCKET, "<red>Unclaim all", "<red>Shift-click to remove every claim"), c -> { if (c.shift()) { Claims.unclaimAll(c.p()); claims(c.p()); } });
        g.fill(GLASS);
        g.show(p);
    }

    // ================================================================ clans

    public static void clans(Player p) {
        if (!Plugins.on(Plugins.Plugin.CLANS)) { T.bad(p, "Clans are off."); return; }
        Clans.Clan clan = Clans.of(p);
        String me = p.getUniqueId().toString();
        if (clan == null) {
            Gui g = new Gui(5, "<dark_gray>Clans");
            g.set(4, Gui.icon(Material.WHITE_BANNER, "<yellow><b>Start a clan", "Costs " + Cfg.clanCost + " " + T.COIN + ". Type:", "<white>/clan create <name> <TAG>", "Then /clan invite <player>."));
            int s = 18;
            for (Clans.Clan c : Store.I.clans.values()) {
                if (s >= 36) break;
                boolean invited = c.invites.contains(me);
                g.set(s++, Gui.icon(invited ? Material.LIME_BANNER : Material.GRAY_BANNER, Clans.tagOf(c) + " <white>" + c.name, "Leader: " + Store.nameOf(c.leader), "Members: " + c.members.size() + "/" + Cfg.clanMax,
                    invited ? "<green>You're invited! Click to join" : "<gray>Ask the leader for an invite"), invited ? cl -> { String err = Clans.join(cl.p(), c.name); if (err != null) T.bad(cl.p(), err); clans(cl.p()); } : null);
            }
            back(g, 36);
            g.fill(GLASS);
            g.show(p);
            return;
        }
        boolean leader = clan.leader.equals(me);
        Gui g = new Gui(5, "<dark_gray>Clan " + clan.name);
        g.set(4, Gui.glow(Gui.icon(Material.WHITE_BANNER, Clans.tagOf(clan) + " <white><b>" + clan.name, "Leader: " + Store.nameOf(clan.leader), "Members: " + clan.members.size() + "/" + Cfg.clanMax,
            "Clanmates can't hurt each other", "and can build on each other's land.", "Clan chat: /cc <message>")));
        int s = 9;
        for (String m : clan.members) {
            if (s >= 27) break;
            OfflinePlayer op = Bukkit.getOfflinePlayer(UUID.fromString(m));
            boolean online = op.isOnline();
            g.set(s++, head(op, (online ? "<green>" : "<gray>") + Store.nameOf(m) + (m.equals(clan.leader) ? " <gold>★" : ""), online ? "online" : "offline",
                leader && !m.equals(me) ? "<red>Shift-click to kick" : ""), leader && !m.equals(me) ? c -> { if (c.shift()) { Clans.kick(c.p(), Store.nameOf(m)); clans(c.p()); } } : null);
        }
        g.set(29, Gui.icon(Material.GOLD_INGOT, "<gold>Bank: " + clan.bank + " " + T.COIN, "Left: put in 100", "Right: put in 1000", leader ? "Shift: take out 100 (leader)" : ""), c -> {
            String err = c.shift() ? Clans.withdraw(c.p(), 100) : Clans.deposit(c.p(), c.right() ? 1000 : 100);
            if (err != null) T.bad(c.p(), err);
            clans(c.p());
        });
        if (leader) g.set(31, Gui.icon(Material.MAGENTA_DYE, "<" + clan.color + ">Colour: " + clan.color, "Click for the next colour"), c -> {
            Clans.Clan cl = Clans.of(c.p());
            Clans.color(c.p(), Clans.COLORS.get((Clans.COLORS.indexOf(cl.color) + 1) % Clans.COLORS.size()));
            clans(c.p());
        });
        g.set(33, Gui.icon(Material.IRON_DOOR, leader ? "<red>Disband clan" : "<red>Leave clan", "<red>Shift-click to confirm"), c -> {
            if (!c.shift()) return;
            String err = leader ? Clans.disband(c.p()) : Clans.leave(c.p());
            if (err != null) T.bad(c.p(), err);
            main(c.p());
        });
        back(g, 36);
        g.fill(GLASS);
        g.show(p);
    }

    // ================================================================ homes, trust, revive, info

    public static void homes(Player p) {
        Profile pr = Store.I.profile(p);
        Gui g = new Gui(4, "<dark_gray>Homes & Teleport");
        int s = 10;
        for (String h : pr.homes.keySet()) {
            g.set(s++, Gui.icon(Material.RED_BED, "<white>" + h, "<green>Left: go there", "<red>Shift-click: delete"), c -> {
                if (c.shift()) { Homes.del(c.p(), h); homes(c.p()); }
                else { c.p().closeInventory(); String err = Homes.go(c.p(), h); if (err != null) T.bad(c.p(), err); }
            });
        }
        if (pr.homes.size() < Cfg.maxHomes)
            g.set(s, Gui.icon(Material.LIME_BED, "<green>Set a home here", "Named home" + (pr.homes.size() + 1) + ".", "Or type /sethome <name>"), c -> { Homes.set(c.p(), "home" + (Store.I.profile(c.p()).homes.size() + 1)); homes(c.p()); });
        g.set(16, Gui.icon(Material.COMPASS, "<aqua>Spawn", "Teleport to spawn."), c -> { c.p().closeInventory(); Homes.warmup(c.p(), Homes.spawn(), "spawn"); });
        int t = 19;
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o == p || t > 25) continue;
            g.set(t++, head(o, "<white>" + o.getName(), "<yellow>Click to ask to teleport"), c -> { c.p().closeInventory(); String err = Homes.tpa(c.p(), o); if (err != null) T.bad(c.p(), err); });
        }
        back(g, 27);
        g.fill(GLASS);
        g.show(p);
    }

    public static void trust(Player p) {
        Profile pr = Store.I.profile(p);
        Gui g = new Gui(4, "<dark_gray>Trust" + (Modes.on(Modes.Mode.TRUST_TEAMS) ? "" : " · Trust Teams is off"));
        int s = 0;
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o == p || s >= 27) continue;
            boolean mine = pr.trusts.contains(o.getUniqueId().toString());
            boolean theirs = Store.I.profile(o).trusts.contains(p.getUniqueId().toString());
            g.set(s++, head(o, (mine && theirs ? "<green>" : "<white>") + o.getName(), "You trust them: " + onOff(mine), "They trust you: " + onOff(theirs), mine && theirs ? "<green>Allies!" : "", "<yellow>Click to " + (mine ? "untrust" : "trust")),
                c -> { Modes.trust(c.p(), o, !Store.I.profile(c.p()).trusts.contains(o.getUniqueId().toString())); trust(c.p()); });
        }
        back(g, 27);
        g.fill(GLASS);
        g.show(p);
    }

    public static void revive(Player p) {
        Gui g = new Gui(4, "<dark_gray>Revive a player");
        int s = 0;
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (!Store.I.profile(o).eliminated || s >= 27) continue;
            g.set(s++, head(o, "<white>" + o.getName(), "<gray>Out of the game", "<aqua>Click to revive (uses 1 beacon)"), c -> { c.p().closeInventory(); String err = Modes.reviveWithBeacon(c.p(), o); if (err != null) T.bad(c.p(), err); });
        }
        if (s == 0) g.set(13, Gui.icon(Material.LIME_DYE, "<green>Nobody is out right now"));
        back(g, 27);
        g.fill(GLASS);
        g.show(p);
    }

    public static void info(Player p) {
        Gui g = new Gui(4, "<dark_gray>Info & Rules");
        List<String> rules = new ArrayList<>();
        int n = 1;
        for (String r : Cfg.rules) rules.add("<yellow>" + (n++) + ". <white>" + r);
        g.set(10, Gui.icon(Material.BOOK, 1, "<white><b>Rules", rules));
        g.set(12, Gui.icon(Material.COMMAND_BLOCK, "<white><b>Commands", "/fracture  this menu", "/kit /shop /daily /quests", "/claim /clan /ah /crate", "/forge /journal /ec /sit", "/sethome /home /spawn /tpa", "/trust /bounty /pay /coins", "/ability 1|2  /withdraw <n>"));
        g.set(14, Gui.icon(Material.AMETHYST_CLUSTER, "<white><b>Powers", "<yellow>F</yellow>: ability 1", "<yellow>Sneak + F</yellow>: ability 2", "or /ability 1 and /ability 2", "Turn F off in Settings."));
        g.set(16, Gui.icon(Material.REDSTONE_TORCH, "<white><b>For ops", "/fracture → SMP Modes / Plugins", "/mode <mode> on|off", "/preset <name>", "/plugin <name>", "/coins give <player> <n>", "/manhunt runner <player>", "/legendary free <weapon>", "/fracture reload"));
        g.set(22, Gui.icon(Material.NETHER_STAR, "<gradient:#7b5cff:#3fd0ff><b>Fracture SMP</b></gradient>", "Paper plugin " + FracturePlugin.get().getPluginMeta().getVersion(), "Made at kuzeyarcade.fun"));
        back(g, 27);
        g.fill(GLASS);
        g.show(p);
    }

    static boolean spectator(Player p) { return p.getGameMode() == GameMode.SPECTATOR; }
}
