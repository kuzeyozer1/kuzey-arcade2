package fun.kuzeyarcade.fracture.bot;

import fun.kuzeyarcade.fracture.Data;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.UUID;

/**
 * A PvP bot that looks and fights like a player: any name, four difficulties,
 * crits, strafing, pearls, golden apples, totems, bows, maces and teams.
 */
public class BotEntity extends PathAwareEntity {
    public static final TrackedData<String> SKIN = DataTracker.registerData(BotEntity.class, TrackedDataHandlerRegistry.STRING);
    public static final TrackedData<String> TEAM = DataTracker.registerData(BotEntity.class, TrackedDataHandlerRegistry.STRING);

    public static final Map<String, Formatting> TEAM_COLORS = Map.of(
        "red", Formatting.RED, "blue", Formatting.BLUE, "green", Formatting.GREEN, "yellow", Formatting.YELLOW,
        "purple", Formatting.LIGHT_PURPLE, "aqua", Formatting.AQUA, "orange", Formatting.GOLD, "white", Formatting.WHITE);

    public BotDifficulty difficulty = BotDifficulty.NORMAL;
    public String weapon = "iron_sword";
    public String armor = "iron";
    public BotMode mode = BotMode.FIGHT;
    @Nullable public UUID owner, follow, attackTarget;
    @Nullable public BlockPos guardPos;
    public int gapples = 1;
    public String botName = "Bot";
    /** A kit this bot wears (any Fracture or Unstable kit id), or "" for the weapon/armor settings. */
    public String kit = "";
    /** In a /bot battle: the battle id, or "". Battle bots only fight the other team's bots. */
    public String battle = "";
    /** Lag stopper: no player nearby, so this bot is not thinking. */
    public transient boolean asleep, overCap;
    private int repathIn;
    @Nullable private Vec3d lastPathGoal;

    private int attackCooldown, pearlCooldown = 40, strafeTicks, eatTicks, bowCharge, retargetIn, stuckTicks;
    private boolean strafeLeft, wantCrit, totemUsed;
    /** Spear bots: ticks left in a lunge. */
    private int lungeTicks, lungeCooldown;
    @Nullable private ItemStack heldBeforeEating;
    private Vec3d lastPos = Vec3d.ZERO;
    /** How this bot likes to fight (see {@link BotStyle}); AUTO uses what its kit gives it. */
    public BotStyle style = BotStyle.AUTO;
    @Nullable private BotBag bag;
    @Nullable private BotTactics tactics;
    private boolean regear;

    public BotEntity(EntityType<? extends PathAwareEntity> type, World world) {
        super(type, world);
        this.setPersistent();
        this.setCanPickUpLoot(false);
        for (EquipmentSlot s : EquipmentSlot.values()) this.setEquipmentDropChance(s, 0f);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
            .add(EntityAttributes.MAX_HEALTH, 20)
            .add(EntityAttributes.MOVEMENT_SPEED, 0.30)
            .add(EntityAttributes.ATTACK_DAMAGE, 1.0)
            .add(EntityAttributes.FOLLOW_RANGE, 48)
            .add(EntityAttributes.STEP_HEIGHT, 1.0)
            .add(EntityAttributes.ARMOR, 0)
            .add(EntityAttributes.ARMOR_TOUGHNESS, 0);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(SKIN, "auto");
        builder.add(TEAM, "");
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(0, new SwimGoal(this));
        this.goalSelector.add(8, new WanderAroundFarGoal(this, 0.8) {
            @Override public boolean canStart() { return !asleep && !overCap && (mode == BotMode.IDLE || mode == BotMode.FIGHT) && getTarget() == null && super.canStart(); }
        });
        this.goalSelector.add(9, new LookAtEntityGoal(this, PlayerEntity.class, 10f));
        this.goalSelector.add(10, new LookAroundGoal(this));
    }

    // ------------------------------------------------------------ setup

    public String skin() { return this.dataTracker.get(SKIN); }
    public void setSkin(String s) { this.dataTracker.set(SKIN, s); }
    public String team() { return this.dataTracker.get(TEAM); }

