package fun.kuzeyarcade.fracture.bot;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.entity.projectile.WindChargeEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.entity.projectile.thrown.SplashPotionEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The playstyles of one bot. Each playstyle is a small plan with steps, a cooldown and
 * a time limit, and harder bots aim better, wait less and fly higher.
 * Everything here uses items from the bot's {@link BotBag}, so a bot only does what its kit allows.
 */
public final class BotTactics {
    enum Fly { NONE, TAKEOFF, CLIMB, DIVE, DROP, LAND }

    final BotEntity b;
    Fly fly = Fly.NONE;
    int flyTick, flyCooldown = 60, rocketTicks;
    boolean windLaunch, secondBurst;
    ItemStack savedChest = ItemStack.EMPTY, savedMain = ItemStack.EMPTY;
    double apexY, aimX, aimZ;
    /** Where the bot is pointing while it flies (the elytra steers by where you look). */
    float yaw, pitch;

    int shieldTicks, shieldCooldown, shieldDisabled;
    int windCooldown = 40, tridentCooldown = 40, webCooldown = 60, potCooldown, buffCooldown, harmCooldown = 40, pearlCooldown, clutchCooldown;
    int webStuck, axeTicks, wtapTicks, sprintTicks;
    ItemStack beforeAxe = ItemStack.EMPTY;
    int riptideHitWindow, skyChecks;

    BotTactics(BotEntity b) { this.b = b; }

    /** /bot debug on: every playstyle move is written to the server log. */
    public static boolean debug;
    public void log(String what) { if (debug) fun.kuzeyarcade.fracture.FractureSMP.LOG.info("[bot] {} {} (y {}, hp {})", b.botName, what, String.format("%.1f", b.getY()), String.format("%.1f", b.getHealth())); }

    int d() { return b.difficulty.ordinal(); }
    BotBag bag() { return b.bag(); }
    static double pick(int d, double... v) { return v[Math.min(d, v.length - 1)]; }

    public boolean flying() { return fly != Fly.NONE; }
    public boolean steering() { return fly == Fly.CLIMB || fly == Fly.DIVE || fly == Fly.LAND || (fly == Fly.TAKEOFF && b.isGliding()); }

    void cool() {
        if (flyCooldown > 0) flyCooldown--;
        if (shieldCooldown > 0) shieldCooldown--;
        if (shieldDisabled > 0) shieldDisabled--;
        if (windCooldown > 0) windCooldown--;
        if (tridentCooldown > 0) tridentCooldown--;
        if (webCooldown > 0) webCooldown--;
        if (potCooldown > 0) potCooldown--;
        if (buffCooldown > 0) buffCooldown--;
        if (harmCooldown > 0) harmCooldown--;
        if (pearlCooldown > 0) pearlCooldown--;
        if (clutchCooldown > 0) clutchCooldown--;
        if (riptideHitWindow > 0) riptideHitWindow--;
    }

    // ================================================================ every tick, target or not

    /** Safety moves that do not need a target: water clutch, putting out fire, cutting out of webs. */
    void always(ServerWorld w) {
        cool();
        if (axeTicks > 0 && --axeTicks == 0 && !beforeAxe.isEmpty()) { b.equipStack(EquipmentSlot.MAINHAND, beforeAxe); beforeAxe = ItemStack.EMPTY; }
        waterClutch(w);
        webEscape(w);
        if (fly != Fly.NONE && b.getTarget() == null) { if (fly == Fly.CLIMB || fly == Fly.DIVE || fly == Fly.TAKEOFF) startLanding(); flight(w, null); }
    }

    // ================================================================ in a fight

