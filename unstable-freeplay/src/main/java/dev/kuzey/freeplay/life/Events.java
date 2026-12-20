package dev.kuzey.freeplay.life;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.item.ModItems;
import dev.kuzey.freeplay.util.Fx;
import dev.kuzey.freeplay.util.Later;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * Server events every 20-30 minutes while someone is online:
 *  - Supply Drop: a loot chest lands somewhere in the wild; its spot is told to everyone. First come, first served.
 *  - Gold Rush: 5 minutes of double coins from jobs.
 * Admins: /freeplay event supply|goldrush|on|off
 */
public final class Events {
	private Events() {}

	private static final Random RNG = new Random();
	private static long nextAt = System.currentTimeMillis() + 10 * 60_000L; // the first one 10 minutes after start
	private static long goldRushUntil;

	public static boolean goldRush() { return System.currentTimeMillis() < goldRushUntil; }

	public static double coinMultiplier() { return goldRush() ? 2.0 : 1.0; }

	public static long nextInSeconds() { return Math.max(0, (nextAt - System.currentTimeMillis()) / 1000); }

	/** Called once a second. */
	public static void tick(MinecraftServer s) {
		if (!FreePlay.data().events) return;
		if (FreePlay.bots().real(s).isEmpty()) return;
		if (System.currentTimeMillis() < nextAt) return;
		nextAt = System.currentTimeMillis() + (20 + RNG.nextInt(11)) * 60_000L;
		if (RNG.nextInt(3) == 0) startGoldRush(s); else supplyDrop(s);
	}

	public static void startGoldRush(MinecraftServer s) {
		goldRushUntil = System.currentTimeMillis() + 5 * 60_000L;
		Txt.all(s, "&e&l⛃ GOLD RUSH! &r&7For 5 minutes every job pays &edouble coins&7. Get to work! &8(/jobs)");
		for (ServerPlayer p : FreePlay.bots().real(s)) { Txt.title(p, "&e&lGOLD RUSH", "&7Double job coins for 5 minutes"); Txt.sound(p, SoundEvents.PLAYER_LEVELUP, 0.8f); }
		Later.run(5 * 60 * 20, () -> Txt.all(s, "&7The Gold Rush is over."));
	}

	/** Drops a loot chest 150-400 blocks from town (or spawn). Returns where, or null. */
	public static BlockPos supplyDrop(MinecraftServer s) {
		ServerLevel level = s.overworld();
		FPData.Spot town = FreePlay.spots().get("town");
		BlockPos centre = town != null ? new BlockPos(town.x, town.y, town.z) : level.getRespawnData().pos();
		for (int tries = 0; tries < 12; tries++) {
			double a = RNG.nextDouble() * Math.PI * 2, d = 150 + RNG.nextInt(250);
			int x = centre.getX() + (int) (Math.cos(a) * d), z = centre.getZ() + (int) (Math.sin(a) * d);
			level.getChunk(x >> 4, z >> 4); // make sure the spot is generated
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			BlockPos pos = new BlockPos(x, y, z);
			if (!level.getFluidState(pos.below()).isEmpty()) continue;   // not in the sea
			if (FreePlay.spots().protectedSpotAt(level, pos) != null) continue;
			if (FreePlay.claims().ownerAt(level, pos) != null) continue; // not in anyone's land
			level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
			if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) fill(chest);
			level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
			Fx.sound(level, Vec3.atCenterOf(pos), SoundEvents.GENERIC_EXPLODE.value(), 2f, 0.6f);
			beam(level, pos, 0);
			Txt.all(s, "&b&l📦 SUPPLY DROP! &r&7A loot chest landed at &f" + x + " " + y + " " + z + "&7. Look for the beam in the sky!");
			for (ServerPlayer p : FreePlay.bots().real(s)) { Txt.title(p, "&b&lSUPPLY DROP", "&f" + x + " " + y + " " + z); Txt.sound(p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8f); }
			return pos;
		}
		return null;
	}

	/** A tall particle beam above the chest for 10 minutes, so people can find it. */
	private static void beam(ServerLevel level, BlockPos pos, int n) {
		if (n >= 300 || !(level.getBlockEntity(pos) instanceof ChestBlockEntity chest) || chest.isEmpty()) return;
		Vec3 c = Vec3.atCenterOf(pos);
		Fx.line(level, c.add(0, 1, 0), c.add(0, 60, 0), ParticleTypes.END_ROD, 1.5);
		Later.run(40, () -> beam(level, pos, n + 1));
	}

	private static final Object[][] LOOT = {
		// item, min, max, chance in %
		{Items.DIAMOND, 1, 4, 70}, {Items.GOLDEN_APPLE, 1, 3, 70}, {Items.ENDER_PEARL, 2, 6, 60}, {Items.IRON_INGOT, 6, 16, 80},
		{Items.EXPERIENCE_BOTTLE, 4, 12, 60}, {Items.TNT, 2, 6, 40}, {Items.NETHERITE_SCRAP, 1, 2, 20}, {Items.ENCHANTED_GOLDEN_APPLE, 1, 1, 6},
		{Items.TOTEM_OF_UNDYING, 1, 1, 10}, {Items.ARROW, 16, 32, 50}, {Items.COOKED_BEEF, 8, 16, 60},
	};

	private static void fill(ChestBlockEntity chest) {
		int slot = 0;
		for (Object[] l : LOOT) {
			if (RNG.nextInt(100) >= (int) l[3]) continue;
			int min = (int) l[1], max = (int) l[2];
			chest.setItem(slot++, new ItemStack((Item) l[0], min + RNG.nextInt(max - min + 1)));
		}
		chest.setItem(slot++, new ItemStack(ModItems.COIN, 20 + RNG.nextInt(41)));
		if (RNG.nextInt(100) < 25) chest.setItem(slot, new ItemStack(RNG.nextBoolean() ? ModItems.SMOKE_BOMB : ModItems.EMBER_FLASK));
		chest.setChanged();
	}
}
