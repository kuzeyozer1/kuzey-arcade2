package fun.kuzeyarcade.fracture.item;

import fun.kuzeyarcade.fracture.smp.Legendary;
import net.minecraft.component.type.TooltipDisplayComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

import java.util.function.Consumer;

/** One of the six one-per-server legendary weapons. */
public class LegendaryItem extends Item {
    public final Legendary.Weapon weapon;

    public LegendaryItem(Settings s, Legendary.Weapon weapon) { super(s); this.weapon = weapon; }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (user.getItemCooldownManager().isCoolingDown(stack)) return ActionResult.FAIL;
        if (!(user instanceof ServerPlayerEntity p)) return ActionResult.SUCCESS;
        if (Legendary.ability(p, weapon)) {
            user.getItemCooldownManager().set(stack, weapon.cooldown);
            return ActionResult.SUCCESS;
        }
        return ActionResult.FAIL;
    }

    @Override
    public void postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        super.postHit(stack, target, attacker);
        if (attacker instanceof ServerPlayerEntity p) Legendary.onHit(p, target, weapon);
    }

    @Override public boolean hasGlint(ItemStack stack) { return true; }

    @Override
    public Text getName(ItemStack stack) {
        return Text.literal(weapon.title).styled(st -> st.withColor(weapon.color).withBold(true));
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, TooltipDisplayComponent display, Consumer<Text> tooltip, net.minecraft.item.tooltip.TooltipType type) {
        tooltip.accept(Text.literal("★ LEGENDARY · only one exists").formatted(Formatting.GOLD));
        tooltip.accept(Text.literal(weapon.ability + ": " + weapon.abilityDesc + " (" + weapon.cooldown / 20 + "s)").formatted(Formatting.AQUA));
        tooltip.accept(Text.literal("On hit: " + weapon.hitDesc).formatted(Formatting.GRAY));
        tooltip.accept(Text.literal(weapon.passive).formatted(Formatting.GREEN));
        tooltip.accept(Text.literal("Unbreakable. Drops when you die.").formatted(Formatting.DARK_GRAY));
    }
}
