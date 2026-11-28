package dev.kuzey.freeplay.quest;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.economy.Economy;
import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.gui.Icon;
import dev.kuzey.freeplay.gui.Menu;
import dev.kuzey.freeplay.gui.Menus;
import dev.kuzey.freeplay.item.ModItems;
import dev.kuzey.freeplay.npc.Npcs;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

import java.time.LocalDate;
import java.util.*;

/**
 * Daily quests (3 a day, picked from a pool that depends on your faction) and the story:
 * five chapters that walk you through the whole mod, ending with The Unstable.
 */
public class Quests {
	public static final int DAILY_COUNT = 3;

	// ================= the daily quest pool =================
	/** One kind of quest that can be picked. faction = null means anyone can get it. */
	record Template(String type, String target, int min, int max, int coinsEach, int pointsEach, Faction faction, String text) {}

	private static final List<Template> POOL = List.of(
		new Template("KILL", "minecraft:zombie", 8, 16, 3, 1, null, "Defeat %d Zombies"),
		new Template("KILL", "minecraft:skeleton", 6, 14, 3, 1, null, "Defeat %d Skeletons"),
		new Template("KILL", "minecraft:spider", 6, 12, 3, 1, null, "Defeat %d Spiders"),
		new Template("KILL", "minecraft:creeper", 4, 8, 6, 2, null, "Defeat %d Creepers"),
		new Template("KILL", "minecraft:enderman", 2, 5, 14, 3, null, "Defeat %d Endermen"),
		new Template("KILL", "minecraft:blaze", 4, 8, 10, 3, Faction.CINDERCREST, "Defeat %d Blazes for the forge"),
		new Template("KILL", "minecraft:pillager", 3, 8, 10, 3, Faction.LAW, "Stop %d Pillagers"),
		new Template("KILL", "minecraft:witch", 2, 4, 15, 3, Faction.MAFIA, "Get rid of %d Witches (they know too much)"),
		new Template("MINE", "ore", 16, 32, 2, 1, null, "Mine %d ores"),
		new Template("MINE", "minecraft:diamond_ore", 2, 5, 20, 4, null, "Mine %d diamond ore"),
		new Template("MINE", "log", 32, 64, 1, 1, null, "Chop %d logs"),
		new Template("MINE", "minecraft:ancient_debris", 1, 3, 60, 10, Faction.CINDERCREST, "Dig up %d Ancient Debris"),
		new Template("MINE", "minecraft:obsidian", 6, 12, 5, 2, Faction.CINDERCREST, "Mine %d obsidian for the forge"),
		new Template("DELIVER", "minecraft:iron_ingot", 16, 32, 6, 1, null, "Bring %d iron ingots"),
		new Template("DELIVER", "minecraft:bread", 16, 32, 2, 1, null, "Bring %d bread for the town"),
		new Template("DELIVER", "minecraft:gold_ingot", 8, 16, 9, 2, Faction.MAFIA, "Bring %d gold ingots for the Family"),
		new Template("DELIVER", "minecraft:redstone", 32, 64, 1, 1, Faction.LAW, "Bring %d redstone for the alarms"),
		new Template("DELIVER", "minecraft:blaze_rod", 4, 8, 12, 2, Faction.CINDERCREST, "Bring %d blaze rods"),
		new Template("ARREST", "player", 1, 2, 60, 15, Faction.LAW, "Arrest %d wanted players"),
		new Template("SELL", "any", 100, 250, 0, 0, null, "Sell items worth %d coins"),
		new Template("WAR_KILL", "player", 2, 4, 40, 10, Faction.MAFIA, "Win %d fights in a war"),
		new Template("BOSS", "any", 1, 1, 150, 30, null, "Help beat any boss"),
		new Template("POWER", "any", 5, 10, 4, 1, null, "Use item powers %d times"),
		new Template("CLAIM", "chunk", 1, 2, 30, 5, null, "Claim %d chunks for your faction"),
		new Template("BOT", "any", 1, 3, 40, 8, null, "Beat %d kit fighters (duels, hunters, hitmen)"),
		new Template("ORBITAL", "any", 1, 2, 35, 6, Faction.CINDERCREST, "Call down %d orbital strikes"),
		new Template("KIT", "any", 1, 1, 20, 3, null, "Buy a kit from /kits")
	);

