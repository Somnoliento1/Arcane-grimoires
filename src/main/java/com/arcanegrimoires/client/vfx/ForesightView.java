package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.Foresight;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

record ForesightView(int end, int charges) {
    static final int SPARK_TICKS = 9;
    private static final double TURN = 2 * Math.PI;
    private static final Vec3 X = new Vec3(1, 0, 0), Y = new Vec3(0, 1, 0);
    private static final int GOLD = 0xFFDA8C, SILVER = 0xE2F2FF, BRONZE = 0xAE702B, STEEL = 0x7E9DBB;

    void render(ArcaneMesh mesh, Entity player, Vec3 eye, Vec3 right, Vec3 up, int tick, float partial) {
        double life = end - tick - partial;
        if (life <= 0 || !player.isAlive() || player.distanceToSqr(eye) > 48 * 48) { return; }
        double age = Foresight.DURATION - life;
        Vec3 feet = player.getPosition(partial);
        Vec3 normal = right.cross(up);
        for (int group = 0; group < charges; group++) {
            Vec3 center = Foresight.groupPosition(feet, player.getViewYRot(partial), player.getBbHeight(), group)
                    .add(0, Math.sin(age * .08 + group * 1.3) * .12, 0);
            double tilt = Math.sin(group + age * .052) * .42;
            Vec3 horizontal = right.scale(Math.cos(tilt)).add(normal.scale(Math.sin(tilt)));
            float bloom = ProceduralPlayerPose.outCubic((float) ((age + 1 - group * 1.4) / 8));
            float alpha = bloom * (float) Mth.clamp(life / 8, 0, 1) * (float) Mth.clamp((center.distanceTo(eye) - .35) / .9, 0, 1);
            if (alpha > .01F) { cluster(mesh, center, horizontal, up, age, group, bloom, alpha); }
        }
    }

    private static void cluster(ArcaneMesh mesh, Vec3 center, Vec3 x, Vec3 y, double age, int group, double scale, float alpha) {
        Vec3 main = center.add(x.scale(-.25 * scale)).add(y.scale(.04 * scale));
        Vec3 silver = center.add(x.scale(.30 * scale)).add(y.scale(.11 * scale));
        Vec3 small = center.add(x.scale(.01 * scale)).subtract(y.scale(.40 * scale));
        double turn = age * .101 + group * .35;
        gear(mesh, main, x, y, .345 * scale, turn, 14, GOLD, BRONZE, alpha);
        gear(mesh, silver, x, y, .292 * scale, -turn * 1.18 + .19, 12, SILVER, STEEL, alpha * .90F);
        gear(mesh, small, x, y, .205 * scale, -turn * 1.69 - .21, 8, GOLD, BRONZE, alpha * .86F);
    }

    static void spark(ArcaneMesh mesh, Vec3 center, Vec3 x, Vec3 y, float age) {
        float t = Mth.clamp(age / SPARK_TICKS, 0, 1);
        float alpha = (1 - t) * (1 - t);
        mesh.glowDisc(center, x, y, .62 + .58 * t, GOLD, .94F * alpha);
        mesh.glowDisc(center, x, y, .21 + .22 * t, 0xFFF9D4, alpha);
        Vec3 normal = x.cross(y);
        mesh.ring(center, x, y, .25 + .74 * t, t, 28, .028, GOLD, alpha);
        for (int i = 0; i < 9; i++) {
            double angle = i * TURN / 9 + .17;
            Vec3 tail = ArcaneMesh.radial(center, x, y, .14 + .58 * t, angle);
            Vec3 tip = ArcaneMesh.radial(center, x, y, .36 + .78 * t, angle);
            mesh.line(tail, tip, normal, .029, i % 2 == 0 ? GOLD : SILVER, alpha);
        }
    }

    static void notice(GuiGraphics graphics, float age, double intensity) {
        if (age < 0 || age >= Foresight.NOTICE_TICKS || intensity <= .01) { return; }
        float progress = age / Foresight.NOTICE_TICKS;
        float envelope = Math.min(1, (age + 1) / 3) * (1 - ProceduralPlayerPose.inOutSine((progress - .48F) / .52F));
        float alpha = envelope * (float) intensity;
        double scale = Math.min(graphics.guiWidth(), graphics.guiHeight()) * (.104 + .022 * progress);
        Vec3 center = new Vec3(graphics.guiWidth() * .54, graphics.guiHeight() * .45, 180);
        Vec3 cyan = center.add(.56 * scale, -.44 * scale, 0);
        Vec3 silver = center.add(-.60 * scale, .48 * scale, 0);
        graphics.flush();
        var mesh = new ArcaneMesh(graphics.pose(), graphics.bufferSource().getBuffer(RenderType.gui())).twoSided();
        gear(mesh, cyan, X, Y, scale, age * .46 + .20, 8, 0xB2FBFF, 0x37A8CE, alpha * .75F);
        gear(mesh, silver, X, Y, scale * .86, -age * .53 + .41, 7, 0xE6F6FF, 0x7199C9, alpha * .64F);
        graphics.flush();
    }

    private static void gear(ArcaneMesh mesh, Vec3 center, Vec3 x, Vec3 y, double size, double turn, int teeth,
                             int light, int shade, float alpha) {
        Vec3 normal = x.cross(y);
        for (int i = 0; i < teeth * 4; i++) {
            int next = i + 1;
            double a = turn + i * TURN / (teeth * 4);
            double b = turn + next * TURN / (teeth * 4);
            Vec3 outerA = ArcaneMesh.radial(center, x, y, size * (i % 4 == 1 || i % 4 == 2 ? 1 : .80), a);
            Vec3 outerB = ArcaneMesh.radial(center, x, y, size * (next % 4 == 1 || next % 4 == 2 ? 1 : .80), b);
            Vec3 innerA = ArcaneMesh.radial(center, x, y, size * .57, a);
            Vec3 innerB = ArcaneMesh.radial(center, x, y, size * .57, b);
            mesh.quad(innerA, outerA, outerB, innerB, shade, alpha * .35F);
            mesh.line(outerA, outerB, normal, size * .060, light, alpha * .86F);
        }
        mesh.ring(center, x, y, size * .57, turn, 24, size * .035, light, alpha * .72F);
        mesh.ring(center, x, y, size * .25, turn, 20, size * .055, light, alpha * .82F);
        int spokes = teeth % 2 == 0 ? 4 : 3;
        for (int spoke = 0; spoke < spokes; spoke++) {
            double angle = turn + spoke * TURN / spokes;
            mesh.line(ArcaneMesh.radial(center, x, y, size * .27, angle),
                    ArcaneMesh.radial(center, x, y, size * .55, angle), normal, size * .085, light, alpha * .59F);
        }
    }
}
