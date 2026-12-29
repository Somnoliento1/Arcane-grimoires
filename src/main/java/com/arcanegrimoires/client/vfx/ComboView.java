package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.ElementalCombos.Combo;
import com.arcanegrimoires.net.ComboCue;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/** Draws the elemental combos: lightning that jumps between enemies and a burst of steam. */
final class ComboView {
    private static final int SPARK_LIFE = 16, HOP = 2, STEAM_LIFE = 44, PUFFS = 38;
    private static final int WATER = 0x35B9E8, BOLT = 0xFF5A6E, HOT = 0xF4FDFF;

    private record Scene(ComboCue cue, int start, int seed) {
        int life() { return cue.combo() == Combo.STEAM ? STEAM_LIFE : SPARK_LIFE + HOP * cue.points().size(); }
    }
    private record Puff(Vec3 at, double size, double turn, float alpha, int tint) {}

    private static final List<Scene> SCENES = new ArrayList<>();
    private static ClientLevel world;
    private static int tick;
    private static MultiBufferSource.BufferSource buffer;

    private ComboView() {}

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ComboCue.ID, (cue, context) -> {
            select(context.client().level);
            if (world == null || cue.points().isEmpty()) { return; }
            SCENES.add(new Scene(cue, tick, world.random.nextInt(10000)));
            if (cue.combo() == Combo.STEAM) { spray(cue.points().getFirst()); }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            select(client.level);
            if (world == null || client.isPaused()) { return; }
            tick++;
            SCENES.removeIf(scene -> tick - scene.start >= scene.life());
        });
        WorldRenderEvents.AFTER_TRANSLUCENT.register(ComboView::render);
    }

    private static void select(ClientLevel level) {
        if (world != level) { SCENES.clear(); world = level; tick = 0; }
    }

    private static void spray(Vec3 heart) {
        var random = world.random;
        for (int i = 0; i < 26; i++) {
            double angle = random.nextDouble() * TAU, speed = .12 + random.nextDouble() * .22;
            world.addParticle(i % 3 == 0 ? ParticleTypes.SNOWFLAKE : ParticleTypes.CLOUD, heart.x, heart.y, heart.z,
                    Math.cos(angle) * speed, .05 + random.nextDouble() * .2, Math.sin(angle) * speed);
        }
    }

    private static final double TAU = Math.PI * 2;

    private static void render(WorldRenderContext context) {
        if (SCENES.isEmpty() || world == null || context.world() != world || context.matrixStack() == null) { return; }
        if (buffer == null) { buffer = MultiBufferSource.immediate(new ByteBufferBuilder(16384)); }
        Vec3 eye = context.camera().getPosition();
        float now = tick + context.tickCounter().getGameTimeDeltaPartialTick(true);
        PoseStack stack = context.matrixStack();
        stack.pushPose();
        stack.translate(-eye.x, -eye.y, -eye.z);
        var puffs = new ArrayList<Puff>();
        for (Scene scene : SCENES) {
            if (scene.cue.combo() == Combo.STEAM && scene.cue.points().getFirst().distanceToSqr(eye) < 80 * 80) { steam(scene, now - scene.start, eye, puffs); }
        }
        if (!puffs.isEmpty()) {
            puffs.sort(Comparator.comparingDouble((Puff puff) -> puff.at.distanceToSqr(eye)).reversed());
            var gas = new ArcaneMesh(stack, buffer.getBuffer(PIGMENT));
            double day = world.dimensionType().hasSkyLight() ? Math.clamp((world.getSkyDarken(1) - .2) / .8, 0, 1) : .4;
            for (Puff puff : puffs) {
                Vec3 view = eye.subtract(puff.at).normalize(), u = perpendicular(view), v = view.cross(u);
                if (v.y < 0) { u = u.scale(-1); v = v.scale(-1); }
                int light = VolumeMesh.blend(0x3A4250, puff.tint, .35 + .65 * day), shade = VolumeMesh.blend(light, 0x6F8794, .42);
                // The shaded underside and the lit lumps on top give each puff its volume.
                gas.glowDisc(puff.at.subtract(v.scale(puff.size * .22)), u, v, puff.size, shade, puff.alpha);
                for (int i = 0; i < 3; i++) {
                    double angle = puff.turn + i * TAU / 3;
                    Vec3 lump = puff.at.add(u.scale(Math.cos(angle) * puff.size * .38)).add(v.scale(puff.size * (.22 + .24 * Math.sin(angle))));
                    gas.glowDisc(lump, u, v, puff.size * .62, light, puff.alpha * .8F);
                }
            }
            buffer.endBatch(PIGMENT);
        }
        var glow = new ArcaneMesh(stack, buffer.getBuffer(RenderType.lightning())).twoSided();
        for (Scene scene : SCENES) {
            if (scene.cue.points().getFirst().distanceToSqr(eye) >= 80 * 80) { continue; }
            if (scene.cue.combo() == Combo.STEAM) { flash(glow, scene, now - scene.start); }
            else { sparks(glow, scene, now - scene.start, eye); }
        }
        buffer.endBatch(RenderType.lightning());
        stack.popPose();
    }

    /** Hot gas shoots out low and wide, slows down and then rises as it thins out. */
    private static void steam(Scene scene, float age, Vec3 eye, List<Puff> puffs) {
        Vec3 heart = scene.cue.points().getFirst();
        double open = 1 - Math.pow(1 - Math.min(1, age / 14), 3);
        for (int i = 0; i < PUFFS; i++) {
            int seed = scene.seed + i * 37;
            double angle = i * 2.39996 + scene.seed, reach = (.35 + .65 * noise(seed)) * 3.9;
            double lift = -.5 + 2.1 * noise(seed + 5) + Math.pow(age / STEAM_LIFE, 1.5) * (1.2 + 2 * noise(seed + 9));
            Vec3 at = heart.add(Math.cos(angle) * reach * open, lift * open, Math.sin(angle) * reach * open);
            double life = age / (STEAM_LIFE * (.62 + .38 * noise(seed + 13)));
            if (life >= 1) { continue; }
            // Fade the gas that would cover the whole screen.
            double near = Math.clamp((at.distanceTo(eye) - 1.2) / 2.5, 0, 1);
            float alpha = (float) (.72 * Math.min(1, age / 2) * Math.pow(1 - life, 1.3) * near);
            if (alpha < .01F) { continue; }
            puffs.add(new Puff(at, (.55 + 1.15 * noise(seed + 21)) * (.5 + .9 * open + .5 * life),
                    noise(seed + 25) * TAU + age * .02 * signed(seed + 29), alpha, VolumeMesh.blend(0xFFD9B8, 0xEAF7FF, Math.min(1, .25 + age / 9))));
        }
    }

    private static void flash(ArcaneMesh glow, Scene scene, float age) {
        double time = age / 10;
        if (time >= 1) { return; }
        Vec3 heart = scene.cue.points().getFirst();
        float fade = (float) (1 - time);
        VolumeMesh.burst(glow, heart.add(0, -.5, 0), time, 3.4, 0xFF9A4D, 0xCFF2FF, fade * .8F);
        glow.glowDisc(heart, EAST, SOUTH, 1 + 2.4 * time, 0xFFC38A, fade * .5F);
    }

    private static void sparks(ArcaneMesh glow, Scene scene, float age, Vec3 eye) {
        var points = scene.cue.points();
        int beat = (int) (age / 1.5F);
        for (int i = 0; i < points.size(); i++) {
            float since = age - i * HOP;
            if (since < 0) { break; }
            float fade = Math.max(0, 1 - since / SPARK_LIFE);
            Vec3 at = points.get(i);
            if (i > 0) {
                VolumeMesh.arc(glow, points.get(i - 1), at, scene.seed + beat * 7 + i * 101, .07, BOLT, HOT, fade);
                VolumeMesh.arc(glow, points.get(i - 1), at, scene.seed + beat * 13 + i * 57, .045, WATER, WATER, fade * .8F);
            }
            // Short discharges crawl over the body while the target is held.
            for (int j = 0; j < 5; j++) {
                int seed = scene.seed + beat * 31 + i * 211 + j * 17;
                Vec3 a = at.add(signed(seed) * .55, signed(seed + 3) * .85, signed(seed + 5) * .55);
                Vec3 b = at.add(signed(seed + 7) * .75, signed(seed + 11) * .95, signed(seed + 13) * .75);
                VolumeMesh.arc(glow, a, b, seed, .03, j % 2 == 0 ? BOLT : WATER, HOT, fade * .9F);
            }
            Vec3 view = eye.subtract(at).normalize(), u = perpendicular(view);
            glow.glowDisc(at, u, view.cross(u), 1.5, WATER, fade * fade * .45F);
            VolumeMesh.burst(glow, at.add(0, -.8, 0), Math.min(1, since / 9), 1.4, WATER, BOLT, Math.max(0, 1 - since / 9));
        }
    }
}
