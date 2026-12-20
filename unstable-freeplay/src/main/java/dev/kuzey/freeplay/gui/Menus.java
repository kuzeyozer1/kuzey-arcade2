package dev.kuzey.freeplay.gui;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.economy.Economy;
import dev.kuzey.freeplay.economy.Shops;
import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.faction.Rank;
import dev.kuzey.freeplay.item.ModItems;
import dev.kuzey.freeplay.law.WantedManager;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** All the clickable menus: main menu, factions, bank, bounty board, Fixer, Warden, warps. */
public final class Menus {
	private Menus() {}

	public static final long WARP_COOLDOWN_MS = 60_000;

	public static Item banner(Faction f) {
		return switch (f) {
			case LAW -> Items.BLUE_BANNER;
			case MAFIA -> Items.RED_BANNER;
			case CINDERCREST -> Items.ORANGE_BANNER;
			default -> Items.WHITE_BANNER;
		};
	}

	// ---------- main menu ----------
	public static void main(ServerPlayer p) {
		FPData.PlayerRec r = FactionManager.rec(p);
		Rank rank = FactionManager.rank(r);
		Menu.open(p, "&6&lUnstable SMP &8· &7Free Play", 5, b -> {
			List<String> me = new ArrayList<>();
			me.add("Faction: " + r.faction.color + r.faction.display);
			if (r.faction.real()) me.add("Rank: " + r.faction.color + rank.display + " &7(" + r.points + " points)");
			if (rank.next() != null && r.faction.real()) me.add("Next rank at " + rank.next().points + " points");
			me.add("Coins: &6" + r.coins);
			me.add("Wanted: " + Txt.stars(r.wanted));
			if (r.bounty > 0) me.add("Bounty on you: &6" + r.bounty);
			me.add("Kills " + r.kills + " · Deaths " + r.deaths + " · Arrests " + r.arrests);
			me.add("Bosses beaten: " + r.bossKills + " · Quests done: " + r.questsDone);
			me.add("Story chapter: " + Math.min(r.story + 1, FreePlay.quests().storyLength()) + "/" + FreePlay.quests().storyLength());
			b.set(4, Icon.of(Items.PLAYER_HEAD).name("&e&l" + p.getGameProfile().name()).lore(me).build());

			b.set(19, Icon.of(banner(r.faction)).name("&b&lFactions").lore("Join The LAW, The Mafia or", "Cindercrest, see who leads them", "and who is at war.").build(), (pl, x, s) -> factions(pl));
			b.set(20, Icon.of(Items.WRITABLE_BOOK).name("&a&lQuests").lore("Daily quests and the story.").glow(FreePlay.quests().hasReward(p)).build(), (pl, x, s) -> FreePlay.quests().openMenu(pl));
			b.set(21, Icon.of(ModItems.COIN).name("&6&lBank").lore("Your coins and your faction bank.").build(), (pl, x, s) -> bank(pl));
			b.set(22, Icon.of(Items.COMPASS).name("&d&lWarps").lore("Go to the town and the bases.", "1 minute cooldown. Not while wanted.").build(), (pl, x, s) -> warps(pl));
			b.set(23, Icon.of(Items.PAPER).name("&c&lBounty Board").lore("Who is wanted, and how much", "is on their head.").build(), (pl, x, s) -> bounties(pl));
			b.set(24, Icon.of(Items.WITHER_SKELETON_SKULL).name("&5&lBosses").lore("The four bosses and how to", "summon them.").build(), (pl, x, s) -> FreePlay.bosses().openMenu(pl));
			b.set(25, Icon.of(Items.WRITTEN_BOOK).name("&e&lGuide").lore("Get a new copy of the guide book.").build(), (pl, x, s) -> { dev.kuzey.freeplay.hud.Guide.give(pl); pl.closeContainer(); });
			b.set(29, Icon.of(Items.DIAMOND_CHESTPLATE).name("&b&lKits").lore(FreePlay.kits().all().size() + " kits from the Unstable Story", "to buy, preview and practice with.").build(), (pl, x, s) -> FreePlay.kits().openCategories(pl));
			b.set(33, Icon.of(Items.NETHERITE_SWORD).name("&5&lBot Duel").lore("Fight a fighter wearing a random", "kit in the Colosseum.", "&6" + dev.kuzey.freeplay.compat.BotDirector.DUEL_COST + " coins &7· win &6" + dev.kuzey.freeplay.compat.BotDirector.DUEL_REWARD,
				dev.kuzey.freeplay.compat.VexBridge.present() ? "&aVexBot bots are on!" : "&8Install VexBot for smarter bots").build(), (pl, x, s) -> { pl.closeContainer(); FreePlay.bots().startDuel(pl, FreePlay.kits().random(null, new java.util.Random())); });
			b.set(31, Icon.of(Items.GRASS_BLOCK).name("&2&lLand").lore(landLore(p)).build(), (pl, x, s) -> { FreePlay.claims().claim(pl); main(pl); });
			// ----- 1.1 -----
			boolean daily = dev.kuzey.freeplay.life.Daily.ready(p);
			b.set(28, Icon.of(Items.CLOCK).name("&6&lDaily Reward").lore(daily ? "&aReady! Click to claim." : "&7Come back tomorrow.",
				"Streak: &e" + r.dailyStreak + "&7/7 days", "Day 7 gives &6250 coins&7, a Coin Bag", "and 10 faction points.").glow(daily).build(), (pl, x, s) -> { dev.kuzey.freeplay.life.Daily.claim(pl); main(pl); });
			var job = dev.kuzey.freeplay.life.Jobs.of(r);
			b.set(30, Icon.of(job == null ? Items.IRON_PICKAXE : job.icon).name("&e&lJobs").lore(job == null ? "&aPick a job and earn coins" : "Your job: " + job.color + job.display + " &7(Lv " + dev.kuzey.freeplay.life.Jobs.level(dev.kuzey.freeplay.life.Jobs.xp(r, job)) + ")",
				"Miner, Lumberjack, Farmer or Hunter.", dev.kuzey.freeplay.life.Events.goldRush() ? "&e&lGold Rush: double pay now!" : "").glow(job == null).build(), (pl, x, s) -> dev.kuzey.freeplay.life.Jobs.menu(pl));
			b.set(32, Icon.of(Items.RED_BED).name("&d&lHomes").lore("Your saved places: " + r.homes.size() + "/" + dev.kuzey.freeplay.life.Homes.max(r), "/sethome · /home · /delhome").build(), (pl, x, s) -> dev.kuzey.freeplay.life.Homes.menu(pl));
			b.set(34, Icon.of(Items.GOLD_BLOCK).name("&6&lLeaderboards").lore("The best players and factions.").build(), (pl, x, s) -> dev.kuzey.freeplay.life.Boards.open(pl));
			b.set(42, Icon.of(Items.BEACON).name("&b&lServer Events").lore(dev.kuzey.freeplay.life.Events.goldRush() ? "&e&lGold Rush is on now!" : "Supply Drops and Gold Rush happen", "every 20-30 minutes.", FreePlay.data().events ? "&7Next one in about " + Txt.time(dev.kuzey.freeplay.life.Events.nextInSeconds()) : "&cEvents are turned off.").build());
			b.set(40, Icon.of(Items.OAK_SIGN).name("&7Commands").lore("/faction · /fc · /coins · /pay", "/kits · /duel [kit] · /bounty", "/bribe · /bail · /quests", "/claim · /unclaim · /war · /peace", "/jobs · /daily · /sethome · /home", "/freeplay · key U opens this menu").build());
			b.close(44);
			b.border();
		});
	}

