package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import foundry.veil.api.compat.IrisCompat;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/**
 * Plays the explosion simulated in Blender (scripts/supernova_sim.py and supernova_atlas.py).
 * Smoke and fire live in two sheets with the same layout: the smoke is tinted with the light of the day
 * and the fire is added on top of it, so the blast also reads at night.
 */
final class NovaFlipbook {
    private static final ResourceLocation SMOKE_SHEET = ArcaneGrimoires.id("textures/effect/supernova_smoke.png");
    private static final ResourceLocation FIRE_SHEET = ArcaneGrimoires.id("textures/effect/supernova_fire.png");
    static final RenderType SMOKE = sheet("supernova_smoke", SMOKE_SHEET, RenderStateShard.TRANSLUCENT_TRANSPARENCY);
    static final RenderType FIRE = sheet("supernova_fire", FIRE_SHEET, RenderStateShard.LIGHTNING_TRANSPARENCY);

    /** Sheet layout in pixels. The mushroom cloud fills the upper square and the loose bursts the rows below it. */
    private static final float WIDTH = 3072, HEIGHT = 3648;
    private static final int CLOUD_CELL = 384, CLOUD_COLUMNS = 8, CLOUD_FRAMES = 64;
    private static final int BURST_CELL = 192, BURST_COLUMNS = 16, BURST_FRAMES = 36, BURST_TOP = 3072;

    private record Sprite(Vec3 center, Vec3 right, Vec3 up, boolean cloud, double frame, float alpha, double distance) {}

    private static MultiBufferSource.BufferSource buffers;
    private final List<Sprite> sprites = new ArrayList<>();
    private final Vec3 eye;

    NovaFlipbook(Vec3 eye) { this.eye = eye; }

