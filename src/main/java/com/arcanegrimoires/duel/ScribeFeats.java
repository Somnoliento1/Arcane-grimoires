package com.arcanegrimoires.duel;

import com.arcanegrimoires.duel.DuelCue.Shape;
import com.arcanegrimoires.duel.ScribeMoves.Pose;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The other trial of each phase. Each one asks for something different: to strike back, to lure, to look and to carry. */
public final class ScribeFeats {
    private ScribeFeats() {}

    /** Her bar says what has to be done and how much of it is done already. */
    private static void count(ScribeEntity self, String name, int done, int of) {
        self.banner(Component.translatable("scribe.arcane_grimoires." + name + "_count", done, of).withStyle(ChatFormatting.GOLD));
    }

    /** The next one of those who fight her, or the closest one when that one has left. */
    private static ServerPlayer next(List<ServerPlayer> foes, int turn) { return foes.get(Math.floorMod(turn, foes.size())); }

    // ---------- the common ones: strike back ----------

    /** How many times she has to get her own magic back, and how many times it may burst on somebody. */
    public static final int RETURNS = 5;
    static final int DROPS = 3;

    /** How fast the ball comes, in blocks for each tick, after it has been returned that many times. */
    static double pace(int returns) { return .40 + .075 * returns; }

    /** She throws her magic, and whoever strikes it sends it back. She does the same, each time with another grimoire and faster. */
    static final class Rally extends ScribeTrial {
        /** When her arm lets it go, and how long it waits next to somebody before it bursts: what they see is a little late. */
        private static final int THROWS = 8, MERCY = 4, FIRST = 34, AGAIN = 30;
        private static final double CLOSE = 5, APART = 9;
        private ScribeEchoEntity orb;
        private ServerPlayer foe;
        private int returned, dropped, turn, throwAt = FIRST, flown, waited, lastly = -1, swung = -1;
        private Vec3 way = Vec3.ZERO;

        Rally(ScribeEntity self) { super(self); }

        @Override Pose pose() { return Pose.RALLY; }
        @Override String name() { return "rally"; }

        private Vec3 hand() { return self.position().add(0, 2.5, 0).add(self.aim().scale(.5)); }
        private static Vec3 heart(ServerPlayer foe) { return foe.position().add(0, .95, 0); }

        @Override
        void step(List<ServerPlayer> foes) {
            if (foe == null || !foes.contains(foe)) { foe = closest(foes, self.position()); }
            self.regard(foe.position());
            if (tick == 0) { count(self, name(), 0, RETURNS); }
            if (lastly >= 0) { if (tick - lastly == 66) { lost(); } return; }
            if (orb == null) {
                if (tick < throwAt - 20) { return; }
                keepAway();
                orb = ScribeEchoEntity.make(self, this, ScribeEchoEntity.ORB + returned % 3, hand());
                self.with(returned % 3).sound(SoundEvents.BEACON_POWER_SELECT, hand(), 1.3F, 1.5F);
            }
            if (orb.state() == ScribeEchoEntity.HELD) {
                Vec3 at = hand();
                orb.setPos(at.x, at.y - .55, at.z);
                if (tick == throwAt - THROWS) { self.gesture(Pose.SERVE); }
                if (tick >= throwAt) { loose(); }
                return;
            }
            flown++;
            Vec3 at = orb.position().add(0, .55, 0), goal = orb.state() == ScribeEchoEntity.COMING ? heart(foe) : self.position().add(0, 1.6, 0), left = goal.subtract(at);
            double speed = pace(returned) * (orb.state() == ScribeEchoEntity.COMING ? 1 : 1.35);
            if (orb.state() == ScribeEchoEntity.LEAVING && swung < 0 && returned < RETURNS && left.length() <= speed * THROWS) { swung = tick; self.gesture(Pose.SERVE); }
            if (left.length() > Math.max(.9, speed)) {
                // It opens a little before it comes, but never so much that it could go round somebody.
                way = way.lerp(left.normalize(), Math.min(1, .16 + flown * .02)).normalize();
                Vec3 to = at.add(way.scale(speed));
                orb.setPos(to.x, to.y - .55, to.z);
                return;
            }
            if (orb.state() == ScribeEchoEntity.COMING) { if (++waited > MERCY) { drop(foes); } return; }
            if (returned >= RETURNS) {
                self.with(orb.element()).shatter(at, 2.4);
                self.wound(38);
                won();
                return;
            }
            if (tick - swung < THROWS) { return; }
            orb.become(ScribeEchoEntity.ORB + returned % 3);
            keepAway();
            foe = next(foes, ++turn);
            loose();
        }

