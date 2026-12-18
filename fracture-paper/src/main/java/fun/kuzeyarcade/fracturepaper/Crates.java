package fun.kuzeyarcade.fracturepaper;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;
import java.util.function.Supplier;

/** Crates with a spinning reel. Keys are saved on your profile. */
public final class Crates {
    private Crates() {}

    public record Prize(String name, int weight, boolean epic, Material icon, Supplier<ItemStack> item, long coins) {}
    public record Crate(String id, String name, String color, Material icon, long price, List<Prize> prizes) {}

    static Prize p(String name, int w, Material icon, int n) { return new Prize(name, w, false, icon, () -> new ItemStack(icon, n), 0); }
    static Prize p(String name, int w, boolean epic, Material icon, Supplier<ItemStack> s) { return new Prize(name, w, epic, icon, s, 0); }
    static Prize coins(long n, int w, boolean epic) { return new Prize(n + " coins", w, epic, Material.SUNFLOWER, null, n); }

    static ItemStack book(Enchantment e, int lvl) {
        ItemStack b = new ItemStack(Material.ENCHANTED_BOOK);
        EnchantmentStorageMeta m = (EnchantmentStorageMeta) b.getItemMeta();
        m.addStoredEnchant(e, lvl, true);
        b.setItemMeta(m);
        return b;
    }

    static ItemStack key(String crate) {
        Crate c = get(crate);
        return Gui.glow(Gui.icon(Material.TRIPWIRE_HOOK, c.color + c.name + " Key", "Added to your keys."));
    }

    static ItemStack godSword() {
        ItemStack s = new ItemStack(Material.NETHERITE_SWORD);
        ItemMeta m = s.getItemMeta();
        m.displayName(T.i("<gradient:#ffcf40:#ff6a2b><b>Crate God Sword"));
        m.addEnchant(Enchantment.SHARPNESS, 5, true); m.addEnchant(Enchantment.UNBREAKING, 3, true); m.addEnchant(Enchantment.MENDING, 1, true);
        m.addEnchant(Enchantment.FIRE_ASPECT, 2, true); m.addEnchant(Enchantment.LOOTING, 3, true);
        s.setItemMeta(m);
        return s;
    }

    public static final List<Crate> CRATES = List.of(
        new Crate("common", "Common Crate", "<white>", Material.CHEST, 250, List.of(
            p("Iron Ingot x16", 18, Material.IRON_INGOT, 16), p("Golden Apple x2", 14, Material.GOLDEN_APPLE, 2), coins(150, 14, false),
            p("Ender Pearl x4", 12, Material.ENDER_PEARL, 4), p("Steak x32", 14, Material.COOKED_BEEF, 32), p("Diamond x2", 9, Material.DIAMOND, 2),
            p("XP Bottle x16", 8, Material.EXPERIENCE_BOTTLE, 16), p("Unbreaking III Book", 6, false, Material.ENCHANTED_BOOK, () -> book(Enchantment.UNBREAKING, 3)),
            p("Rare Key", 3, true, Material.TRIPWIRE_HOOK, () -> key("rare")), p("Energy Shard", 2, true, Material.AMETHYST_SHARD, () -> Items.shard(1)))),
        new Crate("rare", "Rare Crate", "<aqua>", Material.ENDER_CHEST, 700, List.of(
            p("Diamond x6", 16, Material.DIAMOND, 6), p("Golden Apple x6", 14, Material.GOLDEN_APPLE, 6), coins(600, 12, false),
            p("Mending Book", 10, false, Material.ENCHANTED_BOOK, () -> book(Enchantment.MENDING, 1)), p("Netherite Scrap x2", 10, Material.NETHERITE_SCRAP, 2),
            p("Totem of Undying", 8, Material.TOTEM_OF_UNDYING, 1), p("Orbital Core", 8, false, Material.HEAVY_CORE, () -> Items.core(1)), p("Shulker Box", 8, Material.SHULKER_BOX, 1),
            p("Heart Crystal", 4, true, Material.RED_DYE, () -> Items.heart(1)), p("Reroll Token", 4, true, Material.OMINOUS_TRIAL_KEY, Items::reroll),
            p("Legendary Key", 2, true, Material.TRIPWIRE_HOOK, () -> key("legendary")))),
        new Crate("legendary", "Legendary Crate", "<gold>", Material.GILDED_BLACKSTONE, 2000, List.of(
            p("Netherite Ingot x2", 18, Material.NETHERITE_INGOT, 2), coins(3000, 14, false), p("Enchanted Golden Apple", 14, Material.ENCHANTED_GOLDEN_APPLE, 1),
            p("Heart Crystal", 14, false, Material.RED_DYE, () -> Items.heart(1)), p("Crate God Sword", 10, true, Material.NETHERITE_SWORD, Crates::godSword),
            p("Elytra", 8, true, Material.ELYTRA, () -> new ItemStack(Material.ELYTRA)), p("Mace", 6, true, Material.MACE, () -> new ItemStack(Material.MACE)),
            p("Revive Beacon", 6, true, Material.BEACON, Items::revive), p("Reroll Token x2", 6, true, Material.OMINOUS_TRIAL_KEY, () -> { ItemStack r = Items.reroll(); r.setAmount(2); return r; }),
            p("Nether Star", 4, true, Material.NETHER_STAR, () -> new ItemStack(Material.NETHER_STAR)))));

