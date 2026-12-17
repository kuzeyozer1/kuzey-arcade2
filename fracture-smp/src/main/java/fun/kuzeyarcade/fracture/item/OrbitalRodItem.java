package fun.kuzeyarcade.fracture.item;

import fun.kuzeyarcade.fracture.Config;
import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.orbital.OrbitalManager;
import fun.kuzeyarcade.fracture.orbital.OrbitalSettings;
import fun.kuzeyarcade.fracture.orbital.OrbitalType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.component.type.TooltipDisplayComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.function.Consumer;

/**
 * The "linked fishing rod": one cast = one strike, then it breaks.
 * Which cannon it fires (and its settings) is stored on the rod when it is linked.
 */
public class OrbitalRodItem extends Item {
    public OrbitalRodItem(Settings settings) { super(settings); }

    public static ItemStack create(Item item, OrbitalType type, OrbitalSettings s) {
        ItemStack stack = new ItemStack(item);
        NbtCompound tag = new NbtCompound();
        tag.putString("cannon", type.name());
        tag.putString("settings", Config.gson().toJson(s));
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(tag));
        stack.set(DataComponentTypes.CUSTOM_NAME, Text.literal("☄ " + type.title + " Rod").formatted(Formatting.LIGHT_PURPLE).styled(st -> st.withItalic(false)));
        return stack;
    }

    public static OrbitalType type(ItemStack stack) {
        NbtComponent c = stack.get(DataComponentTypes.CUSTOM_DATA);
        OrbitalType t = c == null ? null : OrbitalType.parse(c.copyNbt().getString("cannon", ""));
        return t == null ? OrbitalType.ORBITAL : t;
    }

    public static OrbitalSettings settings(ItemStack stack, OrbitalSettings fallback) {
        NbtComponent c = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (c == null) return fallback;
        try {
            OrbitalSettings s = Config.gson().fromJson(c.copyNbt().getString("settings", ""), OrbitalSettings.class);
            return s == null ? fallback : s;
        } catch (Exception e) { return fallback; }
    }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!(user instanceof ServerPlayerEntity p)) return ActionResult.SUCCESS;
        OrbitalType type = type(stack);
        OrbitalSettings s = settings(stack, Data.I.orbital(p.getUuid()));
        Aim aim = aim(p, Config.I.orbitalRange);
        if (aim == null) { Msg.bar(p, Text.literal("No target in range (" + Config.I.orbitalRange + " blocks)").formatted(Formatting.RED)); return ActionResult.FAIL; }
        String err = OrbitalManager.fire(p, type, s, aim.pos, aim.entity, false);
        if (err != null) { Msg.bar(p, Text.literal(err).formatted(Formatting.RED)); return ActionResult.FAIL; }
        world.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_FISHING_BOBBER_THROW, SoundCategory.PLAYERS, 1f, 0.5f);
        Msg.bar(p, Text.literal("☄ " + type.title + " locked on").formatted(Formatting.LIGHT_PURPLE));
        if (!p.isCreative()) stack.damage(1, p, hand);
        return ActionResult.SUCCESS;
    }

    public record Aim(Vec3d pos, LivingEntity entity) {}

    /** What the player is looking at, up to range blocks away: a living thing first, else a block. */
    public static Aim aim(ServerPlayerEntity p, double range) {
        Vec3d eye = p.getEyePos(), look = p.getRotationVec(1f), end = eye.add(look.multiply(range));
        HitResult block = p.raycast(range, 1f, false);
        double max = block.getType() == HitResult.Type.MISS ? range : block.getPos().distanceTo(eye);
        Box box = p.getBoundingBox().stretch(look.multiply(max)).expand(1.0);
        EntityHitResult eh = ProjectileUtil.raycast(p, eye, eye.add(look.multiply(max)), box,
            e -> e instanceof LivingEntity && e != p && !e.isSpectator() && e.isAlive(), max * max);
        if (eh != null && eh.getEntity() instanceof LivingEntity le) return new Aim(le.getEntityPos(), le);
        if (block instanceof BlockHitResult bh && bh.getType() == HitResult.Type.BLOCK) return new Aim(Vec3d.ofCenter(bh.getBlockPos()), null);
        return null;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, TooltipDisplayComponent display, Consumer<Text> tooltip, net.minecraft.item.tooltip.TooltipType type) {
        OrbitalType t = type(stack);
        tooltip.accept(Text.literal(t.desc).formatted(Formatting.GRAY));
        OrbitalSettings s = settings(stack, new OrbitalSettings());
        String extra = switch (t) {
            case ORBITAL -> "Shot: " + s.shot.toLowerCase() + (s.shot.equals("STAB") ? " (depth " + s.stabDepth + ")" : " (" + s.nukeRings + " rings)");
            case RADAR -> "Formation: " + s.radarPattern.toLowerCase().replace('_', ' ') + ", radius " + s.radarRadius;
            case MOB -> s.mobCount + "x " + s.mob;
            case VOID_PEARL -> s.expanded ? "Expanded wave" : "Normal wave";
            case PORTAL -> s.portals + " portals, block damage " + (s.portalBlockDamage ? "on" : "off") + ", break after " + (s.breakPortals ? "on" : "off");
            case STASIS -> "Guards " + (s.stasisGuards ? s.guardCount : "off");
            default -> "";
        };
        if (!extra.isEmpty()) tooltip.accept(Text.literal(extra).formatted(Formatting.DARK_AQUA));
        tooltip.accept(Text.literal("Right-click to cast at your target. One use.").formatted(Formatting.DARK_GRAY));
    }

    @Override public boolean hasGlint(ItemStack stack) { return true; }

    static boolean isEntity(Entity e) { return e != null; }
}
