package fun.kuzeyarcade.fracturepaper;

import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

import java.io.File;
import java.util.*;

/** Kits: 18 built in, plus kits ops make in game with /kit create (saved in kits.yml). */
public final class Kits {
    private Kits() {}

    public static class Kit {
        public String id, name, category, desc;
        public Material icon;
        /** minutes between claims; -1 = once ever; 0 = no wait */
        public int cooldown;
        public boolean random, custom;
        public List<ItemStack> items = new ArrayList<>();
    }

    public static final List<Kit> KITS = new ArrayList<>();
    static final Random R = new Random();

    static Kit kit(String id, String name, String cat, Material icon, int cd, String desc, ItemStack... items) {
        Kit k = new Kit();
        k.id = id; k.name = name; k.category = cat; k.icon = icon; k.cooldown = cd; k.desc = desc;
        k.items.addAll(Arrays.asList(items));
        KITS.add(k);
        return k;
    }

    static ItemStack it(Material m) { return new ItemStack(m); }
    static ItemStack it(Material m, int n) { return new ItemStack(m, n); }
    static ItemStack en(Material m, Object... e) {
        ItemStack s = new ItemStack(m);
        ItemMeta meta = s.getItemMeta();
        for (int i = 0; i + 1 < e.length; i += 2) meta.addEnchant((Enchantment) e[i], (Integer) e[i + 1], true);
        s.setItemMeta(meta);
        return s;
    }
    static ItemStack pot(Material m, PotionType t, int n) {
        ItemStack s = new ItemStack(m, n);
        PotionMeta pm = (PotionMeta) s.getItemMeta();
        pm.setBasePotionType(t);
        s.setItemMeta(pm);
        return s;
    }

    static final Enchantment SHARP = Enchantment.SHARPNESS, PROT = Enchantment.PROTECTION, UNB = Enchantment.UNBREAKING, MEND = Enchantment.MENDING;

