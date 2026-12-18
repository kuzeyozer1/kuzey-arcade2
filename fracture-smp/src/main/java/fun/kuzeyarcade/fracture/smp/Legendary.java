package fun.kuzeyarcade.fracture.smp;

import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.item.LegendaryItem;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.*;

/** Legendary weapons: one of each per server. Forge it, and everyone knows who has it. */
public final class Legendary {
    private Legendary() {}

    public record Need(Item item, int count) {}

    public enum Weapon {
        STORMCALLER("stormcaller", "Stormcaller", 0x7FD8FF,
            "Thunderstorm", "Right-click: call 4 lightning bolts where you look.", "20% chance to strike your target with lightning.", "Held: Speed I", 240,
            List.of(new Need(Items.NETHERITE_SWORD, 1), new Need(Items.LIGHTNING_ROD, 16), new Need(Items.COPPER_BLOCK, 16), new Need(Items.HEART_OF_THE_SEA, 1))),
        FROSTBITE("frostbite_edge", "Frostbite Edge", 0xB8F0FF,
            "Glacial Nova", "Right-click: freeze everyone around you (7 blocks).", "Hits slow and freeze the target.", "Held: Resistance I", 300,
            List.of(new Need(Items.NETHERITE_SWORD, 1), new Need(Items.BLUE_ICE, 32), new Need(Items.DIAMOND_BLOCK, 2), new Need(Items.POWDER_SNOW_BUCKET, 1))),
        VOIDREAVER("voidreaver", "Voidreaver", 0xB46BFF,
            "Rift Step", "Right-click: teleport 14 blocks forward.", "Each hit heals you a little.", "Held: Night Vision", 160,
            List.of(new Need(Items.NETHERITE_SWORD, 1), new Need(Items.ENDER_EYE, 16), new Need(Items.SHULKER_SHELL, 4), new Need(Items.ECHO_SHARD, 4))),
        SUNFORGE("sunforge_hammer", "Sunforge Hammer", 0xFF9A3C,
            "Solar Slam", "Right-click: smash the ground, launching and burning everyone near you.", "Hits set the target on fire.", "Held: Fire Resistance", 280,
            List.of(new Need(Items.NETHERITE_AXE, 1), new Need(Items.BLAZE_ROD, 16), new Need(Items.MAGMA_BLOCK, 32), new Need(Items.GOLD_BLOCK, 8))),
        TIDECALLER("tidecaller", "Tidecaller", 0x3CC8C8,
            "Riptide Rush", "Right-click: rush forward and blast enemies in front of you away.", "Hits knock the target back.", "Held: Dolphin's Grace + Conduit Power", 140,
            List.of(new Need(Items.TRIDENT, 1), new Need(Items.PRISMARINE_SHARD, 32), new Need(Items.NAUTILUS_SHELL, 4), new Need(Items.HEART_OF_THE_SEA, 1))),
        SHADOWFANG("shadowfang", "Shadowfang", 0x6A4C8C,
            "Night Veil", "Right-click: turn invisible and fast for 6 seconds.", "Hits wither the target. Hitting from behind deals +5 damage.", "Held: Jump Boost I", 400,
            List.of(new Need(Items.NETHERITE_SWORD, 1), new Need(Items.WITHER_SKELETON_SKULL, 1), new Need(Items.INK_SAC, 32), new Need(Items.AMETHYST_SHARD, 16)));

        public final String id, title, ability, abilityDesc, hitDesc, passive;
        public final int color, cooldown;
        public final List<Need> needs;
        Weapon(String id, String title, int color, String ability, String abilityDesc, String hitDesc, String passive, int cooldown, List<Need> needs) {
            this.id = id; this.title = title; this.color = color; this.ability = ability; this.abilityDesc = abilityDesc; this.hitDesc = hitDesc; this.passive = passive; this.cooldown = cooldown; this.needs = needs;
        }
        public Item item() { return Registries.ITEM.get(net.minecraft.util.Identifier.of("fracture-smp", id)); }
        public static Weapon of(String id) {
            for (Weapon w : values()) if (w.id.equalsIgnoreCase(id) || w.name().equalsIgnoreCase(id)) return w;
            return null;
        }
    }

    public static class Record {
        public String owner = "", ownerName = "", holder = "", holderName = "";
        public long time = 0;
    }

