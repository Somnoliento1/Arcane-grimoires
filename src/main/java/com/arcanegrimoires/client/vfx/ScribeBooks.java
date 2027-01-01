package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.duel.ScribeEchoEntity;
import com.arcanegrimoires.duel.ScribeEntity;
import com.arcanegrimoires.duel.ScribeMoves;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The three grimoires of the corrupted scribe: a wheel behind her back that the one in use leaves, to open beside her. */
public final class ScribeBooks {
    public static final float SCALE = 1.12F;
    private static final double WHEEL = 1.2;
    private static final Vec3 CHEST = new Vec3(0, 1, .42), HUB = new Vec3(0, 2, -.62);
    /** Where each one opens: to her right, to her left and over her head. */
    private static final Vec3[] OPEN = {new Vec3(-1.3, 1.65, .3), new Vec3(1.3, 1.65, .3), new Vec3(0, 3.05, -.6)};

    /** While one of her shadows is drawn with her own model, how much of it is seen; otherwise 0. */
    public static float shade;
    /** While one of her images is drawn: which one. */
    private static ScribeEchoEntity image;

    private ScribeBooks() {}

    /** Lends her body to an image: it looks where the image does and lacks the same grimoire. */
    public static void as(ScribeEchoEntity echo, ScribeEntity scribe, float partial, Runnable drawing) {
        float body = scribe.yBodyRot, bodyBefore = scribe.yBodyRotO, head = scribe.yHeadRot, headBefore = scribe.yHeadRotO;
        scribe.yBodyRot = scribe.yBodyRotO = scribe.yHeadRot = scribe.yHeadRotO = Mth.rotLerp(partial, echo.yRotO, echo.getYRot());
        image = echo;
        try { drawing.run(); }
        finally {
            image = null;
            scribe.yBodyRot = body;
            scribe.yBodyRotO = bodyBefore;
            scribe.yHeadRot = head;
            scribe.yHeadRotO = headBefore;
        }
    }

    private static boolean missing(ScribeEntity scribe, int book) {
        return image != null ? image.kind() - 3 == book : scribe.pose() == ScribeMoves.Pose.UNBOUND && (scribe.apart(book) || scribe.broken(book));
    }