	// ================= the story =================
	/** A chapter has a few steps. A step is done when its counter reaches "need". */
	record Step(String type, String target, int need, String text) {}

	record Chapter(String title, String intro, List<Step> steps, int coins, int points, Item reward, String outro) {}

	private static final List<Chapter> STORY = List.of(
		new Chapter("Chapter 1: New in Town",
			"You wake up near Free Town with 50 coins and nothing else. Better learn how things work around here.",
			List.of(new Step("TALK", "guide", 1, "Talk to the Town Guide"),
				new Step("VISIT", "town", 1, "Find Free Town"),
				new Step("SELL", "any", 20, "Sell 20 coins' worth to the Merchant")),
			60, 0, ModItems.EMBER_FLASK, "\"Not bad for a newcomer. Now... pick a side.\""),
		new Chapter("Chapter 2: Pick a Side",
			"Three factions rule this land: The LAW, The Mafia and Cindercrest. Visit their bases and join one.",
			List.of(new Step("VISIT", "law", 1, "Visit the LAW Headquarters"),
				new Step("VISIT", "mafia", 1, "Find the Mafia Hideout"),
				new Step("VISIT", "cindercrest", 1, "Climb up to Cindercrest Citadel"),
				new Step("JOIN", "any", 1, "Join a faction")),
			100, 30, ModItems.SMOKE_BOMB, "\"Welcome to the family. Whichever family that is.\""),
		new Chapter("Chapter 3: Making a Name",
			"A faction is only as strong as its members. Earn your place.",
			List.of(new Step("QUEST", "daily", 3, "Finish 3 daily quests"),
				new Step("CLAIM", "chunk", 1, "Claim a chunk of land"),
				new Step("POWER", "any", 3, "Use an item power 3 times")),
			150, 60, ModItems.RALLY_HORN, "\"People are starting to know your name.\""),
		new Chapter("Chapter 4: The Three Champions",
			"Each faction has an old enemy sleeping under the Colosseum. Wake one and beat it.",
			List.of(new Step("VISIT", "arena", 1, "Go to the Boss Colosseum"),
				new Step("BOSS", "any", 1, "Beat the Ember Tyrant, The Enforcer or The Don")),
			250, 100, ModItems.CINDER_SHARD, "\"The ground is shaking. Something bigger is waking up...\""),
		new Chapter("Chapter 5: The Unstable",
			"The land itself is breaking apart. Everything leads to one fight. Gather everyone. Beat The Unstable.",
			List.of(new Step("BOSS", "unstable", 1, "Beat The Unstable")),
			1000, 300, ModItems.COIN_BAG, "\"You saved the server. For now. Free play is yours: wars, bosses, bounties. Have fun!\"")
	);

	public int storyLength() { return STORY.size(); }

	// ================= daily quests =================
	private static String today() { return LocalDate.now().toString(); }

	/** Makes sure the player has today's quests. */
	public List<FPData.Quest> daily(ServerPlayer p) {
		FPData.PlayerRec r = FactionManager.rec(p);
		if (!today().equals(r.dailyDay) || r.daily.isEmpty()) {
			r.dailyDay = today();
			r.daily = roll(p.getUUID(), r.faction);
			FreePlay.data().markDirty();
		}
		return r.daily;
	}

	private List<FPData.Quest> roll(UUID who, Faction f) {
		// the same player gets the same quests all day, even after a restart
		Random rnd = new Random(who.getMostSignificantBits() ^ today().hashCode() ^ f.ordinal() * 31L);
		List<Template> can = new ArrayList<>();
		for (Template t : POOL) if (t.faction == null || t.faction == f) can.add(t);
		List<Template> faction = new ArrayList<>();
		for (Template t : can) if (t.faction == f) faction.add(t);
		List<FPData.Quest> out = new ArrayList<>();
		Set<Template> used = new HashSet<>();
		if (!faction.isEmpty()) used.add(faction.get(rnd.nextInt(faction.size()))); // one quest from your own faction if you have one
		while (used.size() < DAILY_COUNT && used.size() < can.size()) used.add(can.get(rnd.nextInt(can.size())));
		for (Template t : used) {
			FPData.Quest q = new FPData.Quest();
			q.type = t.type;
			q.target = t.target;
			q.need = t.min + rnd.nextInt(t.max - t.min + 1);
			q.coins = t.type.equals("SELL") ? q.need / 4 : Math.max(10, q.need * t.coinsEach);
			q.points = t.type.equals("SELL") ? 5 : Math.max(2, q.need * t.pointsEach);
			q.text = String.format(t.text, q.need);
			out.add(q);
		}
		return out;
	}

