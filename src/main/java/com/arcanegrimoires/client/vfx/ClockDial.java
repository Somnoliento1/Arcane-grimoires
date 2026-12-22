package com.arcanegrimoires.client.vfx;

import net.minecraft.world.phys.Vec3;

final class ClockDial {
    private static final String[] HOURS = {"XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI"};

    private ClockDial() {}

    static void numeral(ArcaneMesh glow, int hour, Vec3 center, Vec3 x, Vec3 y, Vec3 normal,
                        double radius, int light, int shade, float alpha) {
        String number = HOURS[hour];
        double halfWidth = radius * .027;
        double halfHeight = radius * .071;
        double stroke = Math.max(.009, radius * .0165);
        for (int index = 0; index < number.length(); index++) {
            Vec3 at = center.add(x.scale((index - (number.length() - 1) * .5) * radius * .067));
            Vec3 top = at.add(y.scale(halfHeight)), bottom = at.subtract(y.scale(halfHeight));
            Vec3 edge = x.scale(halfWidth);
            switch (number.charAt(index)) {
                case 'I' -> {
                    glow.line(top, bottom, normal, stroke, light, alpha);
                    glow.line(top.subtract(edge), top.add(edge), normal, stroke * .76, shade, alpha);
                    glow.line(bottom.subtract(edge), bottom.add(edge), normal, stroke * .76, shade, alpha);
                }
                case 'V' -> {
                    glow.line(top.subtract(edge), bottom, normal, stroke, light, alpha);
                    glow.line(top.add(edge), bottom, normal, stroke, shade, alpha);
                }
                case 'X' -> {
                    glow.line(top.subtract(edge), bottom.add(edge), normal, stroke, light, alpha);
                    glow.line(top.add(edge), bottom.subtract(edge), normal, stroke, shade, alpha);
                }
            }
        }
    }

    static void hand(ArcaneMesh glow, Vec3 dial, Vec3 x, Vec3 y, Vec3 normal, double length, double angle,
                     double stroke, int light, int shade, float alpha) {
        Vec3 axis = x.scale(Math.sin(angle)).add(y.scale(Math.cos(angle)));
        Vec3 tail = dial.subtract(axis.scale(length * .18)), tip = dial.add(axis.scale(length));
        glow.line(tail, tip, normal, stroke * 2.5, shade, alpha * .55F);
        glow.line(tail, tip, normal, stroke, light, alpha);
    }

    static void gear(ArcaneMesh mesh, Vec3 center, Vec3 x, Vec3 y, Vec3 normal, double radius, double rotation,
                     int color, float alpha) {
        Vec3 previous = ArcaneMesh.radial(center, x, y, radius * .81, rotation);
        for (int point = 1; point <= 32; point++) {
            double outside = point % 4 == 1 || point % 4 == 2 ? radius : radius * .81;
            Vec3 next = ArcaneMesh.radial(center, x, y, outside, rotation + point * Math.PI * 2 / 32);
            mesh.line(previous, next, normal, .01, color, alpha);
            previous = next;
        }
        mesh.ring(center, x, y, radius * .36, rotation, 16, .009, color, alpha);
        for (int spoke = 0; spoke < 4; spoke++) {
            double angle = rotation + spoke * Math.PI / 2;
            mesh.line(ArcaneMesh.radial(center, x, y, radius * .32, angle),
                    ArcaneMesh.radial(center, x, y, radius * .80, angle), normal, .008, color, alpha);
        }
    }
}
