package dev.kuzey.freeplay.life;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.gui.Icon;
import dev.kuzey.freeplay.gui.Menu;
import dev.kuzey.freeplay.gui.Menus;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;

/** Leaderboards: the top 10 players in each category, and how the factions compare. */
public final class Boards {
	private Boards() {}

	private static List<String> top(ToIntFunction<FPData.PlayerRec> f, String unit, String color) {
		List<FPData.PlayerRec> all = new ArrayList<>(FreePlay.data().players.values());
		all.removeIf(r -> f.applyAsInt(r) <= 0 || r.name == null || r.name.isEmpty());
		all.sort(Comparator.comparingInt(f).reversed());
		List<String> out = new ArrayList<>();
		for (int i = 0; i < all.size() && i < 10; i++) {
			String medal = i == 0 ? "&6①" : i == 1 ? "&f②" : i == 2 ? "&c③" : "&7" + (i + 1) + ".";
			out.add(medal + " &f" + all.get(i).name + " " + color + f.applyAsInt(all.get(i)) + unit);
		}
		if (out.isEmpty()) out.add("&8Nobody yet. Be the first!");
		return out;
	}

	private static int bestJob(FPData.PlayerRec r) {
		int best = 0;
		for (int xp : r.jobXp.values()) best = Math.max(best, Jobs.level(xp));
		return best;
	}

	public static void open(ServerPlayer p) {
		Menu.open(p, "&6&lLeaderboards", 4, b -> {
			card(b, 10, Items.GOLD_INGOT, "&6&lRichest", top(r -> r.coins, " coins", "&6"));
			card(b, 11, Items.IRON_SWORD, "&c&lMost knockouts", top(r -> r.kills, "", "&c"));
			card(b, 12, Items.IRON_BARS, "&9&lTop officers", top(r -> r.arrests, " arrests", "&9"));
			card(b, 13, Items.WITHER_SKELETON_SKULL, "&5&lBoss slayers", top(r -> r.bossKills, " bosses", "&5"));
			card(b, 14, Items.WRITABLE_BOOK, "&a&lQuest heroes", top(r -> r.questsDone, " quests", "&a"));
			card(b, 15, Items.IRON_PICKAXE, "&e&lBest workers", top(Boards::bestJob, " job level", "&e"));
			card(b, 16, Items.CLOCK, "&b&lLongest daily streak", top(r -> r.dailyStreak, " days", "&b"));
			List<String> fl = new ArrayList<>();
			for (Faction f : new Faction[]{Faction.LAW, Faction.MAFIA, Faction.CINDERCREST}) {
				fl.add(f.color + "&l" + f.display);
				fl.add("  &7Members &f" + FreePlay.data().members(f).size() + " &8· &7Bank &6" + FreePlay.data().bank(f) + " &8· &7Land &f" + FreePlay.claims().claimsOf(f));
			}
			card(b, 22, Items.WHITE_BANNER, "&f&lFactions", fl);
			b.back(27, Menus::main);
			b.close(35);
			b.border();
		});
	}

	private static void card(Menu.Builder b, int slot, Item icon, String title, List<String> lines) {
		b.set(slot, Icon.of(icon).name(title).lore(lines).build());
	}
}
