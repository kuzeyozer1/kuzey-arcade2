package dev.kuzey.freeplay.life;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.economy.Economy;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.gui.Icon;
import dev.kuzey.freeplay.gui.Menu;
import dev.kuzey.freeplay.gui.Menus;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

/**
 * Jobs: pick one and get paid a little for the work you do anyway.
 * Every action gives job XP; each level pays 20% more (up to level 10).
 * Blocks a player placed themselves don't pay, so nobody can place and break the same log forever.
 */
public final class Jobs {
	private Jobs() {}

	public enum Job {
		MINER("Miner", Items.IRON_PICKAXE, "&7", "Mine ores. Rarer ores pay more."),
		LUMBERJACK("Lumberjack", Items.IRON_AXE, "&6", "Chop logs from trees."),
		FARMER("Farmer", Items.WHEAT, "&a", "Harvest fully grown crops, melons and pumpkins."),
		HUNTER("Hunter", Items.BOW, "&c", "Defeat hostile mobs.");

		public final String display, color, desc;
		public final Item icon;

		Job(String display, Item icon, String color, String desc) { this.display = display; this.icon = icon; this.color = color; this.desc = desc; }

		public static Job parse(String s) {
			for (Job j : values()) if (j.name().equalsIgnoreCase(s)) return j;
			return null;
		}
	}

	public static final int MAX_LEVEL = 10;
	public static final int CHANGE_COST = 100;
	public static final long CHANGE_COOLDOWN_MS = 60 * 60_000L; // 1 hour

	/** XP needed to reach a level: 0, 100, 250, 450, 700, ... */
	public static int xpFor(int level) { return level <= 1 ? 0 : 50 * (level - 1) * (level + 2) / 2; }

	public static int level(int xp) {
		int l = 1;
		while (l < MAX_LEVEL && xp >= xpFor(l + 1)) l++;
		return l;
	}

	public static Job of(FPData.PlayerRec r) { return Job.parse(r.job); }

	public static int xp(FPData.PlayerRec r, Job j) { return r.jobXp.getOrDefault(j.name(), 0); }

	// ------------------------------------------------------------------ blocks placed by players don't pay
	private static final Set<Long> PLACED = Collections.newSetFromMap(new LinkedHashMap<>() {
		@Override protected boolean removeEldestEntry(Map.Entry<Long, Boolean> e) { return size() > 50_000; }
	});

	public static void placed(BlockPos pos, Block block) {
		if (pays(block.defaultBlockState()) > 0) PLACED.add(pos.asLong());
	}

	/** Base coins for breaking a block (any job). 0 = this block pays nothing. */
	private static double pays(BlockState s) {
		if (s.is(BlockTags.LOGS)) return 0.6;
		if (s.is(BlockTags.COAL_ORES)) return 1;
		if (s.is(BlockTags.COPPER_ORES)) return 1;
		if (s.is(BlockTags.IRON_ORES)) return 2;
		if (s.is(BlockTags.REDSTONE_ORES) || s.is(BlockTags.LAPIS_ORES)) return 2;
		if (s.is(BlockTags.GOLD_ORES)) return 3;
		if (s.is(BlockTags.EMERALD_ORES)) return 6;
		if (s.is(BlockTags.DIAMOND_ORES)) return 8;
		if (s.is(Blocks.NETHER_QUARTZ_ORE)) return 1.5;
		if (s.is(Blocks.ANCIENT_DEBRIS)) return 15;
		if (s.getBlock() instanceof CropBlock crop && crop.isMaxAge(s)) return 0.5;
		if (s.is(Blocks.MELON) || s.is(Blocks.PUMPKIN)) return 0.6;
		return 0;
	}

	private static Job jobFor(BlockState s) {
		if (s.is(BlockTags.LOGS)) return Job.LUMBERJACK;
		if (s.getBlock() instanceof CropBlock || s.is(Blocks.MELON) || s.is(Blocks.PUMPKIN)) return Job.FARMER;
		return Job.MINER;
	}

	public static void onBreak(ServerPlayer p, Level level, BlockPos pos, BlockState s) {
		double base = pays(s);
		if (base <= 0) return;
		if (PLACED.remove(pos.asLong())) return;
		work(p, jobFor(s), base);
	}

	public static void onKill(ServerPlayer p, Entity dead) {
		if (!(dead instanceof Enemy)) return;
		double base = dead.getType() == net.minecraft.world.entity.EntityType.WARDEN ? 40 : dead instanceof net.minecraft.world.entity.monster.EnderMan ? 3 : 1.5;
		work(p, Job.HUNTER, base);
	}

