package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.WeightRig;
import com.arcanegrimoires.mob.GrimoireMimicEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

final class GrimoireMimicRenderer extends GeoEntityRenderer<GrimoireMimicEntity> {
    GrimoireMimicRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        shadowRadius = .4F;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    /** The death clip already lays the body down. */
    @Override
    protected float getDeathMaxRotation(GrimoireMimicEntity mimic) {
        return 0;
    }

    private static final class Model extends GeoModel<GrimoireMimicEntity> {
        private static final ResourceLocation GEO = ArcaneGrimoires.id("geo/grimoire_mimic.geo.json");
        private static final ResourceLocation ANIMATIONS = ArcaneGrimoires.id("animations/grimoire_mimic.animation.json");

        @Override public ResourceLocation getModelResource(GrimoireMimicEntity mimic) { return GEO; }
        @Override public ResourceLocation getAnimationResource(GrimoireMimicEntity mimic) { return ANIMATIONS; }
        @Override public ResourceLocation getTextureResource(GrimoireMimicEntity mimic) {
            return ArcaneGrimoires.id("textures/entity/grimoire_mimic/" + mimic.book().id + ".png");
        }

        @Override
        public void setCustomAnimations(GrimoireMimicEntity mimic, long id, AnimationState<GrimoireMimicEntity> state) {
            if (mimic.phase() != GrimoireMimicEntity.Phase.DISGUISED) { WeightRig.apply("grimoire_mimic", mimic, this, state.getPartialTick()); }
        }
    }
}
