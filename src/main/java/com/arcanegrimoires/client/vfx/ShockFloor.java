package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.mixin.ModelPartChildren;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.util.RenderUtil;

/**
 * Finds the lowest corner of a body, to keep whoever convulses over the floor: the clips are made for one set of
 * proportions, and every mob that uses them has its own.
 */
final class ShockFloor {
    /** Where a vanilla model has its feet, in blocks and going down. */
    static final float VANILLA = 1.5F;
    private static final Vector3f CORNER = new Vector3f();

    private ShockFloor() {}

    /** How far down a vanilla model reaches, in blocks. */
    static float lowest(ModelPart part, PoseStack stack, float low) {
        if (!part.visible) { return low; }
        var inside = (ModelPartChildren) (Object) part;
        stack.pushPose();
        part.translateAndRotate(stack);
        if (!part.skipDraw) {
            for (var cube : inside.arcane$cubes()) {
                low = lowest(stack.last().pose(), cube.minX / 16, cube.minY / 16, cube.minZ / 16, cube.maxX / 16, cube.maxY / 16, cube.maxZ / 16, low);
            }
        }
        for (var child : inside.arcane$children().values()) { low = lowest(child, stack, low); }
        stack.popPose();
        return low;
    }

    static float lowest(Matrix4f pose, float x0, float y0, float z0, float x1, float y1, float z1, float low) {
        for (int i = 0; i < 8; i++) {
            low = Math.max(low, pose.transformPosition(CORNER.set((i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1)).y);
        }
        return low;
    }

    /** The same for a GeckoLib model, which has its feet at zero and goes up. */
    static float lowest(GeoBone bone, PoseStack stack, float low) {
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
                    for (var vertex : quad.vertices()) { low = Math.min(low, stack.last().pose().transformPosition(CORNER.set(vertex.position())).y); }
                }
                stack.popPose();
            }
        }
        if (!bone.isHidingChildren()) { for (var child : bone.getChildBones()) { low = lowest(child, stack, low); } }
        stack.popPose();
        return low;
    }
}
