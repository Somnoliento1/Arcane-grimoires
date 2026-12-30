package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.boss.SaberBossEntity;
import com.arcanegrimoires.boss.SaberBossEntity.Action;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.model.GeoModel;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.DoubleFunction;
import java.util.function.DoubleUnaryOperator;

/**
 * Everything that is seen around Saber and her sword. It is drawn from the tick of the animation she is playing, so the wind and
 * the light go with the blade whatever is changed in Blender. What leaves her, like the gust or the beam, is in {@link SaberCombatView}.
 */
public final class SaberView {
    static final int AMBER = 0xFFA51E, GOLD = 0xFFB029, PALE = 0xFFE58A, WHITE = 0xFFF6DC, SKY = 0x8DDEFF, WIND = 0xD6F1FF, DEEP = 0x3F6BFF;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final double SEEN_FROM = 88;
    /** Ticks that the trail of a cut stays in the air, and ticks around each cut in which there is one. */
    private static final float TRAIL = 3.6F, BEFORE = 3.4F, AFTER = 2;
    private static final Map<Integer, SaberView> VIEWS = new HashMap<>();
    private static GeoModel<SaberBossEntity> model;

    /** Where she was on a tick of the animation. */
    private record Stand(float time, Vec3 feet, float yaw) {}

    private final SaberBossEntity saber;
    private final Deque<Stand> stands = new ArrayDeque<>();
    private int serial = -1;
    private SaberRig.Blade held;
    private float heldAt = -100;

    private SaberView(SaberBossEntity saber) { this.saber = saber; }

    /** From her renderer, once she has her pose: where the sword is in this frame. */
    public static void see(SaberBossEntity saber, GeoModel<SaberBossEntity> rendered, float partial) {
        model = rendered;
        var view = VIEWS.get(saber.getId());
        if (view == null) return;
        view.held = SaberRig.blade(rendered);
        view.heldAt = saber.tickCount + partial;
    }

    /** How much of its own light the sword has, from the steel in the shade to a blade that is only light. */
    public static float glowing(SaberBossEntity saber, float partial) {
        var action = saber.action();
        if (saber.isVeiled()) return 0;
        float time = saber.clipTime(partial);
        return switch (action) {
            case EXCALIBUR -> Math.max(.25F, ease((time - 10) / 30) * (1 - .75F * ease((time - action.mark("suelta") - 12) / 20)));
            case HAMMER -> Math.max(.25F, 1 - (time - action.mark("suelta")) / 16);
            default -> .25F;
        };
    }

    static void update(ClientLevel level) {
        var viewer = Minecraft.getInstance().getCameraEntity();
        if (viewer == null) return;
        for (var saber : level.getEntitiesOfClass(SaberBossEntity.class, viewer.getBoundingBox().inflate(SEEN_FROM)))
            VIEWS.computeIfAbsent(saber.getId(), id -> new SaberView(saber));
        for (Iterator<SaberView> views = VIEWS.values().iterator(); views.hasNext(); ) {
            var view = views.next();
            if (view.saber.isRemoved() || view.saber.level() != level || view.saber.distanceToSqr(viewer) > SEEN_FROM * SEEN_FROM * 1.4) views.remove();
            else view.stand();
        }
    }

    static boolean visible() { return !VIEWS.isEmpty(); }
    static void clear() { VIEWS.clear(); }

    static void render(Brush brush, float partial) {
        for (var view : VIEWS.values()) if (!view.saber.isInvisible()) view.draw(brush, partial);
    }

    private void stand() {
        if (serial != saber.serial()) {
            serial = saber.serial();
            stands.clear();
            stands.add(new Stand(saber.clipTime(0), new Vec3(saber.xo, saber.yo, saber.zo), saber.yBodyRotO));
        }
        stands.addLast(new Stand(saber.clipTime(1), saber.position(), saber.yBodyRot));
        while (stands.size() > 10) stands.removeFirst();
    }

    /** Where she was on that tick of the animation. */
    private Stand at(float time) {
        Stand before = null;
        for (var next : stands) {
            if (before != null && next.time > before.time && time <= next.time) {
                float t = Mth.clamp((time - before.time) / (next.time - before.time), 0, 1);
                return new Stand(time, before.feet.lerp(next.feet, t), Mth.rotLerp(t, before.yaw, next.yaw));
            }
            before = next;
        }
        return before == null ? new Stand(time, saber.position(), saber.yBodyRot) : before;
    }

    /** From blocks of the model, which looks to its -z, to the world. */
    private static Vec3 world(Stand stand, Vector3f point) {
        float cos = Mth.cos(stand.yaw * Mth.DEG_TO_RAD), sin = Mth.sin(stand.yaw * Mth.DEG_TO_RAD);
        return stand.feet.add(-point.x * cos + point.z * sin, point.y + .01, -point.x * sin - point.z * cos);
    }

    private static Vec3 front(Stand stand) { return Vec3.directionFromRotation(0, stand.yaw); }

    private record Edge(Vec3 heel, Vec3 tip) {
        Vec3 along(double blades) { return heel.add(tip.subtract(heel).scale(blades)); }
        Vec3 way() { return tip.subtract(heel).normalize(); }
    }

    /** The sword on that tick of her animation. */
    private Edge sword(float time) {
        var blade = model == null ? null : SaberRig.blade(model, saber.action().clip, time);
        if (blade == null) return null;
        var stand = at(time);
        return new Edge(world(stand, blade.heel()), world(stand, blade.tip()));
    }