	/** Pays the player if this work matches their job. */
	private static void work(ServerPlayer p, Job kind, double base) {
		if (FreePlay.isBot(p) || p.isCreative()) return;
		FPData.PlayerRec r = FactionManager.rec(p);
		Job j = of(r);
		if (j != kind) return;
		int before = level(xp(r, j));
		int xp = xp(r, j) + Math.max(1, (int) Math.round(base * 2));
		r.jobXp.put(j.name(), xp);
		int lvl = level(xp);
		double pay = base * (1 + 0.2 * (lvl - 1)) * Events.coinMultiplier();
		r.jobPending += pay;
		int whole = (int) r.jobPending;
		if (whole > 0) {
			r.jobPending -= whole;
			r.coins += whole;
			if (Txt.barFree(p)) Txt.bar(p, j.color + j.display + " &6+" + whole + " coins" + (Events.goldRush() ? " &e(Gold Rush x2)" : "") + " &8· &7Lv " + lvl);
		}
		if (lvl > before) {
			Txt.title(p, j.color + "&l" + j.display + " level " + lvl + "!", "&7You now earn &a+" + (20 * (lvl - 1)) + "%&7 coins");
			Txt.sound(p, SoundEvents.PLAYER_LEVELUP, 1f);
			if (lvl == MAX_LEVEL) Txt.all(p.level().getServer(), "&e" + p.getGameProfile().name() + " &7became a master " + j.color + j.display + "&7!");
		}
		FreePlay.data().markDirty();
	}

	public static void choose(ServerPlayer p, Job j) {
		FPData.PlayerRec r = FactionManager.rec(p);
		if (of(r) == j) { Txt.msg(p, "&7You are already a " + j.color + j.display + "&7."); return; }
		boolean first = r.job.isEmpty();
		long wait = r.jobChangedAt + CHANGE_COOLDOWN_MS - System.currentTimeMillis();
		if (!first && wait > 0 && !FreePlay.isAdmin(p)) { Txt.msg(p, "&cYou can change jobs again in " + Txt.time(wait / 1000) + "."); return; }
		if (!first && !Economy.take(p, CHANGE_COST)) return;
		r.job = j.name();
		r.jobChangedAt = System.currentTimeMillis();
		FreePlay.data().markDirty();
		Txt.title(p, j.color + "&l" + j.display, "&7" + j.desc);
		Txt.sound(p, SoundEvents.VILLAGER_YES, 1f);
		Txt.msg(p, "&aYou are now a " + j.color + j.display + "&a! &7Your XP in every job is kept.");
	}

	public static void menu(ServerPlayer p) {
		FPData.PlayerRec r = FactionManager.rec(p);
		Job mine = of(r);
		Menu.open(p, "&e&lJobs", 4, b -> {
			int[] at = {10, 12, 14, 16};
			Job[] all = Job.values();
			for (int i = 0; i < all.length; i++) {
				Job j = all[i];
				int xp = xp(r, j), lvl = level(xp);
				List<String> lore = new ArrayList<>();
				lore.add("&f" + j.desc);
				lore.add("");
				lore.add("Level &e" + lvl + "&7/" + MAX_LEVEL + " &8(" + xp + " XP)");
				if (lvl < MAX_LEVEL) lore.add("Next level at &e" + xpFor(lvl + 1) + " XP");
				lore.add("Pay bonus: &a+" + (20 * (lvl - 1)) + "%");
				lore.add("");
				if (j == mine) lore.add("&a✔ Your job");
				else if (r.job.isEmpty()) lore.add("&eClick to pick this job (free)");
				else lore.add("&eClick to switch &7(&6" + CHANGE_COST + " coins&7, then wait 1 hour)");
				b.set(at[i], Icon.of(j.icon).name(j.color + "&l" + j.display).lore(lore).glow(j == mine).build(), (pl, x, s) -> { choose(pl, j); menu(pl); });
			}
			b.set(22, Icon.of(Items.GOLD_NUGGET).name("&6How jobs pay").lore("Do your job's work to earn coins", "and job XP. Each level pays 20% more.",
				"Blocks you placed yourself don't pay.", Events.goldRush() ? "&e&lGold Rush is on: double pay!" : "&7Gold Rush events pay double.").build());
			b.back(27, Menus::main);
			b.close(35);
			b.border();
		});
	}
}
