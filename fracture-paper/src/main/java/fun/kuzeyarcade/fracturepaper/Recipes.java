package fun.kuzeyarcade.fracturepaper;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.*;

import java.util.*;

/** Special crafting recipes and the Recipe Journal that shows them. */
public final class Recipes implements Listener {

    public record Def(String id, String title, String category, String desc, String[] shape, Map<Character, ItemStack> key, List<ItemStack> shapeless, ItemStack result, String allowCustom) {}
    public static final List<Def> DEFS = new ArrayList<>();
    static final Map<String, Def> BY_KEY = new HashMap<>();

    static ItemStack m(Material x) { return new ItemStack(x); }

    static void shaped(String id, String title, String cat, String desc, ItemStack result, String allowCustom, String[] shape, Object... key) {
        Map<Character, ItemStack> k = new LinkedHashMap<>();
        for (int i = 0; i + 1 < key.length; i += 2) k.put((Character) key[i], key[i + 1] instanceof Material mat ? m(mat) : (ItemStack) key[i + 1]);
        DEFS.add(new Def(id, title, cat, desc, shape, k, null, result, allowCustom));
    }

    static void shapeless(String id, String title, String cat, String desc, ItemStack result, Material... ing) {
        List<ItemStack> l = new ArrayList<>();
        for (Material x : ing) l.add(m(x));
        DEFS.add(new Def(id, title, cat, desc, null, null, l, result, null));
    }

