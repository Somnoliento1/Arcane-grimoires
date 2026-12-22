package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.model.SurfBoardModel;
import com.arcanegrimoires.client.model.SurfWaveModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class SurfModels {
    static final ResourceLocation BOARD = ResourceLocation.fromNamespaceAndPath("arcane_grimoires","textures/entity/surf_board.png");
    static final float DASH_RISE = .94F, BOARD_SCALE = 1.35F;
    private static SurfBoardModel<Entity> board;
    static void register() {
        EntityModelLayerRegistry.registerModelLayer(SurfBoardModel.LAYER_LOCATION,SurfBoardModel::createBodyLayer);
        EntityModelLayerRegistry.registerModelLayer(SurfWaveModel.LAYER_LOCATION,SurfWaveModel::createBodyLayer);
    }
    private static void load() {
        if (board == null) {
            var models = Minecraft.getInstance().getEntityModels();
            board = new SurfBoardModel<>(models.bakeLayer(SurfBoardModel.LAYER_LOCATION));
        }
    }
    private static void transform(PoseStack stack, float yaw, float xz, float y) {
        stack.mulPose(Axis.YP.rotationDegrees(180-yaw));
        stack.scale(-xz,-y,xz);
        stack.translate(0,-1.5,0);
    }
    static void board(PoseStack stack, MultiBufferSource buffers, Vec3 at, float yaw, float bank, float pitch, float size) {
        load();
        stack.pushPose(); stack.translate(at.x,at.y,at.z); transform(stack,yaw,size,size);
        board.setupAnim(null,bank,pitch,0,0,0);
        board.renderToBuffer(stack,buffers.getBuffer(RenderType.entityTranslucent(BOARD)),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,0xC8FFFFFF);
        stack.popPose();
    }
    static void wave(PoseStack stack, MultiBufferSource buffers, ClientLevel level, Vec3 at, float yaw, float bank, float pitch, float width, float height, float age) {
        load();
        stack.pushPose(); stack.translate(at.x,at.y,at.z); transform(stack,yaw,width,height);
        // The water atlas is animated by Minecraft itself, including resource packs.
        // Biome tint + environmental light are identical inputs to vanilla water.
        BlockPos pos=BlockPos.containing(at.add(0,.35,0));
        int tint=BiomeColors.getAverageWaterColor(level,pos);
        int light=LevelRenderer.getLightColor(level,pos);
        var atlas=Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        var flow=atlas.apply(ResourceLocation.withDefaultNamespace("block/water_flow"));
        var still=atlas.apply(ResourceLocation.withDefaultNamespace("block/water_still"));
        var waterVertices=buffers.getBuffer(RenderType.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS));
        SurfWaveSkin.render(stack,still.wrap(waterVertices),flow.wrap(waterVertices),bank,pitch,age,tint,light);
        // The crest is continuous water now. Existing splash/cloud particles supply the foam.
        stack.popPose();
    }
}




