package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;

import java.util.*;

/** Land claims: chunk protection, like the claim plugins most survival servers run. */
public final class Claims {
    private Claims() {}

    public static class Claim {
        public String owner = "", name = "";
        public long since = 0;
        public Claim() {}
        public Claim(String owner, String name) { this.owner = owner; this.name = name; this.since = System.currentTimeMillis(); }
    }

    static final Map<UUID, String> LAST_AREA = new HashMap<>();
    static final Map<UUID, Integer> SHOWING = new HashMap<>();

    public static String key(World w, int cx, int cz) { return w.getRegistryKey().getValue() + "|" + cx + "|" + cz; }
    public static Claim at(World w, BlockPos pos) { return Data.I.claims.get(key(w, pos.getX() >> 4, pos.getZ() >> 4)); }

    public static int owned(String uuid) {
        int n = 0;
        for (Claim c : Data.I.claims.values()) if (c.owner.equals(uuid)) n++;
        return n;
    }
    public static int limit(PlayerEntity p) { return Config.I.claimFreeChunks + Data.I.profile(p).extraClaims; }

    /** May this player change things at this spot? */
    public static boolean allowed(PlayerEntity p, World w, BlockPos pos) {
        if (!Plugins.on(Plugins.Plugin.LAND_CLAIMS) || w.isClient()) return true;
        Claim c = at(w, pos);
        if (c == null) return true;
        return allowedIn(p, c);
    }

    static boolean allowedIn(PlayerEntity p, Claim c) {
        String me = p.getUuidAsString();
        if (c.owner.equals(me)) return true;
        if (p instanceof ServerPlayerEntity sp && Msg.isOp(sp) && sp.isCreative()) return true;
        Profile op = Data.I.profiles.get(c.owner);
        if (op != null && op.trusts.contains(me)) return true;
        Clans.Clan cl = Clans.of(c.owner);
        return cl != null && Plugins.on(Plugins.Plugin.CLANS) && cl.members.contains(me);
    }

    /** Checks and tells the player off. */
    public static boolean guard(PlayerEntity p, World w, BlockPos pos) {
        if (allowed(p, w, pos)) return true;
        if (p instanceof ServerPlayerEntity sp) {
            Claim c = at(w, pos);
            Msg.bar(sp, Text.literal("⛨ This land belongs to " + (c == null ? "someone" : c.name) + ".").formatted(Formatting.RED));
            Msg.sound(sp, SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(), 0.5f, 0.6f);
        }
        return false;
    }

    /** Animals, villagers, item frames and armor stands are protected; monsters and players are not. */
    public static boolean guardEntity(PlayerEntity p, Entity e) {
        if (e instanceof PlayerEntity || e instanceof net.minecraft.entity.mob.Monster) return true;
        return guard(p, e.getEntityWorld(), e.getBlockPos());
    }

    public static String claim(ServerPlayerEntity p, int cx, int cz) {
        String off = Plugins.off(Plugins.Plugin.LAND_CLAIMS); if (off != null) return off;
        ChunkPos here = p.getChunkPos();
        if (Math.abs(cx - here.x) > 4 || Math.abs(cz - here.z) > 4) return "You can only claim chunks close to you.";
        String k = key(p.getEntityWorld(), cx, cz);
        Claim c = Data.I.claims.get(k);
        if (c != null) return c.owner.equals(p.getUuidAsString()) ? "You already own this chunk." : "This chunk belongs to " + c.name + ".";
        if (Data.I.spawn != null && Data.I.spawn.dim.equals(p.getEntityWorld().getRegistryKey().getValue().toString())
            && Math.abs(((int) Math.floor(Data.I.spawn.x) >> 4) - cx) <= 1 && Math.abs(((int) Math.floor(Data.I.spawn.z) >> 4) - cz) <= 1 && !Msg.isOp(p))
            return "You can't claim the server spawn.";
        int have = owned(p.getUuidAsString());
        if (have >= limit(p)) return "You own " + have + "/" + limit(p) + " chunks. Buy more with /claim buy (" + Config.I.claimChunkPrice + " " + Economy.COIN + ").";
        Data.I.claims.put(k, new Claim(p.getUuidAsString(), p.getName().getString()));
        Msg.toast(p, "⛨ Chunk claimed", "Chunk " + cx + ", " + cz + " is yours (" + (have + 1) + "/" + limit(p) + ")", "minecraft:white_banner");
        Msg.sound(p, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.2f);
        SHOWING.put(p.getUuid(), 200);
        LAST_AREA.remove(p.getUuid());
        if (have + 1 >= 9) Economy.unlock(p, "landlord");
        return null;
    }

    public static String unclaim(ServerPlayerEntity p, int cx, int cz) {
        String k = key(p.getEntityWorld(), cx, cz);
        Claim c = Data.I.claims.get(k);
        if (c == null) return "Nobody owns that chunk.";
        if (!c.owner.equals(p.getUuidAsString()) && !Msg.isOp(p)) return "That chunk belongs to " + c.name + ".";
        Data.I.claims.remove(k);
        LAST_AREA.remove(p.getUuid());
        Msg.sound(p, SoundEvents.BLOCK_WOOL_BREAK, 1f, 0.8f);
        return null;
    }