    /** The sword as it is drawn in this frame, or null if she is not. */
    private Edge held(float partial) {
        if (held == null || Math.abs(saber.tickCount + partial - heldAt) > .01F || PlungeView.turned(saber)) return null;
        var stand = new Stand(0, saber.getPosition(partial), Mth.rotLerp(partial, saber.yBodyRotO, saber.yBodyRot));
        return new Edge(world(stand, held.heel()), world(stand, held.tip()));
    }

    private void draw(Brush brush, float partial) {
        float now = saber.tickCount + partial, time = saber.clipTime(partial);
        var here = new Stand(time, saber.getPosition(partial), Mth.rotLerp(partial, saber.yBodyRotO, saber.yBodyRot));
        var action = saber.action();
        var held = saber.isArmed() ? held(partial) : null;
        if (held != null && !saber.isDyingSequence()) hold(brush, held, now, time);
        switch (action) {
            case ARRIVAL -> arrival(brush, here, now, time);
            case COMBO -> {
                cut(brush, time, action.mark("corte 1"), 2.5);
                cut(brush, time, action.mark("corte 2"), 2.5);
                cut(brush, time, action.mark("corte 3"), 3);
                slam(brush, time, action.mark("corte 3"));
            }
            case THRUST -> thrust(brush, time);
            case HAMMER -> hammer(brush, here, now, time);
            case AVALON -> avalon(brush, here, time);
            case BREAK -> shatter(brush, here, time);
            case EXCALIBUR -> excalibur(brush, here, now, time);
            case RIPOSTE -> sparks(brush, held, time);
            case DODGE -> puff(brush, time);
            case DRAW -> swirl(brush, here, now, 1 - Math.abs(time - action.mark("aparece") - 3) / 11);
            case SHEATHE -> swirl(brush, here, -now, 1 - Math.abs(time - action.mark("desaparece") - 2) / 10);
            case DEFEAT -> defeat(brush, here, held, time);
            default -> { }
        }
        if (saber.isShielded()) aura(brush, here, now);
    }

    // The sword.

    /** The wind that hides it, or its own light. */
    private void hold(Brush brush, Edge blade, float now, float time) {
        var action = saber.action();
        float shown = action == Action.DRAW ? ease((time - action.mark("aparece") + 1) / 5) : action == Action.SHEATHE ? 1 - ease((time - action.mark("desaparece") + 2) / 5) : 1;
        if (shown <= 0) return;
        Vec3 way = blade.way(), side = across(way), other = way.cross(side);
        if (saber.isVeiled()) {
            float strong = action == Action.HAMMER ? .3F + .6F * ease(time / action.mark("suelta")) : action == Action.IDLE ? .2F : .3F;
            for (int i = 0; i < 3; i++) {
                double offset = i * Mth.TWO_PI / 3 - now * .55;
                brush.path(u -> blade.along(u * 1.12 - .04).add(side.scale(Math.cos(offset + u * 7) * (.075 + .1 * u))).add(other.scale(Math.sin(offset + u * 7) * (.075 + .1 * u))),
                        14, .06, i == 1 ? SKY : WIND, shown * strong, u -> Math.sin(Math.PI * Math.min(1, .1 + u)));
            }
            double run = now * .11 % 1;
            brush.stroke(blade.along(run * .9), blade.along(run * .9 + .22), .05, WIND, 0, shown * strong * 1.4F * (float) Math.sin(Math.PI * run));
        } else {
            float strong = action == Action.IDLE ? .13F : action == Action.EXCALIBUR ? .3F + .7F * ease(time / 60) : .3F;
            brush.stroke(blade.heel, blade.along(1.03), .34, GOLD, shown * strong, shown * strong * .7F);
            brush.stroke(blade.heel, blade.along(1.01), .12, WHITE, shown * strong, shown * strong * .8F);
            double run = now * .035 % 1;
            brush.stroke(blade.along(run * .8), blade.along(run * .8 + .3), .1, WHITE, 0, shown * .7F * (float) Math.sin(Math.PI * run));
        }
        // Before a thrust the point shines: it is the warning.
        if (action == Action.THRUST) star(brush, blade.along(1.04), .75, glint(time, action.mark("sale") - 5));
        if (action == Action.PARRY) star(brush, blade.along(.35), .55, glint(time, 3));
    }

    private static float glint(float time, float at) { return time < at ? 0 : Math.max(0, 1 - (time - at) / 5) * ease((time - at) * 2); }

    private void star(Brush brush, Vec3 at, double size, float strength) {
        if (strength <= 0) return;
        Vec3 look = brush.eye.subtract(at).normalize(), side = across(look), up = look.cross(side);
        int color = saber.isVeiled() ? WIND : PALE;
        for (Vec3 ray : new Vec3[]{side, up}) {
            brush.stroke(at, at.add(ray.scale(size)), .07, color, strength, 0);
            brush.stroke(at, at.subtract(ray.scale(size)), .07, color, strength, 0);
        }
        brush.glow(at, size * .5, WHITE, strength);
    }