    public static Crate get(String id) { for (Crate c : CRATES) if (c.id.equalsIgnoreCase(id)) return c; return null; }

    static final long FREE_KEY = 20L * 3600_000;
    static final Set<UUID> spinning = new HashSet<>();

    public static long freeWait(Player p) { return Math.max(0, Store.I.profile(p).lastFreeKey + FREE_KEY - System.currentTimeMillis()); }

    public static String freeKey(Player p) {
        long w = freeWait(p);
        if (w > 0) return "Your free key is ready in " + T.time(w) + ".";
        Profile pr = Store.I.profile(p);
        pr.lastFreeKey = System.currentTimeMillis();
        pr.crateKeys.merge("common", 1, Integer::sum);
        T.good(p, "+1 Common Key!");
        return null;
    }

    static Prize roll(Crate c, Random r) {
        int total = 0;
        for (Prize x : c.prizes) total += x.weight;
        int n = r.nextInt(total);
        for (Prize x : c.prizes) { n -= x.weight; if (n < 0) return x; }
        return c.prizes.get(0);
    }

    static ItemStack prizeIcon(Prize x) {
        ItemStack s = Gui.icon(x.icon, (x.epic ? "<light_purple><b>" : "<white>") + x.name, x.epic ? "<light_purple>EPIC" : "");
        return x.epic ? Gui.glow(s) : s;
    }

    /** Open with a key, or buy one with coins first. */
    public static String open(Player p, String id, boolean buy) {
        if (!Plugins.on(Plugins.Plugin.CRATES)) return "Crates are off.";
        Crate c = get(id);
        if (c == null) return "Crates: common, rare, legendary.";
        if (spinning.contains(p.getUniqueId())) return "Your crate is still spinning!";
        Profile pr = Store.I.profile(p);
        if (pr.keys(c.id) > 0) pr.crateKeys.merge(c.id, -1, Integer::sum);
        else if (!buy) return "You have no " + c.name + " key. Buy one for " + c.price + " " + T.COIN + ".";
        else if (!Economy.pay(p, c.price)) return "A " + c.name + " key costs " + c.price + " " + T.COIN + ".";
        spin(p, c);
        return null;
    }

