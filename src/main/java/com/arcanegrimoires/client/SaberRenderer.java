package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.WeightRig;
import com.arcanegrimoires.boss.SaberBossEntity;
import com.arcanegrimoires.client.vfx.ArcaneScene;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.Color;
import software.bernie.geckolib.util.RenderUtil;

final class SaberRenderer extends GeoEntityRenderer<SaberBossEntity> {
    private static final String BLADE = "excalibur";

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
        if (!saber.isInvisible() && saber.isDyingSequence() && saber.defeatAge(partial) >= SaberBossEntity.DEFEAT_POSE_TICKS) {
            return RenderType.entityTranslucent(texture);
        }
        return super.getRenderType(saber, texture, buffers, partial);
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

    private static float opacity(SaberBossEntity saber, float partial) {
        if (!saber.isDyingSequence()) return 1;
        float progress = Mth.clamp((saber.defeatAge(partial) - SaberBossEntity.DEFEAT_POSE_TICKS)
                / (SaberBossEntity.DEFEAT_TICKS - SaberBossEntity.DEFEAT_POSE_TICKS), 0, 1);
        return 1 - progress * progress * (3 - 2 * progress);
    }

    @Override
    public void renderRecursively(PoseStack stack, SaberBossEntity saber, GeoBone bone, RenderType type,
                                  MultiBufferSource buffers, VertexConsumer vertices, boolean reRender,
                                  float partial, int light, int overlay, int color) {
        if (BLADE.equals(bone.getName()) && !reRender && saber.isAlive() && saber.isArmed() && !saber.isInvisible()) {
            switch (saber.action()) {
                case DRAW, SHEATHE, SLASH, ULTIMATE -> sampleBlade(stack, saber, bone, partial);
                case DEFEAT -> {
                    if (saber.defeatAge(partial) >= SaberBossEntity.DEFEAT_POSE_TICKS) sampleBlade(stack, saber, bone, partial);
                }
                default -> { }
            }
        }
        super.renderRecursively(stack, saber, bone, type, buffers, vertices, reRender, partial, light, overlay, color);
    }

    private void sampleBlade(PoseStack stack, SaberBossEntity saber, GeoBone bone, float partial) {
        stack.pushPose();
        RenderUtil.prepMatrixForBone(stack, bone);
        Matrix4f pose = new Matrix4f(entityRenderTranslations).invert().mul(stack.last().pose());
        stack.popPose();
        // Centers of the blade's base and tip in GeckoLib's mirrored model coordinates.
        var heel = pose.transformPosition(new Vector3f(5.3F / 16, 14.06F / 16, .28734F / 16));
        var tip = pose.transformPosition(new Vector3f(5.3F / 16, 33.86F / 16, .28734F / 16));
        Vec3 origin = saber.getPosition(partial);
        ArcaneScene.saberBlade(saber, new Vec3(heel).add(origin), new Vec3(tip).add(origin), bone.getScaleX(), partial);
    }

    private static final class Model extends GeoModel<SaberBossEntity> {
        private static final WeightRig WEIGHT = WeightRig.of("root").torso("torso", .4F, .8F).head("head", .5F)
                .leg("right-leg", "right-knee", null).leg("left-leg", "left-knee", null)
                .arm("right-arm", "right-forearm", 5, true).arm("left-arm", "left-forearm", 5, true);
        private static final ResourceLocation GEOMETRY = ArcaneGrimoires.id("geo/saber.geo.json");
        private static final ResourceLocation TEXTURE = ArcaneGrimoires.id("textures/entity/saber.png");
        private static final ResourceLocation ANIMATIONS = ArcaneGrimoires.id("animations/saber.animation.json");

        @Override public ResourceLocation getModelResource(SaberBossEntity entity) { return GEOMETRY; }
        @Override public ResourceLocation getTextureResource(SaberBossEntity entity) { return TEXTURE; }
        @Override public ResourceLocation getAnimationResource(SaberBossEntity entity) { return ANIMATIONS; }

        @Override
        public void setCustomAnimations(SaberBossEntity saber, long instanceId, AnimationState<SaberBossEntity> state) {
            super.setCustomAnimations(saber, instanceId, state);
            getBone(BLADE).ifPresent(bone -> {
                if (saber.isDyingSequence()) {
                    // Death keys the blade's rotation about the grip, not the draw clip's translation.
                    var bindPose = bone.getInitialSnapshot();
                    bone.updatePosition(bindPose.getOffsetX(), bindPose.getOffsetY(), bindPose.getOffsetZ());
                }
                boolean animatingScale = saber.action() == SaberBossEntity.Action.DRAW
                        || saber.action() == SaberBossEntity.Action.SHEATHE;
                if (!animatingScale) {
                    float scale = saber.isArmed() ? 1 : 0;
                    bone.setScaleX(scale);
                    bone.setScaleY(scale);
                    bone.setScaleZ(scale);
                }
                bone.setHidden(!saber.isArmed() || bone.getScaleX() < .005F);
            });
            WEIGHT.apply(saber, this, state.getPartialTick());
        }
    }
}
