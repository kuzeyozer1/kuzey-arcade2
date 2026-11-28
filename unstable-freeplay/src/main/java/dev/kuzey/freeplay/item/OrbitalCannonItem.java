package dev.kuzey.freeplay.item;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.economy.Economy;
import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.util.Fx;
import dev.kuzey.freeplay.util.Later;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The Orbital Strike Cannon: look at a spot up to 160 blocks away and call down TNT from the sky.
 * Shift + right-click changes the mode. It uses TNT from your inventory (free in creative).
 * <ul>
 *   <li><b>Stab</b>: a column of TNT that drills straight down (8 TNT)</li>
 *   <li><b>Nuke</b>: rings of TNT around the target (32 TNT)</li>
 *   <li><b>Chain</b>: five strikes walking away from you (20 TNT)</li>
 * </ul>
 * It can't hit towns, bases or safe zones, or another faction's land unless you're at war with them.
 */
public class OrbitalCannonItem extends PowerItem {
	public enum Mode {
		STAB("Stab", 8, "&cA column that drills straight down"),
		NUKE("Nuke", 32, "&4Rings of TNT around the target"),
		CHAIN("Chain", 20, "&6Five strikes in a line");

		public final String display, about;
		public final int tnt;

		Mode(String display, int tnt, String about) { this.display = display; this.tnt = tnt; this.about = about; }
	}

	public static final int RANGE = 160;
	public static final int KEEP_AWAY = 14; // blocks away from protected places

	public OrbitalCannonItem(Properties p) {
		super(p, 600, null, "&cRight-click: &fcall an orbital strike", "&7Shift + right-click: change mode", "Stab 8 TNT · Nuke 32 TNT · Chain 20 TNT", "Can't hit towns, bases or safe zones.");
	}

	@Override
	public boolean isFoil(ItemStack stack) { return true; }

	public static Mode mode(ServerPlayer p) {
		long m = FactionManager.rec(p).cooldowns.getOrDefault("orbital_mode", 0L);
		return Mode.values()[(int) Math.floorMod(m, Mode.values().length)];
	}

	@Override
	protected boolean power(ServerPlayer p, ItemStack stack, InteractionHand hand) {
		FPData.PlayerRec r = FactionManager.rec(p);
		if (p.isShiftKeyDown()) {
			long m = r.cooldowns.getOrDefault("orbital_mode", 0L) + 1;
			r.cooldowns.put("orbital_mode", m);
			Mode mode = mode(p);
			Txt.bar(p, "&cOrbital mode: &f&l" + mode.display + " &7(" + mode.tnt + " TNT) " + mode.about);
			Txt.sound(p, SoundEvents.UI_BUTTON_CLICK.value(), 1.6f);
			return false; // no cooldown for changing mode
		}
		ServerLevel level = p.level();
		HitResult hit = p.pick(RANGE, 0f, false);
		if (hit.getType() != HitResult.Type.BLOCK) { Txt.bar(p, "&7Look at the ground (up to " + RANGE + " blocks)."); return false; }
		BlockPos target = ((BlockHitResult) hit).getBlockPos();
		String why = forbidden(p, level, target);
		if (why != null) { Txt.bar(p, "&c" + why); Txt.sound(p, SoundEvents.VILLAGER_NO, 1f); return false; }
		Mode mode = mode(p);
		if (!p.isCreative()) {
			if (Economy.count(p, Items.TNT) < mode.tnt) { Txt.bar(p, "&cYou need " + mode.tnt + " TNT for a " + mode.display + " strike."); return false; }
			Economy.remove(p, Items.TNT, mode.tnt);
		}
		strike(level, p, Vec3.atBottomCenterOf(target.above()), mode, p.getLookAngle());
		FreePlay.quests().progress(p, "ORBITAL", "any", 1);
		return true;
	}

	/** Why you can't strike there, or null if you can. */
	public static String forbidden(ServerPlayer p, ServerLevel level, BlockPos target) {
		if (p.isCreative() && FreePlay.isAdmin(p)) return null;
		if (FreePlay.spots().nearProtected(level, target, KEEP_AWAY) != null) return "Too close to " + FreePlay.spots().niceName(FreePlay.spots().nearProtected(level, target, KEEP_AWAY)) + ".";
		Faction owner = FreePlay.claims().ownerAt(level, target);
		Faction mine = FactionManager.of(p);
		if (owner != null && owner != mine && !FreePlay.claims().atWarBetween(owner, mine)) return "That's " + owner.display + " land. Declare war first!";
		return null;
	}

	/** Shared by players and anything else that wants an orbital (an admin command, bosses...). */
	public static void strike(ServerLevel level, ServerPlayer owner, Vec3 c, Mode mode, Vec3 look) {
		// 2 seconds of a targeting beam so people can run
		for (int i = 0; i < 4; i++) Later.run(i * 10 + 1, () -> {
			Fx.line(level, c.add(0, 40, 0), c, ParticleTypes.END_ROD, 1.5);
			Fx.ring(level, c.add(0, 0.2, 0), mode == Mode.NUKE ? 8 : 2.5, ParticleTypes.FLAME, 40);
			Fx.sound(level, c, SoundEvents.BEACON_AMBIENT, 3f, 1.8f);
		});
		for (ServerPlayer o : level.players()) if (o.position().distanceTo(c) < 40) Txt.title(o, "&c&l⚠ ORBITAL STRIKE", "&7incoming" + (owner != null ? " from " + owner.getGameProfile().name() : ""));
		Later.run(40, () -> {
			Fx.sound(level, c, SoundEvents.WITHER_SHOOT, 4f, 0.5f);
			switch (mode) {
				case STAB -> { for (int i = 0; i < 8; i++) tnt(level, owner, c.add(0, 30 + i * 3, 0), 40 + i * 4); }
				case NUKE -> {
					tnt(level, owner, c.add(0, 30, 0), 60);
					int n = 1;
					for (double r = 3; r <= 9 && n < 32; r += 3) {
						int count = (int) (r * 2.2);
						for (int i = 0; i < count && n < 32; i++, n++) {
							double a = Math.PI * 2 * i / count;
							tnt(level, owner, c.add(Math.cos(a) * r, 30 + r, Math.sin(a) * r), 60 + level.getRandom().nextInt(20));
						}
					}
				}
				case CHAIN -> {
					Vec3 dir = new Vec3(look.x, 0, look.z).normalize();
					if (dir.lengthSqr() < 0.01) dir = new Vec3(1, 0, 0);
					for (int s = 0; s < 5; s++) {
						Vec3 at = c.add(dir.scale(s * 6));
						int delay = s * 10;
						Later.run(delay + 1, () -> { for (int i = 0; i < 4; i++) tnt(level, owner, at.add((i % 2) - 0.5, 30 + i * 2, (i / 2) - 0.5), 45); });
					}
				}
			}
		});
	}

	private static void tnt(ServerLevel level, ServerPlayer owner, Vec3 at, int fuse) {
		PrimedTnt t = new PrimedTnt(level, at.x, at.y, at.z, owner);
		t.setFuse(fuse);
		t.setDeltaMovement(0, -1.2, 0);
		level.addFreshEntity(t);
	}
}
