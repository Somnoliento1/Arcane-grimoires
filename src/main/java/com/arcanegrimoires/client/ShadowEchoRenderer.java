package com.arcanegrimoires.client;

import com.arcanegrimoires.magic.ShadowEcho;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

final class ShadowEchoRenderer extends HumanoidMobRenderer<ShadowEcho, ZombieModel<ShadowEcho>> {
    private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/zombie/zombie.png");

    ShadowEchoRenderer(EntityRendererProvider.Context context) {
        super(context, new ZombieModel<ShadowEcho>(context.bakeLayer(ModelLayers.ZOMBIE)) {
            private int tint = 0xFF825EBF;

            @Override
            public void setupAnim(ShadowEcho echo, float limbSwing, float limbAmount, float age, float yaw, float pitch) {
                super.setupAnim(echo, limbSwing, limbAmount, age, yaw, pitch);
                tint = echo.isDecoy() ? 0xFF58C7F5 : 0xFF825EBF;
            }

            @Override
            public void renderToBuffer(PoseStack poses, VertexConsumer vertices, int light, int overlay, int color) {
                super.renderToBuffer(poses, vertices, light, overlay, color & tint);
            }
        }, 0.42F);
    }

    @Override
    public ResourceLocation getTextureLocation(ShadowEcho entity) { return TEXTURE; }
}