    /** What a cut leaves in the air: from the blade outwards, further than the steel goes. */
    private void cut(Brush brush, float time, float mark, double reach) {
        float from = mark - BEFORE, to = mark + AFTER, head = Math.min(time, to), tail = Math.max(from, time - TRAIL);
        if (time < from || head - tail < .05F) return;
        boolean veiled = saber.isVeiled();
        int inner = veiled ? SKY : GOLD, outer = veiled ? WIND : WHITE, body = veiled ? WIND : GOLD, steps = Mth.ceil((head - tail) / .22F);
        float strength = veiled ? .34F : .8F;
        Edge last = null;
        float faded = 0;
        for (int i = 0; i <= steps; i++) {
            float t = Mth.lerp(i / (float) steps, tail, head);
            var edge = sword(t);
            if (edge == null) return;
            float fade = strength * Mth.square(1 - (time - t) / TRAIL) * Mth.clamp((t - from) / 1.6F, 0, 1) * (1 - Mth.square(Mth.clamp((t - mark) / AFTER, 0, 1)) * .7F);
            if (last != null) {
                double far = reach / edge.tip.distanceTo(edge.heel);
                sheet(brush.colors, last, edge, far, body, body, faded * .7F, fade * .7F);
                sheet(brush.mesh, last, edge, far, inner, outer, faded * .62F, fade * .62F);
                brush.stroke(last.tip, edge.tip, .1, WHITE, faded, fade);
                if (veiled && i % 3 == 0) brush.stroke(last.along(1.35), edge.along(1.35), .05, WIND, faded * .8F, fade * .8F);
            }
            last = edge;
            faded = fade;
        }
    }

    /** Between two places of the sword: nothing at the hilt, the most at the point and nothing again where the cut ends. */
    private static void sheet(ArcaneMesh mesh, Edge from, Edge to, double far, int inner, int outer, float alphaFrom, float alphaTo) {
        mesh.shaded(from.along(.3), inner, 0, to.along(.3), inner, 0, to.tip, outer, alphaTo, from.tip, outer, alphaFrom);
        mesh.shaded(from.tip, outer, alphaFrom, to.tip, outer, alphaTo, to.along(far), inner, 0, from.along(far), inner, 0);
    }

    /** The last cut goes into the ground. */
    private void slam(Brush brush, float time, float mark) {
        float age = (time - mark) / 9;
        if (age < 0 || age >= 1) return;
        var stand = at(mark);
        Vec3 at = stand.feet.add(front(stand).scale(1.9)).add(0, .06, 0);
        int color = saber.isVeiled() ? WIND : PALE;
        brush.ring(at, new Vec3(1, 0, 0), new Vec3(0, 0, 1), .3 + 2.6 * outCubic(age), .42 * (1 - age), color, .7F * (1 - age), 0, Mth.TWO_PI);
        for (int i = 0; i < 9; i++) {
            double angle = i * 2.39996 + stand.yaw;
            Vec3 way = new Vec3(Math.cos(angle), .55 + .3 * (i % 3), Math.sin(angle)).normalize();
            double far = outCubic(age) * (1.1 + .3 * (i % 4));
            brush.stroke(at.add(way.scale(far * .55)), at.add(way.scale(far)), .07, color, 0, .8F * (1 - age));
        }
    }

    private void thrust(Brush brush, float time) {
        var action = saber.action();
        float leaves = action.mark("sale"), arrives = action.mark("llega"), age = time - leaves;
        if (age < 0 || time > arrives + 7) return;
        var start = at(leaves);
        var edge = sword(Math.min(time, arrives + 1));
        if (edge == null) return;
        float fade = 1 - ease((time - arrives) / 7);
        int color = saber.isVeiled() ? SKY : GOLD, light = saber.isVeiled() ? WIND : WHITE;
        Vec3 way = front(start), side = across(way), tip = edge.along(1.12);
        double far = Math.max(0, tip.subtract(start.feet).dot(way) - .6);
        for (int i = 0; i < 4; i++) {
            double offset = i * Mth.HALF_PI + time * .9;
            // Open at the back and closed at the point.
            brush.path(u -> {
                double open = .08 + .62 * Math.sqrt(1 - u) * (.6 + .4 * fade), angle = offset - u * 5;
                return tip.subtract(way.scale(far * (1 - u))).add(side.scale(Math.cos(angle) * open)).add(0, Math.sin(angle) * open, 0);
            }, 22, .13, i % 2 == 0 ? color : light, fade * (saber.isVeiled() ? .5F : .85F), u -> u * (1.15 - u * .15));
        }
        for (int i = 0; i < 12; i++) {
            double angle = i * 2.39996, open = .35 + .28 * (i % 4), from = (i * .377 + age * .06) % .7;
            Vec3 lane = tip.subtract(way.scale(far)).add(side.scale(Math.cos(angle) * open)).add(0, Math.sin(angle) * open, 0);
            brush.stroke(lane.add(way.scale(far * from)), lane.add(way.scale(far * (from + .3))), .035, light, 0, fade * .45F);
        }
        ringOut(brush, start.feet.add(0, .95, 0).add(way.scale(.3)), side, UP, age / 7, .4, 1.5, color, .7F);
        if (time > arrives - 1) ringOut(brush, tip, side, UP, (time - arrives + 1) / 7, .1, 1.1, light, .8F);
    }

    // The phases.

