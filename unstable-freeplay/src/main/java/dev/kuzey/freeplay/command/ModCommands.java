package dev.kuzey.freeplay.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.boss.BossType;
import dev.kuzey.freeplay.build.Builder;
import dev.kuzey.freeplay.build.SpotManager;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.economy.Economy;
import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.faction.Rank;
import dev.kuzey.freeplay.gui.Menus;
import dev.kuzey.freeplay.hud.Guide;
import dev.kuzey.freeplay.npc.Npcs;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** Every command the mod adds. Players: /freeplay, /faction, /fc, /coins, /pay, /bounty, /bribe, /bail, /quests, /claim, /war... */
public final class ModCommands {
	private ModCommands() {}

	private static final SuggestionProvider<CommandSourceStack> FACTIONS = (c, b) -> SharedSuggestionProvider.suggest(new String[]{"law", "mafia", "cindercrest", "free"}, b);
	private static final SuggestionProvider<CommandSourceStack> REAL_FACTIONS = (c, b) -> SharedSuggestionProvider.suggest(new String[]{"law", "mafia", "cindercrest"}, b);
	private static final SuggestionProvider<CommandSourceStack> SPOTS = (c, b) -> SharedSuggestionProvider.suggest(FreePlay.spots().names(), b);
	private static final SuggestionProvider<CommandSourceStack> SPOT_NAMES = (c, b) -> SharedSuggestionProvider.suggest(SpotManager.KNOWN, b);
	private static final SuggestionProvider<CommandSourceStack> BUILDS = (c, b) -> {
		List<String> l = new ArrayList<>(Builder.ALL.keySet());
		l.add("all");
		return SharedSuggestionProvider.suggest(l, b);
	};
	private static final SuggestionProvider<CommandSourceStack> BOSSES = (c, b) -> {
		List<String> l = new ArrayList<>();
		for (BossType t : BossType.values()) l.add(t.id());
		return SharedSuggestionProvider.suggest(l, b);
	};
	private static final SuggestionProvider<CommandSourceStack> KITS = (c, b) -> SharedSuggestionProvider.suggest(FreePlay.kits().ids(), b);
	private static final SuggestionProvider<CommandSourceStack> MODES = (c, b) -> SharedSuggestionProvider.suggest(new String[]{"stab", "nuke", "chain"}, b);
	private static final SuggestionProvider<CommandSourceStack> ROLES = (c, b) -> {
		List<String> l = new ArrayList<>();
		for (Npcs.Role r : Npcs.Role.values()) l.add(r.name().toLowerCase(Locale.ROOT));
		return SharedSuggestionProvider.suggest(l, b);
	};

	private static final SuggestionProvider<CommandSourceStack> HOMES = (c, b) -> {
		ServerPlayer p = c.getSource().getPlayer();
		return SharedSuggestionProvider.suggest(p == null ? List.<String>of() : FactionManager.rec(p).homes.keySet(), b);
	};

	interface PlayerRun { void run(ServerPlayer p) throws CommandSyntaxException; }

	/** Runs a player-only command and turns mistakes into a friendly message. */
	private static int as(CommandContext<CommandSourceStack> c, PlayerRun r) throws CommandSyntaxException {
		ServerPlayer p = c.getSource().getPlayerOrException();
		r.run(p);
		return 1;
	}

	private static Faction faction(CommandContext<CommandSourceStack> c, String arg) {
		Faction f = Faction.parse(StringArgumentType.getString(c, arg));
		if (f == null) c.getSource().sendFailure(Txt.lit("&cNo faction called that. Try law, mafia, cindercrest or free."));
		return f;
	}

	private static void reply(CommandContext<CommandSourceStack> c, String s) { c.getSource().sendSuccess(() -> Txt.lit(Txt.PREFIX + s), false); }