    static void spin(Player p, Crate c) {
        Random r = new Random();
        Prize win = roll(c, r);
        List<Prize> reel = new ArrayList<>();
        for (int i = 0; i < 40; i++) reel.add(roll(c, r));
        int stop = 30;
        reel.set(stop + 4, win);
        Gui g = new Gui(3, c.color + "<b>" + c.name);
        g.fill(Material.GRAY_STAINED_GLASS_PANE);
        g.set(4, Gui.icon(Material.HOPPER, "<yellow>▼"));
        g.set(22, Gui.icon(Material.HOPPER, "<yellow>▲"));
        spinning.add(p.getUniqueId());
        g.show(p);
        new BukkitRunnable() {
            int step = 0, wait = 0, delay = 1;
            @Override public void run() {
                if (!p.isOnline()) { give(p, c, win); cancel(); return; }
                if (wait-- > 0) return;
                for (int i = 0; i < 9; i++) g.getInventory().setItem(9 + i, prizeIcon(reel.get(step + i)));
                T.sound(p, Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.2f + step * 0.02f);
                if (step >= stop) {
                    for (int i = 0; i < 9; i++) if (i != 4) g.getInventory().setItem(9 + i, Gui.icon(Material.BLACK_STAINED_GLASS_PANE, " "));
                    for (int s : new int[]{0, 1, 2, 3, 5, 6, 7, 8, 18, 19, 20, 21, 23, 24, 25, 26})
                        g.getInventory().setItem(s, Gui.icon(win.epic ? Material.MAGENTA_STAINED_GLASS_PANE : Material.LIME_STAINED_GLASS_PANE, " "));
                    give(p, c, win);
                    cancel();
                    return;
                }
                step++;
                if (step > stop - 12) delay++;
                wait = delay;
            }
        }.runTaskTimer(FracturePlugin.get(), 2, 1);
    }

    static void give(Player p, Crate c, Prize x) {
        spinning.remove(p.getUniqueId());
        if (x.coins > 0) Economy.add(p, x.coins, "from the " + c.name);
        else if (x.name.endsWith("Key")) Store.I.profile(p).crateKeys.merge(x.name.startsWith("Rare") ? "rare" : "legendary", 1, Integer::sum);
        else Items.give(p, x.item.get());
        T.sound(p, x.epic ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.1f);
        T.good(p, "You won: " + x.name + "!");
        if (x.epic) { T.all("<light_purple>✦ " + p.getName() + " won <b>" + x.name + "</b> from a " + c.name + "!"); if (c.id.equals("legendary") || x.epic) Economy.unlock(p, "lucky"); }
        Economy.progress(p, "crate", 1);
    }

    public static void menu(Player p) {
        if (!Plugins.on(Plugins.Plugin.CRATES)) { T.bad(p, "Crates are off."); return; }
        Profile pr = Store.I.profile(p);
        Gui g = new Gui(4, "<dark_gray>🎁 Crates");
        int[] slots = {11, 13, 15};
        for (int i = 0; i < CRATES.size(); i++) {
            Crate c = CRATES.get(i);
            List<String> lore = new ArrayList<>();
            lore.add("Keys: <white>" + pr.keys(c.id));
            lore.add("Key price: <gold>" + c.price + " " + T.COIN);
            lore.add("");
            int total = c.prizes.stream().mapToInt(Prize::weight).sum();
            for (Prize x : c.prizes) lore.add((x.epic ? "<light_purple>" : "<white>") + x.name + " <dark_gray>" + Math.round(x.weight * 100.0 / total) + "%");
            lore.add("");
            lore.add(pr.keys(c.id) > 0 ? "<green>Click to open with a key" : "<yellow>Click to buy a key and open");
            g.set(slots[i], Gui.icon(c.icon, 1, c.color + "<b>" + c.name, lore), cl -> { String err = open(cl.p(), c.id, true); if (err != null) { T.bad(cl.p(), err); menu(cl.p()); } });
        }
        long w = freeWait(p);
        g.set(31, Gui.icon(Material.TRIPWIRE_HOOK, w > 0 ? "<gray>Free key in " + T.time(w) : "<green>Claim your free Common Key!", "A free key every 20 hours."), c -> { String err = freeKey(c.p()); if (err != null) T.bad(c.p(), err); menu(c.p()); });
        g.set(27, Gui.icon(Material.OAK_DOOR, "<gray>Back to menu"), c -> Menu.main(c.p()));
        g.set(35, Gui.icon(Material.SUNFLOWER, "<gold>Your coins: " + Economy.coins(p) + " " + T.COIN));
        g.fill(Material.BLACK_STAINED_GLASS_PANE);
        g.show(p);
    }
}
