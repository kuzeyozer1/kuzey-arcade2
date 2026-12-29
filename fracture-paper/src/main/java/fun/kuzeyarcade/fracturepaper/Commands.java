package fun.kuzeyarcade.fracturepaper;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.*;

/** Every command in one place. */
public final class Commands implements TabExecutor {

    static long num(String s, long def) { try { return Long.parseLong(s); } catch (Exception e) { return def; } }

    static void out(CommandSender s, String err) { if (err != null) T.bad(s, err); }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        String c = cmd.getName().toLowerCase(Locale.ROOT);
        String a0 = a.length > 0 ? a[0].toLowerCase(Locale.ROOT) : "";
        Player p = s instanceof Player pl ? pl : null;
        boolean op = s.isOp();

        // staff tools work from the console too; World Edit needs a player
        if (Set.of("mute", "unmute", "tempban", "freeze", "vanish", "staff").contains(c)) return Tools.staff(s, c, a);
        if (c.startsWith("/") || c.equals("grief")) {
            if (p == null) { T.bad(s, "Only players can use this."); return true; }
            return c.equals("grief") ? Tools.grief(p, a) : Tools.worldEdit(p, c, a);
        }

        // console-friendly op commands first
        switch (c) {
            case "mode" -> {
                if (!op) return deny(s);
                if (a.length < 1) { T.msg(s, "Modes: " + names(Modes.Mode.values())); return true; }
                Modes.Mode m = Modes.Mode.parse(a[0]);
                if (m == null) { T.bad(s, "No mode called " + a[0] + ". Modes: " + names(Modes.Mode.values())); return true; }
                boolean on = a.length < 2 ? !Modes.on(m) : a[1].equalsIgnoreCase("on");
                out(s, Modes.toggle(m, on));
                return true;
            }
            case "preset" -> {
                if (!op) return deny(s);
                if (a.length < 1) { T.msg(s, "Presets: lifesteal, gems, chaos, elements, hardcore, off."); return true; }
                out(s, Modes.preset(a[0]));
                return true;
            }
            case "plugin" -> {
                if (a.length < 1) { if (p != null) Menu.plugins(p); else T.msg(s, "Plugins: " + names(Plugins.Plugin.values())); return true; }
                if (!op) return deny(s);
                Plugins.Plugin pl = Plugins.Plugin.parse(a[0]);
                if (pl == null) { T.bad(s, "No plugin called " + a[0] + "."); return true; }
                Plugins.toggle(pl);
                return true;
            }
            case "coins" -> {
                if (a.length >= 3 && op && (a0.equals("give") || a0.equals("take") || a0.equals("set"))) {
                    Player t = Bukkit.getPlayerExact(a[1]);
                    if (t == null) { T.bad(s, a[1] + " isn't online."); return true; }
                    long n = num(a[2], 0);
                    Profile pr = Store.I.profile(t);
                    pr.coins = a0.equals("give") ? pr.coins + n : a0.equals("take") ? Math.max(0, pr.coins - n) : n;
                    T.good(s, t.getName() + " has " + pr.coins + " " + T.COIN + ".");
                    return true;
                }
                if (p == null) return true;
                T.msg(p, "You have <gold>" + Economy.coins(p) + " " + T.COIN + "</gold>.");
                return true;
            }
            case "manhunt" -> {
                if (!op) return deny(s);
                if (a.length < 2) { T.msg(s, "/manhunt runner <player> · /manhunt remove <player> · /manhunt clear"); if (a0.equals("clear")) { Store.I.runners.clear(); T.good(s, "Runners cleared."); } return true; }
                Player t = Bukkit.getPlayerExact(a[1]);
                if (t == null) { T.bad(s, a[1] + " isn't online."); return true; }
                out(s, Modes.manhunt(t, !a0.equals("remove")));
                return true;
            }
            case "fgive" -> {
                if (!op) return deny(s);
                if (a.length < 1) { T.msg(s, "/fgive <item> [player] [count]. Items: " + String.join(", ", Items.IDS) + ", gem_<name>, " + names(Legendary.Weapon.values())); return true; }
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : p;
                if (t == null) { T.bad(s, "Who?"); return true; }
                var it = Items.byId(a0, (int) Math.max(1, Math.min(64, num(a.length > 2 ? a[2] : "1", 1))));
                if (it == null) { T.bad(s, "No item called " + a0 + "."); return true; }
                Items.give(t, it);
                T.good(s, "Gave " + a0 + " to " + t.getName() + ".");
                return true;
            }
        }

