package fun.kuzeyarcade.fracture.smp;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import fun.kuzeyarcade.fracture.FractureSMP;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryOps;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;

/**
 * The 666 Unstable kits from the Free Play mod. They come inside the jar (resources/unstable_kits),
 * are never written to kits.json, and are shown in the Kits tab one category page at a time
 * (all of them at once would be too big to send to the menu every second).
 */
public final class UnstableKits {
    private UnstableKits() {}

    /** The groups, in menu order: id, name, the words in a kit's name that put it there. */
    public enum Cat {
        LAW("The LAW", "law|sarge|police|officer|guard|warden|swat"),
        CINDERCREST("Cindercrest", "cinder|flame|lomedy|blaze|ember|fire"),
        MAFIA("Mafia & Null", "mafia|bandit|null|don|hitman|wraith"),
        PRISON("Prison Break", "prison|prisoner|jail"),
        PVP("PvP & SMP", "pvp|smp|kit|lifesteal|netherite|diamond|tournament|duel|crystal|mace|axe|bow|sword|spear"),
        OTHER("Everyone else", null);

        public final String display;
        final Pattern words;
        Cat(String display, String words) { this.display = display; this.words = words == null ? null : Pattern.compile(words); }

        static Cat of(String name) {
            String n = name.toLowerCase(Locale.ROOT);
            for (Cat c : new Cat[]{PRISON, LAW, CINDERCREST, MAFIA, PVP}) if (c.words.matcher(n).find()) return c;
            return OTHER;
        }

        public static Cat parse(String s) {
            for (Cat c : values()) if (c.name().equalsIgnoreCase(s)) return c;
            return null;
        }
    }

    public static final int PAGE = 40;
    public static final int COOLDOWN_MIN = 10;

    public static final List<Kits.Kit> ALL = new ArrayList<>();
    private static final Map<String, Kits.Kit> BY_ID = new HashMap<>();
    private static final Map<Cat, List<Kits.Kit>> BY_CAT = new EnumMap<>(Cat.class);
    /** What each player is looking at in the menu: category + page. */
    private static final Map<UUID, Object[]> BROWSE = new HashMap<>();

    public static Kits.Kit get(String id) { return BY_ID.get(id.toLowerCase(Locale.ROOT)); }

    public static List<Kits.Kit> in(Cat c) { return BY_CAT.getOrDefault(c, List.of()); }

    // ------------------------------------------------------------ loading

