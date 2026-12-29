package fun.kuzeyarcade.fracture.mixin;

import fun.kuzeyarcade.fracture.tools.GriefLog;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.util.ActionResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Grief log: remember who placed which block. */
@Mixin(BlockItem.class)
public abstract class BlockItemMixin {
    @Inject(method = "place(Lnet/minecraft/item/ItemPlacementContext;)Lnet/minecraft/util/ActionResult;", at = @At("RETURN"))
    private void fracture$logPlace(ItemPlacementContext ctx, CallbackInfoReturnable<ActionResult> cir) {
        if (ctx.getPlayer() == null || ctx.getWorld().isClient() || !cir.getReturnValue().isAccepted()) return;
        GriefLog.placed(ctx.getPlayer(), ctx.getWorld(), ctx.getBlockPos(), ctx.getWorld().getBlockState(ctx.getBlockPos()));
    }
}