	private static List<String> landLore(ServerPlayer p) {
		FPData.PlayerRec r = FactionManager.rec(p);
		List<String> out = new ArrayList<>();
		Faction owner = FreePlay.claims().ownerAt(p.level(), p.blockPosition());
		out.add("This chunk: " + (owner == null ? "&fwild" : owner.color + owner.display));
		out.add("Your claims: " + FreePlay.claims().claimsBy(p.getUUID()) + "/" + FactionManager.rank(r).maxClaims);
		if (r.faction.real()) out.add("Faction land: " + FreePlay.claims().claimsOf(r.faction) + " chunks");
		out.add("");
		out.add("&aClick to claim this chunk &6(" + dev.kuzey.freeplay.claim.ClaimManager.CLAIM_COST + " coins)");
		return out;
	}

	// ---------- factions ----------
	public static void factions(ServerPlayer p) {
		Menu.open(p, "&b&lFactions", 4, b -> {
			int[] at = {10, 12, 14, 16};
			Faction[] fs = {Faction.LAW, Faction.MAFIA, Faction.CINDERCREST, Faction.FREE};
			for (int i = 0; i < fs.length; i++) {
				Faction f = fs[i];
				List<String> lore = new ArrayList<>();
				lore.add("&o\"" + f.motto + "\"");
				lore.add("");
				if (f.real()) {
					lore.add("Members: &f" + FreePlay.data().members(f).size() + " &7(" + FactionManager.online(p.level().getServer(), f) + " online)");
					lore.add("Leader: &f" + FactionManager.leader(f));
					lore.add("Bank: &6" + FreePlay.data().bank(f) + " coins");
					lore.add("Land: &f" + FreePlay.claims().claimsOf(f) + " chunks");
					lore.add("Perk: &a" + f.perk);
					for (FPData.War w : FreePlay.data().wars) if (w.a == f || w.b == f) lore.add("&c⚔ At war with " + (w.a == f ? w.b : w.a).display);
				} else lore.add("No faction. No perks, no wars.");
				lore.add("");
				boolean mine = FactionManager.of(p) == f;
				lore.add(mine ? "&a✔ You are here" : "&eClick to join");
				b.set(at[i], Icon.of(banner(f)).name(f.color + "&l" + f.display).lore(lore).glow(mine).build(), (pl, x, s) -> {
					FactionManager.join(pl, f);
					factions(pl);
				});
			}
			b.set(22, Icon.of(Items.IRON_SWORD).name("&cWars").lore(warLore()).build());
			b.back(27, Menus::main);
			b.close(35);
			b.border();
		});
	}

