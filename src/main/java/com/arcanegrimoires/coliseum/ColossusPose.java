package com.arcanegrimoires.coliseum;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Where every part of the colossus is at a given moment. The server places the hitboxes with it and the client draws the
 * model with it, so what the player hits is what the player sees. Lengths are in blocks: x to its right, y up from the
 * sand, z to its back. Angles are in degrees.
 */
public final class ColossusPose {
    public static final double SHOULDER_X = 3.1, SHOULDER_Y = 6.6, UPPER = 4.2, FORE = 4.4;
    public static final double HEAD_Y = 7.8;
    /** Under the sand nobody sees the shoulders, so there they wait close enough for the hands to reach out. */
    private static final double BURIED = -1.9;
    static final double SWEEP_REACH = 7.6;

    public enum Act {
        EMERGE(180), IDLE(Integer.MAX_VALUE), SLAM(96), SWEEP(60), HURL(64), QUAKE(112), ROAR(56), STAGGER(34), DAZE(80), KNOCKOUT(190), RISE(44), DEATH(110);

        public final int ticks;
        Act(int ticks) { this.ticks = ticks; }
    }

    /** The moment each blow lands, and until when the fist stays stuck in the ground. */
    public static final int SLAM_HIT = 28, SLAM_FREE = 78, QUAKE_HIT = 36, QUAKE_FREE = 92, HURL_GRAB = 17, HURL_THROW = 41, SWEEP_START = 27, SWEEP_END = 40;
    public static final int KNOCKOUT_DOWN = 22, KNOCKOUT_UP = 182;

    /** Lean is forward, twist turns to its left, and sink is how much of it is still under the sand. */
    public double lean, twist, sink, head, jaw, ribs;
    private final Hand[] hands = {new Hand(), new Hand()};

    public static final class Hand {
        public Vec3 wrist = Vec3.ZERO;
        /** Curl goes from an open hand to a fist. Bend tips the hand up from the forearm. */
        public double curl, bend;
    }

    /** From 0 at the shoulder: the turns of the upper arm in radians, and the elbow's own turn. */
    public record Arm(Vec3 shoulder, Vec3 elbow, Vec3 wrist, double turnX, double turnY, double turnZ, double elbowTurn) {
        Vec3 along(double upFromWrist) { return wrist.add(wrist.subtract(elbow).normalize().scale(-upFromWrist)); }
    }

    /** Side is 1 for its right arm and -1 for its left one. */
    public Hand hand(int side) { return hands[side > 0 ? 0 : 1]; }

    private ColossusPose() {}

    private static ColossusPose rest() {
        return new ColossusPose().body(5, 0, 0).face(4, 0).both(4.9, 3.4, -3.6, .55, 10);
    }

    private ColossusPose copy() { return blend(this, this, 0); }
    private ColossusPose body(double lean, double twist, double sink) { this.lean = lean; this.twist = twist; this.sink = sink; return this; }
    private ColossusPose face(double head, double jaw) { this.head = head; this.jaw = jaw; return this; }
    private ColossusPose open(double ribs) { this.ribs = ribs; return this; }
    private ColossusPose hand(int side, double x, double y, double z, double curl, double bend) {
        var hand = hand(side);
        hand.wrist = new Vec3(x, y, z);
        hand.curl = curl;
        hand.bend = bend;
        return this;
    }
    private ColossusPose both(double x, double y, double z, double curl, double bend) { return hand(1, x, y, z, curl, bend).hand(-1, -x, y, z, curl, bend); }

    public static ColossusPose blend(ColossusPose a, ColossusPose b, double f) {
        var out = new ColossusPose().body(Mth.lerp(f, a.lean, b.lean), Mth.lerp(f, a.twist, b.twist), Mth.lerp(f, a.sink, b.sink))
                .face(Mth.lerp(f, a.head, b.head), Mth.lerp(f, a.jaw, b.jaw)).open(Mth.lerp(f, a.ribs, b.ribs));
        for (int i = 0; i < 2; i++) {
            out.hands[i].wrist = swing(a, b, out, i, f);
            out.hands[i].curl = Mth.lerp(f, a.hands[i].curl, b.hands[i].curl);
            out.hands[i].bend = Mth.lerp(f, a.hands[i].bend, b.hands[i].bend);
        }
        return out;
    }