        /** With somebody on top of her there would be no time to answer. */
        private void keepAway() {
            if (DuelMagic.flat(self.position(), foe.position()) >= CLOSE) { return; }
            Vec3 out = self.home().subtract(foe.position()).multiply(1, 0, 1);
            out = out.lengthSqr() < 1 ? self.aim().scale(-1) : out.normalize();
            for (float side : new float[]{0, .7F, -.7F, 1.5F, -1.5F}) { if (self.own().blink(self, self.inside(foe.position().add(out.yRot(side).scale(APART))))) { break; } }
            self.regard(foe.position());
        }

        private void loose() {
            DuelMagic magic = self.with(orb.element());
            Vec3 from = hand();
            orb.setPos(from.x, from.y - .55, from.z);
            orb.turn(ScribeEchoEntity.COMING);
            way = heart(foe).subtract(from).normalize().yRot((turn % 2 == 0 ? 1 : -1) * (returned == 0 ? .15F : .55F));
            flown = waited = 0;
            swung = -1;
            magic.sound(magic.voice(), from, 1.8F, .9F + .1F * returned);
            // From the third one on the floor does not let anybody stand still either.
            if (returned >= 2) { self.with((returned + 1) % 3).circle(foe.position(), 2, 26, 6); }
        }

        @Override
        void touched(ScribeEchoEntity echo) {
            if (echo != orb || orb.state() != ScribeEchoEntity.COMING || lastly >= 0) { return; }
            returned++;
            orb.turn(ScribeEchoEntity.LEAVING);
            way = self.position().add(0, 1.6, 0).subtract(orb.position()).normalize();
            flown = 0;
            self.own().cue(Shape.SHATTER, orb.position().add(0, .55, 0), orb.position(), 1.2, 0, 0, 10);
            self.own().sound(SoundEvents.PLAYER_ATTACK_CRIT, orb.position(), 1.6F, .8F);
            self.own().sound(SoundEvents.NOTE_BLOCK_BELL.value(), orb.position(), 1.6F, .7F + .16F * returned);
            count(self, name(), returned, RETURNS);
        }

        /** Nobody struck it, and it bursts. */
        private void drop(List<ServerPlayer> foes) {
            int book = orb.element();
            DuelMagic magic = self.with(book);
            Vec3 at = orb.position();
            magic.cue(Shape.CIRCLE, magic.ground(at), at, 2, 0, 0, 16);
            magic.sound(magic.landing(), at, 1.6F, .9F);
            magic.strike(foe, 9, self.position());
            orb.discard();
            orb = null;
            throwAt = tick + AGAIN;
            foe = next(foes, ++turn);
            if (++dropped < DROPS) { return; }
            lastly = tick;
            self.gesture(Pose.SERVE);
            for (ServerPlayer each : foes) {
                double first = self.getRandom().nextDouble() * Math.TAU;
                for (int i = 0; i < 6; i++) { self.with(i % 3).circle(i == 0 ? each.position() : around(each.position(), 3.6, first + Math.TAU * i / 5), 2.1, 22 + i * 5, 8); }
            }
        }

        @Override
        void close() {
            super.close();
            self.banner(null);
            if (orb != null) { orb.discard(); }
        }
    }

    // ---------- the rare ones: lure ----------

    public static final int ROOTS = 3, CHARRED = 2;
    /** How far her lightning reaches from where it lands, and how far the roots are from her. */
    static final double BOLT = 2.2, ROOT_AWAY = 7.5, ROOT_WIDE = .8;
    public static final double DOME = 3.3;

