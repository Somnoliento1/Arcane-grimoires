package com.arcanegrimoires.client.vfx;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.function.DoubleFunction;
import java.util.function.ToDoubleFunction;

import static com.arcanegrimoires.client.vfx.AbyssWater.*;

/** What lives in the water of Mareas Abisales: the leviathan, eels and jellyfish. */
final class AbyssLife {
    private static final Look HIDE = new Look(0x0A3D68, 0x43BEDC, .95, .98, 2, 2, 0, 0, .28).scales();
    private static final Look BONE = new Look(0x6FC4D2, FOAM, .97, 1, 3, 3, 0, 0, 0);
    private static final Look MEMBRANE = new Look(0x127BA8, 0x7DF3EA, .66, .95, 1, 1.2, 0, -.01, .45);
    private static final Look EYE = new Look(LUMEN, FOAM, 1, 1, 1, 1, 0, 0, 1);
    /** Around what the skull and the jaw turn, in the model. */
    private static final double HINGE_Y = -.05, HINGE_Z = .17;
    /** From one spine of the crest to the next, in lengths of the head. */
    private static final double SPINES = .21;

    private AbyssLife() {}

    /**
     * @param behind the body, by distance from the neck
     * @param drawn how much of the body to draw, and {@code whole} the length at which its tail ends
     * @param size length of the head
     * @param fins how open its fins are, from 0 to 1
     * @param shown opacity of each place, to come out of a seal or sink in the ground
     */
    static void leviathan(AbyssWater water, DoubleFunction<Vec3> behind, double drawn, double whole, Vec3 neck, Vec3 mouth, Vec3 up,
                          double size, double gape, double fins, double age, ToDoubleFunction<Vec3> shown) {
        var frame = Frame.of(neck, mouth.subtract(neck), up, size);
        if (shown.applyAsDouble(mouth) + shown.applyAsDouble(neck) > .01) { head(water, frame, gape, age, shown); }
        if (drawn > size * .05) { body(water, behind, drawn, whole, frame, size, fins, age, shown); }
    }

    private static void head(AbyssWater water, Frame frame, double gape, double age, ToDoubleFunction<Vec3> shown) {
        var parts = AbyssModel.get(AbyssModel.LEVIATHAN);
        var skull = frame.nod(HINGE_Y, HINGE_Z - .12, gape * .26);
        var jaw = frame.nod(HINGE_Y, HINGE_Z, -gape * .74);
        water.model(parts.get("skull"), skull, HIDE, false, shown, true);
        water.model(parts.get("jaw"), jaw, HIDE.tint(0x11557F, 0x6AD5E4), false, shown, true);
        water.model(parts.get("horn"), skull, BONE, false, shown, true);
        water.model(parts.get("jaw_horn"), jaw, BONE, false, shown, true);
        water.model(parts.get("tooth"), skull, BONE.tint(0xBFEFF2, FOAM), false, shown, true);
        water.model(parts.get("jaw_tooth"), jaw, BONE.tint(0xBFEFF2, FOAM), false, shown, true);
        water.model(parts.get("eye"), skull, EYE, false, shown, true);
        water.model(parts.get("fin"), skull, MEMBRANE.dense(.72, .97), true, shown, false);
        double size = frame.size(), seen = shown.applyAsDouble(skull.point(0, .1, .42));
        for (int side = -1; side < 2; side += 2) {
            Vec3 eye = skull.point(side * .235, .11, .43);
            water.glow(eye, size * .17, LUMEN, seen * (.75 + .15 * Math.sin(age * .3)));
            // Whiskers that drag behind the snout.
            int turn = side;
            water.stream(t -> skull.point(turn * (.09 + .42 * t + .05 * Math.sin(t * 5 - age * .22)), .02 - .20 * t + .09 * Math.sin(t * 6 - age * .28), .90 - 1.05 * t * t),
                    14, 5, t -> size * .013 * (1 - t) + size * .002, BONE.tint(SHALLOW, FOAM).dense(.8, 1), t -> seen, false);
            for (int i = 0; i < 4; i++) { water.glow(skull.point(side * (.175 - .018 * i), .02 + .012 * i, .50 + .11 * i), size * .035, LUMEN, seen * .7); }
        }
        // The light of the abyss at the back of its mouth.
        double open = Mth.clamp(gape * 1.4, 0, 1);
        water.glow(frame.point(0, -.07, .34), size * .34 * open, SHALLOW, seen * open * .8);
        water.glow(frame.point(0, -.07, .28), size * .20 * open, LUMEN, seen * open);
    }

