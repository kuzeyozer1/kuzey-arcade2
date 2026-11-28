package dev.kuzey.freeplay.kit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DynamicOps;
import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.economy.Economy;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.gui.Icon;
import dev.kuzey.freeplay.gui.Menu;
import dev.kuzey.freeplay.gui.Menus;
import dev.kuzey.freeplay.util.Txt;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Loads the kits (the Unstable Story VexBot kits that ship with the mod, plus any kits in
 * config/unstablefreeplay/kits and the server's vexbot_kits folder), prices them, and lets players
 * browse, preview and buy them. Bots and kit mobs are dressed with them too.
 * <p>
 * Two file formats are read: plain item JSON ({"id","count","components"}) and VexBot's
 * {"vexbot:nbt": base64} entries, which keep every detail of the item.
 */
public class KitManager {
	public static final long BUY_COOLDOWN_MS = 3 * 60 * 1000L;
	public static final int PAGE = 28; // kits per page (the inside of a 6-row menu)

	private final Map<String, Kit> kits = new LinkedHashMap<>();
	private int failedItems;

	public Collection<Kit> all() { return kits.values(); }

	public Kit get(String id) {
		Kit k = kits.get(id.toLowerCase(Locale.ROOT));
		if (k != null) return k;
		for (Kit x : kits.values()) if (x.name.equalsIgnoreCase(id)) return x;
		return null;
	}

	public List<String> ids() { return new ArrayList<>(kits.keySet()); }

	public List<Kit> in(Kit.Category c) {
		List<Kit> out = new ArrayList<>();
		for (Kit k : kits.values()) if (k.category == c) out.add(k);
		return out;
	}

	public Kit random(Kit.Category c, Random rnd) {
		List<Kit> l = c == null ? new ArrayList<>(kits.values()) : in(c);
		if (l.isEmpty()) l = new ArrayList<>(kits.values());
		return l.isEmpty() ? null : l.get(rnd.nextInt(l.size()));
	}

	// =============================================================== loading
	public void load(MinecraftServer server) {
		kits.clear();
		failedItems = 0;
		RegistryOps<JsonElement> json = RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, server.registryAccess());
		RegistryOps<Tag> nbt = RegistryOps.create(NbtOps.INSTANCE, server.registryAccess());
		Map<String, ItemStack> icons = new HashMap<>();

		// 1) the kits that come with the mod
		int builtIn = 0;
		try (InputStream idx = KitManager.class.getResourceAsStream("/kits/index.txt")) {
			if (idx != null) {
				for (String file : new String(idx.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
					file = file.trim();
					if (file.isEmpty()) continue;
					try (InputStream in = KitManager.class.getResourceAsStream("/kits/" + file)) {
						if (in == null) continue;
						if (read(file, new String(in.readAllBytes(), StandardCharsets.UTF_8), "built-in", json, nbt, icons)) builtIn++;
					}
				}
			}
		} catch (IOException e) { FreePlay.LOG.error("Could not read the built-in kits", e); }

		// 2) your own kits, and 3) VexBot's kit folder (later ones replace earlier ones with the same name)
		int extra = 0;
		for (Path dir : List.of(configDir(), server.getServerDirectory().resolve("vexbot_kits"))) {
			if (!Files.isDirectory(dir)) continue;
			try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.json")) {
				for (Path f : ds) {
					try {
						if (read(f.getFileName().toString(), Files.readString(f), dir.endsWith("vexbot_kits") ? "vexbot_kits" : "config", json, nbt, icons)) extra++;
					} catch (Exception e) { FreePlay.LOG.warn("Skipping kit {}: {}", f, e.toString()); }
				}
			} catch (IOException e) { FreePlay.LOG.warn("Could not list {}", dir); }
		}
		for (Map.Entry<String, ItemStack> e : icons.entrySet()) {
			Kit k = kits.get(e.getKey());
			if (k != null && !e.getValue().isEmpty()) k.icon = e.getValue();
		}
		FreePlay.LOG.info("Loaded {} kits ({} built in, {} from folders, {} items could not be read)", kits.size(), builtIn, extra, failedItems);
	}

	public static Path configDir() { return FabricLoader.getInstance().getConfigDir().resolve("unstablefreeplay").resolve("kits"); }

	private boolean read(String file, String text, String source, RegistryOps<JsonElement> json, RegistryOps<Tag> nbt, Map<String, ItemStack> icons) {
		JsonElement root = JsonParser.parseString(text);
		if (!root.isJsonObject()) return false;
		JsonObject o = root.getAsJsonObject();
		String base = file.replaceAll("(?i)\\.json$", "");
		if (base.toLowerCase(Locale.ROOT).endsWith(".icon")) { // the picture a kit shows in menus
			icons.put(idOf(base.substring(0, base.length() - 5)), stack(o, json, nbt));
			return false;
		}
		Map<Integer, ItemStack> slots = new TreeMap<>();
		List<ItemStack> ender = new ArrayList<>();
		for (Map.Entry<String, JsonElement> e : o.entrySet()) {
			if (e.getKey().equals("ender") && e.getValue().isJsonObject()) {
				for (Map.Entry<String, JsonElement> x : e.getValue().getAsJsonObject().entrySet()) {
					ItemStack s = x.getValue().isJsonObject() ? stack(x.getValue().getAsJsonObject(), json, nbt) : ItemStack.EMPTY;
					if (!s.isEmpty()) ender.add(s);
				}
				continue;
			}
			int slot;
			try { slot = Integer.parseInt(e.getKey()); } catch (NumberFormatException ex) { continue; }
			if (slot < 0 || slot > 40 || !e.getValue().isJsonObject()) continue;
			ItemStack s = stack(e.getValue().getAsJsonObject(), json, nbt);
			if (!s.isEmpty()) slots.put(slot, s);
		}
		if (slots.isEmpty() && ender.isEmpty()) return false;
		String id = idOf(base);
		Kit k = new Kit(id, base, category(base), slots, ender, defaultIcon(slots), price(slots, ender), source);
		kits.put(id, k);
		return true;
	}

	public static String idOf(String name) {
		String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "_").replaceAll("_+", "_").replaceAll("^_|_$", "");
		return s.isEmpty() ? "kit" : s;
	}

	/** Reads one item: VexBot's exact NBT first, then the JSON form, then just the item and count. */
	private ItemStack stack(JsonObject o, RegistryOps<JsonElement> json, RegistryOps<Tag> nbt) {
		if (o.has("vexbot:nbt")) {
			try {
				byte[] bytes = Base64.getDecoder().decode(o.get("vexbot:nbt").getAsString());
				CompoundTag tag = NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes)), NbtAccounter.create(2_000_000));
				Optional<ItemStack> r = ItemStack.CODEC.parse(nbt, tag).result();
				if (r.isPresent()) return r.get();
			} catch (Exception ignored) { }
		}
		JsonObject copy = o.deepCopy();
		copy.remove("vexbot:nbt");
		Optional<ItemStack> r = ItemStack.CODEC.parse(json, copy).result();
		if (r.isPresent()) return r.get();
		// last try: keep the item even if some of its details are from another version
		try {
			Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(o.get("id").getAsString()));
			int count = o.has("count") ? o.get("count").getAsInt() : 1;
			if (item != Items.AIR) { failedItems++; return new ItemStack(item, Math.max(1, Math.min(count, 99))); }
		} catch (Exception ignored) { }
		failedItems++;
		return ItemStack.EMPTY;
	}

	// =============================================================== sorting and prices
	private static final Pattern LAW = Pattern.compile("law|sarge|police|officer|guard|warden|swat");
	private static final Pattern CINDER = Pattern.compile("cinder|flame|lomedy|blaze|ember|fire");
	private static final Pattern MAFIA = Pattern.compile("mafia|bandit|null|don|hitman|wraith");
	private static final Pattern PRISON = Pattern.compile("prison|prisoner|jail");
	private static final Pattern PVP = Pattern.compile("pvp|smp|kit|lifesteal|netherite|diamond|tournament|duel|crystal|mace|axe|bow|sword|spear");

	public static Kit.Category category(String name) {
		String n = name.toLowerCase(Locale.ROOT);
		if (PRISON.matcher(n).find()) return Kit.Category.PRISON;
		if (LAW.matcher(n).find()) return Kit.Category.LAW;
		if (CINDER.matcher(n).find()) return Kit.Category.CINDERCREST;
		if (MAFIA.matcher(n).find()) return Kit.Category.MAFIA;
		if (PVP.matcher(n).find()) return Kit.Category.PVP;
		return Kit.Category.OTHER;
	}

	/** What a kit costs in coins: strong gear costs more. */
	public static int price(Map<Integer, ItemStack> slots, List<ItemStack> ender) {
		double p = 20;
		List<ItemStack> all = new ArrayList<>(slots.values());
		all.addAll(ender);
		for (ItemStack s : all) {
			String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
			int n = s.getCount();
			if (id.startsWith("netherite_")) p += 45;
			else if (id.startsWith("diamond_")) p += 18;
			else if (id.equals("mace")) p += 120;
			else if (id.equals("elytra")) p += 100;
			else if (id.equals("trident")) p += 40;
			else if (id.equals("totem_of_undying")) p += 35 * n;
			else if (id.equals("enchanted_golden_apple")) p += 30 * n;
			else if (id.equals("golden_apple")) p += 1.5 * n;
			else if (id.equals("end_crystal") || id.equals("respawn_anchor")) p += 1.2 * n;
			else if (id.equals("ender_pearl") || id.equals("wind_charge")) p += 1.5 * n;
			else if (id.contains("potion")) p += 4;
			else if (id.contains("shulker_box")) p += 60;
			else if (id.equals("experience_bottle")) p += 0.5 * n;
			else p += 0.2 * n;
			if (s.isEnchanted()) p += 6;
		}
		return (int) Math.max(30, Math.min(4000, Math.round(p / 5) * 5));
	}

	private static ItemStack defaultIcon(Map<Integer, ItemStack> slots) {
		for (int s : new int[]{0, 1, 2, 38, 39}) {
			ItemStack i = slots.get(s);
			if (i != null && !i.isEmpty()) return i.copyWithCount(1);
		}
		return slots.values().stream().findFirst().map(i -> i.copyWithCount(1)).orElse(new ItemStack(Items.CHEST));
	}

	// =============================================================== giving kits out
	/** Gives a kit. replace = clear the inventory first and put every item in its exact slot. */
	public void give(ServerPlayer p, Kit k, boolean replace) {
		var inv = p.getInventory();
		if (replace) inv.clearContent();
		for (Map.Entry<Integer, ItemStack> e : k.slots.entrySet()) {
			int slot = e.getKey();
			ItemStack s = e.getValue().copy();
			if (replace || inv.getItem(slot).isEmpty()) inv.setItem(slot, s);
			else Economy.giveItem(p, s);
		}
		if (!k.ender.isEmpty()) {
			if (replace) p.getEnderChestInventory().clearContent();
			for (ItemStack s : k.ender) {
				ItemStack left = p.getEnderChestInventory().addItem(s.copy());
				if (!left.isEmpty()) Economy.giveItem(p, left);
			}
		}
		p.inventoryMenu.broadcastChanges();
	}

	/** Dresses a mob in a kit's armour and gives it the kit's best weapon. */
	public void dress(Mob m, Kit k) {
		int[] armor = {36, 37, 38, 39};
		EquipmentSlot[] eq = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
		for (int i = 0; i < 4; i++) {
			ItemStack s = k.armor(armor[i]);
			if (!s.isEmpty()) { m.setItemSlot(eq[i], s.copy()); m.setDropChance(eq[i], 0f); }
		}
		ItemStack weapon = bestWeapon(k);
		if (!weapon.isEmpty()) { m.setItemSlot(EquipmentSlot.MAINHAND, weapon.copy()); m.setDropChance(EquipmentSlot.MAINHAND, 0f); }
		ItemStack off = k.armor(40);
		if (!off.isEmpty()) { m.setItemSlot(EquipmentSlot.OFFHAND, off.copy()); m.setDropChance(EquipmentSlot.OFFHAND, 0f); }
	}

	public static ItemStack bestWeapon(Kit k) {
		ItemStack best = ItemStack.EMPTY;
		int bestScore = 0;
		for (ItemStack s : k.slots.values()) {
			String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
			int score = id.equals("mace") ? 9 : id.endsWith("_sword") ? (id.startsWith("netherite") ? 8 : id.startsWith("diamond") ? 7 : 5)
				: id.endsWith("_axe") ? (id.startsWith("netherite") ? 7 : 6) : id.equals("trident") ? 6 : 0;
			if (score > bestScore) { bestScore = score; best = s; }
		}
		return best;
	}

	/** Copies the built-in kits into the server's vexbot_kits folder so VexBot's own kit menu can use them too. */
	public int installForVexBot(MinecraftServer server) {
		Path dir = server.getServerDirectory().resolve("vexbot_kits");
		int n = 0;
		try (InputStream idx = KitManager.class.getResourceAsStream("/kits/index.txt")) {
			if (idx == null) return 0;
			Files.createDirectories(dir);
			for (String file : new String(idx.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
				file = file.trim();
				if (file.isEmpty() || file.contains("/") || file.contains("\\") || file.contains("..")) continue;
				Path target = dir.resolve(file);
				if (Files.exists(target)) continue; // never overwrite someone's own kit
				try (InputStream in = KitManager.class.getResourceAsStream("/kits/" + file)) {
					if (in != null) { Files.copy(in, target); n++; }
				}
			}
		} catch (IOException e) { FreePlay.LOG.error("Could not copy kits for VexBot", e); }
		return n;
	}

	// =============================================================== menus
	public void openCategories(ServerPlayer p) {
		Menu.open(p, "&b&lKits &8· &7" + kits.size() + " kits", 4, b -> {
			int[] at = {10, 11, 12, 14, 15, 16};
			Kit.Category[] cs = Kit.Category.values();
			for (int i = 0; i < cs.length; i++) {
				Kit.Category c = cs[i];
				List<Kit> l = in(c);
				ItemStack icon = l.isEmpty() ? new ItemStack(Items.BARRIER) : l.get(0).icon.copyWithCount(1);
				List<String> lore = new ArrayList<>();
				lore.add(l.size() + " kits");
				if (c.faction != null) lore.add(c.faction.color + "Members of " + c.faction.display + " pay 25% less");
				lore.add("");
				lore.add("&eClick to look");
				b.set(at[i], Icon.of(icon).name(c.display).lore(lore).build(), (pl, r, s) -> openList(pl, c, 0));
			}
			b.set(22, Icon.of(Items.CLOCK).name("&7How kits work").lore("Buy a kit with coins: the items go", "into your inventory (nothing is", "deleted). " + (BUY_COOLDOWN_MS / 60000) + " minute wait between kits.",
				"", "Practice with a kit in a &5bot duel&7.").build());
			b.back(27, Menus::main);
			b.close(35);
			b.border();
		});
	}

	public void openList(ServerPlayer p, Kit.Category c, int page) {
		List<Kit> l = in(c);
		l.sort(Comparator.comparingInt(k -> k.price));
		int pages = Math.max(1, (l.size() + PAGE - 1) / PAGE);
		int pg = Math.max(0, Math.min(page, pages - 1));
		Menu.open(p, c.display + " &8· " + (pg + 1) + "/" + pages, 6, b -> {
			int[] slots = b.inner();
			for (int i = 0; i < PAGE && pg * PAGE + i < l.size(); i++) {
				Kit k = l.get(pg * PAGE + i);
				b.set(slots[i], Icon.of(k.icon.copyWithCount(1)).name("&f" + k.name).lore("&6" + priceFor(p, k) + " coins", k.itemCount() + " items", "", "&eClick to look inside").build(),
					(pl, r, s) -> openPreview(pl, k, x -> openList(x, c, pg)));
			}
			if (pg > 0) b.set(48, Icon.of(Items.ARROW).name("&ePrevious page").build(), (pl, r, s) -> openList(pl, c, pg - 1));
			if (pg < pages - 1) b.set(50, Icon.of(Items.ARROW).name("&eNext page").build(), (pl, r, s) -> openList(pl, c, pg + 1));
			b.set(49, Icon.of(Items.GOLD_INGOT).name("&6You have " + Economy.coins(p) + " coins").build());
			b.back(45, this::openCategories);
			b.close(53);
			b.border();
		});
	}

	/** Shows exactly what's in a kit, laid out like an inventory. */
	public void openPreview(ServerPlayer p, Kit k, java.util.function.Consumer<ServerPlayer> back) {
		Menu.open(p, "&8Kit: &f" + k.name, 6, b -> {
			for (int s = 9; s <= 35; s++) { ItemStack i = k.slots.get(s); if (i != null) b.set(s - 9, i.copy()); }
			for (int s = 0; s <= 8; s++) { ItemStack i = k.slots.get(s); if (i != null) b.set(27 + s, i.copy()); }
			int[] armorOrder = {39, 38, 37, 36, 40};
			for (int i = 0; i < armorOrder.length; i++) { ItemStack it = k.slots.get(armorOrder[i]); if (it != null) b.set(36 + i, it.copy()); }
			if (!k.ender.isEmpty()) b.set(43, Icon.of(Items.ENDER_CHEST).name("&5+ " + k.ender.size() + " ender chest items").build());
			for (int i = 36; i < 45; i++) if (i > 40 && i != 43) b.set(i, Icon.filler());
			String why = blocked(p, k);
			b.set(49, Icon.of(Items.EMERALD).name("&aBuy for &6" + priceFor(p, k) + " coins").lore(why == null ? "&7Items go into your inventory." : "&c" + why).glow(why == null).build(), (pl, r, s) -> { buy(pl, k); pl.closeContainer(); });
			b.set(51, Icon.of(Items.NETHERITE_SWORD).name("&5Bot duel with this kit").lore("A bot wearing this kit fights", "you in the Colosseum.", "&6" + dev.kuzey.freeplay.compat.BotDirector.DUEL_COST + " coins &7· win &6" + dev.kuzey.freeplay.compat.BotDirector.DUEL_REWARD).build(),
				(pl, r, s) -> { pl.closeContainer(); FreePlay.bots().startDuel(pl, k); });
			if (FreePlay.isAdmin(p)) b.set(47, Icon.of(Items.COMMAND_BLOCK).name("&cAdmin: take it for free").lore("Right-click: replace my inventory").build(), (pl, r, s) -> { give(pl, k, r); pl.closeContainer(); Txt.msg(pl, "&aKit " + k.name + " given."); });
			if (back != null) b.back(45, back);
			b.close(53);
			for (int i = 45; i < 54; i++) if (i != 45 && i != 47 && i != 49 && i != 51 && i != 53) b.set(i, Icon.filler());
		});
	}

	public int priceFor(ServerPlayer p, Kit k) {
		int price = k.price;
		if (k.category.faction != null && FactionManager.of(p) == k.category.faction) price = price * 3 / 4;
		return price;
	}

	public String blocked(ServerPlayer p, Kit k) {
		if (FreePlay.wanted().jailed(p)) return "No kits in jail.";
		long last = FactionManager.rec(p).cooldowns.getOrDefault("kit", 0L);
		long left = BUY_COOLDOWN_MS - (System.currentTimeMillis() - last);
		if (left > 0 && !p.isCreative()) return "Wait " + Txt.time(left / 1000) + " for another kit.";
		return null;
	}

	public void buy(ServerPlayer p, Kit k) {
		String why = blocked(p, k);
		if (why != null) { Txt.msg(p, "&c" + why); Txt.sound(p, SoundEvents.VILLAGER_NO, 1f); return; }
		int price = priceFor(p, k);
		if (!Economy.take(p, price)) return;
		FPData.PlayerRec r = FactionManager.rec(p);
		r.cooldowns.put("kit", System.currentTimeMillis());
		give(p, k, false);
		if (k.category.faction != null) FreePlay.data().addBank(k.category.faction, price / 10);
		Txt.msg(p, "&aYou got the &f" + k.name + " &akit for &6" + price + " coins&a.");
		Txt.sound(p, SoundEvents.ARMOR_EQUIP_NETHERITE.value(), 1f);
		FreePlay.quests().progress(p, "KIT", "any", 1);
	}
}
