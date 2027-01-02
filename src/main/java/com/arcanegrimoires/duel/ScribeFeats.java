package com.arcanegrimoires.duel;

import com.arcanegrimoires.duel.DuelCue.Shape;
import com.arcanegrimoires.duel.ScribeMoves.Pose;
import com.arcanegrimoires.magic.ChannelTrial;
import com.arcanegrimoires.magic.MagicRuntime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

/** The other trial of each phase: in all of them she confronts whoever fights her, face to face, and the four keys decide it. */
public final class ScribeFeats {
    private ScribeFeats() {}

    /** The next one of those who fight her. */
    private static ServerPlayer next(List<ServerPlayer> foes, int turn) { return foes.get(Math.floorMod(turn, foes.size())); }

    /** The middle of all those who fight her. */
    private static Vec3 amid(List<ServerPlayer> foes) {
        Vec3 sum = Vec3.ZERO;
        for (var foe : foes) { sum = sum.add(foe.position()); }
        return sum.scale(1.0 / foes.size());
    }

    /** How wide the night has to be for none of them to be left out of it. */
    private static double breadth(List<ServerPlayer> foes, Vec3 middle, double least) {
        for (var foe : foes) { least = Math.max(least, Math.min(40, foe.position().distanceTo(middle) + 10)); }
        return least;
    }

    /** How long there is for the four keys of each round, in ticks: less each time. */
    static int window(int[] windows, int round) { return windows[Math.min(round, windows.length - 1)]; }

    // ---------- the common ones: beam against beam ----------

    /** When her beam leaves her hands. */
    public static final int FIRES = 30;
    static final int[] BEAM_WINDOWS = {58, 52, 46, 42, 38};
    /** How much each key moves the place where the beams meet: 1 is her chest, and -1 that of whoever fights her. */
    static final double RIGHT = .1, WRONG = .07, FLAWLESS = .14;

    /** How much she pushes at each tick. */
    static double push(int ticks) { return .0032 + .00001 * ticks; }

    /** Her three grimoires in a single beam, against the one of whoever fights her. */
    static final class Beams extends ScribeClash {
        private static final int SEIZES = 8, SLIDES = 14, LONGEST = 22 * 20, GAP = 7, BURNS = 14;
        private record Place(Vec3 from, Vec3 to) {}
        private final Map<ServerPlayer, Place> places = new HashMap<>();
        private final Map<ServerPlayer, int[]> rounds = new HashMap<>();
        private double balance;
        private int won = -1, lost = -1;

        Beams(ScribeEntity self) { super(self); }

        @Override Pose pose() { return Pose.BEAM; }
        @Override String name() { return "beams"; }

        @Override
        void step(List<ServerPlayer> foes) {
            self.regard(closest(foes, self.position()).position());
            if (tick == 0) { count(50); }
            if (tick < SEIZES) { return; }
            if (tick == SEIZES) { for (var foe : foes) { place(foe); } }
            if (won >= 0) { if (tick - won == BURNS) { overcome(); } return; }
            if (lost >= 0) { if (tick - lost == 6) { overwhelm(); } else if (tick - lost == 44) { lost(); } return; }
            if (tick <= SEIZES + SLIDES) {
                double part = Mth.clamp((tick - SEIZES) / (double) SLIDES, 0, 1);
                grips.forEach((foe, echo) -> echo.setPos(places.get(foe).from.lerp(places.get(foe).to, part * part * (3 - 2 * part))));
            }
            if (grips.isEmpty()) { lost = tick; return; }
            if (tick < FIRES) { return; }
            if (tick == FIRES) {
                for (int i = 0; i < 3; i++) { self.with(i).sound(self.with(i).voice(), self.position(), 2, .7F); }
                self.own().sound(SoundEvents.WARDEN_SONIC_BOOM, self.position(), 1.2F, 1.3F);
                grips.values().forEach(echo -> echo.turn(state()));
            }
            if (tick % 9 == 0) { self.own().sound(SoundEvents.BEACON_AMBIENT, self.position().lerp(closest(foes, self.position()).position(), .5), 2, 1.5F + (float) balance * .4F); }
            balance -= push(tick - FIRES);
            for (var foe : List.copyOf(grips.keySet())) {
                int[] round = rounds.get(foe);
                if (waiting(foe)) {
                    var answer = answer(foe);
                    if (answer == null) { continue; }
                    int missed = ChannelTrial.COUNT - answer.keys().cursor();
                    balance += (answer.right()[0] == ChannelTrial.COUNT ? FLAWLESS : -WRONG * missed) / grips.size();
                    if (answer.right()[0] == ChannelTrial.COUNT) { self.own().sound(SoundEvents.TOTEM_USE, foe.position(), .7F, 1.5F); }
                    round[1] = tick + GAP;
                } else if (tick >= round[1]) { ask(foe, window(BEAM_WINDOWS, round[0]++)); }
            }
            balance = Mth.clamp(balance, -1, 1);
            if (tick % 4 == 0) { count((int) Math.round(50 + balance * 50)); }
            grips.values().forEach(echo -> echo.state(state()));
            if (Math.abs(balance) >= 1 || tick >= FIRES + LONGEST) { decide(balance > 0); }
        }