    private void hammer(Brush brush, Stand here, float now, float time) {
        float lets = saber.action().mark("suelta");
        if (time < lets) {
            float grown = ease((time - 3) / 22);
            var blade = sword(time);
            if (blade == null || grown <= 0) return;
            Vec3 heart = blade.along(.6);
            for (int i = 0; i < 46; i++) {
                double run = (now * (.045 + .02 * (i % 3)) + i * .618) % 1, near = 1 - run;
                double angle = i * 2.39996 + run * 3.4, height = (AshFire.noise(i) - .35) * 3.2 * near, far = near * near * 4.2 + .1;
                Vec3 at = heart.add(Math.cos(angle) * far, height, Math.sin(angle) * far);
                Vec3 next = heart.add(Math.cos(angle + .34) * far * .84, height * .86, Math.sin(angle + .34) * far * .84);
                brush.stroke(at, next, .05 + .04 * run, i % 3 == 0 ? WIND : SKY, 0, grown * .6F * (float) Math.sin(Math.PI * run));
            }
            for (int i = 0; i < 3; i++) {
                double run = (now * .06 + i / 3.0) % 1;
                brush.ring(here.feet.add(0, .07, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), 3.6 * (1 - run) + .5, .2, WIND, grown * .34F * (float) Math.sin(Math.PI * run), 0, Mth.TWO_PI);
            }
            brush.glow(heart, .8 + .7 * grown, SKY, .4F * grown);
            return;
        }
        // The sword comes out of the wind.
        float age = (time - lets) / 11;
        if (age >= 1) return;
        var blade = sword(time);
        if (blade == null) return;
        star(brush, blade.along(1), 1.6, 1 - age);
        brush.stroke(blade.heel, blade.along(1.05), .9 * (1 - age), GOLD, 1 - age, 1 - age);
        for (int i = 0; i < 12; i++) {
            double angle = i * Mth.TWO_PI / 12 + .3;
            Vec3 way = new Vec3(Math.cos(angle), .2 + .25 * (i % 3), Math.sin(angle));
            brush.stroke(here.feet.add(0, 1, 0).add(way.scale(.8 + 2 * outCubic(age))), here.feet.add(0, 1, 0).add(way.scale(1.3 + 3 * outCubic(age))), .1, WIND, 0, .6F * (1 - age));
        }
    }

    private void avalon(Brush brush, Stand here, float time) {
        float opens = saber.action().mark("abre");
        Vec3 front = front(here), sheath = here.feet.add(front.scale(.82)).add(0, .92, 0);
        float comes = ease((time - 4) / 9) * (1 - ease((time - opens - 1) / 6));
        if (comes > 0) {
            brush.glow(sheath, 2 * comes, DEEP, .6F * comes);
            brush.glow(sheath, 1.1 * comes, PALE, .8F * comes);
            brush.stroke(sheath.add(0, -1, 0), sheath.add(0, 1.6 + comes, 0), .5 * comes, SKY, 0, .5F * comes);
            for (int i = 0; i < 18; i++) {
                double run = (time * .05 + i * .618) % 1, angle = i * 2.39996 + run * 2;
                Vec3 at = sheath.add(Math.cos(angle) * 1.6 * (1 - run), (run - .4) * 1.6, Math.sin(angle) * 1.6 * (1 - run));
                brush.mote(at, .07, i % 3 == 0 ? SKY : PALE, comes * (float) Math.sin(Math.PI * run));
            }
        }
        float age = (time - opens) / 14;
        if (age <= 0 || age >= 1) return;
        for (double height : new double[]{.45, 1.15}) {
            ringOut(brush, here.feet.add(0, height, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), age, .8, 4.2, height < 1 ? DEEP : PALE, .85F);
        }
        brush.glow(sheath, 3.2 * outCubic(age), WHITE, .7F * (1 - age));
    }

    /** The light that joins the plates while they turn around her. */
    private void aura(Brush brush, Stand here, float now) {
        Vec3 front = front(here), side = front.cross(UP);
        float beat = .8F + .2F * Mth.sin(now * .14F);
        for (int row = 0; row < 2; row++) {
            Vec3 middle = here.feet.add(0, row == 0 ? .6 : 1.17, 0);
            brush.ring(middle, front, side, .98, .3, DEEP, .26F * beat, -1.35, 1.35);
            brush.ring(middle, front, side, .99, .05, PALE, .5F * beat, -1.3, 1.3);
        }
        for (int i = 0; i < 9; i++) {
            double run = (now * .017 + i * .618) % 1, angle = (AshFire.noise(i + 7) - .5) * 2.7;
            Vec3 at = ArcaneMesh.radial(here.feet.add(0, .35 + 1.25 * run, 0), front, side, 1.02, angle);
            brush.mote(at, .055, i % 2 == 0 ? SKY : PALE, .8F * (float) Math.sin(Math.PI * run));
        }
    }

    private void shatter(Brush brush, Stand here, float time) {
        float age = time / 12;
        if (age < 1) {
            var start = at(0);
            Vec3 middle = start.feet.add(0, .9, 0), front = front(start), side = front.cross(UP);
            brush.glow(middle.add(front.scale(.6)), 3 * outCubic(age), WHITE, .8F * Mth.square(1 - age));
            brush.ring(middle, front, side, 1 + 2.6 * outCubic(age), .5 * (1 - age), DEEP, .8F * (1 - age), 0, Mth.TWO_PI);
            for (int i = 0; i < 26; i++) {
                double angle = (AshFire.noise(i) - .5) * 4.4, rise = AshFire.noise(i + 40) - .35, far = outCubic(age) * (1.6 + 2.2 * AshFire.noise(i + 80));
                Vec3 way = front.scale(Math.cos(angle)).add(side.scale(Math.sin(angle))).add(0, rise, 0);
                Vec3 at = middle.add(way.scale(.9 + far)).add(0, -1.2 * age * age, 0);
                brush.stroke(at.subtract(way.scale(.3 * (1 - age))), at, .06, i % 3 == 0 ? SKY : i % 3 == 1 ? PALE : WHITE, 0, 1 - age);
            }
        }
        float falls = (time - saber.action().mark("cae")) / 9;
        if (falls > 0 && falls < 1) ringOut(brush, here.feet.add(0, .06, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), falls, .2, 1.7, PALE, .5F);
    }

