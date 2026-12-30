package fun.kuzeyarcade.fracture.smp;

import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import com.mojang.serialization.JsonOps;
import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.FractureSMP;
import fun.kuzeyarcade.fracture.ModItems;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.item.OrbitalRodItem;
import fun.kuzeyarcade.fracture.orbital.OrbitalSettings;
import fun.kuzeyarcade.fracture.orbital.OrbitalType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potion;
import net.minecraft.potion.Potions;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryOps;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Kits: claim a set of gear. Built-in kits are written to config/fracture-smp/kits.json, where ops can add their own. */
public final class Kits {
    private Kits() {}
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static class Kit {
        public String id = "", name = "", icon = "minecraft:chest", desc = "", category = "Custom";
        /** minutes between claims; -1 = only once ever; 0 = no wait */
        public int cooldownMinutes = 10;
        public boolean locked = false;
        /** Chaos kit: random items instead of a fixed list. */
        public boolean random = false;
        public List<JsonElement> items = new ArrayList<>();
        /** Unstable kits (from the Free Play mod): never saved to kits.json, items go back to their exact slots. */
        public transient boolean pack;
        public transient Map<Integer, JsonElement> slots;
        public transient List<JsonElement> ender;
    }

    public static List<Kit> KITS = new ArrayList<>();
    private static RegistryWrapper.WrapperLookup reg;

