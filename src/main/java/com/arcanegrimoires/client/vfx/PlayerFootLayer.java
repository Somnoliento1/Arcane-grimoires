package com.arcanegrimoires.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

final class PlayerFootLayer {
    record Boot(Vec3 point, Vec3 down) {
        Boot at(Vec3 position) { return new Boot(point.add(position), down); }
    }

    private PlayerFootLayer() {}

    static void register() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerRenderer playerRenderer) {
                helper.register(new RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>(playerRenderer) {
                    @Override
                    public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                                       float walk, float strength, float partial, float age, float yaw, float pitch) {
                        var model = getParentModel();
                        ArcaneScene.capturePlayerPose(player, stack, model, partial);
                        ArcaneScene.renderWaterShellHead(player,stack,model.head,buffers,partial);
                        boolean right = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
                        ArcaneScene.leviathanArmFoam(player, stack, right ? model.rightArm : model.leftArm, buffers, right, partial);
                        ImbueView.fist(player, stack, right ? model.rightArm : model.leftArm, buffers, right, light);
                        CollapseView.hands(player, stack, model, buffers);
                    }
                });
            }
        });
    }

    static Boot sole(PoseStack stack, ModelPart leg, Vec3 translation) {
        stack.pushPose();
        leg.translateAndRotate(stack);
        var pose = stack.last().pose();
        var point = pose.transformPosition(new Vector3f(0, 12.12F / 16, 0));
        var down = pose.transformDirection(new Vector3f(0, 1, 0));
        stack.popPose();
        return new Boot(translation.add(point.x, point.y, point.z), new Vec3(down.x, down.y, down.z).normalize());
    }

    static PhoenixFeathers.Frame back(PoseStack stack, ModelPart body, Vec3 eye) {
        stack.pushPose();
        body.translateAndRotate(stack);
        var pose = stack.last().pose();
        var root = pose.transformPosition(new Vector3f(0, 3.2F / 16, 2.35F / 16));
        Vec3 side = direction(pose.transformDirection(new Vector3f(-1, 0, 0)));
        Vec3 up = direction(pose.transformDirection(new Vector3f(0, -1, 0)));
        Vec3 back = direction(pose.transformDirection(new Vector3f(0, 0, 1)));
        stack.popPose();
        return new PhoenixFeathers.Frame(eye.add(root.x, root.y, root.z), side, up, back);
    }

    static Vec3 rightPalm(PoseStack stack, ModelPart arm, Vec3 eye) {
        stack.pushPose();
        arm.translateAndRotate(stack);
        var palm = stack.last().pose().transformPosition(new Vector3f(-.025F, .61F, -.055F));
        stack.popPose();
        return eye.add(palm.x, palm.y, palm.z);
    }

    private static Vec3 direction(Vector3f vec) { return new Vec3(vec.x, vec.y, vec.z).normalize(); }
}
