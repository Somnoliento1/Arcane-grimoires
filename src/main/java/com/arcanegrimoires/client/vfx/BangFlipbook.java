package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.BlackHole;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Plays the Big Bang simulated in Blender (scripts/bigbang_sim.py and bigbang_atlas.py).
 * The sheet is premultiplied: colour adds light and alpha hides what is behind, both in one draw.
 */
public final class BangFlipbook {
    private static final ResourceLocation SHEET = ArcaneGrimoires.id("textures/effect/big_bang.png");
    private static final RenderStateShard.TransparencyStateShard PREMULTIPLIED = new RenderStateShard.TransparencyStateShard("arcane_premultiplied",
            () -> {
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                        GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
            },
            () -> {
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
            });
    private static final RenderType GAS = gas("arcane_big_bang", () -> BangFlipbook.shader);
    /** Iris only draws shaders it knows while a pack is on, so there the gas goes through the one of the game. */
    private static final RenderType PACK_GAS = gas("arcane_big_bang_pack", GameRenderer::getPositionTexColorShader);

    private static RenderType gas(String name, Supplier<ShaderInstance> program) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS, 2048, false, false, RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(program))
                        .setTextureState(new RenderStateShard.TextureStateShard(SHEET, true, false))
                        .setTransparencyState(PREMULTIPLIED)
                        .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false));
    }

    private static final int COLUMNS = 8, ROWS = 5, FRAMES = COLUMNS * ROWS, CELL = 512;
    private static final double SIZE = 94;
    private static final int LIFE = 66;
    private static final List<Blast> BLASTS = new ArrayList<>();

    private record Blast(Vec3 center, double start, double turn, double turnFront) {}


    private static MultiBufferSource.BufferSource buffers;
    private static ShaderInstance shader;
    private static RenderType type;

    private BangFlipbook() {}

    public static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context ->
                context.register(ArcaneGrimoires.id("flipbook"), DefaultVertexFormat.POSITION_TEX_COLOR, loaded -> shader = loaded));
    }

    /** Decodes the sheet in the background while the hole feeds, so the blast does not stall the game. */
    static void preload() { Minecraft.getInstance().getTextureManager().preload(SHEET, Util.backgroundExecutor()); }

    /** The cloud outlives the spell for a while, so it is kept apart from the hole. Every cast shows it from another angle. */
    static void start(Vec3 center, double tick, double turn, double turnFront) { BLASTS.add(new Blast(center, tick, turn, turnFront)); }

    static void clear() { BLASTS.clear(); }

    static void render(WorldRenderContext context, int tick) {
        float now = tick + context.tickCounter().getGameTimeDeltaPartialTick(true);
        BLASTS.removeIf(blast -> now - blast.start >= LIFE);
        Vec3 eye = context.camera().getPosition();
        for (Blast blast : BLASTS) {
            float elapsed = (float) (now - blast.start);
            if (elapsed < 0 || blast.center.distanceToSqr(eye) > BlackHole.VISUAL_RANGE * BlackHole.VISUAL_RANGE) { continue; }
            if (buffers == null) { buffers = MultiBufferSource.immediate(new ByteBufferBuilder(2048)); }
            // By now the game has already put its own camera matrix away.
            var view = RenderSystem.getModelViewStack();
            view.pushMatrix().identity().mul(context.positionMatrix());
            RenderSystem.applyModelViewMatrix();
            var stack = new PoseStack();
            stack.translate(-eye.x, -eye.y, -eye.z);
            type = NovaFlipbook.shaderPack() || shader == null ? PACK_GAS : GAS;
            draw(stack, blast, eye, elapsed);
            buffers.endBatch(type);
            view.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static void draw(PoseStack stack, Blast blast, Vec3 eye, float elapsed) {
        Vec3 toward = eye.subtract(blast.center);
        double distance = Math.max(1, toward.length());
        toward = toward.lengthSqr() < 1 ? new Vec3(0, 0, 1) : toward.scale(1 / distance);
        double progress = Math.pow(elapsed / LIFE, .55);
        float gone = 1 - ProceduralPlayerPose.inOutSine((elapsed - LIFE * .55F) / (LIFE * .45F));
        // Both sheets of gas stand on the near side, so the hills behind the blast do not cut through it.
        layer(stack, blast.center, toward, distance, Math.min(distance * .35, 13), SIZE, progress, blast.turn, false, gone);
        layer(stack, blast.center, toward, distance, Math.min(distance * .55, 20), SIZE * .74, Math.min(1, progress * 1.1), blast.turnFront, true,
                .5F * gone * Mth.clamp((float) (distance - 8) / 14, 0, 1));
    }

    /** Coming closer must not make the picture grow. */
    private static void layer(PoseStack stack, Vec3 center, Vec3 toward, double distance, double nearer, double size, double progress,
                              double turn, boolean mirrored, float alpha) {
        sprite(stack, center.add(toward.scale(nearer)), toward, size * (distance - nearer) / distance, progress, turn, mirrored, alpha);
    }

    private static void sprite(PoseStack stack, Vec3 center, Vec3 toward, double size, double progress, double turn, boolean mirrored, float alpha) {
        if (alpha < .01F || progress > 1) { return; }
        Vec3 side = LeviathanBiteView.side(toward), up = toward.cross(side).normalize();
        Vec3 right = side.scale(Math.cos(turn)).add(up.scale(Math.sin(turn))).scale(size * .5);
        Vec3 high = up.scale(Math.cos(turn)).subtract(side.scale(Math.sin(turn))).scale(size * .5);
        if (mirrored) { right = right.scale(-1); }
        double at = Mth.clamp(progress, 0, 1) * (FRAMES - 1);
        int frame = Math.min(FRAMES - 2, (int) at);
        float next = (float) (at - frame);
        var buffer = buffers.getBuffer(type);
        quad(stack, buffer, center, right, high, frame, alpha * (1 - next));
        quad(stack, buffer, center, right, high, frame + 1, alpha * next);
    }

    private static void quad(PoseStack stack, VertexConsumer buffer, Vec3 center, Vec3 right, Vec3 up, int frame, float alpha) {
        if (alpha < .004F) { return; }
        float u0 = (frame % COLUMNS * CELL + .5F) / (COLUMNS * CELL), v0 = (frame / COLUMNS * CELL + .5F) / (ROWS * CELL);
        float u1 = u0 + (CELL - 1F) / (COLUMNS * CELL), v1 = v0 + (CELL - 1F) / (ROWS * CELL);
        vertex(stack, buffer, center.subtract(up).subtract(right), u0, v1, alpha);
        vertex(stack, buffer, center.subtract(up).add(right), u1, v1, alpha);
        vertex(stack, buffer, center.add(up).add(right), u1, v0, alpha);
        vertex(stack, buffer, center.add(up).subtract(right), u0, v0, alpha);
    }

    private static void vertex(PoseStack stack, VertexConsumer buffer, Vec3 at, float u, float v, float alpha) {
        // The colour carries its alpha already, so all four channels fade together.
        // Packs brighten and bloom the picture afterwards, so there the gas gives off less light.
        float light = type == PACK_GAS ? alpha * .46F : alpha;
        buffer.addVertex(stack.last().pose(), (float) at.x, (float) at.y, (float) at.z).setUv(u, v).setColor(light, light, light, alpha);
    }
}
