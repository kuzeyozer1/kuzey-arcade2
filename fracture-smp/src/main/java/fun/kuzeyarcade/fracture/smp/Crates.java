package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.ModItems;
import fun.kuzeyarcade.fracture.Msg;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.*;
import java.util.function.Supplier;

/** Crates: keys open a crate with weighted random loot, like the crate plugins on most servers. */
public final class Crates {
    private Crates() {}

    public record Reward(String name, String icon, String rarity, int weight, long coins, String key, Supplier<ItemStack> item) {}
    public record Crate(String id, String name, String icon, int color, long price, List<Reward> rewards) {
        int total() { int t = 0; for (Reward r : rewards) t += r.weight; return t; }
    }

    static Reward item(String name, String rarity, int w, Supplier<ItemStack> s) { return new Reward(name, Registries.ITEM.getId(s.get().getItem()).toString(), rarity, w, 0, "", s); }
    static Reward coins(long n, String rarity, int w) { return new Reward(n + " coins", "minecraft:gold_nugget", rarity, w, n, "", null); }
    static Reward key(String crate, String name, String rarity, int w) { return new Reward(name + " Key", "minecraft:trial_key", rarity, w, 0, crate, null); }
    static ItemStack book(net.minecraft.registry.RegistryKey<net.minecraft.enchantment.Enchantment> e, int lvl) { return Kits.it(Items.ENCHANTED_BOOK, 1, e, lvl); }

    public static final List<Crate> CRATES = new ArrayList<>();
    static boolean built = false;

    /** Built lazily: the enchantment books need the server's registries. */
    public static List<Crate> all() {
        if (built) return CRATES;
        built = true;
        CRATES.add(new Crate("common", "Common Crate", "minecraft:chest", 0x9AD0FF, 250, List.of(
            item("Iron Ingot x16", "common", 18, () -> new ItemStack(Items.IRON_INGOT, 16)),
            item("Golden Apple x2", "common", 14, () -> new ItemStack(Items.GOLDEN_APPLE, 2)),
            coins(150, "common", 14),
            item("Ender Pearl x4", "common", 12, () -> new ItemStack(Items.ENDER_PEARL, 4)),
            item("Steak x32", "common", 14, () -> new ItemStack(Items.COOKED_BEEF, 32)),
            item("Diamond x2", "rare", 9, () -> new ItemStack(Items.DIAMOND, 2)),
            item("Bottle o' Enchanting x16", "rare", 8, () -> new ItemStack(Items.EXPERIENCE_BOTTLE, 16)),
            item("Unbreaking III Book", "rare", 6, () -> book(Enchantments.UNBREAKING, 3)),
            key("rare", "Rare", "epic", 3),
            item("Energy Shard", "epic", 2, () -> new ItemStack(ModItems.ENERGY_SHARD)))));
        CRATES.add(new Crate("rare", "Rare Crate", "minecraft:ender_chest", 0xC07BFF, 700, List.of(
            item("Diamond x6", "common", 16, () -> new ItemStack(Items.DIAMOND, 6)),
            item("Golden Apple x6", "common", 14, () -> new ItemStack(Items.GOLDEN_APPLE, 6)),
            coins(600, "common", 12),
            item("Mending Book", "rare", 10, () -> book(Enchantments.MENDING, 1)),
            item("Netherite Scrap x2", "rare", 10, () -> new ItemStack(Items.NETHERITE_SCRAP, 2)),
            item("Totem of Undying", "rare", 8, () -> new ItemStack(Items.TOTEM_OF_UNDYING)),
            item("Orbital Core", "rare", 8, () -> new ItemStack(ModItems.ORBITAL_CORE)),
            item("Shulker Box", "rare", 8, () -> new ItemStack(Items.SHULKER_BOX)),
            item("Heart Crystal", "epic", 4, () -> new ItemStack(ModItems.HEART_CRYSTAL)),
            item("Reroll Token", "epic", 4, () -> new ItemStack(ModItems.REROLL_TOKEN)),
            key("legendary", "Legendary", "legendary", 2))));
        CRATES.add(new Crate("legendary", "Legendary Crate", "minecraft:beacon", 0xFFC640, 2000, List.of(
            item("Netherite Ingot x2", "rare", 18, () -> new ItemStack(Items.NETHERITE_INGOT, 2)),
            coins(3000, "rare", 14),
            item("Enchanted Golden Apple", "epic", 14, () -> new ItemStack(Items.ENCHANTED_GOLDEN_APPLE)),
            item("Heart Crystal", "epic", 14, () -> new ItemStack(ModItems.HEART_CRYSTAL)),
            item("God Sword", "epic", 10, () -> Kits.it(Items.NETHERITE_SWORD, 1, Enchantments.SHARPNESS, 5, Enchantments.UNBREAKING, 3, Enchantments.MENDING, 1, Enchantments.FIRE_ASPECT, 2, Enchantments.LOOTING, 3)),
            item("Elytra", "legendary", 8, () -> new ItemStack(Items.ELYTRA)),
            item("Mace", "legendary", 6, () -> new ItemStack(Items.MACE)),
            item("Revive Beacon", "legendary", 6, () -> new ItemStack(ModItems.REVIVE_BEACON)),
            item("Reroll Token x2", "epic", 6, () -> new ItemStack(ModItems.REROLL_TOKEN, 2)),
            item("Nether Star", "legendary", 4, () -> new ItemStack(Items.NETHER_STAR)))));
        return CRATES;
    }