    /** Runs the playstyles. Returns true when a playstyle used this tick (so normal melee waits). */
    boolean fight(ServerWorld w, LivingEntity t) {
        if (fly != Fly.NONE) { flight(w, t); return true; }
        double dist = b.distanceTo(t);
        BotBag g = bag();

        if (riptideHitWindow > 0 && dist < 3.0) { riptideHitWindow = 0; b.hit(w, t, true, false); return true; }

        if (pearlEscape(w, t, dist)) return true;
        if (potions(w, t, dist)) return true;
        if (tryTakeOff(w, t, dist)) return true;
        if (riptide(w, t, dist)) return true;
        if (throwTrident(w, t, dist)) return true;
        if (windBully(w, t, dist)) return true;
        if (cobweb(w, t, dist)) return true;
        if (shield(w, t, dist)) return true;
        return false;
    }

    // ---------------------------------------------------------------- 1 + 2: elytra mace and wind glider

    boolean tryTakeOff(ServerWorld w, LivingEntity t, double dist) {
        BotBag g = bag();
        if (flyCooldown > 0 || g.elytra.isEmpty() || g.mace.isEmpty() || !b.isOnGround() || b.isTouchingWater()) return false;
        boolean rockets = g.rockets >= 2, wind = g.wind >= 1;
        if (!rockets && !wind) return false;
        if (dist < 3.5 || dist > 28 || !b.canSee(t)) return false;
        if (++skyChecks % 5 != 0) return false; // checking the sky is not free, so only now and then (counted in thinks: busy servers think less often)
        if (!openSky(w, b.getBlockPos(), rockets ? 14 : 9)) { flyCooldown = 40; return false; }

        // wear the elytra (keep the chestplate to put back on before the smash) and hold the mace
        savedChest = b.getEquippedStack(EquipmentSlot.CHEST).copy();
        if (!savedChest.isOf(Items.ELYTRA)) b.equipStack(EquipmentSlot.CHEST, g.elytra.copy());
        savedMain = b.getMainHandStack().copy();
        b.equipStack(EquipmentSlot.MAINHAND, g.mace.copy());
        b.getNavigation().stop();
        b.clearActiveItem();
        windLaunch = !rockets;
        secondBurst = false;
        yaw = BotEntity.yawTo(b.getEntityPos(), t.getEntityPos());
        if (windLaunch) {
            g.wind--;
            windBurst(w, b.getEntityPos());
            Vec3d to = t.getEntityPos().subtract(b.getEntityPos()).multiply(1, 0, 1).normalize();
            b.setVelocity(to.x * 0.25, 1.55, to.z * 0.25);
        } else {
            b.setVelocity(b.getVelocity().x, 0.55, b.getVelocity().z);
        }
        b.velocityDirty = true;
        fly = Fly.TAKEOFF; flyTick = 0;
        log(windLaunch ? "wind launch" : "takes off with rockets");
        apexY = t.getY() + pick(d(), 9, 13, 17, 21) + b.getRandom().nextInt(4);
        return true;
    }