	public static void register(CommandDispatcher<CommandSourceStack> d) {
		// ================= 1.1: jobs, daily reward, homes, leaderboards =================
		d.register(literal("jobs").executes(c -> as(c, dev.kuzey.freeplay.life.Jobs::menu)));
		d.register(literal("daily").executes(c -> as(c, dev.kuzey.freeplay.life.Daily::claim)));
		d.register(literal("top").executes(c -> as(c, dev.kuzey.freeplay.life.Boards::open)));
		d.register(literal("homes").executes(c -> as(c, dev.kuzey.freeplay.life.Homes::menu)));
		d.register(literal("sethome").executes(c -> as(c, p -> dev.kuzey.freeplay.life.Homes.set(p, "home")))
			.then(argument("name", StringArgumentType.word()).executes(c -> as(c, p -> dev.kuzey.freeplay.life.Homes.set(p, StringArgumentType.getString(c, "name"))))));
		d.register(literal("home").executes(c -> as(c, p -> dev.kuzey.freeplay.life.Homes.go(p, null)))
			.then(argument("name", StringArgumentType.word()).suggests(HOMES).executes(c -> as(c, p -> dev.kuzey.freeplay.life.Homes.go(p, StringArgumentType.getString(c, "name"))))));
		d.register(literal("delhome").then(argument("name", StringArgumentType.word()).suggests(HOMES).executes(c -> as(c, p -> dev.kuzey.freeplay.life.Homes.delete(p, StringArgumentType.getString(c, "name"))))));

		// ================= /freeplay =================
		d.register(literal("freeplay")
			.executes(c -> as(c, Menus::main))
			.then(literal("menu").executes(c -> as(c, Menus::main)))
			.then(literal("help").executes(c -> { help(c); return 1; }))
			.then(literal("guide").executes(c -> as(c, Guide::give)))
			.then(literal("hud").executes(c -> as(c, p -> {
				var r = FactionManager.rec(p);
				if (r.cooldowns.remove("hud_off") == null) { r.cooldowns.put("hud_off", 1L); Txt.msg(p, "&7HUD line off."); }
				else Txt.msg(p, "&aHUD line on.");
			})))
			.then(literal("spots").executes(c -> {
				List<String> l = FreePlay.spots().describe();
				if (l.isEmpty()) reply(c, "&7No spots yet. Admins: &e/freeplay build all &7or &e/freeplay setspot <name>");
				for (String s : l) reply(c, s);
				return l.size();
			}))
			.then(literal("warp").executes(c -> as(c, Menus::warps))
				.then(argument("spot", StringArgumentType.word()).suggests(SPOTS).executes(c -> as(c, p -> Menus.warp(p, StringArgumentType.getString(c, "spot"))))))
			.then(literal("top").executes(c -> as(c, dev.kuzey.freeplay.life.Boards::open)))
			// ---------- admin ----------
			.then(literal("event").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(literal("supply").executes(c -> { var at = dev.kuzey.freeplay.life.Events.supplyDrop(c.getSource().getServer()); reply(c, at == null ? "&cCouldn't find a spot for the drop. Try again." : "&aSupply drop at " + at.toShortString()); return 1; }))
				.then(literal("goldrush").executes(c -> { dev.kuzey.freeplay.life.Events.startGoldRush(c.getSource().getServer()); return 1; }))
				.then(literal("on").executes(c -> { FreePlay.data().events = true; FreePlay.data().markDirty(); reply(c, "&aServer events on."); return 1; }))
				.then(literal("off").executes(c -> { FreePlay.data().events = false; FreePlay.data().markDirty(); reply(c, "&cServer events off."); return 1; })))
			.then(literal("build").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(argument("what", StringArgumentType.word()).suggests(BUILDS)
					.executes(c -> { build(c, false); return 1; })
					.then(literal("here").executes(c -> { build(c, true); return 1; }))))
			.then(literal("setspot").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(argument("name", StringArgumentType.word()).suggests(SPOT_NAMES)
					.executes(c -> as(c, p -> FreePlay.spots().setHere(p, StringArgumentType.getString(c, "name"), defaultRadius(StringArgumentType.getString(c, "name")))))
					.then(argument("radius", IntegerArgumentType.integer(3, 200))
						.executes(c -> as(c, p -> FreePlay.spots().setHere(p, StringArgumentType.getString(c, "name"), IntegerArgumentType.getInteger(c, "radius")))))))
			.then(literal("delspot").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(argument("name", StringArgumentType.word()).suggests(SPOTS).executes(c -> {
					boolean ok = FreePlay.spots().remove(StringArgumentType.getString(c, "name"));
					reply(c, ok ? "&aSpot removed." : "&cNo spot with that name.");
					return ok ? 1 : 0;
				})))
			.then(literal("npc").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(literal("clear").executes(c -> { int n = Npcs.removeAll(c.getSource().getLevel()); reply(c, "&aRemoved " + n + " NPCs."); return n; }))
				.then(argument("role", StringArgumentType.word()).suggests(ROLES).executes(c -> as(c, p -> {
					Npcs.Role r = Npcs.Role.parse(StringArgumentType.getString(c, "role"));
					if (r == null) { Txt.msg(p, "&cNo NPC role like that."); return; }
					Npcs.spawn(p.level(), p.blockPosition(), r, p.getYRot() + 180);
					Txt.msg(p, "&aPlaced " + r.display + "&a here, facing you.");
				}))))
			.then(literal("boss").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(literal("killall").executes(c -> { int n = FreePlay.bosses().killAll(c.getSource().getServer()); reply(c, "&aRemoved " + n + " bosses."); return n; }))
				.then(argument("type", StringArgumentType.word()).suggests(BOSSES).executes(c -> as(c, p -> {
					BossType t = BossType.parse(StringArgumentType.getString(c, "type"));
					if (t == null) { Txt.msg(p, "&cNo boss like that."); return; }
					FreePlay.bosses().countdown(p.level(), p.blockPosition().relative(p.getDirection(), 8), t, p.getGameProfile().name());
				}))))
			.then(literal("worldboss").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(c -> { FreePlay.bosses().forceWorldEventSoon(); reply(c, "&5The Unstable will try to wake up in 5 seconds."); return 1; })
				.then(argument("on", BoolArgumentType.bool()).executes(c -> {
					FreePlay.data().worldBossEvents = BoolArgumentType.getBool(c, "on");
					FreePlay.data().markDirty();
					reply(c, "&7World boss events: " + (FreePlay.data().worldBossEvents ? "&aon" : "&coff"));
					return 1;
				})))
			.then(literal("coins").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(argument("player", EntityArgument.player())
					.then(literal("give").then(argument("n", IntegerArgumentType.integer()).executes(c -> {
						ServerPlayer t = EntityArgument.getPlayer(c, "player");
						Economy.give(t, IntegerArgumentType.getInteger(c, "n"), "from an admin");
						reply(c, "&a" + t.getGameProfile().name() + " now has " + Economy.coins(t) + " coins.");
						return 1;
					})))
					.then(literal("set").then(argument("n", IntegerArgumentType.integer(0)).executes(c -> {
						ServerPlayer t = EntityArgument.getPlayer(c, "player");
						FactionManager.rec(t).coins = IntegerArgumentType.getInteger(c, "n");
						FreePlay.data().markDirty();
						reply(c, "&a" + t.getGameProfile().name() + " now has " + Economy.coins(t) + " coins.");
						return 1;
					})))))
			.then(literal("points").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(argument("player", EntityArgument.player()).then(argument("n", IntegerArgumentType.integer()).executes(c -> {
					ServerPlayer t = EntityArgument.getPlayer(c, "player");
					FactionManager.addPoints(t, IntegerArgumentType.getInteger(c, "n"), "from an admin");
					reply(c, "&a" + t.getGameProfile().name() + " has " + FactionManager.rec(t).points + " points.");
					return 1;
				}))))
			.then(literal("wanted").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(argument("player", EntityArgument.player()).then(argument("stars", IntegerArgumentType.integer(0, 5)).executes(c -> {
					ServerPlayer t = EntityArgument.getPlayer(c, "player");
					var r = FactionManager.rec(t);
					r.wanted = IntegerArgumentType.getInteger(c, "stars");
					r.wantedDecayAt = System.currentTimeMillis() + dev.kuzey.freeplay.law.WantedManager.STAR_DECAY_MS;
					FreePlay.data().markDirty();
					reply(c, "&a" + t.getGameProfile().name() + " is now wanted " + Txt.stars(r.wanted));
					return 1;
				}))))
			.then(literal("jail").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(argument("player", EntityArgument.player()).then(argument("seconds", IntegerArgumentType.integer(5, 3600)).executes(c -> {
					ServerPlayer t = EntityArgument.getPlayer(c, "player");
					FreePlay.wanted().jail(t, IntegerArgumentType.getInteger(c, "seconds"), "sent by an admin");
					reply(c, "&a" + t.getGameProfile().name() + " is in jail.");
					return 1;
				}))))
			.then(literal("release").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(argument("player", EntityArgument.player()).executes(c -> {
					ServerPlayer t = EntityArgument.getPlayer(c, "player");
					FreePlay.wanted().release(t, "an admin let you out");
					reply(c, "&a" + t.getGameProfile().name() + " is free.");
					return 1;
				})))
			.then(literal("setfaction").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(argument("player", EntityArgument.player()).then(argument("faction", StringArgumentType.word()).suggests(FACTIONS).executes(c -> {
					ServerPlayer t = EntityArgument.getPlayer(c, "player");
					Faction f = faction(c, "faction");
					if (f == null) return 0;
					var r = FactionManager.rec(t);
					r.faction = f; r.points = 0; r.lastFactionChange = 0;
					FactionManager.updateTeam(t);
					FreePlay.data().markDirty();
					reply(c, "&a" + t.getGameProfile().name() + " is now in " + f.color + f.display);
					return 1;
				}))))
			.then(literal("autobuild").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(argument("on", BoolArgumentType.bool()).executes(c -> {
					FreePlay.data().autoBuild = BoolArgumentType.getBool(c, "on");
					FreePlay.data().markDirty();
					reply(c, "&7Auto-build in new worlds: " + (FreePlay.data().autoBuild ? "&aon" : "&coff"));
					return 1;
				})))
			.then(literal("crimes").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(argument("on", BoolArgumentType.bool()).executes(c -> {
					FreePlay.data().pvpCrimes = BoolArgumentType.getBool(c, "on");
					FreePlay.data().markDirty();
					reply(c, "&7Wanted stars for PvP: " + (FreePlay.data().pvpCrimes ? "&aon" : "&coff"));
					return 1;
				})))
			.then(literal("kit").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(literal("reload").executes(c -> { FreePlay.kits().load(c.getSource().getServer()); reply(c, "&aLoaded " + FreePlay.kits().all().size() + " kits."); return 1; }))
				.then(literal("folder").executes(c -> { reply(c, "&7Put your own kit files in: &f" + dev.kuzey.freeplay.kit.KitManager.configDir() + " &7or the server's &fvexbot_kits &7folder, then /freeplay kit reload"); return 1; }))
				.then(literal("installvexbot").executes(c -> { int n = FreePlay.kits().installForVexBot(c.getSource().getServer()); reply(c, "&aCopied " + n + " kits into vexbot_kits (existing files were kept)."); return n; }))
				.then(literal("give").then(argument("player", EntityArgument.player()).then(argument("kit", StringArgumentType.word()).suggests(KITS)
					.executes(c -> giveKit(c, false))
					.then(literal("replace").executes(c -> giveKit(c, true)))))))
			.then(literal("bots").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(c -> { botStatus(c); return 1; })
				.then(literal("guards").executes(c -> { int n = FreePlay.bots().spawnGuards(c.getSource().getServer(), 2); reply(c, "&aSpawned " + n + " guards at the faction bases."); return n; })
					.then(argument("each", IntegerArgumentType.integer(1, 6)).executes(c -> { int n = FreePlay.bots().spawnGuards(c.getSource().getServer(), IntegerArgumentType.getInteger(c, "each")); reply(c, "&aSpawned " + n + " guards."); return n; })))
				.then(literal("clear").executes(c -> { int n = FreePlay.bots().removeAll(c.getSource().getServer()); reply(c, "&aRemoved " + n + " fighters."); return n; }))
				.then(literal("hunters").then(argument("on", BoolArgumentType.bool()).executes(c -> {
					FreePlay.data().botHunters = BoolArgumentType.getBool(c, "on");
					FreePlay.data().markDirty();
					reply(c, "&7LAW bounty hunters: " + (FreePlay.data().botHunters ? "&aon" : "&coff"));
					return 1;
				})))
				.then(literal("fighter").then(argument("kit", StringArgumentType.word()).suggests(KITS).executes(c -> as(c, p -> {
					var k = FreePlay.kits().get(StringArgumentType.getString(c, "kit"));
					if (k == null) { Txt.msg(p, "&cNo kit like that."); return; }
					var f = FreePlay.bots().spawn(p.level(), p.position().add(p.getLookAngle().multiply(5, 0, 5)), p.getYRot() + 180, dev.kuzey.freeplay.compat.BotDirector.Role.GUARD, k, null, "Fighter", null);
					Txt.msg(p, f == null ? "&cCouldn't spawn it." : "&aSpawned &f" + f.name + " &awearing " + k.name + ".");
				})))))
			.then(literal("orbital").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(argument("mode", StringArgumentType.word()).suggests(MODES).executes(c -> as(c, p -> {
					var mode = switch (StringArgumentType.getString(c, "mode").toLowerCase(Locale.ROOT)) {
						case "nuke" -> dev.kuzey.freeplay.item.OrbitalCannonItem.Mode.NUKE;
						case "chain" -> dev.kuzey.freeplay.item.OrbitalCannonItem.Mode.CHAIN;
						default -> dev.kuzey.freeplay.item.OrbitalCannonItem.Mode.STAB;
					};
					var hit = p.pick(dev.kuzey.freeplay.item.OrbitalCannonItem.RANGE, 0f, false);
					if (!(hit instanceof net.minecraft.world.phys.BlockHitResult bh) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) { Txt.msg(p, "&7Look at a block."); return; }
					dev.kuzey.freeplay.item.OrbitalCannonItem.strike(p.level(), p, net.minecraft.world.phys.Vec3.atBottomCenterOf(bh.getBlockPos().above()), mode, p.getLookAngle());
				}))))
			.then(literal("save").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(c -> { FreePlay.data().save(true); reply(c, "&aSaved."); return 1; }))
		);

		// ================= /faction =================
		d.register(literal("faction")
			.executes(c -> as(c, Menus::factions))
			.then(literal("join").then(argument("faction", StringArgumentType.word()).suggests(FACTIONS).executes(c -> as(c, p -> {
				Faction f = Faction.parse(StringArgumentType.getString(c, "faction"));
				if (f == null) { Txt.msg(p, "&cTry law, mafia, cindercrest or free."); return; }
				FactionManager.join(p, f);
			}))))
			.then(literal("leave").executes(c -> as(c, p -> FactionManager.join(p, Faction.FREE))))
			.then(literal("chat").executes(c -> as(c, ModCommands::toggleChat)))
			.then(literal("list").executes(c -> { list(c); return 1; }))
			.then(literal("info").executes(c -> as(c, p -> info(c, FactionManager.of(p))))
				.then(argument("faction", StringArgumentType.word()).suggests(REAL_FACTIONS).executes(c -> { Faction f = faction(c, "faction"); if (f != null) info(c, f); return 1; })))
			.then(literal("top").executes(c -> { top(c); return 1; }))
			.then(literal("deposit").then(argument("n", IntegerArgumentType.integer(1)).executes(c -> as(c, p -> Economy.bankDeposit(p, IntegerArgumentType.getInteger(c, "n"))))))
			.then(literal("withdraw").then(argument("n", IntegerArgumentType.integer(1)).executes(c -> as(c, p -> Economy.bankWithdraw(p, IntegerArgumentType.getInteger(c, "n"))))))
		);
		d.register(literal("f").redirect(d.getRoot().getChild("faction")));

		// ================= faction chat =================
		d.register(literal("fc")
			.executes(c -> as(c, ModCommands::toggleChat))
			.then(argument("message", StringArgumentType.greedyString()).executes(c -> as(c, p -> {
				if (!FactionManager.of(p).real()) { Txt.msg(p, "&cYou're not in a faction."); return; }
				FactionManager.factionSay(p, StringArgumentType.getString(c, "message"));
			}))));

		// ================= money =================
		d.register(literal("coins")
			.executes(c -> as(c, p -> Txt.msg(p, "&6You have " + Economy.coins(p) + " coins.")))
			.then(argument("player", EntityArgument.player()).executes(c -> {
				ServerPlayer t = EntityArgument.getPlayer(c, "player");
				reply(c, "&f" + t.getGameProfile().name() + " &6has " + Economy.coins(t) + " coins.");
				return 1;
			})));
		d.register(literal("pay").then(argument("player", EntityArgument.player()).then(argument("n", IntegerArgumentType.integer(1)).executes(c -> as(c, p ->
			Economy.pay(p, EntityArgument.getPlayer(c, "player"), IntegerArgumentType.getInteger(c, "n")))))));
		d.register(literal("bank").executes(c -> as(c, Menus::bank)));

		// ================= law and crime =================
		d.register(literal("bounty")
			.executes(c -> as(c, Menus::bounties))
			.then(argument("player", EntityArgument.player()).then(argument("n", IntegerArgumentType.integer(10)).executes(c -> as(c, p ->
				FreePlay.wanted().bounty(p, EntityArgument.getPlayer(c, "player"), IntegerArgumentType.getInteger(c, "n")))))));
		d.register(literal("bounties").executes(c -> as(c, Menus::bounties)));
		d.register(literal("bribe")
			.executes(c -> as(c, p -> bribeHere(p, 5)))
			.then(argument("stars", IntegerArgumentType.integer(1, 5)).executes(c -> as(c, p -> bribeHere(p, IntegerArgumentType.getInteger(c, "stars"))))));
		d.register(literal("bail").executes(c -> as(c, p -> FreePlay.wanted().bail(p))));
		d.register(literal("wanted").executes(c -> as(c, p -> {
			var r = FactionManager.rec(p);
			Txt.msg(p, "&7Wanted: " + Txt.stars(r.wanted) + (r.wanted > 0 ? " &7(next star fades in " + Txt.time(Math.max(0, (r.wantedDecayAt - System.currentTimeMillis()) / 1000)) + ")" : ""));
			if (FreePlay.wanted().jailed(p)) Txt.msg(p, "&cJail: " + Txt.time(FreePlay.wanted().jailLeftSeconds(p)) + " left.");
		})));

		// ================= kits and duels =================
		d.register(literal("kits").executes(c -> as(c, p -> FreePlay.kits().openCategories(p))));
		d.register(literal("kit")
			.executes(c -> as(c, p -> FreePlay.kits().openCategories(p)))
			.then(argument("kit", StringArgumentType.word()).suggests(KITS).executes(c -> as(c, p -> {
				var k = FreePlay.kits().get(StringArgumentType.getString(c, "kit"));
				if (k == null) { Txt.msg(p, "&cNo kit called that. Try /kits"); return; }
				FreePlay.kits().openPreview(p, k, x -> FreePlay.kits().openCategories(x));
			}))));
		d.register(literal("duel")
			.executes(c -> as(c, p -> FreePlay.bots().startDuel(p, FreePlay.kits().random(null, new Random()))))
			.then(argument("kit", StringArgumentType.word()).suggests(KITS).executes(c -> as(c, p -> FreePlay.bots().startDuel(p, FreePlay.kits().get(StringArgumentType.getString(c, "kit")))))));

		// ================= quests =================
		d.register(literal("quests").executes(c -> as(c, p -> FreePlay.quests().openMenu(p))));
		d.register(literal("guide").executes(c -> as(c, Guide::give)));

		// ================= land and war =================
		d.register(literal("claim").executes(c -> as(c, p -> FreePlay.claims().claim(p))));
		d.register(literal("unclaim").executes(c -> as(c, p -> FreePlay.claims().unclaim(p))));
		d.register(literal("land").executes(c -> as(c, p -> {
			Faction owner = FreePlay.claims().ownerAt(p.level(), p.blockPosition());
			String spot = FreePlay.spots().spotAt(p.level(), p.blockPosition());
			Txt.msg(p, "&7This chunk: " + (owner == null ? "&fwild" : owner.color + owner.display) + (spot != null ? " &7· " + FreePlay.spots().niceName(spot) : ""));
			FreePlay.claims().outline(p.level(), new net.minecraft.world.level.ChunkPos(p.blockPosition()), p.getBlockY());
		})));
		d.register(literal("war").then(argument("faction", StringArgumentType.word()).suggests(REAL_FACTIONS).executes(c -> as(c, p -> {
			Faction f = Faction.parse(StringArgumentType.getString(c, "faction"));
			if (f == null || !f.real()) { Txt.msg(p, "&cTry law, mafia or cindercrest."); return; }
			FreePlay.claims().declareWar(p, f);
		}))));
		d.register(literal("peace").then(argument("faction", StringArgumentType.word()).suggests(REAL_FACTIONS).executes(c -> as(c, p -> {
			Faction f = Faction.parse(StringArgumentType.getString(c, "faction"));
			if (f == null || !f.real()) { Txt.msg(p, "&cTry law, mafia or cindercrest."); return; }
			FreePlay.claims().peace(p, f);
		}))));
	}