    /** A dome of water that three roots feed covers her. Only her own lightning burns them, and it falls wherever somebody stands. */
    static final class Rods extends ScribeTrial {
        static final int GROW = 22, BEAT = 48, FOLLOWS = 24, FALLS = 13, LONGEST = 30 * 20;
        private final ScribeEchoEntity[] roots = new ScribeEchoEntity[ROOTS];
        /** Where each bolt is going to land, and when. */
        private record Bolt(Vec3 at, int when) {}
        private final List<Bolt> bolts = new ArrayList<>();
        private double turn;
        private int lastly = -1;

        Rods(ScribeEntity self) { super(self); }

        @Override Pose pose() { return Pose.SHELL; }
        @Override String name() { return "rods"; }

        private int burnt() { int burnt = 0; for (var root : roots) { if (root != null && root.state() >= CHARRED) { burnt++; } } return burnt; }

        @Override
        void step(List<ServerPlayer> foes) {
            self.regard(closest(foes, self.position()).position());
            if (tick == 0) { turn = self.getRandom().nextDouble() * Math.TAU; count(self, name(), 0, ROOTS); self.with(0).sound(SoundEvents.AMBIENT_UNDERWATER_ENTER, self.position(), 2, .7F); }
            if (tick == GROW) {
                for (int i = 0; i < ROOTS; i++) {
                    Vec3 at = self.with(2).ground(around(self.position(), ROOT_AWAY, turn + Math.TAU * i / ROOTS));
                    roots[i] = ScribeEchoEntity.make(self, this, ScribeEchoEntity.ROOT, at);
                    roots[i].look(self.position());
                    self.with(2).circle(at, 1.9, 1, 6);
                }
            }
            if (tick < GROW) { return; }
            if (lastly >= 0) { if (tick - lastly == 84) { lost(); } return; }
            for (var bolt : List.copyOf(bolts)) { if (tick >= bolt.when) { bolts.remove(bolt); land(bolt.at); if (over()) { return; } } }
            if (tick >= LONGEST) { together(); return; }
            int beat = (tick - GROW - 16) % BEAT;
            if (tick - GROW < 16 || tick > LONGEST - BEAT) { return; }
            if (beat == 0) { for (ServerPlayer foe : foes) { self.with(1).cue(Shape.TRACK, foe.position(), new Vec3(foe.getId(), 0, 0), BOLT, 0, FOLLOWS, 1); self.with(1).sound(SoundEvents.BEACON_AMBIENT, foe.position(), 1.6F, 1.9F); } }
            // It stops following them, and there is just enough time to leave.
            if (beat == FOLLOWS) { for (ServerPlayer foe : foes) { Vec3 at = self.with(1).ground(foe.position()); self.with(1).circle(at, BOLT, FALLS, 9); bolts.add(new Bolt(at, tick + FALLS)); } }
            int round = (tick - GROW - 16) / BEAT;
            if (beat == 30 && round % 2 == 1) { self.with(0).wave(self.position(), 15, 14, 6); }
            // The roots defend themselves: nobody can wait next to them.
            if (beat == 2 && round >= 2 && round % 2 == 0) { for (var root : roots) { if (root.state() < CHARRED) { self.with(2).circle(root.position(), 3, 20, 7); } } }
        }

        private void land(Vec3 at) {
            for (var root : roots) {
                if (root.state() >= CHARRED || DuelMagic.flat(root.position(), at) > BOLT + ROOT_WIDE) { continue; }
                root.turn(root.state() + 1);
                self.with(1).sound(SoundEvents.LIGHTNING_BOLT_IMPACT, root.position(), 1.6F, 1.2F);
                self.with(2).shatter(root.position().add(0, 1.4, 0), root.state() >= CHARRED ? 2.2 : 1.3);
                count(self, name(), burnt(), ROOTS);
            }
            if (burnt() < ROOTS) { return; }
            self.with(0).shatter(self.position().add(0, 1.6, 0), DOME);
            self.with(0).sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, self.position(), 2, .7F);
            self.with(1).cue(Shape.CIRCLE, self.position(), self.position(), BOLT, 0, 0, 16);
            self.with(1).sound(SoundEvents.TRIDENT_THUNDER.value(), self.position(), 2, 1);
            self.wound(38);
            won();
        }

