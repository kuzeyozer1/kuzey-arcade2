package fun.kuzeyarcade.fracture.client.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fun.kuzeyarcade.fracture.ModEntities;
import fun.kuzeyarcade.fracture.ModItems;
import fun.kuzeyarcade.fracture.bot.BotEntity;
import fun.kuzeyarcade.fracture.client.FractureClient;
import fun.kuzeyarcade.fracture.client.MenuState;
import fun.kuzeyarcade.fracture.client.Ui;
import fun.kuzeyarcade.fracture.net.Net;
import fun.kuzeyarcade.fracture.orbital.RadarPattern;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.SpawnReason;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.*;

import static fun.kuzeyarcade.fracture.client.MenuState.*;

/**
 * The Fracture control menu (press M). Everything is drawn by hand: dark glass, an animated
 * energy edge, sliding tabs, live data from the server every second.
 */
public class FractureMenuScreen extends Screen {
    enum Tab {
        HOME("Home", Items.NETHER_STAR), STORY("Story", Items.WRITABLE_BOOK), PROFILES("Profiles", Items.PLAYER_HEAD), KITS("Kits", Items.CHEST),
        MODES("SMP Modes", Items.END_CRYSTAL), PLUGINS("Plugins", Items.BEACON), RECIPES("Recipes", Items.KNOWLEDGE_BOOK), BOTS("Bots", Items.ARMOR_STAND), ORBITALS("Orbitals", Items.FIREWORK_ROCKET),
        EVENTS("Events", Items.GOLDEN_SWORD), SHOP("Shop", Items.EMERALD), QUESTS("Daily & Quests", Items.CLOCK),
        BOUNTIES("Bounties", Items.TARGET), COSMETICS("Cosmetics", Items.FIREWORK_STAR), BOARDS("Leaderboards", Items.GOLD_INGOT),
        HOMES("Homes & TP", Items.RED_BED), STRUCTURES("Structures", Items.FILLED_MAP), INFO("Info & Rules", Items.BOOK), SETTINGS("Settings", Items.COMPARATOR),
        STAFF("Staff", Items.SPYGLASS), ADMIN("Admin", Items.COMMAND_BLOCK);
        final String label; final Item icon;
        Tab(String label, Item icon) { this.label = label; this.icon = icon; }
    }

    static Tab lastTab = Tab.HOME;
    /** The kit picked for new bots ("" = use Weapon/Armor), and whether the Kits tab is picking one right now. */
    static String botKit = "", botKitName = "", botKitIcon = "";
    static boolean pickKitForBot = false;
    /** Story tab: show the Fight Simulator instead of the chapters. */
    static boolean storyFights = false;
    Tab tab = lastTab;
    final long opened = System.currentTimeMillis();
    long tabChanged = System.currentTimeMillis();

    // panel geometry
    int px, py, pw, ph, cx, cy, cw, ch;

    // clickable regions for this frame
    record Hot(int x, int y, int w, int h, Runnable run) {}
    final List<Hot> hot = new ArrayList<>();
    final Map<String, Float> hover = new HashMap<>();
    int mouseX, mouseY;
    final Map<Tab, Integer> scroll = new EnumMap<>(Tab.class);
    /** While set, new click regions and hovers are cut to this rectangle (x1, y1, x2, y2). */
    int[] clip = null;
    record Area(String key, int x, int y, int w, int h, int max) {}
    final List<Area> areas = new ArrayList<>();
    static final Map<String, Integer> scrolls = new HashMap<>();
    final ExtraTabs extra = new ExtraTabs(this);
    final PluginTabs plug = new PluginTabs(this);
    TextFieldWidget kitField, clanField, tagField, priceField;
    /** Client option: animate the menu. */
    public static boolean animations = true;

    net.minecraft.client.font.TextRenderer tr() { return textRenderer; }

    void addHot(int x, int y, int w, int h, Runnable run) {
        if (clip != null) {
            int x1 = Math.max(x, clip[0]), y1 = Math.max(y, clip[1]), x2 = Math.min(x + w, clip[2]), y2 = Math.min(y + h, clip[3]);
            if (x2 <= x1 || y2 <= y1) return;
            x = x1; y = y1; w = x2 - x1; h = y2 - y1;
        }
        hot.add(new Hot(x, y, w, h, run));
    }

    /** Starts a scrolling region; returns the scroll offset to subtract from y. */
    int scrollBegin(DrawContext c, String key, int x, int y, int w, int h, int contentH) {
        int max = Math.max(0, contentH - h);
        int sc = Math.min(scrolls.getOrDefault(key, 0), max);
        scrolls.put(key, sc);
        areas.add(new Area(key, x, y, w, h, max));
        c.enableScissor(x, y, x + w, y + h);
        clip = new int[]{x, y, x + w, y + h};
        return sc;
    }

    void scrollEnd(DrawContext c) {
        c.disableScissor();
        clip = null;
        if (areas.isEmpty()) return;
        Area a = areas.get(areas.size() - 1);
        if (a.max > 0) {
            int total = a.h + a.max;
            int bh = Math.max(12, a.h * a.h / total);
            int by = a.y + (int) ((a.h - bh) * (scrolls.getOrDefault(a.key, 0) / (float) a.max));
            c.fill(a.x + a.w - 3, by, a.x + a.w - 1, by + bh, Ui.alpha(Ui.PURPLE, 0.8f));
        }
    }

    public void switchTo(String name) {
        String[] parts = name.split(":", 2);
        if (parts.length > 1) { openTab(name); name = parts[0]; }
        for (Tab t : Tab.values()) if (t.name().equalsIgnoreCase(name) && ((t != Tab.ADMIN && t != Tab.STAFF) || bool(data, "op"))) {
            if (tab != t) { tab = t; lastTab = t; tabChanged = System.currentTimeMillis(); }
        }
    }

    // bot form
    TextFieldWidget nameField, homeField, banField;
    int diff = 2, weapon = 0, armor = 0, skin = 0, team = 0, buildIdx = 0, buildBots = 3, squadCount = 3;
    static final String[] DIFFS = {"easy", "normal", "hard", "insane"};
    static final int[] DIFF_COL = {0xFF5CF2B4, 0xFF57E8FF, 0xFFFFD23F, 0xFFFF3B6B};
    static final String[] TEAMS = {"none", "red", "blue", "green", "yellow", "purple", "aqua", "orange", "white"};
    BotEntity preview;
    String board = "kills";
    String selectedCannon = null; // null = follow the server's choice
    static final int BOT_ROW = 48;

    public static void loadClientSettings() { ExtraTabs.init(); }

    public static void openTab(String name) {
        String[] parts = name.split(":", 2);
        name = parts[0];
        if (parts.length > 1) {
            if (name.equalsIgnoreCase("plugins")) PluginTabs.sub = parts[1];
            if (name.equalsIgnoreCase("recipes") && parts[1].equals("forge")) PluginTabs.recipeCat = "Legendary Forge";
        }
        for (Tab t : Tab.values()) if (t.name().equalsIgnoreCase(name)) lastTab = t;
    }

    public FractureMenuScreen() { super(Text.literal("Fracture SMP")); }

    @Override public boolean shouldPause() { return false; }

    @Override
    protected void init() {
        layout();
        nameField = field("Bot name", 16);
        nameField.setText(randomName());
        homeField = field("home name", 16);
        banField = field("minecraft:item_id", 60);
        kitField = field("new kit name", 24);
        clanField = field("clan name", 16);
        tagField = field("TAG", 5);
        priceField = field("price", 8);
        if (client != null && client.world != null) {
            preview = ModEntities.BOT.create(client.world, SpawnReason.LOAD);
        }
        if ((tab == Tab.ADMIN || tab == Tab.STAFF) && !bool(data, "op")) tab = Tab.HOME;
    }

    TextFieldWidget field(String hint, int max) {
        TextFieldWidget f = new TextFieldWidget(textRenderer, 0, 0, 100, 16, Text.literal(hint));
        f.setMaxLength(max);
        f.setPlaceholder(Text.literal(hint).withColor(Ui.DIM));
        f.setVisible(false);
        addDrawableChild(f);
        return f;
    }

    static String randomName() {
        String[] a = {"Shadow", "Crimson", "Volt", "Nova", "Rift", "Echo", "Blaze", "Frost", "Pixel", "Storm"};
        String[] b = {"Strike", "Fang", "Byte", "Rush", "Edge", "Core", "Wolf", "Hawk"};
        Random r = new Random();
        return a[r.nextInt(a.length)] + b[r.nextInt(b.length)] + (r.nextInt(90) + 10);
    }

    /** Full menu size. On smaller screens the whole menu is drawn at this size and shrunk to fit. */
    static final int FULL_W = 540 + 20, FULL_H = 310 + 16;
    /** Shrink factor (1 = no shrink) and the virtual screen size the menu is laid out in. */
    float k = 1;
    int vw, vh;

    void layout() {
        k = Math.min(1f, Math.min(width / (float) FULL_W, height / (float) FULL_H));
        vw = Math.round(width / k);
        vh = Math.round(height / k);
        pw = Math.min(vw - 20, 540);
        ph = Math.min(vh - 16, 310);
        px = (vw - pw) / 2;
        py = (vh - ph) / 2;
        cx = px + 104; cy = py + 32; cw = pw - 110; ch = ph - 38;
    }

    @Override
    public void resize(int w, int h) { super.resize(w, h); }