    void flight(ServerWorld w, LivingEntity t) {
        flyTick++;
        BotBag g = bag();
        if (rocketTicks > 0) rocketTicks--;
        // landed or touched water: the flight is over
        if (flyTick > 3 && (b.isOnGround() || b.isTouchingWater()) && fly != Fly.TAKEOFF) { endFlight(w); return; }
        if (flyTick > 260) { endFlight(w); return; }

        switch (fly) {
            case TAKEOFF -> {
                if (flyTick > 2 && !b.isOnGround() && (windLaunch ? b.getVelocity().y < 0.25 : true)) {
                    b.startGlide();
                    log("starts gliding");
                    if (!windLaunch) { fireRocket(w); fly = Fly.CLIMB; }
                    else fly = Fly.DIVE;
                    pitch = windLaunch ? 10f : -60f;
                } else if (flyTick > 12 && b.isOnGround()) endFlight(w);
            }
            case CLIMB -> {
                if (t == null) { startLanding(); return; }
                double h = horiz(t);
                yaw = BotEntity.yawTo(b.getEntityPos(), t.getEntityPos());
                // go nearly straight up when we are close, lean towards the target when far
                pitch = h > 10 ? -38f : h > 5 ? -58f : -75f;
                if (rocketTicks <= 0 && g.rockets > 0 && b.getY() < apexY) fireRocket(w);
                if (b.getY() >= apexY || flyTick > 120 || (g.rockets <= 0 && rocketTicks <= 0 && b.getVelocity().y < 0.1)) fly = Fly.DIVE;
            }
            case DIVE -> {
                if (t == null) { startLanding(); return; }
                // wind gliders can burst once more at the top to gain height (hard and insane)
                if (windLaunch && !secondBurst && d() >= 2 && g.wind >= 1 && b.getVelocity().y < 0 && b.getY() < t.getY() + 12) {
                    secondBurst = true; g.wind--; windBurst(w, b.getEntityPos());
                    b.setVelocity(b.getVelocity().add(0, 1.0, 0)); b.velocityDirty = true;
                }
                Vec3d aim = lead(t);
                double dx = aim.x - b.getX(), dz = aim.z - b.getZ(), dy = aim.y - b.getY();
                double h = Math.sqrt(dx * dx + dz * dz);
                yaw = (float) (MathHelper.atan2(dz, dx) * 180 / Math.PI) - 90f;
                pitch = (float) MathHelper.clamp(Math.toDegrees(Math.atan2(-dy, Math.max(0.5, h))), 15, 88);
                double above = b.getY() - t.getY();
                // close above them: take the elytra off and fall straight onto them
                if (above < pick(d(), 3.5, 4.5, 5.5, 6.5) && h < 2.8 || b.distanceTo(t) < 3.0) { drop(w); return; }
                if (above < 1.0 && h > 4) startLanding(); // overshot: glide down and try again later
            }
            case DROP -> {
                if (t != null) {
                    Vec3d aim = lead(t);
                    Vec3d v = b.getVelocity();
                    // steer a little while falling, like a player strafing in the air
                    double sx = MathHelper.clamp(aim.x - b.getX(), -1, 1) * 0.06, sz = MathHelper.clamp(aim.z - b.getZ(), -1, 1) * 0.06;
                    b.setVelocity(v.x * 0.9 + sx, v.y, v.z * 0.9 + sz);
                    b.getLookControl().lookAt(t, 90f, 90f);
                    if (b.distanceTo(t) <= 3.3 && b.getVelocity().y < 0) { log("MACE SMASH after falling " + (int) b.fallDistance); b.hit(w, t, true, true); restoreGear(); endFlight(w); return; }
                }
                missSafety(w);
            }
            case LAND -> {
                pitch = 18f;
                missSafety(w);
            }
            default -> {}
        }
    }

    /** Where to dive: where the target will be when we arrive, with a little aim error (more on easy). */
    Vec3d lead(LivingEntity t) {
        double ticks = MathHelper.clamp(b.distanceTo(t) / 2.2, 0, 12);
        Vec3d v = t.getVelocity();
        double err = pick(d(), 2.6, 1.6, 0.8, 0.3);
        if (flyTick % 20 == 1) { aimX = (b.getRandom().nextDouble() - 0.5) * 2 * err; aimZ = (b.getRandom().nextDouble() - 0.5) * 2 * err; }
        return new Vec3d(t.getX() + v.x * ticks + aimX, t.getY(), t.getZ() + v.z * ticks + aimZ);
    }

    void drop(ServerWorld w) {
        log("takes the elytra off and drops");
        b.stopGlide();
        restoreChest();
        fly = Fly.DROP;
        b.setVelocity(b.getVelocity().x * 0.5, Math.min(b.getVelocity().y, -0.6), b.getVelocity().z * 0.5);
        b.velocityDirty = true;
    }

    void startLanding() { if (fly != Fly.NONE && fly != Fly.DROP) fly = b.isGliding() ? Fly.LAND : Fly.DROP; }

    /** A missed smash from high up should hurt, but not kill: a real player would also clutch or pop a totem. */
    void missSafety(ServerWorld w) {
        if (b.fallDistance > 6 && groundWithin(w, 3)) {
            if (!bag().water) b.fallDistance = Math.min(b.fallDistance, 6.5);
        }
    }