    private static void body(AbyssWater water, DoubleFunction<Vec3> behind, double drawn, double whole, Frame head, double size, double fins, double age, ToDoubleFunction<Vec3> shown) {
        int rows = Mth.clamp((int) (drawn / size * 7), 5, 110);
        var frames = new Frame[rows + 1];
        Vec3 up = head.y();
        for (int j = 0; j <= rows; j++) {
            double d = drawn * j / rows;
            Vec3 at = behind.apply(d), axis = behind.apply(Math.max(0, d - size * .06)).subtract(behind.apply(d + size * .06)).normalize();
            if (axis.lengthSqr() < .5) { axis = head.z(); }
            // The back is carried along the body and slowly looks for the sky again.
            up = up.add(UP.scale(.05));
            up = up.subtract(axis.scale(up.dot(axis)));
            frames[j] = Frame.of(at, axis, up.lengthSqr() < 1e-6 ? head.y() : up.normalize(), radius(d, whole, size));
            up = frames[j].y();
        }
        double girth = size * .27, far = drawn / size;
        Patch skin = (u, v) -> {
            var f = frames[(int) Math.round(v * rows)];
            double a = u * TURN, plate = 1 + .05 * Math.sin(v * far * 26);
            return f.point(Math.cos(a) * .92 * plate, Math.sin(a) * 1.06 * plate, 0);
        };
        water.sheet(16, rows, skin, HIDE.tile(3, Math.max(1, drawn / girth * .5)), shown, true);
        // The crest of the back: a membrane that hangs between spines, like the fin of a sailfish.
        Patch crest = (u, v) -> {
            double s = u * far, sag = 1 - .42 * Math.sin(Math.PI * Mth.frac(s / SPINES)), tall = v * height(s, (whole - u * drawn) / size) * sag;
            return mid(frames, u).point(.10 * v * Math.sin(s * 3 - age * .2), .94 + tall, -.62 * tall);
        };
        water.sheet(Mth.clamp((int) (far / SPINES * 5), 6, 240), 3, crest, MEMBRANE.tile(far / SPINES * .5, .9), shown, false);
        for (int i = 1; i * SPINES < far; i++) {
            double u = i * SPINES / far;
            water.stream(t -> crest.at(u, t * 1.12), 4, 5, t -> size * .012 * (1.1 - t), BONE.tint(TEAL, SHALLOW), t -> shown.applyAsDouble(crest.at(u, t)), false);
        }
        for (int j = 1; j < rows; j++) {
            var f = frames[j];
            double seen = shown.applyAsDouble(f.at());
            if (seen < .02 || j % 2 == 0) { continue; }
            double pulse = .45 + .45 * Math.sin(j * .55 + age * .32);
            for (int side = -1; side < 2; side += 2) { water.glow(f.point(side * .98, .12, 0), f.size() * .30, j % 6 == 1 ? VIOLET : LUMEN, seen * pulse); }
        }
        if (fins > .02) {
            fin(water, frames, rows, drawn, size * .95, size * .82, fins, age, shown);
            fin(water, frames, rows, drawn, size * 3.4, size * .62, fins, age + 9, shown);
        }
        if (drawn >= whole - .01) {
            var f = frames[rows];
            for (int side = -1; side < 2; side += 2) { fan(water, new Frame(f.at(), f.y().scale(side), f.x(), f.z(), size * .72), 1, age, 1.05, shown); }
        }
    }

    /** How tall the crest is, in radii of the body: a sail behind of the head, a low ridge and a second sail before the tail. */
    private static double height(double s, double left) {
        return (.30 + .95 * hill((s + .10) / 1.55) + .45 * hill((s - 2.1) / 1.7)) * Mth.clamp(left * 1.5, 0, 1);
    }

    /** The body at any place between two of its rings. */
    private static Frame mid(Frame[] frames, double t) {
        double x = Mth.clamp(t, 0, 1) * (frames.length - 1);
        int i = Math.min(frames.length - 2, (int) x);
        double f = x - i;
        var a = frames[i];
        var b = frames[i + 1];
        return new Frame(a.at().lerp(b.at(), f), a.x().lerp(b.x(), f), a.y().lerp(b.y(), f), a.z().lerp(b.z(), f), Mth.lerp(f, a.size(), b.size()));
    }

