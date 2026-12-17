package fun.kuzeyarcade.fracture.client;

import fun.kuzeyarcade.fracture.FractureSMP;
import fun.kuzeyarcade.fracture.bot.VoidStalkerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.feature.EyesFeatureRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** Tall shadow figure with glowing purple eyes. */
public class VoidStalkerRenderer extends BipedEntityRenderer<VoidStalkerEntity, PlayerEntityRenderState, PlayerEntityModel> {
    static final Identifier TEX = Identifier.of(FractureSMP.MOD_ID, "textures/entity/void_stalker.png");
    static final RenderLayer EYES = RenderLayers.eyes(Identifier.of(FractureSMP.MOD_ID, "textures/entity/void_stalker_eyes.png"));

    public VoidStalkerRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new PlayerEntityModel(ctx.getPart(new net.minecraft.client.render.entity.model.EntityModelLayer(Identifier.ofVanilla("player_slim"), "main")), true), 0.5f);
        this.addFeature(new EyesFeatureRenderer<>(this) {
            @Override public RenderLayer getEyesTexture() { return EYES; }
        });
    }

    @Override public PlayerEntityRenderState createRenderState() { return new PlayerEntityRenderState(); }
    @Override public Identifier getTexture(PlayerEntityRenderState state) { return TEX; }

    @Override
    protected void scale(PlayerEntityRenderState state, MatrixStack matrices) {
        matrices.scale(1.0f, 1.18f, 1.0f); // taller and thinner than a player
    }
}