    /** She calls the light of the whole place to the sword, and it grows into a blade that reaches the sky. */
    private void excalibur(Brush brush, Stand here, float now, float time) {
        var action = saber.action();
        float raised = action.mark("alza"), locked = action.mark("fija"), falls = action.mark("suelta");
        float gone = ease((time - falls) / 5), grown = ease((time - raised + 4) / (locked - raised));
        float gathered = ease((time - 8) / 40) * (1 - gone);
        Vec3 floor = here.feet.add(0, .06, 0), east = new Vec3(1, 0, 0), south = new Vec3(0, 0, 1);
        if (gathered > 0) {
            brush.ring(floor, east, south, 1.5 + 1.5 * grown, .34, GOLD, .5F * gathered, 0, Mth.TWO_PI);
            brush.ring(floor, east, south, 1.2 + 1.3 * grown, .1, WHITE, .6F * gathered, now * .05, now * .05 + 5);
            brush.ring(floor, east, south, 2.1 + 2.1 * grown, .08, PALE, .5F * gathered, -now * .04, 4 - now * .04);
            for (int i = 0; i < 12; i++) {
                double angle = i * Mth.TWO_PI / 12 + now * .03;
                Vec3 ray = new Vec3(Math.cos(angle), 0, Math.sin(angle));
                brush.stroke(floor.add(ray.scale(1.4 + 1.4 * grown)), floor.add(ray.scale(2.2 + 2.4 * grown)), .09, PALE, .55F * gathered, 0);
            }
        }
        var blade = sword(Math.min(time, falls + 1));
        if (blade == null) return;
        // Small lights leave the ground all around her.
        for (int i = 0; i < 110; i++) {
            double run = (now * (.009 + .006 * AshFire.noise(i)) + AshFire.noise(i + 300)) % 1, angle = i * 2.39996;
            double far = 1.2 + 10 * Math.sqrt(AshFire.noise(i + 600));
            Vec3 ground = floor.add(Math.cos(angle) * far, 0, Math.sin(angle) * far);
            double pulled = run * run * run * grown;
            Vec3 at = ground.add(Math.sin(now * .05 + i) * .15, run * 4.4, Math.cos(now * .04 + i) * .15).lerp(blade.along(.5 + .7 * AshFire.noise(i + 900)), pulled);
            float light = gathered * (float) Math.sin(Math.PI * run);
            brush.mote(at, .07 + .05 * AshFire.noise(i + 50), i % 4 == 0 ? WHITE : i % 2 == 0 ? GOLD : PALE, light);
            if (i % 5 == 0) brush.stroke(at.add(0, -.45 * run, 0), at, .03, PALE, 0, light * .6F);
        }
        for (int i = 0; i < 3; i++) {
            double offset = i * Mth.TWO_PI / 3 + now * .13;
            brush.path(u -> ArcaneMesh.radial(floor.add(0, .1 + 2.7 * u, 0), east, south, (1.35 - .75 * u) * (1 + .4 * grown), offset + u * 4.4), 20, .13, i == 1 ? WHITE : GOLD,
                    .5F * gathered, u -> Math.sin(Math.PI * u));
        }
        if (grown <= 0 || gone >= 1) return;
        double length = 1.3 + 25 * grown, beat = 1 + .05 * Math.sin(now * 1.3) + .04 * Math.sin(now * 2.9);
        float power = (1 - gone) * Math.min(1, grown * 2.2F);
        Vec3 way = blade.way(), end = blade.heel.add(way.scale(length));
        // As narrow as the steel at the hilt, and closed in a point at the other end.
        DoubleUnaryOperator shape = u -> beat * Math.min(1, .16 + Math.pow(u * length / 5.5, .8)) * Math.min(1, Math.pow((1 - u) * length / 7, .6)) * (1 + .06 * Math.sin(u * 40 - now * 1.4));
        DoubleUnaryOperator open = u -> Math.min(1, .25 + u * length / 1.6);
        brush.paint().shaft(blade.heel, end, AMBER, 30, u -> (.6 + 3.1 * grown) * shape.applyAsDouble(u), u -> .8 * power * open.applyAsDouble(u));
        brush.shaft(blade.heel, end, GOLD, 30, u -> (.8 + 4.4 * grown) * shape.applyAsDouble(u), u -> .5 * power * open.applyAsDouble(u));
        brush.shaft(blade.heel, end, PALE, 30, u -> (.3 + 1.5 * grown) * shape.applyAsDouble(u), u -> .7 * power * open.applyAsDouble(u));
        brush.shaft(blade.heel, end, WHITE, 30, u -> (.14 + .62 * grown) * shape.applyAsDouble(u), u -> power * open.applyAsDouble(u));
        brush.glow(blade.along(.6), (1.3 + 1.6 * grown) * beat, GOLD, .55F * power);
        Vec3 side = across(way), other = way.cross(side);
        for (int i = 0; i < 9; i++) {
            double run = (now * .045 + i / 9.0) % 1;
            brush.ring(blade.heel.add(way.scale(1 + (length - 1) * run)), side, other, (.42 + 1.25 * grown) * shape.applyAsDouble(run) + .1, .2, i % 2 == 0 ? PALE : GOLD,
                    .7F * power * (float) Math.sin(Math.PI * run), 0, Mth.TWO_PI);
        }
        // What it gathers climbs around it.
        for (int i = 0; i < 4; i++) {
            double turn = i * Mth.HALF_PI + now * .21;
            brush.path(u -> {
                double wide = (.35 + 1.15 * grown) * shape.applyAsDouble(u) + .12, angle = turn - u * length * .5;
                return blade.heel.add(way.scale(length * u)).add(side.scale(Math.cos(angle) * wide)).add(other.scale(Math.sin(angle) * wide));
            }, 34, .1 + .1 * grown, i % 2 == 0 ? WHITE : GOLD, .6F * power, u -> Math.sin(Math.PI * Math.min(1, .06 + u)));
        }
        warn(brush, here, now, ease((time - 84) / 10) * (time < locked ? .3F : 1) * (1 - gone), time >= locked);
    }

