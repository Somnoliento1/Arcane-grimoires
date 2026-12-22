package com.arcanegrimoires.client;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.client.vfx.ArcaneBookArt;
import com.arcanegrimoires.client.vfx.ArcaneMesh;
import com.arcanegrimoires.client.vfx.RunicSeal;
import com.arcanegrimoires.ritual.GrimoireRitualEntity;
import com.arcanegrimoires.ritual.RitualOrder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class GrimoireRitualRenderer extends EntityRenderer<GrimoireRitualEntity> {
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final Vec3 NORTH = new Vec3(0, 0, -1);
    private static final Vec3 UP = new Vec3(0, 1, 0);

    GrimoireRitualRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(GrimoireRitualEntity entity) {
        var first = entity.first();
        return com.arcanegrimoires.client.vfx.GrimoireVisualTheme.of(first != null ? first : Grimoires.ALL.getFirst()).texture();
    }

    @Override
    public boolean shouldRender(GrimoireRitualEntity entity, Frustum frustum, double x, double y, double z) {
        return entity.shouldRender(x, y, z);
    }

    @Override
    public void render(GrimoireRitualEntity entity, float yaw, float partial, PoseStack stack,
                       MultiBufferSource buffers, int light) {
        float age = entity.age(partial);
        if (entity.first() == null || age >= GrimoireRitualEntity.DURATION) { return; }
        renderRunes(entity, stack, buffers, age);
        float appearance = GrimoireRitualEntity.eased(age / 15);
        for (int slot = 0; slot < RitualOrder.SIZE; slot++) {
            int lane = entity.winner(slot);
            boolean chosen = lane >= 0;
            float alpha = appearance * (chosen ? 1 : GrimoireRitualEntity.eased((entity.vanishAt(slot) - age) / 8));
            if (alpha < .02F) { continue; }
            var book = entity.book(slot);
            Vec3 pos = entity.bookPosition(slot, age);
            float reveal = chosen ? GrimoireRitualEntity.eased((age - 132) / 16) : 0;
            float size = Mth.lerp(reveal, .92F, 1.28F) * (.60F + .40F * appearance);
            float aim = (float) (Mth.atan2(pos.x, pos.z) * Mth.RAD_TO_DEG);
            stack.pushPose();
            stack.translate(pos.x, pos.y - (1 - appearance) * .42F, pos.z);
            stack.mulPose(Axis.YP.rotationDegrees(Mth.rotLerp(reveal, aim + age *.31F, -entity.facing())));
            stack.mulPose(Axis.ZP.rotationDegrees((1 - reveal) * (8 + Mth.sin(age * .13F + slot) * 12)));
            stack.mulPose(Axis.XP.rotationDegrees(Mth.lerp(reveal, -18, -26)));
            stack.scale(size, size, size);
            float pages = Mth.frac(age * Mth.lerp(reveal, .055F, .29F) + slot * .127F);
            ArcaneBookArt.render(stack, buffers, book, age, pages, Mth.lerp(reveal, 41, 150), alpha);
            stack.popPose();
        }
    }

    private void renderRunes(GrimoireRitualEntity entity, PoseStack stack, MultiBufferSource buffers, float age) {
        var glow = new ArcaneMesh(stack, buffers.getBuffer(RenderType.lightning()));
        float visibility = GrimoireRitualEntity.eased(age / 15) * (1 - GrimoireRitualEntity.eased((age - 166) / 14));
        RunicSeal.ritual(glow, new Vec3(0,.10,0), EAST, NORTH, 4.18, age * 1.5, visibility * .65F);
        glow.ring(new Vec3(0,.18,0), EAST, NORTH, 2.64, age * -.065, 12,.044, 0xCAA16E, visibility * .68F);
        float beam = visibility * (1 - GrimoireRitualEntity.eased((age - 120) / 28));
        for (int strand = 0; strand < 2; strand++) {
            double phase = strand * Math.PI - age * .07;
            glow.ribbon(t -> {
                double turn = phase + t * 8.6;
                double r = .32 + t * .14;
                return new Vec3(Math.cos(turn) * r, .04 + t * 7.6, Math.sin(turn) * r);
            }, 12, EAST, .080, 0xC2A577, 0xEDDDC6, beam * .43F);
        }
        for (int i = 0; i < RitualOrder.SIZE; i++) {
            int lane = i;
            boolean chosen = entity.winner(i) >= 0;
            int deadline = entity.vanishAt(i);
            if (!chosen && age >= deadline) { continue; }
            int hue = entity.book(i).color;
            float fade = chosen ? visibility : visibility * GrimoireRitualEntity.eased((deadline - age) / 9);
            glow.ribbon(t -> entity.bookPosition(lane, Math.max(0, age - (float) (8 * (1 - t)))),
                    4, UP, chosen ? .105 : .065, hue, hue, fade * .62F);
        }
        if (age >= GrimoireRitualEntity.REVEAL) {
            var first = entity.first();
            var second = entity.second();
            float t = (age - GrimoireRitualEntity.REVEAL) / 30;
            glow.ring(new Vec3(0, .17 + t * .32, 0), EAST, NORTH, .2 + 9.5 * t, age * .10, 75,
                    .09, first.color, (1 - t) * .85F);
            RunicSeal.draw(glow, first, new Vec3(0,.27 + t,0), EAST, NORTH, .7 + 4.0 * t, age, (1 - t) * .60F);
            if (second != null) {
                RunicSeal.draw(glow, second, new Vec3(0,.42 + t,0), EAST, NORTH, .6 + 3.25 * t, -age, (1 - t) * .65F);
            }
        }
    }
}


