package com.arcanegrimoires.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.zigythebird.playeranim.accessors.IAnimatedPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The hands of the caster of Mareas Abisales as they see them. The arms do what everybody else sees them do, with the
 * camera between the shoulders: otherwise the caster would be the only one who misses the gesture.
 */
public final class TideHands {
    /**
     * Where the eyes of a model are, and how far the shoulders go ahead of and below them so that an arm in front of the
     * body is seen. A raised one passes beside the head, where it really is, and one that hangs sinks out of sight. In pixels.
     */
    private static final float EYES = -1.92F, AHEAD = 7, BELOW = 3, SINK = 10;
    /** From the shoulder to the hand, and how far from the middle of the view a hand that goes up past it stays, in pixels. */
    private static final float REACH = 10, CLEAR = 8;
    /** How long the usual hand takes to come back. */
    private static final float RETURN = 7;
    private static float released = Float.NEGATIVE_INFINITY;

    private TideHands() {}

    /** Draws both arms, if there is a gesture. */
    public static boolean render(LocalPlayer player, PoseStack stack, MultiBufferSource buffers, int light, float partial) {
        float now = player.tickCount + partial;
        if (released > now) { released = Float.NEGATIVE_INFINITY; }
        if (!SpellPose.inSight(player, partial) || player.isInvisible() || player.isUsingItem() || GrimoireCarryLayer.hasShield(player, true)
                || GrimoireCarryLayer.hasShield(player, false)
                || !(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) { return false; }
        released = now;
        ((IAnimatedPlayer) player).playerAnimLib$getAnimManager().setTickDelta(partial);
        ((IAnimatedPlayer) player).playerAnimLib$getAnimProcessor().handleAnimations(partial, false);
        var model = renderer.getModel();
        model.attackTime = 0;
        model.crouching = model.riding = model.young = false;
        model.swimAmount = 0;
        // Player Animation Library only listens to the general method of the models.
        ((EntityModel<AbstractClientPlayer>) model).setupAnim(player, 0, 0, now, 0, 0);
        stack.pushPose();
        // They lag a bit behind the view, like the usual hand.
        stack.mulPose(Axis.XP.rotationDegrees((player.getViewXRot(partial) - Mth.lerp(partial, player.xBobO, player.xBob)) * .1F));
        stack.mulPose(Axis.YP.rotationDegrees((player.getViewYRot(partial) - Mth.lerp(partial, player.yBobO, player.yBob)) * .1F));
        // From here on it is the space of a model: x to the left and y down.
        stack.scale(-1, -1, 1);
        stack.translate(0, -EYES / 16, 0);
        arm(player, model, model.rightArm, model.rightSleeve, HumanoidArm.RIGHT, stack, buffers, light, partial);
        arm(player, model, model.leftArm, model.leftSleeve, HumanoidArm.LEFT, stack, buffers, light, partial);
        stack.popPose();
        return true;
    }

    private static void arm(LocalPlayer player, PlayerModel<AbstractClientPlayer> model, ModelPart arm, ModelPart sleeve, HumanoidArm side,
                            PoseStack stack, MultiBufferSource buffers, int light, float partial) {
        var way = new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).transform(new Vector3f(0, 1, 0));
        float raised = ShockPose.smooth(-way.y * 1.3F), hanging = ShockPose.smooth((way.y - .5F) / .45F);
        float below = BELOW * (1 - raised) + SINK * hanging, ahead = AHEAD * (1 - raised), out = side == HumanoidArm.RIGHT ? -1 : 1;
        // Hands that meet in front of the eyes would hide what they lift, so they open as they go up past the middle of the view.
        float high = (float) Math.toDegrees(Math.atan2(EYES - arm.y - way.y * REACH - below, Math.max(1, ahead - arm.z - way.z * REACH)));
        float lift = (float) Math.toDegrees(Math.asin(Mth.clamp(-way.y, -1, 1)));
        float open = ShockPose.smooth((high + 20) / 18) * (1 - ShockPose.smooth((lift - 45) / 25)) * Math.max(0, CLEAR - out * (arm.x + way.x * REACH));
        stack.pushPose();
        stack.translate(out * open / 16, below / 16, -ahead / 16);
        var skin = RenderType.entityTranslucent(player.getSkin().texture());
        arm.visible = true;
        arm.render(stack, buffers.getBuffer(skin), light, OverlayTexture.NO_OVERLAY);
        sleeve.copyFrom(arm);
        if (player.isModelPartShown(side == HumanoidArm.RIGHT ? net.minecraft.world.entity.player.PlayerModelPart.RIGHT_SLEEVE
                : net.minecraft.world.entity.player.PlayerModelPart.LEFT_SLEEVE)) {
            sleeve.visible = true;
            sleeve.render(stack, buffers.getBuffer(skin), light, OverlayTexture.NO_OVERLAY);
        }
        if (side == player.getMainArm()) { ArcaneScene.leviathanArmFoam(player, stack, arm, buffers, side == HumanoidArm.RIGHT, partial); }
        var item = side == player.getMainArm() ? player.getMainHandItem() : player.getOffhandItem();
        if (item.isEmpty()) {
            stack.popPose();
            return;
        }
        boolean left = side == HumanoidArm.LEFT;
        model.translateToHand(side, stack);
        stack.mulPose(Axis.XP.rotationDegrees(-90));
        stack.mulPose(Axis.YP.rotationDegrees(180));
        stack.translate((left ? -1 : 1) / 16F, .125F, -.625F);
        Minecraft.getInstance().gameRenderer.itemInHandRenderer.renderItem(player, item,
                left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, left, stack, buffers, light);
        stack.popPose();
    }

    /** After a gesture the usual hand comes up again instead of appearing. */
    public static void comeBack(AbstractClientPlayer player, PoseStack stack, float partial) {
        float t = (player.tickCount + partial - released) / RETURN;
        if (t >= 0 && t < 1) { stack.translate(0, -.7F * (1 - ProceduralPlayerPose.outCubic(Mth.clamp(t, 0, 1))), 0); }
    }
}
