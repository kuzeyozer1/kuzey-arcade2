package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.ModItems;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.bot.BotDifficulty;
import fun.kuzeyarcade.fracture.bot.BotEntity;
import fun.kuzeyarcade.fracture.bot.BotManager;
import fun.kuzeyarcade.fracture.bot.BotMode;
import fun.kuzeyarcade.fracture.orbital.Summons;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.SmallFireballEntity;
import net.minecraft.entity.projectile.WindChargeEntity;
import net.minecraft.entity.projectile.thrown.SnowballEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.*;

/** Gem Powers, Glitch Powers and Elemental SMP: passives plus two abilities on R and V. */
public final class Powers {
    private Powers() {}

    public interface Act { boolean run(ServerPlayerEntity p, ServerWorld w); }
    public record Ability(String name, int cooldown, String desc, Act act) {}
    public record Power(String id, String name, String kind, int color, String icon, String passive, Ability r, Ability v) {}

    // ================================================================ helpers

    static boolean foe(ServerPlayerEntity p, LivingEntity e) {
        if (e == p || !e.isAlive()) return false;
        if (e instanceof PlayerEntity o) {
            if (o.isSpectator() || o.isCreative()) return false;
            if (Modes.on(Modes.Mode.TRUST_TEAMS) && Data.I.profile(p).trusts.contains(o.getUuidAsString()) && Data.I.profile(o).trusts.contains(p.getUuidAsString())) return false;
            if (Clans.same(p, o)) return false;
            return true;
        }
        if (e instanceof BotEntity b) return !p.getUuid().equals(b.owner);
        return e instanceof net.minecraft.entity.mob.Monster;
    }

