package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.workshop.PocketTurretEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

final class PocketTurretRenderer extends GeoEntityRenderer<PocketTurretEntity> {
    PocketTurretRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        shadowRadius = .4F;
    }

    private static final class Model extends GeoModel<PocketTurretEntity> {
        private static final ResourceLocation GEO = ArcaneGrimoires.id("geo/pocket_turret.geo.json");
        private static final ResourceLocation TEXTURE = ArcaneGrimoires.id("textures/entity/pocket_turret.png");
        private static final ResourceLocation ANIMATIONS = ArcaneGrimoires.id("animations/pocket_turret.animation.json");

        @Override public ResourceLocation getModelResource(PocketTurretEntity turret) { return GEO; }
        @Override public ResourceLocation getTextureResource(PocketTurretEntity turret) { return TEXTURE; }
        @Override public ResourceLocation getAnimationResource(PocketTurretEntity turret) { return ANIMATIONS; }

        @Override
        public void setCustomAnimations(PocketTurretEntity turret, long instanceId, AnimationState<PocketTurretEntity> state) {
            var head = getAnimationProcessor().getBone("head");
            var look = state.getData(DataTickets.ENTITY_MODEL_DATA);
            if (head == null || look == null) return;
            head.setRotX(look.headPitch() * Mth.DEG_TO_RAD);
            head.setRotY(look.netHeadYaw() * Mth.DEG_TO_RAD);
        }
    }
}
