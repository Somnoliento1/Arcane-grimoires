package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.AbyssWater.Frame;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.function.DoubleFunction;
import java.util.function.ToDoubleFunction;
import java.util.function.UnaryOperator;

import static com.arcanegrimoires.client.vfx.AbyssModel.LEVIATHAN;
import static com.arcanegrimoires.client.vfx.AbyssWater.*;

/** The beast of Mareas Abisales, put together like the dragon of the game: a head with a jaw and stiff segments that follow it, all from blender/abismo.py. */
final class Leviathan {
    /** Around what the skull and the jaw turn, and from the front of a segment to the next one, in lengths of the head. */
    private static final double HINGE_Y = -.05, HINGE_Z = .10, LINK = 16 / 40.0;
    private static final String[] SKULL = {"skull", "tooth", "horn", "skull_fin"}, JAW = {"jaw", "jaw_tooth"}, BODY = {"segment", "spike"};

    private Leviathan() {}

    /**
     * @param behind the body, by distance from the neck
     * @param drawn how much of the body to draw, and {@code whole} the length at which its tail ends
     * @param size length of the head
     * @param fins how open its fins are, from 0 to 1
     * @param grown how big it is at a place, from 0 to 1: it leaves small from a hand that is next to the eyes
     * @param place keeps what would go through a wall or the ground on this side of it
     */
    static void draw(TideBlocks water, DoubleFunction<Vec3> behind, double drawn, double whole, Vec3 neck, Vec3 mouth, Vec3 up,
                     double size, double gape, double fins, double age, ToDoubleFunction<Vec3> grown, UnaryOperator<Vec3> place) {
        var head = Frame.of(neck, mouth.subtract(neck), up, size * grown.applyAsDouble(neck));
        var skull = head.nod(HINGE_Y, HINGE_Z, gape * .30);
        var jaw = head.nod(HINGE_Y, HINGE_Z, -gape * .70);
        for (var part : SKULL) { water.model(LEVIATHAN, part, skull, 1, false, place); }
        for (var part : JAW) { water.model(LEVIATHAN, part, jaw, 1, false, place); }
        water.model(LEVIATHAN, "eye", skull, 1, true, place);
        up = head.y();
        for (double d = 0; d < drawn; ) {
            Vec3 front = behind.apply(d);
            double thick = thick(d / size, (whole - d) / size) * grown.applyAsDouble(front), step = LINK * size * thick;
            Vec3 axis = front.subtract(behind.apply(d + step));
            if (axis.lengthSqr() < 1e-8) { break; }
            axis = axis.normalize();
            // The back is carried along the body and slowly looks for the sky again.
            up = up.add(UP.scale(.06));
            up = up.subtract(axis.scale(up.dot(axis)));
            var f = Frame.of(front, axis, up.lengthSqr() < 1e-6 ? head.y() : up.normalize(), size * thick);
            up = f.y();
            if (d + step >= whole) {
                water.model(LEVIATHAN, "tail", new Frame(f.at(), f.x(), f.y(), f.z(), size * .95), 1, false, place);
                break;
            }
            for (var part : BODY) { water.model(LEVIATHAN, part, f, 1, false, place); }
            // The lights of its sides go on and off one after the other.
            if (Math.floorMod((int) (age / 3 - d / step), 5) != 0) { water.model(LEVIATHAN, "light", f, 1, true, place); }
            int number = (int) Math.round(d / (LINK * size));
            if (fins > .05 && (number == 1 || number == 7)) { fins(water, f, fins, age + number * 3, place); }
            d += step;
        }
    }

    /** Thinner at the neck and more and more towards the tail. */
    private static double thick(double s, double left) { return Math.min(.84 + .16 * Math.min(1, s / 1.2), .34 + .66 * Mth.clamp(left / 5, 0, 1)); }

    private static void fins(TideBlocks water, Frame f, double open, double age, UnaryOperator<Vec3> place) {
        double lift = Math.sin(age * .22) * .45 - .1;
        for (int side = -1; side < 2; side += 2) {
            // The one of the right is the same seen in a mirror.
            Vec3 out = f.way(side * Math.cos(lift), Math.sin(lift), 0), top = f.way(side * -Math.sin(lift), Math.cos(lift), 0);
            water.model(LEVIATHAN, "fin", new Frame(f.point(side * .22, -.10, -.02), out, top, f.z(), f.size() * (.3 + .8 * open)), 1, false, place);
        }
    }
}
