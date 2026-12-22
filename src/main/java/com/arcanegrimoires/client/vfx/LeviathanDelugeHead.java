package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.model.DragonHeadModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Unchanged original head and texture, reserved for Diluvio (Nv. 100). */
final class LeviathanDelugeHead {
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("arcane_grimoires", "textures/entity/dragon_head.png");
    static final RenderType MATERIAL = RenderType.entityTranslucent(TEXTURE);
    private static DragonHeadModel<Entity> head;
    private static EntityModelSet models;

    static void register() {
        EntityModelLayerRegistry.registerModelLayer(DragonHeadModel.LAYER_LOCATION, DragonHeadModel::createBodyLayer);
    }

    static void renderHead(PoseStack stack, MultiBufferSource buffers, Vec3 mouth, Vec3 travel,
                           float size, float jaw, float opacity) {
        var set = Minecraft.getInstance().getEntityModels();
        if (head == null || models != set) {
            models = set;
            head = new DragonHeadModel<>(set.bakeLayer(DragonHeadModel.LAYER_LOCATION));
        }
        stack.pushPose();
        stack.translate(mouth.x, mouth.y, mouth.z);
        LeviathanBiteView.orient(stack, travel);
        stack.scale(-size, -size, size);
        stack.translate(0, -17 / 16.0, 12 / 16.0);
        head.jaw.xRot = jaw;
        head.renderToBuffer(stack, buffers.getBuffer(MATERIAL), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                Mth.floor(Mth.clamp(opacity * (184 / 255F), 0, 1) * 255) << 24 | 0xFFFFFF);
        stack.popPose();
    }
}