        /** The dome could not hold any more water. */
        private void together() {
            lastly = tick;
            self.gesture(Pose.TIDE);
            self.with(0).circle(self.position(), DOME + .6, 24, 10);
            for (int i = 0; i < 3; i++) { self.with(0).wave(self.position(), 17, 24 + i * 15, 8); }
            for (var root : roots) { if (root.state() < CHARRED) { self.with(2).circle(root.position(), 3.4, 30, 8); } }
        }

        @Override
        void close() {
            super.close();
            self.banner(null);
            for (var root : roots) { if (root != null) { if (root.state() < CHARRED) { self.with(2).shatter(root.position().add(0, 1, 0), 1.2); } root.discard(); } }
        }
    }

    // ---------- the epic ones: look ----------

    public static final int CHARGES = 6, PARRIES = 4;
    /** How far to the side of somebody's look she may be: 40 degrees. */
    private static final double SEEN = Math.cos(Math.toRadians(40));

    /** Whether somebody who looks that way has her in front. */
    static boolean faces(Vec3 look, Vec3 from, Vec3 her) {
        Vec3 flat = look.multiply(1, 0, 1), way = her.subtract(from).multiply(1, 0, 1);
        // Whoever looks at their own feet or straight up is not looking at her.
        return way.lengthSqr() > .01 && flat.length() > .35 && flat.normalize().dot(way.normalize()) >= SEEN;
    }

    /** How long there is from the moment when she appears until her sword arrives. */
    static int warning(int charge) { return Math.max(28, 42 - charge * 3); }

    /** In the dark she charges from where nobody is looking. Her sword stops when they look at her. From the third one on a shadow without a sword comes too. */
    static final class Ambush extends ScribeTrial {
        private static final int COME = 30, LUNGE = 20, LEAPS = 6, GOES = 13, BETWEEN = 12;
        private static final double AWAY = 9, REACH = 15;
        private Vec3 middle, from = Vec3.ZERO;
        private ServerPlayer foe;
        private ScribeEchoEntity decoy;
        private int charge = -1, began = COME, parried, struck, lastly = -1;

        Ambush(ScribeEntity self) { super(self); }

        @Override Pose pose() { return Pose.LURK; }
        @Override String name() { return "ambush"; }
        @Override boolean athome() { return false; }

        @Override
        void step(List<ServerPlayer> foes) {
            if (tick == 0) {
                middle = self.inside(closest(foes, self.position()).position(), 4);
                self.own().cue(Shape.NIGHT, self.own().ground(middle), middle, REACH, 0, 20, COME + CHARGES * 72 + 120);
                count(self, name(), 0, PARRIES);
            }
            if (tick < COME) { self.regard(middle); return; }
            if (lastly >= 0) { if (tick - lastly == 50) { lost(); } return; }
            int at = tick - began, wait = warning(Math.max(0, charge));
            if (charge < 0 || at == wait + GOES + BETWEEN) {
                if (charge < 0) { vanish(); }
                charge++;
                began = tick;
                foe = next(foes, charge);
                appear();
                return;
            }
            if (!foes.contains(foe)) { foe = closest(foes, self.position()); }
            if (at < wait) {
                self.regard(foe.position());
                if (decoy != null) { decoy.look(foe.position()); }
                if (at == wait - LUNGE) { self.gesture(Pose.LUNGE); }
                if (at == wait - LEAPS) { self.with(1).sound(SoundEvents.BREEZE_JUMP, self.position(), 2, 1.1F); from = self.position(); }
                if (at >= wait - LEAPS) {
                    double part = (at - wait + LEAPS + 1) / (double) LEAPS;
                    Vec3 stop = foe.position().add(from.subtract(foe.position()).multiply(1, 0, 1).normalize().scale(1.5));
                    self.walk(from.lerp(stop, part * part));
                }
                return;
            }
            if (at == wait) { meet(foes); return; }
            if (at == wait + GOES && !over()) { vanish(); }
        }

        private void vanish() {
            self.with(2).cue(Shape.BLINK, self.position(), self.position(), 1, 0, 0, 14);
            self.with(2).sound(SoundEvents.SOUL_ESCAPE.value(), self.position(), 1.6F, .8F);
            self.setInvisible(true);
        }

        /** Somewhere that they are not looking at. */
        private void appear() {
            Vec3 look = foe.getViewVector(1).multiply(1, 0, 1);
            look = look.lengthSqr() < .01 ? self.aim() : look.normalize();
            int side = self.getRandom().nextBoolean() ? 1 : -1;
            Vec3 place = place(look, side);
            self.setPos(place.x, place.y, place.z);
            self.regard(foe.position());
            self.setInvisible(false);
            self.gesture(Pose.LURK);
            int wait = warning(charge);
            self.with(1).cue(Shape.LINE, self.with(1).ground(place), self.with(1).ground(place.lerp(foe.position(), .84)), .9, 0, wait, 5);
            self.with(1).sound(SoundEvents.AMETHYST_CLUSTER_BREAK, place, 2.2F, .7F);
            self.with(1).sound(SoundEvents.TRIDENT_RETURN, place, 2.2F, .8F);
            if (charge < 2) { return; }
            Vec3 other = place(look, -side);
            decoy = ScribeEchoEntity.make(self, this, ScribeEchoEntity.SHADE, other);
            decoy.look(foe.position());
            self.with(2).cue(Shape.LINE, self.with(2).ground(other), self.with(2).ground(other.lerp(foe.position(), .84)), .9, 0, wait, 5);
            self.with(2).sound(SoundEvents.SCULK_CLICKING, other, 2, .8F);
        }

        private Vec3 place(Vec3 look, int side) {
            for (int attempt = 0; attempt < 8; attempt++) {
                Vec3 at = foe.position().add(look.yRot((float) Math.toRadians(side * (85 + self.getRandom().nextInt(80)))).scale(AWAY)), floor = self.own().standing(self, at);
                if (floor != null && Math.abs(floor.y - foe.getY()) < 3) { return floor; }
            }
            return self.own().ground(foe.position().subtract(look.scale(4)));
        }

        /** Her sword arrives. */
        private void meet(List<ServerPlayer> foes) {
            Vec3 between = self.position().lerp(foe.position(), .5).add(0, 1.2, 0), way = self.position().subtract(foe.position()).multiply(1, 0, 1).normalize();
            if (decoy != null) { self.with(2).cue(Shape.BLINK, decoy.position(), decoy.position(), 1, 0, 0, 14); decoy.discard(); decoy = null; }
            if (faces(foe.getViewVector(1), foe.position(), from)) {
                parried++;
                self.with(1).shatter(between, 1.6);
                self.own().sound(SoundEvents.SHIELD_BLOCK, between, 2, .8F);
                self.own().sound(SoundEvents.ANVIL_LAND, between, .9F, 1.7F);
                self.gesture(Pose.PARRIED);
                self.walk(foe.position().add(way.scale(4)));
                count(self, name(), parried, PARRIES);
                if (parried >= PARRIES) { self.wound(34); won(); }
                return;
            }
            struck++;
            self.with(1).strike(foe, 10, from);
            self.with(1).sound(SoundEvents.PLAYER_ATTACK_SWEEP, between, 2, .7F);
            self.walk(foe.position().subtract(way.scale(3.5)));
            if (struck <= CHARGES - PARRIES) { return; }
            // She no longer needs the dark.
            lastly = tick;
            self.gesture(Pose.LUNGE);
            for (ServerPlayer each : foes) {
                double turn = self.getRandom().nextDouble() * Math.PI;
                for (int i = 0; i < 4; i++) { Vec3 cut = around(Vec3.ZERO, 9, turn + Math.PI * i / 4); self.with(1).line(each.position().subtract(cut), each.position().add(cut), .8, 24 + i * 3, 9); }
            }
        }

        @Override
        void close() {
            super.close();
            self.banner(null);
            self.setInvisible(false);
            if (decoy != null) { decoy.discard(); }
            if (middle != null) { self.own().cue(Shape.NIGHT, self.own().ground(middle), middle, REACH, 1, 0, 24); }
        }
    }

    // ---------- the legendary ones: carry ----------

    public static final int MEALS = 5;
    /** How close to the middle somebody has to bring a star, and how far the hole drags. */
    public static final double MOUTH = 3.4, DRAG = 15;
    /** How long it takes for the hole to close, in ticks, and how high over the floor it is. */
    public static final int CLOSES = 27 * 20;
    public static final double HOLE_HIGH = 4.9;

    /** How much it drags at each tick. Each player drags themselves: see ScribeTrials. */
    public static double drag(int eaten) { return .016 + .004 * eaten; }

    /** She holds a hole over her head that drags everything. It can only be undone by feeding it more stars than it can take. */
    static final class Hole extends ScribeTrial {
        private static final int OPENS = 30, AT_ONCE = 3, SWALLOW = 9;
        /** Ticks the hole takes to come down on everybody when it is still hungry. */
        private static final int FALL = 34;
        private final List<ScribeEchoEntity> stars = new ArrayList<>();
        private final List<ServerPlayer> carriers = new ArrayList<>();
        private final List<Integer> eaten = new ArrayList<>();
        private ScribeEchoEntity hole;
        private Vec3 middle;
        private int fed, lastly = -1;

        Hole(ScribeEntity self) { super(self); }

        @Override Pose pose() { return Pose.HOLE; }
        @Override String name() { return "hole"; }
        @Override boolean athome() { return false; }

        @Override
        void step(List<ServerPlayer> foes) {
            if (tick == 0) {
                self.own().blink(self, self.inside(self.position(), 11));
                middle = self.position();
                count(self, name(), 0, MEALS);
            }
            self.regard(closest(foes, middle).position());
            if (tick < OPENS - 14) { return; }
            if (hole == null) {
                hole = ScribeEchoEntity.make(self, this, ScribeEchoEntity.HOLE, middle.add(0, HOLE_HIGH, 0));
                self.with(2).sound(SoundEvents.END_PORTAL_SPAWN, middle, .8F, .6F);
                return;
            }
            if (tick < OPENS) { return; }
            if (tick == OPENS) { self.with(2).cue(Shape.PULL, middle, middle, DRAG, 0, 0, CLOSES - OPENS + 34); self.with(2).zone(middle, 1.9, 16, CLOSES - OPENS, 4); }
            if (lastly >= 0) {
                int since = tick - lastly;
                if (since > FALL - 12 && since <= FALL) { hole.setPos(middle.x, Mth.lerp(Math.pow((since - FALL + 12) / 12.0, 2), middle.y + HOLE_HIGH, middle.y + 1), middle.z); }
                if (since == FALL + 2) {
                    self.with(2).shatter(middle.add(0, 1, 0), 6);
                    hole.discard();
                    for (var star : stars) { star.discard(); }
                }
                if (since == 80) { lost(); }
                return;
            }
            if (tick >= CLOSES) { together(); return; }
            while (stars.size() < AT_ONCE) { grow(); }
            carry(foes);
            if (over()) { return; }
            int age = tick - OPENS;
            if (CLOSES - tick <= 100 && tick % 20 == 0) { self.with(1).sound(SoundEvents.BELL_BLOCK, middle, 2, 1.2F + (100 - CLOSES + tick) * .004F); }
            if (age % 76 == 56) { foes.forEach(foe -> self.with(0).circle(foe.position(), 2.1, 22, 8)); }
            if (age % 130 == 90) { self.with(2).orbits(middle, 4, 14, 3, self.getRandom().nextDouble() * Math.TAU, self.getRandom().nextBoolean() ? .04 : -.04, 16, 66, 8); }
        }

        /** A star falls somewhere far from the hole and from the others. */
        private void grow() {
            Vec3 best = null;
            double most = -1;
            for (int attempt = 0; attempt < 12; attempt++) {
                Vec3 at = self.with(0).ground(around(middle, 8.5 + self.getRandom().nextDouble() * 3, self.getRandom().nextDouble() * Math.TAU));
                double near = stars.stream().mapToDouble(star -> DuelMagic.flat(star.position(), at)).min().orElse(20) - Math.abs(at.y - middle.y) * 4;
                if (near > most) { most = near; best = at; }
            }
            stars.add(ScribeEchoEntity.make(self, this, ScribeEchoEntity.STAR, best));
            carriers.add(null);
            eaten.add(0);
            self.with(0).sound(SoundEvents.AMETHYST_BLOCK_CHIME, best, 1.8F, 1.4F);
        }

        private void carry(List<ServerPlayer> foes) {
            for (int i = 0; i < stars.size(); i++) {
                ScribeEchoEntity star = stars.get(i);
                ServerPlayer foe = carriers.get(i);
                if (star.state() == ScribeEchoEntity.SWALLOWED) {
                    Vec3 at = star.position().lerp(hole.position(), .34);
                    star.setPos(at.x, at.y, at.z);
                    eaten.set(i, eaten.get(i) + 1);
                    if (eaten.get(i) < SWALLOW) { continue; }
                    star.discard();
                    stars.remove(i);
                    carriers.remove(i);
                    eaten.remove(i--);
                    if (swallow()) { return; }
                    continue;
                }
                if (foe == null) {
                    if (star.tickCount < 12) { continue; }
                    for (ServerPlayer each : foes) {
                        if (carriers.contains(each) || DuelMagic.flat(each.position(), star.position()) > 1.5 || Math.abs(each.getY() - star.getY()) > 2.5) { continue; }
                        carriers.set(i, each);
                        star.turn(ScribeEchoEntity.CARRIED);
                        self.with(0).sound(SoundEvents.EXPERIENCE_ORB_PICKUP, each.position(), 1.4F, .8F);
                        break;
                    }
                    continue;
                }
                // A blow makes them let go of it.
                if (!foes.contains(foe) || foe.hurtTime > 0 && foe.hurtTime == foe.hurtDuration - 1) {
                    Vec3 at = self.with(0).ground(around(foe.position(), 3, self.getRandom().nextDouble() * Math.TAU));
                    if (DuelMagic.flat(at, middle) < 5) { at = self.with(0).ground(middle.add(at.subtract(middle).multiply(1, 0, 1).add(.01, 0, 0).normalize().scale(5.5))); }
                    star.setPos(at.x, at.y, at.z);
                    star.turn(ScribeEchoEntity.LOOSE);
                    carriers.set(i, null);
                    self.with(0).sound(SoundEvents.AMETHYST_CLUSTER_BREAK, at, 1.4F, 1.2F);
                    continue;
                }
                star.setPos(foe.getX(), foe.getY() + foe.getBbHeight() + .35, foe.getZ());
                if (DuelMagic.flat(foe.position(), middle) <= MOUTH) {
                    star.turn(ScribeEchoEntity.SWALLOWED);
                    carriers.set(i, null);
                    self.with(0).sound(SoundEvents.ENDER_EYE_LAUNCH, foe.position(), 1.6F, 1.3F);
                }
            }
        }

        private boolean swallow() {
            hole.turn(++fed);
            hole.cast();
            count(self, name(), fed, MEALS);
            self.with(2).sound(SoundEvents.WARDEN_SONIC_CHARGE, hole.position(), 1.8F, .7F + .15F * fed);
            self.with(0).sound(SoundEvents.NOTE_BLOCK_BELL.value(), hole.position(), 1.8F, .7F + .16F * fed);
            if (fed < MEALS) { return false; }
            self.with(2).shatter(hole.position(), 4.5);
            self.with(0).shatter(hole.position(), 3);
            self.own().sound(SoundEvents.GENERIC_EXPLODE.value(), hole.position(), 3, .7F);
            self.wound(42);
            won();
            return true;
        }

        /** It was still hungry. */
        private void together() {
            lastly = tick;
            self.gesture(Pose.TIDE);
            self.with(2).circle(middle, 7, FALL, 17);
            for (int i = 0; i < 2; i++) { self.with(2).wave(middle, 17, 36 + i * 15, 9); }
        }

        @Override
        void close() {
            super.close();
            self.banner(null);
            if (hole != null) { hole.discard(); }
            for (var star : stars) { star.discard(); }
            for (DuelMagic magic : new DuelMagic[]{self.with(0), self.with(2)}) { magic.hush(); }
            if (middle != null) { self.with(2).cue(Shape.PULL, middle, middle, .1, 1, 0, 1); }
        }
    }
}
