package fun.kuzeyarcade.fracture.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;

/** Drawing helpers for the Fracture look: dark glass, glowing animated edges, gradient text. */
public final class Ui {
    private Ui() {}

    public static final int BG = 0xF0120D1C, CARD = 0xCC1E1630, CARD_HI = 0xE02A1F44, LINE = 0xFF3A2D55;
    public static final int PURPLE = 0xFFB04CFF, RED = 0xFFFF3B6B, CYAN = 0xFF57E8FF, GOLD = 0xFFFFD23F, GREEN = 0xFF5CF2B4;
    public static final int TEXT = 0xFFFFFFFF, MUTED = 0xFFB9AECF, DIM = 0xFF7D7299;

    public static int lerp(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int aa = a >>> 24, ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
        int ba = b >>> 24, br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        return (int) (aa + (ba - aa) * t) << 24 | (int) (ar + (br - ar) * t) << 16 | (int) (ag + (bg - ag) * t) << 8 | (int) (ab + (bb - ab) * t);
    }

    /** Slowly breathes between two colours. */
    public static int pulse(long now, int a, int b) { return lerp(a, b, (float) (Math.sin(now / 420.0) * 0.5 + 0.5)); }

    public static int alpha(int c, float a) { return ((int) ((c >>> 24) * a) & 255) << 24 | (c & 0xFFFFFF); }

    /** Rounded-looking panel (corners cut by 1px) with a 1px border. */
    public static void panel(DrawContext c, int x, int y, int w, int h, int fill, int border) {
        c.fill(x + 1, y, x + w - 1, y + h, fill);
        c.fill(x, y + 1, x + 1, y + h - 1, fill);
        c.fill(x + w - 1, y + 1, x + w, y + h - 1, fill);
        if (border != 0) {
            c.fill(x + 1, y, x + w - 1, y + 1, border);
            c.fill(x + 1, y + h - 1, x + w - 1, y + h, border);
            c.fill(x, y + 1, x + 1, y + h - 1, border);
            c.fill(x + w - 1, y + 1, x + w, y + h - 1, border);
        }
    }

    /** A border whose colour runs around the edge (the "unstable energy" edge). */
    public static void energyBorder(DrawContext c, int x, int y, int w, int h, long now) {
        int per = 2 * (w + h);
        float shift = (now % 3000) / 3000f;
        int step = 3;
        for (int i = 0; i < per; i += step) {
            float t = (i / (float) per + shift) % 1f;
            float wave = (float) (Math.sin(t * Math.PI * 4) * 0.5 + 0.5);
            int col = lerp(PURPLE, RED, wave);
            int px, py;
            if (i < w) { px = x + i; py = y; }
            else if (i < w + h) { px = x + w - 1; py = y + (i - w); }
            else if (i < 2 * w + h) { px = x + w - 1 - (i - w - h); py = y + h - 1; }
            else { px = x; py = y + h - 1 - (i - 2 * w - h); }
            boolean horiz = i < w || (i >= w + h && i < 2 * w + h);
            c.fill(px, py, horiz ? Math.min(px + step, x + w) : px + 1, horiz ? py + 1 : Math.min(py + step, y + h), col);
        }
        // soft glow outside
        c.fill(x - 1, y - 1, x + w + 1, y, alpha(PURPLE, 0.25f));
        c.fill(x - 1, y + h, x + w + 1, y + h + 1, alpha(RED, 0.25f));
    }

    /** Each letter shifts from one colour to the next, and the colours move over time. */
    public static void gradientText(DrawContext c, TextRenderer tr, String s, int x, int y, int from, int to, long now, boolean shadow) {
        int cx = x;
        for (int i = 0; i < s.length(); i++) {
            String ch = String.valueOf(s.charAt(i));
            float t = (float) (Math.sin(now / 500.0 + i * 0.45) * 0.5 + 0.5);
            c.drawText(tr, ch, cx, y, lerp(from, to, t), shadow);
            cx += tr.getWidth(ch);
        }
    }

    public static void bar(DrawContext c, int x, int y, int w, int h, float pct, int from, int to) {
        c.fill(x, y, x + w, y + h, 0xFF0B0812);
        int fw = (int) (w * Math.max(0, Math.min(1, pct)));
        if (fw > 0) c.fillGradient(x, y, x + fw, y + h, from, to);
        c.fill(x, y, x + fw, y + 1, 0x55FFFFFF);
    }

    /** Client option: play menu sounds. */
    public static boolean sounds = true;

    public static void click() {
        if (!sounds) return;
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    public static void ping(float pitch) {
        if (!sounds) return;
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_NOTE_BLOCK_PLING, pitch));
    }

    public static String trim(TextRenderer tr, String s, int w) {
        if (tr.getWidth(s) <= w) return s;
        while (s.length() > 1 && tr.getWidth(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }
}