	// ---------------- helpers ----------------
	private static int defaultRadius(String name) {
		return switch (name) {
			case "jail" -> 5;
			case "arena" -> 19;
			case "mafia" -> 18;
			default -> 22;
		};
	}

	private static void build(CommandContext<CommandSourceStack> c, boolean here) throws CommandSyntaxException {
		String what = StringArgumentType.getString(c, "what");
		var server = c.getSource().getServer();
		var b = FreePlay.builder();
		if (what.equals("all")) {
			if (here) { reply(c, "&c'all' always goes around world spawn. Build one at a time to use 'here'."); return; }
			b.buildAll(server);
			return;
		}
		ServerPlayer p = here ? c.getSource().getPlayerOrException() : null;
		var at = p == null ? null : p.blockPosition();
		if (!b.build(server, what, at)) reply(c, "&cNothing called " + what + ". Try: " + String.join(", ", Builder.ALL.keySet()) + ", all");
	}

	private static int giveKit(CommandContext<CommandSourceStack> c, boolean replace) throws CommandSyntaxException {
		ServerPlayer t = EntityArgument.getPlayer(c, "player");
		var k = FreePlay.kits().get(StringArgumentType.getString(c, "kit"));
		if (k == null) { reply(c, "&cNo kit like that."); return 0; }
		FreePlay.kits().give(t, k, replace);
		reply(c, "&aGave " + k.name + " to " + t.getGameProfile().name() + (replace ? " (inventory replaced)" : "") + ".");
		return 1;
	}