        /** What the client sees: always over zero once they have met. */
        private int state() { return 1001 + (int) Math.round(balance * 1000); }

        @Override
        void pressed(ServerPlayer foe, boolean right) {
            super.pressed(foe, right);
            balance += (right ? RIGHT : -WRONG) / Math.max(1, grips.size());
        }

        /** In front of her, neither too close nor too far. */
        private void place(ServerPlayer foe) {
            Vec3 off = foe.position().subtract(self.position()).multiply(1, 0, 1), way = off.lengthSqr() < 1 ? self.aim() : off.normalize();
            Vec3 spot = null;
            for (float turn : new float[]{0, .5F, -.5F, 1, -1, 1.7F, -1.7F, 2.6F}) {
                for (double far : new double[]{Mth.clamp(off.length(), 9, 11), 8}) {
                    if (spot == null) { spot = self.own().standing(foe, self.position().add(way.yRot(turn).scale(far))); }
                }
            }
            var echo = seize(foe, ScribeEchoEntity.BEAMS, foe.position());
            places.put(foe, new Place(foe.position(), spot == null ? foe.position() : spot));
            rounds.put(foe, new int[]{0, FIRES + 6});
            self.with(1).sound(SoundEvents.BREEZE_INHALE, echo.position(), 1.5F, .8F);
        }

        private void decide(boolean well) {
            if (well) { won = tick; } else { lost = tick; }
            for (var foe : grips.keySet()) { withdraw(foe); }
            grips.values().forEach(echo -> echo.turn(well ? WON : LOST));
            self.own().sound(SoundEvents.WARDEN_SONIC_BOOM, well ? self.position() : closest(List.copyOf(grips.keySet()), self.position()).position(), 2, well ? 1.1F : .7F);
        }

        /** What she threw comes back, with what was added to it. */
        private void overcome() {
            for (int i = 0; i < 3; i++) { self.with(i).cue(Shape.CIRCLE, self.position(), self.position(), 2.4 + i * .5, 0, 0, 18); }
            self.own().sound(SoundEvents.GENERIC_EXPLODE.value(), self.position(), 2.4F, .7F);
            self.wound(44);
            won();
        }

        private void overwhelm() {
            for (var foe : List.copyOf(grips.keySet())) {
                release(foe);
                for (int i = 0; i < 3; i++) { self.with(i).cue(Shape.CIRCLE, foe.position(), foe.position(), 2.2 + i * .5, 0, 0, 18); }
                self.own().sound(SoundEvents.GENERIC_EXPLODE.value(), foe.position(), 2, .8F);
                self.with(0).strike(foe, 12, self.position());
                self.with(1).shove(foe, foe.position().subtract(self.position()).multiply(1, 0, 1).normalize().scale(.9).add(0, .35, 0));
            }
        }
    }

    // ---------- the rare ones: shut in the water ----------

    /** When the first keys come and when her lightning falls: there are four chances for three bands of thorns. */
    public static final int DROWNS = 42, TRIES = 4, DROWN_GAP = 9, STRIKES = DROWNS + TRIES * (56 + DROWN_GAP) + 4;
    static final int[] DROWN_WINDOWS = {56, 54, 52, 50};
    /** Each band of thorns breaks with four keys, or with twice three. */
    public static final int BANDS = 3, CRACKS = BANDS * 2;

    static int cracked(int right) { return right == ChannelTrial.COUNT ? 2 : right == ChannelTrial.COUNT - 1 ? 1 : 0; }

