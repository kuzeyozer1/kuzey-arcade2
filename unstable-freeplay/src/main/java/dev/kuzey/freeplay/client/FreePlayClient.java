package dev.kuzey.freeplay.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** Client only: press U (change it in Controls) to open the Free Play menu. Only works on servers with the mod. */
public final class FreePlayClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("unstablefreeplay", "main"));
		KeyMapping open = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.unstablefreeplay.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, cat));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (open.consumeClick()) {
				if (mc.player != null && mc.getConnection() != null) mc.getConnection().sendCommand("freeplay");
			}
		});
	}
}
