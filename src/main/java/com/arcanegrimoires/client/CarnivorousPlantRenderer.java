package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.CarnivorousPlantEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

final class CarnivorousPlantRenderer extends GeoEntityRenderer<CarnivorousPlantEntity> {
    // The exported stem and crown rise 36 model pixels above the roots at rest.
    private static final float MODEL_HEIGHT = 36F / 16;

    CarnivorousPlantRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public void preRender(PoseStack stack, CarnivorousPlantEntity plant, BakedGeoModel model,
                          MultiBufferSource buffers, VertexConsumer vertices, boolean reRender,
                          float partial, int light, int overlay, int color) {
        this.withScale(plant.plantSize().height / MODEL_HEIGHT);
        super.preRender(stack, plant, model, buffers, vertices, reRender, partial, light, overlay, color);
    }

    @Override
    protected void applyRotations(CarnivorousPlantEntity plant, PoseStack stack, float age,
                                  float bodyYaw, float partial, float scale) {
        super.applyRotations(plant, stack, age, plant.anchorYaw(), partial, scale);
    }

    @Override
    public void renderRecursively(PoseStack stack, CarnivorousPlantEntity plant, GeoBone bone, RenderType type,
                                  MultiBufferSource buffers, VertexConsumer vertices, boolean reRender,
                                  float partial, int light, int overlay, int color) {
        float turn = switch (bone.getName()) {
            case "stem_low" -> plant.bodyTurn(partial);
            case "stem_high" -> plant.headTurn(partial) * .38F;
            case "main_head" -> plant.headTurn(partial) * .62F;
            default -> 0;
        };
        float animatedYaw = bone.getRotY();
        // The model faces -Z. Positive world yaw turns in the opposite direction.
        bone.setRotY(animatedYaw - turn * Mth.DEG_TO_RAD);
        try {
            super.renderRecursively(stack, plant, bone, type, buffers, vertices, reRender, partial, light, overlay, color);
        } finally {
            bone.setRotY(animatedYaw);
        }
    }

    @Override
    protected float getShadowRadius(CarnivorousPlantEntity plant) {
        return plant.phase() == CarnivorousPlantEntity.Phase.IDLE || plant.phase() == CarnivorousPlantEntity.Phase.BITE
                ? plant.plantSize().height * .26F : 0;
    }

    private static final class Model extends GeoModel<CarnivorousPlantEntity> {
        private static final ResourceLocation GEO = ArcaneGrimoires.id("geo/carnivorous_plant.geo.json");
        private static final ResourceLocation TEXTURE = ArcaneGrimoires.id("textures/entity/carnivorous_plant.png");
        private static final ResourceLocation ANIMATIONS = ArcaneGrimoires.id("animations/carnivorous_plant.animation.json");

        @Override public ResourceLocation getModelResource(CarnivorousPlantEntity plant) { return GEO; }
        @Override public ResourceLocation getTextureResource(CarnivorousPlantEntity plant) { return TEXTURE; }
        @Override public ResourceLocation getAnimationResource(CarnivorousPlantEntity plant) { return ANIMATIONS; }
    }
}
