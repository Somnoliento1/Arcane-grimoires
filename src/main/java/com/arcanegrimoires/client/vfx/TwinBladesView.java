package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.SteelArmory.Model;
import com.arcanegrimoires.magic.TwinBlades;
import com.arcanegrimoires.magic.TwinBlades.State;
import com.arcanegrimoires.net.SteelCue;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** The two swords born from the colossal one: planted, orbiting, sweeping, guarding and leaving as a drill. */
final class TwinBladesView {
    private static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1);
    private static final int GOLD = SteelArmory.GOLD, SILVER = SteelArmory.SILVER, WHITE = SteelArmory.WHITE;
    private static final Model MODEL = Model.GREATSWORD;
    private static final int VANISH = 12, NEVER = -1000, SWING_END = 11, GUARD_END = TwinBlades.GUARD_TICKS + 6, TRAIL = 14;
    private static final double PLANTED_SCALE = 2.3, ORBIT_SCALE = .92, FINALE_SCALE = 1.25, DRILL_SCALE = 1.7;
    private static final double GRIP_DISTANCE = 1.5;

    /** Where a sword is: end of its grip, direction of the point, normal of the flat side and size. */
    private record Pose(Vec3 grip, Vec3 axis, Vec3 flat, double scale) {
        Pose toward(Pose other, double t) {
            Vec3 way = axis.lerp(other.axis, t), side = flat.lerp(other.flat, t);
            return new Pose(grip.lerp(other.grip, t), way.lengthSqr() < 1.0E-4 ? other.axis : way.normalize(),
                    side.lengthSqr() < 1.0E-4 ? other.flat : side, Mth.lerp(t, scale, other.scale));
        }
        Vec3 tip() { return grip.add(axis.scale(MODEL.length * scale)); }
    }

    final long sequence;
    private State state = State.PLANTED, last = State.PLANTED;
    private int stateStart, updated, turn, predicted = NEVER;
    private final int[] swings = {NEVER, NEVER}, guards = {NEVER, NEVER};
    private final Vec3[] sides = {EAST, EAST};
    private Vec3 center = Vec3.ZERO, facing = SOUTH;
    private Vec3 from = Vec3.ZERO, tip = Vec3.ZERO, heading = SOUTH;
    private int flown = NEVER;

    TwinBladesView(long sequence) { this.sequence = sequence; }

    void sync(SteelCue cue, int tick) {
        updated = tick;
        var next = State.values()[cue.a()];
        int start = tick - Mth.clamp(cue.b(), 0, State.ORBIT.ticks);
        // A packet that comes a little early or late must not make the swords jump.
        if (next != state || Math.abs(start - stateStart) > 4) {
            if (next != state) { last = state; }
            state = next;
            stateStart = start;
        }
        if (tick - predicted > 4) { turn = cue.c() & 1; }
        if (state == State.PLANTED || state == State.BINDING) {
            center = cue.point();
            Vec3 flat = cue.other().multiply(1, 0, 1);
            if (flat.lengthSqr() > .01) { facing = flat.normalize(); }
        } else if (state == State.LAUNCH || state == State.RELEASE) {
            if (cue.other().lengthSqr() > .5) { heading = cue.other().normalize(); }
            if (flown == NEVER) { from = tip = cue.point(); }
        }
    }

    boolean predict(int tick) {
        if (state != State.ORBIT || tick - Math.max(swings[0], swings[1]) < TwinBlades.SWING_INTERVAL) { return false; }
        begin(turn, tick);
        predicted = tick;
        turn = TwinBlades.otherBlade(turn);
        return true;
    }

    private void begin(int blade, int tick) {
        swings[blade] = tick;
        // A sword that was still coming back from a block goes straight to its attack.
        guards[blade] = NEVER;
    }

    void swing(SteelCue cue, int tick) {
        int blade = cue.a() & 1;
        if (tick - predicted > 12 || swings[blade] < predicted) {
            if (tick - predicted <= 12) { swings[TwinBlades.otherBlade(blade)] = NEVER; }
            begin(blade, tick);
        }
        turn = cue.b() & 1;
    }

    void guard(SteelCue cue, int tick) {
        int blade = cue.a() & 1;
        guards[blade] = tick;
        sides[blade] = cue.point().lengthSqr() >= 0 && cue.other().lengthSqr() > .5 ? cue.other().normalize() : EAST;
    }

    void fly(SteelCue cue, int tick) {
        from = flown == NEVER ? cue.point().subtract(cue.other()) : tip;
        tip = cue.point();
        heading = cue.other().lengthSqr() > .5 ? cue.other().normalize() : heading;
        flown = tick;
        updated = tick;
    }

    boolean finished(int tick) { return state == State.CLOSED ? tick - stateStart > VANISH : tick - updated > 60; }

    /** How much of the finale's camera applies, from zero to one. */
    float cinema(float now) {
        float age = now - stateStart;
        return switch (state) {
            case RISE -> Mth.clamp((age + .5F) / 10, .001F, 1);
            case CHARGE, LAUNCH -> 1;
            case RELEASE -> 1 - Mth.clamp((age - 4) / (State.RELEASE.ticks - 4), 0, 1);
            default -> 0;
        };
    }

    Vec3 shake(Vec3 viewer, float now) {
        if (state != State.LAUNCH && state != State.RELEASE) { return Vec3.ZERO; }
        float age = now - stateStart;
        double near = 1 - Mth.clamp(viewer.distanceTo(tip) / 36, 0, 1);
        double power = near * (state == State.LAUNCH ? .22 + .8 * Math.exp(-age * .3) : 1.1 * Math.exp(-age * .35));
        return new Vec3(power * Math.sin(now * 2.7), power * Math.cos(now * 3.3), 0);
    }

    double fov(float now) {
        float age = now - stateStart;
        return state == State.CHARGE ? -4 * ProceduralPlayerPose.inOutSine(age / State.CHARGE.ticks)
                : state == State.LAUNCH ? -4 + 12 * ProceduralPlayerPose.outCubic(age / 5) - 8 * ProceduralPlayerPose.inOutSine((age - 5) / 20) : 0;
    }

    /** The free hand goes up to guide the swords and comes down with them; it never holds them. */
    void pose(HumanoidModel<?> model, Player player, float now, float partial) {
        if (!state.finale()) { return; }
        // With something in the main hand, raising it would look like holding the swords.
        boolean right = player.getMainArm() == HumanoidArm.RIGHT == player.getMainHandItem().isEmpty();
        if (GrimoireCarryLayer.hasShield(player, right)) { return; }
        float age = now - stateStart;
        float blend = state == State.RISE ? ProceduralPlayerPose.outCubic(age / 9) : state == State.RELEASE ? 1 - ProceduralPlayerPose.inOutSine(age / 12) : 1;
        float down = state == State.LAUNCH ? ProceduralPlayerPose.outCubic(age / 4) : state == State.RELEASE ? 1 : 0;
        float yaw = Mth.wrapDegrees(player.getViewYRot(partial) - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot)) * Mth.DEG_TO_RAD;
        float raised = -2.95F + .05F * Mth.sin(now * .8F), ahead = player.getViewXRot(partial) * Mth.DEG_TO_RAD - Mth.HALF_PI;
        var arm = right ? model.rightArm : model.leftArm;
        arm.xRot = Mth.lerp(blend, arm.xRot, Mth.lerp(down, raised, ahead));
        arm.yRot = Mth.lerp(blend, arm.yRot, yaw * down);
        arm.zRot = Mth.lerp(blend, arm.zRot, (right ? -.12F : .12F) * (1 - down));
    }

    void render(ArcaneMesh solid, ArcaneMesh glow, AbstractClientPlayer player, Vec3 eye, float now, float partial) {
        float age = now - stateStart;
        switch (state) {
            case PLANTED -> { if (center.distanceToSqr(eye) < 120 * 120) { planted(solid, glow, age, 1); } }
            case CLOSED -> {
                float fade = 1 - Mth.clamp(age / VANISH, 0, 1);
                if (last == State.PLANTED) { planted(solid, glow, 100 + age, fade); }
                else if (player != null && last == State.ORBIT) { orbiting(solid, glow, player, now, partial, fade); }
            }
            case BINDING -> { if (player != null) { binding(solid, glow, player, now, partial, age); } }
            case ORBIT -> { if (player != null) { orbiting(solid, glow, player, now, partial, 1); } }
            case RISE, CHARGE -> { if (player != null) { gathering(solid, glow, player, now, partial, age); } }
            case LAUNCH -> drill(solid, glow, now, age);
            case RELEASE -> release(solid, glow, age);
        }
    }

    // ------------------------------------------------------------------ planted and taken

    private Pose plantedPose(int blade, float age) {
        float split = ProceduralPlayerPose.outCubic(age / 12);
        int side = blade * 2 - 1;
        Vec3 across = new Vec3(-facing.z, 0, facing.x).scale(side);
        Vec3 axis = new Vec3(0, -1, 0).add(across.scale(-.16 * split)).normalize();
        Vec3 point = center.add(across.scale(.15 + 1.15 * split)).add(0, -.55, 0);
        return new Pose(point.subtract(axis.scale(MODEL.length * PLANTED_SCALE)), axis, facing, PLANTED_SCALE);
    }

    private void planted(ArcaneMesh solid, ArcaneMesh glow, float age, float fade) {
        float shown = fade * Mth.clamp((age + 1) / 5, 0, 1);
        float left = Mth.clamp((State.PLANTED.ticks - age) / 40, .35F, 1);
        float pulse = (float) (.65 + .35 * Math.sin(age * .28)) * (state == State.CLOSED ? 1 : left);
        for (int blade = 0; blade < 2; blade++) {
            var pose = plantedPose(blade, age);
            draw(solid, glow, pose, shown, pulse);
            Vec3 ground = new Vec3(pose.tip().x, center.y + .12, pose.tip().z);
            glow.glowDisc(ground, EAST, SOUTH, 1.1, GOLD, .7F * pulse * shown);
            glow.ring(ground, EAST, SOUTH, .75 + .1 * Math.sin(age * .28), age * .03, 28, .05, GOLD, pulse * shown);
            Vec3 beam = ground.add(0, .3, 0);
            glow.cross(beam, beam.add(0, 7, 0), .05, GOLD, .35F * pulse * shown);
        }
        if (age < 10) { SteelScene.burst(glow, center.add(0, 2.2, 0), new Vec3(0, -1, 0), age / 10, 2.6, 22); }
    }

    private void binding(ArcaneMesh solid, ArcaneMesh glow, AbstractClientPlayer player, float now, float partial, float age) {
        double t = ProceduralPlayerPose.inOutSine(age / State.BINDING.ticks);
        for (int blade = 0; blade < 2; blade++) {
            var pose = bound(blade, player, now, partial, t);
            draw(solid, glow, pose, 1, 1);
            Vec3 before = pose.grip;
            for (int i = 1; i <= 6 && t > .02; i++) {
                double past = Math.max(0, t - i * .035);
                Vec3 point = bound(blade, player, now, partial, past).grip;
                glow.cross(before, point, .10 * (1 - i / 7.0), GOLD, .6F * (1 - i / 7F));
                before = point;
            }
        }
    }

    /** Point of the arc between the ground and the wielder. */
    private Pose bound(int blade, AbstractClientPlayer player, float now, float partial, double t) {
        var start = plantedPose(blade, 100);
        var end = orbitPose(blade, player.getPosition(partial), now);
        var pose = start.toward(end, t);
        double lift = 4 * t * (1 - t) * Math.min(4, 1 + start.grip.distanceTo(end.grip) * .18);
        // They pull out upward and turn over once on the way.
        double spin = Math.sin(t * Math.PI) * (blade == 0 ? 1.3 : -1.3);
        Vec3 side = new Vec3(-facing.z, 0, facing.x);
        return new Pose(pose.grip.add(0, lift, 0), pose.axis.add(side.scale(spin)).add(0, .001, 0).normalize(), pose.flat, pose.scale);
    }

    // ------------------------------------------------------------------ orbit

    private static Pose orbitPose(int blade, Vec3 feet, float now) {
        double angle = now * .055 + blade * Math.PI;
        Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
        return new Pose(feet.add(out.scale(.95)).add(0, .78 + .07 * Math.sin(now * .11 + blade * 2), 0),
                out.add(0, .10, 0).normalize(), UP, ORBIT_SCALE);
    }

    /** Sweep of 110 degrees in the plane of the look, halfway exactly when the server deals the damage. */
    private static Pose swingPose(int blade, AbstractClientPlayer player, float partial, double t) {
        Vec3 look = player.getViewVector(partial);
        Vec3 right = Vec3.directionFromRotation(0, player.getViewYRot(partial) + 90);
        double angle = Math.toRadians(TwinBlades.SWING_HALF_ANGLE) * (1 - 2 * t) * (blade == 0 ? 1 : -1);
        Vec3 axis = look.scale(Math.cos(angle)).add(right.scale(Math.sin(angle))).normalize();
        Vec3 origin = player.getEyePosition(partial).add(0, -.42, 0);
        double reach = player.entityInteractionRange() + TwinBlades.EXTRA_REACH;
        return new Pose(origin.add(axis.scale(GRIP_DISTANCE)), axis, right.cross(look), (reach - GRIP_DISTANCE) / MODEL.length);
    }

    private static double swingProgress(float age) { return ProceduralPlayerPose.inOutSine(age / (2 * TwinBlades.SWING_HIT)); }

    private void orbiting(ArcaneMesh solid, ArcaneMesh glow, AbstractClientPlayer player, float now, float partial, float fade) {
        Vec3 feet = player.getPosition(partial);
        float urgent = state == State.ORBIT && now - stateStart > TwinBlades.WARNING ? (float) (.5 + .5 * Math.sin(now * .9)) : 0;
        for (int blade = 0; blade < 2; blade++) {
            var rest = orbitPose(blade, feet, now);
            var pose = rest;
            float swing = now - swings[blade], guard = now - guards[blade];
            if (swing >= 0 && swing < SWING_END) {
                double there = Mth.clamp((swing + .4F) / 1.2F, 0, 1);
                double back = ProceduralPlayerPose.inOutSine((swing - TwinBlades.SWING_INTERVAL) / (SWING_END - TwinBlades.SWING_INTERVAL));
                pose = rest.toward(swingPose(blade, player, partial, swingProgress(swing)), there * (1 - back));
                trail(solid, glow, blade, player, partial, swing, fade);
            } else if (guard >= 0 && guard < GUARD_END) {
                Vec3 side = sides[blade], across = new Vec3(-side.z, 0, side.x);
                var block = new Pose(feet.add(side.scale(.95)).add(across.scale(-.75)).add(0, .55, 0), across.add(0, .85, 0).normalize(), side, ORBIT_SCALE);
                double held = Mth.clamp((guard + .7F) / 1.2F, 0, 1) * (1 - ProceduralPlayerPose.inOutSine((guard - TwinBlades.GUARD_TICKS) / (GUARD_END - TwinBlades.GUARD_TICKS)));
                pose = rest.toward(block, held);
                if (guard < 9) {
                    Vec3 spark = feet.add(side.scale(1.1)).add(0, 1.2, 0);
                    SteelScene.burst(glow, spark, side.scale(-1), guard / 9, 1.2, 14);
                    glow.ring(spark, across, UP, .2 + 1.1 * ProceduralPlayerPose.outCubic(guard / 9), 0, 26, .07 * (1 - guard / 9), WHITE, 1 - guard / 9);
                }
            } else {
                Vec3 before = rest.tip();
                for (int i = 1; i <= 6; i++) {
                    Vec3 point = orbitPose(blade, feet, now - i * 1.6F).tip();
                    glow.line(before, point, UP, .045 * (1 - i / 7.0), SILVER, .45F * fade * (1 - i / 7F));
                    before = point;
                }
            }
            draw(solid, glow, pose, fade, blade == turn ? .95F : .45F);
            if (urgent > 0) { glow.cross(pose.grip, pose.tip(), .09, GOLD, .5F * urgent * fade); }
        }
    }

    /** Light left by the blade along the arc it has already covered. */
    private static void trail(ArcaneMesh solid, ArcaneMesh glow, int blade, AbstractClientPlayer player, float partial, float age, float fade) {
        double head = swingProgress(age), tail = swingProgress(age - 2.6F);
        float alpha = fade * (1 - Mth.clamp((age - 5) / 4, 0, 1));
        if (alpha <= .01F || head - tail < .001) { return; }
        for (int i = 0; i < TRAIL; i++) {
            double a = Mth.lerp(i / (double) TRAIL, tail, head), b = Mth.lerp((i + 1) / (double) TRAIL, tail, head);
            var first = swingPose(blade, player, partial, a);
            var second = swingPose(blade, player, partial, b);
            float light = alpha * (i + 1) / TRAIL;
            Vec3 innerA = first.grip.lerp(first.tip(), .42), innerB = second.grip.lerp(second.tip(), .42);
            solid.quad(first.grip.lerp(first.tip(), .7), second.grip.lerp(second.tip(), .7), second.tip(), first.tip(), WHITE, .34F * light);
            glow.gradient(innerA, innerB, second.tip(), first.tip(), SILVER, .10F * light, WHITE, .80F * light);
            glow.line(first.tip(), second.tip(), first.flat, .10, i % 4 == 3 ? GOLD : WHITE, .9F * light);
        }
    }

    // ------------------------------------------------------------------ finale

    private static Vec3 right(Vec3 heading) {
        Vec3 right = heading.cross(UP);
        return right.lengthSqr() < 1.0E-4 ? EAST : right.normalize();
    }

    /** Both swords point ahead at opposite sides of an axis, turning around it and around themselves. */
    private static Pose drillPose(int blade, Vec3 middle, Vec3 heading, double turn, double radius, double scale) {
        Vec3 x = right(heading), y = x.cross(heading);
        double angle = turn + (blade == 0 ? Math.PI : 0);
        Vec3 out = x.scale(Math.cos(angle)).add(y.scale(Math.sin(angle)));
        return new Pose(middle.add(out.scale(radius)).subtract(heading.scale(MODEL.length * scale * .5)), heading, out, scale);
    }

    /** Faster and faster until the shot. */
    private static double spin(float charge) { return .026 * charge * charge; }

    private void gathering(ArcaneMesh solid, ArcaneMesh glow, AbstractClientPlayer player, float now, float partial, float age) {
        Vec3 feet = player.getPosition(partial), middle = feet.add(0, TwinBlades.FINALE_HEIGHT, 0);
        Vec3 aim = TwinBlades.aim(middle, player.getEyePosition(partial), player.getViewXRot(partial), player.getViewYRot(partial), TwinBlades.FINALE_AIM);
        boolean charging = state == State.CHARGE;
        float power = charging ? Mth.clamp(age / State.CHARGE.ticks, 0, 1) : 0;
        double rise = charging ? 1 : ProceduralPlayerPose.inOutSine(age / State.RISE.ticks);
        Vec3 x = right(aim), y = x.cross(aim);
        // Leans back just before leaving.
        middle = middle.subtract(aim.scale(.7 * power * power));
        for (int blade = 0; blade < 2; blade++) {
            double turn = charging ? spin(age) : 0;
            var pose = drillPose(blade, middle, aim, turn, TwinBlades.FINALE_SIDE, FINALE_SCALE);
            if (!charging) { pose = orbitPose(blade, feet, now).toward(pose, rise); }
            draw(solid, glow, pose, 1, .5F + .5F * (float) rise);
            for (int i = 0; charging && i < 10; i++) {
                double a = turn + (blade == 0 ? Math.PI : 0) - i * .16 * (1 + power * 2), b = a - .16 * (1 + power * 2);
                float light = power * (1 - i / 10F);
                Vec3 tail = middle.add(aim.scale(.9));
                glow.line(ArcaneMesh.radial(tail, x, y, TwinBlades.FINALE_SIDE, a), ArcaneMesh.radial(tail, x, y, TwinBlades.FINALE_SIDE, b), aim, .09 * light, i % 2 == 0 ? WHITE : GOLD, light);
            }
        }
        if (charging) {
            for (int i = 0; i < 3; i++) {
                double t = Mth.frac(age / 12F + i / 3F);
                glow.ring(middle.add(aim.scale(1.4 - 2.4 * t)), x, y, .35 + 1.5 * (1 - t), age * .2, 26, .05, i == 1 ? WHITE : GOLD, power * (float) Math.sin(t * Math.PI));
            }
            glow.glowDisc(middle.add(aim.scale(1.5)), x, y, .3 + .6 * power, GOLD, .8F * power);
        }
    }

    private void drill(ArcaneMesh solid, ArcaneMesh glow, float now, float age) {
        if (flown == NEVER) { return; }
        Vec3 middle = from.lerp(tip, Mth.clamp(now - flown, 0, 1.4));
        double turn = spin(State.CHARGE.ticks) + age * 1.56;
        double scale = Mth.lerp(ProceduralPlayerPose.outCubic(age / 5), FINALE_SCALE, DRILL_SCALE);
        for (int blade = 0; blade < 2; blade++) {
            draw(solid, glow, drillPose(blade, middle, heading, turn, TwinBlades.FINALE_SIDE, scale), 1, 1);
        }
        Vec3 x = right(heading), y = x.cross(heading);
        double length = Math.min(age + .5, 9);
        for (int blade = 0; blade < 4; blade++) {
            Vec3 before = null;
            for (int i = 0; i <= 22; i++) {
                double back = i / 22.0;
                double radius = (blade < 2 ? .55 : 1.0) + 1.5 * back;
                Vec3 point = ArcaneMesh.radial(middle.subtract(heading.scale(back * length)), x, y, radius, turn + blade * Math.PI / 2 + (blade < 2 ? 0 : .4) - back * 7);
                if (before != null) {
                    float light = (float) Math.pow(1 - back, 1.4);
                    glow.cross(before, point, (blade < 2 ? .10 : .055) * light, blade % 2 == 0 ? WHITE : GOLD, .85F * light);
                }
                before = point;
            }
        }
        Vec3 nose = middle.add(heading.scale(MODEL.length * scale * .5));
        for (int i = 0; i < 2; i++) {
            double t = Mth.frac(age / 5F + i * .5F);
            glow.ring(nose.subtract(heading.scale(3.4 * t)), x, y, .3 + 2.3 * t, turn, 30, .13 * (1 - t), i == 0 ? WHITE : SILVER, (float) (1 - t));
        }
        glow.glowDisc(nose, x, y, .8, GOLD, .8F);
        if (age < 9) { SteelScene.burst(glow, tip.subtract(heading.scale(age)), heading, age / 9, 2.4, 20); }
    }

    private void release(ArcaneMesh solid, ArcaneMesh glow, float age) {
        float t = Mth.clamp(age / State.RELEASE.ticks, 0, 1);
        float open = ProceduralPlayerPose.outCubic(t);
        Vec3 x = right(heading), y = x.cross(heading);
        for (int side = -1; side <= 1; side += 2) {
            SteelScene.shards(solid, tip.add(x.scale(side * (TwinBlades.FINALE_SIDE + open))), heading, x.scale(side), open * 2.2, 1 - t * t, 14);
        }
        SteelScene.burst(glow, tip, heading.scale(-1), t, 4.2, 34);
        for (int i = 0; i < 2; i++) {
            glow.ring(tip, i == 0 ? x : heading, i == 0 ? y : x, .4 + 4 * open, 0, 40, .22 * (1 - t), i == 0 ? WHITE : GOLD, 1 - t);
        }
    }

    private static void draw(ArcaneMesh solid, ArcaneMesh glow, Pose pose, float alpha, float runes) {
        SteelArmory.draw(solid, glow, MODEL, pose.grip, pose.axis, pose.flat, pose.scale, alpha, runes);
    }
}