	private static List<String> warLore() {
		List<String> out = new ArrayList<>();
		if (FreePlay.data().wars.isEmpty()) out.add("Peace... for now.");
		for (FPData.War w : FreePlay.data().wars)
			out.add(w.a.color + w.a.tag + " &f" + w.scoreA + " &7- &f" + w.scoreB + " " + w.b.color + w.b.tag + " &7(" + Txt.time(Math.max(0, (w.endsAt - System.currentTimeMillis()) / 1000)) + " left)");
		out.add("");
		out.add("Captains start wars with /war <faction>.");
		return out;
	}

	// ---------- bank ----------
	public static void bank(ServerPlayer p) {
		Faction f = FactionManager.of(p);
		Menu.open(p, "&6&lBank &8· &6" + Economy.coins(p) + " coins", 4, b -> {
			b.set(4, Icon.of(Items.GOLD_BLOCK).name("&6Your balance: " + Economy.coins(p) + " coins").build());
			b.set(10, Icon.of(ModItems.COIN).count(10).name("&eTake out 10 coins").lore("As Coin items you can trade.").build(), (pl, x, s) -> { Economy.withdraw(pl, 10); bank(pl); });
			b.set(11, Icon.of(ModItems.COIN).count(64).name("&eTake out 64 coins").build(), (pl, x, s) -> { Economy.withdraw(pl, 64); bank(pl); });
			b.set(12, Icon.of(ModItems.COIN_BAG).name("&ePut all coin items back").build(), (pl, x, s) -> { Economy.depositAll(pl); bank(pl); });
			if (f.real()) {
				b.set(14, Icon.of(banner(f)).name(f.color + f.display + " bank: &6" + FreePlay.data().bank(f)).lore("Wars, bribes, arrests and shops", "fill the faction bank.").build());
				b.set(15, Icon.of(Items.HOPPER).name("&aGive 50 to the faction bank").lore("Gives you faction points too.").build(), (pl, x, s) -> { Economy.bankDeposit(pl, 50); bank(pl); });
				b.set(16, Icon.of(Items.CHEST).name("&cTake 100 from the faction bank").lore("Captains and higher only.").build(), (pl, x, s) -> { Economy.bankWithdraw(pl, 100); bank(pl); });
			}
			b.back(27, Menus::main);
			b.close(35);
			b.border();
		});
	}

	// ---------- bounty board ----------
	public static void bounties(ServerPlayer p) {
		Menu.open(p, "&c&lBounty Board", 6, b -> {
			int[] slots = b.inner();
			int i = 0;
			List<Map.Entry<UUID, FPData.PlayerRec>> list = new ArrayList<>(FreePlay.data().players.entrySet());
			list.removeIf(e -> e.getValue().wanted == 0 && e.getValue().bounty == 0);
			list.sort((x, y) -> (y.getValue().wanted * 100 + y.getValue().bounty) - (x.getValue().wanted * 100 + x.getValue().bounty));
			for (Map.Entry<UUID, FPData.PlayerRec> e : list) {
				if (i >= slots.length) break;
				FPData.PlayerRec r = e.getValue();
				ServerPlayer online = p.level().getServer().getPlayerList().getPlayer(e.getKey());
				b.set(slots[i++], Icon.of(r.wanted >= 3 ? Items.SKELETON_SKULL : Items.PAPER).name("&f" + r.name)
					.lore("Wanted: " + Txt.stars(r.wanted), "Bounty: &6" + r.bounty + " coins", "Faction: " + r.faction.color + r.faction.display, online != null ? "&aOnline" : "&8Offline",
						"", "&7Knock them out to claim the bounty.", r.wanted > 0 ? "&9LAW officers arrest them instead." : "").build());
			}
			if (i == 0) b.set(22, Icon.of(Items.WHITE_DYE).name("&aNobody is wanted right now.").build());
			b.set(49, Icon.of(Items.GOLD_INGOT).name("&6Put a bounty on someone").lore("/bounty <player> <coins>").build());
			b.back(45, Menus::main);
			b.close(53);
			b.border();
		});
	}

