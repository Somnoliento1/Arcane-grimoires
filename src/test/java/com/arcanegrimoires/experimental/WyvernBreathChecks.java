package com.arcanegrimoires.experimental;

import com.arcanegrimoires.client.vfx.ArcaneMesh;
import com.arcanegrimoires.client.vfx.WyvernBreath;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

final class WyvernBreathChecks implements VertexConsumer {
    private int vertices;
    private double span;
    private int glowColor;
    private double nearX, farX;

    static void verify() {
        var colors = new java.util.HashSet<Integer>();
        for (WyvernVariant variant : WyvernVariant.values()) {
            if (!colors.add(checkTurn(variant))) throw new AssertionError("Shared breath palette: " + variant);
            checkAttachment(variant);
            checkStream(variant);
        }
        System.out.println("Verificados los cuatro alientos y el anclaje de las fauces en movimiento.");
    }

    // Turn the jaws while keeping a fixed target. Only the near part of the jet should turn.
    private static int checkTurn(WyvernVariant variant) {
        var left = new WyvernBreathChecks();
        var right = new WyvernBreathChecks();
        for (var sink : new WyvernBreathChecks[]{left, right}) {
            var forward = new Vec3(sink == left ? -.6 : .6, 0, -.8);
            var source = new WyvernBreath.Mouth(Vec3.ZERO, forward);
            WyvernBreath.render(new ArcaneMesh(new PoseStack(), sink), source,
                    new Vec3(0, 0, -16), new Vec3(0, 0, 1), 43.5F, variant.scale, false, variant);
        }
        if (right.nearX - left.nearX < 1 || Math.abs(left.farX - right.farX) > .001)
            throw new AssertionError("Jet failed to follow jaws or drifted off target: " + variant);
        return left.glowColor;
    }

    private static void checkAttachment(WyvernVariant variant) {
        for (int i = 0; i <= 90; i++) {
            float yaw = .07F * i, pitch = (float) Math.sin(i * .11) * 1.35F;
            var head = new Matrix4f().translation(i * .65F, i * .35F, -i * .22F)
                    .rotateY(yaw).rotateX(pitch).scale(variant.scale);
            var jaw = new Matrix4f(head).translate(0, 34F / 16, -34F / 16)
                    .rotateX(-.74F).translate(0, -34F / 16, 34F / 16);
            var sample = WyvernBreath.Mouth.sample(head, jaw);
            var ref = WyvernBreath.Mouth.sample(new Matrix4f(),
                    new Matrix4f().translate(0, 34F / 16, -34F / 16).rotateX(-.74F).translate(0, -34F / 16, 34F / 16));
            var expected = head.transformPosition(ref.position().toVector3f());
            var direction = head.transformDirection(ref.forward().toVector3f()).normalize();
            if (expected.distance(sample.position().toVector3f()) > .00002F
                    || direction.distance(sample.forward().toVector3f()) > .00002F)
                throw new AssertionError("Jet detached from jaws in " + variant);
        }
    }

    private static void checkStream(WyvernVariant variant) {
        var sink = new WyvernBreathChecks();
        var mesh = new ArcaneMesh(new PoseStack(), sink);
        var view = new Vec3(0, 0, 1);
        for (boolean onboard : new boolean[]{false, true}) {
            for (var end : new Vec3[]{new Vec3(16, 0, 0), new Vec3(0, -16, 0), new Vec3(0, 0, 2)}) {
                for (float tick : new float[]{16, 25, 32, 43.5F, 56, 57}) {
                    sink.vertices = 0;
                    sink.span = 0;
                    var source = new WyvernBreath.Mouth(Vec3.ZERO, end.normalize());
                    WyvernBreath.render(mesh, source, end, view, tick, variant.scale, onboard, variant);
                    if (sink.vertices % 4 != 0 || sink.vertices > 12000) throw new AssertionError("Jet mesh budget");
                    if ((tick == 16 || tick == 57) && sink.vertices != 0) throw new AssertionError("Lingering jet");
                    if (tick == 25 && sink.span > 2) throw new AssertionError("Early release");
                    if (tick >= 32 && tick <= 56 && (sink.vertices < 500 || sink.span < end.length() - .1
                            || sink.span > end.length() + 1)) throw new AssertionError("Jet extent " + sink.span);
                }
            }
        }
    }

    @Override public VertexConsumer addVertex(float x, float y, float z) {
        if (!Float.isFinite(x + y + z)) throw new AssertionError("Invalid jet vertex");
        span = Math.max(span, Math.sqrt(x*x + y*y + z*z));
        if (z < -.2 && z > -3) nearX += x;
        if (z < -10) farX += x;
        vertices++;
        return this;
    }

    @Override public VertexConsumer setColor(int r, int g, int b, int a) {
        if (vertices == 1) glowColor = (r << 16) | (g << 8) | b;
        return this;
    }
    @Override public VertexConsumer setUv(float u, float v) { return this; }
    @Override public VertexConsumer setUv1(int u, int v) { return this; }
    @Override public VertexConsumer setUv2(int u, int v) { return this; }
    @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
}
