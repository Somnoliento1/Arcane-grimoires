package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.coliseum.GladiatorNetEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** In flight, an open disc that spins toward its target. On the target, a cloth that drapes over it down to the ground. */
final class GladiatorNetRenderer extends EntityRenderer<GladiatorNetEntity> {
    private static final ResourceLocation TEXTURE = ArcaneGrimoires.id("textures/entity/gladiator_net.png");
    private static final int SIDES = 12;
    /** Height, then radius, of each ring of the draped net, as fractions of the creature's size. */
    private static final float[][] DRAPE = {{1.06F, 0}, {1.04F, .3F}, {.86F, .56F}, {.5F, .68F}, {.16F, .8F}, {.01F, 1.05F}};

    GladiatorNetRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override public ResourceLocation getTextureLocation(GladiatorNetEntity net) { return TEXTURE; }

    @Override
    public void render(GladiatorNetEntity net, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        var cloth = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        float age = net.tickCount + partial;
        stack.pushPose();
        Entity prey = net.prey();
        if (prey != null) {
            Vec3 shift = prey.getPosition(partial).subtract(net.getPosition(partial));
            stack.translate(shift.x, shift.y, shift.z);
            drape(stack.last(), cloth, prey.getBbWidth(), prey.getBbHeight(), age, light);
        } else if (!net.caught()) {
            Vec3 way = net.getDeltaMovement();
            stack.translate(0, .25, 0);
            stack.mulPose(Axis.YP.rotation((float) Mth.atan2(way.x, way.z)));
            stack.mulPose(Axis.XP.rotation((float) (Math.PI / 2 - Mth.atan2(way.y, way.horizontalDistance()))));
            stack.mulPose(Axis.YP.rotation(age * .45F));
            disc(stack.last(), cloth, Mth.lerp(Math.min(1, age / 7), .35F, 1.15F), light);
        }
        stack.popPose();
        super.render(net, yaw, partial, stack, buffers, light);
    }

    /** The middle leads and the weighted rim trails behind it. */
    private static void disc(PoseStack.Pose pose, VertexConsumer cloth, float radius, int light) {
        float[] rings = {0, .35F, .7F, 1};
        for (int ring = 0; ring < 3; ring++) for (int side = 0; side < SIDES; side++) {
            float[] near = {radius * rings[ring], -.4F * rings[ring] * rings[ring] * radius}, far = {radius * rings[ring + 1], -.4F * rings[ring + 1] * rings[ring + 1] * radius};
            patch(pose, cloth, side, near, near, far, far, rings[ring], rings[ring + 1], light);
        }
    }

    private static void drape(PoseStack.Pose pose, VertexConsumer cloth, float width, float height, float age, int light) {
        for (int ring = 0; ring < DRAPE.length - 1; ring++) for (int side = 0; side < SIDES; side++)
            patch(pose, cloth, side, fold(ring, side, width, height, age), fold(ring, side + 1, width, height, age),
                    fold(ring + 1, side, width, height, age), fold(ring + 1, side + 1, width, height, age),
                    ring * .4F, (ring + 1) * .4F, light);
    }

    /** Radius and height of one knot. The folds breathe as whatever is inside struggles. */
    private static float[] fold(int ring, int side, float width, float height, float age) {
        side %= SIDES;
        float pull = ring == 0 ? 0 : .05F * Mth.sin(age * .9F + side * 2.1F + ring) + (side % 2 == 0 ? .05F : -.03F);
        return new float[]{DRAPE[ring][1] * (width + .25F) + pull * (width + .4F), DRAPE[ring][0] * height};
    }

    private static void patch(PoseStack.Pose pose, VertexConsumer cloth, int side, float[] a, float[] b, float[] c, float[] d, float v0, float v1, int light) {
        float from = Mth.TWO_PI * side / SIDES, to = Mth.TWO_PI * (side + 1) / SIDES;
        float u0 = side / 3F, u1 = (side + 1) / 3F;
        knot(pose, cloth, a, from, u0, v0, light);
        knot(pose, cloth, b, to, u1, v0, light);
        knot(pose, cloth, d, to, u1, v1, light);
        knot(pose, cloth, c, from, u0, v1, light);
    }

    private static void knot(PoseStack.Pose pose, VertexConsumer cloth, float[] point, float angle, float u, float v, int light) {
        float x = Mth.cos(angle), z = Mth.sin(angle);
        cloth.addVertex(pose, x * point[0], point[1], z * point[0]).setColor(-1).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
    }
}
