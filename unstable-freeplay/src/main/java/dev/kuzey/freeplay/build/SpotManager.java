package dev.kuzey.freeplay.build;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.data.FPData;
import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.*;

/**
 * Named places in the world. A spot comes from one of two places:
 *  - the mod built it itself (Free Town, LAW HQ, Mafia Hideout, Cindercrest Citadel, Colosseum), or
 *  - an admin stood in a downloaded recreation map and typed /freeplay setspot &lt;name&gt; [radius].
 * Spots are protected from griefing, can be safe zones, and are where NPCs, the jail and bosses live.
 */
public class SpotManager {
	/** Every spot name the mod knows about, with a nice name, whether it's a safe zone (no PvP) and whether blocks are protected. */
	public enum Kind {
		TOWN("town", "Free Town", true, true),
		LAW("law", "LAW Headquarters", false, true),
		JAIL("jail", "LAW Jail", true, true),
		MAFIA("mafia", "Mafia Hideout", false, true),
		CINDERCREST("cindercrest", "Cindercrest Citadel", false, true),
		ARENA("arena", "Boss Colosseum", false, true),
		SPAWN("spawn", "Spawn", true, true),
		CUSTOM("custom", "Custom spot", false, true);

		public final String id, nice;
		public final boolean safe, protect;

		Kind(String id, String nice, boolean safe, boolean protect) { this.id = id; this.nice = nice; this.safe = safe; this.protect = protect; }

		public static Kind of(String name) {
			for (Kind k : values()) if (k.id.equals(name)) return k;
			return CUSTOM;
		}
	}

	/** Names you can tab-complete in /freeplay setspot. Any other name works too (a custom spot). */
	public static final List<String> KNOWN = List.of("town", "law", "jail", "mafia", "cindercrest", "arena", "spawn");

	private Map<String, FPData.Spot> map() { return FreePlay.data().spots; }

	public FPData.Spot get(String name) { return map().get(name); }

	public Set<String> names() { return new TreeSet<>(map().keySet()); }

	public String niceName(String name) {
		if (name.equals("arena_area")) return "Boss Colosseum";
		Kind k = Kind.of(name);
		return k == Kind.CUSTOM ? capital(name) : k.nice;
	}

