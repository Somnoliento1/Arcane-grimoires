package com.arcanegrimoires.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

final class VoidSwordLayer {
    private static final ItemStack SWORD = new ItemStack(Items.NETHERITE_SWORD);

    private VoidSwordLayer() {
    }

    static void register() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT
            .register(
                (LivingEntityFeatureRendererRegistrationCallback)(type, renderer, helper, context) -> {
                    if (renderer instanceof PlayerRenderer playerRenderer) {
                        helper.register(
                            new RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>(playerRenderer) {
                                public void render(
                                    PoseStack stack,
                                    MultiBufferSource buffers,
                                    int light,
                                    AbstractClientPlayer player,
                                    float walk,
                                    float strength,
                                    float partial,
                                    float age,
                                    float yaw,
                                    float pitch
                                ) {
                                    if (!ChronostasisGrade.capturing() && !player.isSpectator() && player.isAlive() && !player.isInvisible()) {
                                        float[] sword = ArcaneScene.voidSword(player, partial);
                                        if (sword != null) {
                                            VoidSwordLayer.draw(stack, buffers, light, player, this.getParentModel(), sword[0], sword[1], age);
                                        }
                                    }
                                }
                            }
                        );
                    }
                }
            );
    }

    private static void draw(
        PoseStack stack,
        MultiBufferSource buffers,
        int light,
        AbstractClientPlayer player,
        PlayerModel<AbstractClientPlayer> model,
        float scale,
        float glow,
        float time
    ) {
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        stack.pushPose();
        model.translateToHand(player.getMainArm(), stack);
        stack.mulPose(Axis.XP.rotationDegrees(-90.0F));
        stack.mulPose(Axis.YP.rotationDegrees(180.0F));
        stack.translate((right ? 1 : -1) / 16.0F, 0.125F, -0.625F);
        stack.scale(scale, scale, scale);
        Minecraft.getInstance()
            .getItemRenderer()
            .renderStatic(
                player,
                SWORD,
                right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
                !right,
                stack,
                buffers,
                player.level(),
                light,
                OverlayTexture.NO_OVERLAY,
                player.getId()
            );
        stack.translate(0.0, 0.25, 0.03125);
        stack.mulPose(new Quaternionf().rotationXYZ(0.0F, (right ? -90 : 90) * (float) (Math.PI / 180.0), (right ? 55 : -55) * (float) (Math.PI / 180.0)));
        stack.scale(0.85F, 0.85F, 0.85F);
        stack.translate(-0.5, -0.5, -0.5);
        ArcaneMesh mesh = new ArcaneMesh(stack, buffers.getBuffer(RenderType.lightning())).twoSided();
        Vec3 hilt = new Vec3(0.34, 0.34, 0.5);
        Vec3 tip = new Vec3(0.97, 0.97, 0.5);
        Vec3 normal = new Vec3(0.0, 0.0, 1.0);
        float pulse = (float)(0.85 + 0.15 * Math.sin(time * 0.9));
        float alpha = Math.min(1.0F, glow) * pulse;
        mesh.line(hilt, tip, normal, 0.26 * Math.min(1.4, (double)glow), 4927424, alpha * 0.45F);
        mesh.line(hilt, tip, normal, 0.12, 9928703, alpha * 0.8F);
        mesh.line(hilt, tip, normal, 0.035, 16777215, alpha);
        mesh.glowDisc(tip, new Vec3(1.0, 0.0, 0.0), new Vec3(0.0, 1.0, 0.0), 0.18 * glow, 14273791, alpha * 0.7F);
        stack.popPose();
    }
}