    /** A hand that goes far swings around its shoulder. In a straight line it would cross the body. */
    private static Vec3 swing(ColossusPose a, ColossusPose b, ColossusPose now, int i, double f) {
        Vec3 from = a.hands[i].wrist, to = b.hands[i].wrist, straight = from.lerp(to, f);
        if (from.distanceToSqr(to) < 16 || a.sink > 0 || b.sink > 0) return straight;
        int side = i == 0 ? 1 : -1;
        Vec3 u = from.subtract(a.shoulder(side)), v = to.subtract(b.shoulder(side));
        double angle = Math.acos(Mth.clamp(u.normalize().dot(v.normalize()), -1, 1));
        if (angle < .4 || angle > 3) return straight;
        Vec3 way = u.normalize().scale(Math.sin((1 - f) * angle)).add(v.normalize().scale(Math.sin(f * angle))).scale(1 / Math.sin(angle));
        return now.shoulder(side).add(way.scale(Mth.lerp(f, u.length(), v.length())));
    }

    private enum Ease {
        SMOOTH, FALL, LAUNCH;
        double at(double f) { return switch (this) { case SMOOTH -> f * f * (3 - 2 * f); case FALL -> f * f; case LAUNCH -> 1 - (1 - f) * (1 - f) * (1 - f); }; }
    }

    /** Reaches its pose at this tick. */
    private record Key(double at, Ease ease, ColossusPose pose) {}
    private static Key key(double at, ColossusPose pose) { return new Key(at, Ease.SMOOTH, pose); }
    private static Key hit(double at, ColossusPose pose) { return new Key(at, Ease.FALL, pose); }
    private static Key burst(double at, ColossusPose pose) { return new Key(at, Ease.LAUNCH, pose); }

    private static ColossusPose play(double tick, Key... keys) {
        for (int i = 1; i < keys.length; i++) if (tick < keys[i].at) {
            var from = keys[i - 1];
            double f = Mth.clamp((tick - from.at) / (keys[i].at - from.at), 0, 1);
            return blend(from.pose, keys[i].pose, keys[i].ease.at(f));
        }
        return keys[keys.length - 1].pose.copy();
    }

