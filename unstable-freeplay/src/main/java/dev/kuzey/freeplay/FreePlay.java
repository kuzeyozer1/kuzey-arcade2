package dev.kuzey.freeplay;

import dev.kuzey.freeplay.boss.BossManager;
import dev.kuzey.freeplay.build.Builder;
import dev.kuzey.freeplay.build.SpotManager;
import dev.kuzey.freeplay.claim.ClaimManager;
import dev.kuzey.freeplay.command.ModCommands;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.hud.Guide;
import dev.kuzey.freeplay.hud.Hud;
import dev.kuzey.freeplay.item.ModItems;
import dev.kuzey.freeplay.law.WantedManager;
import dev.kuzey.freeplay.npc.Npcs;
import dev.kuzey.freeplay.quest.Quests;
import dev.kuzey.freeplay.util.Later;
import dev.kuzey.freeplay.util.Txt;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Unstable SMP: Free Play. A fan-made free play mode inspired by the Unstable SMP:
 * factions, land and wars, wanted stars and jail, coins and shops, powers, bosses, quests and original builds.
 * <p>
 * This class owns all the managers and connects them to the game's events.
 */
public class FreePlay implements ModInitializer {
	public static final String MOD_ID = "unstablefreeplay";
	public static final Logger LOG = LoggerFactory.getLogger("Unstable Free Play");

	private static FPData data = new FPData();
	private static final ClaimManager CLAIMS = new ClaimManager();
	private static final SpotManager SPOTS = new SpotManager();
	private static final WantedManager WANTED = new WantedManager();
	private static final Quests QUESTS = new Quests();
	private static final BossManager BOSSES = new BossManager();
	private static final Builder BUILDER = new Builder();
	private static final dev.kuzey.freeplay.kit.KitManager KITS = new dev.kuzey.freeplay.kit.KitManager();
	private static final dev.kuzey.freeplay.compat.BotDirector BOTS = new dev.kuzey.freeplay.compat.BotDirector();
	private static MinecraftServer server;

	public static FPData data() { return data; }
	public static ClaimManager claims() { return CLAIMS; }
	public static SpotManager spots() { return SPOTS; }
	public static WantedManager wanted() { return WANTED; }
	public static Quests quests() { return QUESTS; }
	public static BossManager bosses() { return BOSSES; }
	public static Builder builder() { return BUILDER; }
	public static dev.kuzey.freeplay.kit.KitManager kits() { return KITS; }
	public static dev.kuzey.freeplay.compat.BotDirector bots() { return BOTS; }

	/** VexBot bots are fake players: they shouldn't get guide books, quests or wanted stars. */
	public static boolean isBot(ServerPlayer p) { return BOTS.isBot(p); }
	public static MinecraftServer server() { return server; }

	/** Ops are admins (they can build, set spots, spawn bosses and ignore protection in creative). */
	public static boolean isAdmin(ServerPlayer p) {
		return p.level().getServer().getPlayerList().isOp(p.nameAndId());
	}

