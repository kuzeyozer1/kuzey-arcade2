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
    public static KeyBinding MENU_KEY;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ModEntities.BOT, BotEntityRenderer::new);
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

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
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
            if (payload.open() && !(mc.currentScreen instanceof FractureMenuScreen)) mc.setScreen(new FractureMenuScreen());
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.ToastS2C.ID, (payload, ctx) -> ToastHud.push(payload.title(), payload.body(), payload.icon()));

        HudElementRegistry.addLast(Identifier.of(FractureSMP.MOD_ID, "toasts"), ToastHud::render);
    }
}
