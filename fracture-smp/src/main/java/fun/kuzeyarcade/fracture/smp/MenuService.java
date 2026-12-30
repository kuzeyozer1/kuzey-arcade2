package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.bot.*;
import fun.kuzeyarcade.fracture.net.Net;
import fun.kuzeyarcade.fracture.orbital.OrbitalManager;
import fun.kuzeyarcade.fracture.orbital.OrbitalType;
import fun.kuzeyarcade.fracture.orbital.RadarPattern;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.*;

/** Builds the data the control menu shows, and runs menu buttons. */
public final class MenuService {
    private MenuService() {}

    /** Players with the menu open get fresh data every second. */
    static final Set<UUID> WATCHING = new HashSet<>();

    public static void send(ServerPlayerEntity p, String tab, boolean open) {
        if (!ServerPlayNetworking.canSend(p, Net.MenuDataS2C.ID)) {
            if (open) p.sendMessage(Msg.info("The Fracture menu needs the mod on your game too. Commands: /bot, /orbital, /event, /home, /smp"), false);
            return;
        }
        if (open) WATCHING.add(p.getUuid());
        Map<String, Object> data = build(p);
        if (open && tab != null && !tab.isEmpty()) data.put("openTab", tab);
        ServerPlayNetworking.send(p, new Net.MenuDataS2C(Config.gson().toJson(data), open));
    }

    /** Story mode's part of the menu, if story mode is in this jar. */
    static java.lang.reflect.Method STORY_MENU; static boolean storyLooked;
    static Object storyMenu(ServerPlayerEntity p) {
        if (!storyLooked) {
            storyLooked = true;
            try { STORY_MENU = Class.forName("fun.kuzeyarcade.fracture.story.StoryMode").getMethod("menuData", ServerPlayerEntity.class); } catch (Exception ignored) { }
        }
        try { return STORY_MENU == null ? null : STORY_MENU.invoke(null, p); } catch (Exception e) { return null; }
    }

    public static void closed(ServerPlayerEntity p) { WATCHING.remove(p.getUuid()); }

