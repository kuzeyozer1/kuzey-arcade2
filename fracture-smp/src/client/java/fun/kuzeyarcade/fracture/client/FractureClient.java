package fun.kuzeyarcade.fracture.client;

import fun.kuzeyarcade.fracture.FractureSMP;
import fun.kuzeyarcade.fracture.ModEntities;
import fun.kuzeyarcade.fracture.client.ui.FractureMenuScreen;
import fun.kuzeyarcade.fracture.net.Net;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class FractureClient implements ClientModInitializer {
    public static KeyBinding MENU_KEY, ABILITY_1, ABILITY_2, STORY_KEY;

    public static String keyName(int slot) {
        KeyBinding k = slot == 1 ? ABILITY_1 : ABILITY_2;
        String s = k == null ? (slot == 1 ? "R" : "V") : k.getBoundKeyLocalizedText().getString();
        return s.length() > 2 ? s.substring(0, 1) : s;
    }

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ModEntities.BOT, BotEntityRenderer::new);
        FractureMenuScreen.loadClientSettings();
        EntityRendererRegistry.register(ModEntities.VOID_STALKER, VoidStalkerRenderer::new);

        KeyBinding.Category cat = KeyBinding.Category.create(Identifier.of(FractureSMP.MOD_ID, "main"));
        MENU_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.fracture-smp.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_M, cat));

        // Dev/testing only: -Dfracture.autoMenu=HOME,BOTS,... opens the menu and walks through the tabs.
        String auto = System.getProperty("fracture.autoMenu");
        if (auto != null) {
            String[] tabs = auto.split(",");
            int[] t = {0};
            ClientTickEvents.END_CLIENT_TICK.register(mc -> {
                if (mc.player == null) return;
                t[0]++;
                int i = (t[0] - 200) / 100;
                if (t[0] >= 200 && (t[0] - 200) % 100 == 0 && i < tabs.length) {
                    FractureMenuScreen.openTab(tabs[i]);
                    if (ClientPlayNetworking.canSend(Net.MenuRequestC2S.ID)) ClientPlayNetworking.send(new Net.MenuRequestC2S(tabs[i].toLowerCase()));
                    mc.setScreen(new FractureMenuScreen());
                }
            });
        }

        ABILITY_1 = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.fracture-smp.ability1", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, cat));
        ABILITY_2 = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.fracture-smp.ability2", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, cat));
        // J opens the Story tab (not S: S walks backwards). Change it in Options > Controls.
        STORY_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.fracture-smp.story", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, cat));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (ABILITY_1.wasPressed()) if (mc.player != null && ClientPlayNetworking.canSend(Net.AbilityC2S.ID)) ClientPlayNetworking.send(new Net.AbilityC2S(1));
            while (ABILITY_2.wasPressed()) if (mc.player != null && ClientPlayNetworking.canSend(Net.AbilityC2S.ID)) ClientPlayNetworking.send(new Net.AbilityC2S(2));
            while (STORY_KEY.wasPressed()) {
                if (mc.player != null && mc.currentScreen == null) {
                    if (ClientPlayNetworking.canSend(Net.MenuRequestC2S.ID)) ClientPlayNetworking.send(new Net.MenuRequestC2S("story"));
                    else { FractureMenuScreen.openTab("story"); mc.setScreen(new FractureMenuScreen()); }
                }
            }
            while (MENU_KEY.wasPressed()) {
                if (mc.player != null && mc.currentScreen == null) {
                    if (ClientPlayNetworking.canSend(Net.MenuRequestC2S.ID)) ClientPlayNetworking.send(new Net.MenuRequestC2S("home"));
                    else mc.setScreen(new FractureMenuScreen()); // single player without server data yet
                }
            }
        });

        ClientPlayNetworking.registerGlobalReceiver(Net.MenuDataS2C.ID, (payload, ctx) -> {
            MenuState.update(payload.json());
            MinecraftClient mc = ctx.client();
            String tab = MenuState.str(MenuState.data, "openTab", "");
            if (payload.open() && !tab.isEmpty()) FractureMenuScreen.openTab(tab);
            if (payload.open() && !(mc.currentScreen instanceof FractureMenuScreen)) mc.setScreen(new FractureMenuScreen());
            else if (payload.open() && !tab.isEmpty() && mc.currentScreen instanceof FractureMenuScreen fs) fs.switchTo(tab);
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.HudS2C.ID, (payload, ctx) -> PowerHud.update(payload.json()));
        ClientPlayNetworking.registerGlobalReceiver(Net.ToastS2C.ID, (payload, ctx) -> ToastHud.push(payload.title(), payload.body(), payload.icon()));

        HudElementRegistry.addLast(Identifier.of(FractureSMP.MOD_ID, "toasts"), ToastHud::render);
        HudElementRegistry.addLast(Identifier.of(FractureSMP.MOD_ID, "powers"), PowerHud::render);
    }
}