    public static void load(MinecraftServer server) {
        ALL.clear(); BY_ID.clear(); BY_CAT.clear();
        RegistryWrapper.WrapperLookup reg = server.getRegistryManager();
        RegistryOps<JsonElement> json = RegistryOps.of(JsonOps.INSTANCE, reg);
        RegistryOps<net.minecraft.nbt.NbtElement> nbt = RegistryOps.of(NbtOps.INSTANCE, reg);
        Map<String, ItemStack> icons = new HashMap<>();
        int bad = 0;
        try (InputStream idx = UnstableKits.class.getResourceAsStream("/unstable_kits/index.txt")) {
            if (idx == null) { FractureSMP.LOG.warn("Unstable kits are missing from the jar"); return; }
            for (String file : new String(idx.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                file = file.trim();
                if (file.isEmpty()) continue;
                try (InputStream in = UnstableKits.class.getResourceAsStream("/unstable_kits/" + file)) {
                    if (in == null) continue;
                    JsonElement root = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                    if (!root.isJsonObject()) continue;
                    String base = file.replaceAll("(?i)\\.json$", "");
                    if (base.toLowerCase(Locale.ROOT).endsWith(".icon")) {
                        icons.put(idOf(base.substring(0, base.length() - 5)), stack(root.getAsJsonObject(), json, nbt));
                        continue;
                    }
                    bad += read(base, root.getAsJsonObject(), json, nbt);
                } catch (Exception e) { FractureSMP.LOG.warn("Skipping Unstable kit {}: {}", file, e.toString()); }
            }
        } catch (Exception e) { FractureSMP.LOG.error("Could not read the Unstable kits", e); }
        for (var e : icons.entrySet()) {
            Kits.Kit k = BY_ID.get(e.getKey());
            if (k != null && !e.getValue().isEmpty()) k.icon = Registries.ITEM.getId(e.getValue().getItem()).toString();
        }
        FractureSMP.LOG.info("Loaded {} Unstable kits ({} items were from another version and lost some details)", ALL.size(), bad);
    }

    /** Reads one kit file. Returns how many items could only be read partly. */
    private static int read(String base, JsonObject o, RegistryOps<JsonElement> json, RegistryOps<net.minecraft.nbt.NbtElement> nbt) {
        Kits.Kit k = new Kits.Kit();
        k.pack = true;
        k.slots = new TreeMap<>();
        k.ender = new ArrayList<>();
        int bad = 0;
        for (var e : o.entrySet()) {
            if (e.getKey().equals("ender") && e.getValue().isJsonObject()) {
                for (var x : e.getValue().getAsJsonObject().entrySet()) {
                    if (!x.getValue().isJsonObject()) continue;
                    ItemStack s = stack(x.getValue().getAsJsonObject(), json, nbt);
                    if (s == PARTLY) { bad++; s = lastPartly; }
                    if (!s.isEmpty()) k.ender.add(Kits.enc(s));
                }
                continue;
            }
            int slot;
            try { slot = Integer.parseInt(e.getKey()); } catch (NumberFormatException ex) { continue; }
            if (slot < 0 || slot > 40 || !e.getValue().isJsonObject()) continue;
            ItemStack s = stack(e.getValue().getAsJsonObject(), json, nbt);
            if (s == PARTLY) { bad++; s = lastPartly; }
            if (s.isEmpty()) continue;
            JsonElement enc = Kits.enc(s);
            k.slots.put(slot, enc);
            k.items.add(enc);
        }
        k.items.addAll(k.ender);
        if (k.items.isEmpty()) return bad;
        k.id = idOf(base);
        if (Kits.get(k.id) != null && !Kits.get(k.id).pack) k.id = "u_" + k.id; // don't hide a Fracture kit with the same name
        k.name = base.replace('_', ' ');
        Cat cat = Cat.of(base);
        k.category = cat.display;
        k.cooldownMinutes = COOLDOWN_MIN;
        k.desc = "Unstable kit · " + cat.display + " · " + k.items.size() + " items";
        k.icon = Registries.ITEM.getId(Kits.dec(firstIcon(k)).getItem()).toString();
        ALL.add(k);
        BY_ID.put(k.id, k);
        BY_CAT.computeIfAbsent(cat, c -> new ArrayList<>()).add(k);
        return bad;
    }

    private static JsonElement firstIcon(Kits.Kit k) {
        for (int s : new int[]{0, 1, 2, 38, 39}) if (k.slots.containsKey(s)) return k.slots.get(s);
        return k.items.get(0);
    }

    public static String idOf(String name) {
        String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_").replaceAll("_+", "_").replaceAll("^_|_$", "");
        return s.isEmpty() ? "kit" : s;
    }

    private static final ItemStack PARTLY = new ItemStack(Items.BARRIER);
    private static ItemStack lastPartly = ItemStack.EMPTY;

    /** VexBot's exact NBT first, then the JSON form, then just the item and count (returns PARTLY then). */
    private static ItemStack stack(JsonObject o, RegistryOps<JsonElement> json, RegistryOps<net.minecraft.nbt.NbtElement> nbt) {
        if (o.has("vexbot:nbt")) {
            try {
                byte[] bytes = Base64.getDecoder().decode(o.get("vexbot:nbt").getAsString());
                NbtCompound tag = NbtIo.readCompound(new DataInputStream(new ByteArrayInputStream(bytes)), NbtSizeTracker.of(2_000_000));
                var r = ItemStack.CODEC.parse(nbt, tag).result();
                if (r.isPresent()) return r.get();
            } catch (Exception ignored) { }
        }
        JsonObject copy = o.deepCopy();
        copy.remove("vexbot:nbt");
        var r = ItemStack.CODEC.parse(json, copy).result();
        if (r.isPresent()) return r.get();
        try {
            Item item = Registries.ITEM.get(Identifier.of(o.get("id").getAsString()));
            int count = o.has("count") ? o.get("count").getAsInt() : 1;
            if (item != Items.AIR) { lastPartly = new ItemStack(item, Math.max(1, Math.min(count, 99))); return PARTLY; }
        } catch (Exception ignored) { }
        return ItemStack.EMPTY;
    }

    // ------------------------------------------------------------ giving

    /** Puts every item back in the slot the kit maker used; anything that doesn't fit goes to the inventory or the ground. */
    public static void give(ServerPlayerEntity p, Kits.Kit k) {
        var inv = p.getInventory();
        for (var e : k.slots.entrySet()) {
            int slot = e.getKey();
            ItemStack s = Kits.dec(e.getValue());
            if (s.isEmpty()) continue;
            EquipmentSlot eq = switch (slot) { case 36 -> EquipmentSlot.FEET; case 37 -> EquipmentSlot.LEGS; case 38 -> EquipmentSlot.CHEST; case 39 -> EquipmentSlot.HEAD; case 40 -> EquipmentSlot.OFFHAND; default -> null; };
            if (eq != null) {
                if (p.getEquippedStack(eq).isEmpty()) { p.equipStack(eq, s); continue; }
            } else if (slot < 36 && inv.getStack(slot).isEmpty()) { inv.setStack(slot, s); continue; }
            Economy.give(p, s);
        }
        for (JsonElement e : k.ender) {
            ItemStack s = Kits.dec(e);
            if (s.isEmpty()) continue;
            ItemStack left = p.getEnderChestInventory().addStack(s);
            if (!left.isEmpty()) Economy.give(p, left);
        }
        p.currentScreenHandler.sendContentUpdates();
    }

    // ------------------------------------------------------------ menu

    public static void browse(ServerPlayerEntity p, Cat c, int page) {
        int pages = Math.max(1, (in(c).size() + PAGE - 1) / PAGE);
        BROWSE.put(p.getUuid(), new Object[]{c, Math.max(0, Math.min(page, pages - 1))});
    }

    /** What the Kits tab needs: the groups, and the kits on the page this player is looking at. */
    public static Map<String, Object> menu(ServerPlayerEntity p) {
        Object[] b = BROWSE.getOrDefault(p.getUuid(), new Object[]{Cat.LAW, 0});
        Cat cat = (Cat) b[0];
        int page = (Integer) b[1];
        List<Kits.Kit> list = in(cat);
        int pages = Math.max(1, (list.size() + PAGE - 1) / PAGE);
        Map<String, Object> m = new LinkedHashMap<>();
        List<Map<String, Object>> cats = new ArrayList<>();
        for (Cat c : Cat.values()) cats.add(Map.of("id", c.name(), "name", c.display, "count", in(c).size()));
        m.put("cats", cats);
        m.put("total", ALL.size());
        m.put("cat", cat.name());
        m.put("page", page);
        m.put("pages", pages);
        List<Map<String, Object>> kits = new ArrayList<>();
        for (int i = page * PAGE; i < Math.min(list.size(), (page + 1) * PAGE); i++) kits.add(MenuService.kitInfo(p, list.get(i)));
        m.put("kits", kits);
        return m;
    }
}