	private static void botStatus(CommandContext<CommandSourceStack> c) {
		reply(c, "&7VexBot: " + (dev.kuzey.freeplay.compat.VexBridge.present() ? "&aon &7(" + dev.kuzey.freeplay.compat.VexBridge.version() + ")" : "&cnot installed &7- kit mobs are used instead"));
		reply(c, "&7Kits loaded: &f" + FreePlay.kits().all().size() + " &7· LAW hunters: " + (FreePlay.data().botHunters ? "&aon" : "&coff"));
		var fs = FreePlay.bots().fighters();
		reply(c, "&7Fighters out now: &f" + fs.size());
		for (var f : fs) reply(c, " &8- &f" + f.name + " &7" + f.role.name().toLowerCase(Locale.ROOT) + " · " + f.kit.name);
	}

	private static void toggleChat(ServerPlayer p) {
		var r = FactionManager.rec(p);
		if (!r.faction.real()) { Txt.msg(p, "&cYou're not in a faction."); return; }
		r.factionChat = !r.factionChat;
		Txt.msg(p, r.factionChat ? r.faction.color + "Faction chat ON. &7Your messages only go to your faction." : "&7Faction chat off. Tip: start a message with ! to send just one.");
	}

	/** /bribe works only near the Fixer (or anywhere if the map has no Mafia spot). */
	private static void bribeHere(ServerPlayer p, int stars) {
		FPData.Spot m = FreePlay.spots().get("mafia");
		if (m != null && !"mafia".equals(FreePlay.spots().spotAt(p.level(), p.blockPosition())) && !p.isCreative()) {
			Txt.msg(p, "&7The Fixer only deals in person. Find him at the &4Mafia Hideout&7.");
			return;
		}
		FreePlay.wanted().bribe(p, stars);
	}

