package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import foundry.veil.api.client.render.VeilRenderSystem;
import foundry.veil.api.client.render.post.PostPipeline;
import foundry.veil.api.client.render.shader.program.ShaderProgram;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Fin del Espacio drawn with Veil: one screen pass bends the light around the hole and paints its disk. */
final class BangShaders {
    private static final ResourceLocation SCREEN = ArcaneGrimoires.id("big_bang"), SHADER = ArcaneGrimoires.id("big_bang/screen");

    /** What the pass needs to know about one hole. The center is relative to the camera. */
    record Picture(Vec3 center, Vec3 axis, Vec3 east, double size, float fire, float age, float fall, float quiet,
                   float bang, float power) {}

    private static boolean active;
    private static int lastFrame;
    private static int frame;
    private static final Matrix4f SCENE = new Matrix4f(), INVERSE = new Matrix4f();
    /** Where the lines of sight start, seen from the camera: the sway of the walk moves it. */
    private static Vec3 sight = Vec3.ZERO;

    private BangShaders() {}

    /** A shader pack from Iris replaces the whole pipeline, so the hole then falls back to plain geometry. */
    static boolean ready() {
        if (NovaFlipbook.shaderPack()) { return false; }
        ShaderProgram program = VeilRenderSystem.renderer().getShaderManager().getShader(SHADER);
        return program != null && program.isValid() && VeilRenderSystem.renderer().getPostProcessingManager().getPipeline(SCREEN) != null;
    }

    /** Only one hole bends the picture in a frame: the first one that asks. */
    static boolean show(Picture picture) {
        if (active && lastFrame == frame) { return false; }
        var manager = VeilRenderSystem.renderer().getPostProcessingManager();
        PostPipeline screen = manager.getPipeline(SCREEN);
        if (screen == null) { return false; }
        if (!manager.isActive(SCREEN)) { manager.add(SCREEN); }
        active = true;
        lastFrame = frame;
        screen.getUniformSafe("SceneMatrix").setMatrix(SCENE);
        screen.getUniformSafe("SceneInverse").setMatrix(INVERSE);
        vector(screen, "HoleCenter", picture.center.subtract(sight));
        vector(screen, "HoleAxis", picture.axis);
        vector(screen, "HoleEast", picture.east);
        screen.getUniformSafe("HoleSize").setFloat((float) picture.size);
        screen.getUniformSafe("HoleFire").setFloat(picture.fire);
        screen.getUniformSafe("HoleTime").setFloat(picture.age);
        screen.getUniformSafe("HoleFall").setFloat(picture.fall);
        screen.getUniformSafe("HoleQuiet").setFloat(picture.quiet);
        screen.getUniformSafe("BangAge").setFloat(picture.bang);
        screen.getUniformSafe("EffectPower").setFloat(picture.power);
        return true;
    }

    private static void vector(PostPipeline screen, String name, Vec3 value) {
        screen.getUniformSafe(name).setVector((float) value.x, (float) value.y, (float) value.z);
    }

    /** Starts a frame, and takes the screen pass away as soon as one goes by without a hole. */
    static void settle(WorldRenderContext context) {
        frame++;
        SCENE.set(context.projectionMatrix()).mul(context.positionMatrix());
        // The one point that every line of sight goes through is the one the projection cannot place.
        var start = SCENE.invert(INVERSE).transform(new Vector4f(0, 0, 1, 0));
        start.div(start.w);
        sight = new Vec3(start.x, start.y, start.z);
        SCENE.translate(start.x, start.y, start.z);
        SCENE.invert(INVERSE);
        if (active && lastFrame < frame - 1) { release(); }
    }

    static void release() {
        if (!active) { return; }
        active = false;
        VeilRenderSystem.renderer().getPostProcessingManager().remove(SCREEN);
    }
}