    public static void load() {
        KITS.clear();
        kit("starter", "Starter", "Survival", Material.STONE_SWORD, -1, "Stone tools, leather armor and food to get going.",
            it(Material.STONE_SWORD), it(Material.STONE_PICKAXE), it(Material.STONE_AXE), it(Material.STONE_SHOVEL), it(Material.LEATHER_HELMET), it(Material.LEATHER_CHESTPLATE), it(Material.LEATHER_LEGGINGS), it(Material.LEATHER_BOOTS), it(Material.BREAD, 16), it(Material.TORCH, 32), it(Material.OAK_LOG, 16));
        kit("sword", "Sword", "PvP", Material.DIAMOND_SWORD, 10, "Classic sword fighting.",
            en(Material.DIAMOND_SWORD, SHARP, 3), en(Material.DIAMOND_HELMET, PROT, 2), en(Material.DIAMOND_CHESTPLATE, PROT, 2), en(Material.DIAMOND_LEGGINGS, PROT, 2), en(Material.DIAMOND_BOOTS, PROT, 2), it(Material.GOLDEN_APPLE, 3), it(Material.COOKED_BEEF, 16));
        kit("axe_shield", "Axe & Shield", "PvP", Material.DIAMOND_AXE, 10, "Break shields, block hits.",
            en(Material.DIAMOND_AXE, SHARP, 2), it(Material.SHIELD), en(Material.IRON_HELMET, PROT, 2), en(Material.DIAMOND_CHESTPLATE, PROT, 1), en(Material.IRON_LEGGINGS, PROT, 2), en(Material.DIAMOND_BOOTS, PROT, 1), it(Material.GOLDEN_APPLE, 2), it(Material.COOKED_BEEF, 16));
        kit("mace", "Mace", "PvP", Material.MACE, 60, "Smash from the sky with wind charges.",
            en(Material.MACE, Enchantment.DENSITY, 3, Enchantment.WIND_BURST, 1), it(Material.WIND_CHARGE, 16), en(Material.DIAMOND_CHESTPLATE, PROT, 2), en(Material.DIAMOND_BOOTS, Enchantment.FEATHER_FALLING, 4), it(Material.GOLDEN_APPLE, 2));
        kit("crystal", "Crystal", "PvP", Material.END_CRYSTAL, 60, "Crystal PvP: crystals, anchors, totems.",
            it(Material.END_CRYSTAL, 16), it(Material.OBSIDIAN, 32), it(Material.RESPAWN_ANCHOR, 4), it(Material.GLOWSTONE, 16), it(Material.TOTEM_OF_UNDYING, 2), en(Material.DIAMOND_CHESTPLATE, Enchantment.BLAST_PROTECTION, 4), en(Material.DIAMOND_LEGGINGS, Enchantment.BLAST_PROTECTION, 4), it(Material.GOLDEN_APPLE, 4));
        kit("netherite_pot", "Netherite Pot", "PvP", Material.NETHERITE_CHESTPLATE, 60, "Full netherite and strong potions.",
            en(Material.NETHERITE_SWORD, SHARP, 5, UNB, 3), en(Material.NETHERITE_HELMET, PROT, 4), en(Material.NETHERITE_CHESTPLATE, PROT, 4), en(Material.NETHERITE_LEGGINGS, PROT, 4), en(Material.NETHERITE_BOOTS, PROT, 4),
            pot(Material.SPLASH_POTION, PotionType.STRONG_HEALING, 6), pot(Material.POTION, PotionType.STRONG_STRENGTH, 2), pot(Material.POTION, PotionType.SWIFTNESS, 2), it(Material.GOLDEN_APPLE, 4));
        kit("potion_pvp", "Potion PvP", "PvP", Material.SPLASH_POTION, 10, "Diamond gear, lots of healing splashes.",
            en(Material.DIAMOND_SWORD, SHARP, 2), en(Material.DIAMOND_CHESTPLATE, PROT, 2), en(Material.DIAMOND_LEGGINGS, PROT, 2), en(Material.DIAMOND_HELMET, PROT, 2), en(Material.DIAMOND_BOOTS, PROT, 2), pot(Material.SPLASH_POTION, PotionType.STRONG_HEALING, 12), pot(Material.POTION, PotionType.SWIFTNESS, 2));
        kit("uhc", "UHC", "PvP", Material.GOLDEN_APPLE, 10, "Gapples, lava, water and blocks.",
            en(Material.DIAMOND_SWORD, SHARP, 2), en(Material.BOW, Enchantment.POWER, 2), it(Material.ARROW, 32), it(Material.GOLDEN_APPLE, 6), it(Material.LAVA_BUCKET), it(Material.WATER_BUCKET), it(Material.COBBLESTONE, 64), en(Material.IRON_CHESTPLATE, PROT, 2), en(Material.IRON_LEGGINGS, PROT, 2));
        kit("archer", "Archer", "Ranged", Material.BOW, 10, "Infinity bow and light armor.",
            en(Material.BOW, Enchantment.POWER, 4, Enchantment.INFINITY, 1, Enchantment.PUNCH, 1), it(Material.ARROW), en(Material.CHAINMAIL_CHESTPLATE, PROT, 2), en(Material.LEATHER_BOOTS, Enchantment.FEATHER_FALLING, 3), it(Material.COOKED_CHICKEN, 16));
        kit("trident", "Trident", "Ranged", Material.TRIDENT, 10, "Loyalty to throw, riptide to fly in the rain.",
            en(Material.TRIDENT, Enchantment.LOYALTY, 3, Enchantment.IMPALING, 3), en(Material.TRIDENT, Enchantment.RIPTIDE, 3), en(Material.TURTLE_HELMET, PROT, 2), en(Material.IRON_CHESTPLATE, PROT, 2));
        kit("crossbow", "Crossbow", "Ranged", Material.CROSSBOW, 10, "Piercing bolts and firework shots.",
            en(Material.CROSSBOW, Enchantment.PIERCING, 4, Enchantment.QUICK_CHARGE, 2), en(Material.CROSSBOW, Enchantment.MULTISHOT, 1), it(Material.ARROW, 64), it(Material.FIREWORK_ROCKET, 16), en(Material.IRON_CHESTPLATE, PROT, 2));
        kit("builder", "Builder", "Survival", Material.BRICKS, 60, "Blocks, scaffolding and light.",
            it(Material.STONE_BRICKS, 64), it(Material.OAK_PLANKS, 64), it(Material.GLASS, 32), it(Material.SCAFFOLDING, 32), it(Material.LANTERN, 16), en(Material.DIAMOND_AXE, Enchantment.EFFICIENCY, 3));
        kit("miner", "Miner", "Survival", Material.DIAMOND_PICKAXE, 60, "Fortune pick, light and food for a long dig.",
            en(Material.DIAMOND_PICKAXE, Enchantment.EFFICIENCY, 4, Enchantment.FORTUNE, 2, UNB, 2), it(Material.TORCH, 64), it(Material.COOKED_PORKCHOP, 24), it(Material.WATER_BUCKET), it(Material.LADDER, 32));
        kit("farmer", "Farmer", "Survival", Material.WHEAT, 60, "Seeds, bone meal and a good hoe.",
            en(Material.DIAMOND_HOE, Enchantment.EFFICIENCY, 3, Enchantment.FORTUNE, 3), it(Material.WHEAT_SEEDS, 32), it(Material.CARROT, 16), it(Material.POTATO, 16), it(Material.BONE_MEAL, 32), it(Material.WATER_BUCKET));
        kit("enchanter", "Enchanter", "Survival", Material.ENCHANTING_TABLE, 1440, "Table, books, lapis and XP. Once a day.",
            it(Material.ENCHANTING_TABLE), it(Material.BOOKSHELF, 15), it(Material.LAPIS_LAZULI, 32), it(Material.EXPERIENCE_BOTTLE, 32), it(Material.ANVIL));
        kit("orbital", "Orbital", "Fun", Material.HEAVY_CORE, 1440, "Two Orbital Cores for TNT strikes. Once a day.",
            Items.core(2), it(Material.SPYGLASS), it(Material.OBSIDIAN, 16));
        kit("elytra", "Sky", "Fun", Material.ELYTRA, 60, "Elytra, rockets and soft boots.",
            it(Material.ELYTRA), it(Material.FIREWORK_ROCKET, 32), en(Material.DIAMOND_BOOTS, Enchantment.FEATHER_FALLING, 4));
        kit("chaos", "Chaos", "Fun", Material.COMMAND_BLOCK, 10, "Six totally random items. Good luck!").random = true;
        loadCustom();
    }