	private static void help(CommandContext<CommandSourceStack> c) {
		String[] lines = {
			"&6&lUnstable SMP: Free Play &7- commands",
			"&e/freeplay &7- the main menu  &e/freeplay warp <place>",
			"&e/faction join <law|mafia|cindercrest> &7· &e/faction leave &7· &e/faction info",
			"&e/fc [message] &7- faction chat (or start a message with !)",
			"&e/coins &7· &e/pay <player> <n> &7· &e/bank",
			"&e/bounty <player> <n> &7· &e/bribe &7· &e/bail &7· &e/wanted",
			"&e/quests &7· &e/guide &7· &e/kits &7· &e/duel [kit]",
			"&e/claim &7· &e/unclaim &7· &e/land &7· &e/war <faction> &7· &e/peace <faction>",
		};
		for (String l : lines) c.getSource().sendSuccess(() -> Txt.lit(l), false);
		if (Commands.LEVEL_GAMEMASTERS.check(c.getSource().permissions())) {
			c.getSource().sendSuccess(() -> Txt.lit("&c&lAdmin: &e/freeplay build|setspot|delspot|npc|boss|worldboss|kit|bots|orbital|coins|points|wanted|jail|release|setfaction|autobuild|crimes|save"), false);
		}
	}

	private static void list(CommandContext<CommandSourceStack> c) {
		for (Faction f : Faction.values()) {
			if (!f.real()) continue;
			reply(c, f.color + "&l" + f.display + " &7- " + FreePlay.data().members(f).size() + " members, "
				+ FactionManager.online(c.getSource().getServer(), f) + " online, " + FreePlay.claims().claimsOf(f) + " chunks, bank &6" + FreePlay.data().bank(f));
		}
	}

