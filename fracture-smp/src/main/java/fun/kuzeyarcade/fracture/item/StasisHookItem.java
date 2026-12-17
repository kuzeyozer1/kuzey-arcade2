package fun.kuzeyarcade.fracture.item;

import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.orbital.OrbitalManager;
import fun.kuzeyarcade.fracture.orbital.OrbitalType;
import net.minecraft.component.type.TooltipDisplayComponent;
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

/** Hook a player up to 48 blocks away and step out of a portal right in front of them. */
public class StasisHookItem extends Item {
    public StasisHookItem(Settings settings) { super(settings); }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!(user instanceof ServerPlayerEntity p)) return ActionResult.SUCCESS;
        OrbitalRodItem.Aim aim = OrbitalRodItem.aim(p, 48);
        if (aim == null || aim.entity() == null) { Msg.bar(p, Text.literal("Look at a player or mob to hook (48 blocks)").formatted(Formatting.RED)); return ActionResult.FAIL; }
        String err = OrbitalManager.fire(p, OrbitalType.STASIS, Data.I.orbital(p.getUuid()), aim.pos(), aim.entity(), false);
        if (err != null) { Msg.bar(p, Text.literal(err).formatted(Formatting.RED)); return ActionResult.FAIL; }
        p.getItemCooldownManager().set(stack, 20 * 20);
        if (!p.isCreative()) stack.damage(1, p, hand);
        return ActionResult.SUCCESS;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, TooltipDisplayComponent display, Consumer<Text> tooltip, net.minecraft.item.tooltip.TooltipType type) {
        tooltip.accept(Text.literal("Hook a player, then step out of a portal in front of them.").formatted(Formatting.GRAY));
        tooltip.accept(Text.literal("Guards can come with you (Orbitals menu).").formatted(Formatting.DARK_AQUA));
    }
}