    void endFlight(ServerWorld w) {
        log("lands");
        b.stopGlide();
        restoreGear();
        fly = Fly.NONE;
        flyTick = 0;
        flyCooldown = (int) pick(d(), 300, 200, 130, 90) + b.getRandom().nextInt(40);
    }

    void restoreChest() {
        if (b.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA) && !savedChest.isOf(Items.ELYTRA)) b.equipStack(EquipmentSlot.CHEST, savedChest.copy());
    }

    void restoreGear() {
        restoreChest();
        if (!savedMain.isEmpty()) { b.equipStack(EquipmentSlot.MAINHAND, savedMain.copy()); savedMain = ItemStack.EMPTY; }
    }

    void fireRocket(ServerWorld w) {
        BotBag g = bag();
        if (g.rockets <= 0) return;
        g.rockets--;
        rocketTicks = 18;
        FireworkRocketEntity r = new FireworkRocketEntity(w, new ItemStack(Items.FIREWORK_ROCKET), b);
        w.spawnEntity(r);
        w.playSound(null, b.getX(), b.getY(), b.getZ(), SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH, SoundCategory.HOSTILE, 1f, 1f);
    }

    static void windBurst(ServerWorld w, Vec3d at) {
        w.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_WIND_CHARGE_WIND_BURST.value(), SoundCategory.HOSTILE, 1f, 1f);
        w.spawnParticles(ParticleTypes.GUST_EMITTER_SMALL, at.x, at.y, at.z, 1, 0, 0, 0, 0);
    }

    double horiz(LivingEntity t) { double dx = t.getX() - b.getX(), dz = t.getZ() - b.getZ(); return Math.sqrt(dx * dx + dz * dz); }

    static boolean openSky(World w, BlockPos p, int up) {
        for (int y = 1; y <= up; y++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            if (!w.getBlockState(p.add(dx, y, dz)).getCollisionShape(w, p.add(dx, y, dz)).isEmpty()) return false;
        return true;
    }

    boolean groundWithin(World w, int n) {
        BlockPos p = b.getBlockPos();
        for (int i = 1; i <= n; i++) if (!w.getBlockState(p.down(i)).getCollisionShape(w, p.down(i)).isEmpty()) return true;
        return false;
    }

    // ---------------------------------------------------------------- 3: wind bully

    boolean windBully(ServerWorld w, LivingEntity t, double dist) {
        BotBag g = bag();
        int keep = !g.elytra.isEmpty() && !g.mace.isEmpty() && g.rockets < 2 ? 2 : 0; // gliders keep some to launch
        if (g.wind <= keep || windCooldown > 0 || dist < 3 || dist > 11 || !b.canSee(t)) return false;
        g.wind--;
        log("throws a wind charge");
        windCooldown = (int) pick(d(), 110, 75, 50, 35);
        Vec3d eye = b.getEyePos();
        Vec3d to = new Vec3d(t.getX(), t.getBodyY(0.3), t.getZ()).subtract(eye).normalize().multiply(1.6);
        WindChargeEntity wc = new WindChargeEntity(w, eye.x + to.x * 0.4, eye.y, eye.z + to.z * 0.4, to);
        wc.setOwner(b);
        w.spawnEntity(wc);
        b.swingHand(Hand.MAIN_HAND);
        w.playSound(null, b.getX(), b.getY(), b.getZ(), SoundEvents.ENTITY_WIND_CHARGE_THROW, SoundCategory.HOSTILE, 1f, 1f);
        return true;
    }

    // ---------------------------------------------------------------- 4: shield

    boolean hasShield() { return b.getOffHandStack().isOf(Items.SHIELD); }

    boolean shield(ServerWorld w, LivingEntity t, double dist) {
        if (!hasShield() || shieldDisabled > 0) { if (b.isUsingItem() && b.getActiveHand() == Hand.OFF_HAND) b.clearActiveItem(); return false; }
        boolean blocking = b.isUsingItem() && b.getActiveHand() == Hand.OFF_HAND;
        boolean shooting = t.isUsingItem() && (t.getActiveItem().isOf(Items.BOW) || t.getActiveItem().isOf(Items.CROSSBOW) || t.getActiveItem().isOf(Items.TRIDENT));
        boolean threat = shooting || (dist < 4.5 && enemyReady(t));
        if (blocking) {
            shieldTicks--;
            // the enemy just swung (their attack is not charged): drop the shield and hit back
            if (shieldTicks <= 0 || !threat) { b.clearActiveItem(); shieldCooldown = (int) pick(d(), 14, 8, 4, 2); return false; }
            b.getLookControl().lookAt(t, 40f, 40f);
            if (dist > 2.6) b.moveTo(t, 0.8);
            return true;
        }
        if (shieldCooldown > 0 || !threat) return false;
        if (b.getRandom().nextFloat() > pick(d(), 0.15, 0.4, 0.7, 0.9)) { shieldCooldown = 12; return false; }
        b.setCurrentHand(Hand.OFF_HAND);
        log("raises its shield");
        shieldTicks = (int) pick(d(), 20, 30, 40, 50) + (shooting ? 20 : 0);
        return true;
    }

    /** Is the enemy's next hit charged and ready? (Players: their attack bar is full; bots: their cooldown is over.) */
    static boolean enemyReady(LivingEntity t) {
        if (t instanceof PlayerEntity p) return p.getAttackCooldownProgress(0.5f) > 0.85f;
        if (t instanceof BotEntity o) return o.attackCooldownLeft() <= 3;
        return true;
    }

    /** Someone hit our shield with an axe: it goes down for 5 seconds, like a player's. */
    void shieldBroken(ServerWorld w) {
        b.clearActiveItem();
        log("shield broken by an axe");
        shieldDisabled = 100;
        w.playSound(null, b.getX(), b.getY(), b.getZ(), SoundEvents.ITEM_SHIELD_BREAK.value(), SoundCategory.HOSTILE, 1f, 1f);
    }

    // ---------------------------------------------------------------- 5: axe shield breaker (called just before a hit)

    /** If the target is blocking and we have an axe, swap to it so this hit breaks their shield. */
    void beforeHit(ServerWorld w, LivingEntity t) {
        BotBag g = bag();
        boolean holdsAxe = b.getMainHandStack().getItem().toString().contains("_axe");
        if (!t.isBlocking() || (g.axe.isEmpty() && !holdsAxe)) return;
        if (!holdsAxe) { beforeAxe = b.getMainHandStack().copy(); b.equipStack(EquipmentSlot.MAINHAND, g.axe.copy()); axeTicks = 8; }
        log("axes the target's shield");
        if (t instanceof PlayerEntity p) {
            ItemStack sh = p.getActiveItem();
            p.getItemCooldownManager().set(sh, 100);
            p.clearActiveItem();
        } else if (t instanceof BotEntity o) o.tactics().shieldBroken(w);
        w.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.ITEM_SHIELD_BREAK.value(), SoundCategory.HOSTILE, 1f, 1f);
    }

    // ---------------------------------------------------------------- 6: sword combo (w-tap)

    boolean combos() { return bag().combo || (d() >= 2 && b.getMainHandStack().getItem().toString().contains("_sword")); }

    /** Extra knockback for a sprint hit; also starts the short step back (the "w-tap"). */
    double knockbackFor(boolean crit) {
        if (!combos()) return 0.4;
        boolean sprint = sprintTicks >= 4;
        wtapTicks = 3;
        sprintTicks = 0;
        b.setSprinting(false);
        if (sprint) log("sprint hit (w-tap)");
        return sprint ? 0.85 : 0.5;
    }

    /** Movement for the w-tap: step back for a moment, then sprint in again. Returns a forward value, or NaN for "no change". */
    float comboForward(double dist) {
        if (!combos()) return Float.NaN;
        if (wtapTicks > 0) { wtapTicks--; return -0.2f; }
        if (dist > 1.8) { sprintTicks++; b.setSprinting(true); return 0.8f; }
        return Float.NaN;
    }

    /** Combo bots hit again as soon as the target is knocked into the air. */
    boolean airCombo(LivingEntity t) { return combos() && !t.isOnGround() && t.hurtTime > 0 && t.hurtTime < 6; }

    // ---------------------------------------------------------------- 7: trident

    boolean throwTrident(ServerWorld w, LivingEntity t, double dist) {
        BotBag g = bag();
        if (g.trident.isEmpty() || g.riptide || tridentCooldown > 0 || dist < 6.5 || dist > 24 || !b.canSee(t)) return false;
        tridentCooldown = (int) pick(d(), 110, 80, 55, 40);
        log("throws a trident");
        TridentEntity tr = new TridentEntity(w, b, new ItemStack(Items.TRIDENT)); // a plain copy: the bot keeps its own
        tr.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
        double dx = t.getX() - b.getX(), dz = t.getZ() - b.getZ();
        double h = Math.sqrt(dx * dx + dz * dz);
        double dy = t.getBodyY(0.4) - tr.getY() + h * 0.12;
        tr.setVelocity(dx, dy, dz, 2.5f, (float) pick(d(), 8, 5, 2.5, 1));
        w.spawnEntity(tr);
        b.swingHand(Hand.MAIN_HAND);
        w.playSound(null, b.getX(), b.getY(), b.getZ(), SoundEvents.ITEM_TRIDENT_THROW.value(), SoundCategory.HOSTILE, 1f, 1f);
        return true;
    }

    boolean riptide(ServerWorld w, LivingEntity t, double dist) {
        BotBag g = bag();
        if (!g.riptide || tridentCooldown > 0 || dist < 4 || dist > 22 || !b.isTouchingWaterOrRain()) return false;
        tridentCooldown = (int) pick(d(), 90, 60, 45, 30);
        Vec3d to = t.getEyePos().subtract(b.getEntityPos()).normalize();
        b.startRiptide(g.trident, to.multiply(2.4).add(0, 0.25, 0));
        riptideHitWindow = 20;
        log("riptides");
        w.playSound(null, b.getX(), b.getY(), b.getZ(), SoundEvents.ITEM_TRIDENT_RIPTIDE_3.value(), SoundCategory.HOSTILE, 1f, 1f);
        return true;
    }

    // ---------------------------------------------------------------- 8: potions

    boolean potions(ServerWorld w, LivingEntity t, double dist) {
        BotBag g = bag();
        // heal when low (keep the enemy at a little distance if we can)
        // a pearl-escape bot with a pearl ready waits until it has pearled away before healing
        boolean pearlFirst = g.pearls > 0 && pearlCooldown <= 0 && dist < 6 && b.getHealth() > b.getMaxHealth() * 0.15f;
        if (!g.heals.isEmpty() && potCooldown <= 0 && !pearlFirst && b.getHealth() < b.getMaxHealth() * 0.45f) {
            log("splashes a healing potion");
            splashSelf(w, g.heals.poll());
            potCooldown = (int) pick(d(), 70, 45, 28, 18);
            return true;
        }
        // strength, speed and the rest at the start of a fight, if the bot does not have them yet
        if (!g.buffs.isEmpty() && buffCooldown <= 0 && dist < 20) {
            ItemStack p = g.buffs.peek();
            if (!hasAll(p)) { log("splashes a buff potion"); splashSelf(w, g.buffs.poll()); buffCooldown = 20; return true; }
            g.buffs.poll(); // already have it: skip this one
        }
        // bad potions go at the enemy
        if (!g.harms.isEmpty() && harmCooldown <= 0 && dist > 2.5 && dist < 9 && b.canSee(t)) {
            log("throws a bad potion");
            SplashPotionEntity e = new SplashPotionEntity(w, b, g.harms.poll());
            double dx = t.getX() - b.getX(), dz = t.getZ() - b.getZ();
            e.setVelocity(dx, t.getBodyY(0.3) - e.getY() + Math.sqrt(dx * dx + dz * dz) * 0.2, dz, 0.75f, (float) pick(d(), 6, 3, 1.5, 0.5));
            w.spawnEntity(e);
            b.swingHand(Hand.MAIN_HAND);
            w.playSound(null, b.getX(), b.getY(), b.getZ(), SoundEvents.ENTITY_SPLASH_POTION_THROW, SoundCategory.HOSTILE, 0.8f, 1f);
            harmCooldown = (int) pick(d(), 160, 110, 80, 60);
            return true;
        }
        return false;
    }

    boolean hasAll(ItemStack pot) {
        PotionContentsComponent pc = pot.get(DataComponentTypes.POTION_CONTENTS);
        if (pc == null) return true;
        for (StatusEffectInstance e : pc.getEffects()) if (!b.hasStatusEffect(e.getEffectType())) return false;
        return true;
    }

    void splashSelf(ServerWorld w, ItemStack pot) {
        if (pot == null) return;
        // throw it straight down at our own feet, like a player pot-healing
        SplashPotionEntity e = new SplashPotionEntity(w, b, pot);
        e.setVelocity(0, -1, 0, 0.6f, 0f);
        w.spawnEntity(e);
        b.swingHand(Hand.MAIN_HAND);
        w.playSound(null, b.getX(), b.getY(), b.getZ(), SoundEvents.ENTITY_SPLASH_POTION_THROW, SoundCategory.HOSTILE, 0.8f, 1f);
    }

    // ---------------------------------------------------------------- 9: cobweb trap and escape

    boolean cobweb(ServerWorld w, LivingEntity t, double dist) {
        BotBag g = bag();
        if (g.webs <= 0 || webCooldown > 0 || dist > 3.2 || !t.isOnGround()) return false;
        BlockPos at = t.getBlockPos();
        if (!w.getBlockState(at).isAir() || w.getBlockState(at.down()).isAir()) { webCooldown = 10; return false; }
        if (b.getRandom().nextFloat() > pick(d(), 0.3, 0.5, 0.75, 0.95)) { webCooldown = 40; return false; }
        g.webs--;
        log("cobwebs the target");
        TempBlocks.place(w, at, Blocks.COBWEB.getDefaultState(), 120);
        b.swingHand(Hand.MAIN_HAND);
        w.playSound(null, at, SoundEvents.BLOCK_WOOL_PLACE, SoundCategory.HOSTILE, 1f, 0.8f);
        webCooldown = (int) pick(d(), 260, 180, 130, 90);
        return true;
    }

    void webEscape(ServerWorld w) {
        BlockPos p = b.getBlockPos();
        BlockPos hit = w.getBlockState(p).isOf(Blocks.COBWEB) ? p : w.getBlockState(p.up()).isOf(Blocks.COBWEB) ? p.up() : null;
        if (hit == null) { webStuck = 0; return; }
        if (++webStuck >= pick(d(), 40, 24, 14, 8)) {
            // cut through it with the sword, like a player would
            b.swingHand(Hand.MAIN_HAND);
            log("cuts out of a cobweb");
            TempBlocks.forget(w, hit);
            w.breakBlock(hit, false, b);
            webStuck = 0;
        }
    }

    // ---------------------------------------------------------------- 10: water clutch

    void waterClutch(ServerWorld w) {
        if (!bag().water || clutchCooldown > 0 || w.getRegistryKey() == World.NETHER) return;
        // on fire: put it out
        if (b.isOnFire() && b.isOnGround() && !b.isTouchingWater() && w.getBlockState(b.getBlockPos()).isAir()) {
            log("puts out fire with water");
            TempBlocks.place(w, b.getBlockPos(), Blocks.WATER.getDefaultState(), 25);
            w.playSound(null, b.getBlockPos(), SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.HOSTILE, 1f, 1f);
            clutchCooldown = 60;
            return;
        }
        // falling far: place water just above the ground before we land
        if (b.isGliding() || b.getVelocity().y > -0.5 || b.fallDistance < 5) return;
        BlockPos p = b.getBlockPos();
        double fall = -b.getVelocity().y;
        int look = (int) Math.ceil(fall * 2) + 2;
        for (int i = 1; i <= look; i++) {
            BlockPos below = p.down(i);
            BlockState s = w.getBlockState(below);
            if (s.getCollisionShape(w, below).isEmpty()) continue;
            BlockPos water = below.up();
            if (i <= Math.max(2, fall * 1.5) && w.getBlockState(water).isAir()) {
                log("water clutch");
                b.lookDown();
                TempBlocks.place(w, water, Blocks.WATER.getDefaultState(), 20);
                w.playSound(null, water, SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.HOSTILE, 1f, 1f);
                clutchCooldown = 40;
            }
            return;
        }
    }

    // ---------------------------------------------------------------- 11: pearl escape

    boolean pearlEscape(ServerWorld w, LivingEntity t, double dist) {
        BotBag g = bag();
        if (g.pearls <= 0 || pearlCooldown > 0 || dist > 6 || b.getHealth() > b.getMaxHealth() * 0.3f) return false;
        if (b.gapples <= 0 && g.heals.isEmpty()) return false; // only run if we can heal afterwards
        g.pearls--;
        log("pearls away to heal");
        potCooldown = Math.max(potCooldown, 22); // heal once the pearl has landed, not in the enemy's face
        pearlCooldown = (int) pick(d(), 400, 300, 240, 200);
        Vec3d away = b.getEntityPos().subtract(t.getEntityPos()).multiply(1, 0, 1);
        if (away.lengthSquared() < 0.01) away = new Vec3d(1, 0, 0);
        double ang = (b.getRandom().nextDouble() - 0.5) * 1.4;
        away = away.normalize().rotateY((float) ang).multiply(16);
        EnderPearlEntity pearl = new EnderPearlEntity(w, b, new ItemStack(Items.ENDER_PEARL));
        pearl.setVelocity(away.x, away.length() * 0.35, away.z, 1.5f, 1f);
        w.spawnEntity(pearl);
        b.swingHand(Hand.MAIN_HAND);
        w.playSound(null, b.getX(), b.getY(), b.getZ(), SoundEvents.ENTITY_ENDER_PEARL_THROW, SoundCategory.HOSTILE, 0.8f, 0.6f);
        return true;
    }

    // ================================================================ temporary blocks (webs and water)

    /** Cobwebs and water the bots place go away again by themselves, so fights do not wreck the world. */
    public static final class TempBlocks {
        record Temp(RegistryKey<World> world, BlockPos pos, BlockState placed, long until) {}
        static final List<Temp> ALL = new ArrayList<>();

        static void place(ServerWorld w, BlockPos p, BlockState s, int ticks) {
            if (ALL.size() > 400) return;
            w.setBlockState(p, s);
            ALL.add(new Temp(w.getRegistryKey(), p.toImmutable(), s, w.getTime() + ticks));
        }

        static void forget(ServerWorld w, BlockPos p) { ALL.removeIf(t -> t.world == w.getRegistryKey() && t.pos.equals(p)); }

        public static void tick(MinecraftServer server) {
            if (ALL.isEmpty()) return;
            for (Iterator<Temp> it = ALL.iterator(); it.hasNext(); ) {
                Temp t = it.next();
                ServerWorld w = server.getWorld(t.world);
                if (w == null) { it.remove(); continue; }
                if (w.getTime() < t.until) continue;
                it.remove();
                BlockState now = w.getBlockState(t.pos);
                if (now.isOf(t.placed.getBlock())) w.setBlockState(t.pos, Blocks.AIR.getDefaultState());
            }
        }

        /** On server stop: take every temporary block away now. */
        public static void clearAll(MinecraftServer server) {
            for (Temp t : ALL) {
                ServerWorld w = server.getWorld(t.world);
                if (w != null && w.getBlockState(t.pos).isOf(t.placed.getBlock())) w.setBlockState(t.pos, Blocks.AIR.getDefaultState());
            }
            ALL.clear();
        }
    }
}
