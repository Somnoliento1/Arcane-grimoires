package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.WeightRig;
import com.arcanegrimoires.mob.GnomeEngineerEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

final class GnomeEngineerRenderer extends GeoEntityRenderer<GnomeEngineerEntity> {
    GnomeEngineerRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        // About one and a half blocks tall, hat included.
        withScale(.8F);
        shadowRadius = .38F;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    private static final class Model extends GeoModel<GnomeEngineerEntity> {
        private static final WeightRig WEIGHT = WeightRig.of("cadera").torso("torso", .4F, .85F).head("cabeza", .45F)
                .leg("pierna_d", "bota_d", null).leg("pierna_i", "bota_i", null)
                .arm("brazo_d", "antebrazo_d", 5.2F, false).arm("brazo_i", "antebrazo_i", 5.2F, false)
                .droop("sombrero_medio", .25F, .3F).droop("sombrero_punta", .3F, .3F);
        private static final ResourceLocation GEO = ArcaneGrimoires.id("geo/gnome_engineer.geo.json");
        private static final ResourceLocation TEXTURE = ArcaneGrimoires.id("textures/entity/gnome_engineer.png");
        private static final ResourceLocation ANIMATIONS = ArcaneGrimoires.id("animations/gnome_engineer.animation.json");

        @Override public ResourceLocation getModelResource(GnomeEngineerEntity gnome) { return GEO; }
        @Override public ResourceLocation getTextureResource(GnomeEngineerEntity gnome) { return TEXTURE; }
        @Override public ResourceLocation getAnimationResource(GnomeEngineerEntity gnome) { return ANIMATIONS; }

        @Override
        public void setCustomAnimations(GnomeEngineerEntity entity, long id, AnimationState<GnomeEngineerEntity> state) {
            WEIGHT.apply(entity, this, state.getPartialTick());
        }
    }
}
