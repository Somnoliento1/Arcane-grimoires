package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;

import java.util.Map;

/** One model unit is one texel. The soil clips the boxes as they rise or sink. */
final class Glowcap {
    private static final RenderType STEM = RenderType.entityCutoutNoCull(
            ResourceLocation.withDefaultNamespace("textures/block/mushroom_stem.png"));
    private static final RenderType VIOLET = RenderType.entityCutoutNoCull(
            ArcaneGrimoires.id("textures/entity/glowcap_violet.png"));
    private static final RenderType MOSS = RenderType.entityCutoutNoCull(
            ArcaneGrimoires.id("textures/entity/glowcap_moss.png"));
    private final Vec3 base;
    private final AABB visibility;
    private final RenderType cap;
    private final int height, width, phase;

    Glowcap(Vec3 base, int index) {
        this.base = base;
        visibility = new AABB(this.base.add(-1.1, -.2, -1.1), this.base.add(1.1, 2.5, 1.1));
        height = 18 + index % 3;
        width = height >= 20 ? 16 : 14;
        phase = index * 7;
        cap = index % 3 == 1 ? MOSS : VIOLET;
    }

    // World-pass geometry: use distance to the full bounds, never the camera angle.
    boolean visibleFrom(Vec3 eye) {
        return visibility.distanceToSqr(eye) <= 64 * 64;
    }

    static void addBuffers(Map<RenderType, ByteBufferBuilder> materials) {
        materials.put(STEM, new ByteBufferBuilder(8192));
        materials.put(VIOLET, new ByteBufferBuilder(16384));
        materials.put(MOSS, new ByteBufferBuilder(16384));
    }

    Vec3 draw(Vec3 eye, PoseStack stack, MultiBufferSource buffers, ClientLevel world, float age, float growth) {
        float beat = Math.max(0F, (float)Math.cos((age + phase) * Math.PI * .052));
        float scale = (1F + .032F * beat * beat * beat * beat) / 16F;
        float top = height * growth;
        int light = LevelRenderer.getLightColor(world, BlockPos.containing(base.add(0, .6, 0)));
        stack.pushPose();
        stack.translate(base.x - eye.x, base.y - eye.y, base.z - eye.z);
        stack.scale(scale, scale, scale);
        var pose = stack.last();
        if (top > 9) box(buffers.getBuffer(STEM), pose, light, 4, 0, top-9, 5, height-9, 0xFFFFE8C6);
        var skin = buffers.getBuffer(cap);
        box(skin, pose, light, width-2, top-9, top-7, 9, 2, 0xFFAA887D);
        box(skin, pose, light, width, top-7, top-2, 0, 5, 0xFFFFFFFF);
        box(skin, pose, light, width-6, top-2, top, 12, 2, 0xFFFFFFFF);
        stack.popPose();
        return base.add(0, top*scale, 0);
    }

    private static void box(VertexConsumer out, PoseStack.Pose pose, int light, int width,
                            float bottom, float top, int row, int rows, int color) {
        if (top <= 0) return;
        float r = width * .5F, y = Math.max(0, bottom);
        float u = (8-r)/16, v = (8+r)/16;
        float upper = (row + rows - (top-y))/16, lower = (row+rows)/16F;
        for (int side=0; side<4; side++) {
            int x = side==0 ? 1 : side==2 ? -1 : 0;
            int z = side==1 ? 1 : side==3 ? -1 : 0;
            float ax = (x-z)*r, az = (z+x)*r;
            float bx = (x+z)*r, bz = (z-x)*r;
            vertex(out,pose,light,color,ax,top,az,u,upper,x,0,z);
            vertex(out,pose,light,color,ax,y,az,u,lower,x,0,z);
            vertex(out,pose,light,color,bx,y,bz,v,lower,x,0,z);
            vertex(out,pose,light,color,bx,top,bz,v,upper,x,0,z);
        }
        vertex(out,pose,light,color,-r,top,-r,u,u,0,1,0);
        vertex(out,pose,light,color,-r,top, r,u,v,0,1,0);
        vertex(out,pose,light,color, r,top, r,v,v,0,1,0);
        vertex(out,pose,light,color, r,top,-r,v,u,0,1,0);
        if (y <= 0) return;
        vertex(out,pose,light,color,-r,y, r,u,u,0,-1,0);
        vertex(out,pose,light,color,-r,y,-r,u,v,0,-1,0);
        vertex(out,pose,light,color, r,y,-r,v,v,0,-1,0);
        vertex(out,pose,light,color, r,y, r,v,u,0,-1,0);
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, int light, int color,
                               float x, float y, float z, float u, float v, int nx, int ny, int nz) {
        out.addVertex(pose.pose(),x,y,z).setColor(color).setUv(u,v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,nx,ny,nz);
    }
}
