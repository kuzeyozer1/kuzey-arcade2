package fun.kuzeyarcade.fracture.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvents;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Fracture toasts: slide in at the top-right, glow, slide out. */
public final class ToastHud {
    private ToastHud() {}
    record Toast(String title, String body, ItemStack icon, long born) {}
    static final List<Toast> TOASTS = new ArrayList<>();
    static final long LIFE = 4200;

    public static void push(String title, String body, String icon) {
        Identifier id = Identifier.tryParse(icon);
        ItemStack stack = id != null && Registries.ITEM.containsId(id) ? new ItemStack(Registries.ITEM.get(id)) : ItemStack.EMPTY;
        TOASTS.add(new Toast(title, body, stack, System.currentTimeMillis()));
        if (TOASTS.size() > 4) TOASTS.remove(0);
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_TOAST_IN, 1.2f, 0.6f));
    }

    public static void render(DrawContext ctx, RenderTickCounter tick) {
        if (TOASTS.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        TextRenderer tr = mc.textRenderer;
        long now = System.currentTimeMillis();
        TOASTS.removeIf(t -> now - t.born > LIFE);
        int y = 6;
        for (Toast t : TOASTS) {
            float age = (now - t.born) / (float) LIFE;
            float in = Math.min(1f, (now - t.born) / 220f), out = Math.min(1f, (LIFE - (now - t.born)) / 260f);
            float slide = ease(Math.min(in, out));
            int w = Math.max(150, Math.max(tr.getWidth(t.title), tr.getWidth(t.body)) + 34);
            int x = ctx.getScaledWindowWidth() - (int) ((w + 6) * slide);
            int h = 30;
            Ui.panel(ctx, x, y, w, h, 0xE0140E20, Ui.pulse(now, 0xFFB04CFF, 0xFFFF3B6B));
            ctx.fill(x, y, x + 3, y + h, Ui.pulse(now, 0xFFFF3B6B, 0xFFB04CFF));
            if (!t.icon.isEmpty()) ctx.drawItem(t.icon, x + 8, y + 7);
            ctx.drawText(tr, t.title, x + 28, y + 6, 0xFFFFFFFF, true);
            ctx.drawText(tr, t.body, x + 28, y + 17, 0xFFB9AECF, false);
            ctx.fill(x + 3, y + h - 2, x + 3 + (int) ((w - 3) * (1 - age)), y + h - 1, 0xAAB04CFF);
            y += h + 4;
        }
    }

    static float ease(float t) { return 1 - (1 - t) * (1 - t) * (1 - t); }
}