    /** She lifts each of them in a sphere of water tied with thorns, and gathers her lightning over it. */
    static final class Drown extends ScribeClash {
        private static final int SEIZES = 16, LIFTS = 22, BURSTS = 7, FALLS = 16;
        private static final double HIGH = 2.3;
        private final Map<ServerPlayer, Vec3[]> places = new HashMap<>();
        /** For each of them: tries, when the next one comes, cracks, how many times it has tightened and when it burst. */
        private final Map<ServerPlayer, int[]> shells = new LinkedHashMap<>();
        private int all, escaped, lastly = -1;

        Drown(ScribeEntity self) { super(self); }

        @Override Pose pose() { return Pose.DROWN; }
        @Override String name() { return "drown"; }

        @Override
        void step(List<ServerPlayer> foes) {
            self.regard(closest(foes, self.position()).position());
            if (tick == 0) {
                count(0, BANDS);
                for (var foe : foes) { self.with(0).cue(Shape.PULL, self.with(0).ground(foe.position()), foe.position(), 2.6, 0, 0, SEIZES + 6); }
                self.with(0).sound(SoundEvents.AMBIENT_UNDERWATER_ENTER, self.position(), 2, .7F);
            }
            if (tick < SEIZES) { return; }
            if (tick == SEIZES) { for (var foe : foes) { lift(foe); } }
            if (lastly >= 0) { finish(tick - lastly); return; }
            for (var foe : List.copyOf(grips.keySet())) {
                int[] shell = shells.get(foe);
                var echo = grips.get(foe);
                if (tick <= SEIZES + LIFTS) { Vec3[] way = places.get(foe); double part = (tick - SEIZES) / (double) LIFTS; echo.setPos(way[0].lerp(way[1], part * part * (3 - 2 * part))); }
                if (shell[4] >= 0) { if (tick - shell[4] == BURSTS) { free(foe); } continue; }
                if (waiting(foe)) {
                    var answer = answer(foe);
                    if (answer == null) { continue; }
                    resolve(foe, shell, echo, answer.right()[0]);
                } else if (tick >= shell[1] && shell[0] < TRIES) { ask(foe, window(DROWN_WINDOWS, shell[0]++)); }
            }
            if (tick % 24 == 0) { self.with(1).sound(SoundEvents.TRIDENT_THUNDER.value(), self.position().add(0, 8, 0), .5F + 1.2F * tick / STRIKES, 1.6F); }
            if (grips.isEmpty() || tick >= STRIKES && shells.values().stream().noneMatch(shell -> shell[4] >= 0 && tick - shell[4] < BURSTS) || grips.keySet().stream().allMatch(foe -> shells.get(foe)[0] >= TRIES && !waiting(foe) && shells.get(foe)[4] < 0 && tick >= shells.get(foe)[1])) { fall(); }
        }

        private void lift(ServerPlayer foe) {
            Vec3 off = foe.position().subtract(self.position()).multiply(1, 0, 1), way = off.lengthSqr() < 1 ? self.aim() : off.normalize();
            Vec3 spot = self.own().standing(foe, self.position().add(way.scale(Mth.clamp(off.length(), 5.5, 7))));
            if (spot == null) { spot = self.own().ground(foe.position()); }
            seize(foe, ScribeEchoEntity.BUBBLE, foe.position());
            // Where there is a roof it stays lower.
            double high = HIGH;
            while (high > .3 && !foe.level().noCollision(foe, foe.getBoundingBox().move(spot.subtract(foe.position())).move(0, high, 0).inflate(.4, .3, .4))) { high -= .4; }
            places.put(foe, new Vec3[]{foe.position(), spot.add(0, Math.max(0, high), 0)});
            shells.put(foe, new int[]{0, DROWNS, 0, 0, -1});
            all++;
            self.with(0).sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, foe.position(), 2, .7F);
            self.with(2).sound(SoundEvents.ROOTED_DIRT_BREAK, foe.position(), 1.6F, .6F);
        }

        /** What the client sees: how much of the thorns is cracked, and how many times they have tightened. */
        private static int state(int[] shell) { return shell[2] | shell[3] << 3; }

