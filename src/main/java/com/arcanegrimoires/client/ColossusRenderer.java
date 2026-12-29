package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.coliseum.ColossusBoulderEntity;
import com.arcanegrimoires.coliseum.ColossusEntity;
import com.arcanegrimoires.coliseum.ColossusPose;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** Puts the bones where ColossusPose says. */
final class ColossusRenderer extends GeoEntityRenderer<ColossusEntity> {
    private static final int FADE_TICKS = 5;

    ColossusRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        shadowRadius = 0;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override protected float getDeathMaxRotation(ColossusEntity colossus) { return 0; }

    /** So much red is only bearable as a blink. */
    @Override
    public int getPackedOverlay(ColossusEntity colossus, float u, float partial) {
        return OverlayTexture.pack(OverlayTexture.u(u), OverlayTexture.v(colossus.hurtTime > 7 && !colossus.isDeadOrDying()));
    }

    @Override
    public void render(ColossusEntity colossus, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        super.render(colossus, yaw, partial, stack, buffers, light);
        // The stone it is about to throw.
        double tick = colossus.actTick() + partial;
        if (colossus.act() != ColossusPose.Act.HURL || tick < ColossusPose.HURL_GRAB || tick >= ColossusPose.HURL_THROW || colossus.shown == null) return;
        var arm = colossus.shown.arm(colossus.blowSide());
        Vec3 palm = arm.wrist().add(arm.wrist().subtract(arm.elbow()).normalize().scale(1.5));
        Vec3 at = colossus.world(palm).subtract(colossus.position());
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        boulder(stack, buffers, light, 0);
        stack.popPose();
    }

    static void boulder(PoseStack stack, MultiBufferSource buffers, int light, float turn) {
        var blocks = Minecraft.getInstance().getBlockRenderer();
        stack.mulPose(Axis.YP.rotationDegrees(turn * .6F));
        stack.mulPose(Axis.XP.rotationDegrees(turn));
        for (int i = 0; i < 3; i++) {
            stack.pushPose();
            stack.mulPose(Axis.of(new org.joml.Vector3f(1, i, 1 - i).normalize()).rotationDegrees(i * 47));
            float size = 1.5F - i * .12F;
            stack.scale(size, size, size);
            stack.translate(-.5, -.5, -.5);
            blocks.renderSingleBlock((i == 1 ? Blocks.CUT_SANDSTONE : Blocks.SANDSTONE).defaultBlockState(), stack, buffers, light, OverlayTexture.NO_OVERLAY);
            stack.popPose();
        }
    }

    static final class Boulder extends EntityRenderer<ColossusBoulderEntity> {
        Boulder(EntityRendererProvider.Context context) { super(context); }

        @Override
        public void render(ColossusBoulderEntity boulder, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
            stack.pushPose();
            stack.translate(0, boulder.getBbHeight() / 2, 0);
            boulder(stack, buffers, light, (boulder.tickCount + partial) * 17);
            stack.popPose();
            super.render(boulder, yaw, partial, stack, buffers, light);
        }

        @Override public ResourceLocation getTextureLocation(ColossusBoulderEntity boulder) { return TextureAtlas.LOCATION_BLOCKS; }
    }

    private static final class Model extends GeoModel<ColossusEntity> {
        private static final ResourceLocation GEO = ArcaneGrimoires.id("geo/colossus.geo.json");
        private static final ResourceLocation TEXTURE = ArcaneGrimoires.id("textures/entity/colossus.png");
        private static final ResourceLocation ANIMATIONS = ArcaneGrimoires.id("animations/colossus.animation.json");

        @Override public ResourceLocation getModelResource(ColossusEntity colossus) { return GEO; }
        @Override public ResourceLocation getTextureResource(ColossusEntity colossus) { return TEXTURE; }
        @Override public ResourceLocation getAnimationResource(ColossusEntity colossus) { return ANIMATIONS; }

