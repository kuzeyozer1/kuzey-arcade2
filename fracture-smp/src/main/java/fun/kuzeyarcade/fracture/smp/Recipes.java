package fun.kuzeyarcade.fracture.smp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fun.kuzeyarcade.fracture.FractureSMP;
import fun.kuzeyarcade.fracture.ModItems;
import fun.kuzeyarcade.fracture.Msg;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

/** The Recipe Journal: every special crafting recipe this mod adds, read straight from its recipe files. */
public final class Recipes {
    private Recipes() {}

    static final Map<String, String> DESC = Map.ofEntries(
        Map.entry("fracture-smp:recipe_journal", "Right-click to open this journal. You get one free when you first join."),
        Map.entry("fracture-smp:reroll_token", "Right-click to reroll your current power: a new gem, element or glitch."),
        Map.entry("fracture-smp:heart_crystal", "Right-click for +1 max heart in Lifesteal."),
        Map.entry("fracture-smp:revive_beacon", "Bring an eliminated player back into the game."),
        Map.entry("fracture-smp:energy_shard", "Right-click for +1 gem energy."),
        Map.entry("fracture-smp:orbital_core", "Put it with a fishing rod in the Orbitals tab to make an orbital cannon rod."),
        Map.entry("fracture-smp:stasis_hook", "Hook a player and trap them in a stasis chamber."),
        Map.entry("fracture-smp:control_tablet", "Opens the Fracture control menu."),
        Map.entry("minecraft:enchanted_golden_apple", "The old Notch apple recipe is back: 8 gold blocks and an apple."),
        Map.entry("minecraft:trident", "No more drowned farming: craft one from prismarine."),
        Map.entry("minecraft:saddle", "Leather, string and iron."),
        Map.entry("minecraft:name_tag", "Paper, string and an iron ingot."),
        Map.entry("minecraft:experience_bottle", "A bottle, lapis and glowstone."),
        Map.entry("minecraft:elytra", "Phantom membranes around a Nether Star. Expensive, but you can fly."),
        Map.entry("minecraft:totem_of_undying", "Gold blocks, emeralds and a golden apple."),
        Map.entry("minecraft:cobweb", "Five string in an X."),
        Map.entry("minecraft:budding_amethyst", "Grow your own amethyst."),
        Map.entry("minecraft:chainmail_helmet", "Iron nuggets, like any armor."),
        Map.entry("minecraft:chainmail_chestplate", "Iron nuggets, like any armor."),
        Map.entry("minecraft:chainmail_leggings", "Iron nuggets, like any armor."),
        Map.entry("minecraft:chainmail_boots", "Iron nuggets, like any armor."),
        Map.entry("minecraft:heart_of_the_sea", "Nautilus shells, prismarine and a diamond block."),
        Map.entry("minecraft:leather", "Four rotten flesh make one leather."),
        Map.entry("minecraft:wither_skeleton_skull", "A skeleton skull wrapped in coal blocks."),
        Map.entry("minecraft:dragon_breath", "Popped chorus fruit around a bottle."));

    static List<Map<String, Object>> cache;

    static String ingredient(JsonElement e) {
        if (e == null || e.isJsonNull()) return "";
        if (e.isJsonArray()) { JsonArray a = e.getAsJsonArray(); return a.isEmpty() ? "" : ingredient(a.get(0)); }
        if (e.isJsonObject()) { JsonObject o = e.getAsJsonObject(); return o.has("item") ? o.get("item").getAsString() : o.has("tag") ? "#" + o.get("tag").getAsString() : ""; }
        return e.getAsString();
    }

    public static List<Map<String, Object>> all() {
        if (cache != null) return cache;
        List<Map<String, Object>> out = new ArrayList<>();
        try {
            Optional<Path> dir = FabricLoader.getInstance().getModContainer(FractureSMP.MOD_ID).flatMap(c -> c.findPath("data/" + FractureSMP.MOD_ID + "/recipe"));
            if (dir.isPresent()) {
                List<Path> files;
                try (Stream<Path> s = Files.list(dir.get())) { files = s.filter(f -> f.toString().endsWith(".json")).sorted().toList(); }
                for (Path f : files) {
                    JsonObject o = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
                    String type = o.get("type").getAsString();
                    String[] grid = new String[9];
                    Arrays.fill(grid, "");
                    if (type.endsWith("crafting_shaped")) {
                        JsonArray pat = o.getAsJsonArray("pattern");
                        JsonObject key = o.getAsJsonObject("key");
                        for (int r = 0; r < pat.size() && r < 3; r++) {
                            String row = pat.get(r).getAsString();
                            for (int c = 0; c < row.length() && c < 3; c++) {
                                char ch = row.charAt(c);
                                if (ch != ' ') grid[r * 3 + c] = ingredient(key.get(String.valueOf(ch)));
                            }
                        }
                    } else if (type.endsWith("crafting_shapeless")) {
                        JsonArray ing = o.getAsJsonArray("ingredients");
                        for (int i = 0; i < ing.size() && i < 9; i++) grid[i] = ingredient(ing.get(i));
                    } else continue;
                    JsonObject res = o.getAsJsonObject("result");
                    String id = res.get("id").getAsString();
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", id);
                    m.put("file", f.getFileName().toString().replace(".json", ""));
                    m.put("count", res.has("count") ? res.get("count").getAsInt() : 1);
                    m.put("shapeless", type.endsWith("shapeless"));
                    m.put("grid", grid);
                    m.put("category", id.startsWith(FractureSMP.MOD_ID + ":") ? "Fracture items" : "Special recipes");
                    m.put("desc", DESC.getOrDefault(id, ""));
                    out.add(m);
                }
            }
        } catch (Exception e) {
            FractureSMP.LOG.error("Could not read the recipe journal", e);
        }
        out.sort(Comparator.comparing((Map<String, Object> m) -> (String) m.get("category")).thenComparing(m -> (String) m.get("id")));
        cache = out;
        return out;
    }

    /** First time someone joins they get a Recipe Journal. */
    public static void onJoin(ServerPlayerEntity p) {
        Profile pr = fun.kuzeyarcade.fracture.Data.I.profile(p);
        if (pr.gotJournal) return;
        pr.gotJournal = true;
        Economy.give(p, new ItemStack(ModItems.RECIPE_JOURNAL));
        Msg.toast(p, "📖 Recipe Journal", "Every special recipe and legendary weapon is inside. Right-click it!", "fracture-smp:recipe_journal");
        Msg.sound(p, SoundEvents.ITEM_BOOK_PAGE_TURN, 1f, 1f);
    }
}