    public static String unclaimAll(ServerPlayerEntity p) {
        int n = 0;
        for (Iterator<Claim> it = Data.I.claims.values().iterator(); it.hasNext(); ) if (it.next().owner.equals(p.getUuidAsString())) { it.remove(); n++; }
        return n == 0 ? "You don't own any land." : null;
    }

    public static String buy(ServerPlayerEntity p) {
        String off = Plugins.off(Plugins.Plugin.LAND_CLAIMS); if (off != null) return off;
        if (!Config.I.coinsEnabled) return "Coins are turned off.";
        if (!Economy.spend(p, Config.I.claimChunkPrice)) return "An extra chunk costs " + Config.I.claimChunkPrice + " " + Economy.COIN + ".";
        Data.I.profile(p).extraClaims++;
        Msg.toast(p, "⛨ +1 claim", "You can now own " + limit(p) + " chunks.", "minecraft:white_banner");
        return null;
    }

    public static void show(ServerPlayerEntity p) { SHOWING.put(p.getUuid(), 200); }

    public static void tick(MinecraftServer server) {
        if (!Plugins.on(Plugins.Plugin.LAND_CLAIMS)) return;
        int t = server.getTicks();
        if (t % 10 != 0) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            Claim c = at(p.getEntityWorld(), p.getBlockPos());
            String area = c == null ? "" : c.owner;
            String last = LAST_AREA.put(p.getUuid(), area);
            if (last != null && !last.equals(area)) {
                if (c == null) Msg.bar(p, Text.literal("⛨ Wilderness").formatted(Formatting.GREEN));
                else {
                    boolean ok = allowedIn(p, c);
                    Clans.Clan cl = Clans.of(c.owner);
                    Msg.bar(p, Text.literal("⛨ Entering " + c.name + "'s land" + (cl != null ? " [" + cl.tag + "]" : "")).formatted(ok ? Formatting.AQUA : Formatting.GOLD));
                }
            }
            Integer left = SHOWING.get(p.getUuid());
            if (left != null) {
                if (left <= 0) SHOWING.remove(p.getUuid());
                else { SHOWING.put(p.getUuid(), left - 10); borders(p); }
            }
        }
    }

    /** Draws the edges of claimed chunks around the player (only they see it). */
    static void borders(ServerPlayerEntity p) {
        ServerWorld w = p.getEntityWorld();
        ChunkPos here = p.getChunkPos();
        double y = p.getY() + 0.5;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            int cx = here.x + dx, cz = here.z + dz;
            Claim c = Data.I.claims.get(key(w, cx, cz));
            if (c == null) continue;
            int color = c.owner.equals(p.getUuidAsString()) ? 0x55FF55 : allowedIn(p, c) ? 0x55FFFF : 0xFF5555;
            DustParticleEffect fx = new DustParticleEffect(color, 1.4f);
            int x0 = cx << 4, z0 = cz << 4;
            for (int i = 0; i <= 16; i += 2) {
                for (double[] pt : new double[][]{{x0 + i, z0}, {x0 + i, z0 + 16}, {x0, z0 + i}, {x0 + 16, z0 + i}}) {
                    w.spawnParticles(p, fx, true, false, pt[0], y, pt[1], 1, 0, 0.6, 0, 0);
                }
            }
        }
    }

    /** A 9x9 map of chunks around the player for the menu. */
    public static Map<String, Object> describe(ServerPlayerEntity p) {
        Map<String, Object> m = new LinkedHashMap<>();
        ChunkPos here = p.getChunkPos();
        World w = p.getEntityWorld();
        List<Map<String, Object>> cells = new ArrayList<>();
        for (int dz = -4; dz <= 4; dz++) for (int dx = -4; dx <= 4; dx++) {
            Claim c = Data.I.claims.get(key(w, here.x + dx, here.z + dz));
            if (c == null) continue;
            String kind = c.owner.equals(p.getUuidAsString()) ? "me" : allowedIn(p, c) ? "friend" : "other";
            cells.add(Map.of("dx", dx, "dz", dz, "kind", kind, "name", c.name));
        }
        m.put("cells", cells);
        m.put("cx", here.x); m.put("cz", here.z);
        m.put("owned", owned(p.getUuidAsString()));
        m.put("limit", limit(p));
        m.put("price", Config.I.claimChunkPrice);
        Claim c = at(w, p.getBlockPos());
        m.put("here", c == null ? "" : c.name);
        List<String> mine = new ArrayList<>();
        for (var e : Data.I.claims.entrySet()) if (e.getValue().owner.equals(p.getUuidAsString())) {
            String[] k = e.getKey().split("\\|");
            if (k.length == 3) mine.add(k[0].replace("minecraft:", "") + " " + k[1] + ", " + k[2]);
        }
        m.put("mine", mine);
        return m;
    }
}
