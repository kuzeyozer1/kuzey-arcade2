package fun.kuzeyarcade.fracture;

import fun.kuzeyarcade.fracture.bot.BotEntity;
import fun.kuzeyarcade.fracture.bot.BotManager;
import fun.kuzeyarcade.fracture.cmd.BotCommands;
import fun.kuzeyarcade.fracture.cmd.OrbitalCommands;
import fun.kuzeyarcade.fracture.cmd.SmpCommands;
import fun.kuzeyarcade.fracture.net.Net;
import fun.kuzeyarcade.fracture.orbital.OrbitalManager;
import fun.kuzeyarcade.fracture.orbital.Summons;
import fun.kuzeyarcade.fracture.smp.*;
import fun.kuzeyarcade.fracture.world.OutpostFeature;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class FractureSMP implements ModInitializer {
    public static final String MOD_ID = "fracture-smp";
    public static final Logger LOG = LoggerFactory.getLogger("Fracture SMP");

    public static final OutpostFeature OUTPOST = Registry.register(Registries.FEATURE, Identifier.of(MOD_ID, "orbital_outpost"), new OutpostFeature(DefaultFeatureConfig.CODEC));

    @Override
    public void onInitialize() {
        Config.load();
        Net.register();
        fun.kuzeyarcade.fracture.world.Worlds.init();
        ModEntities.init();
        ModItems.init();

        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Feature.SURFACE_STRUCTURES,
            RegistryKey.of(RegistryKeys.PLACED_FEATURE, Identifier.of(MOD_ID, "orbital_outpost")));

        CommandRegistrationCallback.EVENT.register((d, access, env) -> {
            fun.kuzeyarcade.fracture.tools.WorldEdit.register(d, access);
            fun.kuzeyarcade.fracture.tools.Staff.register(d);
            fun.kuzeyarcade.fracture.tools.GriefLog.register(d);
            BotCommands.register(d);
            OrbitalCommands.register(d);
            SmpCommands.register(d);
            fun.kuzeyarcade.fracture.cmd.PlayCommands.register(d);
            fun.kuzeyarcade.fracture.cmd.PluginCommands.register(d);
            fun.kuzeyarcade.fracture.world.UnstableBuilds.register(d);
            fun.kuzeyarcade.fracture.world.Worlds.register(d);
        });

        // Story mode: start it if it is in this jar.
        try { Class.forName("fun.kuzeyarcade.fracture.story.StoryMode").getMethod("init").invoke(null); }
        catch (ClassNotFoundException ignored) { }
        catch (Exception e) { LOG.error("Story mode could not start", e); }

        ServerLifecycleEvents.SERVER_STARTING.register(Data::load);
        ServerLifecycleEvents.SERVER_STARTED.register(fun.kuzeyarcade.fracture.smp.Kits::load);
        ServerLifecycleEvents.SERVER_STARTED.register(fun.kuzeyarcade.fracture.world.UnstableBuilds::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> { fun.kuzeyarcade.fracture.tools.GriefLog.flush(); fun.kuzeyarcade.fracture.bot.Battles.stop(s); fun.kuzeyarcade.fracture.bot.BotTactics.TempBlocks.clearAll(s); fun.kuzeyarcade.fracture.world.UnstableBuilds.stop(); Data.save(); Events.stop(null); });
        ServerLifecycleEvents.AFTER_SAVE.register((s, flush, force) -> Data.save());

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            fun.kuzeyarcade.fracture.bot.LagStopper.tick(server);
            fun.kuzeyarcade.fracture.bot.BotTactics.TempBlocks.tick(server);
            fun.kuzeyarcade.fracture.world.UnstableBuilds.tick(server);
            fun.kuzeyarcade.fracture.world.Worlds.tick(server);
            OrbitalManager.tick(server);
            Summons.tick();
            BotManager.tick(server);
            Teleports.tick(server);
            CombatTag.tick(server);
            Rules.tick(server);
            Events.tick(server);
            Duels.tick(server);
            MenuService.tick(server);
            fun.kuzeyarcade.fracture.smp.Modes.tick(server);
            fun.kuzeyarcade.fracture.smp.Economy.tickTrails(server);
            fun.kuzeyarcade.fracture.smp.Hud.tick(server);
            Claims.tick(server);
            Auction.tick(server);
            Legendary.tick(server);
            Gameplay.tick(server);
            fun.kuzeyarcade.fracture.tools.WorldEdit.tick(server);
            fun.kuzeyarcade.fracture.bot.Battles.tick(server);
            fun.kuzeyarcade.fracture.tools.Staff.tick(server);
            fun.kuzeyarcade.fracture.tools.GriefLog.tick(server);
        });

        ServerEntityEvents.ENTITY_LOAD.register((e, w) -> { fun.kuzeyarcade.fracture.world.UnstableBuilds.onLoad(e); if (e.isRemoved()) return; BotManager.onLoad(e); Gameplay.onLoad(e); });
        ServerEntityEvents.ENTITY_UNLOAD.register((e, w) -> BotManager.onUnload(e));

        // trust teams: allies can't hurt each other
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> fun.kuzeyarcade.fracture.smp.Modes.allowDamage(entity, source));

        // combat tag: players hitting players (or getting hit by bots)
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (entity instanceof ServerPlayerEntity victim) {
                if (source.getAttacker() instanceof ServerPlayerEntity attacker && attacker != victim) { CombatTag.tag(victim); CombatTag.tag(attacker); }
                else if (source.getAttacker() instanceof BotEntity) CombatTag.tag(victim);
            }
        });

        // death chest + stats + events
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayerEntity p) {
                Data.I.backs.put(p.getUuidAsString(), Data.Loc.of(p));
                fun.kuzeyarcade.fracture.smp.Modes.beforeDeath(p);
                Rules.deathChest(p);
            }
            return true;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            Events.onDeath(entity);
            if (entity instanceof ServerPlayerEntity p) {
                Data.I.stats(p.getUuid(), p.getName().getString()).deaths++;
                CombatTag.clear(p);
                if (source.getAttacker() instanceof ServerPlayerEntity k && k != p) {
                    Data.I.stats(k.getUuid(), k.getName().getString()).kills++;
                    fun.kuzeyarcade.fracture.smp.Economy.onPlayerKill(k, p);
                    Gameplay.dropHead(p, k);
                    fun.kuzeyarcade.fracture.smp.Economy.checkAchievements(k);
                } else Data.I.profile(p).streak = 0;
                fun.kuzeyarcade.fracture.smp.Modes.onDeath(p, source);
            }
        });

        net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((world, killer, killed, src) -> {
            if (!(killer instanceof ServerPlayerEntity p)) return;
            if (killed instanceof net.minecraft.entity.mob.Monster) { Data.I.profile(p).mobKills++; fun.kuzeyarcade.fracture.smp.Economy.progress(p, "kill_mob", 1); }
            fun.kuzeyarcade.fracture.smp.Modes.onKilledOther(p, killed);
        });
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, be) -> {
            if (player instanceof ServerPlayerEntity p) { Data.I.profile(p).blocksMined++; fun.kuzeyarcade.fracture.smp.Economy.progress(p, "mine", 1); }
            Gameplay.afterBreak(world, player, pos, state);
            fun.kuzeyarcade.fracture.tools.GriefLog.broke(player, world, pos, state);
        });

        // land claims: protect blocks, containers, animals, frames and armor stands
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, be) -> Claims.guard(player, world, pos) && !fun.kuzeyarcade.fracture.tools.Staff.frozen(player));
        // World Edit wand: left-click = corner 1, right-click = corner 2. Frozen players can't break or use anything.
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, world, hand, pos, dir) -> {
            if (!world.isClient() && fun.kuzeyarcade.fracture.tools.Staff.frozen(player)) return ActionResult.FAIL;
            return fun.kuzeyarcade.fracture.tools.WorldEdit.attackBlock(player, world, hand, pos);
        });
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!world.isClient() && fun.kuzeyarcade.fracture.tools.Staff.frozen(player)) return ActionResult.FAIL;
            return fun.kuzeyarcade.fracture.tools.WorldEdit.useBlock(player, world, hand, hit.getBlockPos());
        });
        // muted players can't chat
        net.fabricmc.fabric.api.message.v1.ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((msg, sender, params) -> fun.kuzeyarcade.fracture.tools.Staff.allowChat(sender));
        net.fabricmc.fabric.api.message.v1.ServerMessageEvents.ALLOW_COMMAND_MESSAGE.register((msg, src, params) -> src.getPlayer() == null || fun.kuzeyarcade.fracture.tools.Staff.allowChat(src.getPlayer()));
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register(Gameplay::useBlock);
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
            !world.isClient() && !Claims.guardEntity(player, entity) ? ActionResult.FAIL : ActionResult.PASS);
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
            !world.isClient() && !(entity instanceof net.minecraft.entity.mob.Monster) && !(entity instanceof net.minecraft.entity.player.PlayerEntity)
                && !(entity instanceof net.minecraft.entity.passive.MerchantEntity) && !Claims.guard(player, world, entity.getBlockPos()) ? ActionResult.FAIL : ActionResult.PASS);
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AFTER_RESPAWN.register((oldP, newP, alive) -> fun.kuzeyarcade.fracture.smp.Modes.afterRespawn(newP));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            fun.kuzeyarcade.fracture.smp.Modes.setup(handler.player);
            fun.kuzeyarcade.fracture.smp.Economy.ensureQuests(handler.player);
            fun.kuzeyarcade.fracture.smp.Economy.checkAchievements(handler.player);
            Recipes.onJoin(handler.player);
            fun.kuzeyarcade.fracture.tools.Staff.onJoin(handler.player, server);
        });
        net.fabricmc.fabric.api.message.v1.ServerMessageDecoratorEvent.EVENT.register(net.fabricmc.fabric.api.message.v1.ServerMessageDecoratorEvent.STYLING_PHASE,
            fun.kuzeyarcade.fracture.smp.Economy::decorateChat);

        // banned items can't be used
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (!world.isClient() && player instanceof ServerPlayerEntity sp && Rules.isBanned(player.getStackInHand(hand)) && !(Msg.isOp(sp) && sp.isCreative())) {
                Msg.bar(sp, Msg.bad("That item is banned here."));
                return ActionResult.FAIL;
            }
            // buckets inside someone's land
            if (!world.isClient() && player.getStackInHand(hand).getItem() instanceof net.minecraft.item.BucketItem) {
                var hit = player.raycast(5, 1f, true);
                if (hit instanceof net.minecraft.util.hit.BlockHitResult bh && hit.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK
                    && (!Claims.guard(player, world, bh.getBlockPos()) || !Claims.guard(player, world, bh.getBlockPos().offset(bh.getSide())))) return ActionResult.FAIL;
            }
            return ActionResult.PASS;
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            CombatTag.onLeave(handler.player);
            fun.kuzeyarcade.fracture.tools.Staff.onLeave(handler.player);
            fun.kuzeyarcade.fracture.tools.WorldEdit.forget(handler.player);
            MenuService.closed(handler.player);
        });

        ServerPlayNetworking.registerGlobalReceiver(Net.MenuRequestC2S.ID, (payload, ctx) -> MenuService.send(ctx.player(), payload.tab(), true));
        ServerPlayNetworking.registerGlobalReceiver(Net.AbilityC2S.ID, (payload, ctx) -> fun.kuzeyarcade.fracture.smp.Powers.use(ctx.player(), payload.slot()));
        ServerPlayNetworking.registerGlobalReceiver(Net.ActionC2S.ID, (payload, ctx) -> MenuService.action(ctx.player(), payload.command()));

        LOG.info("Fracture SMP loaded: orbitals, bots, events, kits, modes and the control menu are ready.");
    }
}