    /** The pose for a tick of an act. Aim is the distance to the blow, and side the arm that gives it. */
    public static ColossusPose of(Act act, double tick, double aim, int side, double age) {
        var rest = rest();
        double breath = Math.sin(age * .07);
        rest.lean += breath * 1.2;
        rest.head -= breath * 1.5;
        rest.hand(1).wrist = rest.hand(1).wrist.add(0, breath * .16, 0);
        rest.hand(-1).wrist = rest.hand(-1).wrist.add(0, Math.sin(age * .07 - .6) * .16, 0);
        return switch (act) {
            case IDLE -> rest;
            case EMERGE -> emerge(tick, rest);
            case SLAM -> {
                var raised = rest.copy().body(-14, -18 * side, 0).face(-8, 12);
                raised.hand(side, 2.2 * side, 13.2, 1.5, 1, 0);
                var down = rest.copy().body(leanFor(aim), 14 * side, 0).face(16, 20);
                down.hand(side, .3 * side, 1.5, -aim, 1, 0);
                double tug = tick > 48 && tick < SLAM_FREE ? Math.sin(tick * 1.1) * 1.1 : 0;
                var stuck = down.copy();
                stuck.lean -= 3 - tug;
                stuck.jaw = 0;
                yield play(tick, key(0, rest), key(15, raised), key(20, raised), hit(SLAM_HIT, down), key(46, stuck), key(SLAM_FREE, stuck), key(act.ticks, rest));
            }
            case SWEEP -> {
                var back = rest.copy().body(18, -30 * side, 0).face(6, 0);
                back.hand(side, 8.2 * side, 1.7, 1.2, .1, 8);
                double f = Mth.clamp((tick - SWEEP_START) / (SWEEP_END - SWEEP_START), 0, 1), angle = Math.toRadians(98 - 150 * f);
                var pass = rest.copy().body(27, (-30 + 68 * f) * side, 0).face(12, 18);
                pass.hand(side, Math.sin(angle) * SWEEP_REACH * side, 1.35, -Math.cos(angle) * SWEEP_REACH, .1, 8);
                yield tick < SWEEP_START ? play(tick, key(0, rest), key(20, back), key(SWEEP_START, pass)) : play(tick, key(SWEEP_END + 3, pass), key(act.ticks, rest));
            }
            case HURL -> {
                var dig = rest.copy().body(30, 6 * side, 0).face(14, 0);
                dig.hand(side, 4.4 * side, 1.6, -4.2, .2, 0);
                var grab = dig.copy();
                grab.hand(side).curl = .7;
                var high = rest.copy().body(-13, -22 * side, 0).face(-6, 14);
                high.hand(side, 3.8 * side, 12.4, 2.4, .7, 0);
                var thrown = rest.copy().body(22, 22 * side, 0).face(4, 26);
                thrown.hand(side, 1.2 * side, 9.3, -7.4, .15, 0);
                yield play(tick, key(0, rest), key(13, dig), key(HURL_GRAB, grab), key(31, high), key(37, high), hit(HURL_THROW + 1, thrown), key(act.ticks, rest));
            }
            case QUAKE -> {
                var raised = rest.copy().body(-16, 0, 0).face(-16, 30).both(2.2, 13.1, .9, 1, 0);
                var down = rest.copy().body(30, 0, 0).face(20, 10).both(2.1, 1.5, -5.6, 1, 0);
                var stuck = down.copy().body(27, 0, 0);
                yield play(tick, key(0, rest), key(21, raised), key(28, raised), hit(QUAKE_HIT, down), key(56, stuck), key(QUAKE_FREE, stuck), key(act.ticks, rest));
            }
            case ROAR -> play(tick, key(0, rest), key(11, gather(rest)), burst(17, roar(rest, tick)), key(44, roar(rest, tick)), key(act.ticks, rest));
            case STAGGER -> play(tick, key(0, rest), burst(6, rest.copy().body(-18, 10 * side, 0).face(-28, 26).both(6.6, 6.2, -1, .3, 0)), key(16, rest.copy().body(-12, 6 * side, 0).face(-14, 14).both(6.2, 5.4, -1.6, .4, 0)), key(act.ticks, rest));
            case DAZE -> {
                var down = rest.copy().body(27 + breath, 0, 0).face(34, 16).both(4.2, 1.45, -5, .15, 62);
                down.twist = Math.sin(tick * .16) * 5;
                yield play(tick, key(0, rest), burst(5, rest.copy().body(-20, 0, 0).face(-38, 30).both(6.4, 7, -1, .2, 0)), hit(15, down), key(66, down), key(act.ticks, rest));
            }
            case KNOCKOUT -> {
                var down = rest.copy().body(46 + breath * 1.4, 0, 0).face(36, 18).open(1).both(4.6, 1.2, -5.6, .3, 40);
                yield play(tick, key(0, rest), burst(9, rest.copy().body(-16, 0, 0).face(-34, 30).both(6, 6, -1, .3, 0)), hit(KNOCKOUT_DOWN, down), key(act.ticks, down));
            }
            case RISE -> play(tick, key(0, rest.copy().body(46, 0, 0).face(36, 18).open(1).both(4.6, 1.2, -5.6, .3, 40)), key(24, rest.copy().body(-12, 0, 0).face(-14, 8).both(6.6, 7.4, -1.8, .2, 0)), key(act.ticks, rest));
            case DEATH -> {
                var cry = rest.copy().body(-20, Math.sin(tick * 1.3) * 3, 0).face(-36, 38).open(1).both(6.8, 7.6, -1, .1, 0);
                var fallen = rest.copy().body(60, 0, 0).face(38, 30).open(1).both(5, 1.4, -6.4, .3, 60);
                yield play(tick, key(0, rest), burst(12, cry), key(44, cry), hit(62, fallen), key(70, fallen), key(act.ticks, fallen.copy().body(70, 6, 13)));
            }
        };
    }

