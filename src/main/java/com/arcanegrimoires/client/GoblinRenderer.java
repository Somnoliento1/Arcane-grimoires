package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.WeightRig;
import com.arcanegrimoires.worldgen.GoblinEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public final class GoblinRenderer<T extends GoblinEntity> extends GeoEntityRenderer<T> {
    private GoblinRenderer(EntityRendererProvider.Context context, String name, float scale) {
        super(context, new Model<>(name));
        withScale(scale);
        shadowRadius = .14F * scale;
    }

    /** The Blockbench export measures about nine pixels from boots to ear tips. */
    static GoblinRenderer<GoblinEntity> guard(EntityRendererProvider.Context context) {
        return new GoblinRenderer<>(context, "goblin", 2);
    }

    static <T extends GoblinEntity> GoblinRenderer<T> shaman(EntityRendererProvider.Context context) {
        var renderer = new GoblinRenderer<T>(context, "goblin_shaman", 2.15F);
        renderer.addRenderLayer(new AutoGlowingGeoLayer<>(renderer));
        return renderer;
    }

    @Override protected float getDeathMaxRotation(T goblin) { return 0; }

    private static final class Model<T extends GoblinEntity> extends GeoModel<T> {
        private final String name;
        private final ResourceLocation geo, skin, animations;

        Model(String name) {
            this.name = name;
            geo = ArcaneGrimoires.id("geo/" + name + ".geo.json");
            skin = ArcaneGrimoires.id("textures/entity/" + name + ".png");
            animations = ArcaneGrimoires.id("animations/" + name + ".animation.json");
        }

        @Override public ResourceLocation getModelResource(T goblin) { return geo; }
        @Override public ResourceLocation getTextureResource(T goblin) { return skin; }
        @Override public ResourceLocation getAnimationResource(T goblin) { return animations; }

        @Override
        public void setCustomAnimations(T entity, long id, AnimationState<T> state) {
            WeightRig.apply(name, entity, this, state.getPartialTick());
        }
    }
}
