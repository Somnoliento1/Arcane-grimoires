package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.workshop.GrappleHookEntity;
import com.arcanegrimoires.workshop.SteamGrappleItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** A hook at the end of a chain that starts at its owner's hand. */
final class GrappleHookRenderer extends EntityRenderer<GrappleHookEntity> {
    private static final ResourceLocation TEXTURE = ArcaneGrimoires.id("textures/entity/grapple_hook.png");
    private static final ResourceLocation CHAIN = ResourceLocation.withDefaultNamespace("textures/block/chain.png");

    GrappleHookRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override public ResourceLocation getTextureLocation(GrappleHookEntity hook) { return TEXTURE; }

    @Override
    public void render(GrappleHookEntity hook, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        if (!(hook.getOwner() instanceof Player owner)) return;
        Vec3 way = hook.getPosition(partial).subtract(hand(owner, partial));
        float length = (float) way.length();
        if (length < .1F) return;
        stack.pushPose();
        // Up now points along the chain, from the hand to the hook.
        stack.mulPose(Axis.YP.rotation((float) Mth.atan2(way.x, way.z)));
        stack.mulPose(Axis.XP.rotation((float) (Math.PI / 2 - Mth.atan2(way.y, way.horizontalDistance()))));
        stack.mulPose(Axis.YP.rotationDegrees(45));
        var iron = buffers.getBuffer(RenderType.entityCutoutNoCull(CHAIN));
        ribbon(stack.last(), iron, 1.5F / 16, -length, -.2F, 0, 3F / 16, length - .2F, light);
        stack.mulPose(Axis.YP.rotationDegrees(90));
        ribbon(stack.last(), iron, 1.5F / 16, -length, -.2F, 3F / 16, 6F / 16, length - .2F, light);
        var claw = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        for (int side = 0; side < 2; side++) {
            ribbon(stack.last(), claw, .3F, -.45F, .15F, 0, 1, 1, light);
            stack.mulPose(Axis.YP.rotationDegrees(90));
        }
        stack.popPose();
        super.render(hook, yaw, partial, stack, buffers, light);
    }

    /** An upright strip centered on the axis. */
    private static void ribbon(PoseStack.Pose pose, VertexConsumer out, float half, float low, float high, float u0, float u1, float v, int light) {
        point(pose, out, -half, low, u0, v, light);
        point(pose, out, half, low, u1, v, light);
        point(pose, out, half, high, u1, 0, light);
        point(pose, out, -half, high, u0, 0, light);
    }

    private static void point(PoseStack.Pose pose, VertexConsumer out, float x, float y, float u, float v, int light) {
        out.addVertex(pose, x, y, 0).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
    }

    private static Vec3 hand(Player owner, float partial) {
        boolean main = owner.getMainHandItem().getItem() instanceof SteamGrappleItem;
        int side = main == (owner.getMainArm() == HumanoidArm.RIGHT) ? 1 : -1;
        var game = Minecraft.getInstance();
        if (owner == game.player && game.options.getCameraType().isFirstPerson()) {
            var camera = game.gameRenderer.getMainCamera();
            return camera.getPosition().add(new Vec3(camera.getLookVector()).scale(.75)).add(new Vec3(camera.getLeftVector()).scale(-.38 * side))
                    .add(new Vec3(camera.getUpVector()).scale(-.3));
        }
        float turn = Mth.lerp(partial, owner.yBodyRotO, owner.yBodyRot) * Mth.DEG_TO_RAD;
        double sin = Mth.sin(turn), cos = Mth.cos(turn);
        return owner.getPosition(partial).add(-cos * .35 * side - sin * .75, owner.isCrouching() ? .95 : 1.2, -sin * .35 * side + cos * .75);
    }
}
