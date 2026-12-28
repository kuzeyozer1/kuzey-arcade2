package fun.kuzeyarcade.fracture.orbital;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.bot.BotEntity;
import fun.kuzeyarcade.fracture.bot.BotManager;
import fun.kuzeyarcade.fracture.ModEntities;
import fun.kuzeyarcade.fracture.bot.VoidStalkerEntity;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.NetherPortalBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.entity.vehicle.TntMinecartEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.PositionFlag;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.*;

/**
 * Runs every orbital strike. Strikes are small "tasks" that tick each server tick,
 * so nothing freezes the server, and every explosion is ours to control (block damage on/off, TNT cap).
 */
public final class OrbitalManager {
    private OrbitalManager() {}

    /** Mobs the Mob Cannon can drop. */
    public static final Map<String, EntityType<? extends MobEntity>> MOBS = new LinkedHashMap<>();
    static {
        MOBS.put("zombie", EntityType.ZOMBIE);
        MOBS.put("skeleton", EntityType.SKELETON);
        MOBS.put("creeper", EntityType.CREEPER);
        MOBS.put("spider", EntityType.SPIDER);
        MOBS.put("blaze", EntityType.BLAZE);
        MOBS.put("vindicator", EntityType.VINDICATOR);
        MOBS.put("piglin_brute", EntityType.PIGLIN_BRUTE);
        MOBS.put("ravager", EntityType.RAVAGER);
        MOBS.put("warden", EntityType.WARDEN);
    }

    interface Task { /** @return true when finished */ boolean tick(); }

    private static final List<Task> TASKS = new ArrayList<>();
    private static final List<Task> ADD = new ArrayList<>();

    public static void tick(MinecraftServer server) {
        if (!ADD.isEmpty()) { TASKS.addAll(ADD); ADD.clear(); }
        TASKS.removeIf(t -> {
            try { return t.tick(); }
            catch (Exception e) { fun.kuzeyarcade.fracture.FractureSMP.LOG.error("Orbital task failed", e); return true; }
        });
    }

    public static int activeStrikes() { return TASKS.size(); }

    static void add(Task t) { ADD.add(t); }

    // ------------------------------------------------------------------ firing

    /**
     * Fire a cannon. Checks rules, cooldown and spawn protection, then starts the lock-on.
     * @return null if fired, or a reason it could not fire.
     */
    /** Places where strikes don't break blocks for a while (story mode cutscenes): x, z, radius, until (ms). */
    public static final List<double[]> SAFE = new ArrayList<>();
    public static void safeZone(double x, double z, double r, int seconds) { SAFE.add(new double[]{x, z, r, System.currentTimeMillis() + seconds * 1000L}); }
    static boolean blocks(double x, double z) {
        if (!Config.I.orbitalBlockDamage) return false;
        long now = System.currentTimeMillis();
        SAFE.removeIf(a -> a[3] < now);
        for (double[] a : SAFE) if ((x - a[0]) * (x - a[0]) + (z - a[1]) * (z - a[1]) < a[2] * a[2]) return false;
        return true;
    }

    public static String fire(ServerPlayerEntity shooter, OrbitalType type, OrbitalSettings s, Vec3d target, LivingEntity targetEntity, boolean force) {
        return fire(shooter.getEntityWorld(), shooter, type, s, target, targetEntity, force);
    }

