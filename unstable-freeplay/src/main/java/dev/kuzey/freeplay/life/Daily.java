package dev.kuzey.freeplay.life;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.economy.Economy;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.item.ModItems;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.time.LocalDate;

/**
 * A reward for logging in every day. Seven days in a row make a streak; day 7 gives the most.
 * Missing a day starts the streak again from day 1.
 */
public final class Daily {
	private Daily() {}

	/** Coins for day 1..7 of the streak. */
	public static final int[] COINS = {25, 40, 60, 80, 100, 150, 250};

	static String today() { return LocalDate.now().toString(); }

	public static boolean ready(ServerPlayer p) { return !today().equals(FactionManager.rec(p).lastDaily); }

	/** Which day of the streak the next claim will be (1..7). */
	public static int nextDay(FPData.PlayerRec r) {
		String yesterday = LocalDate.now().minusDays(1).toString();
		if (r.lastDaily.equals(yesterday)) return r.dailyStreak % 7 + 1;
		if (r.lastDaily.equals(today())) return r.dailyStreak;
		return 1;
	}

	public static void claim(ServerPlayer p) {
		FPData.PlayerRec r = FactionManager.rec(p);
		if (!ready(p)) { Txt.msg(p, "&7You already got today's reward. Come back tomorrow for day &e" + (r.dailyStreak % 7 + 1) + "&7!"); return; }
		int day = nextDay(r);
		r.dailyStreak = day;
		r.lastDaily = today();
		int coins = COINS[day - 1];
		Economy.give(p, coins, "daily reward, day " + day);
		if (day == 7) {
			// the big day: faction points and a coin bag on top
			r.points += 10;
			Economy.giveItem(p, new ItemStack(ModItems.COIN_BAG));
			Txt.title(p, "&6&lDAY 7!", "&e+" + coins + " coins, a Coin Bag and 10 points");
		} else Txt.title(p, "&6Daily Reward", "&eDay " + day + " · +" + coins + " coins");
		Txt.sound(p, SoundEvents.PLAYER_LEVELUP, 1.2f);
		FreePlay.data().markDirty();
	}
}
