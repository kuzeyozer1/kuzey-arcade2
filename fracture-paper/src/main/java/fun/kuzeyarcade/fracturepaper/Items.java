package fun.kuzeyarcade.fracturepaper;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Special items: vanilla items marked with a hidden id. */
public final class Items {
    private Items() {}
    public static NamespacedKey ID;

    public static void init() { ID = new NamespacedKey(FracturePlugin.get(), "item"); }

    public static ItemStack make(Material m, int count, String id, String name, List<String> lore) {
        ItemStack s = new ItemStack(m, count);
        ItemMeta meta = s.getItemMeta();
        meta.displayName(T.i(name));
        List<net.kyori.adventure.text.Component> l = new ArrayList<>();
        for (String line : lore) l.add(T.i("<gray>" + line));
        meta.lore(l);
        meta.setEnchantmentGlintOverride(true);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        meta.getPersistentDataContainer().set(ID, PersistentDataType.STRING, id);
        s.setItemMeta(meta);
        return s;
    }

    public static String id(ItemStack s) {
        if (s == null || s.isEmpty() || !s.hasItemMeta()) return null;
        return s.getItemMeta().getPersistentDataContainer().get(ID, PersistentDataType.STRING);
    }

    public static boolean is(ItemStack s, String id) { return id.equals(id(s)); }

    public static ItemStack heart(int n) {
        return make(Material.RED_DYE, n, "heart_crystal", "<red><b>❤ Heart Crystal", List.of("Right-click: +1 max heart (Lifesteal).", "Get one with /withdraw or by crafting."));
    }
    public static ItemStack revive() {
        return make(Material.BEACON, 1, "revive_beacon", "<aqua><b>✚ Revive Beacon", List.of("Right-click: bring back a player", "who is out (Lifesteal, Last Life, One Heart)."));
    }
    public static ItemStack shard(int n) {
        return make(Material.AMETHYST_SHARD, n, "energy_shard", "<light_purple><b>◆ Energy Shard", List.of("Right-click: +1 gem energy (max 5).", "Gems lose energy when you die."));
    }
    public static ItemStack reroll() {
        return make(Material.OMINOUS_TRIAL_KEY, 1, "reroll_token", "<gold><b>🎲 Reroll Token", List.of("Right-click: a new random power", "for your gem, element or glitch."));
    }
    public static ItemStack journal() {
        return make(Material.BOOK, 1, "recipe_journal", "<yellow><b>✎ Recipe Journal", List.of("Right-click: every special recipe", "on this server, with the full grid."));
    }
    public static ItemStack core(int n) {
        return make(Material.HEAVY_CORE, n, "orbital_core", "<gold><b>☄ Orbital Core", List.of("Right-click: call an orbital TNT strike", "where you look (up to 120 blocks).", "<red>Used up after one strike."));
    }

    public static ItemStack byId(String id, int n) {
        return switch (id) {
            case "heart_crystal" -> heart(n);
            case "revive_beacon" -> revive();
            case "energy_shard" -> shard(n);
            case "reroll_token" -> reroll();
            case "recipe_journal" -> journal();
            case "orbital_core" -> core(n);
            default -> {
                if (id.startsWith("gem_")) yield Powers.gemItem(id.substring(4));
                Legendary.Weapon w = Legendary.Weapon.parse(id);
                yield w == null ? null : Legendary.make(w);
            }
        };
    }

    public static final List<String> IDS = List.of("heart_crystal", "revive_beacon", "energy_shard", "reroll_token", "recipe_journal", "orbital_core");

    /** Put an item in the player's inventory or drop it at their feet. */
    public static void give(Player p, ItemStack s) {
        if (s == null || s.isEmpty()) return;
        Map<Integer, ItemStack> left = p.getInventory().addItem(s);
        for (ItemStack l : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), l);
    }

    public static int count(Player p, Material m) {
        int n = 0;
        for (ItemStack s : p.getInventory().getContents()) if (s != null && s.getType() == m && id(s) == null) n += s.getAmount();
        return n;
    }

    public static int countId(Player p, String id) {
        int n = 0;
        for (ItemStack s : p.getInventory().getContents()) if (is(s, id)) n += s.getAmount();
        return n;
    }

    /** Take n plain (unmarked) items of a type. Returns false and takes nothing if there are not enough. */
    public static boolean take(Player p, Material m, int n) {
        if (count(p, m) < n) return false;
        ItemStack[] c = p.getInventory().getContents();
        for (int i = 0; i < c.length && n > 0; i++) {
            ItemStack s = c[i];
            if (s == null || s.getType() != m || id(s) != null) continue;
            int t = Math.min(n, s.getAmount());
            s.setAmount(s.getAmount() - t);
            n -= t;
        }
        return true;
    }

    public static boolean takeId(Player p, String id, int n) {
        if (countId(p, id) < n) return false;
        ItemStack[] c = p.getInventory().getContents();
        for (int i = 0; i < c.length && n > 0; i++) {
            ItemStack s = c[i];
            if (!is(s, id)) continue;
            int t = Math.min(n, s.getAmount());
            s.setAmount(s.getAmount() - t);
            n -= t;
        }
        return true;
    }
}
