package fun.kuzeyarcade.fracture.item;

import fun.kuzeyarcade.fracture.Data;
import fun.kuzeyarcade.fracture.Msg;
import fun.kuzeyarcade.fracture.smp.MenuService;
import fun.kuzeyarcade.fracture.smp.Modes;
import fun.kuzeyarcade.fracture.smp.Powers;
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

/** Heart Crystal, Revive Beacon, Energy Shard and the seven power gems. */
public class PowerItem extends Item {
    public enum Kind { HEART, REVIVE, SHARD, GEM, JOURNAL, REROLL }
    public final Kind kind;
    final String gem;

    public PowerItem(Settings s, Kind kind, String gem) { super(s); this.kind = kind; this.gem = gem; }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        if (!(user instanceof ServerPlayerEntity p)) return ActionResult.SUCCESS;
        ItemStack stack = user.getStackInHand(hand);
        switch (kind) {
            case HEART -> { if (Modes.useHeart(p)) { stack.decrementUnlessCreative(1, p); return ActionResult.SUCCESS; } return ActionResult.FAIL; }
            case SHARD -> { if (Powers.useShard(p)) { stack.decrementUnlessCreative(1, p); return ActionResult.SUCCESS; } return ActionResult.FAIL; }
            case JOURNAL -> { MenuService.send(p, "recipes", true); Msg.sound(p, net.minecraft.sound.SoundEvents.ITEM_BOOK_PAGE_TURN, 1f, 1f); return ActionResult.SUCCESS; }
            case REROLL -> { if (Powers.reroll(p)) { stack.decrementUnlessCreative(1, p); return ActionResult.SUCCESS; } return ActionResult.FAIL; }
            case REVIVE -> { MenuService.send(p, "profiles", true); Msg.bar(p, Msg.info("Pick who to revive in the Profiles tab, or /revive <player>.")); return ActionResult.SUCCESS; }
            case GEM -> {
                Powers.Power pw = Powers.find(Powers.GEMS, gem);
                if (pw != null) Msg.bar(p, Text.literal("◆ " + pw.name() + " · energy " + Data.I.profile(p).gemEnergy + "/5 · R: " + pw.r().name() + " · V: " + pw.v().name()).styled(st -> st.withColor(pw.color())));
                return ActionResult.SUCCESS;
            }
        }
        return ActionResult.PASS;
    }

    @Override public boolean hasGlint(ItemStack stack) { return kind == Kind.GEM || kind == Kind.REVIVE || kind == Kind.REROLL; }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, TooltipDisplayComponent display, Consumer<Text> tooltip, net.minecraft.item.tooltip.TooltipType type) {
        switch (kind) {
            case HEART -> tooltip.accept(Text.literal("Right-click: +1 max heart (Lifesteal).").formatted(Formatting.RED));
            case SHARD -> tooltip.accept(Text.literal("Right-click: +1 gem energy.").formatted(Formatting.AQUA));
            case JOURNAL -> tooltip.accept(Text.literal("Right-click: every special recipe + the Legendary Forge.").formatted(Formatting.LIGHT_PURPLE));
            case REROLL -> tooltip.accept(Text.literal("Right-click: reroll your gem, element or glitch.").formatted(Formatting.LIGHT_PURPLE));
            case REVIVE -> tooltip.accept(Text.literal("Brings an eliminated player back. /revive <player>").formatted(Formatting.GREEN));
            case GEM -> {
                Powers.Power pw = Powers.find(Powers.GEMS, gem);
                if (pw == null) return;
                tooltip.accept(Text.literal("Passive: " + pw.passive()).formatted(Formatting.GRAY));
                tooltip.accept(Text.literal("R: " + pw.r().name() + " · " + pw.r().desc()).formatted(Formatting.GOLD));
                tooltip.accept(Text.literal("V: " + pw.v().name() + " · " + pw.v().desc()).formatted(Formatting.GOLD));
                tooltip.accept(Text.literal("Works while Gem Powers mode is on. Never drops on death.").formatted(Formatting.DARK_GRAY));
            }
        }
    }
}
