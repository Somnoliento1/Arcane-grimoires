package com.arcanegrimoires.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;

/**
 * A knee for vanilla legs. Every ModelPart carries this (see BentLimbMixin): its boxes are cut at the knee and the
 * lower half turns around it, so skins, trousers and armor fold together without new models.
 */
public interface BentLimb {
    /** @param angle how far the lower half folds back, in radians
     *  @param knee distance from the part's pivot to the knee, in pixels */
    void arcane$bend(float angle, float knee);
    float arcane$angle();
    float arcane$knee();
    /** Moves what hangs from the lower half with it. */
    void arcane$fold(PoseStack stack);
    /** How far the part's boxes hang below its pivot, in pixels. */
    float arcane$length();
    Map<String, ModelPart> arcane$children();
    /** The model this part was baked with, or null. */
    Skeleton arcane$skeleton();
    void arcane$skeleton(Skeleton skeleton);

    static BentLimb of(ModelPart part) { return (BentLimb) (Object) part; }

    static void draw(List<ModelPart.Cube> cubes, float angle, float knee, PoseStack.Pose pose, VertexConsumer out,
                     int light, int overlay, int color) {
        var cutter = new Cutter(angle, knee / 16, pose, out);
        // Boxes are asked for their plain shape: the pose is applied after folding.
        var plain = new PoseStack().last();
        for (var cube : cubes) { cube.compile(plain, cutter, light, overlay, color); }
    }

    final class Cutter implements VertexConsumer {
        private final PoseStack.Pose pose;
        private final VertexConsumer out;
        private final float knee, sin, cos, miter;
        private final float[][] quad = new float[4][5], shape = new float[6][5];
        private final Vector3f scratch = new Vector3f();
        private int filled, corners;

        /** @param knee in blocks. Everything drawn into it is in the space of the limb: y down from its pivot. */
        public Cutter(float angle, float knee, PoseStack.Pose pose, VertexConsumer out) {
            this.pose = pose;
            this.out = out;
            this.knee = knee;
            sin = (float) Math.sin(angle);
            cos = (float) Math.cos(angle);
            miter = (float) Math.tan(angle / 2);
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                              float nx, float ny, float nz) {
            var at = quad[filled++];
            at[0] = x; at[1] = y; at[2] = z; at[3] = u; at[4] = v;
            if (filled < 4) return;
            filled = 0;
            boolean above = false, below = false;
            for (var corner : quad) { if (corner[1] <= knee) above = true; else below = true; }
            if (above) { half(false, below, color, overlay, light, nx, ny, nz); }
            if (below) { half(true, above, color, overlay, light, nx, ny, nz); }
        }

        /** Walks the outline keeping one side of the knee. */
        private void half(boolean shin, boolean cut, int color, int overlay, int light, float nx, float ny, float nz) {
            var normal = pose.transformNormal(nx, shin ? ny * cos - nz * sin : ny, shin ? ny * sin + nz * cos : nz, scratch);
            float a = normal.x, b = normal.y, c = normal.z;
            corners = 0;
            for (int i = 0; i < 4; i++) {
                var from = quad[i];
                var to = quad[(i + 1) % 4];
                if (from[1] > knee == shin) {
                    float y = from[1] - knee, z = from[2];
                    corner(from[0], shin ? knee + y * cos - z * sin : from[1], shin ? y * sin + z * cos : z, from[3], from[4]);
                }
                if (cut && from[1] > knee != to[1] > knee) {
                    // Both halves share this slanted section, so the joint never opens.
                    float t = (knee - from[1]) / (to[1] - from[1]), z = from[2] + (to[2] - from[2]) * t;
                    corner(from[0] + (to[0] - from[0]) * t, knee - z * miter, z, from[3] + (to[3] - from[3]) * t, from[4] + (to[4] - from[4]) * t);
                }
            }
            // Upright boxes always give back four corners, tilted ones may have three or five.
            for (int i = 1; i < corners - 1; i += 2) {
                for (int at : new int[]{0, i, i + 1, Math.min(i + 2, corners - 1)}) {
                    var spot = shape[at];
                    put(spot[0], spot[1], spot[2], spot[3], spot[4], color, overlay, light, a, b, c);
                }
            }
        }

        private void corner(float x, float y, float z, float u, float v) {
            var spot = shape[corners++];
            spot[0] = x; spot[1] = y; spot[2] = z; spot[3] = u; spot[4] = v;
        }

        private void put(float x, float y, float z, float u, float v, int color, int overlay, int light,
                         float nx, float ny, float nz) {
            var at = pose.pose().transformPosition(x, y, z, scratch);
            out.addVertex(at.x, at.y, at.z, color, u, v, overlay, light, nx, ny, nz);
        }

        // ModelPart boxes only use the full call above.
        @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }
}