	// ---------- Mafia Fixer ----------
	public static void fixer(ServerPlayer p) {
		FPData.PlayerRec r = FactionManager.rec(p);
		int each = r.faction == Faction.MAFIA ? WantedManager.BRIBE_PER_STAR * 2 / 3 : WantedManager.BRIBE_PER_STAR;
		Menu.open(p, "&4&lThe Fixer", 3, b -> {
			b.set(4, Icon.of(Items.PAPER).name("&fYou are wanted: " + Txt.stars(r.wanted)).lore("\"Everyone has a price. So does the LAW.\"").build());
			b.set(11, Icon.of(Items.GOLD_NUGGET).name("&eMake 1 star disappear").lore("&6" + each + " coins").build(), (pl, x, s) -> { FreePlay.wanted().bribe(pl, 1); fixer(pl); });
			b.set(13, Icon.of(Items.GOLD_INGOT).name("&eMake ALL stars disappear").lore("&6" + each * Math.max(1, r.wanted) + " coins").build(), (pl, x, s) -> { FreePlay.wanted().bribe(pl, 5); fixer(pl); });
			b.set(15, Icon.of(Items.ENDER_EYE).name("&4Black Market").lore("Smoke bombs, daggers and more.").build(), (pl, x, s) -> Shops.open(pl, Shops.Shop.BLACK_MARKET, Menus::fixer));
			b.close(26);
			b.border();
		});
	}

	// ---------- Jail Warden ----------
	public static void warden(ServerPlayer p) {
		var w = FreePlay.wanted();
		Menu.open(p, "&9&lJail Warden", 3, b -> {
			if (w.jailed(p)) {
				long left = w.jailLeftSeconds(p);
				b.set(11, Icon.of(Items.CLOCK).name("&fTime left: " + Txt.time(left)).lore(FactionManager.rec(p).jailReason).build());
				b.set(15, Icon.of(Items.GOLD_INGOT).name("&aPay bail").lore("&6" + left * WantedManager.BAIL_PER_SECOND + " coins").build(), (pl, x, s) -> { w.bail(pl); pl.closeContainer(); });
			} else {
				b.set(13, Icon.of(Items.IRON_BARS).name("&7You are not a prisoner.").lore("\"Keep it that way.\"").build());
			}
			b.close(26);
			b.border();
		});
	}

	// ---------- warps ----------
	public static void warps(ServerPlayer p) {
		Menu.open(p, "&d&lWarps", 3, b -> {
			int slot = 10;
			for (String n : FreePlay.spots().names()) {
				if (slot > 16) break;
				if (n.equals("jail") || n.endsWith("_area")) continue;
				FPData.Spot s = FreePlay.spots().get(n);
				b.set(slot++, Icon.of(warpIcon(n)).name("&e" + FreePlay.spots().niceName(n)).lore(s.x + " " + s.y + " " + s.z, FreePlay.spots().isSafe(n) ? "&aSafe zone" : "&cPvP allowed").build(), (pl, x, sh) -> { warp(pl, n); pl.closeContainer(); });
			}
			if (slot == 10) b.set(13, Icon.of(Items.STRUCTURE_VOID).name("&7No places yet").lore("An admin can build them with", "/freeplay build, or mark a map", "with /freeplay setspot <name>.").build());
			b.back(18, Menus::main);
			b.close(26);
			b.border();
		});
	}

	private static Item warpIcon(String n) {
		return switch (n) {
			case "town", "spawn" -> Items.BELL;
			case "law" -> Items.BLUE_BANNER;
			case "mafia" -> Items.RED_BANNER;
			case "cindercrest" -> Items.ORANGE_BANNER;
			case "arena" -> Items.NETHERITE_SWORD;
			default -> Items.MAP;
		};
	}

	public static void warp(ServerPlayer p, String name) {
		FPData.PlayerRec r = FactionManager.rec(p);
		if (FreePlay.wanted().jailed(p)) { Txt.msg(p, "&cNice try. You're in jail."); return; }
		if (r.wanted > 0 && !FreePlay.isAdmin(p)) { Txt.msg(p, "&cWanted players can't warp. Run!"); return; }
		long now = System.currentTimeMillis();
		long last = r.cooldowns.getOrDefault("warp", 0L);
		if (now - last < WARP_COOLDOWN_MS && !FreePlay.isAdmin(p)) { Txt.msg(p, "&cWarp again in " + Txt.time((WARP_COOLDOWN_MS - (now - last)) / 1000) + "."); return; }
		if (!FreePlay.spots().teleportSpot(p, name)) { Txt.msg(p, "&cThere is no place called " + name + "."); return; }
		r.cooldowns.put("warp", now);
		Txt.msg(p, "&dWhoosh! &7Welcome to " + FreePlay.spots().niceName(name) + ".");
		Txt.sound(p, net.minecraft.sounds.SoundEvents.ENDERMAN_TELEPORT, 1f);
	}
}
