package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.WeightRig;
import com.arcanegrimoires.worldgen.GoblinEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public final class GoblinRenderer extends GeoEntityRenderer<GoblinEntity> {
    public GoblinRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        // The Blockbench export measures about nine pixels from boots to ear tips.
        withScale(2F);
        shadowRadius = .28F;
    }

    @Override protected float getDeathMaxRotation(GoblinEntity goblin) { return 0; }

    private static final class Model extends GeoModel<GoblinEntity> {
        private static final WeightRig WEIGHT = WeightRig.of("Goblin").torso("Torso", .4F, .95F).head("Cabeza", .5F)
                .legsHangFromTorso().leg("Pierna_dere", "perina3", null).leg("Pierna_izq", "perina2", null)
                .arm("brazo_dere", "antebrazo2", 2.4F, false).arm("brazo_izq", "antebrazo", 2.4F, false)
                .droop("orejas1", -.2F, -.25F).droop("orejas2", -.2F, -.25F);
        private static final ResourceLocation GEO = ArcaneGrimoires.id("geo/goblin.geo.json");
        private static final ResourceLocation SKIN = ArcaneGrimoires.id("textures/entity/goblin.png");
        private static final ResourceLocation ANIM = ArcaneGrimoires.id("animations/goblin.animation.json");

        @Override public ResourceLocation getModelResource(GoblinEntity goblin) { return GEO; }
        @Override public ResourceLocation getTextureResource(GoblinEntity goblin) { return SKIN; }
        @Override public ResourceLocation getAnimationResource(GoblinEntity goblin) { return ANIM; }

        @Override
        public void setCustomAnimations(GoblinEntity entity, long id, AnimationState<GoblinEntity> state) {
            WEIGHT.apply(entity, this, state.getPartialTick());
        }
    }
}