        if (c.equals("fracture") && (a0.equals("reload") || a0.equals("save"))) {
            if (!op) return deny(s);
            if (a0.equals("reload")) { FracturePlugin.get().reloadConfig(); Cfg.load(FracturePlugin.get().getConfig()); Kits.load(); }
            Store.save();
            T.good(s, a0.equals("reload") ? "Config and kits reloaded." : "Saved.");
            return true;
        }
        if (c.equals("legendary") && op && a.length >= 2 && a0.equals("free")) {
            Legendary.Weapon w = Legendary.Weapon.parse(a[1]);
            if (w == null) { T.bad(s, "Weapons: " + names(Legendary.Weapon.values())); return true; }
            String err = Legendary.free(w);
            if (err == null) T.good(s, w.title + " can be forged again."); else T.bad(s, err);
            return true;
        }

        if (p == null) { T.bad(s, "Players only."); return true; }

        switch (c) {
            case "fracture" -> Menu.main(p);
            case "kit" -> {
                if (a.length == 0) Menu.kits(p);
                else if (a0.equals("create") && op && a.length >= 2) { String err = Kits.create(p, a[1], (int) num(a.length > 2 ? a[2] : "10", 10)); if (err == null) T.good(p, "Kit " + a[1] + " saved from your inventory."); else T.bad(p, err); }
                else if ((a0.equals("everyone") || a0.equals("replace")) && op) {
                    boolean everyone = a0.equals("everyone");
                    boolean v = a.length > 1 ? a[1].equalsIgnoreCase("on") || a[1].equalsIgnoreCase("true") : !(everyone ? Store.I.kitsForEveryone : Store.I.kitsReplaceInventory);
                    if (everyone) Store.I.kitsForEveryone = v; else Store.I.kitsReplaceInventory = v;
                    Store.save();
                    T.good(p, (everyone ? "Kits for everyone: " : "Kit replaces inventory: ") + (v ? "on" : "off"));
                }
                else if (a0.equals("delete") && op && a.length >= 2) { String err = Kits.delete(a[1]); if (err == null) T.good(p, "Kit deleted."); else T.bad(p, err); }
                else out(p, Kits.claim(p, a[0]));
            }
            case "shop" -> { if (a.length > 0) out(p, Economy.buy(p, a[0])); else Menu.shop(p); }
            case "daily" -> out(p, Economy.daily(p));
            case "quests" -> Menu.daily(p);
            case "pay" -> {
                if (a.length < 2) { T.msg(p, "/pay <player> <amount>"); return true; }
                Player t = Bukkit.getPlayerExact(a[0]);
                if (t == null) { T.bad(p, a[0] + " isn't online."); return true; }
                String err = Economy.send(p, t, num(a[1], 0));
                if (err == null) T.good(p, "Sent " + a[1] + " " + T.COIN + " to " + t.getName() + "."); else T.bad(p, err);
            }
            case "bounty" -> {
                if (a.length < 2) { Menu.bounties(p); return true; }
                Player t = Bukkit.getPlayerExact(a[0]);
                if (t == null) { T.bad(p, a[0] + " isn't online."); return true; }
                out(p, Economy.placeBounty(p, t, num(a[1], 0)));
            }
            case "ability" -> Powers.use(p, a0.equals("2") ? 2 : 1);
            case "powers" -> Menu.powers(p);
            case "withdraw" -> { String err = Modes.withdraw(p, (int) num(a.length > 0 ? a[0] : "1", 1)); if (err == null) T.good(p, "Turned hearts into Heart Crystals."); else T.bad(p, err); }
            case "revive" -> {
                if (a.length < 1) { Menu.revive(p); return true; }
                Player t = Bukkit.getPlayerExact(a[0]);
                if (t == null) { T.bad(p, a[0] + " isn't online."); return true; }
                if (op) { if (Store.I.profile(t).eliminated) Modes.revive(t, null); else T.bad(p, t.getName() + " isn't out."); }
                else out(p, Modes.reviveWithBeacon(p, t));
            }
            case "trust", "untrust" -> {
                if (a.length < 1) { Menu.trust(p); return true; }
                Player t = Bukkit.getPlayerExact(a[0]);
                if (t == null) { T.bad(p, a[0] + " isn't online."); return true; }
                String err = Modes.trust(p, t, c.equals("trust"));
                if (err == null) T.good(p, (c.equals("trust") ? "You trust " : "You no longer trust ") + t.getName() + "."); else T.bad(p, err);
            }
            case "claim" -> {
                switch (a0) {
                    case "" -> out(p, Claims.claim(p));
                    case "map", "list" -> Menu.claims(p);
                    case "show" -> Claims.show(p);
                    case "trust", "untrust" -> { if (a.length < 2) T.msg(p, "/claim " + a0 + " <player>"); else out(p, Claims.trust(p, a[1], a0.equals("trust"))); }
                    default -> T.msg(p, "/claim · /claim map · /claim show · /claim trust <player> · /unclaim [all]");
                }
            }
            case "unclaim" -> out(p, a0.equals("all") ? Claims.unclaimAll(p) : Claims.unclaim(p));
            case "clan" -> clan(p, a);
            case "cc" -> { if (a.length == 0) T.msg(p, "/cc <message>"); else Clans.chat(p, String.join(" ", a)); }
            case "ah" -> {
                if (a0.equals("sell")) { if (a.length < 2) T.msg(p, "Hold an item: /ah sell <price>"); else out(p, Auction.sell(p, num(a[1], -1))); }
                else Auction.open(p, 0, a0.equals("mine"));
            }
            case "crate" -> {
                if (a0.equals("free")) out(p, Crates.freeKey(p));
                else if (a0.equals("open") && a.length > 1) out(p, Crates.open(p, a[1], true));
                else if (a0.equals("give") && op && a.length >= 3) {
                    Player t = Bukkit.getPlayerExact(a[1]);
                    Crates.Crate cr = Crates.get(a[2]);
                    if (t == null || cr == null) { T.bad(p, "/crate give <player> <common|rare|legendary> [n]"); return true; }
                    Store.I.profile(t).crateKeys.merge(cr.id(), (int) num(a.length > 3 ? a[3] : "1", 1), Integer::sum);
                    T.good(p, "Gave keys to " + t.getName() + ".");
                } else Crates.menu(p);
            }
            case "forge" -> {
                if (a.length == 0) { Legendary.menu(p); return true; }
                Legendary.Weapon w = Legendary.Weapon.parse(a[0]);
                if (w == null) T.bad(p, "Weapons: " + names(Legendary.Weapon.values())); else out(p, Legendary.forge(p, w));
            }
            case "legendary" -> Legendary.menu(p);
            case "journal" -> Recipes.open(p);
            case "ec" -> { if (Plugins.on(Plugins.Plugin.ENDER_CHEST)) p.openInventory(p.getEnderChest()); else T.bad(p, "The portable ender chest is off."); }
            case "sit" -> {
                if (!Plugins.on(Plugins.Plugin.SIT)) { T.bad(p, "Sitting is off."); return true; }
                if (!p.isOnGround()) { T.bad(p, "Stand on the ground first."); return true; }
                Gameplay.sit(p, p.getLocation().add(0, -0.05, 0));
            }
            case "sethome" -> out(p, Homes.set(p, a.length > 0 ? a[0] : "home"));
            case "home" -> out(p, Homes.go(p, a.length > 0 ? a[0] : null));
            case "delhome" -> { if (a.length < 1) T.msg(p, "/delhome <name>"); else out(p, Homes.del(p, a[0])); }
            case "homes" -> Menu.homes(p);
            case "spawn" -> { if (!Plugins.on(Plugins.Plugin.HOMES)) T.bad(p, "Teleports are off."); else Homes.warmup(p, Homes.spawn(), "spawn"); }
            case "setspawn" -> { if (!op) return deny(s); Store.I.spawn = Store.loc(p.getLocation()); T.good(p, "Spawn set here."); }
            case "tpa" -> {
                if (a.length < 1) { Menu.homes(p); return true; }
                Player t = Bukkit.getPlayerExact(a[0]);
                if (t == null) T.bad(p, a[0] + " isn't online."); else out(p, Homes.tpa(p, t));
            }
            case "tpaccept" -> out(p, Homes.accept(p, true));
            case "tpdeny" -> out(p, Homes.accept(p, false));
            default -> { return false; }
        }
        return true;
    }

    void clan(Player p, String[] a) {
        String sub = a.length > 0 ? a[0].toLowerCase(Locale.ROOT) : "";
        String arg = a.length > 1 ? a[1] : "";
        String err = switch (sub) {
            case "" , "info", "menu" -> { Menu.clans(p); yield null; }
            case "create" -> a.length < 3 ? "/clan create <name> <TAG>" : Clans.create(p, a[1], a[2]);
            case "invite" -> { Player t = Bukkit.getPlayerExact(arg); yield t == null ? "/clan invite <online player>" : Clans.invite(p, t); }
            case "join" -> arg.isEmpty() ? "/clan join <clan>" : Clans.join(p, arg);
            case "leave" -> Clans.leave(p);
            case "kick" -> arg.isEmpty() ? "/clan kick <player>" : Clans.kick(p, arg);
            case "disband" -> Clans.disband(p);
            case "color", "colour" -> arg.isEmpty() ? "Colours: " + String.join(", ", Clans.COLORS) : Clans.color(p, arg);
            case "deposit" -> Clans.deposit(p, num(arg, 0));
            case "withdraw" -> Clans.withdraw(p, num(arg, 0));
            case "chat" -> { Clans.chat(p, String.join(" ", Arrays.copyOfRange(a, 1, a.length))); yield null; }
            default -> "/clan create|invite|join|leave|kick|disband|color|deposit|withdraw|chat";
        };
        if (err != null) T.bad(p, err);
        else if (List.of("create", "invite", "kick", "color", "colour").contains(sub)) T.good(p, "Done.");
    }

    static boolean deny(CommandSender s) { T.bad(s, "Only ops can do that."); return true; }

    static String names(Enum<?>[] vals) {
        List<String> l = new ArrayList<>();
        for (Enum<?> v : vals) l.add(v.name().toLowerCase(Locale.ROOT));
        return String.join(", ", l);
    }

    // ------------------------------------------------------------ tab completion

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        String c = cmd.getName().toLowerCase(Locale.ROOT);
        List<String> opts = new ArrayList<>();
        List<String> online = new ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) online.add(o.getName());
        if (a.length == 1) switch (c) {
            case "mode" -> { for (Modes.Mode m : Modes.Mode.values()) opts.add(m.name().toLowerCase(Locale.ROOT)); }
            case "preset" -> { for (Modes.Preset pr : Modes.PRESETS) opts.add(pr.id()); }
            case "plugin" -> { for (Plugins.Plugin pl : Plugins.Plugin.values()) opts.add(pl.name().toLowerCase(Locale.ROOT)); }
            case "kit" -> { for (Kits.Kit k : Kits.KITS) opts.add(k.id); if (s.isOp()) { opts.add("create"); opts.add("delete"); opts.add("everyone"); opts.add("replace"); } }
            case "shop" -> { for (Economy.ShopItem i : Economy.SHOP) opts.add(i.id()); }
            case "claim" -> opts.addAll(List.of("map", "show", "trust", "untrust"));
            case "unclaim" -> opts.add("all");
            case "clan" -> opts.addAll(List.of("create", "invite", "join", "leave", "kick", "disband", "color", "deposit", "withdraw", "chat"));
            case "ah" -> opts.addAll(List.of("sell", "mine"));
            case "crate" -> opts.addAll(List.of("open", "free", "give"));
            case "forge" -> { for (Legendary.Weapon w : Legendary.Weapon.values()) opts.add(w.id()); }
            case "legendary" -> opts.add("free");
            case "ability" -> opts.addAll(List.of("1", "2"));
            case "coins" -> opts.addAll(List.of("give", "take", "set"));
            case "manhunt" -> opts.addAll(List.of("runner", "remove", "clear"));
            case "fgive" -> { opts.addAll(Items.IDS); for (Powers.Power g : Powers.GEMS) opts.add("gem_" + g.id()); for (Legendary.Weapon w : Legendary.Weapon.values()) opts.add(w.id()); }
            case "fracture" -> { if (s.isOp()) opts.addAll(List.of("reload", "save")); }
            case "mute", "unmute", "tempban", "freeze" -> opts.addAll(online);
            case "vanish" -> opts.addAll(List.of("on", "off"));
            case "staff" -> opts.add("list");
            case "grief" -> opts.addAll(List.of("here", "near", "player", "rollback"));
            case "/set", "/walls", "/outline", "/replace", "/sphere", "/hsphere" -> { for (Material m : Material.values()) if (m.isBlock() && !m.isLegacy()) opts.add(m.name().toLowerCase(Locale.ROOT)); }
            case "/paste" -> opts.add("-a");
            case "home", "delhome" -> { if (s instanceof Player p) opts.addAll(Store.I.profile(p).homes.keySet()); }
            case "pay", "bounty", "trust", "untrust", "tpa", "revive" -> opts.addAll(online);
            default -> {}
        }
        else if (a.length == 2) switch (c) {
            case "mode" -> opts.addAll(List.of("on", "off"));
            case "coins", "manhunt", "crate" -> opts.addAll(online);
            case "clan" -> { if (a[0].equalsIgnoreCase("invite")) opts.addAll(online); if (a[0].equalsIgnoreCase("color")) opts.addAll(Clans.COLORS); if (a[0].equalsIgnoreCase("join")) for (Clans.Clan cl : Store.I.clans.values()) opts.add(cl.name); }
            case "claim" -> opts.addAll(online);
            case "crate_open" -> {}
            case "legendary" -> { for (Legendary.Weapon w : Legendary.Weapon.values()) opts.add(w.id()); }
            case "fgive" -> opts.addAll(online);
            case "mute" -> opts.addAll(List.of("10m", "1h", "1d"));
            case "tempban" -> opts.addAll(List.of("30m", "1d", "7d"));
            case "grief" -> { if (a[0].equalsIgnoreCase("player") || a[0].equalsIgnoreCase("rollback")) opts.addAll(online); }
            case "/replace" -> { for (Material m : Material.values()) if (m.isBlock() && !m.isLegacy()) opts.add(m.name().toLowerCase(Locale.ROOT)); }
            case "/sphere", "/hsphere" -> opts.addAll(List.of("5", "10", "20"));
            default -> {}
        }
        else if (a.length == 3 && c.equals("crate") && a[0].equalsIgnoreCase("give")) opts.addAll(List.of("common", "rare", "legendary"));
        if (a.length == 2 && c.equals("crate") && a[0].equalsIgnoreCase("open")) { opts.clear(); opts.addAll(List.of("common", "rare", "legendary")); }
        String last = a.length == 0 ? "" : a[a.length - 1].toLowerCase(Locale.ROOT);
        opts.removeIf(o -> !o.toLowerCase(Locale.ROOT).startsWith(last));
        return opts;
    }
}
