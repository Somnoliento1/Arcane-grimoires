package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.WeightRig;
import com.arcanegrimoires.mob.HornedYetiEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

final class HornedYetiRenderer extends GeoEntityRenderer<HornedYetiEntity> {
    HornedYetiRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        // Five blocks from the ground to the tip of the horn.
        withScale(SCALE);
        shadowRadius = 2;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    private static final float SCALE = .92F;

    /** The death clip already lays the body down. */
    @Override
    protected float getDeathMaxRotation(HornedYetiEntity yeti) {
        return 0;
    }

    private static final class Model extends GeoModel<HornedYetiEntity> {
        private static final WeightRig WEIGHT = WeightRig.of("cadera").hips(.62F).torso("torso", .12F, .3F).head("cabeza", .35F)
                .leg("pierna_der", "canilla_der", "pie_der").leg("pierna_izq", "canilla_izq", "pie_izq")
                .arm("brazo_der", "antebrazo_der", 30, false).arm("brazo_izq", "antebrazo_izq", 30, false);
        private static final ResourceLocation GEO = ArcaneGrimoires.id("geo/horned_yeti.geo.json");
        private static final ResourceLocation TEXTURE = ArcaneGrimoires.id("textures/entity/horned_yeti.png");
        private static final ResourceLocation ANIMATIONS = ArcaneGrimoires.id("animations/horned_yeti.animation.json");

        @Override public ResourceLocation getModelResource(HornedYetiEntity yeti) { return GEO; }
        @Override public ResourceLocation getTextureResource(HornedYetiEntity yeti) { return TEXTURE; }
        @Override public ResourceLocation getAnimationResource(HornedYetiEntity yeti) { return ANIMATIONS; }

        /** No clip moves "cuello": it only carries the look direction, on top of the animated head. */
        @Override
        public void setCustomAnimations(HornedYetiEntity yeti, long instanceId, AnimationState<HornedYetiEntity> state) {
            var neck = getAnimationProcessor().getBone("cuello");
            var look = state.getData(DataTickets.ENTITY_MODEL_DATA);
            if (neck == null || look == null) return;
            boolean alive = !yeti.isDeadOrDying();
            neck.setRotX(alive ? Mth.clamp(look.headPitch(), -20, 20) * Mth.DEG_TO_RAD : 0);
            neck.setRotY(alive ? Mth.clamp(look.netHeadYaw(), -35, 35) * Mth.DEG_TO_RAD : 0);
            WEIGHT.apply(yeti, this, state.getPartialTick());
        }
    }
}
