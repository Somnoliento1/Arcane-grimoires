package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.client.model.AbyssalVortexModel;
import com.arcanegrimoires.magic.AbyssalVortex;
import com.arcanegrimoires.net.ArcaneVisuals.VortexState;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class AbyssalVortexView {
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("arcane_grimoires", "textures/entity/abyssal_vortex.png");
    private static final RenderType MATERIAL = RenderType.entityTranslucent(TEXTURE);
    // The inner light is drawn before the translucent model, so the latter's
    // depth mask cannot hide the core while its original texture stays intact.
    private static final RenderType INNER_GLOW = RenderType.create("arcane_abyssal_vortex_core", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 16384, false, false, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    private static final Vec3 EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1), UP = new Vec3(0, 1, 0);
    private static final int ABYSS = 0x153A83, WATER = 0x7DD3FC, FOAM = 0xE0F2FE;
    private static final double TURN = Math.PI * 2;
    private static AbyssalVortexModel<Entity> model;

    private final Vec3 center;
    private final WhirlpoolSound sound;
    private int synchronizedAge, received;

    AbyssalVortexView(VortexState packet, int tick) {
        center = packet.center();
        sync(packet.age(), tick);
        sound = new WhirlpoolSound(center);
        Minecraft.getInstance().getSoundManager().play(sound);
    }

    private static final class WhirlpoolSound extends AbstractSoundInstance {
        WhirlpoolSound(Vec3 center) {
            super(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE, SoundSource.PLAYERS, RandomSource.create());
            x = center.x; y = center.y + 2; z = center.z;
            attenuation = Attenuation.LINEAR;
            looping = true;
            volume = 1.7F;
            pitch = .70F;
        }
    }

    static void register() {
        EntityModelLayerRegistry.registerModelLayer(AbyssalVortexModel.LAYER_LOCATION, AbyssalVortexModel::createBodyLayer);
    }

    void sync(int age, int tick) { synchronizedAge = age; received = tick; }
    float age(float tick) { return synchronizedAge + tick - received; }
    boolean finished(int tick) { return age(tick) >= AbyssalVortex.DURATION; }
    void close() { Minecraft.getInstance().getSoundManager().stop(sound); }

    private static float growth(float age) {
        if (age < AbyssalVortex.OPEN_TICKS) { return .1F + .9F * ProceduralPlayerPose.outCubic(age / AbyssalVortex.OPEN_TICKS); }
        if (age < AbyssalVortex.IMPLODE_TICK) { return 1; }
        return 1 - ProceduralPlayerPose.outCubic((age - AbyssalVortex.IMPLODE_TICK) / (AbyssalVortex.DURATION - AbyssalVortex.IMPLODE_TICK));
    }

    void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, Vec3 eye, int tick, float partial) {
        float age = age(tick + partial);
        if (age < 0 || age >= AbyssalVortex.DURATION || center.distanceToSqr(eye) > 84 * 84) { return; }
        float growth = growth(age);
        if (growth > .008F) {
            if (model == null) {
                model = new AbyssalVortexModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(AbyssalVortexModel.LAYER_LOCATION));
            }
            core(new ArcaneMesh(stack, buffers.getBuffer(INNER_GLOW)).twoSided(), eye, age, growth);
            stack.pushPose();
            stack.translate(center.x, center.y, center.z);
            layer(stack, buffers, age, 9.5F * growth, 11.0F * growth, 0x55A5F3FC);
            layer(stack, buffers, 4 - age * 1.48F, 7.0F * growth, 10.6F * growth, 0x857DD3FC);
            stack.popPose();
            seal(mesh, age, growth);
            spirals(mesh, age, growth);
            coreHalo(mesh, eye, age, growth);
            mist(mesh, eye, age, growth);
        }
        if (age >= AbyssalVortex.IMPLODE_TICK) { collapse(mesh, age - AbyssalVortex.IMPLODE_TICK); }
    }

    private static void layer(PoseStack stack, MultiBufferSource buffers, float spin, float width, float height, int color) {
        stack.pushPose();
        stack.scale(-width, -height, width);
        // The exported parent pivot is at Y=24, so translate it to the floor.
        stack.translate(0, -24 / 16.0, 0);
        model.setupAnim(null, 0, 0, spin, 0, 0);
        model.renderToBuffer(stack, buffers.getBuffer(MATERIAL), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
        stack.popPose();
    }

    private void seal(ArcaneMesh mesh, float age, float growth) {
        double radius = AbyssalVortex.RADIUS * growth;
        Vec3 floor = center.add(0, .05, 0);
        mesh.glowDisc(floor, EAST, SOUTH, radius, ABYSS, .14F * growth);
        RunicSeal.draw(mesh, Grimoires.get("abyssal_tides"), floor, EAST, SOUTH, radius, age * 7, growth * .88F);
        mesh.ring(floor.add(0, .04, 0), EAST, SOUTH, radius * .96, -age * .045, 72, .055, FOAM, growth * .9F);
        mesh.ring(floor, EAST, SOUTH, radius * .46, age * .1, 48, .16, WATER, growth * .53F);
    }

    private void spirals(ArcaneMesh mesh, float age, float growth) {
        for (int strand = 0; strand < 6; strand++) {
            double phase = strand * TURN / 6 + age * .32;
            mesh.ribbon(t -> {
                double angle = phase + t * TURN * 1.65;
                double radius = growth * (3.55 + 5.6 * t + .25 * Math.sin(t * 10 - age * .24));
                return ArcaneMesh.radial(center.add(0, growth * (.30 + 16.4 * t), 0), EAST, SOUTH, radius, angle);
            }, 35, UP, (.48 + .16 * (strand % 2)) * growth, WATER, FOAM, .93F * growth);
        }
        for (int band = 0; band < 4; band++) {
            double y = growth * (2.0 + band * 4.05);
            double radius = growth * (3.5 + band * 1.79);
            double phase = age * (.18 - band * .026) + band;
            mesh.ribbon(t -> ArcaneMesh.radial(center.add(0, y + growth * .52 * Math.sin(t * TURN), 0), EAST, SOUTH,
                            radius, phase + t * TURN * .72), 26, UP, .66 * growth, ABYSS, WATER, .48F * growth);
        }
    }

    private void core(ArcaneMesh mesh, Vec3 eye, float age, float growth) {
        Vec3 point = center.add(0, 9.65 * growth, 0);
        double pulse = growth * (2.95 + .38 * Math.sin(age * .30));
        Vec3 toward = eye.subtract(point).normalize(), side = LeviathanBiteView.side(toward), up = toward.cross(side).normalize();
        mesh.glowDisc(point, side, up, pulse * 2.65, ABYSS, .41F * growth);
        mesh.glowDisc(point, side, up, pulse * 1.75, WATER, .93F * growth);
        mesh.glowDisc(point, side, up, pulse * .83, FOAM, growth);
        mesh.sphere(point, pulse * .86, age * .12, WATER, FOAM, .56F * growth);
        for (int i = 0; i < 4; i++) {
            double phase = age * .24 + i * TURN / 4;
            mesh.ribbon(t -> ArcaneMesh.radial(point.add(0, Math.sin(t * Math.PI) * growth * .8, 0), EAST, SOUTH,
                            pulse * (.22 + t * 1.38), phase + 2.2 * t), 18, UP, .20 * growth, WATER, FOAM, .86F * growth);
        }
    }

    private void coreHalo(ArcaneMesh mesh, Vec3 eye, float age, float growth) {
        Vec3 point = center.add(0, 9.65 * growth, 0);
        Vec3 view = eye.subtract(point);
        if (view.lengthSqr() < .01) { return; }
        Vec3 toward = view.normalize(), side = LeviathanBiteView.side(toward), up = toward.cross(side).normalize();
        // Soft reflected light on the front water surface makes the interior
        // pulse legible even when both rotating shells overlap the eye.
        Vec3 reflection = point.add(toward.scale(Math.min(6.9 * growth, view.length() * .78)));
        double pulse = growth * (2.25 + .28 * Math.sin(age * .30));
        mesh.glowDisc(reflection, side, up, pulse * 1.8, WATER, .34F * growth);
        mesh.glowDisc(reflection, side, up, pulse * .85, WATER, .71F * growth);
        mesh.glowDisc(reflection, side, up, pulse * .37, FOAM, .84F * growth);
    }

    private void mist(ArcaneMesh mesh, Vec3 eye, float age, float growth) {
        for (int i = 0; i < 20; i++) {
            double phase = i * 2.399963 + age * (i < 10 ? .16 : .095);
            double progress = (age * .05 + i * .137) % 1;
            double radius = growth * (i < 10 ? 3 + 2.9 * progress : 7.1 + 2.1 * progress);
            double height = growth * (i < 10 ? .10 + progress * 1.6 : 14.5 + progress * 2.2);
            Vec3 point = ArcaneMesh.radial(center.add(0, height, 0), EAST, SOUTH, radius, phase);
            Vec3 toward = eye.subtract(point).normalize();
            Vec3 side = LeviathanBiteView.side(toward), up = toward.cross(side).normalize();
            float alpha = growth * (float) Math.sin(progress * Math.PI);
            mesh.glowDisc(point, side, up, growth * (1.35 + .75 * (i % 3)), i < 10 ? FOAM : WATER, alpha * .18F);
            if (i % 2 == 0) {
                mesh.ring(point, side, up, (.11 + .09 * (i % 4)) * growth, 0, 12, .032, FOAM, alpha * .76F);
            }
        }
        for (int i = 0; i < 28; i++) {
            double p = (age * .042 + i * .073) % 1;
            double phase = age * .28 + i * 2.399963 + p * 4;
            Vec3 point = ArcaneMesh.radial(center.add(0, p * 16 * growth, 0), EAST, SOUTH, growth * (2.1 + p * 4.6), phase);
            Vec3 tail = point.add(-Math.sin(phase) * .36, .12, Math.cos(phase) * .36);
            mesh.cross(point, tail, .035 * growth, i % 3 == 0 ? ABYSS : WATER, growth * .64F);
        }
    }

    private void collapse(ArcaneMesh mesh, float elapsed) {
        float t = Mth.clamp(elapsed / 10, 0, 1), fade = 1 - t;
        double radius = AbyssalVortex.IMPLOSION_RADIUS * ProceduralPlayerPose.outCubic(t);
        Vec3 floor = center.add(0, .11, 0);
        mesh.glowDisc(floor, EAST, SOUTH, 1.2 + radius, WATER, fade * .45F);
        mesh.ring(floor, EAST, SOUTH, .15 + radius, 0, 56, .27 * fade + .045, FOAM, fade);
        for (int i = 0; i < 10; i++) {
            double angle = i * TURN / 10 + elapsed * .15;
            Vec3 at = ArcaneMesh.radial(floor, EAST, SOUTH, (2.4 + i % 3) * fade, angle).add(0, 1 + 3 * fade, 0);
            mesh.cross(at, floor, .14 * fade, WATER, fade * .87F);
        }
    }
}
