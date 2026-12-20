package dev.kuzey.freeplay.hud;

import dev.kuzey.freeplay.economy.Economy;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

import java.util.ArrayList;
import java.util.List;

/** The guide book everyone gets on their first join (and can get again from the menu). */
public final class Guide {
	private Guide() {}

	private static final String[] PAGES = {
		"&6&lUnstable SMP\n&6&lFree Play\n\n&0A fan-made free play mode inspired by the Unstable SMP.\n\nPress &1/freeplay menu&0 any time for the main menu.\n\n&8Not made by or linked to the Unstable SMP.",
		"&1&lFactions\n\n&9The LAW&0: catch wanted players and get paid.\n\n&4The Mafia&0: bribes, the black market and sneaky powers.\n\n&6Cindercrest&0: fire, forges and the strongest blades.\n\n/faction join <name>",
		"&1&lRanks\n\n&0Recruit 0\nMember 50\nCaptain 200\nGeneral 500\nLegend 1200\n\nYou get points from quests, arrests, bosses and wars. Higher ranks can claim more land and use better shop items.",
		"&1&lLand & Wars\n\n&0/claim takes the chunk you stand in for your faction (25 coins).\n\nOnly your faction can build there... unless you're at war!\n\nCaptains: /war <faction> starts a 20 minute war. The faction with more knockouts wins the pot.",
		"&4&lWanted\n\n&0Knocking out innocent players gives you &c★★&0.\n\nThe LAW gets alerts and can arrest you: you go to &cjail&0.\n\nStars fade by 1 every 5 minutes.\n\nPay the Mafia's Fixer to lose stars: /bribe",
		"&4&lJail & Bounties\n\n&0In jail? Wait it out, or /bail (2 coins a second).\n\nPut coins on someone's head:\n/bounty <player> <coins>\nWhoever knocks them out takes it.",
		"&6&lCoins\n\n&0Sell things to the Merchant in Free Town, finish quests, beat bosses and win wars.\n\n/coins  /pay <player> <n>\n\nCoins can be taken out as items at the Banker - careful, they can be stolen!",
		"&5&lPowers\n\n&6Ember Blade&0: fire wave\n&9Law Baton&0: stun pulse\n&9Handcuffs&0: arrest\n&4Shadow Dagger&0: blink behind\n&8Smoke Bomb&0: vanish\n&bRally Horn&0: buff your faction\n&5Unstable Core&0: surge",
		"&5&lBosses\n\n&0Buy a sigil from the Arena Master and use it in the Colosseum.\n\n&6Ember Tyrant\n&9The Enforcer\n&4The Don\n&5THE UNSTABLE\n\n&0Everyone who helps gets coins.",
		"&2&lQuests\n\n&03 daily quests, one for your faction. Finish all 3 for a bonus.\n\nThe &dstory&0 has 5 chapters and ends with The Unstable.\n\n/quests",
		"&2&lPlaces\n\n&0Free Town &8(safe)\n&9LAW HQ &0+ jail\n&4Mafia Hideout &0(find the secret basement!)\n&6Cindercrest Citadel\n&5Boss Colosseum\n\n/freeplay warp <place>",
		"&b&lKits & Bots\n\n&0700 kits from the Unstable Story: /kits to look, preview and buy.\n\n/duel [kit] fights a kit fighter in the Colosseum.\n\nWith &5VexBot&0 installed, fighters, LAW hunters and hitmen are real PvP bots.",
		"&c&lOrbitals\n\n&0The Orbital Strike Cannon calls TNT from the sky.\n\nShift+right-click: Stab, Nuke or Chain.\nUses 8/32/20 TNT.\n\nCan't hit towns, bases or another faction's land unless you are at war.",
		"&e&lJobs\n\n&0/jobs: pick &8Miner&0, &6Lumberjack&0, &2Farmer&0 or &cHunter&0.\n\nGet coins for ores, logs, grown crops or monsters. 10 levels, +20% pay each.\n\nGold Rush = double pay!",
		"&d&lDaily & Homes\n\n&0/daily every day: day 7 gives 250 coins and a Coin Bag.\n\n/sethome [name]\n/home [name]\n/homes\n\nYou get 2 homes, +1 for each rank.",
		"&b&lEvents\n\n&0Every 20-30 minutes:\n\n&bSupply Drop&0: a loot chest with a light beam. Race to it!\n\n&eGold Rush&0: jobs pay double for 5 minutes.\n\n/top shows the leaderboards. Press &1U&0 for the menu.",
		"&8&lFor admins\n\n&0/freeplay build all\n/freeplay setspot <name>\n/freeplay npc <role>\n/freeplay boss <type>\n/freeplay bots guards\n/freeplay kit give\n\nUsing a downloaded recreation map? Stand in each place and use setspot."
	};

	public static ItemStack book() {
		ItemStack s = new ItemStack(Items.WRITTEN_BOOK);
		List<Filterable<Component>> pages = new ArrayList<>();
		for (String p : PAGES) pages.add(Filterable.passThrough(Component.literal(Txt.c(p))));
		s.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("Unstable SMP Guide"), "Free Play", 0, pages, true));
		return s;
	}

	public static void give(ServerPlayer p) {
		Economy.giveItem(p, book());
		FactionManager.rec(p).guideGiven = true;
		Txt.msg(p, "&eHere is your guide book. Read it!");
	}
}
