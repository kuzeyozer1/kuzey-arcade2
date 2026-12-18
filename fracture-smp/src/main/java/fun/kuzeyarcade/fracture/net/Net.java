package fun.kuzeyarcade.fracture.net;

import fun.kuzeyarcade.fracture.FractureSMP;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** The three messages between the menu and the server. */
public final class Net {
    private Net() {}

    /** Client asks for fresh menu data. */
    public record MenuRequestC2S(String tab) implements CustomPayload {
        public static final Id<MenuRequestC2S> ID = new Id<>(Identifier.of(FractureSMP.MOD_ID, "menu_request"));
        public static final PacketCodec<RegistryByteBuf, MenuRequestC2S> CODEC = PacketCodec.tuple(PacketCodecs.STRING, MenuRequestC2S::tab, MenuRequestC2S::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Server sends everything the menu shows, as JSON. open=true also opens the menu. */
    public record MenuDataS2C(String json, boolean open) implements CustomPayload {
        public static final Id<MenuDataS2C> ID = new Id<>(Identifier.of(FractureSMP.MOD_ID, "menu_data"));
        public static final PacketCodec<RegistryByteBuf, MenuDataS2C> CODEC = PacketCodec.tuple(PacketCodecs.string(262144), MenuDataS2C::json, PacketCodecs.BOOLEAN, MenuDataS2C::open, MenuDataS2C::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** A menu button: runs one of the mod's commands as that player (so all permission checks still apply). */
    public record ActionC2S(String command) implements CustomPayload {
        public static final Id<ActionC2S> ID = new Id<>(Identifier.of(FractureSMP.MOD_ID, "action"));
        public static final PacketCodec<RegistryByteBuf, ActionC2S> CODEC = PacketCodec.tuple(PacketCodecs.STRING, ActionC2S::command, ActionC2S::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Corner toast. */
    public record ToastS2C(String title, String body, String icon) implements CustomPayload {
        public static final Id<ToastS2C> ID = new Id<>(Identifier.of(FractureSMP.MOD_ID, "toast"));
        public static final PacketCodec<RegistryByteBuf, ToastS2C> CODEC = PacketCodec.tuple(PacketCodecs.STRING, ToastS2C::title, PacketCodecs.STRING, ToastS2C::body, PacketCodecs.STRING, ToastS2C::icon, ToastS2C::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Ability key pressed: slot 1 = R (main power), 2 = V (second power). */
    public record AbilityC2S(int slot) implements CustomPayload {
        public static final Id<AbilityC2S> ID = new Id<>(Identifier.of(FractureSMP.MOD_ID, "ability"));
        public static final PacketCodec<RegistryByteBuf, AbilityC2S> CODEC = PacketCodec.tuple(PacketCodecs.VAR_INT, AbilityC2S::slot, AbilityC2S::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Small HUD info every second: coins, hearts/lives, powers and their cooldowns (JSON). */
    public record HudS2C(String json) implements CustomPayload {
        public static final Id<HudS2C> ID = new Id<>(Identifier.of(FractureSMP.MOD_ID, "hud"));
        public static final PacketCodec<RegistryByteBuf, HudS2C> CODEC = PacketCodec.tuple(PacketCodecs.string(32767), HudS2C::json, HudS2C::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(AbilityC2S.ID, AbilityC2S.CODEC);
        PayloadTypeRegistry.playS2C().register(HudS2C.ID, HudS2C.CODEC);
        PayloadTypeRegistry.playC2S().register(MenuRequestC2S.ID, MenuRequestC2S.CODEC);
        PayloadTypeRegistry.playC2S().register(ActionC2S.ID, ActionC2S.CODEC);
        PayloadTypeRegistry.playS2C().register(MenuDataS2C.ID, MenuDataS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(ToastS2C.ID, ToastS2C.CODEC);
    }
}