    public void setTeam(String t) {
        this.dataTracker.set(TEAM, t == null ? "" : t.toLowerCase());
        refreshName();
    }

    public void setBotName(String name) {
        this.botName = name;
        refreshName();
    }

    void refreshName() {
        Formatting color = TEAM_COLORS.getOrDefault(team(), Formatting.WHITE);
        this.setCustomName(Text.literal(botName).formatted(color));
        this.setCustomNameVisible(true);
    }

    public void applyDifficulty(BotDifficulty d, boolean resetGear) {
        this.difficulty = d;
        this.getAttributeInstance(EntityAttributes.MAX_HEALTH).setBaseValue(d.health);
        this.getAttributeInstance(EntityAttributes.MOVEMENT_SPEED).setBaseValue(d.speed);
        this.setHealth((float) d.health);
        this.gapples = d.gapples;
        this.totemUsed = false;
        if (resetGear) { this.weapon = d.weapon; this.armor = d.armor; }
        equipGear();
    }

    public void equipGear() {
        this.equipStack(EquipmentSlot.MAINHAND, stackOf(weapon));
        String[] parts = switch (armor) {
            case "leather" -> new String[]{"leather_helmet", "leather_chestplate", "leather_leggings", "leather_boots"};
            case "chain", "chainmail" -> new String[]{"chainmail_helmet", "chainmail_chestplate", "chainmail_leggings", "chainmail_boots"};
            case "iron" -> new String[]{"iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots"};
            case "gold" -> new String[]{"golden_helmet", "golden_chestplate", "golden_leggings", "golden_boots"};
            case "diamond" -> new String[]{"diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots"};
            case "netherite" -> new String[]{"netherite_helmet", "netherite_chestplate", "netherite_leggings", "netherite_boots"};
            default -> new String[]{"", "", "", ""};
        };
        this.equipStack(EquipmentSlot.HEAD, stackOf(parts[0]));
        this.equipStack(EquipmentSlot.CHEST, stackOf(parts[1]));
        this.equipStack(EquipmentSlot.LEGS, stackOf(parts[2]));
        this.equipStack(EquipmentSlot.FEET, stackOf(parts[3]));
        this.equipStack(EquipmentSlot.OFFHAND, difficulty.totem && !totemUsed ? new ItemStack(Items.TOTEM_OF_UNDYING) : ItemStack.EMPTY);
        if (!kit.isEmpty() && !fun.kuzeyarcade.fracture.smp.Kits.dressBot(this, kit)) kit = "";
        bag = null; // the kit or style may have changed: count the items again
        BotBag g = bag();
        boolean wantShield = style == BotStyle.SHIELD || style == BotStyle.EVERYTHING;
        if (!g.shield.isEmpty() && (this.getOffHandStack().isEmpty() || wantShield)) this.equipStack(EquipmentSlot.OFFHAND, g.shield.copy());
    }

    /** The items this bot fights with besides its armour and weapon (rockets, pearls, potions...). */
    public BotBag bag() {
        if (bag == null) {
            BotBag g = new BotBag();
            if (!kit.isEmpty()) fun.kuzeyarcade.fracture.smp.Kits.fillBag(kit, g);
            g.giveFor(style);
            bag = g;
        }
        return bag;
    }

    public BotTactics tactics() {
        if (tactics == null) tactics = new BotTactics(this);
        return tactics;
    }

    boolean attackReady() { return attackCooldown <= 0; }
    int attackCooldownLeft() { return attackCooldown; }

    void startGlide() { this.setFlag(GLIDING_FLAG_INDEX, true); }
    void stopGlide() { if (this.isGliding()) this.stopGliding(); }

    void lookDown() { this.setPitch(90f); }

    /** A riptide trident launch: spin forward and hurt whoever we fly into. */
    void startRiptide(ItemStack trident, Vec3d velocity) {
        this.setVelocity(velocity);
        this.velocityDirty = true;
        this.riptideTicks = 20;
        this.riptideAttackDamage = 8f;
        this.riptideStack = trident.copy();
        this.setLivingFlag(USING_RIPTIDE_FLAG, true);
    }

