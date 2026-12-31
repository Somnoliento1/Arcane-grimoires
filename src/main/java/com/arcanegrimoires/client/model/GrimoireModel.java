package com.arcanegrimoires.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * The one grimoire that all twelve share: violet leather, stepped gold and a star on each cover.
 * Everything on the covers is built from voxels of half a pixel, so the gold really stands out.
 * The ring of gems, which tells one grimoire from another, belongs to GemRing.
 */
public final class GrimoireModel {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath("arcane_grimoires", "grimoire"), "main");
    private static final float VOXEL = .5F;
    /** Middle of a cover, from its hinge. */
    private static final float MIDDLE = 5.5F;
    /** How far each cover swings, in radians. */
    private static final float SWING = 1.22F;
    /** Swatches of the texture, in model pixels. */
    private static final int GOLD = 48, LIGHT = 100;

    private final ModelPart grimoire, front, back, left, right, flip;

    public GrimoireModel(ModelPart root) {
        grimoire = root.getChild("grimoire");
        front = grimoire.getChild("cover_front");
        back = grimoire.getChild("cover_back");
        left = grimoire.getChild("pages_left");
        right = grimoire.getChild("pages_right");
        flip = grimoire.getChild("page_flip");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        var spine = CubeListBuilder.create().texOffs(24, 0).addBox(-2.5F, -8, -6, 5, 16, 2);
        for (float y : new float[]{-5.75F, 0, 5.75F})
            spine.texOffs(GOLD, 0).addBox(-2.8F, y - .6F, -6.3F, 5.6F, 1.2F, 2.2F);
        PartDefinition book = mesh.getRoot().addOrReplaceChild("grimoire", spine, PartPose.ZERO);
        cover(book, "cover_front", 1);
        cover(book, "cover_back", -1);
        book.addOrReplaceChild("pages_left", CubeListBuilder.create().texOffs(0, 28).addBox(-1, -7, 0, 1, 14, 10),
                PartPose.offset(1.5F, 0, -5));
        book.addOrReplaceChild("page_flip", CubeListBuilder.create().texOffs(22, 28).addBox(-.5F, -7, 0, 1, 14, 10),
                PartPose.offset(0, 0, -5));
        book.addOrReplaceChild("pages_right", CubeListBuilder.create().texOffs(0, 28).addBox(0, -7, 0, 1, 14, 10),
                PartPose.offset(-1.5F, 0, -5));
        return LayerDefinition.create(mesh, 128, 128);
    }

    /** side is 1 for the front cover, whose outer face looks to +X, and -1 for the back one. */
    private static void cover(PartDefinition book, String name, int side) {
        var cubes = CubeListBuilder.create().texOffs(0, 0).addBox(-.5F, -8, 0, 1, 16, 11);
        int steps = 9;
        for (int row = 0; row < steps; row++) {
            float length = (steps - row) * VOXEL;
            float rim = row == 0 ? .25F : 0;
            for (int end = -1; end <= 1; end += 2) {
                float y = end < 0 ? -8 + row * VOXEL - rim : 8 - (row + 1) * VOXEL;
                gold(cubes, row + 3 * end + 3, side, -.55F, .85F, y, VOXEL + rim, 0, length);
                gold(cubes, row + 3 * end + 9, side, -.55F, .85F, y, VOXEL + rim, 11 - length, length + .25F);
            }
        }
        // The clasps of the spine reach the cover.
        for (float y : new float[]{-5.75F, 0, 5.75F}) gold(cubes, 5, side, .4F, .95F, y - .6F, 1.2F, -.3F, 1.3F);
        for (int row = -10; row <= 10; row++) {
            float outer = reach(row, 10.4F, 8.6F), inner = reach(row, 8.1F, 6.5F);
            if (outer < 0) continue;
            int from = Math.round(inner < 0 ? 0 : inner + 1), to = Math.round(outer);
            if (from > to) from = to;
            float y = (row - .5F) * VOXEL;
            if (from == 0) {
                gold(cubes, row + 12, side, .5F, .9F, y, VOXEL, MIDDLE - (to + .5F) * VOXEL, (2 * to + 1) * VOXEL);
            } else {
                float length = (to - from + 1) * VOXEL;
                gold(cubes, row + 12, side, .5F, .9F, y, VOXEL, MIDDLE - (to + .5F) * VOXEL, length);
                gold(cubes, row + 15, side, .5F, .9F, y, VOXEL, MIDDLE + (from - .5F) * VOXEL, length);
            }
        }
        var cover = book.addOrReplaceChild(name, cubes, PartPose.offset(2 * side, 0, -5));

        var star = CubeListBuilder.create();
        for (int row = -6; row <= 6; row++) {
            int far = Math.abs(row);
            int half = far == 0 ? 5 : far == 1 ? 2 : far == 2 ? 1 : 0;
            star.texOffs(LIGHT, 0).addBox(side > 0 ? .5F : -1, (row - .5F) * VOXEL, MIDDLE - (half + .5F) * VOXEL,
                    .5F, VOXEL, (2 * half + 1) * VOXEL);
        }
        // A whiter, taller heart.
        star.texOffs(LIGHT, 12).addBox(side > 0 ? .5F : -1.2F, -.25F, MIDDLE - .75F, .7F, .5F, 1.5F)
                .texOffs(LIGHT, 12).addBox(side > 0 ? .5F : -1.2F, -.75F, MIDDLE - .25F, .7F, 1.5F, .5F);
        cover.addOrReplaceChild("star", star, PartPose.ZERO);
    }

    /** Half the width, in voxels, of a rhombus at that row; negative outside of it. */
    private static float reach(int row, float tall, float wide) {
        return wide * (1 - Math.abs(row) / tall);
    }

    private static void gold(CubeListBuilder cubes, int seed, int side, float low, float high,
                             float y, float height, float z, float length) {
        cubes.texOffs(GOLD + Math.floorMod(seed * 7, 30), Math.floorMod(seed * 5, 17))
                .addBox(side > 0 ? low : -high, y, z, high - low, height, length);
    }

    /** Zero is the closed book. The page goes from -1 to 1, one cover to the other. */
    public void pose(float opening, float page) {
        float open = Mth.clamp(opening, 0, 1);
        front.yRot = left.yRot = SWING * open;
        back.yRot = right.yRot = -SWING * open;
        flip.yRot = (SWING - .06F) * open * Mth.clamp(page, -1, 1);
    }

    public void renderBook(PoseStack stack, VertexConsumer vertices, int light, int overlay, int color) {
        front.getChild("star").visible = back.getChild("star").visible = false;
        grimoire.render(stack, vertices, light, overlay, color);
    }

    /** side is 1 or -1, as for the covers. The stack ends in the frame of that cover. */
    public void toCover(PoseStack stack, int side) {
        (side > 0 ? front : back).translateAndRotate(stack);
    }

    public void renderStar(PoseStack stack, VertexConsumer vertices, int side, int light, int overlay, int color) {
        var star = (side > 0 ? front : back).getChild("star");
        star.visible = true;
        star.render(stack, vertices, light, overlay, color);
    }

    /** Where the star shines, in blocks, in the frame of its cover. */
    public static float starDepth() { return MIDDLE / 16; }
}
