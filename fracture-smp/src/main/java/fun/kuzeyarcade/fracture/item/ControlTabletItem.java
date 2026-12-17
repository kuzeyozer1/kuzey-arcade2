package fun.kuzeyarcade.fracture.item;

import fun.kuzeyarcade.fracture.smp.MenuService;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

/** Right-click to open the Fracture control menu (same as pressing M). */
public class ControlTabletItem extends Item {
    public ControlTabletItem(Settings settings) { super(settings); }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        if (user instanceof ServerPlayerEntity p) MenuService.send(p, "home", true);
        return ActionResult.SUCCESS;
    }
}
