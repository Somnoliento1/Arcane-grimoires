package com.arcanegrimoires.client;

import com.arcanegrimoires.experimental.WyvernEgg;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;

final class WyvernEggRenderer extends EntityRenderer<WyvernEgg> {
    private final ItemRenderer items;

    WyvernEggRenderer(EntityRendererProvider.Context context) {
        super(context);
        items = context.getItemRenderer();
        shadowRadius = .32F;
    }

    @Override public ResourceLocation getTextureLocation(WyvernEgg egg) { return TextureAtlas.LOCATION_BLOCKS; }

    @Override public void render(WyvernEgg egg, float yaw, float partial, PoseStack pose,
                                 MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        if (egg.cracks() > 0) {
            float t = egg.tickCount + partial;
            double beat = Math.max(0, Math.cos(t * .11));
            pose.mulPose(Axis.ZP.rotationDegrees((float) (egg.cracks() * 2.5 * beat * beat * Math.sin(t * .62))));
        }
        pose.translate(0, .5, 0);
        items.renderStatic(egg.getPickResult(), ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY,
                pose, buffers, egg.level(), egg.getId());
        pose.popPose();
        super.render(egg, yaw, partial, pose, buffers, light);
    }
}
