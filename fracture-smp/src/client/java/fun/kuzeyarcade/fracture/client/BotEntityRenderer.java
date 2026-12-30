package fun.kuzeyarcade.fracture.client;

import fun.kuzeyarcade.fracture.FractureSMP;
import fun.kuzeyarcade.fracture.bot.BotEntity;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.feature.ElytraFeatureRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.EquipmentModelData;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Draws bots with the normal player model, any skin, armor and held items. */
public class BotEntityRenderer extends BipedEntityRenderer<BotEntity, PlayerEntityRenderState, PlayerEntityModel> {
    static final List<String> VANILLA = List.of("steve", "alex", "ari", "efe", "kai", "makena", "noor", "sunny", "zuri");
    private final Map<Integer, Identifier> textures = new HashMap<>();

    public BotEntityRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new PlayerEntityModel(ctx.getPart(EntityModelLayers.PLAYER), false), 0.5f);
        this.addFeature(new ArmorFeatureRenderer<>(this,
            EquipmentModelData.mapToEntityModel(EntityModelLayers.PLAYER_EQUIPMENT, ctx.getEntityModels(), root -> new PlayerEntityModel(root, false)),
            ctx.getEquipmentRenderer()));
        this.addFeature(new ElytraFeatureRenderer<>(this, ctx.getEntityModels(), ctx.getEquipmentRenderer()));
    }

    public static Identifier textureFor(String skin, String name) {
        if (skin == null || skin.equals("auto")) skin = VANILLA.get(Math.floorMod(name == null ? 0 : name.hashCode(), VANILLA.size()));
        if (skin.startsWith("fracture_")) return Identifier.of(FractureSMP.MOD_ID, "textures/entity/bot/" + skin + ".png");
        if (!VANILLA.contains(skin)) skin = "steve";
        return Identifier.ofVanilla("textures/entity/player/wide/" + skin + ".png");
    }

    @Override
    public PlayerEntityRenderState createRenderState() { return new PlayerEntityRenderState(); }

    @Override
    public void updateRenderState(BotEntity bot, PlayerEntityRenderState state, float tickProgress) {
        super.updateRenderState(bot, state, tickProgress);
        state.id = bot.getId();
        String name = bot.getCustomName() == null ? "Bot" : bot.getCustomName().getString();
        textures.put(bot.getId(), textureFor(bot.skin(), name));
        if (textures.size() > 512) textures.clear();
    }

    @Override
    public Identifier getTexture(PlayerEntityRenderState state) {
        return textures.getOrDefault(state.id, Identifier.ofVanilla("textures/entity/player/wide/steve.png"));
    }
}