	@Override
	public void onInitialize() {
		ModItems.init();
		lifecycle();
		ticks();
		players();
		combat();
		protection();
		CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> ModCommands.register(dispatcher));
		LOG.info("Unstable SMP: Free Play is ready. Fan-made; not affiliated with the Unstable SMP.");
	}

	// ------------------------------------------------------------------ start and stop
	private void lifecycle() {
		ServerLifecycleEvents.SERVER_STARTED.register(s -> {
			server = s;
			data = FPData.load(s);
			LOG.info("Loaded {} players, {} claims, {} spots", data.players.size(), data.claims.size(), data.spots.size());
			BUILDER.firstStart(s);
			KITS.load(s);
			if (dev.kuzey.freeplay.compat.VexBridge.present()) {
				int n = data.installVexKits ? KITS.installForVexBot(s) : 0;
				LOG.info("VexBot {} found. {} kits copied into vexbot_kits.", dev.kuzey.freeplay.compat.VexBridge.version(), n);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
			BOSSES.shutdown();
			BOTS.shutdown(s);
			BUILDER.queue().clear();
			Later.clear();
			data.save(true);
		});
		ServerLifecycleEvents.AFTER_SAVE.register((s, flush, force) -> data.save(false));
	}

	// ------------------------------------------------------------------ every tick
	private void ticks() {
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (server == null) return;
			int t = s.getTickCount();
			Later.tick();
			BUILDER.queue().tick(s);
			BOSSES.tick(s);
			if (t % 10 == 0) CLAIMS.areaMessages(s);
			if (t % 20 == 0) { WANTED.tick(s); CLAIMS.tick(s); BOTS.tick(s); dev.kuzey.freeplay.life.Events.tick(s); }
			if (t % 40 == 0) { FactionManager.perks(s); Hud.tick(s); }
			if (t % 1200 == 0) data.save(false);
		});
	}

	// ------------------------------------------------------------------ joining, leaving and chat
	private void players() {
		ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> {
			ServerPlayer p = handler.getPlayer();
			if (BOTS.isBot(p)) return;
			var r = FactionManager.rec(p);
			FactionManager.updateTeam(p);
			QUESTS.daily(p);
			Later.run(60, () -> { if (!p.hasDisconnected()) QUESTS.recheckStory(p); });
			if (!r.guideGiven) {
				Guide.give(p);
				Later.run(40, () -> {
					Txt.title(p, "&6&lUNSTABLE SMP", "&fFree Play");
					Txt.msg(p, "&eWelcome! &7Open the menu with &e/freeplay&7. Pick a faction, earn coins, beat bosses.");
					Txt.msg(p, "&d📖 Chapter 1: New in Town &7- talk to the Town Guide in Free Town.");
				});
			} else if (dev.kuzey.freeplay.life.Daily.ready(p)) Txt.msg(p, "&7Welcome back! &6Your daily reward is ready: &e/daily &7(day " + dev.kuzey.freeplay.life.Daily.nextDay(r) + ")");
			else Txt.msg(p, "&7Welcome back! " + r.faction.color + r.faction.display + " &7· &6" + r.coins + " coins" + (QUESTS.hasReward(p) ? " &a· a quest reward is waiting! /quests" : ""));
			if (WANTED.jailed(p)) Later.run(5, () -> WANTED.sendToJail(p));
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, s) -> Txt.forget(handler.getPlayer()));
		ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> !FactionManager.handleChat(sender, message.signedContent()));
	}

	// ------------------------------------------------------------------ fighting, dying, bosses
	private void combat() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (Npcs.isNpc(entity)) return false;
			if (entity instanceof ServerPlayer victim && source.getEntity() instanceof ServerPlayer attacker && attacker != victim) {
				if (WANTED.jailed(victim) || WANTED.jailed(attacker)) return false;
				if (SPOTS.safeAt(victim.level(), victim.blockPosition()) && !CLAIMS.atWarBetween(FactionManager.of(attacker), FactionManager.of(victim))) {
					Txt.bar(attacker, "&aThis is a safe zone. No fighting!");
					return false;
				}
			}
			return true;
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> BOSSES.onDamaged(entity, source, taken));
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (BOSSES.isBoss(entity)) { BOSSES.onDeath(entity); return; }
			Entity killer = source.getEntity();
			if (BOTS.onDeath(entity, killer)) return;
			if (entity instanceof ServerPlayer sp && BOTS.isBot(sp)) return;
			if (killer instanceof ServerPlayer kp && BOTS.isBot(kp)) return;
			if (entity instanceof ServerPlayer victim) {
				if (killer instanceof ServerPlayer k && k != victim) {
					if (data.pvpCrimes) WANTED.onKnockout(k, victim);
					else { FactionManager.rec(k).kills++; FactionManager.rec(victim).deaths++; if (CLAIMS.atWarBetween(FactionManager.of(k), FactionManager.of(victim))) CLAIMS.warKill(k, victim); }
				} else FactionManager.rec(victim).deaths++;
				data.markDirty();
				return;
			}
			if (killer instanceof ServerPlayer k && entity instanceof LivingEntity) { QUESTS.onKill(k, entity); dev.kuzey.freeplay.life.Jobs.onKill(k, entity); }
		});
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (Npcs.isNpc(entity)) return InteractionResult.FAIL;
			return InteractionResult.PASS;
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() || !Npcs.isNpc(entity)) return InteractionResult.PASS;
			// the client sends two packets per click (interact-at and interact); only answer the plain one
			if (hit == null && player instanceof ServerPlayer sp && hand == net.minecraft.world.InteractionHand.MAIN_HAND) Npcs.interact(sp, entity);
			return InteractionResult.SUCCESS;
		});
	}

	// ------------------------------------------------------------------ land protection and mining quests
	private void protection() {
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> {
			if (!(player instanceof ServerPlayer p)) return true;
			if (WANTED.jailed(p) && !p.isCreative()) { Txt.bar(p, "&cNo digging out of jail!"); return false; }
			if (!CLAIMS.canBuild(p, level, pos)) { CLAIMS.denied(p, level, pos); return false; }
			return true;
		});
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
			if (player instanceof ServerPlayer p && !p.isCreative()) { QUESTS.onMine(p, state); dev.kuzey.freeplay.life.Jobs.onBreak(p, level, pos, state); }
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide() || !(player instanceof ServerPlayer p)) return InteractionResult.PASS;
			BlockPos pos = hit.getBlockPos();
			ItemStack held = p.getItemInHand(hand);
			// placing blocks or pouring buckets
			if (held.getItem() instanceof BlockItem || held.getItem() instanceof BucketItem) {
				BlockPos place = level.getBlockState(pos).canBeReplaced() ? pos : pos.relative(hit.getDirection());
				if (WANTED.jailed(p) && !p.isCreative()) return InteractionResult.FAIL;
				if (!CLAIMS.canBuild(p, level, place)) { CLAIMS.denied(p, level, place); return InteractionResult.FAIL; }
				if (held.getItem() instanceof BlockItem bi) dev.kuzey.freeplay.life.Jobs.placed(place, bi.getBlock());
			}
			// opening chests, barrels and furnaces in someone else's land
			BlockEntity be = level.getBlockEntity(pos);
			if (be instanceof Container && !p.isShiftKeyDown() && !CLAIMS.canBuild(p, level, pos) && SPOTS.protectedSpotAt(level, pos) == null) {
				CLAIMS.denied(p, level, pos);
				return InteractionResult.FAIL;
			}
			return InteractionResult.PASS;
		});
	}

	/** Used by commands that need a level without a player. */
	public static ServerLevel overworld() { return server.overworld(); }
}