    @Override
    public void travel(Vec3d input) {
        // while flying an elytra, the bot steers by where it looks (like a player)
        if (tactics != null && tactics.steering()) {
            this.setYaw(tactics.yaw); this.setBodyYaw(tactics.yaw); this.setHeadYaw(tactics.yaw); this.setPitch(tactics.pitch);
        }
        super.travel(input);
    }

    static ItemStack stackOf(String id) {
        if (id == null || id.isEmpty() || id.equals("none")) return ItemStack.EMPTY;
        Identifier i = Identifier.tryParse(id.contains(":") ? id : "minecraft:" + id);
        if (i == null || !Registries.ITEM.containsId(i)) return ItemStack.EMPTY;
        Item item = Registries.ITEM.get(i);
        return new ItemStack(item);
    }

    // ------------------------------------------------------------ who is a friend

    public boolean isAlly(Entity e) {
        if (e == null) return false;
        if (e == this) return true;
        if (e instanceof BotEntity b) {
            if (owner != null && owner.equals(b.owner)) return true;
            return !team().isEmpty() && team().equals(b.team());
        }
        if (e instanceof PlayerEntity p) {
            if (owner != null && owner.equals(p.getUuid()) && mode != BotMode.ATTACK) return true;
            String pt = BotManager.playerTeam(p.getUuid());
            return !team().isEmpty() && team().equals(pt);
        }
        return false;
    }

    boolean validTarget(LivingEntity e) {
        if (e == null || !e.isAlive() || e.getEntityWorld() != this.getEntityWorld()) return false;
        if (e instanceof PlayerEntity p && (p.isCreative() || p.isSpectator())) return false;
        if (mode == BotMode.ATTACK && attackTarget != null) return e.getUuid().equals(attackTarget);
        if (!battle.isEmpty() && e instanceof PlayerEntity p && this.getAttacker() != p) return false; // battle bots leave players alone unless hit
        if (isAlly(e)) return false;
        return this.squaredDistanceTo(e) < 48 * 48;
    }

    // ------------------------------------------------------------ brain

    @Override
    protected void mobTick(ServerWorld world) {
        super.mobTick(world);
        if (mode == BotMode.FREEZE) {
            this.getNavigation().stop();
            this.setVelocity(0, Math.min(0, this.getVelocity().y), 0);
            return;
        }
        if (mode == BotMode.BUILD) return; // BuildTask drives us
        if (regear) { regear = false; if (this.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA) && !kit.isEmpty()) equipGear(); }
        if (!battle.isEmpty() && !Battles.active(battle)) { this.discard(); return; }
        if (!LagStopper.think(this, world)) {
            if (asleep || overCap) { this.getNavigation().stop(); this.setTarget(null); }
            return;
        }
        if (attackCooldown > 0) attackCooldown--;
        if (pearlCooldown > 0) pearlCooldown--;
        if (lungeCooldown > 0) lungeCooldown--;

        BotTactics tac = tactics();
        tac.always(world);
        if (eatTicks > 0 && !tac.flying()) { tickEating(world); return; }

        if (--retargetIn <= 0) { retargetIn = 10; if (!tac.flying()) pickTarget(world); }
        LivingEntity t = this.getTarget();
        if (t != null && !validTarget(t)) { this.setTarget(null); t = null; }

        if (t == null) { if (!tac.flying()) idleMove(world); return; }
        if (tac.fight(world, t)) return; // a playstyle (elytra, shield, potions...) used this tick

