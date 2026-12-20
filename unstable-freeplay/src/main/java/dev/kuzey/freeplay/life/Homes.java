package dev.kuzey.freeplay.life;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.gui.Icon;
import dev.kuzey.freeplay.gui.Menu;
import dev.kuzey.freeplay.gui.Menus;
import dev.kuzey.freeplay.util.Later;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Homes: save a few places and teleport back to them.
 * Everyone gets 2 homes; higher faction ranks get more. Teleporting takes 3 seconds of standing still,
 * and wanted or jailed players can't use homes (so you can't escape the LAW with them).
 */
public final class Homes {
	private Homes() {}

	public static final int WARMUP_TICKS = 60;
	public static final long COOLDOWN_MS = 30_000;

	public static int max(FPData.PlayerRec r) { return 2 + FactionManager.rank(r).ordinal(); }

	static String clean(String name) {
		String n = name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
		return n.isEmpty() ? "home" : n.length() > 16 ? n.substring(0, 16) : n;
	}

	public static void set(ServerPlayer p, String raw) {
		FPData.PlayerRec r = FactionManager.rec(p);
		String name = clean(raw);
		if (!r.homes.containsKey(name) && r.homes.size() >= max(r)) {
			Txt.msg(p, "&cYou have " + r.homes.size() + "/" + max(r) + " homes. Delete one with &e/delhome <name>&c, or rank up for more.");
			return;
		}
		if (FreePlay.wanted().jailed(p)) { Txt.msg(p, "&cNot in jail!"); return; }
		FPData.Spot s = new FPData.Spot();
		s.dim = p.level().dimension().identifier().toString();
		s.x = p.getBlockX(); s.y = p.getBlockY(); s.z = p.getBlockZ();
		r.homes.put(name, s);
		FreePlay.data().markDirty();
		Txt.msg(p, "&aHome &e" + name + " &aset here. &7(" + r.homes.size() + "/" + max(r) + ") Go back with &e/home " + name);
		Txt.sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f);
	}

	public static void delete(ServerPlayer p, String raw) {
		FPData.PlayerRec r = FactionManager.rec(p);
		String name = clean(raw);
		if (r.homes.remove(name) == null) { Txt.msg(p, "&cYou have no home called " + name + "."); return; }
		FreePlay.data().markDirty();
		Txt.msg(p, "&7Home &e" + name + " &7deleted.");
	}

	public static void go(ServerPlayer p, String raw) {
		FPData.PlayerRec r = FactionManager.rec(p);
		String name = raw == null && r.homes.size() == 1 ? r.homes.keySet().iterator().next() : clean(raw);
		FPData.Spot s = r.homes.get(name);
		if (s == null) {
			Txt.msg(p, r.homes.isEmpty() ? "&cYou have no homes yet. Stand somewhere and type &e/sethome" : "&cNo home called " + name + ". Your homes: &e" + String.join(", ", r.homes.keySet()));
			return;
		}
		if (FreePlay.wanted().jailed(p)) { Txt.msg(p, "&cNice try. You're in jail."); return; }
		if (r.wanted > 0 && !FreePlay.isAdmin(p)) { Txt.msg(p, "&cWanted players can't go home. Lose the stars first!"); return; }
		long wait = r.cooldowns.getOrDefault("home", 0L) + COOLDOWN_MS - System.currentTimeMillis();
		if (wait > 0 && !FreePlay.isAdmin(p)) { Txt.msg(p, "&cWait " + Txt.time(wait / 1000) + " before going home again."); return; }
		Vec3 start = p.position();
		Txt.msg(p, "&7Going home in 3 seconds... &8don't move");
		Txt.sound(p, SoundEvents.BEACON_ACTIVATE, 1.6f);
		Later.run(WARMUP_TICKS, () -> {
			if (p.hasDisconnected()) return;
			if (p.position().distanceToSqr(start) > 1.0) { Txt.msg(p, "&cYou moved, so the teleport was cancelled."); return; }
			if (FactionManager.rec(p).wanted > 0 && !FreePlay.isAdmin(p)) { Txt.msg(p, "&cYou became wanted. Teleport cancelled!"); return; }
			FreePlay.spots().teleport(p, FreePlay.spots().level(p.level().getServer(), s), new BlockPos(s.x, s.y, s.z));
			r.cooldowns.put("home", System.currentTimeMillis());
			FreePlay.data().markDirty();
			Txt.sound(p, SoundEvents.ENDERMAN_TELEPORT, 1f);
			Txt.bar(p, "&dWelcome home &7(" + name + ")");
		});
	}

	public static void menu(ServerPlayer p) {
		FPData.PlayerRec r = FactionManager.rec(p);
		Menu.open(p, "&d&lHomes &8· " + r.homes.size() + "/" + max(r), 4, b -> {
			int[] slots = {10, 11, 12, 13, 14, 15, 16};
			int i = 0;
			for (var e : new ArrayList<>(r.homes.entrySet())) {
				if (i >= slots.length) break;
				String n = e.getKey();
				FPData.Spot s = e.getValue();
				List<String> lore = new ArrayList<>(List.of(s.x + " " + s.y + " " + s.z, "&8" + s.dim.replace("minecraft:", ""), "", "&eClick to go there", "&cShift-click to delete"));
				b.set(slots[i++], Icon.of(Items.RED_BED).name("&d" + n).lore(lore).build(), (pl, right, shift) -> {
					if (shift) { delete(pl, n); menu(pl); } else { pl.closeContainer(); go(pl, n); }
				});
			}
			if (r.homes.size() < max(r)) b.set(22, Icon.of(Items.LIME_BED).name("&aSet a home here").lore("Named \"home" + (r.homes.containsKey("home") ? (r.homes.size() + 1) : "") + "\".", "Or type /sethome <name>").build(),
				(pl, x, sh) -> { set(pl, r.homes.containsKey("home") ? "home" + (r.homes.size() + 1) : "home"); menu(pl); });
			else b.set(22, Icon.of(Items.GRAY_BED).name("&7All home slots used").lore("Rank up in your faction for more.").build());
			b.back(27, Menus::main);
			b.close(35);
			b.border();
		});
	}
}
