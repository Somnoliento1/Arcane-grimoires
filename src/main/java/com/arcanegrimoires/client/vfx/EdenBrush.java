package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.AbyssWater.Frame;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Boxes with the textures of the blocks, and the fruits, all with the light of the place where they are. */
final class EdenBrush {
    private static final RenderType BLOCKS = RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS),
            FRUIT = RenderType.entityCutoutNoCull(ArcaneGrimoires.id("textures/entity/fruto.png"));
    final Vec3 eye;
    private final PoseStack.Pose pose;
    private final MultiBufferSource buffers;
    private final ClientLevel world;

    EdenBrush(PoseStack stack, MultiBufferSource buffers, ClientLevel world, Vec3 eye) {
        pose = stack.last();
        this.buffers = buffers;
        this.world = world;
        this.eye = eye;
    }

    int light(Vec3 at) { return LevelRenderer.getLightColor(world, BlockPos.containing(at)); }

    /** Centred on the frame, with its grain along z. A texel is always a sixteenth of a block, as in the rest of the game. */
    void box(Frame f, double x, double y, double z, TextureAtlasSprite side, TextureAtlasSprite end, int color, int light) {
        var to = buffers.getBuffer(BLOCKS);
        Vec3 a = f.x().scale(x), b = f.y().scale(y), c = f.z().scale(z);
        face(to, f.at().add(a), b, c, f.x(), y, z, side, color, light);
        face(to, f.at().subtract(a), b, c, f.x().reverse(), y, z, side, color, light);
        face(to, f.at().add(b), a, c, f.y(), x, z, side, color, light);
        face(to, f.at().subtract(b), a, c, f.y().reverse(), x, z, side, color, light);
        if (end == null) return;
        face(to, f.at().add(c), a, b, f.z(), x, y, end, color, light);
        face(to, f.at().subtract(c), a, b, f.z().reverse(), x, y, end, color, light);
    }

    private void face(VertexConsumer to, Vec3 at, Vec3 u, Vec3 v, Vec3 normal, double wide, double tall, TextureAtlasSprite sprite, int color, int light) {
        float u1 = sprite.getU((float) Math.min(1, wide * 2)), v1 = sprite.getV((float) Math.min(1, tall * 2));
        corner(to, at, u, v, -1, -1, sprite.getU0(), sprite.getV0(), normal, color, light);
        corner(to, at, u, v, 1, -1, u1, sprite.getV0(), normal, color, light);
        corner(to, at, u, v, 1, 1, u1, v1, normal, color, light);
        corner(to, at, u, v, -1, 1, sprite.getU0(), v1, normal, color, light);
    }

    private void corner(VertexConsumer to, Vec3 at, Vec3 a, Vec3 b, int i, int j, float u, float v, Vec3 normal, int color, int light) {
        to.addVertex(pose, (float) (at.x + a.x * i + b.x * j), (float) (at.y + a.y * i + b.y * j), (float) (at.z + a.z * i + b.z * j))
                .setColor(0xFF000000 | color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
    }

    /** Hangs from the frame. */
    void fruit(Frame f, int light) {
        var parts = AbyssModel.get(AbyssModel.FRUIT);
        if (parts == null) return;
        var to = buffers.getBuffer(FRUIT);
        parts.forEach((part, numbers) -> {
            int shine = part.equals("shine") ? LightTexture.FULL_BRIGHT : light;
            for (int i = 0; i < numbers.length; i += 8) {
                Vec3 p = f.point(numbers[i], numbers[i + 1], numbers[i + 2]), n = f.way(numbers[i + 3], numbers[i + 4], numbers[i + 5]);
                to.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(-1).setUv(numbers[i + 6], numbers[i + 7])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(shine).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
            }
        });
    }

    /** What is solid goes before the lights that shine on it. */
    void finish() {
        if (buffers instanceof MultiBufferSource.BufferSource pending) {
            pending.endBatch(BLOCKS);
            pending.endBatch(FRUIT);
        }
    }
}