    private static RenderType sheet(String name, ResourceLocation texture, RenderStateShard.TransparencyStateShard blend) {
        return RenderType.create("arcane_" + name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 16384,
                false, false, RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, true, false))
                        .setTransparencyState(blend)
                        .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false));
    }

    /** Shader packs brighten and bloom whatever the mod draws, so the blast needs less light of its own. */
    static boolean shaderPack() { return IrisCompat.INSTANCE != null && IrisCompat.INSTANCE.areShadersLoaded(); }

    /** Decodes both sheets in the background while the spell charges, so the blast does not stall the game. */
    static void preload() {
        var textures = Minecraft.getInstance().getTextureManager();
        textures.preload(SMOKE_SHEET, Util.backgroundExecutor());
        textures.preload(FIRE_SHEET, Util.backgroundExecutor());
    }

    static void render(WorldRenderContext context, Collection<SupernovaView> novas, int tick) {
        Vec3 eye = context.camera().getPosition();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(true);
        var book = new NovaFlipbook(eye);
        novas.forEach(nova -> nova.film(book, eye, tick, partial));
        if (book.sprites.isEmpty()) { return; }
        if (buffers == null) { buffers = MultiBufferSource.immediate(new ByteBufferBuilder(16384)); }
        // By now the game has already put its own camera matrix away.
        var view = RenderSystem.getModelViewStack();
        view.pushMatrix().identity().mul(context.positionMatrix());
        RenderSystem.applyModelViewMatrix();
        var stack = new PoseStack();
        stack.translate(-eye.x, -eye.y, -eye.z);
        book.draw(stack, context.world(), partial);
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    /** The mushroom cloud. {@code size} is its side in blocks and {@code progress} goes from 0 to 1. */
    void cloud(Vec3 foot, double size, double progress, double alpha) {
        Vec3 flat = eye.subtract(foot).multiply(1, 0, 1);
        double away = flat.length();
        flat = away < .01 ? SOUTH : flat.scale(1 / away);
        Vec3 right = UP.cross(flat);
        // It leans a little towards a viewer who looks from above, without lying down.
        Vec3 view = eye.subtract(foot.add(0, size * .4, 0)).normalize();
        Vec3 up = UP.lerp(view.cross(right).normalize(), .45).normalize();
        double open = smooth((away - size * .08) / (size * .22));
        add(foot.add(up.scale(size * .5)), right.scale(size * .5), up.scale(size * .5), true,
                Mth.clamp(progress, 0, 1) * (CLOUD_FRAMES - 1), alpha * open, away);
    }

    /** A loose ball of fire that turns to smoke. */
    void burst(Vec3 center, double size, double progress, int seed, double alpha) {
        if (progress < 0 || progress >= 1) { return; }
        Vec3 view = eye.subtract(center);
        double distance = view.length();
        view = view.scale(1 / Math.max(.01, distance));
        Vec3 u = perpendicular(view), v = view.cross(u);
        if (v.y < 0) { u = u.scale(-1); v = v.scale(-1); }
        double tilt = signed(seed + 17) * .55, side = noise(seed + 23) < .5 ? -1 : 1;
        Vec3 right = u.scale(Math.cos(tilt)).add(v.scale(Math.sin(tilt))), up = v.scale(Math.cos(tilt)).subtract(u.scale(Math.sin(tilt)));
        add(center, right.scale(size * .5 * side), up.scale(size * .5), false, progress * (BURST_FRAMES - 1),
                alpha * smooth((distance - 2) / (2 + size * .5)), distance);
    }

    private void add(Vec3 center, Vec3 right, Vec3 up, boolean cloud, double frame, double alpha, double distance) {
        if (alpha > .01) { sprites.add(new Sprite(center, right, up, cloud, frame, (float) Math.min(1, alpha), distance)); }
    }

    private void draw(PoseStack stack, ClientLevel level, float partial) {
        sprites.sort(Comparator.comparingDouble(Sprite::distance).reversed());
        float day = level.dimensionType().hasSkyLight() ? Mth.clamp((level.getSkyDarken(partial) - .2F) / .8F, 0, 1) : .35F;
        float red = Mth.lerp(day, .13F, 1), green = Mth.lerp(day, .14F, 1), blue = Mth.lerp(day, .20F, 1);
        if (shaderPack()) {
            red *= .36F;
            green *= .36F;
            blue *= .38F;
        }
        // Smoke in front of the fiery stem has to hide it, so each mushroom cloud is a layer of its own.
        int from = 0;
        for (int i = 0; i <= sprites.size(); i++) {
            if (i < sprites.size() && !sprites.get(i).cloud) { continue; }
            layer(stack, sprites.subList(from, i), red, green, blue);
            if (i < sprites.size()) { layer(stack, sprites.subList(i, i + 1), red, green, blue); }
            from = i + 1;
        }
    }

    private static void layer(PoseStack stack, List<Sprite> sprites, float red, float green, float blue) {
        if (sprites.isEmpty()) { return; }
        var smoke = buffers.getBuffer(SMOKE);
        for (Sprite sprite : sprites) {
            int frame = (int) sprite.frame;
            float next = (float) (sprite.frame - frame);
            // Both frames are solid halfway through, so dense smoke never turns see-through while they cross.
            quad(stack, smoke, sprite, frame, red, green, blue, sprite.alpha * Math.min(1, 2 * (1 - next)));
            quad(stack, smoke, sprite, frame + 1, red, green, blue, sprite.alpha * Math.min(1, 2 * next));
        }
        buffers.endBatch(SMOKE);
        var fire = buffers.getBuffer(FIRE);
        for (Sprite sprite : sprites) {
            int frame = (int) sprite.frame;
            float next = (float) (sprite.frame - frame);
            quad(stack, fire, sprite, frame, 1, 1, 1, sprite.alpha * (1 - next));
            quad(stack, fire, sprite, frame + 1, 1, 1, 1, sprite.alpha * next);
        }
        buffers.endBatch(FIRE);
    }
    private static void quad(PoseStack stack, VertexConsumer buffer, Sprite sprite, int frame, float red, float green, float blue, float alpha) {
        if (alpha < .004F) { return; }
        int cell = sprite.cloud ? CLOUD_CELL : BURST_CELL, columns = sprite.cloud ? CLOUD_COLUMNS : BURST_COLUMNS;
        frame = Math.min(frame, (sprite.cloud ? CLOUD_FRAMES : BURST_FRAMES) - 1);
        float left = frame % columns * cell + .5F, top = (sprite.cloud ? 0 : BURST_TOP) + frame / columns * cell + .5F;
        float u0 = left / WIDTH, u1 = (left + cell - 1) / WIDTH, v0 = top / HEIGHT, v1 = (top + cell - 1) / HEIGHT;
        Vec3 low = sprite.center.subtract(sprite.up), high = sprite.center.add(sprite.up);
        vertex(stack, buffer, low.subtract(sprite.right), u0, v1, red, green, blue, alpha);
        vertex(stack, buffer, low.add(sprite.right), u1, v1, red, green, blue, alpha);
        vertex(stack, buffer, high.add(sprite.right), u1, v0, red, green, blue, alpha);
        vertex(stack, buffer, high.subtract(sprite.right), u0, v0, red, green, blue, alpha);
    }

    private static void vertex(PoseStack stack, VertexConsumer buffer, Vec3 at, float u, float v, float red, float green, float blue, float alpha) {
        buffer.addVertex(stack.last().pose(), (float) at.x, (float) at.y, (float) at.z).setUv(u, v).setColor(red, green, blue, alpha);
    }
}
