package fun.kuzeyarcade.fracture.bot;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/** Shadow hunters from the Void Pearl Cannon. They chase one target, blink behind it and fade away when done. */
public class VoidStalkerEntity extends HostileEntity {
    @Nullable private UUID hunted, owner;
    private int blinkIn = 60;

    public VoidStalkerEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 0;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
            .add(EntityAttributes.MAX_HEALTH, 24)
            .add(EntityAttributes.MOVEMENT_SPEED, 0.34)
            .add(EntityAttributes.ATTACK_DAMAGE, 5)
            .add(EntityAttributes.FOLLOW_RANGE, 64)
            .add(EntityAttributes.STEP_HEIGHT, 1.0);
    }

    public void setHunted(@Nullable LivingEntity target, @Nullable LivingEntity owner) {
        this.hunted = target == null ? null : target.getUuid();
        this.owner = owner == null ? null : owner.getUuid();
        if (target != null) this.setTarget(target);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(0, new SwimGoal(this));
        this.goalSelector.add(2, new MeleeAttackGoal(this, 1.25, false));
    }

    @Override
    protected void mobTick(ServerWorld world) {
        super.mobTick(world);
        LivingEntity t = hunted != null && world.getEntity(hunted) instanceof LivingEntity le ? le : null;
        if (t == null || !t.isAlive() || (t instanceof PlayerEntity p && (p.isCreative() || p.isSpectator()))) {
            // nothing left to hunt: hunt the nearest non-owner player instead, or fade
            PlayerEntity p = world.getClosestPlayer(this, 24);
            if (p != null && !p.getUuid().equals(owner) && !p.isCreative() && !p.isSpectator()) { hunted = p.getUuid(); t = p; }
            else { fade(world); return; }
        }
        if (this.getTarget() != t) this.setTarget(t);
        if (--blinkIn <= 0) {
            blinkIn = 50 + this.random.nextInt(50);
            if (this.distanceTo(t) > 5) blinkBehind(world, t);
        }
        if (this.age % 3 == 0) world.spawnParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1, this.getZ(), 2, 0.25, 0.6, 0.25, 0.0);
    }

    void blinkBehind(ServerWorld world, LivingEntity t) {
        Vec3d look = t.getRotationVec(1f);
        Vec3d to = t.getEntityPos().subtract(look.x * 2, 0, look.z * 2);
        world.spawnParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 1, this.getZ(), 30, 0.3, 0.8, 0.3, 0.2);
        if (this.teleport(to.x, to.y, to.z, true)) {
            world.playSound(null, to.x, to.y, to.z, SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 1f, 0.6f);
        }
    }

    void fade(ServerWorld world) {
        world.spawnParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 1, this.getZ(), 30, 0.3, 0.8, 0.3, 0.2);
        this.discard();
    }

    @Override
    public boolean damage(ServerWorld world, DamageSource source, float amount) {
        if (source.getAttacker() != null && source.getAttacker().getUuid().equals(owner)) return false;
        return super.damage(world, source, amount);
    }

    @Override public boolean handleFallDamage(double fallDistance, float damagePerDistance, DamageSource source) { return false; }
    @Override public boolean shouldSave() { return false; }
    @Override public boolean isFireImmune() { return true; }
}