    static List<LivingEntity> foes(ServerPlayerEntity p, double r) {
        return p.getEntityWorld().getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(r), e -> foe(p, e) && e.squaredDistanceTo(p) <= r * r);
    }

    /** The foe closest to where you're looking. */
    static LivingEntity aim(ServerPlayerEntity p, double range) {
        Vec3d eye = p.getEyePos(), look = p.getRotationVec(1f);
        LivingEntity best = null;
        double bestScore = 0.93;
        for (LivingEntity e : foes(p, range)) {
            Vec3d to = e.getEyePos().subtract(eye).normalize();
            double dot = to.dotProduct(look);
            if (dot > bestScore) { bestScore = dot; best = e; }
        }
        return best;
    }

    static void push(LivingEntity e, Vec3d v) {
        e.addVelocity(v);
        e.velocityDirty = true;
        if (e instanceof ServerPlayerEntity sp) sp.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(sp));
    }

    static void effect(LivingEntity e, RegistryEntry<StatusEffect> fx, int ticks, int amp) { e.addStatusEffect(new StatusEffectInstance(fx, ticks, amp, false, true, true)); }

    static void fx(ServerWorld w, ParticleEffect type, Vec3d at, int n, double spread, double speed) { w.spawnParticles(type, at.x, at.y + 1, at.z, n, spread, spread * 0.7, spread, speed); }

    static void snd(ServerWorld w, Vec3d at, SoundEvent s, float pitch) { w.playSound(null, at.x, at.y, at.z, s, SoundCategory.PLAYERS, 1.2f, pitch); }

    static void ring(ServerWorld w, Vec3d c, double r, ParticleEffect type) {
        for (int i = 0; i < 40; i++) { double a = i * Math.PI / 20; w.spawnParticles(type, c.x + Math.cos(a) * r, c.y + 0.3, c.z + Math.sin(a) * r, 1, 0, 0.05, 0, 0); }
    }

    static boolean dash(ServerPlayerEntity p, double power, ParticleEffect trail) {
        Vec3d look = p.getRotationVec(1f);
        push(p, new Vec3d(look.x * power, Math.max(0.35, look.y * power * 0.6 + 0.3), look.z * power));
        fx(p.getEntityWorld(), trail, p.getEntityPos(), 30, 0.4, 0.05);
        snd(p.getEntityWorld(), p.getEntityPos(), SoundEvents.ENTITY_BREEZE_JUMP, 1.2f);
        return true;
    }

    static boolean blink(ServerPlayerEntity p, double dist) {
        ServerWorld w = p.getEntityWorld();
        Vec3d look = p.getRotationVec(1f).multiply(1, 0, 1).normalize();
        Vec3d start = p.getEntityPos();
        for (double d = dist; d >= 2; d -= 1) {
            Vec3d to = start.add(look.multiply(d));
            BlockPos b = BlockPos.ofFloored(to);
            if (w.getBlockState(b).isAir() && w.getBlockState(b.up()).isAir()) {
                fx(w, ParticleTypes.REVERSE_PORTAL, start, 30, 0.3, 0.2);
                p.teleport(w, to.x, Math.floor(to.y), to.z, Set.of(), p.getYaw(), p.getPitch(), false);
                fx(w, ParticleTypes.PORTAL, to, 40, 0.3, 0.4);
                snd(w, to, SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.3f);
                return true;
            }
        }
        return false;
    }

    static boolean aoe(ServerPlayerEntity p, double r, float dmg, RegistryEntry<StatusEffect> fxType, int ticks, int amp, ParticleEffect part, SoundEvent s, Vec3d knock) {
        ServerWorld w = p.getEntityWorld();
        List<LivingEntity> list = foes(p, r);
        ring(w, p.getEntityPos(), r, part);
        snd(w, p.getEntityPos(), s, 1f);
        for (LivingEntity e : list) {
            if (dmg > 0) e.damage(w, w.getDamageSources().playerAttack(p), dmg);
            if (fxType != null) effect(e, fxType, ticks, amp);
            if (knock != null) {
                Vec3d away = e.getEntityPos().subtract(p.getEntityPos()).multiply(1, 0, 1).normalize();
                push(e, new Vec3d(away.x * knock.x, knock.y, away.z * knock.z));
            }
            fx(w, part, e.getEntityPos(), 12, 0.3, 0.02);
        }
        return true;
    }

    static boolean self(ServerPlayerEntity p, ParticleEffect part, SoundEvent s, Object... effects) {
        for (int i = 0; i + 2 < effects.length; i += 3) {
            @SuppressWarnings("unchecked") RegistryEntry<StatusEffect> e = (RegistryEntry<StatusEffect>) effects[i];
            effect(p, e, (Integer) effects[i + 1], (Integer) effects[i + 2]);
        }
        fx(p.getEntityWorld(), part, p.getEntityPos(), 30, 0.5, 0.05);
        snd(p.getEntityWorld(), p.getEntityPos(), s, 1.2f);
        return true;
    }

    static boolean fireballs(ServerPlayerEntity p, int n) {
        ServerWorld w = p.getEntityWorld();
        Vec3d look = p.getRotationVec(1f);
        for (int i = 0; i < n; i++) {
            Vec3d v = look.add((i - (n - 1) / 2.0) * 0.12, 0, (i - (n - 1) / 2.0) * 0.12).normalize();
            SmallFireballEntity f = new SmallFireballEntity(w, p, v.multiply(1.6));
            f.setPosition(p.getX() + look.x, p.getEyeY() - 0.1, p.getZ() + look.z);
            w.spawnEntity(f);
        }
        snd(w, p.getEntityPos(), SoundEvents.ENTITY_BLAZE_SHOOT, 0.9f);
        return true;
    }

    static boolean lightning(ServerPlayerEntity p, double range) {
        LivingEntity t = aim(p, range);
        if (t == null) { Msg.bar(p, Msg.bad("Look at a target first.")); return false; }
        ServerWorld w = p.getEntityWorld();
        LightningEntity l = EntityType.LIGHTNING_BOLT.create(w, SpawnReason.TRIGGERED);
        if (l == null) return false;
        l.refreshPositionAfterTeleport(t.getX(), t.getY(), t.getZ());
        l.setChanneler(p);
        w.spawnEntity(l);
        return true;
    }

    static boolean drain(ServerPlayerEntity p) {
        LivingEntity t = aim(p, 16);
        if (t == null) { Msg.bar(p, Msg.bad("Look at a target first.")); return false; }
        ServerWorld w = p.getEntityWorld();
        t.damage(w, w.getDamageSources().magic(), 5);
        p.heal(5);
        Vec3d a = p.getEyePos(), b = t.getEyePos();
        for (int i = 0; i <= 20; i++) { Vec3d at = a.lerp(b, i / 20.0); w.spawnParticles(new DustParticleEffect(0xFF2244, 1.2f), at.x, at.y, at.z, 1, 0, 0, 0, 0); }
        snd(w, p.getEntityPos(), SoundEvents.ENTITY_WARDEN_HEARTBEAT, 1.5f);
        return true;
    }

    static boolean freezeRay(ServerPlayerEntity p) {
        LivingEntity t = aim(p, 20);
        if (t == null) { Msg.bar(p, Msg.bad("Look at a target first.")); return false; }
        ServerWorld w = p.getEntityWorld();
        t.setFrozenTicks(240);
        effect(t, StatusEffects.SLOWNESS, 80, 3);
        Vec3d a = p.getEyePos(), b = t.getEyePos();
        for (int i = 0; i <= 24; i++) { Vec3d at = a.lerp(b, i / 24.0); w.spawnParticles(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, 2, 0.05, 0.05, 0.05, 0); }
        snd(w, t.getEntityPos(), SoundEvents.BLOCK_GLASS_BREAK, 1.6f);
        return true;
    }

    static boolean wither(ServerPlayerEntity p) {
        LivingEntity t = aim(p, 18);
        if (t == null) { Msg.bar(p, Msg.bad("Look at a target first.")); return false; }
        effect(t, StatusEffects.WITHER, 80, 1);
        effect(t, StatusEffects.NAUSEA, 100, 0);
        fx(p.getEntityWorld(), ParticleTypes.SQUID_INK, t.getEntityPos(), 30, 0.4, 0.05);
        snd(p.getEntityWorld(), t.getEntityPos(), SoundEvents.ENTITY_WITHER_SHOOT, 1.4f);
        return true;
    }

    static boolean wind(ServerPlayerEntity p) {
        ServerWorld w = p.getEntityWorld();
        Vec3d look = p.getRotationVec(1f);
        for (int i = -1; i <= 1; i++) {
            Vec3d v = look.rotateY((float) (i * 0.18));
            WindChargeEntity c = new WindChargeEntity(p, w, p.getX(), p.getEyeY(), p.getZ());
            c.setVelocity(v.x, v.y, v.z, 1.6f, 0);
            w.spawnEntity(c);
        }
        return true;
    }

    static boolean snowballs(ServerPlayerEntity p) {
        ServerWorld w = p.getEntityWorld();
        for (int i = 0; i < 8; i++) {
            SnowballEntity s = new SnowballEntity(w, p, new ItemStack(net.minecraft.item.Items.SNOWBALL));
            s.setVelocity(p, p.getPitch() - 2 + (i % 3), p.getYaw() + (i - 4) * 4, 0, 1.8f, 1f);
            w.spawnEntity(s);
        }
        aoe(p, 5, 0, StatusEffects.SLOWNESS, 60, 1, ParticleTypes.SNOWFLAKE, SoundEvents.ENTITY_SNOW_GOLEM_SHOOT, null);
        return true;
    }

    static boolean decoys(ServerPlayerEntity p) {
        ServerWorld w = p.getEntityWorld();
        for (int i = 0; i < 2; i++) {
            Vec3d at = p.getEntityPos().add(i == 0 ? 1.5 : -1.5, 0, 0);
            try {
                BotEntity b = BotManager.summon(w, at, p.getYaw(), BotManager.uniqueName(p.getName().getString() + "_clone"), BotDifficulty.NORMAL, p);
                b.mode = BotMode.FOLLOW;
                b.follow = p.getUuid();
                b.setSkin("auto");
                Summons.track(b, 20 * 20);
            } catch (Exception e) { Msg.bar(p, Msg.bad(e.getMessage())); return false; }
        }
        fx(w, ParticleTypes.GLOW, p.getEntityPos(), 40, 1, 0.05);
        snd(w, p.getEntityPos(), SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, 1f);
        return true;
    }

    static boolean swapWithClone(ServerPlayerEntity p) {
        for (BotEntity b : BotManager.all()) {
            if (p.getUuid().equals(b.owner) && b.botName.contains("_clone") && !b.isRemoved()) {
                Vec3d a = p.getEntityPos(), c = b.getEntityPos();
                p.teleport(p.getEntityWorld(), c.x, c.y, c.z, Set.of(), p.getYaw(), p.getPitch(), false);
                b.refreshPositionAndAngles(a.x, a.y, a.z, b.getYaw(), 0);
                fx(p.getEntityWorld(), ParticleTypes.GLOW, c, 30, 0.4, 0.05);
                return true;
            }
        }
        Msg.bar(p, Msg.bad("No clone to swap with. Use R first."));
        return false;
    }

    static final Map<UUID, Vec3d> lastSpot = new HashMap<>();

    static boolean blinkBack(ServerPlayerEntity p) {
        Vec3d to = lastSpot.remove(p.getUuid());
        if (to == null) { Msg.bar(p, Msg.bad("Blink somewhere first.")); return false; }
        p.teleport(p.getEntityWorld(), to.x, to.y, to.z, Set.of(), p.getYaw(), p.getPitch(), false);
        fx(p.getEntityWorld(), ParticleTypes.REVERSE_PORTAL, to, 40, 0.3, 0.3);
        return true;
    }

    static boolean glow(ServerPlayerEntity p, double r) {
        int n = 0;
        for (LivingEntity e : foes(p, r)) { effect(e, StatusEffects.GLOWING, 200, 0); n++; }
        snd(p.getEntityWorld(), p.getEntityPos(), SoundEvents.BLOCK_BELL_USE, 1.5f);
        Msg.bar(p, Text.literal("◎ Revealed " + n + " nearby").formatted(Formatting.GOLD));
        return true;
    }

    // ================================================================ the powers

    public static final List<Power> GEMS = List.of(
        new Power("ember", "Ember Gem", "gem", 0xFF6A2B, "fracture-smp:ember_gem", "Fire Resistance",
            new Ability("Fireball Volley", 12, "3 fireballs where you look", (p, w) -> fireballs(p, 3)),
            new Ability("Flame Ring", 25, "Burn and push nearby foes", (p, w) -> { aoe(p, 6, 4, null, 0, 0, ParticleTypes.FLAME, SoundEvents.ITEM_FIRECHARGE_USE, new Vec3d(1.2, 0.5, 1.2)); for (LivingEntity e : foes(p, 6)) e.setFireTicks(100); return true; })),
        new Power("gale", "Gale Gem", "gem", 0xBFEFFF, "fracture-smp:gale_gem", "Speed + Jump Boost",
            new Ability("Dash", 6, "Burst forward", (p, w) -> dash(p, 2.2, ParticleTypes.CLOUD)),
            new Ability("Updraft", 22, "Launch nearby foes into the air", (p, w) -> aoe(p, 7, 0, StatusEffects.SLOW_FALLING, 10, 0, ParticleTypes.GUST, SoundEvents.ENTITY_BREEZE_WIND_BURST.value(), new Vec3d(0.3, 1.3, 0.3)))),
        new Power("vital", "Vital Gem", "gem", 0xFF4D6D, "fracture-smp:vital_gem", "Regeneration",
            new Ability("Heal Burst", 30, "Heal yourself and trusted allies", (p, w) -> { p.heal(10); for (ServerPlayerEntity o : w.getPlayers(o -> o != p && o.squaredDistanceTo(p) < 64 && !foe(p, o))) o.heal(6); return self(p, ParticleTypes.HEART, SoundEvents.BLOCK_BEACON_POWER_SELECT, StatusEffects.ABSORPTION, 200, 1); }),
            new Ability("Life Drain", 15, "Steal health from your target", (p, w) -> drain(p))),
        new Power("stone", "Stone Gem", "gem", 0x8E8E8E, "fracture-smp:stone_gem", "Resistance",
            new Ability("Fortress", 35, "Huge defence for 6 seconds", (p, w) -> self(p, ParticleTypes.CRIT, SoundEvents.BLOCK_ANVIL_LAND, StatusEffects.RESISTANCE, 120, 2, StatusEffects.ABSORPTION, 120, 2, StatusEffects.SLOWNESS, 120, 0)),
            new Ability("Quake", 20, "Shake the ground: damage + slow", (p, w) -> aoe(p, 7, 5, StatusEffects.SLOWNESS, 80, 2, new net.minecraft.particle.BlockStateParticleEffect(ParticleTypes.BLOCK, net.minecraft.block.Blocks.STONE.getDefaultState()), SoundEvents.ENTITY_WARDEN_ATTACK_IMPACT, new Vec3d(0.4, 0.4, 0.4)))),
        new Power("tide", "Tide Gem", "gem", 0x2B7BFF, "fracture-smp:tide_gem", "Water Breathing + Dolphin's Grace",
            new Ability("Riptide Surge", 8, "Launch forward like a trident", (p, w) -> dash(p, 2.6, ParticleTypes.SPLASH)),
            new Ability("Whirlpool", 25, "Pull foes in and slow them", (p, w) -> { for (LivingEntity e : foes(p, 9)) push(e, p.getEntityPos().subtract(e.getEntityPos()).normalize().multiply(1.2).add(0, 0.2, 0)); return aoe(p, 9, 2, StatusEffects.SLOWNESS, 60, 1, ParticleTypes.BUBBLE_POP, SoundEvents.ENTITY_PLAYER_SPLASH_HIGH_SPEED, null); })),
        new Power("fortune", "Fortune Gem", "gem", 0xFFD23F, "fracture-smp:fortune_gem", "Haste II + Luck",
            new Ability("Treasure Sense", 30, "Reveal everyone within 40 blocks", (p, w) -> glow(p, 40)),
            new Ability("Golden Hour", 40, "Strength + Speed for 8 seconds", (p, w) -> self(p, ParticleTypes.WAX_ON, SoundEvents.ENTITY_PLAYER_LEVELUP, StatusEffects.STRENGTH, 160, 0, StatusEffects.SPEED, 160, 1))),
        new Power("shadow", "Shadow Gem", "gem", 0x5A2B8A, "fracture-smp:shadow_gem", "Night Vision",
            new Ability("Vanish", 25, "Turn invisible for 6 seconds", (p, w) -> self(p, ParticleTypes.LARGE_SMOKE, SoundEvents.ENTITY_ILLUSIONER_CAST_SPELL, StatusEffects.INVISIBILITY, 120, 0, StatusEffects.SPEED, 120, 0)),
            new Ability("Blackout", 30, "Blind nearby foes", (p, w) -> aoe(p, 8, 0, StatusEffects.DARKNESS, 100, 0, ParticleTypes.SQUID_INK, SoundEvents.ENTITY_WARDEN_SONIC_CHARGE, null) && blindAll(p))));

    static boolean blindAll(ServerPlayerEntity p) { for (LivingEntity e : foes(p, 8)) effect(e, StatusEffects.BLINDNESS, 80, 0); return true; }

    public static final List<Power> GLITCHES = List.of(
        new Power("blink", "Blink", "glitch", 0xB04CFF, "minecraft:ender_pearl", "none",
            new Ability("Blink", 5, "Teleport 10 blocks forward", (p, w) -> { lastSpot.put(p.getUuid(), p.getEntityPos()); return blink(p, 10); }),
            new Ability("Rewind", 12, "Jump back to where you blinked from", (p, w) -> blinkBack(p))),
        new Power("lag", "Lag Spike", "glitch", 0x57E8FF, "minecraft:clock", "none",
            new Ability("Lag Spike", 25, "Freeze nearby foes for 2.5 seconds", (p, w) -> aoe(p, 7, 0, StatusEffects.SLOWNESS, 50, 9, ParticleTypes.ELECTRIC_SPARK, SoundEvents.BLOCK_BEACON_DEACTIVATE, null)),
            new Ability("Overclock", 20, "Speed III for 5 seconds", (p, w) -> self(p, ParticleTypes.ELECTRIC_SPARK, SoundEvents.BLOCK_BEACON_POWER_SELECT, StatusEffects.SPEED, 100, 2, StatusEffects.HASTE, 100, 1))),
        new Power("clone", "Clone", "glitch", 0x5CF2B4, "minecraft:armor_stand", "none",
            new Ability("Clone", 45, "Two clones fight for you for 20s", (p, w) -> decoys(p)),
            new Ability("Swap", 10, "Swap places with a clone", (p, w) -> swapWithClone(p))),
        new Power("gravity", "Gravity Bug", "glitch", 0xFFD23F, "minecraft:feather", "none",
            new Ability("Float", 22, "Nearby foes float helplessly", (p, w) -> aoe(p, 8, 0, StatusEffects.LEVITATION, 50, 1, ParticleTypes.END_ROD, SoundEvents.ENTITY_SHULKER_SHOOT, null)),
            new Ability("Moon Jump", 10, "Jump very high, land softly", (p, w) -> { push(p, new Vec3d(0, 1.6, 0)); return self(p, ParticleTypes.END_ROD, SoundEvents.ENTITY_BREEZE_JUMP, StatusEffects.SLOW_FALLING, 120, 0); })),
        new Power("packet", "Packet Loss", "glitch", 0xFF3B6B, "minecraft:tnt_minecart", "none",
            new Ability("Disconnect", 20, "Blast nearby foes far away", (p, w) -> aoe(p, 6, 3, null, 0, 0, ParticleTypes.EXPLOSION, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), new Vec3d(2.2, 0.8, 2.2))),
            new Ability("Desync", 25, "Invisible for 4 seconds", (p, w) -> self(p, ParticleTypes.GLOW, SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, StatusEffects.INVISIBILITY, 80, 0))),
        new Power("corrupt", "Corrupt", "glitch", 0x3A1550, "minecraft:wither_rose", "none",
            new Ability("Corrupt", 18, "Wither + nausea on your target", (p, w) -> wither(p)),
            new Ability("Random Buff", 30, "A random strong effect", (p, w) -> randomBuff(p))));

    static boolean randomBuff(ServerPlayerEntity p) {
        List<RegistryEntry<StatusEffect>> good = List.of(StatusEffects.STRENGTH, StatusEffects.SPEED, StatusEffects.REGENERATION, StatusEffects.RESISTANCE, StatusEffects.JUMP_BOOST, StatusEffects.ABSORPTION);
        var e = good.get(new Random().nextInt(good.size()));
        effect(p, e, 200, 1);
        Msg.bar(p, Text.literal("✦ ").append(Text.translatable(e.value().getTranslationKey())).formatted(Formatting.LIGHT_PURPLE));
        return self(p, ParticleTypes.WITCH, SoundEvents.ENTITY_EVOKER_CAST_SPELL);
    }

    public static final List<Power> ELEMENTS = List.of(
        new Power("fire", "Fire", "element", 0xFF6A2B, "minecraft:blaze_powder", "Fire Resistance",
            new Ability("Meteor", 18, "Rain 5 fireballs forward", (p, w) -> fireballs(p, 5)),
            new Ability("Flame Dash", 10, "Dash, burning foes you pass", (p, w) -> { dash(p, 2, ParticleTypes.FLAME); for (LivingEntity e : foes(p, 4)) e.setFireTicks(80); return true; })),
        new Power("water", "Water", "element", 0x2B7BFF, "minecraft:heart_of_the_sea", "Water Breathing + Dolphin's Grace",
            new Ability("Tidal Wave", 20, "Wash foes away", (p, w) -> aoe(p, 8, 3, StatusEffects.SLOWNESS, 40, 0, ParticleTypes.SPLASH, SoundEvents.ENTITY_GENERIC_SPLASH, new Vec3d(1.6, 0.4, 1.6))),
            new Ability("Healing Rain", 35, "Regeneration II for 8 seconds", (p, w) -> self(p, ParticleTypes.DRIPPING_WATER, SoundEvents.WEATHER_RAIN, StatusEffects.REGENERATION, 160, 1))),
        new Power("earth", "Earth", "element", 0x7A5A3A, "minecraft:mossy_cobblestone", "Resistance",
            new Ability("Quake", 20, "Damage + slow everyone close", (p, w) -> aoe(p, 7, 5, StatusEffects.SLOWNESS, 80, 2, new net.minecraft.particle.BlockStateParticleEffect(ParticleTypes.BLOCK, net.minecraft.block.Blocks.DIRT.getDefaultState()), SoundEvents.ENTITY_WARDEN_ATTACK_IMPACT, new Vec3d(0.3, 0.5, 0.3))),
            new Ability("Stoneskin", 35, "Resistance III for 6 seconds", (p, w) -> self(p, ParticleTypes.CRIT, SoundEvents.BLOCK_STONE_PLACE, StatusEffects.RESISTANCE, 120, 2))),
        new Power("air", "Air", "element", 0xE8F7FF, "minecraft:feather", "Speed + no fall damage",
            new Ability("Gust", 8, "Three wind charges", (p, w) -> wind(p)),
            new Ability("Sky Leap", 12, "Leap up and glide down", (p, w) -> { push(p, new Vec3d(0, 1.5, 0)); return self(p, ParticleTypes.CLOUD, SoundEvents.ENTITY_BREEZE_JUMP, StatusEffects.SLOW_FALLING, 140, 0); })),
        new Power("lightning", "Lightning", "element", 0xFFF04A, "minecraft:lightning_rod", "Speed",
            new Ability("Thunder Strike", 20, "Call lightning on your target", (p, w) -> lightning(p, 32)),
            new Ability("Static Rush", 15, "Speed III and shock foes nearby", (p, w) -> { aoe(p, 5, 3, null, 0, 0, ParticleTypes.ELECTRIC_SPARK, SoundEvents.ITEM_TRIDENT_THUNDER.value(), null); return self(p, ParticleTypes.ELECTRIC_SPARK, SoundEvents.BLOCK_BEACON_POWER_SELECT, StatusEffects.SPEED, 100, 2); })),
        new Power("ice", "Ice", "element", 0x9FE7FF, "minecraft:blue_ice", "Frost-proof",
            new Ability("Freeze Ray", 15, "Freeze your target solid", (p, w) -> freezeRay(p)),
            new Ability("Blizzard", 25, "Snowball storm + slow", (p, w) -> snowballs(p))));

    public static Power find(List<Power> list, String id) {
        for (Power p : list) if (p.id.equals(id)) return p;
        return null;
    }

    // ================================================================ gems as items

    public static Item gemItem(String id) {
        return switch (id) {
            case "ember" -> ModItems.EMBER_GEM; case "gale" -> ModItems.GALE_GEM; case "vital" -> ModItems.VITAL_GEM;
            case "stone" -> ModItems.STONE_GEM; case "tide" -> ModItems.TIDE_GEM; case "fortune" -> ModItems.FORTUNE_GEM;
            default -> ModItems.SHADOW_GEM;
        };
    }

    public static String gemOf(ItemStack s) {
        for (Power g : GEMS) if (s.isOf(gemItem(g.id))) return g.id;
        return null;
    }

    /** The gem the player is carrying right now (any gem in the inventory counts). */
    public static String carriedGem(ServerPlayerEntity p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) { String g = gemOf(inv.getStack(i)); if (g != null) return g; }
        return null;
    }

    public static void ensureGem(ServerPlayerEntity p) {
        Profile pr = Data.I.profile(p);
        if (!pr.gem.isEmpty()) return;
        Power g = GEMS.get(new Random().nextInt(GEMS.size()));
        pr.gem = g.id;
        pr.gemEnergy = 3;
        Economy.give(p, new ItemStack(gemItem(g.id)));
        Msg.toast(p, "◆ You got the " + g.name, "Passive: " + g.passive + ". R: " + g.r.name + ", V: " + g.v.name, g.icon);
    }

    static final Map<UUID, List<ItemStack>> heldGems = new HashMap<>();

    /** On death: gems never drop. They come back when you respawn. */
    public static void takeGems(ServerPlayerEntity p) {
        List<ItemStack> kept = new ArrayList<>();
        var inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) if (gemOf(inv.getStack(i)) != null) { kept.add(inv.getStack(i).copy()); inv.setStack(i, ItemStack.EMPTY); }
        if (!kept.isEmpty()) heldGems.put(p.getUuid(), kept);
    }

    public static void giveBackGems(ServerPlayerEntity p) {
        List<ItemStack> l = heldGems.remove(p.getUuid());
        if (l != null) for (ItemStack s : l) Economy.give(p, s);
    }

    public static boolean useShard(ServerPlayerEntity p) {
        Profile pr = Data.I.profile(p);
        if (pr.gemEnergy >= 5) { Msg.bar(p, Msg.bad("Your gem is full of energy.")); return false; }
        pr.gemEnergy++;
        Msg.bar(p, Text.literal("◆ Gem energy " + pr.gemEnergy + "/5").formatted(Formatting.AQUA));
        Msg.sound(p, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 1f, 1.3f);
        return true;
    }

    // ================================================================ glitch rolls

    public static void rollGlitch(ServerPlayerEntity p, boolean announce) {
        Profile pr = Data.I.profile(p);
        List<Power> pool = new ArrayList<>(GLITCHES);
        pool.removeIf(g -> g.id.equals(pr.glitch));
        Power g = pool.get(new Random().nextInt(pool.size()));
        pr.glitch = g.id;
        pr.glitchRolled = System.currentTimeMillis();
        if (announce) Msg.toast(p, "⚡ Glitch: " + g.name, "R: " + g.r.name + " · V: " + g.v.name, g.icon);
    }

    /** Reroll Token: a new power for the source you use now. */
    public static boolean reroll(ServerPlayerEntity p) {
        List<String> src = sources(p);
        Profile pr = Data.I.profile(p);
        if (src.isEmpty()) { Msg.bar(p, Msg.bad("You have no power to reroll. Gem, Element or Glitch mode must be on.")); return false; }
        String s = src.contains(pr.powerSource) ? pr.powerSource : src.get(0);
        Random r = new Random();
        switch (s) {
            case "gem" -> {
                String old = carriedGem(p);
                List<Power> pool = new ArrayList<>(GEMS);
                pool.removeIf(g -> g.id.equals(old));
                Power g = pool.get(r.nextInt(pool.size()));
                var inv = p.getInventory();
                for (int i = 0; i < inv.size(); i++) if (gemOf(inv.getStack(i)) != null) inv.setStack(i, ItemStack.EMPTY);
                pr.gem = g.id;
                Economy.give(p, new ItemStack(gemItem(g.id)));
                Msg.toast(p, "🎲 New gem: " + g.name, "R: " + g.r.name + " · V: " + g.v.name, g.icon);
            }
            case "element" -> {
                List<Power> pool = new ArrayList<>(ELEMENTS);
                pool.removeIf(e -> e.id.equals(pr.element));
                Power e = pool.get(r.nextInt(pool.size()));
                pr.element = e.id;
                Msg.toast(p, "🎲 New element: " + e.name, "R: " + e.r.name + " · V: " + e.v.name, e.icon);
            }
            default -> rollGlitch(p, true);
        }
        pr.cooldowns.clear();
        Msg.sound(p, SoundEvents.BLOCK_TRIAL_SPAWNER_OMINOUS_ACTIVATE, 0.7f, 1.4f);
        return true;
    }

    // ================================================================ passives (every second)

    public static void passives(ServerPlayerEntity p) {
        if (p.isSpectator()) return;
        Profile pr = Data.I.profile(p);
        if (Modes.on(Modes.Mode.GEM_POWERS) && pr.gemEnergy > 0) {
            String g = carriedGem(p);
            if (g != null) switch (g) {
                case "ember" -> effect(p, StatusEffects.FIRE_RESISTANCE, 60, 0);
                case "gale" -> { effect(p, StatusEffects.SPEED, 60, 0); effect(p, StatusEffects.JUMP_BOOST, 60, 0); }
                case "vital" -> { if (p.age % 80 < 20) effect(p, StatusEffects.REGENERATION, 60, 0); }
                case "stone" -> effect(p, StatusEffects.RESISTANCE, 60, 0);
                case "tide" -> { effect(p, StatusEffects.WATER_BREATHING, 60, 0); effect(p, StatusEffects.DOLPHINS_GRACE, 60, 0); }
                case "fortune" -> { effect(p, StatusEffects.HASTE, 60, 1); effect(p, StatusEffects.LUCK, 60, 0); }
                case "shadow" -> effect(p, StatusEffects.NIGHT_VISION, 260, 0);
                default -> {}
            }
        }
        if (Modes.on(Modes.Mode.ELEMENTAL)) switch (pr.element) {
            case "fire" -> effect(p, StatusEffects.FIRE_RESISTANCE, 60, 0);
            case "water" -> { effect(p, StatusEffects.WATER_BREATHING, 60, 0); effect(p, StatusEffects.DOLPHINS_GRACE, 60, 0); }
            case "earth" -> effect(p, StatusEffects.RESISTANCE, 60, 0);
            case "air" -> { effect(p, StatusEffects.SPEED, 60, 0); p.fallDistance = 0; }
            case "lightning" -> effect(p, StatusEffects.SPEED, 60, 0);
            case "ice" -> p.setFrozenTicks(0);
            default -> {}
        }
    }

    // ================================================================ using abilities

    /** Which power sources this player has right now (gem / element / glitch). */
    public static List<String> sources(ServerPlayerEntity p) {
        List<String> out = new ArrayList<>();
        Profile pr = Data.I.profile(p);
        if (Modes.on(Modes.Mode.GEM_POWERS) && carriedGem(p) != null) out.add("gem");
        if (Modes.on(Modes.Mode.ELEMENTAL) && !pr.element.isEmpty()) out.add("element");
        if (Modes.on(Modes.Mode.GLITCH_POWERS) && !pr.glitch.isEmpty()) out.add("glitch");
        return out;
    }

    public static Power active(ServerPlayerEntity p) {
        List<String> src = sources(p);
        if (src.isEmpty()) return null;
        Profile pr = Data.I.profile(p);
        String s = src.contains(pr.powerSource) ? pr.powerSource : src.get(0);
        return switch (s) {
            case "gem" -> find(GEMS, carriedGem(p));
            case "element" -> find(ELEMENTS, pr.element);
            default -> find(GLITCHES, pr.glitch);
        };
    }

    public static long cooldownLeft(ServerPlayerEntity p, Power pw, int slot) {
        Long until = Data.I.profile(p).cooldowns.get(pw.kind + ":" + slot);
        return until == null ? 0 : Math.max(0, until - System.currentTimeMillis());
    }

    public static void use(ServerPlayerEntity p, int slot) {
        if (p.isSpectator()) return;
        Power pw = active(p);
        if (pw == null) { Msg.bar(p, Msg.bad("No powers right now. An op can turn on Gem, Glitch or Elemental mode.")); return; }
        Profile pr = Data.I.profile(p);
        if (pw.kind.equals("gem") && pr.gemEnergy <= 0) { Msg.bar(p, Msg.bad("Your gem is out of energy. Use an Energy Shard.")); return; }
        Ability a = slot == 1 ? pw.r : pw.v;
        long left = cooldownLeft(p, pw, slot);
        if (left > 0) { Msg.bar(p, Text.literal(a.name + " ready in " + (left / 1000 + 1) + "s").formatted(Formatting.GRAY)); return; }
        if (a.act.run(p, p.getEntityWorld())) {
            pr.cooldowns.put(pw.kind + ":" + slot, System.currentTimeMillis() + a.cooldown * 1000L);
            Msg.bar(p, Text.literal("✦ " + a.name).styled(st -> st.withColor(pw.color)));
            Economy.progress(p, "ability", 1);
        }
    }

    public static Map<String, Object> hud(ServerPlayerEntity p) {
        Power pw = active(p);
        if (pw == null) return null;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", pw.name);
        m.put("kind", pw.kind);
        m.put("color", pw.color);
        m.put("icon", pw.icon);
        m.put("r", pw.r.name);
        m.put("rCd", cooldownLeft(p, pw, 1));
        m.put("rMax", pw.r.cooldown * 1000L);
        m.put("v", pw.v.name);
        m.put("vCd", cooldownLeft(p, pw, 2));
        m.put("vMax", pw.v.cooldown * 1000L);
        if (pw.kind.equals("gem")) m.put("energy", Data.I.profile(p).gemEnergy);
        return m;
    }

    public static List<Map<String, Object>> describe(List<Power> list) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Power p : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.id); m.put("name", p.name); m.put("color", p.color); m.put("icon", p.icon); m.put("passive", p.passive);
            m.put("r", p.r.name + " (" + p.r.cooldown + "s): " + p.r.desc);
            m.put("v", p.v.name + " (" + p.v.cooldown + "s): " + p.v.desc);
            out.add(m);
        }
        return out;
    }
}