	private static String capital(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1).replace('_', ' '); }

	public boolean isSafe(String name) { return Kind.of(name).safe; }

	// ----- setting spots -----
	public void set(String name, String dim, BlockPos pos, int radius, boolean builtByMod) {
		FPData.Spot s = new FPData.Spot();
		s.dim = dim;
		s.x = pos.getX(); s.y = pos.getY(); s.z = pos.getZ();
		s.radius = Math.max(3, Math.min(200, radius));
		s.builtByMod = builtByMod;
		map().put(name.toLowerCase(Locale.ROOT), s);
		FreePlay.data().markDirty();
	}

	public void setHere(ServerPlayer p, String name, int radius) {
		name = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
		if (name.isEmpty()) { Txt.msg(p, "&cUse letters, numbers and _ for spot names."); return; }
		set(name, p.level().dimension().identifier().toString(), p.blockPosition(), radius, false);
		Txt.msg(p, "&aSpot &e" + name + " &a(" + niceName(name) + ") set here with a radius of " + radius + " blocks.");
		if (Kind.of(name) == Kind.CUSTOM) Txt.msg(p, "&7That's a custom spot: it's protected, and quests can send players to it.");
		else Txt.msg(p, "&7The mod now uses this spot for " + niceName(name) + (isSafe(name) ? " &a(safe zone)" : "") + "&7.");
	}

	public boolean remove(String name) {
		boolean had = map().remove(name) != null;
		if (had) FreePlay.data().markDirty();
		return had;
	}

	// ----- where things are -----
	private boolean inside(FPData.Spot s, Level level, BlockPos pos) {
		if (!s.dim.equals(level.dimension().identifier().toString())) return false;
		long dx = pos.getX() - s.x, dz = pos.getZ() - s.z;
		return dx * dx + dz * dz <= (long) s.radius * s.radius && Math.abs(pos.getY() - s.y) <= Math.max(48, s.radius);
	}

	/** The smallest spot containing this position (so a jail inside the LAW HQ counts as the jail). */
	public String spotAt(Level level, BlockPos pos) {
		String best = null;
		int br = Integer.MAX_VALUE;
		for (Map.Entry<String, FPData.Spot> e : map().entrySet())
			if (inside(e.getValue(), level, pos) && e.getValue().radius < br) { br = e.getValue().radius; best = e.getKey(); }
		return best;
	}

	public String protectedSpotAt(Level level, BlockPos pos) {
		String s = spotAt(level, pos);
		return s != null && Kind.of(s).protect ? s : null;
	}

	/** A protected spot within this many blocks of its edge, or null. */
	public String nearProtected(Level level, BlockPos pos, int margin) {
		for (Map.Entry<String, FPData.Spot> e : map().entrySet()) {
			FPData.Spot s = e.getValue();
			if (!Kind.of(e.getKey()).protect || !s.dim.equals(level.dimension().identifier().toString())) continue;
			long dx = pos.getX() - s.x, dz = pos.getZ() - s.z;
			long r = s.radius + margin;
			if (dx * dx + dz * dz <= r * r) return e.getKey();
		}
		return null;
	}

	public boolean safeAt(Level level, BlockPos pos) {
		for (Map.Entry<String, FPData.Spot> e : map().entrySet())
			if (Kind.of(e.getKey()).safe && inside(e.getValue(), level, pos)) return true;
		return false;
	}

	public boolean inArena(ServerPlayer p) {
		FPData.Spot s = get("arena");
		return s != null && inside(s, p.level(), p.blockPosition());
	}

	public BlockPos pos(FPData.Spot s) { return new BlockPos(s.x, s.y, s.z); }

	/** Where the jail is. Falls back to the LAW HQ, then the town, then world spawn. */
	public BlockPos jailPos(MinecraftServer server) {
		for (String n : List.of("jail", "law", "town")) { FPData.Spot s = get(n); if (s != null) return pos(s); }
		return server.overworld().getRespawnData().pos();
	}

	/** Where a faction's players go home to. */
	public String homeSpot(Faction f) {
		return switch (f) {
			case LAW -> "law";
			case MAFIA -> "mafia";
			case CINDERCREST -> "cindercrest";
			default -> "town";
		};
	}

	public ServerLevel level(MinecraftServer server, FPData.Spot s) {
		for (ServerLevel l : server.getAllLevels()) if (l.dimension().identifier().toString().equals(s.dim)) return l;
		return server.overworld();
	}

	// ----- teleporting -----
	public void teleport(ServerPlayer p, BlockPos pos) { teleport(p, p.level().getServer().overworld(), pos); }

	public void teleport(ServerPlayer p, ServerLevel level, BlockPos pos) {
		BlockPos safe = safeStand(level, pos);
		p.teleportTo(level, safe.getX() + 0.5, safe.getY(), safe.getZ() + 0.5, EnumSet.noneOf(Relative.class), p.getYRot(), p.getXRot(), true);
		p.fallDistance = 0;
	}

	public boolean teleportSpot(ServerPlayer p, String name) {
		FPData.Spot s = get(name);
		if (s == null) return false;
		teleport(p, level(p.level().getServer(), s), pos(s));
		return true;
	}

	public void teleportHome(ServerPlayer p) {
		if (teleportSpot(p, homeSpot(FactionManager.of(p)))) return;
		if (teleportSpot(p, "town")) return;
		teleport(p, p.level().getServer().overworld().getRespawnData().pos());
	}

	/** Finds a spot where the player's feet and head fit, looking up a little first, then down. */
	public static BlockPos safeStand(ServerLevel level, BlockPos pos) {
		for (int dy = 0; dy <= 12; dy++) {
			BlockPos b = pos.above(dy);
			if (fits(level, b)) return b;
		}
		for (int dy = 1; dy <= 12; dy++) {
			BlockPos b = pos.below(dy);
			if (fits(level, b)) return b;
		}
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
		return new BlockPos(pos.getX(), top, pos.getZ());
	}

	private static boolean fits(ServerLevel level, BlockPos b) {
		return level.getBlockState(b).getCollisionShape(level, b).isEmpty()
			&& level.getBlockState(b.above()).getCollisionShape(level, b.above()).isEmpty()
			&& !level.getBlockState(b.below()).getCollisionShape(level, b.below()).isEmpty();
	}

	/** A short list for /freeplay spots. */
	public List<String> describe() {
		List<String> out = new ArrayList<>();
		for (String n : names()) {
			FPData.Spot s = get(n);
			out.add("&e" + n + " &7(" + niceName(n) + ") &f" + s.x + " " + s.y + " " + s.z + " &7r=" + s.radius
				+ (s.builtByMod ? " &8[built by mod]" : " &b[your map]") + (isSafe(n) ? " &a[safe]" : ""));
		}
		return out;
	}
}