	public boolean hasReward(ServerPlayer p) {
		for (FPData.Quest q : daily(p)) if (q.done && !q.claimed) return true;
		return false;
	}

	// ================= progress from the game =================
	/** Something happened. type is KILL/MINE/SELL/..., target is what (a mob id, a block id...). */
	public void progress(ServerPlayer p, String type, String target, int n) {
		if (p == null || n <= 0) return;
		for (FPData.Quest q : daily(p)) {
			if (q.done || !q.type.equals(type) || !matches(q.target, target)) continue;
			q.have = Math.min(q.need, q.have + n);
			if (q.have >= q.need) {
				q.done = true;
				Txt.title(p, "&a&lQUEST DONE!", "&f" + q.text);
				Txt.msg(p, "&aQuest done: &f" + q.text + " &7- claim your reward with &e/quests");
				Txt.sound(p, SoundEvents.PLAYER_LEVELUP, 1.3f);
			} else if (q.need >= 10 && q.have % Math.max(1, q.need / 4) == 0) Txt.bar(p, "&a" + q.text + ": &f" + q.have + "/" + q.need);
			FreePlay.data().markDirty();
		}
		story(p, type, target, n);
	}

	private boolean matches(String want, String got) {
		if (want.equals(got) || want.equals("any")) return true;
		if (want.equals("ore")) return got.endsWith("_ore") || got.equals("minecraft:ancient_debris");
		if (want.equals("log")) return got.endsWith("_log") || got.endsWith("_stem");
		return false;
	}