    /** shooter may be null for console / command-block strikes (always forced). */
    public static String fire(ServerWorld world, ServerPlayerEntity shooter, OrbitalType type, OrbitalSettings s, Vec3d target, LivingEntity targetEntity, boolean force) {
        if (shooter == null) force = true;
        Config c = Config.I;
        boolean op = shooter == null || Msg.isOp(shooter);
        if (!force) {
            if (!c.orbitalsEnabled) return "Orbitals are turned off on this server.";
            boolean wars = fun.kuzeyarcade.fracture.smp.Modes.on(fun.kuzeyarcade.fracture.smp.Modes.Mode.ORBITAL_WARS);
            if (!c.orbitalsForEveryone && !op && !wars) return "Only operators can fire orbitals here.";
            long now = System.currentTimeMillis();
            Long last = Data.I.lastStrike.get(shooter.getUuidAsString());
            long cdMs = c.orbitalCooldownSeconds * (wars ? 500L : 1000L);
            if (!op && last != null && now - last < cdMs) {
                return "Cannon recharging: " + ((cdMs - (now - last)) / 1000 + 1) + "s left.";
            }
            if (!op && c.spawnProtectionRadius > 0 && world.getRegistryKey() == World.OVERWORLD) {
                BlockPos sp = world.getSpawnPoint().getPos();
                if (target.squaredDistanceTo(sp.getX(), target.y, sp.getZ()) < (double) c.spawnProtectionRadius * c.spawnProtectionRadius)
                    return "Spawn is protected from orbitals.";
            }
            if (type == OrbitalType.MOB && s.mob.equals("warden") && c.wardenNeedsOp && !op) return "Only operators can drop wardens.";
            Data.I.lastStrike.put(shooter.getUuidAsString(), now);
        }
        if (shooter != null) { Data.I.stats(shooter.getUuid(), shooter.getName().getString()).strikes++; fun.kuzeyarcade.fracture.smp.Economy.progress(shooter, "strike", 1); fun.kuzeyarcade.fracture.smp.Economy.checkAchievements(shooter); }

        // targets for cannons that hunt someone
        if (targetEntity == null && (type == OrbitalType.VOID_PEARL || type == OrbitalType.MOB || type == OrbitalType.STASIS)) {
            targetEntity = nearestTarget(world, target, shooter, 24);
        }
        if (type == OrbitalType.STASIS) {
            if (targetEntity == null) return "Portal Stasis needs a player or mob to hook.";
            if (shooter == null) return "Portal Stasis needs a player to pull the target to.";
            add(new StasisTask(shooter, targetEntity, s.copy()));
            return null;
        }
        if (type == OrbitalType.PEARL_360) {
            if (shooter == null) return "The 360 Pearl Cannon needs a player to throw.";
            add(new Pearl360Task(shooter, target));
            return null;
        }
        Vec3d ground = surface(world, target);
        add(new LockOn(world, ground, shooter, type, s.copy(), targetEntity));
        return null;
    }