    static File file() { return new File(FracturePlugin.get().getDataFolder(), "kits.yml"); }

    static void loadCustom() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file());
        ConfigurationSection root = y.getConfigurationSection("kits");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            Kit k = new Kit();
            k.id = id; k.custom = true;
            k.name = s.getString("name", T.pretty(id));
            k.desc = s.getString("desc", "A server kit.");
            k.category = "Custom";
            k.cooldown = s.getInt("cooldown", 10);
            Material icon = Material.matchMaterial(s.getString("icon", "CHEST"));
            k.icon = icon == null ? Material.CHEST : icon;
            for (Object o : s.getList("items", List.of())) if (o instanceof ItemStack is) k.items.add(is);
            KITS.removeIf(x -> x.id.equals(id));
            KITS.add(k);
        }
    }

    static void saveCustom() {
        YamlConfiguration y = new YamlConfiguration();
        for (Kit k : KITS) if (k.custom) {
            String b = "kits." + k.id + ".";
            y.set(b + "name", k.name); y.set(b + "desc", k.desc); y.set(b + "cooldown", k.cooldown); y.set(b + "icon", k.icon.name()); y.set(b + "items", k.items);
        }
        try { y.save(file()); } catch (Exception e) { FracturePlugin.get().getLogger().warning("Could not save kits.yml: " + e); }
    }

    public static Kit get(String id) { for (Kit k : KITS) if (k.id.equalsIgnoreCase(id)) return k; return null; }

    public static long waitMs(Player p, Kit k) {
        Long last = Store.I.profile(p).kitUsed.get(k.id);
        if (last == null) return 0;
        if (k.cooldown < 0) return Long.MAX_VALUE;
        return Math.max(0, last + k.cooldown * 60_000L - System.currentTimeMillis());
    }

    public static String claim(Player p, String id) {
        if (!Plugins.on(Plugins.Plugin.KITS)) return "Kits are turned off on this server.";
        Kit k = get(id);
        if (k == null) return "No kit called " + id + ". Try /kit";
        if (!Store.I.kitsForEveryone && !p.isOp()) return "Kits are only for operators on this server.";
        long wait = waitMs(p, k);
        if (wait > 0 && !p.isOp()) return wait == Long.MAX_VALUE ? "You already claimed " + k.name + " (one time only)." : k.name + " is ready in " + T.time(wait) + ".";
        // the kit replaces the whole inventory (armour and offhand too; the ender chest stays)
        if (Store.I.kitsReplaceInventory) p.getInventory().clear();
        for (ItemStack s : k.random ? randomItems(6) : k.items) {
            ItemStack c = s.clone();
            EquipmentSlot slot = c.getType().getEquipmentSlot();
            if (slot != null && slot != EquipmentSlot.HAND && slot != EquipmentSlot.OFF_HAND && c.getType() != Material.ELYTRA && isEmpty(p.getInventory().getItem(slot))) { p.getInventory().setItem(slot, c); continue; }
            if (c.getType() == Material.SHIELD && isEmpty(p.getInventory().getItemInOffHand())) { p.getInventory().setItemInOffHand(c); continue; }
            Items.give(p, c);
        }
        Store.I.profile(p).kitUsed.put(k.id, System.currentTimeMillis());
        T.toast(p, "<green>✔ Kit: " + k.name, k.cooldown < 0 ? "One time only" : k.cooldown == 0 ? "Enjoy!" : "Ready again in " + T.time(k.cooldown * 60_000L));
        T.sound(p, Sound.ITEM_ARMOR_EQUIP_NETHERITE, 0.8f, 1.1f);
        Economy.progress(p, "kit", 1);
        return null;
    }

    static boolean isEmpty(ItemStack s) { return s == null || s.getType().isAir(); }

    public static String create(Player p, String id, int cooldown) {
        id = id.toLowerCase(Locale.ROOT);
        if (!id.matches("[a-z0-9_]{1,24}")) return "Kit names: 1-24 letters, numbers or _";
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack s : p.getInventory().getContents()) if (!isEmpty(s)) items.add(s.clone());
        if (items.isEmpty()) return "Your inventory is empty. Fill it with the kit's items first.";
        Kit k = get(id);
        if (k == null || !k.custom) {
            KITS.remove(k);
            k = new Kit();
            k.id = id; k.custom = true; k.name = T.pretty(id); k.category = "Custom"; k.desc = "Made by " + p.getName();
            KITS.add(k);
        }
        k.items = items;
        ItemStack hand = p.getInventory().getItemInMainHand();
        k.icon = isEmpty(hand) ? items.get(0).getType() : hand.getType();
        k.cooldown = cooldown;
        saveCustom();
        return null;
    }

    public static String delete(String id) {
        Kit k = get(id);
        if (k == null) return "No kit called " + id + ".";
        if (!k.custom) return "Built-in kits can't be deleted. Switch kits off in /plugin instead.";
        KITS.remove(k);
        saveCustom();
        return null;
    }

    static List<Material> pool;
    public static List<ItemStack> randomItems(int n) {
        if (pool == null) {
            pool = new ArrayList<>();
            for (Material m : Registry.MATERIAL) {
                if (!m.isItem() || m.isAir() || m.isLegacy()) continue;
                String id = m.name();
                if (id.contains("COMMAND_BLOCK") || id.contains("STRUCTURE") || id.equals("BARRIER") || id.equals("JIGSAW") || id.equals("LIGHT") || id.equals("DEBUG_STICK") || id.equals("KNOWLEDGE_BOOK") || id.contains("SPAWN_EGG") || id.equals("BEDROCK") || id.equals("END_PORTAL_FRAME") || id.contains("TEST_")) continue;
                pool.add(m);
            }
        }
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Material m = pool.get(R.nextInt(pool.size()));
            out.add(new ItemStack(m, Math.max(1, Math.min(m.getMaxStackSize(), 1 + R.nextInt(16)))));
        }
        return out;
    }
}