    // ================================================================== frame

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float d) {
        long now = System.currentTimeMillis();
        c.fillGradient(0, 0, width, height, 0xB0080510, 0xD01A0A24);
        // drifting sparks
        Random r = new Random(42);
        for (int i = 0; i < 60; i++) {
            float sp = 0.01f + r.nextFloat() * 0.03f;
            int x = (int) ((r.nextFloat() * width + now * sp) % width);
            int y = (int) ((r.nextFloat() * height - now * sp * 0.6f) % height + height) % height;
            int col = r.nextBoolean() ? Ui.PURPLE : Ui.RED;
            c.fill(x, y, x + 1, y + 1, Ui.alpha(col, 0.35f + 0.4f * (float) Math.abs(Math.sin(now / 600.0 + i))));
        }
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        layout();
        mx = (int) (mx / k); my = (int) (my / k);
        mouseX = mx; mouseY = my;
        hot.clear();
        areas.clear();
        clip = null;
        extra.tip = null;
        long now = System.currentTimeMillis();
        float open = animations ? Math.min(1f, (now - opened) / 220f) : 1f;
        float e = 1 - (1 - open) * (1 - open) * (1 - open);

        var m = c.getMatrices();
        m.pushMatrix();
        m.scale(k, k); // small screens: shrink the whole menu so everything fits
        m.pushMatrix();
        float s = 0.92f + 0.08f * e;
        m.translate(vw / 2f, vh / 2f);
        m.scale(s, s);
        m.translate(-vw / 2f, -vh / 2f);

        Ui.panel(c, px, py, pw, ph, Ui.BG, 0);
        Ui.energyBorder(c, px, py, pw, ph, now);
        header(c, now);
        sidebar(c, now);

        // content with a quick fade/slide when switching tabs
        float tIn = animations ? Math.min(1f, (now - tabChanged) / 160f) : 1f;
        m.pushMatrix();
        m.translate(0, (1 - tIn) * 6);
        hideFields();
        plug.watchCrates(tab == Tab.PLUGINS && PluginTabs.sub.equals("crates"));
        if (tab != Tab.KITS) pickKitForBot = false;
        switch (tab) {
            case HOME -> home(c, now);
            case BOTS -> bots(c, now);
            case ORBITALS -> orbitals(c, now);
            case EVENTS -> events(c, now);
            case BOARDS -> boards(c, now);
            case HOMES -> homes(c, now);
            case STRUCTURES -> structures(c, now);
            case STORY -> story(c, now);
            case ADMIN -> admin(c, now);
            case STAFF -> staff(c, now);
            case PROFILES -> extra.profiles(c, now);
            case KITS -> {
                extra.kits(c, now);
                if (pickKitForBot) {
                    String l = "Picking a kit for your bots: choose one, then press USE FOR MY BOTS";
                    c.drawText(textRenderer, Ui.trim(textRenderer, l, cw - 60), cx + 4, cy + ch - 10, Ui.GOLD, true);
                    button(c, "pickCancel", cx + cw - 52, cy + ch - 14, 50, 14, "Cancel", 2, true, () -> { pickKitForBot = false; switchTo("BOTS"); });
                }
            }
            case MODES -> extra.modes(c, now);
            case SHOP -> extra.shop(c, now);
            case QUESTS -> extra.quests(c, now);
            case BOUNTIES -> extra.bounties(c, now);
            case COSMETICS -> extra.cosmetics(c, now);
            case INFO -> extra.info(c, now);
            case SETTINGS -> extra.settings(c, now);
            case PLUGINS -> plug.plugins(c, now);
            case RECIPES -> plug.recipes(c, now);
        }
        if (clip != null) { c.disableScissor(); clip = null; }
        m.popMatrix();
        m.popMatrix();
        super.render(c, mx, my, delta); // text fields
        extra.drawTip(c);
        if (MenuState.updatedAt == 0) c.drawCenteredTextWithShadow(textRenderer, "Waiting for the server...", vw / 2, py + ph - 14, Ui.DIM);
        m.popMatrix();
    }

    void hideFields() { nameField.setVisible(false); homeField.setVisible(false); banField.setVisible(false); kitField.setVisible(false); clanField.setVisible(false); tagField.setVisible(false); priceField.setVisible(false); }

    void header(DrawContext c, long now) {
        c.fillGradient(px + 1, py + 1, px + pw - 1, py + 26, 0x40B04CFF, 0x00000000);
        Ui.gradientText(c, textRenderer, "⚡ FRACTURE", px + 10, py + 9, Ui.PURPLE, Ui.RED, now, true);
        c.drawText(textRenderer, "SMP", px + 12 + textRenderer.getWidth("⚡ FRACTURE"), py + 9, Ui.MUTED, true);
        String me = str(data, "me", client != null && client.player != null ? client.player.getName().getString() : "");
        String right = me + "  ·  " + num(data, "online", 1) + "/" + num(data, "maxPlayers", 20) + " online  ·  " + dbl(data, "mspt", 0) + " ms";
        int rw = textRenderer.getWidth(right);
        c.drawText(textRenderer, right, px + pw - rw - 10, py + 9, Ui.MUTED, false);
        int left = px + pw - rw - 10;
        if (bool(data, "coinsOn")) {
            String cs = "◆ " + String.format("%,d", MenuState.lng(MenuState.obj(data, "profile"), "coins", 0));
            int w = textRenderer.getWidth(cs) + 10, x = left - 8 - w;
            float hv = hov("hdrCoins", x, py + 5, w, 15);
            Ui.panel(c, x, py + 5, w, 15, Ui.lerp(0xC0302008, 0xE0503010, hv), Ui.alpha(Ui.GOLD, 0.6f + 0.4f * hv));
            c.drawText(textRenderer, cs, x + 5, py + 9, Ui.GOLD, false);
            addHot(x, py + 5, w, 15, () -> switchTo("SHOP"));
            left = x;
        }
        int combat = num(data, "combat", 0);
        if (combat > 0) {
            String t = "⚔ COMBAT " + combat + "s";
            int w = textRenderer.getWidth(t) + 10;
            int x = left - 8 - w;
            Ui.panel(c, x, py + 5, w, 15, Ui.pulse(now, 0xC0601020, 0xC0A01030), Ui.RED);
            c.drawText(textRenderer, t, x + 5, py + 9, Ui.TEXT, false);
        }
        c.fill(px + 8, py + 26, px + pw - 8, py + 27, Ui.LINE);
    }

    /** True on the first frame, so the selected tab can be scrolled into view. */
    boolean sidebarFirst = true;

    void sidebar(DrawContext c, long now) {
        boolean op = bool(data, "op");
        List<Tab> tabs = new ArrayList<>();
        for (Tab t : Tab.values()) if ((t != Tab.ADMIN && t != Tab.STAFF) || op) tabs.add(t);
        int n = tabs.size();
        int top = py + 32, bottom = py + ph - 18; // leave room for "Press M to close"
        int avail = bottom - top;
        // Everything fits: share the space (same look as before). Otherwise keep rows readable and scroll.
        int step = Math.min(25, avail / n);
        boolean scrolling = step < 16;
        if (scrolling) step = 16;
        int gap = step >= 20 ? 3 : 2;
        int total = n * step;
        int maxScroll = Math.max(0, total - avail);
        int sc = 0;
        if (scrolling) {
            if (sidebarFirst) { // show the open tab
                int idx = Math.max(0, tabs.indexOf(tab));
                scrolls.put("sidebar", Math.max(0, Math.min(maxScroll, idx * step - avail / 2 + step / 2)));
            }
            sc = Math.max(0, Math.min(maxScroll, scrolls.getOrDefault("sidebar", 0)));
            scrolls.put("sidebar", sc);
            areas.add(new Area("sidebar", px + 4, top, 98, avail, maxScroll));
            c.enableScissor(px + 4, top, px + 101, bottom);
            clip = new int[]{px + 4, top, px + 101, bottom};
        }
        sidebarFirst = false;
        int y = top - sc;
        for (Tab t : tabs) {
            int x = px + 6, w = 92, h = step - gap;
            if (y + h < top || y > bottom) { y += step; continue; }
            String id = "tab" + t;
            float hv = hov(id, x, y, w, h);
            boolean sel = t == tab;
            int fill = sel ? Ui.CARD_HI : Ui.lerp(0x00000000, Ui.CARD, hv);
            Ui.panel(c, x, y, w, h, fill, sel ? Ui.alpha(Ui.PURPLE, 0.9f) : 0);
            if (sel) c.fill(x, y + 3, x + 2, y + h - 3, Ui.pulse(now, Ui.PURPLE, Ui.RED));
            if (h >= 18) c.drawItem(new ItemStack(t.icon), x + 4 + (int) (hv * 2), y + (h - 16) / 2);
            else {
                float isc = Math.max(0.5f, (h - 2) / 16f);
                c.getMatrices().pushMatrix();
                c.getMatrices().translate(x + 6 + hv * 2, y + (h - 16 * isc) / 2f);
                c.getMatrices().scale(isc, isc);
                c.drawItem(new ItemStack(t.icon), 0, 0);
                c.getMatrices().popMatrix();
            }
            int col = sel ? Ui.TEXT : Ui.lerp(Ui.MUTED, Ui.TEXT, hv);
            int room = w - 26 - (scrolling ? 4 : 0), tw = textRenderer.getWidth(t.label);
            if (tw <= room) c.drawText(textRenderer, t.label, x + 24 + (int) (hv * 2), y + (h - 7) / 2, col, false);
            else { // long names shrink to fit instead of running into the scrollbar
                float ts = room / (float) tw;
                c.getMatrices().pushMatrix();
                c.getMatrices().translate(x + 24 + hv * 2, y + (h - 8 * ts) / 2f);
                c.getMatrices().scale(ts, ts);
                c.drawText(textRenderer, t.label, 0, 0, col, false);
                c.getMatrices().popMatrix();
            }
            Tab tt = t;
            addHot(x, y, w, h, () -> { if (tab != tt) { tab = tt; lastTab = tt; tabChanged = System.currentTimeMillis(); } });
            y += step;
        }
        if (scrolling) {
            c.disableScissor();
            clip = null;
            // fades + arrows show there is more above / below
            if (sc > 0) {
                c.fillGradient(px + 4, top, px + 101, top + 10, 0xF0120D1C, 0x00120D1C);
                c.drawText(textRenderer, "\u25B2", px + 89, top + 1, Ui.alpha(Ui.PURPLE, 0.9f), false);
            }
            if (sc < maxScroll) {
                c.fillGradient(px + 4, bottom - 10, px + 101, bottom, 0x00120D1C, 0xF0120D1C);
                c.drawText(textRenderer, "\u25BC", px + 89, bottom - 9, Ui.alpha(Ui.PURPLE, 0.9f), false);
            }
            int bh = Math.max(12, avail * avail / total);
            int by = top + (int) ((avail - bh) * (sc / (float) Math.max(1, maxScroll)));
            c.fill(px + 99, by, px + 101, by + bh, Ui.alpha(Ui.PURPLE, 0.8f));
        }
        String keyName = FractureClient.MENU_KEY.getBoundKeyLocalizedText().getString();
        c.drawText(textRenderer, "Press " + keyName + " to close", px + 10, py + ph - 14, Ui.DIM, false);
        c.fill(px + 102, py + 32, px + 103, py + ph - 8, Ui.LINE);
    }

    // ================================================================== small widgets

    float hov(String id, int x, int y, int w, int h) {
        boolean in = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        if (clip != null && (mouseX < clip[0] || mouseX >= clip[2] || mouseY < clip[1] || mouseY >= clip[3])) in = false;
        float v = hover.getOrDefault(id, 0f);
        v += (in ? 1 : -1) * 0.2f;
        v = Math.max(0, Math.min(1, v));
        hover.put(id, v);
        return v;
    }

    /** A button. style: 0 = normal, 1 = big glowing, 2 = danger, 3 = good */
    void button(DrawContext c, String id, int x, int y, int w, int h, String label, int style, boolean enabled, Runnable run) {
        float hv = enabled ? hov(id, x, y, w, h) : 0;
        long now = System.currentTimeMillis();
        int fill, border;
        switch (style) {
            case 1 -> { fill = Ui.lerp(0xE05A1F8A, 0xF08A2BC8, hv); border = Ui.pulse(now, Ui.PURPLE, Ui.RED); }
            case 2 -> { fill = Ui.lerp(0xC0501020, 0xE0902030, hv); border = Ui.RED; }
            case 3 -> { fill = Ui.lerp(0xC0104030, 0xE0186048, hv); border = Ui.GREEN; }
            default -> { fill = Ui.lerp(Ui.CARD, Ui.CARD_HI, hv); border = Ui.lerp(Ui.LINE, Ui.PURPLE, hv); }
        }
        if (!enabled) { fill = 0x80201828; border = 0xFF2A2238; }
        Ui.panel(c, x, y, w, h, fill, border);
        if (style == 1 && enabled) c.fillGradient(x + 1, y + 1, x + w - 1, y + h / 2, 0x30FFFFFF, 0x00FFFFFF);
        String l = Ui.trim(textRenderer, label, w - 6);
        c.drawText(textRenderer, l, x + (w - textRenderer.getWidth(l)) / 2, y + (h - 8) / 2, enabled ? Ui.TEXT : Ui.DIM, style == 1);
        if (enabled) addHot(x, y, w, h, run);
    }

    int pill(DrawContext c, String id, int x, int y, String label, boolean sel, int color, Runnable run) {
        int w = textRenderer.getWidth(label) + 10, h = 14;
        float hv = hov(id, x, y, w, h);
        Ui.panel(c, x, y, w, h, sel ? Ui.alpha(color, 0.35f) : Ui.lerp(0x80181226, Ui.CARD_HI, hv), sel ? color : Ui.lerp(Ui.LINE, color, hv));
        c.drawText(textRenderer, label, x + 5, y + 3, sel ? Ui.TEXT : Ui.MUTED, false);
        addHot(x, y, w, h, run);
        return w;
    }

    void toggle(DrawContext c, String id, int x, int y, boolean on, Runnable run) {
        float hv = hov(id, x, y, 26, 12);
        float k = hover.compute(id + "k", (kk, v) -> { float t = on ? 1 : 0; float cur = v == null ? t : v; return cur + (t - cur) * 0.3f; });
        Ui.panel(c, x, y, 26, 12, Ui.lerp(0xFF2A2238, 0xFF1F8F6A, k), Ui.lerp(Ui.LINE, Ui.GREEN, Math.max(k, hv * 0.5f)));
        int kx = x + 2 + (int) (k * 12);
        c.fill(kx, y + 2, kx + 10, y + 10, Ui.TEXT);
        addHot(x, y, 26, 12, run);
    }

    void stepper(DrawContext c, String id, int x, int y, String label, String value, Runnable minus, Runnable plus) {
        c.drawText(textRenderer, label, x, y + 3, Ui.MUTED, false);
        int bx = x + Math.max(70, textRenderer.getWidth(label) + 6);
        button(c, id + "-", bx, y, 14, 14, "-", 0, true, minus);
        String v = value;
        c.drawText(textRenderer, v, bx + 18 + (30 - textRenderer.getWidth(v)) / 2, y + 3, Ui.TEXT, false);
        button(c, id + "+", bx + 52, y, 14, 14, "+", 0, true, plus);
    }

    void card(DrawContext c, int x, int y, int w, int h) { Ui.panel(c, x, y, w, h, Ui.CARD, Ui.LINE); }

    void title(DrawContext c, String s, int x, int y) {
        c.drawText(textRenderer, s, x, y, Ui.TEXT, true);
        c.fill(x, y + 10, x + textRenderer.getWidth(s), y + 11, Ui.alpha(Ui.PURPLE, 0.7f));
    }

    static void send(String command) {
        if (ClientPlayNetworking.canSend(Net.ActionC2S.ID)) ClientPlayNetworking.send(new Net.ActionC2S(command));
    }

    static ItemStack item(String id) {
        Identifier i = Identifier.tryParse(id.contains(":") ? id : "minecraft:" + id);
        return i != null && Registries.ITEM.containsId(i) ? new ItemStack(Registries.ITEM.get(i)) : ItemStack.EMPTY;
    }

    static List<String> strings(JsonArray a) {
        List<String> out = new ArrayList<>();
        for (JsonElement e : a) out.add(e.getAsString());
        return out;
    }

    // ================================================================== HOME

    void home(DrawContext c, long now) {
        JsonObject st = obj("stats");
        title(c, "Welcome back, " + str(data, "me", "player") + "!", cx + 4, cy + 2);
        int kills = num(st, "kills", 0), deaths = num(st, "deaths", 0);
        String kd = deaths == 0 ? String.valueOf(kills) : String.format("%.2f", kills / (double) deaths);
        String[][] tiles = {{"Kills", "" + kills}, {"Deaths", "" + deaths}, {"K/D", kd}, {"Bot kills", "" + num(st, "botKills", 0)},
            {"Strikes", "" + num(st, "strikes", 0)}, {"Events won", "" + num(st, "eventsWon", 0)},
            {"Coins ◆", "" + MenuState.lng(MenuState.obj(data, "profile"), "coins", 0)}};
        int[] cols = {Ui.RED, Ui.DIM, Ui.GOLD, Ui.CYAN, Ui.PURPLE, Ui.GREEN, 0xFFFFB020};
        int tw = (cw - 8 - (tiles.length - 1) * 4) / tiles.length;
        for (int i = 0; i < tiles.length; i++) {
            int x = cx + 4 + i * (tw + 4), y = cy + 18;
            float hv = hov("tile" + i, x, y, tw, 34);
            Ui.panel(c, x, y - (int) (hv * 2), tw, 34, Ui.lerp(Ui.CARD, Ui.CARD_HI, hv), Ui.alpha(cols[i], 0.6f + 0.4f * hv));
            c.fill(x + 1, y - (int) (hv * 2) + 1, x + tw - 1, y - (int) (hv * 2) + 3, cols[i]);
            String v = tiles[i][1];
            c.getMatrices().pushMatrix();
            c.getMatrices().translate(x + tw / 2f, y + 9 - hv * 2);
            c.getMatrices().scale(1.5f, 1.5f);
            c.drawText(textRenderer, v, -textRenderer.getWidth(v) / 2, 0, Ui.TEXT, true);
            c.getMatrices().popMatrix();
            c.drawText(textRenderer, tiles[i][0], x + (tw - textRenderer.getWidth(tiles[i][0])) / 2, y + 23 - (int) (hv * 2), Ui.MUTED, false);
        }

        // quick actions
        int y = cy + 60;
        title(c, "Quick actions", cx + 4, y);
        y += 16;
        int bw = (cw - 8 - 3 * 4) / 4;
        button(c, "qSpawn", cx + 4, y, bw, 18, "Spawn", 0, true, () -> send("spawn"));
        button(c, "qBack", cx + 8 + bw, y, bw, 18, "Back", 0, bool(data, "hasBack"), () -> send("back"));
        button(c, "qDuel", cx + 12 + bw * 2, y, bw, 18, "Duel a hard bot", 1, true, () -> { send("bot duel hard"); close(); });
        button(c, "qLink", cx + 16 + bw * 3, y, bw, 18, "Link orbital rod", 0, bool(data, "orbitalsAllowed"), () -> send("orbital link"));
        y += 22;
        JsonObject ev = obj("event");
        boolean evOn = !str(ev, "phase", "NONE").equals("NONE");
        button(c, "qJoin", cx + 4, y, bw * 2 + 4, 18, evOn ? (bool(ev, "joined") ? "In: " + str(ev, "title", "") : "Join " + str(ev, "title", "")) : "No event right now", evOn && !bool(ev, "joined") ? 3 : 0,
            evOn && !bool(ev, "joined"), () -> send("event join"));
        int req = num(data, "tpaRequests", 0);
        button(c, "qTpa", cx + 12 + bw * 2, y, bw, 18, req > 0 ? "Accept TP (" + req + ")" : "No TP requests", req > 0 ? 3 : 0, req > 0, () -> send("tpaccept"));
        button(c, "qHelp", cx + 16 + bw * 3, y, bw, 18, "All commands", 0, true, () -> send("fracture help"));

        // online + far lands
        y += 28;
        int half = (cw - 12) / 2;
        card(c, cx + 4, y, half, ch - (y - cy) - 4);
        c.drawText(textRenderer, "Online now", cx + 10, y + 6, Ui.TEXT, false);
        int ly = y + 20;
        for (String p : strings(arr("players"))) {
            if (ly > cy + ch - 14) break;
            c.fill(cx + 10, ly + 2, cx + 14, ly + 6, Ui.GREEN);
            c.drawText(textRenderer, p, cx + 18, ly, Ui.MUTED, false);
            ly += 11;
        }
        card(c, cx + 8 + half, y, half, ch - (y - cy) - 4);
        c.drawText(textRenderer, "☄ The Far Lands", cx + 14 + half, y + 6, Ui.TEXT, false);
        List<String> outs = strings(arr("outposts"));
        if (outs.isEmpty()) {
            c.drawText(textRenderer, "Outposts hide " + num(data, "farLandsDistance", 1500) + "+ blocks out.", cx + 14 + half, y + 20, Ui.MUTED, false);
            c.drawText(textRenderer, "Find one: free Orbital Cores!", cx + 14 + half, y + 31, Ui.DIM, false);
        } else {
            int oy = y + 20;
            for (String o : outs) { if (oy > cy + ch - 14) break; c.drawText(textRenderer, "Outpost at " + o, cx + 14 + half, oy, Ui.CYAN, false); oy += 11; }
        }
    }

    // ================================================================== BOTS

    void bots(DrawContext c, long now) {
        List<String> weapons = strings(arr("weapons")), armors = strings(arr("armors")), skins = strings(arr("skins")), builds = strings(arr("builds"));
        if (weapons.isEmpty()) weapons = List.of("diamond_sword");
        if (armors.isEmpty()) armors = List.of("diamond");
        if (skins.isEmpty()) skins = List.of("auto");
        int fw = 176;
        card(c, cx + 2, cy, fw, ch);
        title(c, "Summon a bot", cx + 8, cy + 6);

        // 3D preview that looks at your mouse
        if (preview != null) {
            preview.setSkin(skins.get(skin % skins.size()));
            preview.equipStack(EquipmentSlot.MAINHAND, item(weapons.get(weapon % weapons.size())));
            String a = armors.get(armor % armors.size());
            String[] parts = switch (a) { case "leather" -> new String[]{"leather"}; case "chain" -> new String[]{"chainmail"}; case "gold" -> new String[]{"golden"}; default -> new String[]{a}; };
            String pre = parts[0];
            boolean none = a.equals("none");
            preview.equipStack(EquipmentSlot.HEAD, none ? ItemStack.EMPTY : item(pre + "_helmet"));
            preview.equipStack(EquipmentSlot.CHEST, none ? ItemStack.EMPTY : item(pre + "_chestplate"));
            preview.equipStack(EquipmentSlot.LEGS, none ? ItemStack.EMPTY : item(pre + "_leggings"));
            preview.equipStack(EquipmentSlot.FEET, none ? ItemStack.EMPTY : item(pre + "_boots"));
            preview.setCustomName(Text.literal(nameField.getText()));
            int bx = cx + 6, by = cy + 20;
            c.fillGradient(bx, by, bx + 56, by + 88, 0x40B04CFF, 0x10000000);
            // entity previews are placed in real screen pixels, so apply the menu's shrink by hand
            InventoryScreen.drawEntity(c, Math.round(bx * k), Math.round(by * k), Math.round((bx + 56) * k), Math.round((by + 88) * k),
                Math.max(1, Math.round(34 * k)), 0.0625f, mouseX * k, mouseY * k, preview);
        }

        int fx = cx + 66, y = cy + 20;
        nameField.setVisible(true);
        nameField.setX(fx); nameField.setY(y); nameField.setWidth(fw - 70);
        button(c, "dice", fx + fw - 70 - 15, y + 1, 14, 14, "?", 0, true, () -> nameField.setText(randomName()));
        nameField.setWidth(fw - 88);
        y += 20;
        for (int i = 0; i < 4; i++) {
            int ii = i;
            String l = DIFFS[i].substring(0, 1).toUpperCase() + DIFFS[i].substring(1);
            pill(c, "d" + i, fx + (i % 2) * 52, y + (i / 2) * 16, l, diff == i, DIFF_COL[i], () -> diff = ii);
        }
        y += 32;
        List<String> W = weapons, A = armors, S = skins;
        cycler(c, "wpn", fx, y, fw - 70, "Weapon", pretty(W.get(weapon % W.size())), item(W.get(weapon % W.size())), () -> weapon = (weapon + 1) % W.size());
        y += 18;
        cycler(c, "arm", fx, y, fw - 70, "Armor", pretty(A.get(armor % A.size())), item(armorIcon(A.get(armor % A.size()))), () -> armor = (armor + 1) % A.size());
        y = cy + 112;
        boolean hasKit = !botKit.isEmpty();
        cycler(c, "bkit", cx + 6, y, fw - (hasKit ? 26 : 8), "Kit", hasKit ? botKitName : "none (pick one)", hasKit ? item(botKitIcon) : new ItemStack(Items.CHEST),
            () -> { pickKitForBot = true; switchTo("KITS"); });
        if (hasKit) button(c, "bkitX", cx + fw - 18, y, 16, 16, "✖", 2, true, () -> { botKit = ""; botKitName = ""; });
        y += 18;
        int cw2 = (fw - 12) / 2;
        cycler(c, "skn", cx + 6, y, cw2, "Skin", pretty(S.get(skin % S.size()).replace("fracture_", "")), ItemStack.EMPTY, () -> skin = (skin + 1) % S.size());
        cycler(c, "tm", cx + 10 + cw2, y, cw2, "Team", TEAMS[team], ItemStack.EMPTY, () -> team = (team + 1) % TEAMS.length);
        y += 20;
        button(c, "summon", cx + 6, y, fw - 8, 22, "⚡ SUMMON " + Ui.trim(textRenderer, nameField.getText().isEmpty() ? "BOT" : nameField.getText().toUpperCase(), 80), 1,
            !nameField.getText().isEmpty(), () -> {
                String n = nameField.getText().replaceAll("[^A-Za-z0-9_]", "");
                if (n.isEmpty()) return;
                send("bot summon " + n + " " + DIFFS[diff]);
                String w = W.get(weapon % W.size()), a = A.get(armor % A.size()), s = S.get(skin % S.size());
                send("bot set " + n + " weapon " + w);
                send("bot set " + n + " armor " + a);
                send("bot set " + n + " skin " + s);
                if (team > 0) send("bot set " + n + " team " + TEAMS[team]);
                if (!botKit.isEmpty()) send("bot set " + n + " kit " + botKit);
                Ui.ping(1.6f);
                nameField.setText(randomName());
            });
        y += 26;
        int hw = (fw - 12) / 2;
        button(c, "squad", cx + 6, y, hw - 16, 18, "Squad x" + squadCount, 0, true, () -> send("bot squad " + squadCount + " " + DIFFS[diff] + (botKit.isEmpty() ? "" : " Bot " + botKit)));
        button(c, "squad+", cx + 6 + hw - 14, y, 14, 18, "+", 0, true, () -> squadCount = squadCount % 8 + 1);
        button(c, "duel", cx + 10 + hw, y, hw, 18, "Duel " + DIFFS[diff], 2, true, () -> { send("bot duel " + DIFFS[diff] + " " + W.get(weapon % W.size())); close(); });
        y += 24;
        // builder
        if (!builds.isEmpty()) {
            c.drawText(textRenderer, "⚒ Bot builders", cx + 8, y, Ui.TEXT, false);
            y += 12;
            List<String> B = builds;
            cycler(c, "bld", cx + 6, y, fw - 8, "Build", B.get(buildIdx % B.size()).replace('_', ' '), new ItemStack(Items.BRICKS), () -> buildIdx = (buildIdx + 1) % B.size());
            y += 18;
            button(c, "bldGo", cx + 6, y, hw + 20, 16, "Build with " + buildBots + " bots", 3, true, () -> { send("bot build " + B.get(buildIdx % B.size()) + " " + buildBots); close(); });
            button(c, "bldN", cx + 30 + hw, y, 18, 16, "+", 0, true, () -> buildBots = buildBots % 8 + 1);
            button(c, "bldStop", cx + 52 + hw, y, fw - hw - 54, 16, "Stop", 2, true, () -> send("bot build stop"));
        }

        // live bot list
        int lx = cx + fw + 8, lw = cw - fw - 10;
        card(c, lx, cy, lw, ch);
        JsonArray list = arr("bots");
        title(c, "Live bots (" + list.size() + ")", lx + 6, cy + 6);
        if (bool(data, "op")) button(c, "rmall", lx + lw - 70, cy + 4, 64, 14, "Remove all", 2, list.size() > 0, () -> send("bot removeall"));
        int rowH = BOT_ROW, top = cy + 22, visible = ch - 26;
        int maxScroll = Math.max(0, list.size() * rowH - visible);
        int sc = Math.min(scroll.getOrDefault(Tab.BOTS, 0), maxScroll);
        scroll.put(Tab.BOTS, sc);
        c.enableScissor(lx + 1, top, lx + lw - 1, cy + ch - 2);
        int ry = top - sc;
        if (list.isEmpty()) c.drawText(textRenderer, "No bots yet. Summon one!", lx + 8, top + 6, Ui.DIM, false);
        for (JsonElement el : list) {
            JsonObject b = el.getAsJsonObject();
            if (ry + rowH >= top && ry <= cy + ch) botRow(c, b, lx + 4, ry, lw - 8, now);
            ry += rowH;
        }
        c.disableScissor();
        if (maxScroll > 0) {
            int bh = Math.max(12, visible * visible / (list.size() * rowH));
            int by = top + (int) ((visible - bh) * (sc / (float) maxScroll));
            c.fill(lx + lw - 3, by, lx + lw - 1, by + bh, Ui.alpha(Ui.PURPLE, 0.8f));
        }
    }

    void botRow(DrawContext c, JsonObject b, int x, int y, int w, long now) {
        String name = str(b, "name", "?");
        boolean mine = bool(b, "mine") || bool(data, "op");
        String d = str(b, "difficulty", "NORMAL");
        int dc = DIFF_COL[Math.max(0, Arrays.asList("EASY", "NORMAL", "HARD", "INSANE").indexOf(d))];
        int h = BOT_ROW - 3;
        float hv = hov("row" + name, x, y, w, h);
        Ui.panel(c, x, y, w, h, Ui.lerp(0x80181226, Ui.CARD_HI, hv), Ui.lerp(Ui.LINE, dc, hv));
        c.fill(x + 1, y + 1, x + 3, y + h - 1, dc);
        c.drawItem(item(str(b, "weapon", "")), x + 6, y + 5);
        String team = str(b, "team", "");
        c.drawText(textRenderer, Ui.trim(textRenderer, name, w - 70), x + 26, y + 4, Ui.TEXT, true);
        int hp = num(b, "hp", 20), max = Math.max(1, num(b, "maxHp", 20));
        String hpS = hp + "/" + max + "❤";
        c.drawText(textRenderer, hpS, x + w - 6 - textRenderer.getWidth(hpS), y + 4, Ui.lerp(0xFFFF3B6B, 0xFF5CF2B4, hp / (float) max), false);
        int dist = num(b, "dist", -1);
        String tag = d.toLowerCase() + " · " + str(b, "mode", "").toLowerCase() + (team.isEmpty() ? "" : " · " + team) + (dist >= 0 ? " · " + dist + "m" : "");
        c.drawText(textRenderer, Ui.trim(textRenderer, tag, w - 32), x + 26, y + 14, Ui.MUTED, false);
        Ui.bar(c, x + 26, y + 24, w - 32, 2, hp / (float) max, 0xFFFF3B6B, 0xFF5CF2B4);
        if (!mine) return;
        String mode = str(b, "mode", "");
        String[] labels = {"Here", "Follow", "Guard", mode.equals("FREEZE") ? "Unfreeze" : "Freeze"};
        String[] cmds = {"bot tp " + name, "bot follow " + name, "bot guard " + name, mode.equals("FREEZE") ? "bot unfreeze " + name : "bot freeze " + name};
        int by = y + 29, bx = x + 6, avail = w - 12 - 16;
        int bw = (avail - 3 * 3) / 4;
        for (int i = 0; i < 4; i++) {
            String cmd = cmds[i];
            button(c, "b" + i + name, bx, by, bw, 13, labels[i], 0, true, () -> send(cmd));
            bx += bw + 3;
        }
        button(c, "rm" + name, x + w - 20, by, 14, 13, "✖", 2, true, () -> send("bot remove " + name));
    }

    void cycler(DrawContext c, String id, int x, int y, int w, String label, String value, ItemStack icon, Runnable next) {
        float hv = hov(id, x, y, w, 16);
        Ui.panel(c, x, y, w, 16, Ui.lerp(0x80181226, Ui.CARD_HI, hv), Ui.lerp(Ui.LINE, Ui.PURPLE, hv));
        c.drawText(textRenderer, label, x + 4, y + 4, Ui.DIM, false);
        int vx = x + 4 + textRenderer.getWidth(label) + 6;
        if (!icon.isEmpty()) {
            c.getMatrices().pushMatrix();
            c.getMatrices().translate(vx, y);
            c.getMatrices().scale(0.75f, 0.75f);
            c.drawItem(icon, 0, 2);
            c.getMatrices().popMatrix();
            vx += 13;
        }
        c.drawText(textRenderer, Ui.trim(textRenderer, value, x + w - vx - 10), vx, y + 4, Ui.TEXT, false);
        c.drawText(textRenderer, "›", x + w - 8, y + 4, Ui.lerp(Ui.DIM, Ui.PURPLE, hv), false);
        addHot(x, y, w, 16, next);
    }

    static String pretty(String id) {
        String s = id.replace('_', ' ');
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static String armorIcon(String a) {
        return switch (a) { case "none" -> "barrier"; case "chain" -> "chainmail_chestplate"; case "gold" -> "golden_chestplate"; default -> a + "_chestplate"; };
    }

    // ================================================================== ORBITALS

    void orbitals(DrawContext c, long now) {
        JsonObject s = obj("orbital");
        JsonArray cannons = arr("cannons");
        if (selectedCannon == null && MenuState.updatedAt == 0) { c.drawText(textRenderer, "Loading...", cx + 8, cy + 8, Ui.DIM, false); return; }
        if (selectedCannon == null) selectedCannon = str(s, "selected", "ORBITAL");
        int gw = 150;
        card(c, cx + 2, cy, gw, ch);
        title(c, "Cannons", cx + 8, cy + 6);
        int y = cy + 22;
        Item[] icons = {Items.TNT, Items.TARGET, Items.ZOMBIE_HEAD, Items.ENDER_EYE, Items.ENDER_PEARL, Items.OBSIDIAN, Items.FISHING_ROD};
        int i = 0;
        for (JsonElement el : cannons) {
            JsonObject k = el.getAsJsonObject();
            String id = str(k, "id", "");
            boolean sel = id.equals(selectedCannon);
            float hv = hov("can" + id, cx + 6, y, gw - 8, 22);
            Ui.panel(c, cx + 6, y, gw - 8, 22, sel ? Ui.CARD_HI : Ui.lerp(0x80181226, Ui.CARD_HI, hv), sel ? Ui.pulse(now, Ui.PURPLE, Ui.RED) : Ui.lerp(Ui.LINE, Ui.PURPLE, hv));
            c.drawItem(new ItemStack(icons[Math.min(i, icons.length - 1)]), cx + 9, y + 3);
            c.drawText(textRenderer, str(k, "title", id), cx + 29, y + 7, sel ? Ui.TEXT : Ui.MUTED, false);
            addHot(cx + 6, y, gw - 8, 22, () -> { selectedCannon = id; s.addProperty("selected", id); send("orbital set selected " + id); });
            y += 25; i++;
        }

        // settings for the selected cannon
        int sx = cx + gw + 8, sw = cw - gw - 10;
        card(c, sx, cy, sw, ch);
        String desc = "";
        String titleS = selectedCannon;
        for (JsonElement el : cannons) if (str(el.getAsJsonObject(), "id", "").equals(selectedCannon)) { desc = str(el.getAsJsonObject(), "desc", ""); titleS = str(el.getAsJsonObject(), "title", titleS); }
        Ui.gradientText(c, textRenderer, titleS.toUpperCase(), sx + 8, cy + 7, Ui.PURPLE, Ui.RED, now, true);
        int ty = cy + 20;
        for (var line : textRenderer.wrapLines(Text.literal(desc), sw - 16)) { c.drawText(textRenderer, line, sx + 8, ty, Ui.MUTED, false); ty += 10; }
        y = ty + 6;
        int x = sx + 8;
        switch (selectedCannon) {
            case "ORBITAL" -> {
                c.drawText(textRenderer, "Shot", x, y + 3, Ui.MUTED, false);
                int px2 = x + 74;
                px2 += pill(c, "shotS", px2, y, "Stab", str(s, "shot", "NUKE").equals("STAB"), Ui.CYAN, () -> set(s, "shot", "STAB")) + 4;
                pill(c, "shotN", px2, y, "Nuke", str(s, "shot", "NUKE").equals("NUKE"), Ui.RED, () -> set(s, "shot", "NUKE"));
                y += 20;
                if (str(s, "shot", "NUKE").equals("STAB")) stepper(c, "depth", x, y, "Depth", "" + num(s, "stabDepth", 24), () -> set(s, "stabDepth", "" + (num(s, "stabDepth", 24) - 4)), () -> set(s, "stabDepth", "" + (num(s, "stabDepth", 24) + 4)));
                else stepper(c, "rings", x, y, "Rings", "" + num(s, "nukeRings", 5), () -> set(s, "nukeRings", "" + (num(s, "nukeRings", 5) - 1)), () -> set(s, "nukeRings", "" + (num(s, "nukeRings", 5) + 1)));
                y += 20;
                preview(c, sx + sw - 74, cy + ch - 100, str(s, "shot", "NUKE").equals("STAB") ? null : RadarPattern.RINGS, 4 + num(s, "nukeRings", 5) * 3, now);
            }
            case "RADAR" -> {
                c.drawText(textRenderer, "Formation", x, y + 3, Ui.MUTED, false);
                y += 16;
                int px2 = x;
                for (String p : strings(arr("patterns"))) {
                    String lab = pretty(p.toLowerCase());
                    int w = textRenderer.getWidth(lab) + 10;
                    if (px2 + w > sx + sw - 84) { px2 = x; y += 17; }
                    px2 += pill(c, "pat" + p, px2, y, lab, str(s, "radarPattern", "RINGS").equals(p), Ui.PURPLE, () -> set(s, "pattern", p)) + 4;
                }
                y += 22;
                stepper(c, "rad", x, y, "Radius", "" + num(s, "radarRadius", 16), () -> set(s, "radius", "" + (num(s, "radarRadius", 16) - 2)), () -> set(s, "radius", "" + (num(s, "radarRadius", 16) + 2)));
                y += 20;
                preview(c, sx + sw - 74, cy + ch - 100, RadarPattern.parse(str(s, "radarPattern", "RINGS")), num(s, "radarRadius", 16), now);
            }
            case "MOB" -> {
                List<String> mobs = strings(arr("mobs"));
                c.drawText(textRenderer, "Mob", x, y + 3, Ui.MUTED, false);
                y += 16;
                int px2 = x;
                for (String mb : mobs) {
                    String lab = pretty(mb);
                    int w = textRenderer.getWidth(lab) + 10;
                    if (px2 + w > sx + sw - 8) { px2 = x; y += 17; }
                    px2 += pill(c, "mob" + mb, px2, y, lab, str(s, "mob", "zombie").equals(mb), mb.equals("warden") ? Ui.RED : Ui.GREEN, () -> set(s, "mob", mb)) + 4;
                }
                y += 22;
                stepper(c, "mc", x, y, "How many", "" + num(s, "mobCount", 6), () -> set(s, "mobCount", "" + (num(s, "mobCount", 6) - 1)), () -> set(s, "mobCount", "" + (num(s, "mobCount", 6) + 1)));
                y += 20;
            }
            case "VOID_PEARL" -> {
                c.drawText(textRenderer, "Expanded wave (9 stalkers)", x, y + 2, Ui.MUTED, false);
                toggle(c, "exp", sx + sw - 36, y, bool(s, "expanded"), () -> set(s, "expanded", "" + !bool(s, "expanded")));
                y += 18;
                c.drawText(textRenderer, "Aim at a player, or near one.", x, y, Ui.DIM, false);
                y += 14;
            }
            case "PEARL_360" -> {
                c.drawText(textRenderer, "Aim anywhere up to the cannon range.", x, y, Ui.DIM, false);
                y += 12;
                c.drawText(textRenderer, "24 pearls fly out, then you land there.", x, y, Ui.DIM, false);
                y += 14;
            }
            case "PORTAL" -> {
                stepper(c, "portals", x, y, "Portals", "" + num(s, "portals", 4), () -> set(s, "portals", "" + (num(s, "portals", 4) - 1)), () -> set(s, "portals", "" + (num(s, "portals", 4) + 1)));
                y += 20;
                c.drawText(textRenderer, "Block damage", x, y + 2, Ui.MUTED, false);
                toggle(c, "pdmg", sx + sw - 36, y, bool(s, "portalBlockDamage"), () -> set(s, "portaldamage", "" + !bool(s, "portalBlockDamage")));
                y += 18;
                c.drawText(textRenderer, "Break portals afterwards", x, y + 2, Ui.MUTED, false);
                toggle(c, "pbrk", sx + sw - 36, y, bool(s, "breakPortals"), () -> set(s, "breakportals", "" + !bool(s, "breakPortals")));
                y += 18;
            }
            case "STASIS" -> {
                c.drawText(textRenderer, "Bring guards", x, y + 2, Ui.MUTED, false);
                toggle(c, "grd", sx + sw - 36, y, bool(s, "stasisGuards"), () -> set(s, "guards", "" + !bool(s, "stasisGuards")));
                y += 18;
                stepper(c, "gc", x, y, "Guards", "" + num(s, "guardCount", 3), () -> set(s, "guardCount", "" + (num(s, "guardCount", 3) - 1)), () -> set(s, "guardCount", "" + (num(s, "guardCount", 3) + 1)));
                y += 20;
            }
            default -> {}
        }

        // cooldown + link
        int by = cy + ch - 46;
        long cd = num(data, "cooldown", 0), cdMax = Math.max(1, num(data, "cooldownMax", 60));
        c.drawText(textRenderer, cd > 0 ? "Recharging: " + cd + "s" : "☄ Cannon ready", sx + 8, by - 12, cd > 0 ? Ui.GOLD : Ui.GREEN, false);
        Ui.bar(c, sx + 8, by - 2, sw - 96, 4, 1f - cd / (float) cdMax, Ui.PURPLE, Ui.RED);
        boolean allowed = bool(data, "orbitalsAllowed");
        button(c, "link", sx + 8, by + 6, sw - 96, 22, allowed ? "☄ LINK " + titleS.toUpperCase() + " ROD" : "Orbitals are op-only here", 1, allowed,
            () -> { send("orbital link " + selectedCannon); Ui.ping(0.7f); });
        c.drawText(textRenderer, bool(data, "op") ? "Free for operators." : "Costs: Fishing Rod + Orbital Core", sx + 8, by + 32, Ui.DIM, false);
    }

    void set(JsonObject s, String key, String value) {
        send("orbital set " + key + " " + value);
        // update locally right away so the menu feels instant (server confirms within a second)
        switch (key) {
            case "shot" -> s.addProperty("shot", value);
            case "pattern" -> s.addProperty("radarPattern", value);
            case "radius" -> s.addProperty("radarRadius", Math.max(4, Math.min(40, Integer.parseInt(value))));
            case "mob" -> s.addProperty("mob", value);
            case "mobCount" -> s.addProperty("mobCount", Math.max(1, Math.min(20, Integer.parseInt(value))));
            case "stabDepth" -> s.addProperty("stabDepth", Math.max(4, Math.min(64, Integer.parseInt(value))));
            case "nukeRings" -> s.addProperty("nukeRings", Math.max(1, Math.min(10, Integer.parseInt(value))));
            case "portals" -> s.addProperty("portals", Math.max(1, Math.min(8, Integer.parseInt(value))));
            case "guardCount" -> s.addProperty("guardCount", Math.max(1, Math.min(6, Integer.parseInt(value))));
            case "expanded" -> s.addProperty("expanded", Boolean.parseBoolean(value));
            case "portaldamage" -> s.addProperty("portalBlockDamage", Boolean.parseBoolean(value));
            case "breakportals" -> s.addProperty("breakPortals", Boolean.parseBoolean(value));
            case "guards" -> s.addProperty("stasisGuards", Boolean.parseBoolean(value));
            default -> {}
        }
        Ui.click();
    }

    /** Little radar screen showing where the TNT will land. */
    void preview(DrawContext c, int x, int y, RadarPattern p, int radius, long now) {
        int size = 66, r = size / 2;
        int ox = x + r, oy = y + r;
        Ui.panel(c, x, y, size, size, 0xE0080512, Ui.alpha(Ui.GREEN, 0.5f));
        for (int k = 1; k <= 3; k++) {
            int rr = r * k / 3 - 1;
            for (int a = 0; a < 60; a++) {
                double an = a * Math.PI * 2 / 60;
                c.fill(ox + (int) (Math.cos(an) * rr), oy + (int) (Math.sin(an) * rr), ox + (int) (Math.cos(an) * rr) + 1, oy + (int) (Math.sin(an) * rr) + 1, 0x4040FF90);
            }
        }
        double sweep = (now % 2400) / 2400.0 * Math.PI * 2;
        for (int k = 0; k < r - 1; k++) c.fill(ox + (int) (Math.cos(sweep) * k), oy + (int) (Math.sin(sweep) * k), ox + (int) (Math.cos(sweep) * k) + 1, oy + (int) (Math.sin(sweep) * k) + 1, 0xA040FF90);
        if (p == null) {
            c.fill(ox - 1, oy - 1, ox + 2, oy + 2, Ui.RED);
            c.drawText(textRenderer, "drill", ox - textRenderer.getWidth("drill") / 2, y + size - 10, Ui.MUTED, false);
            return;
        }
        double scale = (r - 3) / (double) Math.max(4, radius);
        for (Vec3d v : p.points(radius, 160)) {
            int dx = (int) Math.round(v.x * scale), dz = (int) Math.round(v.z * scale);
            double ang = Math.atan2(dz, dx);
            double diff = Math.abs(((ang - sweep) % (Math.PI * 2) + Math.PI * 3) % (Math.PI * 2) - Math.PI);
            int col = diff < 0.5 ? Ui.TEXT : Ui.RED;
            c.fill(ox + dx, oy + dz, ox + dx + 1, oy + dz + 1, col);
        }
    }

    // ================================================================== EVENTS

    void events(DrawContext c, long now) {
        JsonObject ev = obj("event");
        String phase = str(ev, "phase", "NONE");
        boolean op = bool(data, "op");
        card(c, cx + 2, cy, cw - 4, 92);
        if (phase.equals("NONE")) {
            title(c, "No event running", cx + 10, cy + 8);
            c.drawText(textRenderer, op ? "Start one below. Players join, then you press Start." : "Ask an operator to start an event!", cx + 10, cy + 26, Ui.MUTED, false);
        } else {
            Ui.gradientText(c, textRenderer, str(ev, "title", "Event").toUpperCase(), cx + 10, cy + 8, Ui.GOLD, Ui.RED, now, true);
            String info = phase.equals("LOBBY") ? "Lobby open · " + num(ev, "players", 0) + " joined" : phase.equals("COUNTDOWN") ? "Starting..." :
                switch (str(ev, "type", "")) {
                    case "FFA" -> num(ev, "alive", 0) + " alive · ring " + num(ev, "radius", 0) + "m";
                    case "BOSSRUSH" -> "Wave " + num(ev, "wave", 0) + " of 10";
                    default -> "Hold the hill alone to score";
                };
            c.drawText(textRenderer, info, cx + 10, cy + 22, Ui.MUTED, false);
            String names = String.join(", ", strings(arr(ev, "names")));
            c.drawText(textRenderer, Ui.trim(textRenderer, "Players: " + (names.isEmpty() ? "-" : names), cw - 24), cx + 10, cy + 34, Ui.DIM, false);
            int yy = cy + 46;
            for (JsonElement el : arr(ev, "scores")) {
                JsonObject sc = el.getAsJsonObject();
                c.drawText(textRenderer, str(sc, "name", "?") + ": " + num(sc, "score", 0), cx + 10, yy, Ui.GOLD, false);
                yy += 10;
            }
            boolean joined = bool(ev, "joined");
            button(c, "evJoin", cx + cw - 96, cy + 8, 84, 20, joined ? "Leave" : "Join", joined ? 2 : 3, true, () -> send(joined ? "event leave" : "event join"));
        }
        int y = cy + 100;
        card(c, cx + 2, y, cw - 4, ch - 100);
        title(c, "Event types", cx + 10, y + 8);
        String[][] types = {{"ffa", "⚔ Free-for-all", "Shrinking storm ring. Last one standing wins."},
            {"koth", "♛ King of the Hill", "Stand alone on the hill. First to 100 points."},
            {"bossrush", "⚙ Bot Boss Rush", "10 waves of bots. Boss bots on waves 5 and 10."}};
        int ty = y + 24;
        for (String[] t : types) {
            float hv = hov("evt" + t[0], cx + 8, ty, cw - 16, 30);
            Ui.panel(c, cx + 8, ty, cw - 16, 30, Ui.lerp(0x80181226, Ui.CARD_HI, hv), Ui.lerp(Ui.LINE, Ui.GOLD, hv));
            c.drawText(textRenderer, t[1], cx + 14, ty + 5, Ui.TEXT, true);
            c.drawText(textRenderer, t[2], cx + 14, ty + 17, Ui.MUTED, false);
            if (op) button(c, "evStart" + t[0], cx + cw - 70, ty + 7, 56, 16, "Open", 0, phase.equals("NONE"), () -> send("event " + t[0]));
            ty += 34;
        }
        if (op && !phase.equals("NONE")) {
            int bw = 80;
            button(c, "evGo", cx + 8, cy + ch - 24, bw, 18, "▶ Start", 1, phase.equals("LOBBY"), () -> send("event start"));
            button(c, "evBots", cx + 12 + bw, cy + ch - 24, bw, 18, "+4 bots", 0, true, () -> send("event addbots 4 " + DIFFS[diff]));
            button(c, "evStop", cx + 16 + bw * 2, cy + ch - 24, bw, 18, "■ Stop", 2, true, () -> send("event stop"));
        }
    }

    // ================================================================== LEADERBOARDS

    void boards(DrawContext c, long now) {
        JsonObject b = obj("boards");
        String[][] tabs = {{"kills", "Kills"}, {"botKills", "Bot kills"}, {"strikes", "Strikes"}, {"eventsWon", "Events won"}, {"deaths", "Deaths"}};
        int x = cx + 4;
        for (String[] t : tabs) x += pill(c, "bd" + t[0], x, cy + 2, t[1], board.equals(t[0]), Ui.GOLD, () -> board = t[0]) + 4;
        JsonArray list = arr(b, board);
        card(c, cx + 2, cy + 22, cw - 4, ch - 22);
        if (list.isEmpty()) { c.drawCenteredTextWithShadow(textRenderer, "Nobody on this board yet. Go make history!", cx + cw / 2, cy + 60, Ui.MUTED); return; }
        int max = Math.max(1, num(list.get(0).getAsJsonObject(), "value", 1));
        int y = cy + 30, rank = 1;
        int[] medal = {Ui.GOLD, 0xFFDDE3EA, 0xFFCD7F32};
        for (JsonElement el : list) {
            JsonObject r = el.getAsJsonObject();
            if (y > cy + ch - 20) break;
            int col = rank <= 3 ? medal[rank - 1] : Ui.MUTED;
            float grow = Math.min(1f, (now - tabChanged) / 500f);
            c.drawText(textRenderer, "#" + rank, cx + 10, y + 4, col, true);
            c.drawText(textRenderer, str(r, "name", "?"), cx + 34, y + 4, Ui.TEXT, false);
            int v = num(r, "value", 0);
            int bw = cw - 170;
            Ui.bar(c, cx + 130, y + 5, (int) (bw * grow), 6, v / (float) max, Ui.lerp(col, Ui.PURPLE, 0.4f), col);
            c.drawText(textRenderer, String.valueOf(v), cx + 136 + bw, y + 4, col, false);
            y += 18; rank++;
        }
    }

    // ================================================================== HOMES & TP

    /** Story mode: pick who you are and play the chapters. */
    void story(DrawContext c, long now) {
        JsonObject st = obj("story");
        title(c, "Unstable Story", cx + 4, cy + 2);
        if (!st.has("chapters")) {
            card(c, cx + 2, cy + 20, cw - 4, 40);
            c.drawText(textRenderer, "Story mode is not on this server.", cx + 10, cy + 30, Ui.MUTED, false);
            return;
        }
        boolean playing = bool(st, "playing");
        // Chapters | Fights switch (the Fight Simulator)
        int px = cx + 4 + textRenderer.getWidth("Unstable Story") + 14;
        px += pill(c, "stTabC", px, cy, "Chapters", !storyFights, Ui.CYAN, () -> storyFights = false) + 4;
        pill(c, "stTabF", px, cy, "⚔ Fight Simulator", storyFights, Ui.GOLD, () -> storyFights = true);
        if (storyFights) { fights(c, st, playing); return; }
        c.drawText(textRenderer, Ui.trim(textRenderer, "You play as: " + str(st, "characterName", "you") + "   ·   Friends near you join when you press Play.", cw - 90), cx + 4, cy + 16, Ui.DIM, false);
        if (playing) button(c, "stQuit", cx + cw - 64, cy, 60, 14, "Quit story", 2, true, () -> { send("story quit"); close(); });

        // who you are
        JsonArray chars = arr(st, "characters");
        int top = cy + 30, bw = Math.max(40, (cw - 8) / Math.max(1, chars.size()) - 3);
        String mine = str(st, "character", "me");
        for (int i = 0; i < chars.size(); i++) {
            JsonObject ch = chars.get(i).getAsJsonObject();
            String id = str(ch, "id", "");
            boolean sel = id.equals(mine);
            button(c, "stC" + id, cx + 2 + i * (bw + 3), top, bw, 16, Ui.trim(textRenderer, str(ch, "name", id), bw - 6), sel ? 3 : 0, !playing,
                () -> send("story character " + id));
        }
        for (int i = 0; i < chars.size(); i++) {
            JsonObject ch = chars.get(i).getAsJsonObject();
            if (str(ch, "id", "").equals(mine))
                c.drawText(textRenderer, Ui.trim(textRenderer, str(ch, "about", ""), cw - 8), cx + 4, top + 20, Ui.GOLD, false);
        }

        // chapters
        JsonArray list = arr(st, "chapters");
        int ltop = top + 34, h = ch - (ltop - cy), rowH = 34, colW = (cw - 10) / 2;
        int rows = (list.size() + 1) / 2;
        int sc = scrollBegin(c, "story", cx, ltop, cw, h, rows * (rowH + 4));
        for (int i = 0; i < list.size(); i++) {
            JsonObject b = list.get(i).getAsJsonObject();
            String id = str(b, "id", "");
            int x = cx + 2 + (i % 2) * (colW + 6), y = ltop + (i / 2) * (rowH + 4) - sc;
            if (y + rowH < ltop || y > ltop + h) continue;
            boolean done = bool(b, "done"), open = bool(b, "open");
            float hv = hov("stCh" + id, x, y, colW, rowH);
            Ui.panel(c, x, y, colW, rowH, Ui.lerp(0x80181226, Ui.CARD_HI, hv), Ui.lerp(Ui.LINE, done ? Ui.GREEN : open ? Ui.CYAN : Ui.LINE, hv));
            c.drawItem(new ItemStack(done ? Items.ENCHANTED_BOOK : open ? Items.WRITABLE_BOOK : Items.BOOK), x + 4, y + 4);
            c.drawText(textRenderer, Ui.trim(textRenderer, (i + 1) + ". " + str(b, "title", id), colW - 80), x + 24, y + 5, open ? Ui.TEXT : Ui.MUTED, false);
            c.drawText(textRenderer, Ui.trim(textRenderer, done ? "✔ Done · " + str(b, "arc", "") : open ? str(b, "arc", "") : "🔒 Finish the chapter before", colW - 80), x + 24, y + 18, done ? Ui.GREEN : open ? Ui.GOLD : Ui.MUTED, false);
            if (open && !playing) button(c, "stP" + id, x + colW - 50, y + 4, 46, 16, done ? "Replay" : "Play", 3, true, () -> { send("story play " + id); close(); });
        }
        scrollEnd(c);
    }

    /** The Fight Simulator: replay the big Unstable fights. Play opens a lobby in chat where you pick your side and fighter. */
    void fights(DrawContext c, JsonObject st, boolean playing) {
        JsonArray list = arr(st, "fights");
        boolean inFight = bool(st, "inFight");
        if (list.isEmpty()) { card(c, cx + 2, cy + 20, cw - 4, 40); c.drawText(textRenderer, "The Fight Simulator is not on this server.", cx + 10, cy + 30, Ui.MUTED, false); return; }
        int got = 0;
        for (int i = 0; i < list.size(); i++) got += num(list.get(i).getAsJsonObject(), "stars", 0);
        String total = "★ " + got + "/" + list.size() * 3;
        int tw = textRenderer.getWidth(total);
        c.drawText(textRenderer, total, cx + cw - 4 - tw, cy + 18, Ui.GOLD, false);
        c.drawText(textRenderer, Ui.trim(textRenderer, "Play as anyone. Friends take the other fighters, bots play the rest.", cw - 16 - tw), cx + 4, cy + 18, Ui.DIM, false);
        if (inFight) button(c, "fiLeave", cx + cw - 70, cy - 1, 66, 14, "Leave fight", 2, true, () -> { send("simulate leave"); close(); });
        int ltop = cy + 32, h = ch - (ltop - cy), rowH = 34, colW = (cw - 10) / 2;
        int rows = (list.size() + 1) / 2;
        int sc = scrollBegin(c, "fights", cx, ltop, cw, h, rows * (rowH + 4));
        for (int i = 0; i < list.size(); i++) {
            JsonObject b = list.get(i).getAsJsonObject();
            String id = str(b, "id", "");
            int x = cx + 2 + (i % 2) * (colW + 6), y = ltop + (i / 2) * (rowH + 4) - sc;
            if (y + rowH < ltop || y > ltop + h) continue;
            int stars = num(b, "stars", 0);
            String arc = str(b, "arc", "");
            float hv = hov("fi" + id, x, y, colW, rowH);
            Ui.panel(c, x, y, colW, rowH, Ui.lerp(0x80181226, Ui.CARD_HI, hv), Ui.lerp(Ui.LINE, stars == 3 ? Ui.GOLD : stars > 0 ? Ui.GREEN : Ui.CYAN, hv));
            c.drawItem(new ItemStack(arc.startsWith("Army") ? Items.WHITE_BANNER : arc.startsWith("Boss") ? Items.WITHER_SKELETON_SKULL : Items.IRON_SWORD), x + 4, y + 4);
            c.drawText(textRenderer, Ui.trim(textRenderer, str(b, "title", id), colW - 80), x + 24, y + 5, Ui.TEXT, false);
            c.drawText(textRenderer, "★".repeat(stars), x + 24, y + 18, Ui.GOLD, false);
            c.drawText(textRenderer, "☆".repeat(3 - stars), x + 24 + textRenderer.getWidth("★".repeat(stars)), y + 18, Ui.MUTED, false);
            String title = str(b, "title", id), vs = str(b, "vs", "");
            String sub = title.contains(" vs ") ? arc : vs; // a duel's title already says who fights
            c.drawText(textRenderer, Ui.trim(textRenderer, sub, colW - 112), x + 58, y + 18, Ui.MUTED, false);
            if (!playing && !inFight) button(c, "fiP" + id, x + colW - 50, y + 4, 46, 16, "Play", 3, true, () -> { send("simulate play " + id); close(); });
        }
        scrollEnd(c);
    }

    /** Unstable SMP builds the server owner added: teleport in to visit, or raid them. */
    void structures(DrawContext c, long now) {
        JsonObject st = obj("structures");
        JsonArray list = arr(st, "list");
        boolean op = bool(st, "op");
        title(c, "Structures (" + list.size() + ")", cx + 4, cy + 2);
        String hint = "Builds are in the Overworld. Visit = they leave you alone unless you hit them. Raid = everyone fights you. Top right: go to the Far Lands or the Underworld.";
        c.drawText(textRenderer, Ui.trim(textRenderer, hint, cw - 8), cx + 4, cy + 16, Ui.DIM, false);
        if (op) button(c, "stScan", cx + cw - 64, cy, 60, 14, "Scan files", 0, true, () -> send("structures scan"));
        // the two other worlds
        int wx = cx + cw - (op ? 200 : 136);
        button(c, "stFar", wx, cy, 64, 14, "Far Lands", 3, true, () -> { send("farlands"); close(); });
        button(c, "stUnder", wx + 66, cy, 68, 14, "Underworld", 2, true, () -> { send("underworld"); close(); });
        int top = cy + 30, h = ch - 30;
        if (list.isEmpty()) {
            card(c, cx + 2, top, cw - 4, 60);
            c.drawText(textRenderer, "No builds on this server yet.", cx + 10, top + 10, Ui.TEXT, false);
            c.drawText(textRenderer, Ui.trim(textRenderer, "Owner: put .litematic files in " + str(st, "folder", "config/fracture-smp/structures/"), cw - 20), cx + 10, top + 24, Ui.MUTED, false);
            c.drawText(textRenderer, "then press Scan files (or restart the server).", cx + 10, top + 36, Ui.MUTED, false);
            return;
        }
        int rowH = 50, colW = (cw - 10) / 2;
        int rows = (list.size() + 1) / 2;
        int sc = scrollBegin(c, "structures", cx, top, cw, h, rows * (rowH + 4));
        for (int i = 0; i < list.size(); i++) {
            JsonObject b = list.get(i).getAsJsonObject();
            String id = str(b, "id", "");
            int x = cx + 2 + (i % 2) * (colW + 6), y = top + (i / 2) * (rowH + 4) - sc;
            if (y + rowH < top || y > top + h) continue;
            boolean done = bool(b, "done");
            float hv = hov("st" + id, x, y, colW, rowH);
            Ui.panel(c, x, y, colW, rowH, Ui.lerp(0x80181226, Ui.CARD_HI, hv), Ui.lerp(Ui.LINE, done ? Ui.CYAN : Ui.GOLD, hv));
            c.drawItem(new ItemStack(done ? Items.FILLED_MAP : Items.MAP), x + 4, y + 4);
            c.drawText(textRenderer, Ui.trim(textRenderer, str(b, "name", id), colW - 110), x + 24, y + 4, Ui.TEXT, false);
            String fac = str(b, "faction", "");
            c.drawText(textRenderer, Ui.trim(textRenderer, fac.isEmpty() ? str(b, "size", "") : fac, colW - 110), x + 24, y + 14, Ui.GOLD, false);
            String sub = done ? str(b, "people", "") : str(b, "status", "");
            if (sub.isEmpty()) sub = str(b, "size", "");
            c.drawText(textRenderer, Ui.trim(textRenderer, sub, colW - 30), x + 24, y + 26, done ? Ui.MUTED : Ui.GOLD, false);
            String co = str(b, "coords", "");
            if (!co.isEmpty()) c.drawText(textRenderer, Ui.trim(textRenderer, "At " + co, colW - 30), x + 24, y + 37, Ui.CYAN, false);
            int bx = x + colW - 80;
            if (done) {
                button(c, "stGo" + id, bx, y + 4, 38, 16, "Visit", 3, true, () -> { send("structures tp " + id); close(); });
                if (bool(b, "raid")) button(c, "stRaid" + id, bx + 40, y + 4, 36, 16, "Raid", 2, true, () -> { send("structures raid " + id); close(); });
            } else if (op) {
                button(c, "stB" + id, bx + 30, y + 4, 46, 16, "Build", 0, true, () -> send("structures build " + id));
            }
        }
        scrollEnd(c);
    }

    void homes(DrawContext c, long now) {
        int half = (cw - 12) / 2;
        card(c, cx + 2, cy, half, ch);
        JsonArray hs = arr("homes");
        title(c, "Homes (" + hs.size() + "/" + num(data, "maxHomes", 5) + ")", cx + 8, cy + 6);
        homeField.setVisible(true);
        homeField.setX(cx + 8); homeField.setY(cy + 20); homeField.setWidth(half - 70);
        button(c, "sethome", cx + half - 58, cy + 20, 54, 16, "Set here", 3, true, () -> {
            String n = homeField.getText().isEmpty() ? "home" : homeField.getText().toLowerCase().replaceAll("[^a-z0-9_]", "");
            send("sethome " + n); homeField.setText("");
        });
        int y = cy + 42;
        for (JsonElement el : hs) {
            JsonObject h = el.getAsJsonObject();
            String n = str(h, "name", "home");
            if (y > cy + ch - 24) break;
            float hv = hov("home" + n, cx + 6, y, half - 8, 24);
            Ui.panel(c, cx + 6, y, half - 8, 24, Ui.lerp(0x80181226, Ui.CARD_HI, hv), Ui.lerp(Ui.LINE, Ui.CYAN, hv));
            c.drawItem(new ItemStack(Items.RED_BED), cx + 9, y + 4);
            c.drawText(textRenderer, n, cx + 28, y + 3, Ui.TEXT, false);
            c.drawText(textRenderer, str(h, "pos", "") + " · " + str(h, "dim", ""), cx + 28, y + 13, Ui.DIM, false);
            button(c, "go" + n, cx + half - 56, y + 5, 30, 14, "Go", 3, true, () -> { send("home " + n); close(); });
            button(c, "del" + n, cx + half - 24, y + 5, 16, 14, "✖", 2, true, () -> send("delhome " + n));
            y += 27;
        }
        if (hs.isEmpty()) c.drawText(textRenderer, "Type a name and press Set here.", cx + 8, y + 2, Ui.DIM, false);

        int rx = cx + half + 8;
        card(c, rx, cy, half, ch);
        title(c, "Teleport", rx + 6, cy + 6);
        int bw = (half - 16) / 2;
        button(c, "hSpawn", rx + 6, cy + 20, bw, 18, "Spawn", 0, true, () -> { send("spawn"); close(); });
        button(c, "hBack", rx + 10 + bw, cy + 20, bw, 18, "Back", 0, bool(data, "hasBack"), () -> { send("back"); close(); });
        int req = num(data, "tpaRequests", 0);
        if (req > 0) {
            button(c, "tAcc", rx + 6, cy + 42, bw, 18, "Accept (" + req + ")", 3, true, () -> send("tpaccept"));
            button(c, "tDen", rx + 10 + bw, cy + 42, bw, 18, "Deny", 2, true, () -> send("tpdeny"));
        }
        c.drawText(textRenderer, "Players", rx + 6, cy + 66, Ui.MUTED, false);
        y = cy + 78;
        String me = str(data, "me", "");
        for (String p : strings(arr("players"))) {
            if (p.equals(me)) continue;
            if (y > cy + ch - 18) break;
            c.drawText(textRenderer, p, rx + 8, y + 3, Ui.TEXT, false);
            button(c, "tpa" + p, rx + half - 84, y, 36, 14, "TPA", 0, true, () -> send("tpa " + p));
            button(c, "tph" + p, rx + half - 44, y, 38, 14, "Here", 0, true, () -> send("tpahere " + p));
            y += 17;
        }
        if (y == cy + 78) c.drawText(textRenderer, "Nobody else is online.", rx + 8, y, Ui.DIM, false);
    }

    // ================================================================== STAFF

    /** Buttons that need a second click within 3 seconds (kick, ban). */
    final Map<String, Long> confirm = new HashMap<>();

    void confirmButton(DrawContext c, String id, int x, int y, int w, String label, String command) {
        long at = confirm.getOrDefault(id, 0L);
        boolean armed = System.currentTimeMillis() - at < 3000;
        button(c, id, x, y, w, 14, armed ? "Sure?" : label, 2, true, () -> {
            if (armed) { send(command); confirm.remove(id); } else confirm.put(id, System.currentTimeMillis());
            Ui.click();
        });
    }

    void staff(DrawContext c, long now) {
        if (!bool(data, "op")) { tab = Tab.HOME; return; }
        JsonObject st = obj("staff"), we = obj("we"), bt = obj("battle");
        int half = (cw - 12) / 2;
        // ---- players
        card(c, cx + 2, cy, half, ch);
        title(c, "Players", cx + 8, cy + 6);
        c.drawText(textRenderer, "Kick and Ban ask twice", cx + half - 4 - textRenderer.getWidth("Kick and Ban ask twice"), cy + 7, Ui.DIM, false);
        int y = cy + 22, rows = 0, maxRows = Math.max(1, (ch - 30) / 17);
        JsonArray players = arr(st, "players");
        String me = str(data, "me", "");
        for (JsonElement e : players) {
            if (rows >= maxRows) { c.drawText(textRenderer, "+" + (players.size() - rows) + " more (use /mute, /freeze...)", cx + 8, y + 2, Ui.DIM, false); break; }
            JsonObject pl = e.getAsJsonObject();
            String n = str(pl, "name", "?");
            boolean muted = bool(pl, "muted"), frozen = bool(pl, "frozen"), isOp = bool(pl, "op");
            String tag = (isOp ? "★ " : "") + n + (bool(pl, "vanished") ? " (hidden)" : "");
            int bw = 34, bx = cx + half - 4 - bw * 4 - 6;
            c.drawText(textRenderer, Ui.trim(textRenderer, tag, bx - cx - 12), cx + 8, y + 3, muted ? Ui.GOLD : frozen ? Ui.RED : Ui.TEXT, false);
            if (!n.equals(me)) {
                button(c, "mu" + n, bx, y, bw, 14, muted ? "Unmute" : "Mute", muted ? 3 : 0, true, () -> send(muted ? "unmute " + n : "mute " + n + " 10m"));
                button(c, "fz" + n, bx + bw + 2, y, bw, 14, frozen ? "Thaw" : "Freeze", frozen ? 3 : 0, true, () -> send("freeze " + n));
                if (!isOp) {
                    confirmButton(c, "kk" + n, bx + (bw + 2) * 2, y, bw, "Kick", "kick " + n + " Kicked by staff");
                    confirmButton(c, "bn" + n, bx + (bw + 2) * 3, y, bw, "Ban 1d", "tempban " + n + " 1d");
                }
            }
            y += 17; rows++;
        }
        // ---- you, world edit, grief log, battles
        int rx = cx + half + 8, rw = half, ry = cy;
        card(c, rx, ry, rw, ch);
        title(c, "You", rx + 6, ry + 6);
        boolean vanished = bool(st, "vanished"), staffMode = bool(st, "staffMode");
        c.drawText(textRenderer, "Vanish", rx + 8, ry + 24, Ui.MUTED, false);
        toggle(c, "vanish", rx + 48, ry + 22, vanished, () -> { st.addProperty("vanished", !vanished); send("vanish " + (vanished ? "off" : "on")); Ui.click(); });
        button(c, "staffmode", rx + 82, ry + 20, rw - 88, 16, staffMode ? "Leave staff mode" : "Staff mode (vanish + fly)", staffMode ? 3 : 0, true, () -> send("staff"));

        int wy = ry + 42;
        title(c, "World Edit", rx + 6, wy);
        String sel = we.has("a") || we.has("b") ? str(we, "a", "?") + " → " + str(we, "b", "?") + (we.has("volume") ? "  (" + num(we, "volume", 0) + " blocks)" : "") : "Pick corners with the wand";
        c.drawText(textRenderer, Ui.trim(textRenderer, sel, rw - 14), rx + 8, wy + 15, Ui.DIM, false);
        int bw4 = (rw - 16 - 6) / 4;
        button(c, "wand", rx + 8, wy + 27, bw4, 14, "Wand", 1, true, () -> send("//wand"));
        button(c, "weundo", rx + 8 + bw4 + 2, wy + 27, bw4, 14, "Undo" + (num(we, "undo", 0) > 0 ? " " + num(we, "undo", 0) : ""), 0, num(we, "undo", 0) > 0, () -> send("//undo"));
        button(c, "weredo", rx + 8 + (bw4 + 2) * 2, wy + 27, bw4, 14, "Redo", 0, num(we, "redo", 0) > 0, () -> send("//redo"));
        button(c, "wedesel", rx + 8 + (bw4 + 2) * 3, wy + 27, bw4, 14, "Clear", 0, we.has("a") || we.has("b"), () -> send("//desel"));
        c.drawText(textRenderer, Ui.trim(textRenderer, "Type //set stone, //replace, //walls, //copy, //paste...", rw - 14), rx + 8, wy + 45, Ui.DIM, false);

        int gy = wy + 60;
        title(c, "Grief log", rx + 6, gy);
        int bw2 = (rw - 16 - 2) / 2;
        button(c, "grhere", rx + 8, gy + 14, bw2, 14, "Who changed this block?", 0, true, () -> send("grief here"));
        button(c, "grnear", rx + 8 + bw2 + 2, gy + 14, bw2, 14, "Changes near me", 0, true, () -> send("grief near 10"));

        int by = gy + 34;
        title(c, "Army battle", rx + 6, by);
        if (bool(bt, "on")) {
            String sc = "Red " + num(bt, "red", 0) + "  vs  Blue " + num(bt, "blue", 0);
            c.drawText(textRenderer, sc, rx + 8, by + 16, Ui.GOLD, false);
            button(c, "btstop", rx + rw - 60, by + 13, 52, 14, "Stop", 2, true, () -> send("bot battle stop"));
        } else {
            int bw3 = (rw - 16 - 4) / 3;
            button(c, "bt10", rx + 8, by + 14, bw3, 14, "10 vs 10", 0, true, () -> send("bot battle 10 mixed mixed normal"));
            button(c, "bt20", rx + 8 + bw3 + 2, by + 14, bw3, 14, "20 vs 20", 0, true, () -> send("bot battle 20 mixed mixed hard"));
            button(c, "btsa", rx + 8 + (bw3 + 2) * 2, by + 14, bw3, 14, "Swords v Bows", 0, true, () -> send("bot battle 15 sword archer normal"));
        }
        String last = str(bt, "last", "");
        if (!bool(bt, "on") && !last.isEmpty()) c.drawText(textRenderer, Ui.trim(textRenderer, "Last battle: " + last, rw - 14), rx + 8, by + 32, Ui.DIM, false);
    }

    // ================================================================== ADMIN

    void admin(DrawContext c, long now) {
        if (!bool(data, "op")) { tab = Tab.HOME; return; }
        JsonObject cfg = obj("config");
        int half = (cw - 12) / 2;
        int sc = scroll.getOrDefault(Tab.ADMIN, 0);
        card(c, cx + 2, cy, half, ch);
        title(c, "Server switches", cx + 8, cy + 6);
        JsonObject lag = obj("lag");
        if (lag.has("mspt")) {
            int lv = num(lag, "level", 0);
            String st = !bool(lag, "on") ? "off" : lv == 2 ? "very busy" : lv == 1 ? "busy" : "smooth";
            String l = dbl(lag, "mspt", 0) + "ms " + st + " · " + num(lag, "sleeping", 0) + " bots resting";
            c.drawText(textRenderer, Ui.trim(textRenderer, l, half - 96), cx + 92, cy + 7, lv == 2 ? Ui.RED : lv == 1 ? Ui.GOLD : Ui.GREEN, false);
        }
        String[][] toggles = {{"orbitalsEnabled", "Orbitals"}, {"orbitalsForEveryone", "Orbitals for everyone"}, {"orbitalBlockDamage", "Orbital block damage"},
            {"wardenNeedsOp", "Wardens need op"}, {"botsEnabled", "Bots"}, {"botsForEveryone", "Bots for everyone"}, {"combatLogEnabled", "Combat log"},
            {"deathChestEnabled", "Death chests"}, {"homesEnabled", "Homes"}, {"tpaEnabled", "TPA"}, {"outpostsEnabled", "Far Lands outposts"},
            {"kitsEnabled", "Kits"}, {"kitsForEveryone", "Kits for everyone"}, {"kitsReplaceInventory", "Kit replaces inventory"},
            {"lagStopper", "Lag stopper"}};
        String[][] numbers = {{"orbitalCooldownSeconds", "Cooldown (s)", "10"}, {"maxTntPerStrike", "Max TNT", "20"}, {"orbitalRange", "Range", "32"},
            {"spawnProtectionRadius", "Spawn protect", "16"}, {"botLimitPerPlayer", "Bots / player", "1"}, {"botLimitTotal", "Bots total", "10"},
            {"combatTagSeconds", "Combat tag (s)", "5"}, {"maxHomes", "Max homes", "1"}, {"teleportDelaySeconds", "TP delay (s)", "1"},
            {"lagMaxAwakeBots", "Bots thinking", "5"}};
        c.enableScissor(cx + 3, cy + 20, cx + half, cy + ch - 2);
        int y = cy + 22 - sc;
        for (String[] t : toggles) {
            c.drawText(textRenderer, t[1], cx + 8, y + 2, Ui.MUTED, false);
            boolean on = bool(cfg, t[0]);
            toggle(c, "cfg" + t[0], cx + half - 32, y, on, () -> { cfg.addProperty(t[0], !on); send("smp config " + t[0] + " " + !on); Ui.click(); });
            y += 15;
        }
        y += 4;
        for (String[] n : numbers) {
            int v = num(cfg, n[0], 0), step = Integer.parseInt(n[2]);
            stepper(c, "num" + n[0], cx + 8, y, n[1], "" + v,
                () -> { int nv = Math.max(0, v - step); cfg.addProperty(n[0], nv); send("smp config " + n[0] + " " + nv); },
                () -> { int nv = v + step; cfg.addProperty(n[0], nv); send("smp config " + n[0] + " " + nv); });
            y += 17;
        }
        c.disableScissor();
        int contentH = toggles.length * 15 + 4 + numbers.length * 17;
        scroll.put(Tab.ADMIN, Math.max(0, Math.min(sc, contentH - (ch - 24))));

        int rx = cx + half + 8;
        card(c, rx, cy, half, ch);
        title(c, "Banned items", rx + 6, cy + 6);
        banField.setVisible(true);
        banField.setX(rx + 6); banField.setY(cy + 20); banField.setWidth(half - 48);
        button(c, "ban", rx + half - 38, cy + 20, 32, 16, "Ban", 2, !banField.getText().isEmpty(), () -> { send("smp ban " + banField.getText().trim()); banField.setText(""); });
        int by = cy + 40;
        int bx = rx + 6;
        for (String id : strings(arr("banned"))) {
            ItemStack st = item(id);
            if (by > cy + 100) break;
            float hv = hov("bn" + id, bx, by, 18, 18);
            Ui.panel(c, bx, by, 18, 18, Ui.lerp(0x80181226, 0xC0501020, hv), Ui.RED);
            if (!st.isEmpty()) c.drawItem(st, bx + 1, by + 1);
            addHot(bx, by, 18, 18, () -> send("smp unban " + id));
            bx += 20;
            if (bx > rx + half - 24) { bx = rx + 6; by += 20; }
        }
        if (arr("banned").isEmpty()) c.drawText(textRenderer, "None. Try minecraft:mace", rx + 8, by + 4, Ui.DIM, false);
        else c.drawText(textRenderer, "Click an item to unban it.", rx + 8, cy + 104, Ui.DIM, false);
        int y2 = cy + 118;
        title(c, "Tools", rx + 6, y2);
        y2 += 16;
        int bw = (half - 16) / 2;
        button(c, "aRm", rx + 6, y2, bw, 16, "Remove bots", 2, true, () -> send("bot removeall"));
        button(c, "aStop", rx + 10 + bw, y2, bw, 16, "Stop builds", 0, true, () -> send("bot build stop"));
        y2 += 20;
        List<String> builds = strings(arr("builds"));
        if (!builds.isEmpty()) {
            cycler(c, "aBld", rx + 6, y2, half - 12, "Place", builds.get(buildIdx % builds.size()).replace('_', ' '), new ItemStack(Items.STRUCTURE_BLOCK), () -> buildIdx = (buildIdx + 1) % builds.size());
            y2 += 18;
            button(c, "aPlace", rx + 6, y2, half - 12, 16, "Place instantly", 1, true, () -> send("smp structure place " + builds.get(buildIdx % builds.size())));
            y2 += 20;
        }
        c.drawText(textRenderer, "Active strikes: " + num(data, "activeStrikes", 0), rx + 8, y2 + 2, Ui.DIM, false);
        button(c, "aSave", rx + half - 50, y2, 44, 14, "Save", 3, true, () -> send("smp save"));
    }

    // ================================================================== input

    /** Screen coordinates to the menu's own (possibly shrunk) coordinates. */
    Click scaled(Click click) { return k == 1 ? click : new Click(click.x() / k, click.y() / k, click.buttonInfo()); }

    @Override
    public boolean mouseReleased(Click click) { return super.mouseReleased(scaled(click)); }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) { return super.mouseDragged(scaled(click), dx / k, dy / k); }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        click = scaled(click);
        if (super.mouseClicked(click, doubled)) return true;
        double x = click.x(), y = click.y();
        // undo the open-animation scale (it is 1.0 after 220ms, so this is just for safety)
        for (int i = hot.size() - 1; i >= 0; i--) {
            Hot h = hot.get(i);
            if (x >= h.x && x < h.x + h.w && y >= h.y && y < h.y + h.h) {
                Ui.click();
                h.run.run();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        mx /= k; my /= k;
        for (int i = areas.size() - 1; i >= 0; i--) {
            Area a = areas.get(i);
            if (mx >= a.x && mx < a.x + a.w && my >= a.y && my < a.y + a.h) {
                scrolls.merge(a.key, (int) (-v * 18), (x, y) -> Math.max(0, Math.min(a.max, x + y)));
                return true;
            }
        }
        scroll.merge(tab, (int) (-v * 18), (a, b) -> Math.max(0, a + b));
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        boolean typing = nameField.isFocused() || homeField.isFocused() || banField.isFocused() || kitField.isFocused() || clanField.isFocused() || tagField.isFocused() || priceField.isFocused();
        if (!typing && FractureClient.MENU_KEY.matchesKey(input)) { close(); return true; }
        if (typing && input.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER) {
            if (homeField.isFocused() && !homeField.getText().isEmpty()) { send("sethome " + homeField.getText().toLowerCase()); homeField.setText(""); return true; }
            if (banField.isFocused() && !banField.getText().isEmpty()) { send("smp ban " + banField.getText().trim()); banField.setText(""); return true; }
            if (kitField.isFocused()) { extra.saveKit(); return true; }
            if (clanField.isFocused() || tagField.isFocused()) { plug.createClan(); return true; }
            if (priceField.isFocused()) { plug.sell(); return true; }
        }
        return super.keyPressed(input);
    }

    @Override
    public void close() {
        send("menuclose");
        super.close();
    }
}