    private static ColossusPose gather(ColossusPose rest) { return rest.copy().body(-13, 0, 0).face(22, 0).both(4.4, 5, -3.2, 1, 0); }
    private static ColossusPose roar(ColossusPose rest, double tick) {
        return rest.copy().body(13 + Math.sin(tick * 1.9) * .8, 0, 0).face(-26 + Math.sin(tick * 2.3) * 1.5, 34).both(7.6, 6.4, -2.6, 1, 0);
    }

    /** One hand breaks out, then the other, and between them they haul the rest up. */
    private static ColossusPose emerge(double tick, ColossusPose rest) {
        var under = rest.copy().body(30, 0, 14).face(34, 0).both(3.3, -3.6, -2.6, .2, 0);
        var first = under.copy().hand(1, 3.2, 6.1, -3, 0, 0);
        var held = under.copy().hand(1, 3.7, 1.45, -4.6, .15, 62);
        var second = held.copy().hand(-1, -3.3, 5.8, -3, 0, 0);
        var both = held.copy().hand(-1, -3.8, 1.45, -4.4, .15, 62);
        var up = both.copy().body(34, 0, 0).face(40, 0);
        return play(tick, key(28, under), burst(35, first), key(39, first), hit(45, held), key(55, held), burst(61, second), key(64, second), hit(70, both), key(76, both),
                key(116, up), key(121, up), key(133, gather(rest)), burst(139, roar(rest, tick)), key(166, roar(rest, tick)), key(180, rest));
    }

    /** A far blow needs the whole trunk behind it. */
    private static double leanFor(double aim) { return Mth.clamp(4 + (aim - 3.5) * 5.8, 4, 40); }

    /** Takes a point of the upright trunk to where the trunk has it now. */
    public Vec3 trunk(double x, double y, double z) {
        double l = Math.toRadians(lean), t = Math.toRadians(twist);
        double up = y * Math.cos(l) + z * Math.sin(l), back = z * Math.cos(l) - y * Math.sin(l);
        return new Vec3(x * Math.cos(t) + back * Math.sin(t), up - sink, back * Math.cos(t) - x * Math.sin(t));
    }

    private Vec3 shoulder(int side) {
        Vec3 shoulder = trunk(side * SHOULDER_X, SHOULDER_Y, 0);
        return sink > 0 ? new Vec3(shoulder.x, Math.max(BURIED, shoulder.y), shoulder.z) : shoulder;
    }

    public Arm arm(int side) {
        Vec3 shoulder = shoulder(side);
        Vec3 way = hand(side).wrist.subtract(shoulder);
        double far = Mth.clamp(way.length(), .6, UPPER + FORE - .03);
        Vec3 dir = way.lengthSqr() < 1.0E-6 ? new Vec3(0, -1, 0) : way.normalize();
        Vec3 pole = new Vec3(side * .9, .15, .8);
        Vec3 out = pole.subtract(dir.scale(pole.dot(dir))).normalize();
        double along = (UPPER * UPPER - FORE * FORE + far * far) / (2 * far), off = Math.sqrt(Math.max(0, UPPER * UPPER - along * along));
        Vec3 elbow = shoulder.add(dir.scale(along)).add(out.scale(off)), wrist = shoulder.add(dir.scale(far));
        // The upper arm hangs down its own y axis and the elbow turns about its x axis.
        Vec3 u = shoulder.subtract(elbow).normalize(), h = out.cross(dir).normalize(), b = h.cross(u);
        Vec3 fore = wrist.subtract(elbow).normalize();
        return new Arm(shoulder, elbow, wrist, Math.atan2(u.z, b.z), Math.asin(Mth.clamp(-h.z, -1, 1)), Math.atan2(h.y, h.x), Math.atan2(-fore.dot(b), -fore.dot(u)));
    }

    /** Stuck in the sand, and so within reach of a sword. */
    static boolean stuck(Act act, double tick, int side, int blow) {
        return switch (act) {
            case SLAM -> side == blow && tick >= SLAM_HIT && tick < SLAM_FREE;
            case QUAKE -> tick >= QUAKE_HIT && tick < QUAKE_FREE;
            case DAZE -> tick >= 15 && tick < 66;
            default -> false;
        };
    }
}