        if (this.getHealth() < this.getMaxHealth() * 0.4f && gapples > 0 && this.distanceTo(t) > 3.5f && !this.isUsingItem()) {
            startEating(world);
            return;
        }
        if (isRanged()) rangedCombat(world, t); else meleeCombat(world, t);
        unstick(world, t);
    }

    /** Walk to an entity without planning a new path every tick (planning paths is the slow part). */
    void moveTo(Entity t, double speed) { moveTo(t.getX(), t.getY(), t.getZ(), speed, t); }
    void moveTo(double x, double y, double z, double speed) { moveTo(x, y, z, speed, null); }

    private void moveTo(double x, double y, double z, double speed, @Nullable Entity t) {
        Vec3d goal = new Vec3d(x, y, z);
        boolean idle = this.getNavigation().isIdle();
        boolean moved = lastPathGoal == null || lastPathGoal.squaredDistanceTo(goal) > 2.25;
        repathIn--;
        if (LagStopper.on() && !idle && !moved && repathIn > 0) { this.getNavigation().setSpeed(speed); return; }
        if (LagStopper.on() && idle && !moved && repathIn > 0) return; // tried a moment ago and there was no path
        boolean ok = t != null ? this.getNavigation().startMovingTo(t, speed) : this.getNavigation().startMovingTo(x, y, z, speed);
        lastPathGoal = goal;
        repathIn = ok ? 8 + this.random.nextInt(6) : 20;
    }

    void pickTarget(ServerWorld world) {
        LivingEntity cur = this.getTarget();
        if (cur != null && validTarget(cur) && this.distanceTo(cur) < 16) return;
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        switch (mode) {
            case ATTACK -> {
                if (attackTarget != null && world.getEntity(attackTarget) instanceof LivingEntity le && validTarget(le)) best = le;
            }
            case FIGHT -> {
                if (!battle.isEmpty()) { best = Battles.nearestEnemy(this, world); break; }
                for (PlayerEntity p : world.getPlayers()) {
                    if (!validTarget(p)) continue;
                    double d = this.squaredDistanceTo(p);
                    if (d < 32 * 32 && d < bestD) { bestD = d; best = p; }
                }
                if (!team().isEmpty()) {
                    for (BotEntity b : world.getEntitiesByClass(BotEntity.class, this.getBoundingBox().expand(24), b -> b != this && !b.team().isEmpty() && validTarget(b))) {
                        double d = this.squaredDistanceTo(b);
                        if (d < bestD) { bestD = d; best = b; }
                    }
                }
            }
            case FOLLOW, GUARD -> {
                Entity center = mode == BotMode.FOLLOW && follow != null ? world.getEntity(follow) : null;
                Vec3d c = center != null ? center.getEntityPos() : guardPos != null ? Vec3d.ofBottomCenter(guardPos) : this.getEntityPos();
                if (center instanceof LivingEntity le && le.getAttacker() != null && validTarget(le.getAttacker())) { best = le.getAttacker(); break; }
                for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, new net.minecraft.util.math.Box(c, c).expand(14),
                        e -> e != this && (e instanceof HostileEntity || (e instanceof BotEntity b && b.getTarget() != null && isAlly(b.getTarget()))) && validTarget(e))) {
                    double d = e.squaredDistanceTo(c);
                    if (d < bestD) { bestD = d; best = e; }
                }
            }
            default -> {}
        }
        if (best != null) this.setTarget(best);
    }

    void idleMove(ServerWorld world) {
        if (mode == BotMode.FOLLOW && follow != null && world.getEntity(follow) instanceof LivingEntity f) {
            double d = this.squaredDistanceTo(f);
            if (d > 400) { this.refreshPositionAndAngles(f.getX(), f.getY(), f.getZ(), this.getYaw(), 0); this.getNavigation().stop(); }
            else if (d > 9) moveTo(f, 1.1);
            else this.getNavigation().stop();
            this.getLookControl().lookAt(f);
        } else if (mode == BotMode.GUARD && guardPos != null) {
            if (!this.getBlockPos().isWithinDistance(guardPos, 3)) moveTo(guardPos.getX() + 0.5, guardPos.getY(), guardPos.getZ() + 0.5, 1.0);
        }
    }

    boolean isRanged() {
        Item i = this.getMainHandStack().getItem();
        return i == Items.BOW || i == Items.CROSSBOW;
    }

    int weaponCooldown() {
        Item i = this.getMainHandStack().getItem();
        int base;
        if (i == Items.MACE) base = 32;
        else if (i.toString().contains("_axe")) base = 20;
        else if (i == Items.TRIDENT) base = 22;
        else if (i.toString().contains("spear")) base = 18;
        else base = 12;
        return base + difficulty.reaction;
    }

    void meleeCombat(ServerWorld world, LivingEntity t) {
        this.getLookControl().lookAt(t, 40f, 40f);
        double dist = this.distanceTo(t);
        boolean mace = this.getMainHandStack().isOf(Items.MACE);
        boolean spear = isSpear();
        double reach = spear ? 4.4 : 3.1;

        // spear: lunge forward from a few blocks away and stab
        if (spear) {
            if (lungeTicks > 0) {
                lungeTicks--;
                if (dist <= reach + 0.6) { lungeTicks = 0; hit(world, t, true, false); return; }
            } else if (dist > 3.6 && dist < 8 && lungeCooldown <= 0 && attackCooldown <= 0 && this.isOnGround() && this.canSee(t)) {
                Vec3d dir = t.getEntityPos().subtract(this.getEntityPos()).multiply(1, 0, 1).normalize();
                double power = switch (difficulty) { case EASY -> 0.8; case NORMAL -> 1.0; case HARD -> 1.2; case INSANE -> 1.35; };
                this.setVelocity(dir.x * power, 0.28, dir.z * power);
                this.velocityDirty = true;
                lungeTicks = 10; lungeCooldown = 50 - difficulty.ordinal() * 8;
                world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.HOSTILE, 0.8f, 1.4f);
                world.spawnParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.2, this.getZ(), 6, 0.2, 0.05, 0.2, 0.02);
                return;
            }
        }

        // chase: pearls when far away, sprint-jump when mid range
        if (dist > reach + 0.1) {
            moveTo(t, dist > 8 ? 1.35 : 1.2);
            if (difficulty.pearls && dist > 14 && pearlCooldown <= 0 && this.canSee(t)) throwPearl(world, t);
            if (difficulty.strafe && dist > 5 && this.isOnGround() && this.random.nextInt(6) == 0) this.getJumpControl().setActive();
            return;
        }
        this.getNavigation().stop();

        // strafe like a real player (hard+)
        if (difficulty.strafe) {
            if (--strafeTicks <= 0) { strafeTicks = 20 + this.random.nextInt(30); strafeLeft = this.random.nextBoolean(); }
            float forward = dist > 2.6 ? 0.5f : dist < 1.6 ? -0.4f : 0.1f;
            float cf = tactics().comboForward(dist);
            this.getMoveControl().strafeTo(Float.isNaN(cf) ? forward : cf, strafeLeft ? 0.55f : -0.55f);
        } else {
            float cf = tactics().comboForward(dist);
            this.getMoveControl().strafeTo(Float.isNaN(cf) ? (dist > 2.4 ? 0.5f : 0f) : cf, 0f);
        }

        // combo bots hit again while you are still flying from the last hit
        if (attackCooldown <= 3 && dist <= reach && !mace && tactics().airCombo(t)) { wantCrit = false; hit(world, t, false, false); return; }
        if (attackCooldown > 0) return;
        // crit (or mace smash): jump first, hit on the way down
        if (!wantCrit && this.isOnGround() && (mace || this.random.nextFloat() < difficulty.critChance)) {
            wantCrit = true;
            if (mace) {
                // a wind charge at its feet launches it high for a big smash (hard+ jump higher)
                double up = difficulty.ordinal() >= BotDifficulty.HARD.ordinal() ? 1.35 : 0.95;
                this.setVelocity(this.getVelocity().x, up, this.getVelocity().z);
                world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_WIND_CHARGE_WIND_BURST.value(), SoundCategory.HOSTILE, 0.8f, 1f);
                world.spawnParticles(ParticleTypes.GUST_EMITTER_SMALL, this.getX(), this.getY(), this.getZ(), 1, 0, 0, 0, 0);
            }
            else this.getJumpControl().setActive();
            return;
        }
        if (wantCrit) {
            if (this.isOnGround() && this.getVelocity().y <= 0 && this.fallDistance <= 0 && this.age % 8 != 0) return; // still waiting to leave the ground
            if (this.getVelocity().y < 0 || this.isOnGround()) {
                hit(world, t, !this.isOnGround(), mace);
                wantCrit = false;
            }
            return;
        }
        if (dist <= reach) hit(world, t, false, mace);
    }

    boolean isSpear() { return this.getMainHandStack().getItem().toString().contains("spear"); }

    void hit(ServerWorld world, LivingEntity t, boolean crit, boolean mace) {
        if (this.distanceTo(t) > (isSpear() ? 5.0 : 3.6)) return;
        if (this.isUsingItem() && this.getActiveHand() == Hand.OFF_HAND) this.clearActiveItem(); // lower the shield to hit
        tactics().beforeHit(world, t);
        this.swingHand(Hand.MAIN_HAND);
        float dmg = (float) this.getAttributeValue(EntityAttributes.ATTACK_DAMAGE) * difficulty.damageMult;
        if (crit) dmg *= 1.5f;
        float fall = (float) this.fallDistance;
        // the real mace rule: +4 per block for the first 3 blocks, +2 for the next 5, then +1 (capped so it stays fair)
        if (mace && fall > 1.5f) dmg += Math.min(32f, Math.min(fall, 3f) * 4f + MathHelper.clamp(fall - 3f, 0f, 5f) * 2f + Math.max(0f, fall - 8f));
        boolean ok = t.damage(world, this.getDamageSources().mobAttack(this), dmg);
        if (BotTactics.debug) tactics().log("hits " + t.getName().getString() + " for " + String.format("%.1f", dmg) + (ok ? "" : " (blocked)") + (mace && fall > 1.5f ? " mace fall " + (int) fall : crit ? " crit" : ""));
        attackCooldown = weaponCooldown();
        if (!ok) return;
        double yaw = Math.toRadians(this.getYaw());
        t.takeKnockback(mace && fall > 1.5f ? 1.0 : tactics().knockbackFor(crit), Math.sin(yaw), -Math.cos(yaw));
        this.onAttacking(t);
        if (mace && fall > 1.5f) {
            world.playSound(null, t.getX(), t.getY(), t.getZ(), fall > 5 ? SoundEvents.ITEM_MACE_SMASH_GROUND_HEAVY : SoundEvents.ITEM_MACE_SMASH_GROUND, SoundCategory.HOSTILE, 1f, 1f);
            world.spawnParticles(ParticleTypes.EXPLOSION, t.getX(), t.getY(), t.getZ(), 1, 0, 0, 0, 0);
            this.fallDistance = 0;
        } else if (crit) {
            world.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.HOSTILE, 1f, 1f);
            world.spawnParticles(ParticleTypes.CRIT, t.getX(), t.getBodyY(0.5), t.getZ(), 12, 0.4, 0.4, 0.4, 0.2);
        } else {
            world.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.HOSTILE, 0.8f, 1f);
        }
    }

    void rangedCombat(ServerWorld world, LivingEntity t) {
        this.getLookControl().lookAt(t, 40f, 40f);
        double dist = this.distanceTo(t);
        if (dist > 18 || !this.canSee(t)) { moveTo(t, 1.2); bowCharge = 0; this.clearActiveItem(); return; }
        this.getNavigation().stop();
        if (--strafeTicks <= 0) { strafeTicks = 25 + this.random.nextInt(25); strafeLeft = this.random.nextBoolean(); }
        this.getMoveControl().strafeTo(dist < 7 ? -0.5f : dist > 14 ? 0.4f : 0f, difficulty.strafe ? (strafeLeft ? 0.5f : -0.5f) : 0f);
        if (!this.isUsingItem()) this.setCurrentHand(Hand.MAIN_HAND);
        if (++bowCharge < 22 + difficulty.reaction) return;
        bowCharge = 0;
        this.clearActiveItem();
        ItemStack weaponStack = this.getMainHandStack();
        PersistentProjectileEntity arrow = ProjectileUtil.createArrowProjectile(this, new ItemStack(Items.ARROW), 1.0f, weaponStack);
        double dx = t.getX() - this.getX(), dz = t.getZ() - this.getZ();
        double dy = t.getBodyY(0.33) - arrow.getY() + Math.sqrt(dx * dx + dz * dz) * 0.2;
        float spread = switch (difficulty) { case EASY -> 10f; case NORMAL -> 6f; case HARD -> 3f; case INSANE -> 1.5f; };
        arrow.setVelocity(dx, dy, dz, 2.6f, spread);
        arrow.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
        world.spawnEntity(arrow);
        world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_ARROW_SHOOT, SoundCategory.HOSTILE, 1f, 1f);
    }

    void throwPearl(ServerWorld world, LivingEntity t) {
        pearlCooldown = 120 + this.random.nextInt(60);
        EnderPearlEntity pearl = new EnderPearlEntity(world, this, new ItemStack(Items.ENDER_PEARL));
        double dx = t.getX() - this.getX(), dz = t.getZ() - this.getZ();
        double h = Math.sqrt(dx * dx + dz * dz);
        double dy = t.getY() - pearl.getY() + h * 0.18;
        pearl.setVelocity(dx, dy, dz, 1.6f, 1f);
        world.spawnEntity(pearl);
        this.swingHand(Hand.MAIN_HAND);
        world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_ENDER_PEARL_THROW, SoundCategory.HOSTILE, 0.8f, 0.6f);
    }

    void startEating(ServerWorld world) {
        gapples--;
        heldBeforeEating = this.getMainHandStack().copy();
        this.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_APPLE));
        this.setCurrentHand(Hand.MAIN_HAND);
        eatTicks = 32;
        this.getNavigation().stop();
        // back off while eating
        LivingEntity t = this.getTarget();
        if (t != null) {
            Vec3d away = this.getEntityPos().subtract(t.getEntityPos()).normalize().multiply(6);
            this.getNavigation().startMovingTo(this.getX() + away.x, this.getY(), this.getZ() + away.z, 1.2);
        }
    }

    void tickEating(ServerWorld world) {
        eatTicks--;
        if (eatTicks % 4 == 0) world.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_GENERIC_EAT.value(), SoundCategory.HOSTILE, 0.6f, 1f);
        if (eatTicks > 0) return;
        this.clearActiveItem();
        this.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 100, 1));
        this.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 2400, 0));
        this.heal(4f);
        this.equipStack(EquipmentSlot.MAINHAND, heldBeforeEating != null ? heldBeforeEating : stackOf(weapon));
        heldBeforeEating = null;
    }

    /** If the bot is stuck behind a wall while chasing, hop or pearl over. */
    void unstick(ServerWorld world, LivingEntity t) {
        if (this.age % 20 != 0) return;
        Vec3d p = this.getEntityPos();
        if (p.squaredDistanceTo(lastPos) < 0.3 && this.distanceTo(t) > 4) {
            if (++stuckTicks >= 3) {
                if (difficulty.pearls && pearlCooldown <= 60) throwPearl(world, t);
                else this.getJumpControl().setActive();
                stuckTicks = 0;
            }
        } else stuckTicks = 0;
        lastPos = p;
    }

    // ------------------------------------------------------------ damage, death

    @Override
    public boolean damage(ServerWorld world, DamageSource source, float amount) {
        if (eatTicks > 0 && source.getAttacker() != null) { /* keep eating, like players do */ }
        boolean axeOnShield = this.isBlocking() && source.getWeaponStack() != null && source.getWeaponStack().getItem().toString().contains("_axe");
        boolean hurt = super.damage(world, source, amount);
        if (axeOnShield) tactics().shieldBroken(world);
        if (hurt && source.getAttacker() instanceof LivingEntity a && a != this && mode != BotMode.FREEZE && mode != BotMode.BUILD) {
            if (!isAlly(a) && (mode != BotMode.ATTACK || a.getUuid().equals(attackTarget))) this.setTarget(a);
        }
        if (this.isDead() == false && this.getOffHandStack().isEmpty() && difficulty.totem && !totemUsed) totemUsed = true; // totem popped
        return hurt;
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (this.getEntityWorld() instanceof ServerWorld && source.getAttacker() instanceof ServerPlayerEntity p) {
            Data.I.stats(p.getUuid(), p.getName().getString()).botKills++;
            if (!p.getUuid().equals(this.owner) && !this.botName.contains("_clone")) {
                long coins = switch (difficulty) { case EASY -> 4; case NORMAL -> 8; case HARD -> 15; default -> 25; };
                fun.kuzeyarcade.fracture.smp.Economy.add(p, coins * fun.kuzeyarcade.fracture.Config.I.coinsPerBotKill / 8, "beat " + botName);
                fun.kuzeyarcade.fracture.smp.Economy.progress(p, "kill_bot", 1);
                fun.kuzeyarcade.fracture.smp.Economy.killEffect(p, this);
            }
        }
    }

    @Override public boolean canImmediatelyDespawn(double d) { return false; }

    // ------------------------------------------------------------ saving

    @Override
    protected void writeCustomData(WriteView view) {
        super.writeCustomData(view);
        view.putString("BotName", botName);
        view.putString("Battle", battle);
        view.putString("Difficulty", difficulty.name());
        view.putString("Weapon", weapon);
        view.putString("Armor", armor);
        view.putString("Kit", kit);
        view.putString("Style", style.id);
        view.putString("Mode", mode.name());
        view.putString("BotTeam", team());
        view.putString("Skin", skin());
        view.putInt("Gapples", gapples);
        view.putBoolean("TotemUsed", totemUsed);
        if (owner != null) view.putString("Owner", owner.toString());
        if (follow != null) view.putString("Follow", follow.toString());
        if (attackTarget != null) view.putString("AttackTarget", attackTarget.toString());
        if (guardPos != null) { view.putInt("GX", guardPos.getX()); view.putInt("GY", guardPos.getY()); view.putInt("GZ", guardPos.getZ()); }
    }

    @Override
    protected void readCustomData(ReadView view) {
        super.readCustomData(view);
        botName = view.getString("BotName", "Bot");
        BotDifficulty d = BotDifficulty.parse(view.getString("Difficulty", "NORMAL"));
        difficulty = d == null ? BotDifficulty.NORMAL : d;
        weapon = view.getString("Weapon", difficulty.weapon);
        battle = view.getString("Battle", "");
        kit = view.getString("Kit", "");
        BotStyle st = BotStyle.parse(view.getString("Style", "auto"));
        style = st == null ? BotStyle.AUTO : st;
        bag = null;
        regear = true;
        armor = view.getString("Armor", difficulty.armor);
        try { mode = BotMode.valueOf(view.getString("Mode", "FIGHT")); } catch (Exception e) { mode = BotMode.FIGHT; }
        if (mode == BotMode.BUILD) mode = BotMode.IDLE;
        this.dataTracker.set(TEAM, view.getString("BotTeam", ""));
        setSkin(view.getString("Skin", "auto"));
        gapples = view.getInt("Gapples", difficulty.gapples);
        totemUsed = view.getBoolean("TotemUsed", false);
        owner = uuid(view.getString("Owner", ""));
        follow = uuid(view.getString("Follow", ""));
        attackTarget = uuid(view.getString("AttackTarget", ""));
        if (view.getOptionalInt("GX").isPresent()) guardPos = new BlockPos(view.getInt("GX", 0), view.getInt("GY", 0), view.getInt("GZ", 0));
        refreshName();
    }

    static UUID uuid(String s) {
        try { return s == null || s.isEmpty() ? null : UUID.fromString(s); } catch (Exception e) { return null; }
    }

    // ------------------------------------------------------------ building (used by BuildTask)

    public void buildMoveTo(BlockPos p) {
        if (this.getBlockPos().getSquaredDistance(p) > 9) this.getNavigation().startMovingTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 1.2);
        else this.getNavigation().stop();
    }

    public void lookAtBlock(BlockPos p) {
        this.getLookControl().lookAt(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
    }

    public static float yawTo(Vec3d from, Vec3d to) {
        return (float) (MathHelper.atan2(to.z - from.z, to.x - from.x) * 180 / Math.PI) - 90f;
    }
}
