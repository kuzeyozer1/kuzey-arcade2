package dev.kuzey.freeplay.hud;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.faction.Rank;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * What players see all the time:
 *  - the tab list (press Tab): your faction, rank, coins, stars, quests and any wars;
 *  - a small action-bar line when nothing else is using the action bar.
 */
public final class Hud {
	private Hud() {}

	public static void tick(MinecraftServer server) {
		int online = server.getPlayerList().getPlayerCount();
		for (ServerPlayer p : FreePlay.bots().real(server)) {
			FPData.PlayerRec r = FactionManager.rec(p);
			tab(p, r, online);
			if (!r.cooldowns.containsKey("hud_off") && Txt.barFree(p) && !FreePlay.wanted().jailed(p)) {
				Rank rank = FactionManager.rank(r);
				String line = r.faction.color + "⚑ " + r.faction.tag + (r.faction.real() ? " " + rank.display : "")
					+ " &8| &6⛃ " + r.coins
					+ (r.wanted > 0 ? " &8| " + Txt.stars(r.wanted) : "")
					+ (r.bounty > 0 ? " &8| &6☠ " + r.bounty : "")
					+ (dev.kuzey.freeplay.life.Events.goldRush() ? " &8| &e&lGOLD RUSH x2" : "");
				p.displayClientMessage(Component.literal(Txt.c(line)), true);
			}
		}
	}

	private static void tab(ServerPlayer p, FPData.PlayerRec r, int online) {
		Rank rank = FactionManager.rank(r);
		StringBuilder head = new StringBuilder("&6&lUNSTABLE SMP &7· &fFree Play\n&7" + online + " online\n");
		StringBuilder foot = new StringBuilder();
		foot.append("\n").append(r.faction.color).append(r.faction.display);
		if (r.faction.real()) foot.append(" &7· ").append(rank.display).append(" &7(").append(r.points).append(rank.next() != null ? "/" + rank.next().points : "").append(" pts)");
		foot.append("\n&6").append(r.coins).append(" coins &7· Wanted ").append(Txt.stars(r.wanted));
		int done = 0, all = 0;
		for (FPData.Quest q : r.daily) { all++; if (q.done) done++; }
		foot.append("\n&aQuests ").append(done).append("/").append(all).append(" &7· &dStory ").append(Math.min(r.story + 1, FreePlay.quests().storyLength())).append("/").append(FreePlay.quests().storyLength());
		for (FPData.War w : FreePlay.data().wars) foot.append("\n&c⚔ ").append(w.a.color).append(w.a.tag).append(" &f").append(w.scoreA).append("&7-&f").append(w.scoreB).append(" ").append(w.b.color).append(w.b.tag);
		if (!FreePlay.bosses().active().isEmpty()) foot.append("\n&5☠ A boss is awake!");
		foot.append("\n&8/freeplay menu");
		p.connection.send(new ClientboundTabListPacket(Component.literal(Txt.c(head.toString())), Component.literal(Txt.c(foot.toString()))));
	}
}
