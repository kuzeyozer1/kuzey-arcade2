package fun.kuzeyarcade.fracture.mixin;

import fun.kuzeyarcade.fracture.tools.Staff;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vanished staff are not sent to normal players at all. */
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityMixin {
    @Inject(method = "canBeSpectated", at = @At("HEAD"), cancellable = true)
    private void fracture$vanish(ServerPlayerEntity viewer, CallbackInfoReturnable<Boolean> cir) {
        if (!Staff.canSee((ServerPlayerEntity) (Object) this, viewer)) cir.setReturnValue(false);
    }
}