    public static void register() {
        DEFS.clear();
        String V = "Special recipes", F = "Fracture items";
        shaped("enchanted_golden_apple", "Enchanted Golden Apple", V, "The famous god apple, craftable again: 8 gold blocks around an apple.", m(Material.ENCHANTED_GOLDEN_APPLE), null,
            new String[]{"GGG", "GAG", "GGG"}, 'G', Material.GOLD_BLOCK, 'A', Material.APPLE);
        shaped("trident", "Trident", V, "No drowned farming needed. Prismarine shards and crystals.", m(Material.TRIDENT), null,
            new String[]{" SS", " CS", "C  "}, 'S', Material.PRISMARINE_SHARD, 'C', Material.PRISMARINE_CRYSTALS);
        shaped("saddle", "Saddle", V, "Leather, string and iron.", m(Material.SADDLE), null,
            new String[]{"LLL", "LSL", "I I"}, 'L', Material.LEATHER, 'S', Material.STRING, 'I', Material.IRON_INGOT);
        shapeless("name_tag", "Name Tag", V, "Paper, string and an iron ingot.", m(Material.NAME_TAG), Material.PAPER, Material.STRING, Material.IRON_INGOT);
        shapeless("experience_bottle", "Bottle o' Enchanting", V, "A glass bottle, lapis and glowstone dust.", m(Material.EXPERIENCE_BOTTLE), Material.GLASS_BOTTLE, Material.LAPIS_LAZULI, Material.GLOWSTONE_DUST);
        shaped("elytra", "Elytra", V, "Phantom membranes and a nether star: wings without the End city hunt.", m(Material.ELYTRA), null,
            new String[]{"MSM", "MNM", "M M"}, 'M', Material.PHANTOM_MEMBRANE, 'S', Material.STRING, 'N', Material.NETHER_STAR);
        shaped("totem_of_undying", "Totem of Undying", V, "Gold blocks, emeralds and a golden apple.", m(Material.TOTEM_OF_UNDYING), null,
            new String[]{"GEG", "EAE", "GEG"}, 'G', Material.GOLD_BLOCK, 'E', Material.EMERALD, 'A', Material.GOLDEN_APPLE);
        shaped("cobweb", "Cobweb", V, "Five string in an X.", m(Material.COBWEB), null, new String[]{"S S", " S ", "S S"}, 'S', Material.STRING);
        shaped("budding_amethyst", "Budding Amethyst", V, "Grow your own amethyst: amethyst blocks around a diamond.", m(Material.BUDDING_AMETHYST), null,
            new String[]{"AAA", "ADA", "AAA"}, 'A', Material.AMETHYST_BLOCK, 'D', Material.DIAMOND);
        shaped("chainmail_helmet", "Chainmail Helmet", V, "Iron nuggets in a helmet shape.", m(Material.CHAINMAIL_HELMET), null, new String[]{"NNN", "N N"}, 'N', Material.IRON_NUGGET);
        shaped("chainmail_chestplate", "Chainmail Chestplate", V, "Iron nuggets in a chestplate shape.", m(Material.CHAINMAIL_CHESTPLATE), null, new String[]{"N N", "NNN", "NNN"}, 'N', Material.IRON_NUGGET);
        shaped("chainmail_leggings", "Chainmail Leggings", V, "Iron nuggets in a leggings shape.", m(Material.CHAINMAIL_LEGGINGS), null, new String[]{"NNN", "N N", "N N"}, 'N', Material.IRON_NUGGET);
        shaped("chainmail_boots", "Chainmail Boots", V, "Iron nuggets in a boots shape.", m(Material.CHAINMAIL_BOOTS), null, new String[]{"N N", "N N"}, 'N', Material.IRON_NUGGET);
        shaped("heart_of_the_sea", "Heart of the Sea", V, "Nautilus shells, prismarine crystals and a diamond block.", m(Material.HEART_OF_THE_SEA), null,
            new String[]{"NPN", "PDP", "NPN"}, 'N', Material.NAUTILUS_SHELL, 'P', Material.PRISMARINE_CRYSTALS, 'D', Material.DIAMOND_BLOCK);
        shapeless("leather_from_flesh", "Leather", V, "Four rotten flesh make one leather.", m(Material.LEATHER), Material.ROTTEN_FLESH, Material.ROTTEN_FLESH, Material.ROTTEN_FLESH, Material.ROTTEN_FLESH);
        shaped("wither_skeleton_skull", "Wither Skeleton Skull", V, "Coal blocks around a skeleton skull.", m(Material.WITHER_SKELETON_SKULL), null,
            new String[]{"CCC", "CSC", "CCC"}, 'C', Material.COAL_BLOCK, 'S', Material.SKELETON_SKULL);
        shaped("dragon_breath", "Dragon's Breath", V, "Popped chorus fruit around a glass bottle.", m(Material.DRAGON_BREATH), null,
            new String[]{"PPP", "PBP", "PPP"}, 'P', Material.POPPED_CHORUS_FRUIT, 'B', Material.GLASS_BOTTLE);

        shaped("heart_crystal", "Heart Crystal", F, "+1 max heart in Lifesteal. Right-click to use.", Items.heart(1), null,
            new String[]{"GDG", "DTD", "GDG"}, 'G', Material.GOLD_BLOCK, 'D', Material.DIAMOND, 'T', Material.TOTEM_OF_UNDYING);
        shaped("revive_beacon", "Revive Beacon", F, "Brings back a player who is out. Needs real Heart Crystals.", Items.revive(), "heart_crystal",
            new String[]{"HTH", "TBT", "HTH"}, 'H', Items.heart(1), 'T', Material.TOTEM_OF_UNDYING, 'B', Material.BEACON);
        shaped("energy_shard", "Energy Shard", F, "+1 gem energy (max 5).", Items.shard(1), null,
            new String[]{"AEA", "EDE", "AEA"}, 'A', Material.AMETHYST_SHARD, 'E', Material.EMERALD, 'D', Material.DIAMOND);
        shaped("orbital_core", "Orbital Core", F, "One orbital TNT strike where you look.", Items.core(1), null,
            new String[]{"DTD", "TET", "DTD"}, 'D', Material.DIAMOND, 'T', Material.TNT, 'E', Material.ENDER_EYE);
        shaped("reroll_token", "Reroll Token", F, "A new random power. Needs a real Energy Shard in the middle.", Items.reroll(), "energy_shard",
            new String[]{"AEA", "ENE", "AEA"}, 'A', Material.AMETHYST_SHARD, 'E', Material.EMERALD_BLOCK, 'N', Items.shard(1));
        DEFS.add(new Def("recipe_journal", "Recipe Journal", F, "This book! Every special recipe with its grid.", null, null, List.of(m(Material.BOOK), m(Material.AMETHYST_SHARD), m(Material.FEATHER)), Items.journal(), null));

        for (Def d : DEFS) {
            NamespacedKey k = new NamespacedKey(FracturePlugin.get(), d.id);
            Bukkit.removeRecipe(k);
            Recipe r;
            if (d.shape != null) {
                ShapedRecipe s = new ShapedRecipe(k, d.result);
                s.shape(d.shape);
                for (var e : d.key.entrySet()) s.setIngredient(e.getKey(), Items.id(e.getValue()) != null ? new RecipeChoice.ExactChoice(e.getValue()) : new RecipeChoice.MaterialChoice(e.getValue().getType()));
                r = s;
            } else {
                ShapelessRecipe s = new ShapelessRecipe(k, d.result);
                for (ItemStack i : d.shapeless) s.addIngredient(i.getType());
                r = s;
            }
            Bukkit.addRecipe(r);
            BY_KEY.put(k.toString(), d);
        }
    }