    public static Crate get(String id) {
        for (Crate c : all()) if (c.id.equalsIgnoreCase(id)) return c;
        return null;
    }

    public static int keys(Profile pr, String crate) { return pr.crateKeys.getOrDefault(crate, 0); }
    static void addKey(Profile pr, String crate, int n) { pr.crateKeys.merge(crate, n, Integer::sum); }

    public static final long FREE_EVERY = 20L * 3600_000;
    public static long freeWait(Profile pr) { return Math.max(0, pr.lastFreeKey + FREE_EVERY - System.currentTimeMillis()); }

    public static String free(ServerPlayerEntity p) {
        String off = Plugins.off(Plugins.Plugin.CRATES); if (off != null) return off;
        Profile pr = Data.I.profile(p);
        long w = freeWait(pr);
        if (w > 0) return "Your next free key is in " + (w / 3600_000) + "h " + (w / 60_000 % 60) + "m.";
        pr.lastFreeKey = System.currentTimeMillis();
        addKey(pr, "common", 1);
        Msg.toast(p, "🗝 Free key!", "+1 Common Key. Open it in the Plugins tab or /crate open common", "minecraft:trial_key");
        Msg.sound(p, SoundEvents.BLOCK_VAULT_INSERT_ITEM, 1f, 1.2f);
        return null;
    }

    public static String buyKey(ServerPlayerEntity p, String id) {
        String off = Plugins.off(Plugins.Plugin.CRATES); if (off != null) return off;
        Crate c = get(id);
        if (c == null) return "Crates: common, rare, legendary.";
        if (!Config.I.coinsEnabled) return "Coins are turned off.";
        if (!Economy.spend(p, c.price)) return "A " + c.name + " key costs " + c.price + " " + Economy.COIN + ".";
        addKey(Data.I.profile(p), c.id, 1);
        Msg.sound(p, SoundEvents.ENTITY_VILLAGER_YES, 0.7f, 1.2f);
        return null;
    }

    public static String open(ServerPlayerEntity p, String id) {
        String off = Plugins.off(Plugins.Plugin.CRATES); if (off != null) return off;
        Crate c = get(id);
        if (c == null) return "Crates: common, rare, legendary.";
        Profile pr = Data.I.profile(p);
        if (keys(pr, c.id) <= 0) return "You have no " + c.name + " keys. Buy one for " + c.price + " " + Economy.COIN + " or get a free Common key every day.";
        addKey(pr, c.id, -1);
        int roll = p.getRandom().nextInt(c.total());
        int idx = 0;
        for (int i = 0; i < c.rewards.size(); i++) { roll -= c.rewards.get(i).weight; if (roll < 0) { idx = i; break; } }
        Reward r = c.rewards.get(idx);
        if (r.coins > 0) {
            // add() is skipped when coins are off; crates still pay out
            pr.coins += r.coins; pr.coinsEarned += r.coins;
        } else if (!r.key.isEmpty()) addKey(pr, r.key, 1);
        else Economy.give(p, r.item.get());
        pr.crateSeq++; pr.lastCrate = c.id; pr.lastCrateIndex = idx;
        Msg.sound(p, SoundEvents.BLOCK_VAULT_OPEN_SHUTTER, 1f, 1f);
        // the client spins the reel; chat-only players see the prize at once
        Msg.toast(p, "🎁 " + c.name, "You won: " + r.name, r.icon);
        if (r.rarity.equals("legendary") || r.rarity.equals("epic")) {
            MinecraftServer s = p.getEntityWorld().getServer();
            s.getPlayerManager().broadcast(Text.empty().append(Msg.info(p.getName().getString() + " opened a " + c.name + " and won "))
                .append(Text.literal(r.name).formatted(r.rarity.equals("legendary") ? Formatting.GOLD : Formatting.LIGHT_PURPLE)).append(Text.literal("!").formatted(Formatting.AQUA)), false);
            if (r.rarity.equals("legendary")) Economy.unlock(p, "lucky");
        }
        return null;
    }

    public static String give(ServerPlayerEntity target, String id, int n) {
        Crate c = get(id);
        if (c == null) return "Crates: common, rare, legendary.";
        addKey(Data.I.profile(target), c.id, n);
        Msg.toast(target, "🗝 Keys!", "+" + n + " " + c.name + " key" + (n == 1 ? "" : "s"), "minecraft:trial_key");
        return null;
    }

    public static Map<String, Object> describe(ServerPlayerEntity p) {
        Profile pr = Data.I.profile(p);
        Map<String, Object> m = new LinkedHashMap<>();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Crate c : all()) {
            Map<String, Object> cm = new LinkedHashMap<>();
            cm.put("id", c.id); cm.put("name", c.name); cm.put("icon", c.icon); cm.put("color", c.color); cm.put("price", c.price);
            cm.put("keys", keys(pr, c.id));
            int total = c.total();
            List<Map<String, Object>> rw = new ArrayList<>();
            for (Reward r : c.rewards) rw.add(Map.of("name", r.name, "icon", r.icon, "rarity", r.rarity, "chance", Math.round(r.weight * 1000.0 / total) / 10.0));
            cm.put("rewards", rw);
            list.add(cm);
        }
        m.put("crates", list);
        m.put("freeWait", freeWait(pr));
        m.put("seq", pr.crateSeq);
        m.put("last", pr.lastCrate);
        m.put("lastIndex", pr.lastCrateIndex);
        return m;
    }
}