    static LivingEntity nearestTarget(ServerWorld world, Vec3d at, Entity shooter, double r) {
        LivingEntity best = null;
        double bestD = r * r;
        for (PlayerEntity p : world.getPlayers()) {
            if (p == shooter || p.isSpectator() || p.isCreative() || !p.isAlive()) continue;
            double d = p.squaredDistanceTo(at);
            if (d < bestD) { bestD = d; best = p; }
        }
        if (best != null) return best;
        // no player close by: take the nearest mob or bot that isn't the shooter's own
        for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, new net.minecraft.util.math.Box(at, at).expand(r),
                e -> e.isAlive() && e != shooter && !(e instanceof PlayerEntity) && !(e instanceof net.minecraft.entity.decoration.ArmorStandEntity)
                    && !(e instanceof fun.kuzeyarcade.fracture.bot.VoidStalkerEntity)
                    && !(e instanceof fun.kuzeyarcade.fracture.bot.BotEntity b && shooter != null && shooter.getUuid().equals(b.owner)))) {
            double d = e.squaredDistanceTo(at);
            if (d < bestD) { bestD = d; best = e; }
        }
        return best;
    }

    static Vec3d surface(ServerWorld world, Vec3d at) {
        int x = MathHelper.floor(at.x), z = MathHelper.floor(at.z);
        int top = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        // aimed at a cave/roof? stay where the shooter aimed if that is lower than the top
        double y = Math.min(top, at.y + 1);
        if (y < world.getBottomY()) y = top;
        return new Vec3d(x + 0.5, y, z + 0.5);
    }

    static int skyY(ServerWorld world, Vec3d ground, int above) {
        int maxY = world.getTopYInclusive() - 2;
        return (int) Math.min(maxY, ground.y + above);
    }

    // ------------------------------------------------------------------ visuals

    static final DustParticleEffect RED = new DustParticleEffect(0xFF3344, 1.6f);
    static final DustParticleEffect PURPLE = new DustParticleEffect(0xB04CFF, 1.4f);

    static void beam(ServerWorld w, Vec3d g, int height, boolean dense) {
        for (int y = 0; y < height; y += dense ? 1 : 2) {
            w.spawnParticles(ParticleTypes.END_ROD, true, false, g.x, g.y + y, g.z, 1, 0.05, 0.3, 0.05, 0.0);
        }
        w.spawnParticles(ParticleTypes.ELECTRIC_SPARK, true, false, g.x, g.y + 0.2, g.z, 6, 0.4, 0.1, 0.4, 0.2);
    }

    static void ring(ServerWorld w, Vec3d g, double r, DustParticleEffect color) {
        int n = Math.max(16, (int) (r * 6));
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            w.spawnParticles(color, true, false, g.x + Math.cos(a) * r, g.y + 0.15, g.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    static void sound(ServerWorld w, Vec3d at, net.minecraft.sound.SoundEvent s, float vol, float pitch) {
        w.playSound(null, at.x, at.y, at.z, s, SoundCategory.HOSTILE, vol, pitch);
    }

    static void warnNearby(ServerWorld w, Vec3d at, String what) {
        for (ServerPlayerEntity p : w.getPlayers()) {
            if (p.squaredDistanceTo(at) < 80 * 80)
                Msg.bar(p, Text.literal("⚠ " + what + " INCOMING ⚠").formatted(Formatting.RED, Formatting.BOLD));
        }
    }

    // ------------------------------------------------------------------ explosives we control

    /** A TNT or TNT minecart we blow up ourselves when it lands. */
    static final class Bomb {
        final Entity e; final float power; final boolean blocks; final int maxAge; int groundTicks; int age;
        final int delay;
        Bomb(Entity e, float power, boolean blocks, int maxAge, int delay) { this.e = e; this.power = power; this.blocks = blocks; this.maxAge = maxAge; this.delay = delay; }
    }

    static final class BombTask implements Task {
        final ServerWorld w; final List<Bomb> bombs = new ArrayList<>(); final Entity owner;
        BombTask(ServerWorld w, Entity owner) { this.w = w; this.owner = owner; }
        void add(Bomb b) { bombs.add(b); }
        @Override public boolean tick() {
            Iterator<Bomb> it = bombs.iterator();
            int explodedThisTick = 0;
            while (it.hasNext()) {
                Bomb b = it.next();
                b.age++;
                if (b.e.isRemoved()) { it.remove(); continue; }
                boolean landed = b.e.isOnGround() || b.e.isTouchingWater() || b.e.getVelocity().y > -0.05 && b.age > 6;
                if (landed) b.groundTicks++;
                if ((b.groundTicks > b.delay || b.age > b.maxAge) && explodedThisTick < 24) {
                    Vec3d p = b.e.getEntityPos();
                    b.e.discard();
                    w.createExplosion(owner, p.x, p.y + 0.1, p.z, b.power, b.blocks ? World.ExplosionSourceType.TNT : World.ExplosionSourceType.NONE);
                    explodedThisTick++;
                    it.remove();
                }
            }
            return bombs.isEmpty();
        }
    }

    static TntEntity tnt(ServerWorld w, double x, double y, double z, Vec3d vel, LivingEntity owner) {
        TntEntity t = new TntEntity(w, x, y, z, owner);
        t.setFuse(400); // we explode it ourselves
        t.setVelocity(vel);
        w.spawnEntity(t);
        return t;
    }

    // ------------------------------------------------------------------ lock-on then strike

    static final class LockOn implements Task {
        final ServerWorld w; final Vec3d g; final ServerPlayerEntity shooter; final OrbitalType type; final OrbitalSettings s; final LivingEntity target;
        int t = 0; static final int WARMUP = 40;
        LockOn(ServerWorld w, Vec3d g, ServerPlayerEntity shooter, OrbitalType type, OrbitalSettings s, LivingEntity target) {
            this.w = w; this.g = g; this.shooter = shooter; this.type = type; this.s = s; this.target = target;
        }
        @Override public boolean tick() {
            if (t == 0) {
                sound(w, g, SoundEvents.BLOCK_BEACON_ACTIVATE, 4f, 0.6f);
                sound(w, shooter == null ? g : shooter.getEntityPos(), SoundEvents.BLOCK_RESPAWN_ANCHOR_CHARGE, 1f, 1.4f);
                warnNearby(w, g, type == OrbitalType.MOB ? "MOB DROP" : type == OrbitalType.VOID_PEARL ? "VOID WAVE" : type == OrbitalType.PORTAL ? "PORTAL BARRAGE" : "ORBITAL STRIKE");
            }
            Vec3d at = (type == OrbitalType.VOID_PEARL || type == OrbitalType.MOB) && target != null && target.isAlive() ? target.getEntityPos() : g;
            if (t % 2 == 0) {
                beam(w, at, 60, t > WARMUP - 10);
                double r = type == OrbitalType.RADAR ? s.radarRadius : type == OrbitalType.ORBITAL && s.shot.equals("NUKE") ? 4 + s.nukeRings * 3 : 3;
                ring(w, at, r * (1 - t / (double) WARMUP * 0.15), type == OrbitalType.VOID_PEARL ? PURPLE : RED);
            }
            if (t % 10 == 0) sound(w, at, SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 2f, 0.5f + t / 40f);
            if (++t < WARMUP) return false;
            sound(w, at, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 6f, 0.7f);
            Vec3d hit = surface(w, at);
            switch (type) {
                case ORBITAL -> { if (s.shot.equals("STAB")) add(new StabTask(w, hit, shooter, s.stabDepth)); else nuke(w, hit, shooter, s.nukeRings); }
                case RADAR -> radar(w, hit, shooter, RadarPattern.parse(s.radarPattern), s.radarRadius);
                case MOB -> mobDrop(w, hit, shooter, s, target);
                case VOID_PEARL -> voidWave(w, hit, shooter, s.expanded, target);
                case PORTAL -> add(new PortalBarrageTask(w, hit, shooter, s));
                default -> {}
            }
            return true;
        }
    }

    // ---- Stab: one TNT after another down the same hole, drilling deep.
    // Each TNT is dropped a few blocks above the current bottom of the hole and blown up there by us,
    // so the blast of one TNT can never throw the next one out of the hole (that made stabs only 2 blocks deep).
    static final class StabTask implements Task {
        final ServerWorld w; final Vec3d g; final ServerPlayerEntity owner; final int count; int spawned = 0, t = 0;
        final int x, z; TntEntity cur; int curAge;
        StabTask(ServerWorld w, Vec3d g, ServerPlayerEntity owner, int depth) {
            this.w = w; this.g = g; this.owner = owner;
            this.count = Math.min(depth, Config.I.maxTntPerStrike);
            this.x = MathHelper.floor(g.x); this.z = MathHelper.floor(g.z);
        }
        /** The first block that is not air (or water/lava) going down this column from the top of the hole. */
        int bottom() {
            int y = (int) Math.min(w.getTopYInclusive(), Math.floor(g.y) + 1);
            BlockPos.Mutable m = new BlockPos.Mutable(x, y, z);
            while (m.getY() > w.getBottomY() && (w.getBlockState(m).isAir() || !w.getFluidState(m).isEmpty() || w.getBlockState(m).getCollisionShape(w, m).isEmpty())) m.move(0, -1, 0);
            return m.getY();
        }
        /** Breaks the 3x3 column around the hole's bottom (not bedrock or other unbreakable blocks). */
        void widen(int by) {
            BlockPos.Mutable m = new BlockPos.Mutable();
            for (int dy = -1; dy <= 2; dy++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                m.set(x + dx, by + dy, z + dz);
                net.minecraft.block.BlockState st = w.getBlockState(m);
                if (st.isAir()) continue;
                // the Nether's bedrock floor can be broken by a stab: under it is the Underworld
                boolean netherFloor = w.getRegistryKey() == World.NETHER && st.isOf(net.minecraft.block.Blocks.BEDROCK) && m.getY() < w.getBottomY() + 6 && blocks(x, z);
                if (netherFloor) { w.setBlockState(m, net.minecraft.block.Blocks.AIR.getDefaultState()); continue; }
                if (st.getHardness(w, m) < 0 || st.getBlock().getBlastResistance() > 100) continue;
                w.breakBlock(m, w.random.nextInt(4) == 0, owner);
            }
        }
        @Override public boolean tick() {
            t++;
            if (cur != null) {
                curAge++;
                if (cur.isRemoved()) cur = null;
                else {
                    // keep it in the middle of the hole while it falls
                    cur.setPosition(x + 0.5, cur.getY(), z + 0.5);
                    int by = bottom();
                    if (curAge >= 8 || cur.getY() <= by + 1.2 || cur.isOnGround()) {
                        cur.discard();
                        boolean b = blocks(x, z);
                        w.createExplosion(owner, x + 0.5, by - 0.2, z + 0.5, 5f, b ? World.ExplosionSourceType.TNT : World.ExplosionSourceType.NONE);
                        if (b) widen(by); // make the hole 3 blocks wide, so you can see (and fall down) it
                        w.spawnParticles(ParticleTypes.END_ROD, true, false, x + 0.5, by + 1, z + 0.5, 8, 0.2, 1.5, 0.2, 0.05);
                        cur = null;
                    }
                }
                return false;
            }
            if (spawned >= count) return true;
            if (t % 2 != 0) return false;
            int by = bottom();
            if (by <= w.getBottomY() + 1) { // drilled to the bottom of the world
                if (w.getRegistryKey() == World.NETHER && blocks(x, z)) widen(w.getBottomY() + 1);
                return true;
            }
            double y = Math.min(skyY(w, g, 30), by + 6);
            cur = tnt(w, x + 0.5, y, z + 0.5, new Vec3d(0, -1.6, 0), owner);
            curAge = 0;
            beam(w, new Vec3d(x + 0.5, by + 1, z + 0.5), (int) (g.y - by) + 30, false);
            spawned++;
            return false;
        }
    }

    // ---- Nuke: rings of TNT that fall from the sky.
    static void nuke(ServerWorld w, Vec3d g, ServerPlayerEntity owner, int rings) {
        List<Vec3d> pts = new ArrayList<>();
        pts.add(Vec3d.ZERO);
        for (int r = 1; r <= rings; r++) {
            double rad = r * 3.2;
            int n = 6 * r;
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n + r * 0.4;
                pts.add(new Vec3d(Math.cos(a) * rad, 0, Math.sin(a) * rad));
            }
        }
        dropPattern(w, g, owner, RadarPattern.thin(pts, Config.I.maxTntPerStrike), 40);
    }

    static void radar(ServerWorld w, Vec3d g, ServerPlayerEntity owner, RadarPattern p, int radius) {
        if (p == null) p = RadarPattern.RINGS;
        dropPattern(w, g, owner, p.points(radius, Config.I.maxTntPerStrike), 36);
    }

    static void dropPattern(ServerWorld w, Vec3d g, ServerPlayerEntity owner, List<Vec3d> pts, int height) {
        BombTask bombs = new BombTask(w, owner);
        Random rnd = new Random();
        double y = skyY(w, g, height);
        for (Vec3d p : pts) {
            TntEntity e = tnt(w, g.x + p.x, y + rnd.nextDouble() * 6, g.z + p.z, new Vec3d(0, -1.6, 0), owner);
            bombs.add(new Bomb(e, 4f, blocks(g.x, g.z), 260, 2 + rnd.nextInt(12)));
        }
        add(bombs);
    }

    // ---- Mob cannon
    static void mobDrop(ServerWorld w, Vec3d g, ServerPlayerEntity owner, OrbitalSettings s, LivingEntity target) {
        EntityType<? extends MobEntity> type = MOBS.getOrDefault(s.mob, EntityType.ZOMBIE);
        int n = type == EntityType.WARDEN ? Math.min(2, s.mobCount) : s.mobCount;
        Random rnd = new Random();
        for (int i = 0; i < n; i++) {
            MobEntity m = type.create(w, SpawnReason.MOB_SUMMONED);
            if (m == null) continue;
            double a = rnd.nextDouble() * Math.PI * 2, r = 1 + rnd.nextDouble() * 4;
            m.refreshPositionAndAngles(g.x + Math.cos(a) * r, skyY(w, g, 18), g.z + Math.sin(a) * r, rnd.nextFloat() * 360, 0);
            m.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 120, 0, false, false));
            m.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 120, 2, false, false));
            m.addCommandTag("fracture_summoned");
            if (target != null && target != owner) m.setTarget(target);
            w.spawnEntity(m);
            Summons.track(m, 20 * 120);
            w.spawnParticles(ParticleTypes.CLOUD, m.getX(), m.getY(), m.getZ(), 10, 0.3, 0.3, 0.3, 0.05);
        }
        sound(w, g, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 3f, 1.4f);
    }

    // ---- Void pearl cannon
    static void voidWave(ServerWorld w, Vec3d g, ServerPlayerEntity owner, boolean expanded, LivingEntity target) {
        int n = expanded ? 9 : 4;
        for (int i = 0; i < n; i++) {
            VoidStalkerEntity v = ModEntities.VOID_STALKER.create(w, SpawnReason.MOB_SUMMONED);
            if (v == null) continue;
            double a = i * Math.PI * 2 / n;
            double r = expanded ? 8 : 6;
            Vec3d center = target != null ? target.getEntityPos() : g;
            Vec3d spot = surface(w, new Vec3d(center.x + Math.cos(a) * r, center.y + 3, center.z + Math.sin(a) * r));
            v.refreshPositionAndAngles(spot.x, spot.y, spot.z, (float) Math.toDegrees(a) + 90, 0);
            v.setHunted(target, owner);
            v.setHome(g);
            v.setPersistent();
            w.spawnEntity(v);
            Summons.track(v, 20 * 45);
            w.spawnParticles(ParticleTypes.REVERSE_PORTAL, spot.x, spot.y + 1, spot.z, 40, 0.4, 1, 0.4, 0.2);
        }
        sound(w, g, SoundEvents.ENTITY_ENDERMAN_TELEPORT, 3f, 0.5f);
        if (target instanceof ServerPlayerEntity tp) Msg.toast(tp, "☠ Void Stalkers", "Something is hunting you...", "minecraft:ender_eye");
    }

    // ---- 360 pearl cannon
    static final class Pearl360Task implements Task {
        final ServerPlayerEntity p; final Vec3d target; int t = 0;
        Pearl360Task(ServerPlayerEntity p, Vec3d target) { this.p = p; this.target = target; }
        @Override public boolean tick() {
            ServerWorld w = p.getEntityWorld();
            if (t == 0) {
                for (int i = 0; i < 24; i++) {
                    double a = i * Math.PI * 2 / 24;
                    EnderPearlEntity pearl = new EnderPearlEntity(EntityType.ENDER_PEARL, w);
                    pearl.setItem(new ItemStack(Items.ENDER_PEARL));
                    pearl.setPosition(p.getX(), p.getEyeY() - 0.2, p.getZ());
                    pearl.setVelocity(Math.cos(a) * 1.3, 0.5, Math.sin(a) * 1.3);
                    w.spawnEntity(pearl);
                    Summons.track(pearl, 14);
                }
                sound(w, p.getEntityPos(), SoundEvents.ENTITY_ENDER_PEARL_THROW, 2f, 0.6f);
            }
            if (t < 14) w.spawnParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 1, p.getZ(), 30, 0.6, 1, 0.6, 0.6);
            if (++t < 14) return false;
            Vec3d to = surface(w, target);
            w.spawnParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 1, p.getZ(), 60, 0.5, 1, 0.5, 0.3);
            p.teleport(w, to.x, to.y, to.z, Set.of(PositionFlag.Y_ROT, PositionFlag.X_ROT), p.getYaw(), p.getPitch(), false);
            p.fallDistance = 0;
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 40, 0, false, false));
            w.spawnParticles(ParticleTypes.REVERSE_PORTAL, to.x, to.y + 1, to.z, 80, 0.5, 1, 0.5, 0.4);
            sound(w, to, SoundEvents.ENTITY_ENDERMAN_TELEPORT, 2f, 0.8f);
            return true;
        }
    }

    // ---- Portals (Portal Barrage + Portal Stasis share this)
    record PlacedBlock(BlockPos pos, BlockState old) {}

    /** Builds a 4x5 obsidian frame with portal inside. facing = the way the portal faces. Returns what it replaced. */
    static List<PlacedBlock> buildPortal(ServerWorld w, BlockPos bottomCenter, Direction.Axis axis) {
        List<PlacedBlock> placed = new ArrayList<>();
        Direction right = axis == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
        BlockState portal = Blocks.NETHER_PORTAL.getDefaultState().with(NetherPortalBlock.AXIS, axis);
        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
        for (int dx = -1; dx <= 2; dx++) {
            for (int dy = 0; dy <= 4; dy++) {
                BlockPos p = bottomCenter.offset(right, dx).up(dy);
                boolean frame = dx == -1 || dx == 2 || dy == 0 || dy == 4;
                placed.add(new PlacedBlock(p, w.getBlockState(p)));
                w.setBlockState(p, frame ? Blocks.OBSIDIAN.getDefaultState() : portal, flags);
            }
        }
        return placed;
    }

    static void breakPortal(ServerWorld w, List<PlacedBlock> blocks, boolean effects) {
        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
        // portal blocks first, so nothing pops
        for (PlacedBlock b : blocks) if (w.getBlockState(b.pos).isOf(Blocks.NETHER_PORTAL)) w.setBlockState(b.pos, b.old, flags);
        for (PlacedBlock b : blocks) {
            if (w.getBlockState(b.pos).isOf(Blocks.OBSIDIAN)) {
                w.setBlockState(b.pos, b.old, flags);
                if (effects) w.spawnParticles(ParticleTypes.LARGE_SMOKE, b.pos.getX() + 0.5, b.pos.getY() + 0.5, b.pos.getZ() + 0.5, 2, 0.2, 0.2, 0.2, 0.01);
            }
        }
    }

    static final class PortalBarrageTask implements Task {
        final ServerWorld w; final Vec3d g; final ServerPlayerEntity owner; final OrbitalSettings s;
        final List<List<PlacedBlock>> portals = new ArrayList<>();
        final List<BlockPos> mouths = new ArrayList<>();
        final BombTask bombs; int t = 0, carts = 0;
        PortalBarrageTask(ServerWorld w, Vec3d g, ServerPlayerEntity owner, OrbitalSettings s) {
            this.w = w; this.g = g; this.owner = owner; this.s = s;
            this.bombs = new BombTask(w, owner);
            OrbitalManager.add(bombs);
        }
        @Override public boolean tick() {
            int n = s.portals;
            if (t == 0) {
                int y = skyY(w, g, 22);
                for (int i = 0; i < n; i++) {
                    double a = i * Math.PI * 2 / n;
                    double r = n == 1 ? 0 : 7;
                    BlockPos base = BlockPos.ofFloored(g.x + Math.cos(a) * r, y, g.z + Math.sin(a) * r);
                    Direction.Axis axis = Math.abs(Math.cos(a)) > Math.abs(Math.sin(a)) ? Direction.Axis.Z : Direction.Axis.X;
                    portals.add(buildPortal(w, base, axis));
                    mouths.add(base.up(2));
                    sound(w, Vec3d.ofCenter(base), SoundEvents.BLOCK_PORTAL_TRIGGER, 3f, 1.2f);
                }
            }
            int perPortal = Math.max(1, Math.min(10, Config.I.maxTntPerStrike / Math.max(1, n)));
            if (t > 20 && t % 8 == 0 && carts < perPortal * n) {
                for (BlockPos m : mouths) {
                    if (carts >= perPortal * n) break;
                    TntMinecartEntity cart = new TntMinecartEntity(EntityType.TNT_MINECART, w);
                    cart.refreshPositionAndAngles(m.getX() + 0.5, m.getY(), m.getZ() + 0.5, 0, 0);
                    cart.setVelocity((w.random.nextDouble() - 0.5) * 0.6, -0.4, (w.random.nextDouble() - 0.5) * 0.6);
                    cart.setPortalCooldown(400);
                    w.spawnEntity(cart);
                    bombs.add(new Bomb(cart, 3.5f, s.portalBlockDamage && Config.I.orbitalBlockDamage, 240, 3));
                    w.spawnParticles(ParticleTypes.PORTAL, m.getX() + 0.5, m.getY(), m.getZ() + 0.5, 20, 0.5, 0.5, 0.5, 0.5);
                    carts++;
                }
            }
            t++;
            boolean done = carts >= perPortal * n && t > 140;
            if (done) {
                if (s.breakPortals) for (List<PlacedBlock> p : portals) breakPortal(w, p, true);
                sound(w, g, SoundEvents.BLOCK_PORTAL_TRAVEL, 0.6f, 1.6f);
            }
            return done;
        }
    }

    // ---- Portal stasis: hook a target and come out of a portal in front of them
    static final class StasisTask implements Task {
        final ServerPlayerEntity p; final LivingEntity target; final OrbitalSettings s;
        List<PlacedBlock> portal; BlockPos base, exit; Direction face = Direction.NORTH; int t = 0;
        final List<BotEntity> guards = new ArrayList<>();
        final ServerWorld w;
        StasisTask(ServerPlayerEntity p, LivingEntity target, OrbitalSettings s) { this.p = p; this.target = target; this.s = s; this.w = p.getEntityWorld(); }
        @Override public boolean tick() {
            // the portal is always cleaned up in the world it was built in
            if (target.getEntityWorld() != w || p.getEntityWorld() != w || !target.isAlive() || p.isRemoved()) return cleanup(w);
            // nobody gets pulled into the Nether by the stasis portal
            p.setPortalCooldown(40);
            target.setPortalCooldown(40);
            for (BotEntity g : guards) g.setPortalCooldown(40);
            if (t == 0) {
                // a hook line of particles from you to them
                Vec3d a = p.getEyePos(), b = target.getEyePos();
                for (int i = 0; i <= 40; i++) {
                    Vec3d q = a.lerp(b, i / 40.0);
                    w.spawnParticles(PURPLE, true, false, q.x, q.y, q.z, 1, 0, 0, 0, 0);
                }
                sound(w, p.getEntityPos(), SoundEvents.ENTITY_FISHING_BOBBER_THROW, 1.5f, 0.6f);
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40, 3, false, true));
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 100, 0, false, false));
                face = target.getHorizontalFacing();
                base = target.getBlockPos().offset(face, 3);
                exit = target.getBlockPos().offset(face, 2); // step out between the portal and the target
                Direction.Axis axis = face.getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
                portal = buildPortal(w, base.down(), axis);
                sound(w, Vec3d.ofCenter(base), SoundEvents.BLOCK_PORTAL_TRIGGER, 2f, 1.5f);
                if (target instanceof ServerPlayerEntity tp) Msg.toast(tp, "◎ Portal Stasis", p.getName().getString() + " hooked you!", "minecraft:fishing_rod");
            }
            if (t == 25) {
                Vec3d out = Vec3d.ofBottomCenter(exit);
                double dx = target.getX() - out.x, dz = target.getZ() - out.z;
                float yaw = (float) (MathHelper.atan2(dz, dx) * 180 / Math.PI) - 90;
                p.teleport(w, out.x, out.y, out.z, Set.of(), yaw, 0, false);
                p.fallDistance = 0;
                w.spawnParticles(ParticleTypes.REVERSE_PORTAL, out.x, out.y + 1, out.z, 80, 0.5, 1, 0.5, 0.4);
                sound(w, out, SoundEvents.BLOCK_PORTAL_TRAVEL, 0.5f, 2f);
                if (s.stasisGuards) {
                    for (int i = 0; i < s.guardCount; i++) {
                        BotEntity g = BotManager.spawnGuard(w, p, target, open(w, out.add(Vec3d.of(face.rotateYClockwise().getVector()).multiply((i - (s.guardCount - 1) / 2.0) * 1.5))), i);
                        if (g != null) { Summons.track(g, 20 * 30); guards.add(g); g.setPortalCooldown(40); }
                    }
                }
            }
            if (++t < 110) return false;
            return cleanup(w);
        }
        /** Moves a spawn spot up until there is room for a body (max 4 blocks). */
        static Vec3d open(ServerWorld w, Vec3d at) {
            BlockPos bp = BlockPos.ofFloored(at);
            for (int i = 0; i < 4; i++) {
                if (w.getBlockState(bp).getCollisionShape(w, bp).isEmpty() && w.getBlockState(bp.up()).getCollisionShape(w, bp.up()).isEmpty())
                    return new Vec3d(at.x, bp.getY(), at.z);
                bp = bp.up();
            }
            return at;
        }
        boolean cleanup(ServerWorld w) {
            if (portal != null) breakPortal(w, portal, true);
            return true;
        }
    }
}