    /** Where the beam is going to pass. */
    private static void warn(Brush brush, Stand here, float now, float strength, boolean locked) {
        if (strength <= 0) return;
        Vec3 front = front(here), side = front.cross(UP), floor = here.feet.add(0, .08, 0);
        int color = locked ? PALE : GOLD;
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 lane = floor.add(side.scale(sign * 2.2));
            brush.stroke(lane.add(front.scale(1.5)), lane.add(front.scale(26)), locked ? .28 : .16, color, .75F * strength, 0);
        }
        for (int i = 0; i < 8; i++) {
            double run = (now * (locked ? .05 : .02) + i / 8.0) % 1;
            Vec3 at = floor.add(front.scale(2 + 24 * run));
            float light = strength * .7F * (float) Math.sin(Math.PI * run);
            brush.stroke(at.add(side.scale(1.7)), at.add(front.scale(.9)), .13, color, 0, light);
            brush.stroke(at.add(side.scale(-1.7)), at.add(front.scale(.9)), .13, color, 0, light);
        }
    }

    // Coming and going.

    private void arrival(Brush brush, Stand here, float now, float time) {
        float guard = saber.action().mark("guardia");
        float light = ease(time / 5) * (1 - ease((time - guard + 22) / 20)), circle = ease(time / 8) * (1 - ease((time - guard) / 14));
        Vec3 floor = here.feet.add(0, .06, 0), east = new Vec3(1, 0, 0), south = new Vec3(0, 0, 1);
        if (circle > 0) {
            brush.ring(floor, east, south, 4.9, .4, DEEP, .6F * circle, 0, Mth.TWO_PI);
            brush.ring(floor, east, south, 4.9, .09, WIND, .8F * circle, now * .03, now * .03 + 5.4);
            brush.ring(floor, east, south, 2, .3, GOLD, .6F * circle, 0, Mth.TWO_PI);
            brush.ring(floor, east, south, 3.3, .07, PALE, .7F * circle, -now * .05, 4.6 - now * .05);
            for (int i = 0; i < 8; i++) {
                double angle = i * Mth.TWO_PI / 8 + now * .012;
                Vec3 ray = new Vec3(Math.cos(angle), 0, Math.sin(angle));
                brush.stroke(floor.add(ray.scale(2.1)), floor.add(ray.scale(4.7)), .16, i % 2 == 0 ? PALE : SKY, .6F * circle, .2F * circle);
            }
            for (int i = 0; i < 40; i++) {
                double run = (now * (.014 + .008 * AshFire.noise(i)) + AshFire.noise(i + 90)) % 1, angle = i * 2.39996 + run;
                Vec3 at = floor.add(Math.cos(angle) * (4.8 - 2.6 * run * AshFire.noise(i + 5)), run * 3.6, Math.sin(angle) * (4.8 - 2.6 * run * AshFire.noise(i + 5)));
                brush.mote(at, .085, i % 3 == 0 ? SKY : PALE, circle * (float) Math.sin(Math.PI * run));
            }
        }
        if (light > 0) {
            Vec3 top = floor.add(0, 26, 0);
            brush.paint().shaft(floor, top, DEEP, 12, u -> 3.4 * light, u -> .5 * light * (1 - u));
            brush.shaft(floor, top, DEEP, 12, u -> 4 * light, u -> .5 * light * (1 - u));
            brush.shaft(floor, top, SKY, 12, u -> (1.9 - .5 * u) * light, u -> .55 * light * (1 - u));
            brush.shaft(floor, top, WHITE, 12, u -> (.7 - .3 * u) * light, u -> .8 * light * (1 - .9 * u));
        }
        ringOut(brush, floor, east, south, time / 16, .6, 6.4, WHITE, .9F);
        float woken = (time - guard) / 12;
        if (woken > 0) ringOut(brush, floor.add(0, .5, 0), east, south, woken, .5, 3.6, WIND, .6F);
    }

    private static void swirl(Brush brush, Stand here, float now, float strength) {
        if (strength <= 0) return;
        for (int i = 0; i < 3; i++) {
            double offset = i * Mth.TWO_PI / 3 + now * .3;
            brush.path(u -> ArcaneMesh.radial(here.feet.add(0, .1 + 1.9 * u, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), 1.15 - .45 * u, offset + u * 4.2), 18, .12,
                    i == 1 ? PALE : SKY, .55F * strength, u -> Math.sin(Math.PI * u));
        }
    }

    private void sparks(Brush brush, Edge blade, float time) {
        float age = time / 7;
        if (blade == null || age >= 1) return;
        Vec3 at = blade.along(.4);
        for (int i = 0; i < 16; i++) {
            Vec3 way = new Vec3(AshFire.noise(i) - .5, AshFire.noise(i + 20) - .2, AshFire.noise(i + 40) - .5).normalize();
            brush.stroke(at.add(way.scale(outCubic(age) * .7)), at.add(way.scale(outCubic(age) * (1 + .5 * AshFire.noise(i + 60)))), .05, i % 2 == 0 ? WHITE : PALE, 0, 1 - age);
        }
        brush.glow(at, 1.2 * outCubic(age), WHITE, .8F * (1 - age));
    }

    private void puff(Brush brush, float time) {
        int leaps = saber.action().mark("salta");
        if (time < leaps) return;
        var start = at(leaps);
        ringOut(brush, start.feet.add(0, .08, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), (time - leaps) / 9, .2, 1.4, WIND, .55F);
    }

    /** She goes as light, from her feet up. */
    private void defeat(Brush brush, Stand here, Edge blade, float time) {
        float fades = saber.action().mark("disuelve"), ends = saber.action().clip().ticks();
        float light = ease((time - fades + 16) / 22) * (1 - ease((time - ends + 7) / 7));
        if (light <= 0) return;
        for (int i = 0; i < 46; i++) {
            double run = (time * (.017 + .012 * AshFire.noise(i)) + AshFire.noise(i + 30)) % 1, angle = i * 2.39996 + run * 1.6, far = .34 + .3 * AshFire.noise(i + 60) + .4 * run;
            Vec3 at = here.feet.add(Math.cos(angle) * far, .1 + 2.5 * run, Math.sin(angle) * far);
            brush.mote(at, .06 + .04 * AshFire.noise(i + 90), i % 5 == 0 ? WHITE : i % 2 == 0 ? GOLD : PALE, light * (float) Math.sin(Math.PI * run));
        }
        brush.ring(here.feet.add(0, .05, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), .9 + .3 * light, .5, GOLD, .3F * light, 0, Mth.TWO_PI);
        if (blade == null) return;
        for (int i = 0; i < 14; i++) {
            double run = (time * (.05 + i % 3 * .014) + i * .618) % 1;
            brush.mote(blade.along((i + .5) / 14).add(Math.cos(i * 2.4) * .2 * run, run * .6, Math.sin(i * 2.4) * .2 * run), .06, i % 4 == 0 ? WHITE : GOLD, light * (float) Math.sin(Math.PI * run));
        }
    }

    // The place.

    /** From 0 to 1, how dark it is around whoever looks because she is taking the light. */
    public static float dusk(float partial) {
        var camera = Minecraft.getInstance().getCameraEntity();
        if (VIEWS.isEmpty() || camera == null) return 0;
        float dusk = 0;
        for (var view : VIEWS.values()) {
            float near = Mth.clamp(2 - (float) Math.sqrt(view.saber.distanceToSqr(camera)) / 32, 0, 1);
            if (near > 0) dusk = Math.max(dusk, near * view.takes(view.saber.clipTime(partial)));
        }
        return dusk;
    }

    private float takes(float time) {
        var action = saber.action();
        return switch (action) {
            case ARRIVAL -> .62F * ease((time + 1) / 7) * (1 - ease((time - action.mark("guardia")) / 22));
            case EXCALIBUR -> ease((time - 5) / 34) * (1 - ease((time - action.mark("suelta") - 12) / 24));
            default -> 0;
        };
    }

    // The camera.

    static Vec3 shake(Vec3 eye, float partial) {
        Vec3 all = Vec3.ZERO;
        for (var view : VIEWS.values()) {
            double power = view.power(view.saber.clipTime(partial)) * Mth.clamp(1.2 - eye.distanceTo(view.saber.position()) / 24, 0, 1);
            double now = view.saber.tickCount + partial;
            all = all.add(Math.sin(now * 2.7) * power * .7, Math.sin(now * 3.3 + 1) * power, 0);
        }
        return all;
    }

    /** Degrees that her blows move the camera of whoever is close. */
    private double power(float time) {
        var action = saber.action();
        return switch (action) {
            case ARRIVAL -> jolt(time, 1, .9);
            case COMBO -> jolt(time, action.mark("corte 3"), 1.1);
            case HAMMER -> .25 * ease((time - 6) / 20) * (time < action.mark("suelta") ? 1 : 0) + jolt(time, action.mark("suelta"), 1.9);
            case AVALON -> jolt(time, action.mark("abre"), .8);
            case BREAK -> jolt(time, 0, 1.2) + jolt(time, action.mark("cae"), .7);
            case EXCALIBUR -> time < action.mark("suelta") ? .1 + .55 * ease((time - 30) / 80) - .1 * (1 - ease(time / 20)) : 0;
            default -> 0;
        };
    }

    private static double jolt(double time, double at, double power) { return time < at ? 0 : power * Math.exp((at - time) * .24); }

    // Drawing.

    static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static double outCubic(double t) { return 1 - Math.pow(1 - Mth.clamp(t, 0, 1), 3); }

    static Vec3 across(Vec3 way) {
        Vec3 side = way.cross(UP);
        return side.lengthSqr() < .001 ? new Vec3(1, 0, 0) : side.normalize();
    }

    /** A ring that opens and goes out. @param age from 0 to 1 */
    static void ringOut(Brush brush, Vec3 at, Vec3 u, Vec3 v, double age, double from, double to, int color, float strength) {
        if (age <= 0 || age >= 1) return;
        brush.ring(at, u, v, from + (to - from) * outCubic(age), (.12 + .1 * to) * (1 - age), color, strength * (float) (1 - age), 0, Mth.TWO_PI);
    }

    /**
     * Light without edges: every stroke is brightest in the middle and nothing at its sides.
     * Light alone turns white against the sky of midday, so what has to be golden there is painted first with {@link #paint()}.
     */
    record Brush(ArcaneMesh mesh, ArcaneMesh colors, Vec3 eye) {
        Brush paint() { return new Brush(colors, colors, eye); }

        /** A straight light that opens or closes along the way. */
        void shaft(Vec3 from, Vec3 to, int color, int points, DoubleUnaryOperator width, DoubleUnaryOperator alpha) {
            Vec3 side = to.subtract(from).cross(eye.subtract(from));
            if (side.lengthSqr() < 1.0E-9) return;
            side = side.normalize();
            Vec3 before = from, beforeSide = side.scale(width.applyAsDouble(0) / 2);
            float was = (float) alpha.applyAsDouble(0);
            for (int i = 1; i <= points; i++) {
                double u = i / (double) points;
                Vec3 at = from.lerp(to, u), open = side.scale(width.applyAsDouble(u) / 2);
                float is = (float) alpha.applyAsDouble(u);
                mesh.shaded(before, color, was, at, color, is, at.add(open), color, 0, before.add(beforeSide), color, 0);
                mesh.shaded(before, color, was, at, color, is, at.subtract(open), color, 0, before.subtract(beforeSide), color, 0);
                before = at;
                beforeSide = open;
                was = is;
            }
        }

        void stroke(Vec3 from, Vec3 to, double width, int color, float alphaFrom, float alphaTo) {
            Vec3 way = to.subtract(from), side = way.cross(eye.subtract(from.lerp(to, .5)));
            if (width <= 0 || side.lengthSqr() < 1.0E-9 || alphaFrom <= 0 && alphaTo <= 0) return;
            side = side.normalize().scale(width / 2);
            mesh.shaded(from, color, alphaFrom, to, color, alphaTo, to.add(side), color, 0, from.add(side), color, 0);
            mesh.shaded(from, color, alphaFrom, to, color, alphaTo, to.subtract(side), color, 0, from.subtract(side), color, 0);
        }

        void path(DoubleFunction<Vec3> path, int points, double width, int color, float alpha, DoubleUnaryOperator along) {
            Vec3 before = path.apply(0);
            float was = alpha * (float) along.applyAsDouble(0);
            for (int i = 1; i <= points; i++) {
                Vec3 at = path.apply(i / (double) points);
                float is = alpha * (float) along.applyAsDouble(i / (double) points);
                stroke(before, at, width, color, was, is);
                before = at;
                was = is;
            }
        }

        /** Flat, with soft edges on both sides. */
        void ring(Vec3 center, Vec3 u, Vec3 v, double radius, double width, int color, float alpha, double from, double to) {
            if (alpha <= 0 || width <= 0) return;
            int sides = Math.max(6, Mth.ceil((to - from) * (3 + Math.min(radius, 6) * 1.6)));
            double angle = from;
            for (int i = 1; i <= sides; i++) {
                double next = Mth.lerp(i / (double) sides, from, to);
                Vec3 a = ArcaneMesh.radial(center, u, v, radius, angle), b = ArcaneMesh.radial(center, u, v, radius, next);
                for (double edge : new double[]{Math.max(0, radius - width / 2), radius + width / 2}) {
                    mesh.shaded(a, color, alpha, b, color, alpha, ArcaneMesh.radial(center, u, v, edge, next), color, 0, ArcaneMesh.radial(center, u, v, edge, angle), color, 0);
                }
                angle = next;
            }
        }

        /** A round light that fades fast from its middle. */
        void glow(Vec3 at, double size, int color, float alpha) {
            if (alpha <= 0 || size <= 0) return;
            Vec3 look = eye.subtract(at).normalize(), side = across(look), up = look.cross(side), near = at.add(side.scale(size * .42)), far = at.add(side.scale(size));
            int sides = 16;
            for (int i = 1; i <= sides; i++) {
                double angle = Mth.TWO_PI * i / sides;
                Vec3 nextNear = ArcaneMesh.radial(at, side, up, size * .42, angle), nextFar = ArcaneMesh.radial(at, side, up, size, angle);
                mesh.shaded(at, color, alpha, near, color, alpha * .38F, nextNear, color, alpha * .38F, at, color, alpha);
                mesh.shaded(near, color, alpha * .38F, far, color, 0, nextFar, color, 0, nextNear, color, alpha * .38F);
                near = nextNear;
                far = nextFar;
            }
        }

        /** One of the small lights in the air: a star of four points, golden also at midday. */
        void mote(Vec3 at, double size, int color, float alpha) {
            double away = eye.distanceTo(at);
            size = Math.min(size, away * .028);
            alpha *= (float) Mth.clamp(away - .6, 0, 1);
            if (alpha <= .01F || size <= 0) return;
            Vec3 look = eye.subtract(at).normalize(), side = across(look), up = look.cross(side), before = at.add(side.scale(size));
            for (int i = 1; i <= 8; i++) {
                Vec3 after = ArcaneMesh.radial(at, side, up, i % 2 == 0 ? size : size * .42, Mth.TWO_PI * i / 8);
                colors.shaded(at, color, alpha, before, color, alpha * .25F, after, color, alpha * .25F, at, color, alpha);
                mesh.shaded(at, WHITE, alpha * .8F, before, color, 0, after, color, 0, at, WHITE, alpha * .8F);
                before = after;
            }
        }
    }
}