    /** Special items can't be used as normal ingredients (no crafting a gem into dye). */
    @EventHandler
    public void prepare(PrepareItemCraftEvent e) {
        Recipe r = e.getRecipe();
        Def d = r instanceof org.bukkit.Keyed kd ? BY_KEY.get(kd.getKey().toString()) : null;
        for (ItemStack s : e.getInventory().getMatrix()) {
            String id = Items.id(s);
            if (id == null) continue;
            if (d != null && id.equals(d.allowCustom)) continue;
            e.getInventory().setResult(null);
            return;
        }
    }

    @EventHandler
    public void join(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Profile pr = Store.I.profile(p);
        if (!pr.gotJournal) { pr.gotJournal = true; Items.give(p, Items.journal()); }
        List<NamespacedKey> keys = new ArrayList<>();
        for (Def d : DEFS) keys.add(new NamespacedKey(FracturePlugin.get(), d.id));
        p.discoverRecipes(keys);
    }

    // ------------------------------------------------------------ the journal

    public static void open(Player p) {
        Gui g = new Gui(4, "<dark_gray>✎ Recipe Journal (" + DEFS.size() + ")");
        for (int i = 0; i < DEFS.size() && i < 27; i++) {
            Def d = DEFS.get(i);
            ItemStack icon = d.result.clone();
            icon.setAmount(1);
            var meta = icon.getItemMeta();
            meta.displayName(T.i((d.category.startsWith("F") ? "<light_purple>" : "<yellow>") + d.title));
            List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
            lore.add(T.i("<dark_gray>" + d.category));
            for (String l : Gui.wrap(d.desc)) lore.add(T.i("<gray>" + l));
            lore.add(T.i("<green>Click to see the recipe"));
            meta.lore(lore);
            icon.setItemMeta(meta);
            g.set(i, icon, c -> show(c.p(), d));
        }
        g.set(27, Gui.icon(Material.OAK_DOOR, "<gray>Back to menu"), c -> Menu.main(c.p()));
        g.set(31, Gui.icon(Material.NETHERITE_SWORD, "<gold>Legendary Forge", "Six one-of-a-kind weapons.", "<green>Click to open"), c -> Legendary.menu(c.p()));
        g.set(35, Gui.icon(Material.KNOWLEDGE_BOOK, "<yellow>Tip", "All of these are also in your", "recipe book (green book in", "the crafting table)."));
        g.fill(Material.BLACK_STAINED_GLASS_PANE);
        g.show(p);
    }

    static void show(Player p, Def d) {
        Gui g = new Gui(5, "<dark_gray>✎ " + d.title);
        g.fill(Material.GRAY_STAINED_GLASS_PANE);
        int[] grid = {10, 11, 12, 19, 20, 21, 28, 29, 30};
        for (int s : grid) g.set(s, new ItemStack(Material.AIR));
        if (d.shape != null) {
            for (int r = 0; r < d.shape.length; r++) for (int c = 0; c < d.shape[r].length(); c++) {
                ItemStack it = d.key.get(d.shape[r].charAt(c));
                if (it != null) g.set(grid[r * 3 + c], it.clone());
            }
        } else for (int i = 0; i < d.shapeless.size(); i++) g.set(grid[i], d.shapeless.get(i).clone());
        g.set(23, Gui.icon(Material.ARROW, d.shape == null ? "<yellow>Shapeless: any order" : "<yellow>Craft"));
        g.set(25, d.result.clone());
        g.set(40, Gui.icon(Material.WRITABLE_BOOK, "<white>" + d.title, Gui.lore(d.desc)));
        g.set(36, Gui.icon(Material.ARROW, "<gray>← All recipes"), c -> open(c.p()));
        g.show(p);
    }
}