    private static double radius(double d, double whole, double size) {
        double s = d / size, left = (whole - d) / size;
        return size * (.180 + .085 * ease(s / 1.6)) * Mth.clamp(.06 + .94 * out(left / Math.min(9, whole / size * .7)), .06, 1);
    }

    private static void fin(AbyssWater water, Frame[] frames, int rows, double drawn, double at, double size, double open, double age, ToDoubleFunction<Vec3> shown) {
        if (at >= drawn) { return; }
        var f = frames[(int) Math.round(at / drawn * rows)];
        for (int side = -1; side < 2; side += 2) {
            fan(water, new Frame(f.point(side * .75, -.35, 0), f.x().scale(side), f.y(), f.z(), size), open, age, .55, shown);
        }
    }

    /** A membrane on five long fingers. x of the frame goes outwards. */
    private static void fan(AbyssWater water, Frame f, double open, double age, double lean, ToDoubleFunction<Vec3> shown) {
        double beat = Math.sin(age * .2) * .28 * open;
        Patch skin = (u, v) -> {
            double a = Mth.lerp(u, -.15, -1.25 - lean) * (.35 + .65 * open), hollow = Math.abs(Math.sin(u * 4 * Math.PI));
            double reach = v * (1 - .45 * u) * (1 - .22 * hollow * v), bend = beat * v * v - .22 * v;
            return f.point(Math.cos(a) * reach, bend + .06 * hollow * v, Math.sin(a) * reach);
        };
        water.sheet(16, 4, skin, MEMBRANE.tile(4, 1), shown, false);
        for (int ray = 0; ray <= 4; ray++) {
            double u = ray / 4.0;
            water.stream(t -> skin.at(u, t), 6, 5, t -> f.size() * .035 * (1.05 - t), BONE.tint(TEAL, SHALLOW), t -> shown.applyAsDouble(skin.at(u, t)), false);
        }
    }

    /** A thin luminous eel along a path. */
    static void eel(AbyssWater water, DoubleFunction<Vec3> path, double girth, double age, double alpha) {
        water.stream(path, 20, 6, t -> girth * Math.pow(Math.sin(Math.PI * Math.min(1, .12 + t * .88)), .7), new Look(0x0B5E86, LUMEN, .8, 1, 1, 6, 0, -.02, .6), t -> alpha, false);
        water.glow(path.apply(.02), girth * 2.6, LUMEN, alpha * .9);
        for (int i = 1; i < 9; i++) { water.glow(path.apply(i / 9.0), girth * 1.5, i % 3 == 0 ? VIOLET : LUMEN, alpha * (.35 + .3 * Math.sin(age * .5 - i))); }
    }

    /** A ghost jellyfish that swims upwards with every beat. */
    static void jelly(AbyssWater water, Vec3 at, double size, double age, int seed, double alpha) {
        double beat = Math.sin(age * .13 + seed), squeeze = .86 + .16 * beat;
        int color = seed % 3 == 0 ? VIOLET : seed % 3 == 1 ? LUMEN : SHALLOW;
        Vec3 top = at.add(0, size * .25 * Math.sin(age * .13 + seed - 1), 0);
        water.sheet(16, 6, (u, v) -> {
            double a = u * TURN, b = v * 1.75, frill = v > .9 ? .07 * Math.sin(a * 8) : 0;
            return top.add(Math.cos(a) * Math.sin(b) * size * squeeze, (Math.cos(b) * .95 + frill) * size / squeeze, Math.sin(a) * Math.sin(b) * size * squeeze);
        }, new Look(color, FOAM, .24, .85, 3, 1, 0, .01, .7), (u, v) -> alpha);
        water.glow(top.add(0, size * .35, 0), size * .75, color, alpha * (.45 + .2 * beat));
        for (int i = 0; i < 6; i++) {
            double a = i * TURN / 6 + seed, r = size * (i % 2 == 0 ? .30 : .72) * squeeze, length = size * (i % 2 == 0 ? 2.6 : 1.9);
            int lane = i;
            water.thread(t -> top.add(Math.cos(a) * r * (1 + .2 * t) + size * .16 * t * Math.sin(age * .11 + lane + t * 4), -t * length + size * .1, Math.sin(a) * r * (1 + .2 * t) + size * .16 * t * Math.cos(age * .09 + lane * 2 + t * 4)),
                    7, t -> size * (lane % 2 == 0 ? .16 : .06), length / size, 0, t -> alpha * .75 * (1 - t));
        }
    }
}
