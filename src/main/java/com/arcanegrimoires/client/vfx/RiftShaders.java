package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.RealityRift;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import foundry.veil.api.client.render.VeilRenderBridge;
import foundry.veil.api.client.render.VeilRenderSystem;
import foundry.veil.api.client.render.post.PostPipeline;
import foundry.veil.api.client.render.shader.program.ShaderProgram;
import foundry.veil.api.compat.IrisCompat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Realidad Partida drawn with Veil: the space inside the strip, the light that blooms and the picture that bends. */
final class RiftShaders {
    private static final ResourceLocation SPACE_SHADER = ArcaneGrimoires.id("reality_rift/space");
    private static final ResourceLocation GLOW_SHADER = ArcaneGrimoires.id("reality_rift/glow");
    private static final ResourceLocation ORB_SHADER = ArcaneGrimoires.id("reality_rift/orb");
    private static final ResourceLocation SCREEN = ArcaneGrimoires.id("reality_rift");

    static final RenderType SPACE = RenderType.create("reality_rift_space", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 65536, false, false, RenderType.CompositeState.builder()
                    .setShaderState(VeilRenderBridge.shaderState(SPACE_SHADER))
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));
    /** Drawn a second time into Veil's bloom buffer, which blurs it and lays it over the scene. */
    static final RenderType GLOW = RenderType.create("reality_rift_glow", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 65536, false, false, RenderType.CompositeState.builder()
                    .setShaderState(VeilRenderBridge.shaderState(GLOW_SHADER))
                    .setTransparencyState(RenderStateShard.ADDITIVE_TRANSPARENCY)
                    .setOutputState(VeilRenderSystem.BLOOM_SHARD)
                    .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    static final RenderType ORB = RenderType.create("reality_rift_orb", DefaultVertexFormat.POSITION_TEX_COLOR,
            VertexFormat.Mode.QUADS, 1536, false, false, RenderType.CompositeState.builder()
                    .setShaderState(VeilRenderBridge.shaderState(ORB_SHADER))
                    .setTransparencyState(RenderStateShard.ADDITIVE_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));

    /** What the screen pass needs to know about one rift, with positions relative to the camera. */
    record Picture(Vec3 origin, Vec3 forward, float age, double opening, float beat, float force, float light,
                   float charge, float power, Vec3 hand, float handLight) {}

    private static boolean bending;
    private static int bentFrame;

    private RiftShaders() {}

    /** A shader pack from Iris replaces the whole pipeline, so the effect then falls back to plain geometry. */
    static boolean ready() {
        if (IrisCompat.INSTANCE != null && IrisCompat.INSTANCE.areShadersLoaded()) { return false; }
        return shader(SPACE_SHADER) != null && shader(GLOW_SHADER) != null && shader(ORB_SHADER) != null;
    }

    private static ShaderProgram shader(ResourceLocation id) {
        ShaderProgram program = VeilRenderSystem.renderer().getShaderManager().getShader(id);
        return program != null && program.isValid() ? program : null;
    }

    static void prepare(float age, Vec3 forward) {
        ShaderProgram space = shader(SPACE_SHADER), orb = shader(ORB_SHADER);
        if (space == null || orb == null) { return; }
        space.getUniformSafe("RiftTime").setFloat(age);
        space.getUniformSafe("RiftForward").setVector((float) forward.x, (float) forward.y, (float) forward.z);
        orb.getUniformSafe("RiftTime").setFloat(age);
    }

    static void orb(PoseStack stack, VertexConsumer vertices, Vec3 center, Vec3 side, Vec3 up, double radius, int color, float alpha) {
        int light = (int) (255 * Mth.clamp(alpha, 0, 1)) << 24 | color;
        for (int i = 0; i < 4; i++) {
            int u = i == 1 || i == 2 ? 1 : -1, v = i >= 2 ? 1 : -1;
            Vec3 corner = center.add(side.scale(u * radius)).add(up.scale(v * radius));
            vertices.addVertex(stack.last().pose(), (float) corner.x, (float) corner.y, (float) corner.z).setUv(u, v).setColor(light);
        }
    }

    /** Only one rift bends the picture in a frame: the first one that asks. */
    static void bend(Picture picture, int frame) {
        if (picture.power <= .01F || bending && bentFrame == frame) { return; }
        var manager = VeilRenderSystem.renderer().getPostProcessingManager();
        PostPipeline screen = manager.getPipeline(SCREEN);
        if (screen == null) { return; }
        if (!manager.isActive(SCREEN)) { manager.add(SCREEN); }
        bending = true;
        bentFrame = frame;
        vector(screen, "RiftOrigin", picture.origin);
        vector(screen, "RiftForward", picture.forward);
        screen.getUniformSafe("RiftShape").setVector((float) RealityRift.HALF_WIDTH, (float) RealityRift.NEAR,
                (float) RealityRift.LENGTH, (float) RealityRift.WIDEST);
        screen.getUniformSafe("RiftOpening").setFloat((float) picture.opening);
        screen.getUniformSafe("RiftBeat").setFloat(picture.beat);
        screen.getUniformSafe("RiftForce").setFloat(picture.force);
        screen.getUniformSafe("RiftLight").setFloat(picture.light);
        screen.getUniformSafe("RiftCharge").setFloat(picture.charge);
        screen.getUniformSafe("RiftPower").setFloat(picture.power);
        screen.getUniformSafe("RiftTime").setFloat(picture.age);
        screen.getUniformSafe("RiftHand").setVector((float) picture.hand.x, (float) picture.hand.y, (float) picture.hand.z, picture.handLight);
    }

    private static void vector(PostPipeline screen, String name, Vec3 value) {
        screen.getUniformSafe(name).setVector((float) value.x, (float) value.y, (float) value.z);
    }

    /** Takes the screen pass away as soon as a frame goes by without a rift. */
    static void settle(int frame) {
        if (bending && bentFrame < frame - 1) { release(); }
    }

    static void release() {
        if (!bending) { return; }
        bending = false;
        VeilRenderSystem.renderer().getPostProcessingManager().remove(SCREEN);
    }
}
