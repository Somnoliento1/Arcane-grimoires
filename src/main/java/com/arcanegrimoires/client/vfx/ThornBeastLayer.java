package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.model.ThornBeastArmorModel;
import com.arcanegrimoires.magic.ThornBeast;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class ThornBeastLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final float PLAYER_RENDER_SCALE = .9375F;

    @FunctionalInterface
    private interface Geometry {
        void render(PoseStack stack, VertexConsumer vertices, int light, int overlay, int color);
    }

    private enum Parts { ALL, UPPER, LEGS, ARMS }

    private static ThornBeastArmorModel<AbstractClientPlayer> handModel;
    private static ThornBeastArmorModel<AbstractClientPlayer> pilotRig;
    private final ThornBeastArmorModel<AbstractClientPlayer> armor;

    private ThornBeastLayer(PlayerRenderer renderer, ThornBeastArmorModel<AbstractClientPlayer> armor) {
        super(renderer);
        this.armor = armor;
    }

    static void register() {
        ThornBarkTextures.register();
        EntityModelLayerRegistry.registerModelLayer(ThornBeastArmorModel.LAYER_LOCATION,
                ThornBeastArmorModel::createBodyLayer);
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerRenderer player) {
                var layer = ThornBeastArmorModel.LAYER_LOCATION;
                helper.register(new ThornBeastLayer(player, new ThornBeastArmorModel<>(context.bakeLayer(layer))));
                handModel = new ThornBeastArmorModel<>(context.bakeLayer(layer));
                pilotRig = new ThornBeastArmorModel<>(context.bakeLayer(layer));
            }
        });
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float walk, float strength, float partial, float age, float yaw, float pitch) {
        if (!ThornBeast.active(player) || player.isInvisible()) return;
        var gait = ThornBeastView.gait(player, partial);
        float drag = gait.weight() * Mth.sin(gait.phase() * .63F - 1.10F);
        var lash = ArcaneScene.thornLash(player);
        float time = ArcaneScene.thornTime(partial);
        float bodyYaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
        poseSuit(armor, player, getParentModel(), gait, lash, time, bodyYaw);
        if (lash == null) {
            armor.animateWhip(1, age, drag, null, false);
            armor.animateWhip(-1, age, drag, null, false);
        } else {
            lash.poseWhips(armor, time, age, bodyYaw, drag, false);
        }
        armor.animateTails(age, gait.phase(), gait.weight(), Mth.wrapDegrees(player.yBodyRot - player.yBodyRotO));
        if (lash == null) {
            draw(armor, Parts.ALL, player, stack, buffers, light);
            return;
        }

        stack.pushPose();
        lash.turnSuit(stack, time);
        ArcaneScene.captureThornTip(lash, armor.whipTip(stack, lash.activeSide()), time);
        draw(armor, lash.plantedLegs() ? Parts.UPPER : Parts.ALL, player, stack, buffers, light);
        stack.popPose();
        if (lash.plantedLegs()) draw(armor, Parts.LEGS, player, stack, buffers, light);
    }

    private static void poseSuit(ThornBeastArmorModel<AbstractClientPlayer> suit, AbstractClientPlayer entity,
                                 PlayerModel<?> player, ThornBeastView.Gait gait,
                                 ThornBeastView lash, float time, float yaw) {
        suit.follow(player);
        if (gait.grounded()) suit.setupAnim(entity, gait.phase(), gait.weight(), time, 0, 0);
        var leap = ArcaneScene.thornLeap(entity);
        if (leap != null) suit.leapPose(leap.raised(time), leap.contact(time));
        if (lash != null) lash.pose(suit, time, yaw);
    }

    static void positionPilot(AbstractClientPlayer player, PlayerModel<?> parent, PoseStack stack, float partial) {
        if (pilotRig == null) return;
        float scale = player.getScale();
        float width = scale * ThornBeast.widthCorrection(player);
        float growth = ThornBeast.growth(player);
        var lash = ArcaneScene.thornLash(player);
        float time = ArcaneScene.thornTime(partial);
        poseSuit(pilotRig, player, parent, ThornBeastView.gait(player, partial), lash, time,
                Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot));
        if (lash != null) lash.turnSuit(stack, time);
        var chest = pilotRig.torso();
        var orientation = new Quaternionf().rotationZYX(chest.zRot, chest.yRot, chest.xRot);
        var seat = orientation.transform(new Vector3f(0, -.052F * growth, .12F * growth));
        float headDrop = ThornBeast.HEAD_DROP * growth / (scale * PLAYER_RENDER_SCALE);
        stack.translate(chest.x / 16F + seat.x, chest.y / 16F + seat.y + headDrop, chest.z / 16F + seat.z);
        // Remove nonuniform suit scaling before applying the chest rotation to the pilot and helmet.
        stack.scale(1 / width, 1 / scale, 1 / width);
        stack.mulPose(orientation);
    }

    static boolean renderHands(ThornBeastView lash, ThornBeastView.Leap leap,
                               AbstractClientPlayer player, PoseStack stack,
                               MultiBufferSource buffers, int light, float time, float partial) {
        if (handModel == null || player.isInvisible() || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            return false;
        }
        handModel.resetJoints();
        if (lash == null) {
            float up = leap.raised(time), hit = leap.contact(time);
            for (int side = -1; side <= 1; side += 2) {
                var arm = handModel.arm(side);
                arm.resetPose();
                arm.x = side * 6.7F;
                arm.xRot = -.29F - 2.14F * up - .32F * hit;
                arm.zRot = -side * .14F;
                handModel.bendElbow(side, -.36F * up, 1);
                handModel.animateWhip(side, player.tickCount + partial, 0, null, true);
            }
            stack.pushPose();
            stack.translate(0, -.62 + .44 * (up + hit), -.62);
            stack.mulPose(Axis.ZP.rotationDegrees(180));
            draw(handModel, Parts.ARMS, player, stack, buffers, light);
            stack.popPose();
            return true;
        }
        float yaw = player.getViewYRot(partial);
        lash.poseFirstPerson(handModel, time, yaw);
        lash.poseWhips(handModel, time, player.tickCount + partial, yaw, 0, true);
        var handSpace = new Matrix4f(stack.last().pose()).invert();
        stack.pushPose();
        stack.translate(0, -.35, -.64);
        stack.mulPose(Axis.ZP.rotationDegrees(180));
        draw(handModel, Parts.ARMS, player, stack, buffers, light);
        var tip = handModel.whipTip(stack, lash.activeSide());
        var local = handSpace.transformPosition(new Vector3f((float) tip.x, (float) tip.y, (float) tip.z));
        lash.sampleTip(new Vec3(local.x, local.y, local.z), time, true);
        stack.popPose();
        var trail = new ArcaneMesh(stack, buffers.getBuffer(RenderType.lightning())).twoSided();
        lash.renderTrail(trail, Vec3.ZERO, time, true);
        return true;
    }

    private static void draw(ThornBeastArmorModel<?> suit, Parts parts, AbstractClientPlayer player, PoseStack stack,
                             MultiBufferSource buffers, int light) {
        var skin = ThornBarkTextures.texture(player);
        Geometry geometry = switch (parts) {
            case ALL -> suit::renderToBuffer;
            case UPPER -> suit::renderUpperBody;
            case LEGS -> suit::renderLegs;
            case ARMS -> suit::renderArms;
        };
        if (skin.primary().equals(skin.secondary())) {
            var base = buffers.getBuffer(RenderType.entityCutoutNoCull(skin.primary()));
            geometry.render(stack, base, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        } else {
            // Keep the material on its own arm, whip and leg as the model animates.
            var right = buffers.getBuffer(RenderType.entityCutoutNoCull(skin.primary()));
            if (parts != Parts.LEGS) suit.arm(-1).render(stack, right, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            if (parts == Parts.ALL || parts == Parts.LEGS) suit.leg(-1).render(stack, right, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            var left = buffers.getBuffer(RenderType.entityCutoutNoCull(skin.secondary()));
            if (parts != Parts.LEGS) suit.arm(1).render(stack, left, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            if (parts == Parts.ALL || parts == Parts.LEGS) suit.leg(1).render(stack, left, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            if (parts == Parts.ALL || parts == Parts.UPPER) {
                var torso = buffers.getBuffer(RenderType.entityCutoutNoCull(skin.torso()));
                suit.torso().render(stack, torso, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            }
        }
        var gems = ThornBarkTextures.gems();
        if (gems != null) {
            var glow = buffers.getBuffer(RenderType.eyes(gems));
            geometry.render(stack, glow, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        }
    }
}