        private void resolve(ServerPlayer foe, int[] shell, ScribeEchoEntity echo, int right) {
            int cracks = cracked(right);
            shell[1] = tick + DROWN_GAP;
            shell[2] = Math.min(CRACKS, shell[2] + cracks);
            if (cracks == 0) { shell[3]++; self.with(2).strike(foe, 2, echo.position()); self.with(2).sound(SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, echo.position(), 1.6F, .5F); }
            else { self.with(2).sound(SoundEvents.AZALEA_LEAVES_BREAK, echo.position(), 2, .6F); self.with(2).sound(SoundEvents.ITEM_BREAK, echo.position(), 1.2F, .7F); }
            count(shell[2] / 2, BANDS);
            if (shell[2] < CRACKS) { echo.turn(state(shell)); return; }
            shell[4] = tick;
            echo.turn(WON);
            self.with(0).sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, echo.position(), 2, 1.2F);
        }

        private void free(ServerPlayer foe) {
            Vec3 at = grips.get(foe).position().add(0, 1, 0);
            release(foe);
            escaped++;
            foe.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 30, 0, false, false, false));
            self.with(0).shatter(at, 2.4);
            self.with(2).shatter(at, 1.7);
        }

        /** The lightning finds whoever is still inside. */
        private void fall() {
            lastly = tick;
            for (var foe : List.copyOf(grips.keySet())) { grips.get(foe).turn(LOST); }
        }

        private void finish(int since) {
            if (since == 5) {
                for (var foe : List.copyOf(grips.keySet())) {
                    release(foe);
                    Vec3 floor = self.with(1).ground(foe.position());
                    self.with(1).cue(Shape.CIRCLE, floor, floor, 3.2, 0, 0, 16);
                    self.with(0).shatter(foe.position().add(0, 1, 0), 2.4);
                    self.with(1).sound(SoundEvents.LIGHTNING_BOLT_IMPACT, foe.position(), 2.4F, .9F);
                    self.with(1).strike(foe, 14, self.position());
                }
            }
            boolean well = escaped * 2 >= Math.max(1, all);
            if (!well) { if (since == 40) { lost(); } return; }
            // It was already on its way, and there is nobody left in the water but her.
            if (since == FALLS - 12) { self.with(1).cue(Shape.CIRCLE, self.position(), self.position(), 3.4, 0, 12, 16); }
            if (since == FALLS) {
                self.with(1).sound(SoundEvents.LIGHTNING_BOLT_IMPACT, self.position(), 3, .8F);
                self.with(1).sound(SoundEvents.LIGHTNING_BOLT_THUNDER, self.position(), 2, 1);
                self.wound(42);
                won();
            }
        }
    }

    // ---------- the epic ones: sword against seal ----------

    /** How many times her guard has to be broken, and how many charges there are to do it. */
    static final int PARRIES = 3, CHARGES = 6;
    static final int[] GUARD_WINDOWS = {56, 50, 44, 40, 36, 34};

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

    /** In the dark she comes from where nobody looks. Whoever turns round in time stops her sword, and then her guard has to be broken. */
    static final class Ambush extends ScribeClash {
        private static final int COME = 30, LUNGE = 20, LEAPS = 6, GOES = 13, BETWEEN = 12, ASKS = 7, FINALE = 34, CUTS = 15;
        private static final double AWAY = 9, LOCK = 1.75;
        private double reach;
        private Vec3 middle, from = Vec3.ZERO, thrown;
        private ServerPlayer foe;
        private ScribeEchoEntity decoy;
        private int charge = -1, began = COME, parried, struck, lastly = -1;
        /** When her sword was stopped, when that was decided and how; when she has to vanish again. */
        private int locked = -1, decided = -1, outcome, leaves = -1;

        Ambush(ScribeEntity self) { super(self); }

        @Override Pose pose() { return Pose.LURK; }
        @Override String name() { return "ambush"; }
        @Override boolean athome() { return false; }

        @Override
        void step(List<ServerPlayer> foes) {
            if (tick == 0) {
                middle = self.inside(amid(foes), 4);
                reach = breadth(foes, middle, 15);
                self.own().cue(Shape.NIGHT, self.own().ground(middle), middle, reach, 0, 20, COME + CHARGES * 150 + 120);
                count(0, PARRIES);
            }
            if (tick < COME) { self.regard(middle); return; }
            if (lastly >= 0) { if (tick - lastly == 50) { lost(); } return; }
            if (locked >= 0) { clash(foes); return; }
            if (leaves >= 0) {
                if (tick == leaves) { vanish(); }
                if (tick < leaves + BETWEEN) { return; }
            }
            if (charge < 0 || leaves >= 0) {
                if (charge < 0) { vanish(); }
                leaves = -1;
                if (++charge >= CHARGES) { self.setInvisible(false); finish(foes); return; }
                began = tick;
                foe = next(foes, charge);
                appear();
                return;
            }
            if (!foes.contains(foe)) { foe = closest(foes, self.position()); }
            int at = tick - began, wait = warning(charge);
            if (at >= wait) { meet(foes); return; }
            self.regard(foe.position());
            if (decoy != null) { decoy.look(foe.position()); }
            if (at == wait - LUNGE) { self.gesture(Pose.LUNGE); }
            if (at == wait - LEAPS) { self.with(1).sound(SoundEvents.BREEZE_JUMP, self.position(), 2, 1.1F); from = self.position(); }
            if (at >= wait - LEAPS) {
                double part = (at - wait + LEAPS + 1) / (double) LEAPS;
                Vec3 stop = foe.position().add(from.subtract(foe.position()).multiply(1, 0, 1).normalize().scale(LOCK));
                self.walk(from.lerp(stop, part * part));
            }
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

        private Vec3 away() {
            Vec3 way = self.position().subtract(foe.position()).multiply(1, 0, 1);
            return way.lengthSqr() < .01 ? self.aim().scale(-1) : way.normalize();
        }

        private Vec3 between() { return self.position().lerp(foe.position(), .5).add(0, 1.3, 0); }

        /** Her sword arrives. */
        private void meet(List<ServerPlayer> foes) {
            if (decoy != null) { self.with(2).cue(Shape.BLINK, decoy.position(), decoy.position(), 1, 0, 0, 14); decoy.discard(); decoy = null; }
            if (!faces(foe.getViewVector(1), foe.position(), from)) { hit(foes); return; }
            // Something else is holding them: it would not be fair.
            if (MagicRuntime.actionsBlocked(foe)) { leaves = tick + 3; return; }
            locked = tick;
            decided = -1;
            Vec3 floor = self.own().standing(foe, foe.position());
            var echo = seize(foe, ScribeEchoEntity.GUARD, floor == null ? foe.position() : floor);
            self.walk(echo.position().add(away().scale(LOCK)));
            self.regard(echo.position());
            self.gesture(Pose.LOCKED);
            self.own().sound(SoundEvents.SHIELD_BLOCK, between(), 2, .8F);
            self.own().sound(SoundEvents.ANVIL_LAND, between(), .9F, 1.7F);
        }

        /** Her sword against the seal of whoever stopped it. */
        private void clash(List<ServerPlayer> foes) {
            int since = tick - locked;
            if (locked >= 0 && decided < 0) {
                if (since == ASKS) { ask(foe, window(GUARD_WINDOWS, charge)); }
                if (since % 6 == 3) { self.with(1).sound(SoundEvents.GRINDSTONE_USE, between(), .7F, 1.5F + .1F * (since % 4)); }
                var answer = answer(foe);
                if (answer == null) { return; }
                int right = answer.right()[0];
                outcome = right == ChannelTrial.COUNT ? parried + 1 >= PARRIES ? COUNTERED : WON : right == ChannelTrial.COUNT - 1 ? SLIPPED : LOST;
                decided = tick;
                grips.get(foe).turn(outcome);
                if (outcome == WON || outcome == COUNTERED) { shove(); } else if (outcome == SLIPPED) { self.gesture(Pose.PARRIED); self.with(1).sound(SoundEvents.ANVIL_LAND, between(), .7F, 2); }
                return;
            }
            int after = tick - decided;
            boolean broken = outcome == WON || outcome == COUNTERED;
            if (broken && after <= 6) { self.walk(foe.position().add(thrown.scale(LOCK + 2.9 * (1 - Math.pow(1 - after / 6.0, 2))))); }
            if (outcome == COUNTERED) {
                if (after == CUTS) {
                    self.own().sound(SoundEvents.PLAYER_ATTACK_SWEEP, self.position(), 2, .6F);
                    self.own().sound(SoundEvents.TRIDENT_THUNDER.value(), self.position(), 1, 1.6F);
                    self.with(1).shatter(self.position().add(0, 1.4, 0), 2.2);
                    self.gesture(Pose.PARRIED);
                    self.wound(48);
                }
                if (after == FINALE) { won(); }
                return;
            }
            if (outcome == LOST && after == 4) { end(0); hit(foes); return; }
            if (outcome == SLIPPED && after == 9) { end(1); return; }
            if (outcome == WON && after == 15) { end(2); }
        }

        /** What the client sees: how many were right, how many have been pressed and whether the last one was wrong. */
        @Override
        void pressed(ServerPlayer who, boolean right) {
            super.pressed(who, right);
            if (locked < 0 || decided >= 0 || !grips.containsKey(who)) { return; }
            var echo = grips.get(who);
            echo.turn((echo.state() & 7) + (right ? 1 : 0) | (echo.state() >> 3 & 7) + 1 << 3 | (right ? 0 : 1 << 6));
        }

        /** Her guard is broken: the blow throws her back. */
        private void shove() {
            thrown = away();
            parried++;
            count(parried, PARRIES);
            self.gesture(Pose.PARRIED);
            self.with(1).shatter(between(), 1.9);
            self.own().sound(SoundEvents.ANVIL_LAND, between(), 1.2F, 1.3F);
            self.own().sound(SoundEvents.TOTEM_USE, between(), .7F, 1.6F);
        }

        private void end(int wait) {
            release(foe);
            locked = decided = -1;
            leaves = tick + wait;
        }

        private void hit(List<ServerPlayer> foes) {
            Vec3 way = away();
            struck++;
            leaves = tick + GOES;
            self.with(1).strike(foe, 10, self.position());
            self.with(1).sound(SoundEvents.PLAYER_ATTACK_SWEEP, between(), 2, .7F);
            self.walk(foe.position().subtract(way.scale(3.5)));
            if (struck <= CHARGES - PARRIES && charge + 1 < CHARGES) { return; }
            finish(foes);
        }

        @Override
        void gone(ServerPlayer gone) {
            if (gone != foe || locked < 0) { return; }
            locked = decided = -1;
            leaves = tick + 1;
        }

        /** She no longer needs the dark. */
        private void finish(List<ServerPlayer> foes) {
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
            self.setInvisible(false);
            if (decoy != null) { decoy.discard(); }
            if (middle != null) { self.own().cue(Shape.NIGHT, self.own().ground(middle), middle, reach, 1, 0, 24); }
        }
    }

    // ---------- the legendary ones: the instant before ----------

    /** When she stops time and when the first keys come. What hangs over them: stars, moons and a planet. */
    public static final int STOPS = 20, THINKS = 30, LAYERS = 3;
    static final int[] INSTANT_WINDOWS = {60, 52, 46};
    static final int SPARED = 2;

    /** She stops time with the sky about to fall on them. What they undo before it starts again falls on her. */
    static final class Instant extends ScribeClash {
        private static final int GAP = 16, RESUMES = 10, FALLS = 26;
        /** For each of them: layers asked, when the next one comes, which ones they have undone and which ones they have not. */
        private final Map<ServerPlayer, int[]> skies = new LinkedHashMap<>();
        private int resumed = -1, all, undone;
        private Vec3 middle;
        private double reach;
        private boolean well;

        Instant(ScribeEntity self) { super(self); }

        @Override Pose pose() { return Pose.INSTANT; }
        @Override String name() { return "instant"; }

        @Override
        void step(List<ServerPlayer> foes) {
            self.regard(closest(foes, self.position()).position());
            if (tick == 0) {
                middle = self.position().lerp(amid(foes), .5);
                reach = breadth(foes, middle, 19);
                count(0, LAYERS);
                self.with(1).sound(SoundEvents.BELL_RESONATE, self.position(), 3, .5F);
            }
            if (tick < STOPS) { return; }
            if (tick == STOPS) {
                self.with(1).cue(Shape.NIGHT, self.own().ground(middle), middle, reach, 0, 6, THINKS + LAYERS * 90 + 60);
                self.with(1).sound(SoundEvents.BELL_BLOCK, self.position(), 3, .5F);
                self.with(1).sound(SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), self.position(), 2, .5F);
                for (var foe : foes) { stop(foe); }
            }
            if (resumed >= 0) { resume(tick - resumed); return; }
            if (tick % 20 == 0) { self.with(1).sound(SoundEvents.NOTE_BLOCK_HAT.value(), self.position(), 2, .6F); }
            boolean over = true;
            for (var foe : List.copyOf(grips.keySet())) {
                int[] sky = skies.get(foe);
                if (waiting(foe)) {
                    over = false;
                    var answer = answer(foe);
                    if (answer == null) { continue; }
                    boolean right = answer.right()[0] == ChannelTrial.COUNT;
                    sky[right ? 2 : 3] |= 1 << sky[0] - 1;
                    sky[1] = tick + GAP;
                    grips.get(foe).turn(state(sky));
                    Vec3 high = foe.position().add(0, 3.5, 0);
                    if (right) { self.with(sky[0] - 1).sound(SoundEvents.GLASS_BREAK, high, 2, .8F); self.own().sound(SoundEvents.TOTEM_USE, high, .6F, 1.5F); count(Integer.bitCount(sky[2]), LAYERS); }
                    else { self.with(1).sound(SoundEvents.BELL_BLOCK, high, 2, .5F); }
                } else if (sky[0] < LAYERS || tick < sky[1]) {
                    over = false;
                    if (tick >= sky[1]) { ask(foe, window(INSTANT_WINDOWS, sky[0]++)); grips.get(foe).state(state(sky)); }
                }
            }
            if (over) { resumed = tick; judge(); }
        }

        /** What the client sees: what has been undone, what has not, and which of them is next. */
        private static int state(int[] sky) { return sky[2] | sky[3] << 3 | sky[0] << 6; }

        private void stop(ServerPlayer foe) {
            Vec3 off = foe.position().subtract(self.position()).multiply(1, 0, 1), way = off.lengthSqr() < 1 ? self.aim() : off.normalize(), spot = foe.position();
            // It would fall on both of them.
            if (off.length() < 6.5) { Vec3 far = self.own().standing(foe, self.position().add(way.scale(7))); spot = far == null ? spot : far; }
            seize(foe, ScribeEchoEntity.INSTANT, spot);
            skies.put(foe, new int[]{0, STOPS + THINKS, 0, 0});
            all++;
        }

        private void judge() {
            for (var foe : grips.keySet()) { if (Integer.bitCount(skies.get(foe)[2]) >= SPARED) { undone++; } }
            well = undone * 2 >= Math.max(1, all) && undone > 0;
            grips.values().forEach(echo -> echo.turn(well ? WON : LOST));
            self.with(1).sound(SoundEvents.RESPAWN_ANCHOR_CHARGE, middle, 2, .6F);
            self.with(1).sound(SoundEvents.BELL_BLOCK, middle, 3, .8F);
        }

        /** Time goes on, and everything that is still up there with it. */
        private void resume(int since) {
            if (since == RESUMES) {
                for (var foe : List.copyOf(grips.keySet())) {
                    int left = skies.get(foe)[3];
                    release(foe);
                    fall(foe, left);
                }
                self.with(1).cue(Shape.NIGHT, self.own().ground(middle), middle, reach, 1, 0, 24);
                if (well) { self.gesture(Pose.DROP); self.with(2).cue(Shape.CIRCLE, self.position(), self.position(), 4.6, 0, FALLS, 18); self.with(2).sound(SoundEvents.MACE_SMASH_AIR, self.position(), 2, .5F); }
                else { self.gesture(Pose.PLANET); }
            }
            if (since == RESUMES + FALLS && well) {
                self.with(2).sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, self.position(), 3, .5F);
                self.with(2).sound(SoundEvents.GENERIC_EXPLODE.value(), self.position(), 2, .6F);
                self.wound(50);
                won();
            }
            if (since == RESUMES + FALLS + 30) { lost(); }
        }

        private void fall(ServerPlayer foe, int left) {
            Vec3 at = foe.position();
            double turn = self.getRandom().nextDouble() * Math.TAU;
            if ((left & 1) != 0) { for (int i = 0; i < 5; i++) { self.with(0).circle(i == 0 ? at : around(at, 3.4, turn + Math.TAU * i / 4), 1.7, 20 + i * 2, 7); } }
            if ((left & 2) != 0) { for (int i = 0; i < 2; i++) { Vec3 way = around(Vec3.ZERO, 9, turn + Math.PI * i / 2); self.with(1).line(at.subtract(way), at.add(way), .9, 24, 8); } }
            if ((left & 4) != 0) { self.with(2).circle(at, 4.4, 32, 13); }
        }
    }
}