	private static void info(CommandContext<CommandSourceStack> c, Faction f) {
		if (!f.real()) { reply(c, "&7You're not in a faction. &e/faction join <name>"); return; }
		reply(c, f.color + "&l" + f.display + " &7\"" + f.motto + "\"");
		reply(c, "&7Leader: &f" + FactionManager.leader(f) + " &7· Bank: &6" + FreePlay.data().bank(f) + " &7· Land: &f" + FreePlay.claims().claimsOf(f));
		reply(c, "&7Perk in your land: &a" + f.perk);
		List<Map.Entry<UUID, FPData.PlayerRec>> m = FreePlay.data().members(f);
		m.sort((a, b) -> b.getValue().points - a.getValue().points);
		StringBuilder sb = new StringBuilder("&7Members: ");
		for (int i = 0; i < m.size() && i < 15; i++) {
			var r = m.get(i).getValue();
			sb.append(i > 0 ? "&7, " : "").append("&f").append(r.name).append(" &8(").append(Rank.of(r.points).display).append(")");
		}
		if (m.size() > 15) sb.append(" &7and ").append(m.size() - 15).append(" more");
		reply(c, sb.toString());
	}

	private static void top(CommandContext<CommandSourceStack> c) {
		List<FPData.PlayerRec> all = new ArrayList<>(FreePlay.data().players.values());
		all.sort((a, b) -> b.coins - a.coins);
		reply(c, "&6&lRichest players");
		for (int i = 0; i < all.size() && i < 5; i++) reply(c, "&e" + (i + 1) + ". &f" + all.get(i).name + " &6" + all.get(i).coins);
		all.sort((a, b) -> b.bossKills - a.bossKills);
		reply(c, "&5&lBoss slayers");
		for (int i = 0; i < all.size() && i < 3; i++) if (all.get(i).bossKills > 0) reply(c, "&e" + (i + 1) + ". &f" + all.get(i).name + " &5" + all.get(i).bossKills);
		all.sort((a, b) -> b.arrests - a.arrests);
		reply(c, "&9&lTop officers");
		for (int i = 0; i < all.size() && i < 3; i++) if (all.get(i).arrests > 0) reply(c, "&e" + (i + 1) + ". &f" + all.get(i).name + " &9" + all.get(i).arrests + " arrests");
	}
}
