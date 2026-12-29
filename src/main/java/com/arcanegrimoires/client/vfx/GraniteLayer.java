package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.ThornBeast;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;

/** The granite plates of Piel de Granito, strapped to the limbs of whoever wears them, also on the first-person arm. */
public final class GraniteLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    /** The bones of the model that follow each limb, and where that limb turns, in sixteenths. */
    private enum Joint {
        BODY("body", 0, 24), RIGHT_ARM("right_arm", 5, 22), LEFT_ARM("left_arm", -5, 22), LEFT_LEG("left_leg", -1.9F, 12);

        private final String bone;
        private final float x, y;

        Joint(String bone, float x, float y) {
            this.bone = bone;
            this.x = x;
            this.y = y;
        }
    }

    private GraniteLayer(PlayerRenderer renderer) { super(renderer); }

    static void register() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerRenderer player) { helper.register(new GraniteLayer(player)); }
        });
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float walk, float strength, float partial, float age, float yaw, float pitch) {
        if (player.isInvisible() || ThornBeast.active(player)) { return; }
        var model = getParentModel();
        float time = StoneView.time(partial);
        var fault = StoneView.fault(player.getId());
        if (fault != null) {
            stack.pushPose();
            model.rightArm.translateAndRotate(stack);
            StoneView.gauntlet(stack, buffers, fault, time, light);
            stack.popPose();
        }
        var skin = StoneView.skin(player.getId());
        if (skin == null) { return; }
        draw(skin, Joint.BODY, model.body, player, stack, buffers, time, light);
        draw(skin, Joint.RIGHT_ARM, model.rightArm, player, stack, buffers, time, light);
        draw(skin, Joint.LEFT_ARM, model.leftArm, player, stack, buffers, time, light);
        draw(skin, Joint.LEFT_LEG, model.leftLeg, player, stack, buffers, time, light);
    }

    public static void hand(AbstractClientPlayer player, PoseStack stack, MultiBufferSource buffers, int light, ModelPart arm, boolean right) {
        var skin = StoneView.skin(player.getId());
        if (skin == null || player.isInvisible()) { return; }
        float partial = net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        draw(skin, right ? Joint.RIGHT_ARM : Joint.LEFT_ARM, arm, player, stack, buffers, StoneView.time(partial), light);
    }

    private static void draw(StoneView.Skin skin, Joint joint, ModelPart limb, AbstractClientPlayer player, PoseStack stack,
                             MultiBufferSource buffers, float time, int light) {
        stack.pushPose();
        limb.translateAndRotate(stack);
        // Player models hang upside down from their joints; ours stands on its feet.
        stack.scale(-1, -1, 1);
        boolean arm = joint == Joint.RIGHT_ARM || joint == Joint.LEFT_ARM;
        if (arm && player.getSkin().model() == PlayerSkin.Model.SLIM) {
            stack.translate((joint == Joint.RIGHT_ARM ? -.25F : .25F) / 16, 0, 0);
            stack.scale(.86F, 1, 1);
        }
        stack.translate(-joint.x / 16, -joint.y / 16, 0);
        skin.render(stack, buffers, joint.bone, time, light);
        stack.popPose();
    }
}