    public static void tick(MinecraftServer server) {
        if (server.getTicks() % 20 != 0 || WATCHING.isEmpty()) return;
        WATCHING.removeIf(id -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
            if (p == null) return true;
            send(p, "", false);
            return false;
        });
    }

    /** A menu button runs one of our commands as the player (all normal permission checks apply). */
    public static void action(ServerPlayerEntity p, String command) {
        String c = command.startsWith("/") ? command.substring(1) : command;
        String root = c.split(" ")[0].toLowerCase();
        Set<String> allowed = Set.of("farlands", "underworld", "bot", "orbital", "event", "home", "sethome", "delhome", "homes", "spawn", "setspawn", "back",
            "tpa", "tpahere", "tpaccept", "tpdeny", "stats", "leaderboard", "smp", "fracture", "menuclose",
            "kit", "coins", "pay", "shop", "daily", "quests", "bounty", "mode", "hearts", "lives", "withdraw", "revive",
            "ability", "power", "element", "gem", "glitch", "trust", "untrust", "manhunt", "cosmetic", "setting", "profile",
            "plugin", "preset", "claim", "unclaim", "clan", "ah", "crate", "forge", "legendary", "sit", "ec", "journal", "structures", "story", "simulate",
            // staff tab (each command checks for op itself)
            "mute", "unmute", "kick", "tempban", "freeze", "vanish", "staff", "grief", "/wand", "/undo", "/redo", "/desel");
        if (!allowed.contains(root)) return;
        if (root.equals("menuclose")) { closed(p); return; }
        MinecraftServer server = p.getEntityWorld().getServer();
        // parseAndExecute strips one leading slash, so World Edit's "/wand" needs its slash doubled
        server.getCommandManager().parseAndExecute(p.getCommandSource(), c.startsWith("/") ? "/" + c : c);
        send(p, "", false);
    }

    /** One kit as the Kits tab shows it (at most 12 items, so it stays small). */
    static Map<String, Object> kitInfo(ServerPlayerEntity p, Kits.Kit k) {
        Map<String, Object> km = new LinkedHashMap<>();
        km.put("id", k.id); km.put("name", k.name); km.put("icon", k.icon); km.put("desc", k.desc); km.put("category", k.category);
        km.put("cooldown", k.cooldownMinutes); km.put("locked", k.locked); km.put("random", k.random);
        long w = Msg.isOp(p) ? 0 : Kits.waitMs(p, k); // admins never wait
        km.put("wait", w == Long.MAX_VALUE ? -1 : w);
        List<Map<String, Object>> items = new ArrayList<>();
        for (var st : Kits.items(k)) {
            if (items.size() >= 12) break;
            items.add(Map.of("id", net.minecraft.registry.Registries.ITEM.getId(st.getItem()).toString(), "n", st.getCount(), "glint", st.hasGlint()));
        }
        km.put("items", items);
        km.put("count", k.items.size());
        if (k.pack) km.put("pack", true);
        return km;
    }

    static Map<String, Object> build(ServerPlayerEntity p) {
        MinecraftServer server = p.getEntityWorld().getServer();
        boolean op = Msg.isOp(p);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("me", p.getName().getString());
        m.put("op", op);
        m.put("online", server.getCurrentPlayerCount());
        m.put("maxPlayers", server.getMaxPlayerCount());
        m.put("mspt", Math.round(server.getAverageTickTime() * 10) / 10.0);
        List<String> names = new ArrayList<>();
        for (ServerPlayerEntity o : server.getPlayerManager().getPlayerList()) names.add(o.getName().getString());
        m.put("players", names);
        m.put("combat", CombatTag.secondsLeft(p));
        m.put("tpaRequests", Teleports.requestsFor(p.getUuid()));
        m.put("team", BotManager.playerTeam(p.getUuid()));

        Data.Stats s = Data.I.stats(p.getUuid(), p.getName().getString());
        m.put("stats", s);

        // homes
        List<Map<String, Object>> homes = new ArrayList<>();
        for (var e : Data.I.homes(p.getUuid()).entrySet())
            homes.add(Map.of("name", e.getKey(), "pos", e.getValue().pretty(), "dim", e.getValue().dim.replace("minecraft:", "")));
        m.put("homes", homes);
        m.put("maxHomes", Config.I.maxHomes);
        m.put("hasBack", Data.I.backs.containsKey(p.getUuidAsString()));

        // bots
        List<Map<String, Object>> bots = new ArrayList<>();
        for (BotEntity b : BotManager.all()) {
            if (b.isRemoved()) continue;
            Map<String, Object> bm = new LinkedHashMap<>();
            bm.put("name", b.botName);
            bm.put("difficulty", b.difficulty.name());
            bm.put("weapon", b.weapon);
            bm.put("armor", b.armor);
            bm.put("mode", b.mode.name());
            bm.put("team", b.team());
            bm.put("skin", b.skin());
            bm.put("hp", Math.round(b.getHealth()));
            bm.put("maxHp", Math.round(b.getMaxHealth()));
            bm.put("dist", b.getEntityWorld() == p.getEntityWorld() ? (int) b.distanceTo(p) : -1);
            bm.put("mine", p.getUuid().equals(b.owner));
            bots.add(bm);
        }
        m.put("bots", bots);
        m.put("botLimit", op ? Config.I.botLimitTotal : Config.I.botLimitPerPlayer);
        m.put("skins", BotManager.SKINS);
        m.put("weapons", BotManager.WEAPONS);
        m.put("armors", BotManager.ARMORS);
        m.put("builds", Schematic.available());
        m.put("activeBuilds", BuildTask.describe());

        // orbitals
        List<Map<String, Object>> cannons = new ArrayList<>();
        for (OrbitalType t : OrbitalType.values()) cannons.add(Map.of("id", t.name(), "title", t.title, "desc", t.desc));
        m.put("cannons", cannons);
        m.put("orbital", Data.I.orbital(p.getUuid()));
        List<String> pats = new ArrayList<>();
        for (RadarPattern r : RadarPattern.values()) pats.add(r.name());
        m.put("patterns", pats);
        m.put("mobs", new ArrayList<>(OrbitalManager.MOBS.keySet()));
        Long last = Data.I.lastStrike.get(p.getUuidAsString());
        long cd = op || last == null ? 0 : Math.max(0, Config.I.orbitalCooldownSeconds * 1000L - (System.currentTimeMillis() - last)) / 1000;
        m.put("cooldown", cd);
        m.put("cooldownMax", Config.I.orbitalCooldownSeconds);
        m.put("orbitalsAllowed", Config.I.orbitalsEnabled && (op || Config.I.orbitalsForEveryone || Modes.on(Modes.Mode.ORBITAL_WARS)));

        // Far Lands
        List<String> found = new ArrayList<>();
        Set<Integer> disc = Data.I.discovered.getOrDefault(p.getUuidAsString(), Set.of());
        synchronized (Data.I.outposts) {
            for (int i = 0; i < Data.I.outposts.size(); i++) if (op || disc.contains(i)) found.add(Data.I.outposts.get(i).pretty());
        }
        m.put("outposts", found);
        m.put("farLandsDistance", Config.I.outpostMinDistance);

        // events
        m.put("event", Events.info(p.getUuid()));

        // leaderboards
        Map<String, List<Map<String, Object>>> boards = new LinkedHashMap<>();
        boards.put("kills", top(st -> st.kills));
        boards.put("botKills", top(st -> st.botKills));
        boards.put("strikes", top(st -> st.strikes));
        boards.put("eventsWon", top(st -> st.eventsWon));
        boards.put("deaths", top(st -> st.deaths));
        m.put("boards", boards);

        extra(p, m, server, op);

        if (op) {
            m.put("config", Config.I);
            m.put("banned", Data.I.bannedItems);
            m.put("enchantLimits", Data.I.enchantLimits);
            m.put("activeStrikes", OrbitalManager.activeStrikes());
            m.put("staff", fun.kuzeyarcade.fracture.tools.Staff.info(p));
            m.put("we", fun.kuzeyarcade.fracture.tools.WorldEdit.info(p));
            m.put("battle", fun.kuzeyarcade.fracture.bot.Battles.info());
        }
        return m;
    }

    static void extra(ServerPlayerEntity p, Map<String, Object> m, MinecraftServer server, boolean op) {
        Profile pr = Data.I.profile(p);
        Economy.ensureQuests(p);
        long now = System.currentTimeMillis();

        Map<String, Object> me = new LinkedHashMap<>();
        me.put("coins", pr.coins);
        me.put("hearts", pr.hearts);
        me.put("maxHearts", Config.I.lifestealMaxHearts);
        me.put("lives", pr.lives);
        me.put("out", pr.eliminated);
        me.put("gem", pr.gem);
        me.put("carriedGem", Objects.requireNonNullElse(Powers.carriedGem(p), ""));
        me.put("gemEnergy", pr.gemEnergy);
        me.put("element", pr.element);
        me.put("glitch", pr.glitch);
        me.put("powerSource", pr.powerSource);
        me.put("sources", Powers.sources(p));
        me.put("streak", pr.streak);
        me.put("bestStreak", pr.bestStreak);
        me.put("bounty", Data.I.bounties.getOrDefault(p.getUuidAsString(), 0L));
        me.put("title", pr.title);
        me.put("trail", pr.trail);
        me.put("killEffect", pr.killEffect);
        me.put("chatColor", pr.chatColor);
        me.put("questsDone", pr.questsDone);
        me.put("walked", (long) pr.walked);
        me.put("mined", pr.blocksMined);
        me.put("mobKills", pr.mobKills);
        Map<String, Boolean> set = new LinkedHashMap<>();
        for (String k : List.of("toasts", "trail", "killEffect", "bountyAlerts", "privateProfile")) set.put(k, pr.setting(k));
        me.put("settings", set);
        m.put("profile", me);
        m.put("coinsOn", Config.I.coinsEnabled);

        // kits
        List<Map<String, Object>> kits = new ArrayList<>();
        for (Kits.Kit k : Kits.KITS) kits.add(kitInfo(p, k));
        m.put("kits", kits);
        m.put("unstableKits", UnstableKits.menu(p));
        m.put("structures", fun.kuzeyarcade.fracture.world.UnstableBuilds.menu(p));
        Object story = storyMenu(p);
        if (story != null) m.put("story", story);
        m.put("kitsOn", Config.I.kitsEnabled && (Config.I.kitsForEveryone || Msg.isOp(p)));
        m.put("kitsOpsOnly", !Config.I.kitsForEveryone);
        m.put("lag", Map.of("on", Config.I.lagStopper, "level", fun.kuzeyarcade.fracture.bot.LagStopper.level,
            "mspt", Math.round(fun.kuzeyarcade.fracture.bot.LagStopper.mspt * 10) / 10.0,
            "sleeping", fun.kuzeyarcade.fracture.bot.LagStopper.sleeping, "awake", fun.kuzeyarcade.fracture.bot.LagStopper.awake));

        // modes + powers
        List<Map<String, Object>> modes = new ArrayList<>();
        for (Modes.Mode md : Modes.Mode.values())
            modes.add(Map.of("id", md.name(), "title", md.title, "category", md.category, "icon", md.icon, "desc", md.desc, "on", Modes.on(md)));
        m.put("modes", modes);
        m.put("gems", Powers.describe(Powers.GEMS));
        m.put("glitches", Powers.describe(Powers.GLITCHES));
        m.put("elements", Powers.describe(Powers.ELEMENTS));
        List<String> out = new ArrayList<>(), runners = new ArrayList<>();
        for (ServerPlayerEntity o : server.getPlayerManager().getPlayerList()) {
            if (Data.I.profile(o).eliminated) out.add(o.getName().getString());
            if (Data.I.runners.contains(o.getUuidAsString())) runners.add(o.getName().getString());
        }
        m.put("eliminated", out);
        m.put("runners", runners);

        // shop + cosmetics
        List<Map<String, Object>> shop = new ArrayList<>();
        for (Economy.ShopItem it : Economy.SHOP) shop.add(Map.of("id", it.id(), "name", it.name(), "category", it.category(), "icon", it.icon(), "price", it.price()));
        m.put("shop", shop);
        List<Map<String, Object>> cos = new ArrayList<>();
        for (Economy.Cosmetic c : Economy.COSMETICS) {
            boolean eq = switch (c.kind()) { case "trail" -> c.value().equals(pr.trail); case "kill" -> c.value().equals(pr.killEffect); case "title" -> c.value().equals(pr.title); default -> c.value().equals(pr.chatColor); };
            cos.add(Map.of("id", c.id(), "kind", c.kind(), "name", c.name(), "price", c.price(), "icon", c.icon(), "owned", pr.owned.contains(c.id()) || op, "equipped", eq));
        }
        m.put("cosmetics", cos);

        // daily + quests + achievements
        Map<String, Object> daily = new LinkedHashMap<>();
        daily.put("streak", pr.dailyStreak);
        daily.put("wait", Economy.dailyWait(pr));
        boolean broken = now - pr.lastDaily > 48L * 3600_000 && pr.lastDaily > 0;
        daily.put("day", broken ? 0 : pr.dailyStreak % 7);
        daily.put("table", Economy.dailyTable());
        m.put("daily", daily);
        List<Map<String, Object>> qs = new ArrayList<>();
        for (Profile.Quest q : pr.quests) {
            Economy.QuestType t = Economy.questType(q.id);
            qs.add(Map.of("text", t == null ? q.id : String.format(t.text(), q.goal), "progress", q.progress, "goal", q.goal, "reward", q.reward, "done", q.claimed));
        }
        m.put("quests", qs);
        long msToMidnight = java.time.Duration.between(java.time.LocalDateTime.now(), java.time.LocalDate.now().plusDays(1).atStartOfDay()).toMillis();
        m.put("questReset", msToMidnight);
        List<Map<String, Object>> ach = new ArrayList<>();
        for (Economy.Achievement a : Economy.ACHIEVEMENTS) {
            Economy.Cosmetic c = Economy.cosmetic(a.unlocks());
            ach.add(Map.of("id", a.id(), "name", a.name(), "desc", a.desc(), "icon", a.icon(), "done", pr.achievements.contains(a.id()), "coins", a.coins(), "reward", c == null ? "" : c.name()));
        }
        m.put("achievements", ach);

        // bounties + profiles
        List<Map<String, Object>> bounties = new ArrayList<>();
        Data.I.bounties.entrySet().stream().filter(e -> e.getValue() > 0).sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).limit(20).forEach(e -> {
            Profile bp = Data.I.profiles.get(e.getKey());
            ServerPlayerEntity on = server.getPlayerManager().getPlayer(UUID.fromString(e.getKey()));
            bounties.add(Map.of("name", bp == null ? "?" : bp.name, "amount", e.getValue(), "online", on != null));
        });
        m.put("bounties", bounties);
        String target = "";
        if (!pr.bountyTarget.isEmpty()) { Profile tp = Data.I.profiles.get(pr.bountyTarget); if (tp != null) target = tp.name; }
        m.put("myTarget", target);

        List<Map<String, Object>> profiles = new ArrayList<>();
        List<Map.Entry<String, Profile>> entries = new ArrayList<>(Data.I.profiles.entrySet());
        entries.sort((a, b) -> {
            boolean ao = server.getPlayerManager().getPlayer(UUID.fromString(a.getKey())) != null, bo = server.getPlayerManager().getPlayer(UUID.fromString(b.getKey())) != null;
            if (ao != bo) return ao ? -1 : 1;
            return a.getValue().name.compareToIgnoreCase(b.getValue().name);
        });
        for (var e : entries) {
            if (profiles.size() >= 40) break;
            Profile o = e.getValue();
            if (o.name.isEmpty()) continue;
            Data.Stats st = Data.I.stats.get(e.getKey());
            boolean priv = o.setting("privateProfile") && !op && !e.getKey().equals(p.getUuidAsString());
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("name", o.name);
            pm.put("me", e.getKey().equals(p.getUuidAsString()));
            pm.put("online", server.getPlayerManager().getPlayer(UUID.fromString(e.getKey())) != null);
            pm.put("private", priv);
            pm.put("title", o.title);
            pm.put("coins", priv ? -1 : o.coins);
            pm.put("kills", st == null ? 0 : st.kills);
            pm.put("deaths", st == null ? 0 : st.deaths);
            pm.put("botKills", st == null ? 0 : st.botKills);
            pm.put("strikes", st == null ? 0 : st.strikes);
            pm.put("eventsWon", st == null ? 0 : st.eventsWon);
            pm.put("hearts", o.hearts);
            pm.put("lives", o.lives);
            pm.put("out", o.eliminated);
            pm.put("gem", o.gem);
            pm.put("element", o.element);
            pm.put("glitch", o.glitch);
            pm.put("streak", o.streak);
            pm.put("bestStreak", o.bestStreak);
            pm.put("achievements", o.achievements.size());
            pm.put("bounty", Data.I.bounties.getOrDefault(e.getKey(), 0L));
            pm.put("iTrust", pr.trusts.contains(e.getKey()));
            pm.put("trustsMe", o.trusts.contains(p.getUuidAsString()));
            profiles.add(pm);
        }
        m.put("profiles", profiles);

        // presets
        List<Map<String, Object>> presets = new ArrayList<>();
        for (Modes.Preset pr2 : Modes.PRESETS) {
            List<String> ms = new ArrayList<>();
            for (Modes.Mode md : pr2.modes()) ms.add(md.title);
            boolean active = true;
            for (Modes.Mode md : Modes.Mode.values()) if (Modes.on(md) != pr2.modes().contains(md)) active = false;
            presets.add(Map.of("id", pr2.id(), "title", pr2.title(), "icon", pr2.icon(), "desc", pr2.desc(), "modes", ms, "active", active));
        }
        m.put("presets", presets);

        // server plugins
        List<Map<String, Object>> plugins = new ArrayList<>();
        for (Plugins.Plugin pl : Plugins.Plugin.values())
            plugins.add(Map.of("id", pl.name(), "title", pl.title, "category", pl.category, "icon", pl.icon, "desc", pl.desc, "how", pl.how, "on", Plugins.on(pl)));
        m.put("plugins", plugins);
        m.put("claims", Claims.describe(p));
        Clans.Clan myClan = Clans.of(p.getUuidAsString());
        Map<String, Object> clans = new LinkedHashMap<>();
        clans.put("mine", myClan == null ? null : Clans.describe(myClan, true));
        clans.put("leader", myClan != null && myClan.leader.equals(p.getUuidAsString()));
        List<String> invites = new ArrayList<>();
        List<Map<String, Object>> allClans = new ArrayList<>();
        for (Clans.Clan cl : Data.I.clans.values()) {
            if (cl.invites.contains(p.getUuidAsString())) invites.add(cl.name);
            allClans.add(Clans.describe(cl, false));
        }
        allClans.sort((a, b) -> Integer.compare((Integer) b.get("kills"), (Integer) a.get("kills")));
        clans.put("invites", invites);
        clans.put("all", allClans);
        clans.put("cost", Config.I.clanCreateCost);
        clans.put("max", Config.I.clanMaxMembers);
        clans.put("colors", Clans.COLORS);
        m.put("clans", clans);
        Map<String, Object> ah = new LinkedHashMap<>();
        ah.put("listings", Auction.describe(p));
        ah.put("tax", Config.I.auctionTaxPercent);
        ah.put("max", Config.I.auctionMaxListings);
        net.minecraft.item.ItemStack hand = p.getMainHandStack();
        ah.put("hand", hand.isEmpty() ? "" : net.minecraft.registry.Registries.ITEM.getId(hand.getItem()).toString());
        ah.put("handName", hand.isEmpty() ? "" : hand.getCount() + "x " + hand.getName().getString());
        m.put("auction", ah);
        m.put("crates", Crates.describe(p));
        m.put("recipes", Recipes.all());
        m.put("legendary", Legendary.describe(p));

        // info
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("serverName", Config.I.serverName);
        info.put("rules", Config.I.rules);
        info.put("motd", server.getServerMotd());
        info.put("version", "Fracture SMP 2.1.1");
        m.put("info", info);
    }

    static List<Map<String, Object>> top(java.util.function.ToIntFunction<Data.Stats> f) {
        List<Map<String, Object>> out = new ArrayList<>();
        Data.I.stats.values().stream().filter(s -> f.applyAsInt(s) > 0)
            .sorted((a, b) -> Integer.compare(f.applyAsInt(b), f.applyAsInt(a))).limit(10)
            .forEach(s -> out.add(Map.of("name", s.name, "value", f.applyAsInt(s))));
        return out;
    }
}
