package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.mixin.ModelPartCubes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.util.RenderUtil;

import java.util.function.Consumer;

/**
 * Finds the corners of a body, to keep whoever convulses over the floor and to know how much room it takes: the clips are
 * made for one set of proportions, and every mob that uses them has its own. Also where a part of it is.
 */
final class ShockFloor {
    /** Where a vanilla model has its feet, in blocks and going down. */
    static final float VANILLA = 1.5F;
    private static final Vector3f CORNER = new Vector3f();

    private ShockFloor() {}

    /** Every corner of a vanilla model, in blocks. The vector is always the same one. */
    static void corners(ModelPart part, PoseStack stack, Consumer<Vector3f> each) {
        if (!part.visible) { return; }
        stack.pushPose();
        part.translateAndRotate(stack);
        if (!part.skipDraw) {
            for (var cube : ((ModelPartCubes) (Object) part).arcane$cubes()) {
                corners(stack.last().pose(), cube.minX / 16, cube.minY / 16, cube.minZ / 16, cube.maxX / 16, cube.maxY / 16, cube.maxZ / 16, each);
            }
        }
        for (var child : BentLimb.of(part).arcane$children().values()) { corners(child, stack, each); }
        stack.popPose();
    }

    static void corners(Matrix4f pose, float x0, float y0, float z0, float x1, float y1, float z1, Consumer<Vector3f> each) {
        for (int i = 0; i < 8; i++) { each.accept(pose.transformPosition(CORNER.set((i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1))); }
    }


    /** Pixels that the boxes of a part fill, without those of its children. */
    static float bulk(ModelPart part) {
        float all = 0;
        for (var cube : ((ModelPartCubes) (Object) part).arcane$cubes()) { all += (cube.maxX - cube.minX) * (cube.maxY - cube.minY) * (cube.maxZ - cube.minZ); }
        return all;
    }

    /** Middle of the boxes of a part, on a pose that already is its own, and one of their corners. */
    static Vector3f[] box(ModelPart part, PoseStack stack) {
        var low = new Vector3f(Float.POSITIVE_INFINITY);
        var high = new Vector3f(Float.NEGATIVE_INFINITY);
        for (var cube : ((ModelPartCubes) (Object) part).arcane$cubes()) {
            low.min(CORNER.set(cube.minX, cube.minY, cube.minZ));
            high.max(CORNER.set(cube.maxX, cube.maxY, cube.maxZ));
        }
        var pose = stack.last().pose();
        return new Vector3f[]{pose.transformPosition(low.add(high, new Vector3f()).mul(.5F / 16)), pose.transformPosition(high.mul(1 / 16F))};
    }

    /** The same for a GeckoLib model, in blocks from its feet. */
    static Vector3f[] box(GeoBone bone) {
        var chain = new java.util.ArrayDeque<GeoBone>();
        for (var up = bone; up != null; up = up.getParent()) { chain.push(up); }
        var stack = new PoseStack();
        for (var up : chain) { RenderUtil.prepMatrixForBone(stack, up); }
        var low = new Vector3f(Float.POSITIVE_INFINITY);
        var high = new Vector3f(Float.NEGATIVE_INFINITY);
        for (var cube : bone.getCubes()) {
            for (var quad : cube.quads()) {
                if (quad == null) { continue; }
                for (var vertex : quad.vertices()) {
                    low.min(vertex.position());
                    high.max(vertex.position());
                }
            }
        }
        var pose = stack.last().pose();
        return new Vector3f[]{pose.transformPosition(low.add(high, new Vector3f()).mul(.5F)), pose.transformPosition(high)};
    }

    /** How far down a GeckoLib model reaches. It has its feet at zero and goes up. */
    static float lowest(GeoBone bone, PoseStack stack, float low) {
        float[] far = {low};
        corners(bone, stack, corner -> far[0] = Math.min(far[0], corner.y));
        return far[0];
    }

    static void corners(GeoBone bone, PoseStack stack, Consumer<Vector3f> each) {
        stack.pushPose();
        RenderUtil.prepMatrixForBone(stack, bone);
        if (!bone.isHidden()) {
            for (var cube : bone.getCubes()) {
                stack.pushPose();
                RenderUtil.translateToPivotPoint(stack, cube);
                RenderUtil.rotateMatrixAroundCube(stack, cube);
                RenderUtil.translateAwayFromPivotPoint(stack, cube);
                for (var quad : cube.quads()) {
                    if (quad == null) { continue; }
                    for (var vertex : quad.vertices()) { each.accept(stack.last().pose().transformPosition(CORNER.set(vertex.position()))); }
                }
                stack.popPose();
            }
        }
        if (!bone.isHidingChildren()) { for (var child : bone.getChildBones()) { corners(child, stack, each); } }
        stack.popPose();
    }
}