    static int count(ServerPlayerEntity p, Item item) {
        int n = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) { ItemStack s = inv.getStack(i); if (s.isOf(item)) n += s.getCount(); }
        return n;
    }

    static void take(ServerPlayerEntity p, Item item, int n) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.size() && n > 0; i++) {
            ItemStack s = inv.getStack(i);
            if (!s.isOf(item)) continue;
            int t = Math.min(n, s.getCount());
            s.decrement(t); n -= t;
        }
    }

    public static String forge(ServerPlayerEntity p, String id) {
        String off = Plugins.off(Plugins.Plugin.LEGENDARY_WEAPONS); if (off != null) return off;
        Weapon w = Weapon.of(id);
        if (w == null) return "No legendary called that. See the Recipe Journal.";
        Record r = Data.I.legendary.get(w.id);
        if (r != null) return w.title + " was already forged by " + r.ownerName + ". " + (r.holderName.isEmpty() ? "" : r.holderName + " has it now.") + " Take it from them!";
        List<String> missing = new ArrayList<>();
        for (Need n : w.needs) {
            int have = count(p, n.item);
            if (have < n.count) missing.add((n.count - have) + "x " + n.item.getName().getString());
        }
        if (!missing.isEmpty()) return "You still need: " + String.join(", ", missing);
        for (Need n : w.needs) take(p, n.item, n.count);
        ItemStack s = new ItemStack(w.item());
        Economy.give(p, s);
        Record rec = new Record();
        rec.owner = rec.holder = p.getUuidAsString();
        rec.ownerName = rec.holderName = p.getName().getString();
        rec.time = System.currentTimeMillis();
        Data.I.legendary.put(w.id, rec);
        ServerWorld world = p.getEntityWorld();
        world.spawnParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1, p.getZ(), 120, 0.6, 1, 0.6, 0.4);
        MinecraftServer server = world.getServer();
        for (ServerPlayerEntity o : server.getPlayerManager().getPlayerList()) {
            Msg.toast(o, "⚔ LEGENDARY FORGED", p.getName().getString() + " forged " + w.title + "! There is only one.", "fracture-smp:" + w.id);
            Msg.sound(o, SoundEvents.ENTITY_WITHER_SPAWN, 0.5f, 1.4f);
        }
        server.getPlayerManager().broadcast(Text.empty().append(Msg.info(p.getName().getString() + " forged the legendary "))
            .append(Text.literal(w.title).styled(st -> st.withColor(w.color).withBold(true))).append(Text.literal("!").formatted(Formatting.AQUA)), false);
        Economy.unlock(p, "legend");
        return null;
    }

    public static String reset(String id) {
        Weapon w = Weapon.of(id);
        if (w == null) return "No legendary called that.";
        if (Data.I.legendary.remove(w.id) == null) return w.title + " hasn't been forged yet.";
        return null;
    }

    static final Map<UUID, Integer> LAST_SEEN = new HashMap<>();

    /** Who holds what, plus the held passives. */
    public static void tick(MinecraftServer server) {
        int t = server.getTicks();
        if (t % 40 != 0 || !Plugins.on(Plugins.Plugin.LEGENDARY_WEAPONS)) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (p.isSpectator()) continue;
            var inv = p.getInventory();
            for (int i = 0; i < inv.size(); i++) {
                if (!(inv.getStack(i).getItem() instanceof LegendaryItem li)) continue;
                Record r = Data.I.legendary.computeIfAbsent(li.weapon.id, k -> { Record n = new Record(); n.owner = p.getUuidAsString(); n.ownerName = p.getName().getString(); n.time = System.currentTimeMillis(); return n; });
                if (!r.holder.equals(p.getUuidAsString())) {
                    String old = r.holderName;
                    r.holder = p.getUuidAsString(); r.holderName = p.getName().getString();
                    if (!old.isEmpty() && !old.equals(r.holderName))
                        server.getPlayerManager().broadcast(Text.empty().append(Msg.info(p.getName().getString() + " took "))
                            .append(Text.literal(li.weapon.title).styled(st -> st.withColor(li.weapon.color))).append(Text.literal(" from " + old + "!").formatted(Formatting.AQUA)), false);
                }
            }
            if (p.getMainHandStack().getItem() instanceof LegendaryItem li) passive(p, li.weapon);
        }
    }

    static void buff(ServerPlayerEntity p, RegistryEntry<StatusEffect> e, int amp) { p.addStatusEffect(new StatusEffectInstance(e, 60, amp, true, false, true)); }

    static void passive(ServerPlayerEntity p, Weapon w) {
        switch (w) {
            case STORMCALLER -> buff(p, StatusEffects.SPEED, 0);
            case FROSTBITE -> { buff(p, StatusEffects.RESISTANCE, 0); p.setFrozenTicks(0); }
            case VOIDREAVER -> p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 300, 0, true, false, true));
            case SUNFORGE -> buff(p, StatusEffects.FIRE_RESISTANCE, 0);
            case TIDECALLER -> { buff(p, StatusEffects.DOLPHINS_GRACE, 0); buff(p, StatusEffects.CONDUIT_POWER, 0); }
            case SHADOWFANG -> buff(p, StatusEffects.JUMP_BOOST, 0);
        }
    }

    static void bolt(ServerWorld w, ServerPlayerEntity by, Vec3d at) {
        LightningEntity l = EntityType.LIGHTNING_BOLT.create(w, SpawnReason.TRIGGERED);
        if (l == null) return;
        l.refreshPositionAfterTeleport(at.x, at.y, at.z);
        l.setChanneler(by);
        w.spawnEntity(l);
    }

    /** Right-click power. Returns true if it fired (then the cooldown starts). */
    public static boolean ability(ServerPlayerEntity p, Weapon wp) {
        if (!Plugins.on(Plugins.Plugin.LEGENDARY_WEAPONS)) { Msg.bar(p, Msg.bad("Legendary Weapons are switched off.")); return false; }
        ServerWorld w = p.getEntityWorld();
        Vec3d here = p.getEntityPos();
        switch (wp) {
            case STORMCALLER -> {
                HitResult hit = p.raycast(40, 1f, false);
                if (hit.getType() != HitResult.Type.BLOCK) { Msg.bar(p, Msg.bad("Look at the ground (within 40 blocks).")); return false; }
                BlockPos b = ((BlockHitResult) hit).getBlockPos();
                Vec3d c = Vec3d.ofBottomCenter(b.up());
                bolt(w, p, c);
                for (int i = 0; i < 3; i++) {
                    double a = p.getRandom().nextDouble() * Math.PI * 2, r = 2 + p.getRandom().nextDouble() * 2.5;
                    bolt(w, p, c.add(Math.cos(a) * r, 0, Math.sin(a) * r));
                }
            }
            case FROSTBITE -> {
                Powers.ring(w, here, 7, ParticleTypes.SNOWFLAKE);
                Powers.ring(w, here, 4, ParticleTypes.SNOWFLAKE);
                Powers.snd(w, here, SoundEvents.BLOCK_GLASS_BREAK, 0.6f);
                Powers.snd(w, here, SoundEvents.ENTITY_PLAYER_HURT_FREEZE, 1f);
                for (LivingEntity e : Powers.foes(p, 7)) {
                    e.damage(w, w.getDamageSources().freeze(), 5);
                    Powers.effect(e, StatusEffects.SLOWNESS, 80, 3);
                    e.setFrozenTicks(300);
                    Powers.fx(w, ParticleTypes.SNOWFLAKE, e.getEntityPos(), 25, 0.4, 0.05);
                }
            }
            case VOIDREAVER -> { if (!Powers.blink(p, 14)) { Msg.bar(p, Msg.bad("No room to teleport.")); return false; } }
            case SUNFORGE -> {
                Powers.aoe(p, 6, 7, null, 0, 0, ParticleTypes.FLAME, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), new Vec3d(0.6, 0.9, 0.6));
                for (LivingEntity e : Powers.foes(p, 6)) e.setOnFireForTicks(100);
                w.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, here.x, here.y, here.z, 1, 0, 0, 0, 0);
                w.spawnParticles(ParticleTypes.LAVA, here.x, here.y + 0.5, here.z, 40, 2, 0.3, 2, 0);
            }
            case TIDECALLER -> {
                Powers.dash(p, 2.0, ParticleTypes.SPLASH);
                Vec3d look = p.getRotationVec(1f).multiply(1, 0, 1).normalize();
                for (LivingEntity e : Powers.foes(p, 7)) {
                    Vec3d to = e.getEntityPos().subtract(here).multiply(1, 0, 1);
                    if (to.lengthSquared() < 0.01 || to.normalize().dotProduct(look) < 0.4) continue;
                    e.damage(w, w.getDamageSources().playerAttack(p), 4);
                    Powers.push(e, new Vec3d(look.x * 1.8, 0.6, look.z * 1.8));
                    Powers.fx(w, ParticleTypes.BUBBLE_POP, e.getEntityPos(), 25, 0.4, 0.1);
                }
                Powers.snd(w, here, SoundEvents.ITEM_TRIDENT_RIPTIDE_3.value(), 1f);
            }
            case SHADOWFANG -> {
                Powers.effect(p, StatusEffects.INVISIBILITY, 120, 0);
                Powers.effect(p, StatusEffects.SPEED, 120, 1);
                Powers.fx(w, ParticleTypes.SQUID_INK, here, 40, 0.5, 0.05);
                Powers.snd(w, here, SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, 0.8f);
            }
        }
        return true;
    }

    /** On-hit effects. */
    public static void onHit(ServerPlayerEntity p, LivingEntity t, Weapon wp) {
        if (!Plugins.on(Plugins.Plugin.LEGENDARY_WEAPONS) || !Powers.foe(p, t) && !(t instanceof net.minecraft.entity.passive.AnimalEntity)) return;
        ServerWorld w = p.getEntityWorld();
        switch (wp) {
            case STORMCALLER -> { if (p.getRandom().nextFloat() < 0.2f) bolt(w, p, t.getEntityPos()); w.spawnParticles(ParticleTypes.ELECTRIC_SPARK, t.getX(), t.getY() + 1, t.getZ(), 12, 0.3, 0.4, 0.3, 0.2); }
            case FROSTBITE -> { Powers.effect(t, StatusEffects.SLOWNESS, 60, 1); t.setFrozenTicks(Math.min(300, t.getFrozenTicks() + 100)); w.spawnParticles(ParticleTypes.SNOWFLAKE, t.getX(), t.getY() + 1, t.getZ(), 12, 0.3, 0.4, 0.3, 0.02); }
            case VOIDREAVER -> { p.heal(2.5f); w.spawnParticles(ParticleTypes.REVERSE_PORTAL, t.getX(), t.getY() + 1, t.getZ(), 15, 0.3, 0.4, 0.3, 0.05); }
            case SUNFORGE -> t.setOnFireForTicks(80);
            case TIDECALLER -> { Vec3d away = t.getEntityPos().subtract(p.getEntityPos()).multiply(1, 0, 1).normalize(); Powers.push(t, new Vec3d(away.x * 0.9, 0.25, away.z * 0.9)); }
            case SHADOWFANG -> {
                Powers.effect(t, StatusEffects.WITHER, 60, 1);
                Vec3d facing = t.getRotationVec(1f).multiply(1, 0, 1).normalize();
                Vec3d toAttacker = p.getEntityPos().subtract(t.getEntityPos()).multiply(1, 0, 1).normalize();
                if (facing.dotProduct(toAttacker) < -0.3) {
                    t.timeUntilRegen = 0;
                    t.damage(w, w.getDamageSources().magic(), 5);
                    w.spawnParticles(ParticleTypes.CRIT, t.getX(), t.getY() + 1, t.getZ(), 20, 0.3, 0.4, 0.3, 0.3);
                    Powers.snd(w, t.getEntityPos(), SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 0.7f);
                    Msg.bar(p, Text.literal("✦ Backstab! +5").formatted(Formatting.DARK_PURPLE));
                }
            }
        }
    }

    public static List<Map<String, Object>> describe(ServerPlayerEntity p) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Weapon w : Weapon.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", w.id); m.put("title", w.title); m.put("color", w.color);
            m.put("ability", w.ability); m.put("abilityDesc", w.abilityDesc); m.put("hit", w.hitDesc); m.put("passive", w.passive);
            m.put("cooldown", w.cooldown / 20);
            Record r = Data.I.legendary.get(w.id);
            m.put("forged", r != null);
            m.put("owner", r == null ? "" : r.ownerName);
            m.put("holder", r == null ? "" : r.holderName);
            List<Map<String, Object>> needs = new ArrayList<>();
            boolean ready = true;
            for (Need n : w.needs) {
                int have = count(p, n.item);
                if (have < n.count) ready = false;
                needs.add(Map.of("id", Registries.ITEM.getId(n.item).toString(), "n", n.count, "have", have));
            }
            m.put("needs", needs);
            m.put("ready", ready && r == null);
            out.add(m);
        }
        return out;
    }
}
