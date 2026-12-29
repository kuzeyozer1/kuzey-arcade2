package fun.kuzeyarcade.fracture.bot;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.ModEntities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.*;
import java.util.regex.Pattern;

/** Keeps track of every bot by name, and makes new ones. */
public final class BotManager {
    private BotManager() {}

    public static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    /** Skins anyone can pick. The vanilla default skins plus four Fracture originals. */
    public static final List<String> SKINS = List.of("auto", "steve", "alex", "ari", "efe", "kai", "makena", "noor", "sunny", "zuri",
        "fracture_crimson", "fracture_void", "fracture_neon", "fracture_knight");
    public static final List<String> WEAPONS = List.of("iron_sword", "diamond_sword", "netherite_sword", "iron_axe", "diamond_axe",
        "netherite_axe", "mace", "trident", "iron_spear", "diamond_spear", "netherite_spear", "bow", "crossbow", "stone_sword", "wooden_sword", "none");
    public static final List<String> ARMORS = List.of("none", "leather", "chain", "iron", "gold", "diamond", "netherite");

    private static final Map<String, BotEntity> LOADED = new LinkedHashMap<>();
    private static final Map<UUID, String> PLAYER_TEAMS = new HashMap<>();

    public static void onLoad(Entity e) { if (e instanceof BotEntity b) LOADED.put(b.botName.toLowerCase(), b); }
    public static void onUnload(Entity e) { if (e instanceof BotEntity b) LOADED.remove(b.botName.toLowerCase(), b); }

    public static Collection<BotEntity> all() {
        LOADED.values().removeIf(b -> b.isRemoved() && b.getRemovalReason() != null && b.getRemovalReason().shouldDestroy());
        return LOADED.values();
    }

    public static BotEntity get(String name) {
        BotEntity b = LOADED.get(name.toLowerCase());
        return b != null && !b.isRemoved() ? b : null;
    }

    public static int countOwnedBy(UUID owner) {
        int n = 0;
        for (BotEntity b : all()) if (owner.equals(b.owner) && !b.isRemoved()) n++;
        return n;
    }

    public static String playerTeam(UUID id) { return PLAYER_TEAMS.getOrDefault(id, ""); }
    public static void setPlayerTeam(UUID id, String team) { if (team == null || team.isEmpty()) PLAYER_TEAMS.remove(id); else PLAYER_TEAMS.put(id, team.toLowerCase()); }

    /** Make a bot. Returns the bot, or throws with a friendly reason. */
    public static BotEntity summon(ServerWorld world, Vec3d at, float yaw, String name, BotDifficulty d, ServerPlayerEntity by) {
        if (!NAME.matcher(name).matches()) throw new IllegalArgumentException("Names are 1-16 letters, numbers or _");
        if (get(name) != null) throw new IllegalArgumentException("There is already a bot called " + name);
        if (all().size() >= Config.I.botLimitTotal) throw new IllegalArgumentException("The server bot limit (" + Config.I.botLimitTotal + ") is reached");
        if (by != null && !fun.kuzeyarcade.fracture.Msg.isOp(by)) {
            if (!Config.I.botsEnabled) throw new IllegalArgumentException("Bots are turned off on this server");
            if (!Config.I.botsForEveryone) throw new IllegalArgumentException("Only operators can summon bots here");
            if (countOwnedBy(by.getUuid()) >= Config.I.botLimitPerPlayer) throw new IllegalArgumentException("You can only have " + Config.I.botLimitPerPlayer + " bots");
        }
        BotEntity b = ModEntities.BOT.create(world, SpawnReason.COMMAND);
        if (b == null) throw new IllegalArgumentException("Could not create the bot");
        b.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        b.setHeadYaw(yaw);
        b.setBotName(name);
        b.applyDifficulty(d, true);
        if (by != null) b.owner = by.getUuid();
        world.spawnEntity(b);
        LOADED.put(name.toLowerCase(), b);
        world.spawnParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + 1, at.z, 40, 0.3, 0.8, 0.3, 0.1);
        world.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_BEACON_POWER_SELECT, SoundCategory.NEUTRAL, 1f, 1.6f);
        if (by != null) { Data.I.stats(by.getUuid(), by.getName().getString()).botsSummoned++; fun.kuzeyarcade.fracture.smp.Economy.progress(by, "summon", 1); }
        return b;
    }

    /** Guards from Portal Stasis: on your side, attack your target, vanish later. */
    public static BotEntity spawnGuard(ServerWorld world, ServerPlayerEntity owner, LivingEntity target, Vec3d at, int i) {
        String name = uniqueName("Guard");
        BotEntity b = ModEntities.BOT.create(world, SpawnReason.MOB_SUMMONED);
        if (b == null) return null;
        b.refreshPositionAndAngles(at.x, at.y, at.z, owner.getYaw(), 0);
        b.setBotName(name);
        b.applyDifficulty(BotDifficulty.HARD, true);
        b.weapon = "netherite_sword"; b.armor = "netherite"; b.equipGear();
        b.setSkin("fracture_knight");
        b.owner = owner.getUuid();
        b.mode = BotMode.ATTACK;
        b.attackTarget = target.getUuid();
        b.setTarget(target);
        world.spawnEntity(b);
        LOADED.put(name.toLowerCase(), b);
        world.spawnParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + 1, at.z, 30, 0.3, 0.8, 0.3, 0.1);
        return b;
    }

    public static String uniqueName(String base) {
        base = base.replaceAll("[^A-Za-z0-9_]", "");
        if (base.isEmpty()) base = "Bot";
        if (base.length() > 13) base = base.substring(0, 13);
        for (int i = 1; i < 1000; i++) {
            String n = base + i;
            if (get(n) == null) return n;
        }
        return base + new Random().nextInt(999);
    }

    public static boolean remove(String name) {
        BotEntity b = get(name);
        if (b == null) return false;
        if (b.getEntityWorld() instanceof ServerWorld w)
            w.spawnParticles(ParticleTypes.POOF, b.getX(), b.getY() + 1, b.getZ(), 15, 0.3, 0.6, 0.3, 0.02);
        b.discard();
        LOADED.remove(name.toLowerCase());
        return true;
    }

    public static int removeAll() {
        int n = 0;
        for (BotEntity b : new ArrayList<>(all())) { b.discard(); n++; }
        LOADED.clear();
        return n;
    }

    public static BlockPos feet(ServerPlayerEntity p) { return p.getBlockPos(); }

    public static void tick(MinecraftServer server) {
        BuildTask.tickAll();
    }
}