	public void onKill(ServerPlayer p, Entity dead) {
		progress(p, "KILL", BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType()).toString(), 1);
	}

	public void onMine(ServerPlayer p, BlockState state) {
		progress(p, "MINE", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), 1);
	}

	public void onVisit(ServerPlayer p, String spot) {
		FPData.PlayerRec r = FactionManager.rec(p);
		if (r.visited.add(spot)) FreePlay.data().markDirty();
		story(p, "VISIT", spot, 1);
	}

	public void onTalk(ServerPlayer p, Npcs.Role role) { story(p, "TALK", role.name().toLowerCase(Locale.ROOT), 1); }

	public void onJoinFaction(ServerPlayer p, Faction f) {
		if (!f.real()) return;
		story(p, "JOIN", "any", 1);
		FPData.PlayerRec r = FactionManager.rec(p);
		// new faction, new faction quests (keep finished ones so nobody loses a reward)
		r.daily.removeIf(q -> !q.done);
		List<FPData.Quest> fresh = roll(p.getUUID(), f);
		for (FPData.Quest q : fresh) if (r.daily.size() < DAILY_COUNT) r.daily.add(q);
	}

	/** Hand in items for DELIVER quests. */
	public void deliver(ServerPlayer p, FPData.Quest q) {
		if (q.done || !q.type.equals("DELIVER")) return;
		Item item = BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(q.target));
		int need = q.need - q.have;
		int taken = Economy.remove(p, item, need);
		if (taken == 0) { Txt.msg(p, "&cYou don't have any " + item.getName().getString() + "."); return; }
		progress(p, "DELIVER", q.target, taken);
		Txt.msg(p, "&aHanded in " + taken + " " + item.getName().getString() + ".");
	}

	public void claim(ServerPlayer p, FPData.Quest q) {
		if (!q.done || q.claimed) return;
		q.claimed = true;
		FPData.PlayerRec r = FactionManager.rec(p);
		r.questsDone++;
		Economy.give(p, q.coins, "quest");
		FactionManager.addPoints(p, q.points, "quest");
		if (r.faction.real()) FreePlay.data().addBank(r.faction, q.coins / 5);
		Txt.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f);
		story(p, "QUEST", "daily", 1);
		boolean all = true;
		for (FPData.Quest o : r.daily) if (!o.claimed) all = false;
		if (all) {
			Txt.msg(p, "&6&lAll daily quests done! &eBonus: a Coin Bag. New quests tomorrow.");
			Economy.giveItem(p, new ItemStack(ModItems.COIN_BAG));
		}
		FreePlay.data().markDirty();
	}

	// ================= story =================
	private void story(ServerPlayer p, String type, String target, int n) {
		FPData.PlayerRec r = FactionManager.rec(p);
		if (r.story >= STORY.size()) return;
		Chapter ch = STORY.get(r.story);
		boolean changed = false;
		for (int i = 0; i < ch.steps.size(); i++) {
			Step s = ch.steps.get(i);
			if (!s.type.equals(type) || !matches(s.target, target)) continue;
			String key = r.story + ":" + i;
			int have = r.storyProgress.getOrDefault(key, 0);
			if (have >= s.need) continue;
			r.storyProgress.put(key, Math.min(s.need, have + n));
			if (have + n >= s.need) Txt.msg(p, "&d📖 Story: &f" + s.text + " &a✔");
			changed = true;
		}
		if (!changed) return;
		FreePlay.data().markDirty();
		for (int i = 0; i < ch.steps.size(); i++) if (!stepDone(r, r.story, i, ch.steps.get(i))) return;
		finishChapter(p, r, ch);
	}

	/** A step is done when its counter is full. Visiting a place this world doesn't have counts as done, so the story never gets stuck. */
	private boolean stepDone(FPData.PlayerRec r, int chapter, int i, Step s) {
		if (s.type.equals("VISIT") && FreePlay.spots().get(s.target) == null) return true;
		if (s.type.equals("TALK") && FreePlay.spots().get("town") == null) return true;
		return r.storyProgress.getOrDefault(chapter + ":" + i, 0) >= s.need;
	}

	/** Re-checks the current chapter (after an admin adds or removes places). */
	public void recheckStory(ServerPlayer p) {
		FPData.PlayerRec r = FactionManager.rec(p);
		if (r.story >= STORY.size()) return;
		Chapter ch = STORY.get(r.story);
		for (int i = 0; i < ch.steps.size(); i++) if (!stepDone(r, r.story, i, ch.steps.get(i))) return;
		finishChapter(p, r, ch);
	}

	private void finishChapter(ServerPlayer p, FPData.PlayerRec r, Chapter ch) {
		Txt.title(p, "&d&l" + ch.title, "&a&lCOMPLETE");
		Txt.msg(p, "&d" + ch.outro);
		Economy.give(p, ch.coins, ch.title);
		if (ch.points > 0) FactionManager.addPoints(p, ch.points, "story");
		Economy.giveItem(p, new ItemStack(ch.reward));
		Txt.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f);
		r.story++;
		if (r.story < STORY.size()) {
			Chapter next = STORY.get(r.story);
			Txt.msg(p, "&d📖 " + next.title + "&7: " + next.intro);
			// steps you already did count straight away (like visiting a place you've been to)
			for (String v : new ArrayList<>(r.visited)) story(p, "VISIT", v, 1);
			if (r.faction.real()) story(p, "JOIN", "any", 1);
		} else {
			Txt.all(p.level().getServer(), "&d&l✦ " + p.getGameProfile().name() + " finished the Unstable SMP story! ✦");
		}
	}

	// ================= menu =================
	public void openMenu(ServerPlayer p) {
		List<FPData.Quest> list = daily(p);
		FPData.PlayerRec r = FactionManager.rec(p);
		Menu.open(p, "&a&lQuests", 5, b -> {
			b.set(4, Icon.of(Items.CLOCK).name("&eDaily quests").lore("New quests every day.", "One is always for your faction.", "Finish all " + DAILY_COUNT + " for a bonus Coin Bag!").build());
			int[] at = {11, 13, 15};
			for (int i = 0; i < list.size() && i < at.length; i++) {
				FPData.Quest q = list.get(i);
				List<String> lore = new ArrayList<>();
				lore.add("Progress: &f" + q.have + "/" + q.need + " " + bar(q.have, q.need));
				lore.add("Reward: &6" + q.coins + " coins &7+ &b" + q.points + " points");
				lore.add("");
				if (q.claimed) lore.add("&8Reward claimed");
				else if (q.done) lore.add("&a&lClick to claim!");
				else if (q.type.equals("DELIVER")) lore.add("&eClick to hand in items");
				else lore.add(hint(q.type));
				Item icon = q.claimed ? Items.MAP : q.done ? Items.EMERALD : questIcon(q.type);
				b.set(at[i], Icon.of(icon).name((q.done ? "&a✔ " : "&f") + q.text).lore(lore).glow(q.done && !q.claimed).build(), (pl, x, s) -> {
					if (q.done) claim(pl, q); else deliver(pl, q);
					openMenu(pl);
				});
			}
			// story
			if (r.story >= STORY.size()) {
				b.set(31, Icon.of(Items.NETHER_STAR).name("&d&lStory complete!").lore("You beat The Unstable.", "Now it's free play!").glow(true).build());
			} else {
				Chapter ch = STORY.get(r.story);
				List<String> lore = new ArrayList<>();
				lore.addAll(wrap(ch.intro, 34));
				lore.add("");
				for (int i = 0; i < ch.steps.size(); i++) {
					Step s = ch.steps.get(i);
					int have = r.storyProgress.getOrDefault(r.story + ":" + i, 0);
					lore.add((stepDone(r, r.story, i, s) ? "&a✔ " : "&7○ ") + s.text + (s.need > 1 ? " &8(" + Math.min(have, s.need) + "/" + s.need + ")" : ""));
				}
				lore.add("");
				lore.add("&6Reward: " + ch.coins + " coins + " + ch.reward.getName().getString());
				b.set(31, Icon.of(Items.WRITTEN_BOOK).name("&d&l" + ch.title + " &7(" + (r.story + 1) + "/" + STORY.size() + ")").lore(lore).build());
			}
			b.back(36, Menus::main);
			b.close(44);
			b.border();
		});
	}

	private static String bar(int have, int need) {
		int filled = need == 0 ? 10 : Math.min(10, have * 10 / need);
		return "&a" + "|".repeat(filled) + "&8" + "|".repeat(10 - filled);
	}

	private static String hint(String type) {
		return switch (type) {
			case "KILL" -> "&7Go hunting.";
			case "MINE" -> "&7Go mining.";
			case "ARREST" -> "&7Hit wanted players with handcuffs.";
			case "SELL" -> "&7Sell to the Merchant in town.";
			case "WAR_KILL" -> "&7Declare a war, then win fights.";
			case "BOSS" -> "&7Buy a sigil from the Arena Master.";
			case "POWER" -> "&7Right-click power items.";
			case "CLAIM" -> "&7Use /claim.";
			case "BOT" -> "&7Try a bot duel: /duel";
			case "ORBITAL" -> "&7Use an Orbital Strike Cannon.";
			case "KIT" -> "&7Open /kits.";
			default -> "";
		};
	}

	private static Item questIcon(String type) {
		return switch (type) {
			case "KILL" -> Items.IRON_SWORD;
			case "MINE" -> Items.IRON_PICKAXE;
			case "DELIVER" -> Items.CHEST;
			case "ARREST" -> ModItems.HANDCUFFS;
			case "SELL" -> ModItems.COIN;
			case "WAR_KILL" -> Items.RED_BANNER;
			case "BOSS" -> Items.WITHER_SKELETON_SKULL;
			case "POWER" -> Items.BLAZE_POWDER;
			case "CLAIM" -> Items.GRASS_BLOCK;
			case "BOT" -> Items.NETHERITE_SWORD;
			case "ORBITAL" -> ModItems.ORBITAL_CANNON;
			case "KIT" -> Items.CHEST;
			default -> Items.PAPER;
		};
	}

	static List<String> wrap(String s, int width) {
		List<String> out = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String w : s.split(" ")) {
			if (line.length() + w.length() + 1 > width && line.length() > 0) { out.add(line.toString()); line.setLength(0); }
			if (line.length() > 0) line.append(' ');
			line.append(w);
		}
		if (line.length() > 0) out.add(line.toString());
		return out;
	}
}