        @Override
        public void setCustomAnimations(ColossusEntity colossus, long instanceId, AnimationState<ColossusEntity> state) {
            float partial = state.getPartialTick(), age = colossus.tickCount + partial;
            var pose = colossus.pose(partial);
            float fade = (colossus.fade() + partial) / FADE_TICKS;
            if (colossus.faded != null && fade < 1) pose = ColossusPose.blend(colossus.faded, pose, fade * fade * (3 - 2 * fade));
            colossus.shown = pose;

            // The broken floor stays put while the body turns in it.
            float yaw = Mth.rotLerp(partial, colossus.yRotO, colossus.getYRot());
            if (Float.isNaN(colossus.turnedFrom)) colossus.turnedFrom = yaw;
            turn("suelo", 0, Mth.wrapDegrees(yaw - colossus.turnedFrom), 0);
            double rise = Mth.clamp((colossus.act() == ColossusPose.Act.EMERGE ? colossus.actTick() + partial : 99) / 30, 0, 1);
            var floor = bone("suelo");
            if (floor != null) floor.setPosY((float) ((rise - 1) * 22));

            turn("cuerpo", -pose.lean, pose.twist, 0);
            var body = bone("cuerpo");
            if (body != null) body.setPosY((float) (-pose.sink * 16));
            turn("cabeza", -pose.head, 0, 0);
            turn("mandibula", -pose.jaw, 0, 0);
            turn("costillas_der", 0, -78 * pose.ribs, 0);
            turn("costillas_izq", 0, 78 * pose.ribs, 0);
            double sway = Math.sin(age * .06) * 2;
            turn("capa", Math.min(0, pose.lean) - 3 + sway, 0, 0);
            turn("capa_baja", Math.sin(age * .06 - .8) * 3 - 4, 0, 0);
            turn("cresta", Math.sin(age * .09) * 1.5, 0, 0);
            var core = bone("nucleo");
            if (core != null) {
                float beat = (float) (1 + (pose.ribs > .5 ? .22 : .07) * Math.pow(Math.sin(age * (pose.ribs > .5 ? .3 : .12)), 6));
                core.setScaleX(beat);
                core.setScaleY(beat);
                core.setScaleZ(beat);
            }
            for (int side : new int[]{1, -1}) arm(colossus, pose, side);
        }

        private void arm(ColossusEntity colossus, ColossusPose pose, int side) {
            String name = side > 0 ? "_der" : "_izq";
            var arm = pose.arm(side);
            var upper = bone("brazo" + name);
            var fore = bone("antebrazo" + name);
            if (upper == null || fore == null) return;
            upper.setPosX((float) (-(arm.shoulder().x - side * ColossusPose.SHOULDER_X) * 16));
            upper.setPosY((float) ((arm.shoulder().y - ColossusPose.SHOULDER_Y) * 16));
            upper.setPosZ((float) (arm.shoulder().z * 16));
            upper.setRotX((float) arm.turnX());
            upper.setRotY((float) arm.turnY());
            upper.setRotZ((float) arm.turnZ());
            fore.setRotX((float) arm.elbowTurn());
            boolean broken = colossus.broken(side);
            fore.setHidden(broken);
            fore.setChildrenHidden(broken);
            var hand = pose.hand(side);
            turn("mano" + name, hand.bend, 0, 0);
            for (int i = 0; i < 4; i++) {
                double spread = (i - 1.5) * -7 * (1 - hand.curl);
                turn("dedo" + i + name, -hand.curl * 82 - 6, 0, -spread);
                turn("punta" + i + name, -hand.curl * 88 - 8, 0, 0);
            }
            turn("pulgar" + name, -hand.curl * 40, 0, side * hand.curl * 34);
        }

        private GeoBone bone(String name) { return getAnimationProcessor().getBone(name); }

        private void turn(String name, double x, double y, double z) {
            var bone = bone(name);
            if (bone == null) return;
            bone.setRotX((float) Math.toRadians(x));
            bone.setRotY((float) Math.toRadians(y));
            bone.setRotZ((float) Math.toRadians(z));
        }
    }
}
