package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.boss.SaberBossEntity;
import com.arcanegrimoires.boss.SaberBossEntity.Action;
import com.arcanegrimoires.client.vfx.SaberRig;
import com.arcanegrimoires.client.vfx.SaberView;
import com.arcanegrimoires.client.vfx.WeightRig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.Color;

final class SaberRenderer extends GeoEntityRenderer<SaberBossEntity> {
    SaberRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        shadowRadius = .38F;
    }

    @Override
    protected float getDeathMaxRotation(SaberBossEntity saber) {
        return 0;
    }

    @Override
    public RenderType getRenderType(SaberBossEntity saber, ResourceLocation texture, MultiBufferSource buffers, float partial) {
        return !saber.isInvisible() && opacity(saber, partial) < 1 ? RenderType.entityTranslucent(texture) : super.getRenderType(saber, texture, buffers, partial);
    }

    @Override
    public Color getRenderColor(SaberBossEntity saber, float partial, int light) {
        var color = super.getRenderColor(saber, partial, light);
        return Color.ofARGB(Math.round(color.getAlpha() * opacity(saber, partial)),
                color.getRed(), color.getGreen(), color.getBlue());
    }

    @Override
    protected float getShadowRadius(SaberBossEntity saber) {
        return super.getShadowRadius(saber) * opacity(saber, 0);
    }

    /** She appears and goes as light. */
    private static float opacity(SaberBossEntity saber, float partial) {
        float progress = switch (saber.action()) {
            case ARRIVAL -> 1 - saber.clipTime(partial) / 14;
            case DEFEAT -> (saber.clipTime(partial) - Action.DEFEAT.mark("disuelve")) / (Action.DEFEAT.clip().ticks() - Action.DEFEAT.mark("disuelve"));
            default -> 0;
        };
        progress = Mth.clamp(progress, 0, 1);
        return 1 - progress * progress * (3 - 2 * progress);
    }

    /** How much of the shade of the bone that is being drawn is gone. */
    private float glowing;

    @Override
    public void renderRecursively(PoseStack stack, SaberBossEntity saber, GeoBone bone, RenderType type,
                                  MultiBufferSource buffers, VertexConsumer vertices, boolean reRender,
                                  float partial, int light, int overlay, int color) {
        // Avalon and the sword without its wind shine on their own.
        boolean blade = bone.getName().equals(SaberRig.BLADE), bright = bone.getName().startsWith(SaberRig.PLATE) || blade && saber.phase() > 1;
        float before = glowing;
        if (blade) glowing = SaberView.glowing(saber, partial);
        super.renderRecursively(stack, saber, bone, type, buffers, vertices, reRender, partial, bright ? LightTexture.FULL_BRIGHT : light, overlay, color);
        glowing = before;
    }

    @Override
    public void createVerticesOfQuad(GeoQuad quad, Matrix4f pose, Vector3f normal, VertexConsumer vertices, int light, int overlay, int color) {
        // Both lights of the world come from above, so a face that looks up has no shade.
        if (glowing > 0) normal.lerp(new Vector3f(0, 1, 0), glowing).normalize();
        super.createVerticesOfQuad(quad, pose, normal, vertices, light, overlay, color);
    }

    private static final class Model extends GeoModel<SaberBossEntity> {
        private static final ResourceLocation GEOMETRY = ArcaneGrimoires.id("geo/saber.geo.json");
        private static final ResourceLocation TEXTURE = ArcaneGrimoires.id("textures/entity/saber.png");
        private static final ResourceLocation ANIMATIONS = ArcaneGrimoires.id("animations/saber.animation.json");

        @Override public ResourceLocation getModelResource(SaberBossEntity entity) { return GEOMETRY; }
        @Override public ResourceLocation getTextureResource(SaberBossEntity entity) { return TEXTURE; }
        @Override public ResourceLocation getAnimationResource(SaberBossEntity entity) { return ANIMATIONS; }

        @Override
        public void setCustomAnimations(SaberBossEntity saber, long instanceId, AnimationState<SaberBossEntity> state) {
            super.setCustomAnimations(saber, instanceId, state);
            float partial = state.getPartialTick();
            SaberRig.pose(saber, this, partial);
            WeightRig.apply(saber.isArmed() ? "saber" : "saber_desarmada", saber, this, partial);
            getBone(SaberRig.BLADE).ifPresent(blade -> {
                float size = steel(saber, partial);
                blade.updateScale(size, size, size);
                blade.resetStateChanges();
                blade.setHidden(size < .01F);
            });
            SaberView.see(saber, this, partial);
        }

        /** How much of the sword can be seen: nothing as long as Invisible Air hides it. */
        private static float steel(SaberBossEntity saber, float partial) {
            if (!saber.isArmed() || saber.isVeiled()) return 0;
            float time = saber.clipTime(partial);
            return switch (saber.action()) {
                case DRAW -> Mth.clamp((time - Action.DRAW.mark("aparece") + 2) / 5, 0, 1);
                case SHEATHE -> 1 - Mth.clamp((time - Action.SHEATHE.mark("desaparece") + 2) / 5, 0, 1);
                default -> 1;
            };
        }
    }
}