    static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("fracture-smp").resolve("kits.json"); }

    public static void load(MinecraftServer server) {
        reg = server.getRegistryManager();
        try {
            Path f = file();
            if (Files.exists(f)) {
                List<Kit> l = GSON.fromJson(Files.readString(f), new TypeToken<List<Kit>>() {}.getType());
                if (l != null) { KITS = new ArrayList<>(l); UnstableKits.load(server); return; }
            }
        } catch (Exception e) { FractureSMP.LOG.error("Could not read kits.json, using built-in kits", e); }
        KITS = builtIns();
        save();
        UnstableKits.load(server);
    }

    public static void save() {
        try { Files.createDirectories(file().getParent()); Files.writeString(file(), GSON.toJson(KITS)); }
        catch (Exception e) { FractureSMP.LOG.error("Could not save kits.json", e); }
    }

    public static Kit get(String id) {
        for (Kit k : KITS) if (k.id.equalsIgnoreCase(id)) return k;
        return UnstableKits.get(id);
    }

    // ------------------------------------------------------------ item <-> json

    public static JsonElement enc(ItemStack s) {
        return ItemStack.CODEC.encodeStart(RegistryOps.of(JsonOps.INSTANCE, reg), s).result().orElse(JsonNull.INSTANCE);
    }

    public static ItemStack dec(JsonElement e) {
        return ItemStack.CODEC.parse(RegistryOps.of(JsonOps.INSTANCE, reg), e).result().orElse(ItemStack.EMPTY);
    }

    public static List<ItemStack> items(Kit k) {
        List<ItemStack> out = new ArrayList<>();
        for (JsonElement e : k.items) { ItemStack s = dec(e); if (!s.isEmpty()) out.add(s); }
        return out;
    }

    // ------------------------------------------------------------ claiming

    public static long waitMs(ServerPlayerEntity p, Kit k) {
        Long last = Data.I.profile(p).kitUsed.get(k.id);
        if (last == null) return 0;
        if (k.cooldownMinutes < 0) return Long.MAX_VALUE;
        return Math.max(0, last + k.cooldownMinutes * 60_000L - System.currentTimeMillis());
    }

    public static String claim(ServerPlayerEntity p, String id) {
        if (!Config.I.kitsEnabled) return "Kits are turned off.";
        Kit k = get(id);
        if (k == null) return "No kit called " + id + ". Try /kit list";
        boolean op = Msg.isOp(p);
        if (!Config.I.kitsForEveryone && !op) return "Kits are only for operators on this server.";
        if (k.locked && !op) return k.name + " is locked by the server.";
        long wait = waitMs(p, k);
        if (wait > 0 && !op) return wait == Long.MAX_VALUE ? "You already claimed " + k.name + " (one time only)." : k.name + " is ready in " + time(wait) + ".";
        giveKit(p, k);
        Data.I.profile(p).kitUsed.put(k.id, System.currentTimeMillis());
        Msg.toast(p, "✔ Kit: " + k.name, k.cooldownMinutes < 0 ? "One time only" : k.cooldownMinutes == 0 ? "Enjoy!" : "Ready again in " + time(k.cooldownMinutes * 60_000L), k.icon);
        Msg.sound(p, SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE.value(), 0.8f, 1.1f);
        Economy.progress(p, "kit", 1);
        return null;
    }

    public static void giveKit(ServerPlayerEntity p, Kit k) {
        if (Config.I.kitsReplaceInventory) { // a kit replaces your whole inventory (armour and offhand too)
            p.getInventory().clear();
            p.currentScreenHandler.sendContentUpdates();
        }
        if (k.pack) { UnstableKits.give(p, k); return; }
        List<ItemStack> list = k.random ? randomItems(6) : items(k);
        for (ItemStack s : list) {
            ItemStack c = s.copy();
            EquippableComponent eq = c.get(DataComponentTypes.EQUIPPABLE);
            if (eq != null && eq.slot().isArmorSlot() && p.getEquippedStack(eq.slot()).isEmpty()) { p.equipStack(eq.slot(), c); continue; }
            if (c.isOf(Items.SHIELD) && p.getOffHandStack().isEmpty()) { p.equipStack(EquipmentSlot.OFFHAND, c); continue; }
            Economy.give(p, c);
        }
    }

    // ------------------------------------------------------------ kits on bots

    /** Puts a kit on a bot: its armour, its offhand and its best weapon. Returns false if there is no such kit. */
    public static boolean dressBot(fun.kuzeyarcade.fracture.bot.BotEntity bot, String id) {
        Kit k = get(id);
        if (k == null || k.random) return false;
        ItemStack weapon = ItemStack.EMPTY;
        if (k.pack && k.slots != null) {
            for (var e : k.slots.entrySet()) {
                int slot = e.getKey();
                ItemStack st = dec(e.getValue());
                if (st.isEmpty()) continue;
                switch (slot) {
                    case 36 -> bot.equipStack(EquipmentSlot.FEET, st);
                    case 37 -> bot.equipStack(EquipmentSlot.LEGS, st);
                    case 38 -> bot.equipStack(EquipmentSlot.CHEST, st);
                    case 39 -> bot.equipStack(EquipmentSlot.HEAD, st);
                    case 40 -> bot.equipStack(EquipmentSlot.OFFHAND, st);
                    default -> { if (slot < 9 && weapon.isEmpty() && isWeapon(st)) weapon = st; }
                }
            }
            if (weapon.isEmpty()) for (JsonElement e : k.slots.values()) { ItemStack st = dec(e); if (isWeapon(st)) { weapon = st; break; } }
        } else {
            for (ItemStack st : items(k)) {
                EquippableComponent eq = st.get(DataComponentTypes.EQUIPPABLE);
                if (eq != null && eq.slot().isArmorSlot()) bot.equipStack(eq.slot(), st.copy());
                else if (st.isOf(Items.SHIELD) || st.isOf(Items.TOTEM_OF_UNDYING)) bot.equipStack(EquipmentSlot.OFFHAND, st.copy());
                else if (weapon.isEmpty() && isWeapon(st)) weapon = st.copy();
            }
        }
        if (!weapon.isEmpty()) {
            bot.equipStack(EquipmentSlot.MAINHAND, weapon);
            bot.weapon = Registries.ITEM.getId(weapon.getItem()).getPath();
        }
        for (EquipmentSlot s : EquipmentSlot.values()) bot.setEquipmentDropChance(s, 0f);
        return true;
    }

    /** Counts every item of a kit into a bot's bag (rockets, wind charges, potions, a spare elytra...). */
    public static void fillBag(String id, fun.kuzeyarcade.fracture.bot.BotBag bag) {
        Kit k = get(id);
        if (k == null || k.random) return;
        if (k.pack && k.slots != null) { for (JsonElement e : k.slots.values()) bag.add(dec(e)); }
        else for (ItemStack st : items(k)) bag.add(st);
    }

    public static boolean isWeapon(ItemStack s) {
        String id = Registries.ITEM.getId(s.getItem()).getPath();
        return id.endsWith("_sword") || id.endsWith("_axe") || id.equals("mace") || id.equals("trident") || id.endsWith("_spear")
            || id.equals("bow") || id.equals("crossbow");
    }

    /** Every kit id, for command suggestions. */
    public static List<String> allIds() {
        List<String> out = new ArrayList<>();
        for (Kit k : KITS) out.add(k.id);
        for (Kit k : UnstableKits.ALL) out.add(k.id);
        return out;
    }

    static final Random R = new Random();
    public static List<ItemStack> randomItems(int n) {
        List<ItemStack> out = new ArrayList<>();
        List<Item> all = new ArrayList<>();
        for (Item i : Registries.ITEM) {
            String id = Registries.ITEM.getId(i).getPath();
            if (i == Items.AIR || id.contains("command_block") || id.contains("structure") || id.equals("barrier") || id.equals("jigsaw")
                || id.equals("light") || id.equals("debug_stick") || id.equals("knowledge_book") || id.contains("spawn_egg") && R.nextInt(4) != 0) continue;
            all.add(i);
        }
        for (int i = 0; i < n; i++) {
            Item it = all.get(R.nextInt(all.size()));
            out.add(new ItemStack(it, Math.max(1, Math.min(it.getMaxCount(), 1 + R.nextInt(16)))));
        }
        return out;
    }

    public static String time(long ms) {
        long s = ms / 1000;
        if (s >= 86400) return (s / 86400) + "d " + (s % 86400 / 3600) + "h";
        if (s >= 3600) return (s / 3600) + "h " + (s % 3600 / 60) + "m";
        if (s >= 60) return (s / 60) + "m " + (s % 60) + "s";
        return s + "s";
    }

    // ------------------------------------------------------------ making kits in game

    public static String create(ServerPlayerEntity p, String id, int cooldown) {
        id = id.toLowerCase(Locale.ROOT);
        if (!id.matches("[a-z0-9_]{1,24}")) return "Kit names: 1-24 letters, numbers or _";
        Kit k = get(id);
        boolean isNew = k == null;
        if (isNew) { k = new Kit(); k.id = id; k.name = pretty(id); KITS.add(k); }
        k.items.clear();
        var inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) { ItemStack s = inv.getStack(i); if (!s.isEmpty()) k.items.add(enc(s.copy())); }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot == EquipmentSlot.MAINHAND) continue;
            ItemStack s = p.getEquippedStack(slot);
            if (!s.isEmpty() && !containsSame(inv, s)) k.items.add(enc(s.copy()));
        }
        if (k.items.isEmpty()) { if (isNew) KITS.remove(k); return "Your inventory is empty. Fill it with the kit's items first."; }
        ItemStack hand = p.getMainHandStack();
        k.icon = Registries.ITEM.getId((hand.isEmpty() ? dec(k.items.get(0)) : hand).getItem()).toString();
        k.cooldownMinutes = cooldown;
        if (isNew) k.desc = "Made by " + p.getName().getString();
        save();
        return null;
    }

    static boolean containsSame(net.minecraft.entity.player.PlayerInventory inv, ItemStack s) {
        for (int i = 0; i < inv.size(); i++) if (inv.getStack(i) == s) return true;
        return false;
    }

    public static String pretty(String id) {
        StringBuilder b = new StringBuilder();
        for (String w : id.split("_")) if (!w.isEmpty()) b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1)).append(' ');
        return b.toString().trim();
    }

    // ------------------------------------------------------------ built-in kits

    static RegistryEntry<Enchantment> ench(RegistryKey<Enchantment> k) { return reg.getOrThrow(RegistryKeys.ENCHANTMENT).getOrThrow(k); }

    @SafeVarargs
    public static ItemStack it(Item item, int count, Object... enchants) {
        ItemStack s = new ItemStack(item, count);
        for (int i = 0; i + 1 < enchants.length; i += 2) {
            @SuppressWarnings("unchecked") RegistryKey<Enchantment> key = (RegistryKey<Enchantment>) enchants[i];
            s.addEnchantment(ench(key), (Integer) enchants[i + 1]);
        }
        return s;
    }
    static ItemStack it(Item item) { return new ItemStack(item); }
    static ItemStack pot(Item item, RegistryEntry<Potion> p, int count) { ItemStack s = PotionContentsComponent.createStack(item, p); s.setCount(count); return s; }

    static List<ItemStack> armor(String mat, Object... enchants) {
        Item[] set = switch (mat) {
            case "netherite" -> new Item[]{Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS};
            case "diamond" -> new Item[]{Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS};
            case "iron" -> new Item[]{Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS};
            case "chain" -> new Item[]{Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS};
            default -> new Item[]{Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS};
        };
        List<ItemStack> out = new ArrayList<>();
        for (Item i : set) out.add(it(i, 1, enchants));
        return out;
    }

    static Kit kit(List<Kit> to, String id, String name, String cat, String icon, int cd, String desc, List<ItemStack> items) {
        Kit k = new Kit();
        k.id = id; k.name = name; k.category = cat; k.icon = icon; k.cooldownMinutes = cd; k.desc = desc;
        for (ItemStack s : items) k.items.add(enc(s));
        to.add(k);
        return k;
    }

    static List<ItemStack> L(Object... parts) {
        List<ItemStack> out = new ArrayList<>();
        for (Object o : parts) {
            if (o instanceof ItemStack s) out.add(s);
            else if (o instanceof List<?> l) for (Object x : l) out.add((ItemStack) x);
        }
        return out;
    }

    static List<Kit> builtIns() {
        List<Kit> k = new ArrayList<>();
        var SH = Enchantments.SHARPNESS; var PR = Enchantments.PROTECTION; var UN = Enchantments.UNBREAKING;
        // ---- PvP
        kit(k, "starter", "Starter", "Survival", "minecraft:stone_sword", -1, "Stone tools, leather armor and food to get going.",
            L(it(Items.STONE_SWORD), it(Items.STONE_PICKAXE), it(Items.STONE_AXE), it(Items.STONE_SHOVEL), armor("leather"), new ItemStack(Items.BREAD, 16), new ItemStack(Items.TORCH, 16), it(Items.WHITE_BED)));
        kit(k, "sword", "Sword", "PvP", "minecraft:diamond_sword", 10, "Classic sword fighting.",
            L(it(Items.DIAMOND_SWORD, 1, SH, 3), armor("diamond", PR, 2), it(Items.SHIELD), new ItemStack(Items.GOLDEN_APPLE, 4), new ItemStack(Items.COOKED_BEEF, 16)));
        kit(k, "axe_shield", "Axe & Shield", "PvP", "minecraft:diamond_axe", 10, "Break shields, block hits.",
            L(it(Items.DIAMOND_AXE, 1, SH, 3), it(Items.DIAMOND_SWORD, 1, SH, 2), armor("diamond", PR, 2), it(Items.SHIELD, 1, UN, 3), new ItemStack(Items.GOLDEN_APPLE, 4), new ItemStack(Items.COOKED_BEEF, 16)));
        kit(k, "mace", "Mace", "PvP", "minecraft:mace", 60, "Smash from the sky with wind charges.",
            L(it(Items.MACE, 1, Enchantments.DENSITY, 4, Enchantments.WIND_BURST, 1), it(Items.NETHERITE_SWORD, 1, SH, 4), armor("netherite", PR, 3), new ItemStack(Items.WIND_CHARGE, 32), new ItemStack(Items.ENDER_PEARL, 8), new ItemStack(Items.GOLDEN_APPLE, 8), it(Items.TOTEM_OF_UNDYING)));
        kit(k, "crystal", "Crystal", "PvP", "minecraft:end_crystal", 60, "Crystal PvP: crystals, anchors, totems.",
            L(it(Items.NETHERITE_SWORD, 1, SH, 5), armor("netherite", PR, 4), new ItemStack(Items.END_CRYSTAL, 32), new ItemStack(Items.OBSIDIAN, 64), new ItemStack(Items.RESPAWN_ANCHOR, 8), new ItemStack(Items.GLOWSTONE, 32),
              it(Items.TOTEM_OF_UNDYING), it(Items.TOTEM_OF_UNDYING), new ItemStack(Items.GOLDEN_APPLE, 16), new ItemStack(Items.ENDER_PEARL, 16), new ItemStack(Items.EXPERIENCE_BOTTLE, 32)));
        kit(k, "netherite_pot", "Netherite Pot", "PvP", "minecraft:netherite_chestplate", 60, "Full netherite and strong potions.",
            L(it(Items.NETHERITE_SWORD, 1, SH, 5), armor("netherite", PR, 4), pot(Items.SPLASH_POTION, Potions.STRONG_HEALING, 1), pot(Items.SPLASH_POTION, Potions.STRONG_HEALING, 1), pot(Items.SPLASH_POTION, Potions.STRONG_HEALING, 1),
              pot(Items.SPLASH_POTION, Potions.STRONG_HEALING, 1), pot(Items.SPLASH_POTION, Potions.STRONG_HEALING, 1), pot(Items.SPLASH_POTION, Potions.STRONG_HEALING, 1),
              pot(Items.POTION, Potions.STRONG_STRENGTH, 1), pot(Items.POTION, Potions.STRONG_SWIFTNESS, 1), pot(Items.POTION, Potions.LONG_FIRE_RESISTANCE, 1), it(Items.TOTEM_OF_UNDYING), new ItemStack(Items.GOLDEN_APPLE, 12)));
        List<ItemStack> heals = new ArrayList<>();
        for (int i = 0; i < 14; i++) heals.add(pot(Items.SPLASH_POTION, Potions.STRONG_HEALING, 1));
        kit(k, "potion_pvp", "Potion PvP", "PvP", "minecraft:splash_potion", 10, "Diamond gear, lots of healing splashes.",
            L(it(Items.DIAMOND_SWORD, 1, SH, 3), armor("diamond", PR, 2), heals, pot(Items.POTION, Potions.STRONG_SWIFTNESS, 1), pot(Items.POTION, Potions.STRONG_SWIFTNESS, 1), new ItemStack(Items.COOKED_BEEF, 16), new ItemStack(Items.ENDER_PEARL, 16)));
        kit(k, "uhc", "UHC", "PvP", "minecraft:golden_apple", 10, "No natural regen style: gapples, lava, blocks.",
            L(it(Items.DIAMOND_SWORD, 1, SH, 2), it(Items.BOW, 1, Enchantments.POWER, 2), new ItemStack(Items.ARROW, 32), it(Items.DIAMOND_HELMET, 1, PR, 2), it(Items.IRON_CHESTPLATE, 1, PR, 2), it(Items.IRON_LEGGINGS, 1, PR, 2), it(Items.DIAMOND_BOOTS, 1, PR, 2),
              new ItemStack(Items.GOLDEN_APPLE, 6), it(Items.LAVA_BUCKET), it(Items.WATER_BUCKET), new ItemStack(Items.COBBLESTONE, 64), it(Items.DIAMOND_AXE), it(Items.SHIELD)));
        // ---- Ranged
        kit(k, "archer", "Archer", "Ranged", "minecraft:bow", 10, "Infinity bow and light armor.",
            L(it(Items.BOW, 1, Enchantments.POWER, 4, Enchantments.PUNCH, 1, Enchantments.INFINITY, 1), new ItemStack(Items.ARROW, 1), it(Items.IRON_SWORD, 1, SH, 1), armor("chain", PR, 2), new ItemStack(Items.COOKED_BEEF, 16), new ItemStack(Items.GOLDEN_APPLE, 2)));
        kit(k, "trident", "Trident", "Ranged", "minecraft:trident", 10, "Loyalty to throw, riptide to fly in the rain.",
            L(it(Items.TRIDENT, 1, Enchantments.LOYALTY, 3, Enchantments.IMPALING, 3), it(Items.TRIDENT, 1, Enchantments.RIPTIDE, 3), it(Items.TURTLE_HELMET), it(Items.DIAMOND_CHESTPLATE, 1, PR, 2), it(Items.DIAMOND_LEGGINGS, 1, PR, 2), it(Items.DIAMOND_BOOTS, 1, Enchantments.DEPTH_STRIDER, 3), it(Items.WATER_BUCKET), new ItemStack(Items.GOLDEN_APPLE, 4)));
        kit(k, "crossbow", "Crossbow", "Ranged", "minecraft:crossbow", 10, "Piercing bolts and firework shots.",
            L(it(Items.CROSSBOW, 1, Enchantments.PIERCING, 4, Enchantments.QUICK_CHARGE, 3), it(Items.CROSSBOW, 1, Enchantments.MULTISHOT, 1, Enchantments.QUICK_CHARGE, 2), new ItemStack(Items.ARROW, 64), new ItemStack(Items.FIREWORK_ROCKET, 16), armor("iron", PR, 2), new ItemStack(Items.GOLDEN_APPLE, 4)));
        // ---- Survival
        kit(k, "builder", "Builder", "Survival", "minecraft:bricks", 60, "Blocks, scaffolding and light.",
            L(new ItemStack(Items.STONE_BRICKS, 64), new ItemStack(Items.OAK_PLANKS, 64), new ItemStack(Items.GLASS, 64), new ItemStack(Items.SMOOTH_STONE, 64), new ItemStack(Items.SCAFFOLDING, 64), new ItemStack(Items.LADDER, 32), new ItemStack(Items.TORCH, 64), new ItemStack(Items.LANTERN, 16)));
        kit(k, "miner", "Miner", "Survival", "minecraft:diamond_pickaxe", 60, "Fortune pick, light and food for a long dig.",
            L(it(Items.DIAMOND_PICKAXE, 1, Enchantments.EFFICIENCY, 4, Enchantments.FORTUNE, 2, UN, 3), it(Items.IRON_SHOVEL, 1, Enchantments.EFFICIENCY, 3), new ItemStack(Items.TORCH, 64), new ItemStack(Items.BREAD, 32), pot(Items.POTION, Potions.LONG_NIGHT_VISION, 1), it(Items.WATER_BUCKET)));
        kit(k, "farmer", "Farmer", "Survival", "minecraft:wheat", 60, "Seeds, bone meal and a good hoe.",
            L(it(Items.DIAMOND_HOE, 1, Enchantments.EFFICIENCY, 3), new ItemStack(Items.WHEAT_SEEDS, 32), new ItemStack(Items.CARROT, 16), new ItemStack(Items.POTATO, 16), new ItemStack(Items.BONE_MEAL, 64), it(Items.WATER_BUCKET), it(Items.COMPOSTER)));
        // ---- Fun
        OrbitalSettings os = new OrbitalSettings();
        kit(k, "orbital", "Orbital", "Fun", "fracture-smp:orbital_rod", 1440, "A ready Nuke rod, a Radar rod and a Stasis Hook. Once a day.",
            L(OrbitalRodItem.create(ModItems.ORBITAL_ROD, OrbitalType.ORBITAL, os.copy()), OrbitalRodItem.create(ModItems.ORBITAL_ROD, OrbitalType.RADAR, os.copy()), it(ModItems.STASIS_HOOK), it(ModItems.ORBITAL_CORE)));
        kit(k, "bot_commander", "Bot Commander", "Fun", "fracture-smp:bot_spawn_egg", 60, "Three bot eggs and a control tablet.",
            L(new ItemStack(ModItems.BOT_SPAWN_EGG, 3), it(ModItems.CONTROL_TABLET)));
        kit(k, "elytra", "Sky", "Fun", "minecraft:elytra", 60, "Elytra, rockets and soft boots.",
            L(it(Items.ELYTRA, 1, UN, 3), new ItemStack(Items.FIREWORK_ROCKET, 48), it(Items.DIAMOND_BOOTS, 1, Enchantments.FEATHER_FALLING, 4), new ItemStack(Items.ENDER_PEARL, 8)));
        Kit chaos = kit(k, "chaos", "Chaos", "Fun", "minecraft:command_block", 10, "Six totally random items. Good luck!", List.of());
        chaos.random = true;
        return k;
    }
}