    /** One that has broken loose: open, shaking more the less it has left, and it jumps when it casts. */
    public static void loose(ScribeEchoEntity echo, ScribeEntity scribe, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        float age = echo.tickCount + partial, cast = echo.castAge(partial), born = Mth.clamp(age / 8, 0, 1), left = echo.getHealth() / echo.getMaxHealth();
        double kick = cast < 10 ? Math.sin(Math.PI * cast / 10) : 0, shake = (1 - left) * 7 + (echo.hurtTime > 0 ? 14 : 0);
        stack.pushPose();
        stack.translate(0, .95 + .1 * Math.sin(age * .13), 0);
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, echo.yRotO, echo.getYRot())));
        stack.mulPose(Axis.ZP.rotationDegrees((float) (shake * Math.sin(age * 1.9))));
        stack.mulPose(Axis.XP.rotationDegrees((float) (-8 - 26 * kick + shake * .6 * Math.cos(age * 1.5))));
        stack.mulPose(Axis.YP.rotationDegrees(-180));
        stack.mulPose(Axis.XP.rotationDegrees(180));
        float size = (float) ((1.15 + .3 * kick) * born);
        stack.scale(size, size, size);
        ArcaneBookArt.centered(stack, buffers, Grimoires.get(ScribeMoves.books(scribe.phase()).get(Math.min(2, echo.kind()))), born, (float) Math.sin(age * .35), age, 1, Math.max(light, 0xF00060), 1, (float) Math.max(.45, kick));
        stack.popPose();
    }

    /** Seen from her: x to her left, z ahead. Turns in degrees. */
    private record Place(Vec3 at, double roll, double pitch, double turn, double size, double opening, double awake, double energy) {}

    private static double smooth(double t) { return t * t * (3 - 2 * t); }

    private static Place place(ScribeEntity scribe, int book, float partial) {
        double age = scribe.tickCount + partial, angle = Mth.TWO_PI * book / 3 + age * .0175;
        double used = Mth.lerp(partial, scribe.outBefore[book], scribe.out[book]), out = smooth(used);
        double ring = smooth(Mth.lerp(partial, scribe.gatheredBefore, scribe.gathered)), fallen = Mth.lerp(partial, scribe.fallenBefore, scribe.fallen), low = smooth(fallen);
        double roll = -Math.toDegrees(Mth.positiveModulo(angle + Math.PI, Mth.TWO_PI) - Math.PI);
        Vec3 wheel = HUB.add(Math.sin(angle) * WHEEL, Math.cos(angle) * WHEEL + .05 * Math.sin(age * .09 + book * 2), 0);
        Vec3 at = wheel.lerp(OPEN[book].add(0, .07 * Math.sin(age * .12 + book), 0), out);
        at = CHEST.add((book - 1) * .12, book * .05, 0).lerp(at, ring).add(0, 0, .5 * Math.sin(Math.PI * ring));
        double lie = book * 2.1 + .7;
        at = at.lerp(new Vec3(Math.sin(lie) * 1.15, .13, Math.cos(lie) * 1.05), low);
        double tremble = fallen > .1 && fallen < .9 ? 5 * Math.sin(age * 1.3 + book * 2) : 0;
        return new Place(at, roll * (1 - out) * ring * (1 - low) + tremble, -90 * low - 8 * out, -90 - 90 * out + low * (book * 130 - 100) * (fallen > .5 ? 1 : 0), Mth.lerp(ring, .3, .62) + .24 * out,
                smooth(Mth.clamp((used - .35) / .65, 0, 1)), Math.max(.12, 1 - 1.4 * fallen), out * (.7 + .3 * Math.sin(age * .5)));
    }

    /** With the feet of the scribe at the origin. */
    public static void render(ScribeEntity scribe, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        List<String> books = ScribeMoves.books(scribe.phase());
        float age = scribe.tickCount + partial;
        stack.pushPose();
        stack.scale(SCALE, SCALE, SCALE);
        stack.mulPose(Axis.YP.rotationDegrees(-scribe.getPreciseBodyRotation(partial)));
        for (int i = 0; i < books.size(); i++) {
            if (missing(scribe, i)) { continue; }
            Place place = place(scribe, i, partial);
            stack.pushPose();
            stack.translate(place.at.x, place.at.y, place.at.z);
            stack.mulPose(Axis.ZP.rotationDegrees((float) place.roll));
            stack.mulPose(Axis.XP.rotationDegrees((float) place.pitch));
            stack.mulPose(Axis.YP.rotationDegrees((float) place.turn));
            stack.mulPose(Axis.XP.rotationDegrees(180));
            stack.scale((float) place.size, (float) place.size, (float) place.size);
            ArcaneBookArt.centered(stack, buffers, Grimoires.get(books.get(i)), (float) place.opening, (float) (place.energy > .05 ? Math.sin(age * .35) : .7), age + i * 37, 1, light,
                    (float) place.awake, (float) place.energy);
            stack.popPose();
        }
        stack.popPose();
    }

    private static Vec3 world(ScribeEntity scribe, Vec3 own, float partial) {
        double yaw = Math.toRadians(scribe.getPreciseBodyRotation(partial)), cos = Math.cos(yaw), sin = Math.sin(yaw);
        return (image == null ? scribe : image).getPosition(partial).add(new Vec3(own.x * cos - own.z * sin, own.y, own.x * sin + own.z * cos).scale(SCALE));
    }

    /** What the grimoires take from her: a thread of ink for each, which beats with light when that one is in use. */
    static void threads(ScribeEntity scribe, float partial, ArcaneMesh ink, ArcaneMesh light) {
        double age = scribe.tickCount + partial, still = 1 - Mth.lerp(partial, scribe.fallenBefore, scribe.fallen);
        Vec3 heart = world(scribe, new Vec3(0, 1.45, -.12), partial);
        for (int i = 0; i < 3; i++) {
            if (missing(scribe, i)) { continue; }
            Place place = place(scribe, i, partial);
            float force = (float) (still * Mth.lerp(partial, scribe.gatheredBefore, scribe.gathered));
            if (force < .05F) { continue; }
            Vec3 end = world(scribe, place.at.add(0, 0, -.16), partial), way = end.subtract(heart), before = heart;
            Vec3 side = way.cross(new Vec3(0, 1, 0)).lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : way.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(way).normalize();
            for (int k = 1; k <= 12; k++) {
                double t = k / 12.0, swell = Math.sin(Math.PI * t) * .17, beat = Math.max(0, Math.sin(t * 9 - age * .45));
                Vec3 at = heart.add(way.scale(t)).add(side.scale(swell * Math.sin(t * 7 + age * .13 + i * 2))).add(up.scale(swell * Math.cos(t * 6 - age * .11 + i)));
                ink.cross(before, at, .06 + .03 * place.energy, 0x12061F, .75F * force);
                light.cross(before, at, .03 + .035 * beat * place.energy, 0x9938FF, (float) (.35 + .65 * beat * place.energy) * force);
                before = at;
            }
        }
    }
}
