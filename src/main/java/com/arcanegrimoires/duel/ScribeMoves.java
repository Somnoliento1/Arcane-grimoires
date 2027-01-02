package com.arcanegrimoires.duel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** What the corrupted scribe can do in each phase. Damage is in health points before armor, times in ticks and distances in blocks. */
public final class ScribeMoves {
    private ScribeMoves() {}

    /** Her clips, which blender/scribe.py writes with the same lengths; {@code like} is what it means for her strokes. */
    public enum Pose {
        IDLE(0, Act.IDLE), ENTER(70, Act.ENTER), FLARE(42, Act.CAST), EMBERS(52, Act.CAST), CRESCENTS(44, Act.CAST), DASH(36, Act.CAST),
        PILLARS(56, Act.CAST), CAGE(54, Act.CAST), FALTER(84, Act.STAGGER), DEFEAT(80, Act.DEFEAT),
        TURN(88, Act.STAGGER), TIDE(62, Act.CAST), WHIRL(60, Act.CAST), STORM(68, Act.CAST), STEPS(58, Act.CAST), BRAMBLES(50, Act.CAST), THORNS(54, Act.CAST), FALTER_BRIEF(54, Act.STAGGER),
        GLACIER(66, Act.CAST), BLIZZARD(76, Act.CAST), SLASHES(64, Act.CAST), BLADES(74, Act.CAST), STALK(72, Act.CAST), ECLIPSE(108, Act.CAST),
        UNBOUND(24, Act.CAST, true), SEAL(26, Act.CAST, true), IMAGES(24, Act.CAST, true),
        GATES(76, Act.CAST), NOVA(100, Act.CAST), HOURS(106, Act.CAST), TRACES(92, Act.CAST), ORBITS(92, Act.CAST), PLANET(96, Act.CAST), MIDNIGHT(30, Act.CAST, true),
        BEAM(28, Act.CAST, true), DROWN(26, Act.CAST, true), LURK(20, Act.CAST, true), LUNGE(34, Act.CAST, true), LOCKED(8, Act.CAST, true), PARRIED(24, Act.CAST, true), INSTANT(26, Act.CAST, true), DROP(24, Act.CAST, true);

        public final int ticks;
        public final Act like;
        /** Afterwards it goes on with a clip that repeats, until something ends it. */
        public final boolean holds;
        public final String clip = name().toLowerCase(Locale.ROOT);

        Pose(int ticks, Act like) { this(ticks, like, false); }

        Pose(int ticks, Act like, boolean holds) {
            this.ticks = ticks;
            this.like = like;
            this.holds = holds;
        }

        private static final Pose[] ALL = values();

        static Pose at(int index) { return ALL[Math.floorMod(index, ALL.length)]; }
    }

    interface Play { void at(ScribeEntity self, int tick); }

    /**
     * @param book which of the three grimoires of its phase it comes out of
     * @param far  how far the target may be
     * @param lock the tick from which she stops turning towards her target
     */
    record Move(String name, Pose pose, int book, double near, double far, int lock, Play play) {}

    /** How she falls on her knees, when she gets up, and what every blow is multiplied by meanwhile. */
    record Price(Pose pose, int rises, float exposed) {}

    /**
     * Three grimoires and what she does with them. Only these three are with her while the phase lasts.
     * @param price null when nothing ever stops her
     */
    record Phase(List<String> books, Price price, List<Move> moves) {
        /** One move for each grimoire, in no particular order, so that none is left out nor comes twice in a row. */
        List<Integer> round(RandomSource random, int last) {
            var order = new ArrayList<>(List.of(0, 1, 2));
            Collections.shuffle(order, new java.util.Random(random.nextLong()));
            if (order.getFirst() == last) { Collections.rotate(order, 1); }
            return order;
        }
    }

    static final double ARENA = 20;

    private static final Phase COMMON = new Phase(List.of(Guardian.IGNAR.book, Guardian.CEFIRA.book, Guardian.TECTUS.book), new Price(Pose.FALTER, 66, 1.5F), List.of(
            // One fire ahead, and then two more where whoever dodged it may have gone: back to the middle.
            new Move("llamarada", Pose.FLARE, 0, 0, 13, 4, (s, t) -> {
                if (t == 1) { s.with(0).line(s.ahead(.8), s.ahead(14), 1.15, 13, 8); }
                if (t == 15) {
                    for (int side = -1; side <= 1; side += 2) {
                        Vec3 way = s.aim().yRot(side * .42F);
                        s.with(0).line(s.position().add(way.scale(.8)), s.position().add(way.scale(14)), 1.15, 13, 8);
                    }
                }
            }),
            // Three embers fall on everyone, and the last one stays burning.
            new Move("ascuas", Pose.EMBERS, 0, 5, 40, 99, (s, t) -> {
                if (t == 8 || t == 18 || t == 28) { s.targets().forEach(foe -> s.with(0).circle(foe.position(), 2.3, 20, 7)); }
                if (t == 29) { s.targets().forEach(foe -> s.with(0).zone(foe.position(), 2.3, 20, 60, 3)); }
            }),
            // The turn pushes whoever is close; one, two and three crescents leave room between them.
            new Move("medialunas", Pose.CRESCENTS, 1, 0, 40, 23, (s, t) -> {
                if (t == 1) { s.with(1).circle(s.position(), 3.3, 12, 6); }
                if (t == 14) { s.crescents(1, 0); }
                if (t == 19) { s.crescents(2, .36); }
                if (t == 24) { s.crescents(3, .42); }
            }),
            // She goes through where her target was, as fast as the wind.
            new Move("rafaga", Pose.DASH, 1, 4, 17, 2, (s, t) -> {
                if (t == 2) { s.plan(DuelMagic.flat(s.position(), s.spot()) + 4); s.with(1).line(s.position(), s.landing(), 1.25, 12, 9); }
                if (t == 14) { s.rush(6); }
            }),
            // Both hands on the floor: two rows of pillars open like a V, and the wave after them has to be jumped.
            new Move("pilares", Pose.PILLARS, 2, 0, 15, 5, (s, t) -> {
                if (t != 2) { return; }
                s.with(2).circle(s.position(), 2.8, 18, 10);
                for (int i = 0; i < 7; i++) {
                    for (int side = -1; side <= 1; side += 2) { s.with(2).circle(s.position().add(s.aim().yRot(side * .4F).scale(3.4 + i * 1.75)), 1.2, 19 + i * 2, 8); }
                }
                s.with(2).wave(s.position(), 14, 34, 6);
            }),
            // Whoever runs is struck by the ring; then the middle, which was safe, closes too.
            new Move("cerco", Pose.CAGE, 2, 3, 40, 99, (s, t) -> {
                if (t == 2) { s.mark(); s.marks().forEach(at -> s.with(2).donut(at, 2.3, 5.6, 20, 8)); }
                if (t == 22) { s.marks().forEach(at -> s.with(2).circle(at, 2.5, 18, 9)); }
            })));

    private static final int LANES = 5;
    private static final double LANE = 1.35;

    /** Five waves side by side, and one of them never comes. */
    private static void tide(ScribeEntity s, int gap) {
        Vec3 side = s.aim().yRot((float) Math.PI / 2);
        for (int lane = 0; lane < LANES; lane++) {
            if (lane == gap) { continue; }
            Vec3 from = s.position().add(side.scale((lane - LANES / 2) * LANE * 2));
            s.with(0).line(from, from.add(s.aim().scale(18)), LANE, 21, 10);
        }
    }

    /** Lightning that crosses where each of them is: the way out is between two bolts. */
    private static void star(ScribeEntity s, int lines, double turn) {
        for (var foe : s.targets()) {
            for (int i = 0; i < lines; i++) {
                double angle = turn + Math.PI * i / lines;
                Vec3 way = new Vec3(Math.cos(angle), 0, Math.sin(angle)).scale(8);
                s.with(1).line(foe.position().subtract(way), foe.position().add(way), .75, 17, 9);
            }
        }
    }

    /** How long the thorns take to grow. */
    private static final int SPROUT = 9;

    private static final Phase RARE = new Phase(List.of(Guardian.NEREA.book, Guardian.VOLKAR.book, Guardian.SYLVARA.book), new Price(Pose.FALTER_BRIEF, 36, 1.25F), List.of(
            // A wall of water with one way through, and then another one with the way through next to where it was.
            new Move("marejada", Pose.TIDE, 0, 0, 16, 2, (s, t) -> {
                if (t == 2) { s.gap = s.getRandom().nextBoolean() ? 1 : 3; tide(s, s.gap); }
                if (t == 25) { tide(s, s.gap + (s.getRandom().nextBoolean() ? 1 : -1)); }
            }),
            // The whirlpool drags everyone to where it is going to burst.
            new Move("remolino", Pose.WHIRL, 0, 4, 40, 99, (s, t) -> {
                if (t != 6) { return; }
                s.mark();
                s.marks().forEach(at -> { s.with(0).pull(at, 7.5, 40, .05); s.with(0).circle(at, 3.6, 40, 12); });
            }),
            new Move("tormenta", Pose.STORM, 1, 0, 40, 99, (s, t) -> {
                if (t == 4) { s.turn = s.getRandom().nextDouble() * Math.PI; star(s, 2, s.turn); }
                if (t == 20) { star(s, 3, s.turn + .5); }
                if (t == 36) { star(s, 4, s.turn + .2); }
            }),
            // Three flashes through her target, each one from where the last one left her.
            new Move("relampago", Pose.STEPS, 1, 3, 22, -1, (s, t) -> {
                if (t % 14 == 2 && t < 40) { s.turnTo(); s.plan(Math.min(20, DuelMagic.flat(s.position(), s.spot()) + 4)); s.with(1).line(s.position(), s.landing(), 1, 11, 9); }
                if (t % 14 == 13 && t < 42) { s.with(1).blink(s, s.landing()); }
            }),
            // Brambles burst out of the ground and stay there for a while: there is less and less floor.
            new Move("zarzal", Pose.BRAMBLES, 2, 0, 40, 99, (s, t) -> {
                if (t != 4) { return; }
                for (var foe : s.targets()) {
                    double first = s.getRandom().nextDouble() * Math.TAU;
                    for (int i = 0; i < 5; i++) {
                        Vec3 at = i == 0 ? foe.position() : foe.position().add(Math.cos(first + Math.TAU * i / 4) * 4.8, 0, Math.sin(first + Math.TAU * i / 4) * 4.8);
                        s.with(2).circle(at, 2, 18 + i * 2, 8);
                        s.with(2).zone(at, 2, 19 + i * 2, 110, 3);
                    }
                }
            }),
            // Three open hands of thorns, which grow in the air before they leave. In the second one the gap is where the first one aimed.
            new Move("espinas", Pose.THORNS, 2, 0, 40, 34, (s, t) -> {
                for (int hand = 0; hand < 3; hand++) {
                    int leaves = 12 + hand * 11;
                    if (t == leaves - SPROUT) { s.sprout(5 + hand); }
                    if (t > leaves - SPROUT && t <= leaves) { s.volley(.24, t == leaves); }
                }
            })));

    private static final double ROW = 1.35;

    /** Rows of swords over the place where somebody was, one yes and one no. */
    private static void rows(ScribeEntity s, int first, int delay) {
        Vec3 side = s.aim().yRot((float) Math.PI / 2);
        for (Vec3 at : s.marks()) {
            for (int row = first; row <= 3; row += 2) {
                Vec3 middle = at.add(s.aim().scale(row * ROW * 2));
                s.with(1).blades(middle.subtract(side.scale(9)), middle.add(side.scale(9)), ROW, delay, 9);
            }
        }
    }

    /** The eye of the blizzard: everything around it freezes. */
    private static void eye(ScribeEntity s, double away, int delay) {
        Vec3 from = s.marks().isEmpty() ? s.spot() : s.marks().getFirst(), at = from.add(new Vec3(away, 0, 0).yRot((float) (s.getRandom().nextDouble() * Math.TAU)));
        // Never so far from her hall that nobody could reach it.
        s.marks().clear();
        s.marks().add(s.inside(at));
        s.with(0).donut(s.marks().getFirst(), 2.7, 15, delay, 10);
    }

    private static final int TURNS = 36;
    private static final double SHADOW_SPEED = .03;

    private static final Phase EPIC = new Phase(List.of(Guardian.HIELA.book, DuelMagic.STEEL, Guardian.UMBRA.book), null, List.of(
            // Ice breaks out in rows that open like a fan: whoever goes against it is soon behind it. Then it closes around her.
            new Move("glaciares", Pose.GLACIER, 0, 0, 15, 3, (s, t) -> {
                if (t == 3) { s.gap = s.getRandom().nextBoolean() ? 1 : -1; }
                if (t >= 4 && t <= 34 && (t - 4) % 5 == 0) {
                    Vec3 way = s.aim().yRot((float) Math.toRadians(s.gap * ((t - 4) / 5 * 20 - 60)));
                    s.with(0).line(s.position().add(way.scale(1)), s.position().add(way.scale(15)), .95, 17, 9);
                }
                if (t == 36) { s.with(0).circle(s.position(), 4.2, 17, 9); }
            }),
            // Everything freezes except for the eye of the blizzard, which opens twice in different places.
            new Move("ventisca", Pose.BLIZZARD, 0, 0, 40, 99, (s, t) -> {
                if (t == 4) { s.mark(); eye(s, 4.5, 32); }
                if (t == 37) { eye(s, 4.8, 27); }
            }),
            // Two cuts with a sword that the wind hides, each with a step; the third one shows it and throws all that wind ahead.
            new Move("tajos", Pose.SLASHES, 1, 0, 9, -1, (s, t) -> {
                if (t == 2 || t == 15) {
                    s.step(3.4);
                    s.with(1).half(s.landing(), s.aim().yRot(t == 2 ? -.6F : .6F), 5.4, 12, 9);
                }
                if (t == 9 || t == 22) { s.rush(5); }
                if (t == 29) { s.turnTo(); s.with(1).line(s.position(), s.ahead(17), 1.5, 15, 13); }
            }),
            // Swords hang over the whole hall and fall in rows; then the rows that were safe. The last one is for each of them.
            new Move("hojas", Pose.BLADES, 1, 5, 40, 4, (s, t) -> {
                if (t == 4) { s.mark(); rows(s, -2, 26); }
                if (t == 22) { rows(s, -3, 26); }
                if (t == 42) { s.targets().forEach(foe -> s.with(1).circle(foe.position(), 2.9, 20, 12)); }
            }),
            // She sinks into her shadow. Four of them come out of the floor and go through whoever they look at; the last one is her.
            new Move("acecho", Pose.STALK, 2, 3, 40, 2, (s, t) -> {
                if (t == 1) { s.turn = s.getRandom().nextDouble() * Math.TAU; }
                if (t >= 10 && t <= 37 && (t - 10) % 9 == 0) {
                    int shade = (t - 10) / 9;
                    for (var foe : s.targets()) {
                        Vec3 way = new Vec3(1, 0, 0).yRot((float) (s.turn + shade * 2.2));
                        s.with(2).line(foe.position().subtract(way.scale(6.5)), foe.position().add(way.scale(6.5)), 1.05, 16, 10);
                        if (shade == 3 && foe == s.targets().getFirst()) { s.emerge(foe.position().subtract(way.scale(6.5)), way, 13); }
                    }
                }
                if (t == 52) { s.rush(6); }
            }),
            // A black sun over her: four shadows turn around her, stop, and come back.
            new Move("eclipse", Pose.ECLIPSE, 2, 0, 13, 3, (s, t) -> {
                if (t == 3) {
                    s.turn = s.getRandom().nextDouble() * Math.TAU;
                    s.gap = s.getRandom().nextBoolean() ? 1 : -1;
                    s.with(2).hands(s.position(), 15, 4, s.turn, s.gap * SHADOW_SPEED, 24, TURNS, 8);
                }
                if (t == 3 + 24 + TURNS) { s.with(2).hands(s.position(), 15, 4, s.turn + s.gap * SHADOW_SPEED * TURNS, -s.gap * SHADOW_SPEED * 1.15, 8, TURNS - 4, 8); }
            })));

    /** The points of the star that her beam draws, and the three rocks that hide from hers. */
    private static final int POINTS = 5, ROCKS = 3;
    private static final int SLICES = 6, STEPS = 9;

    /** Where each of them is now, without those that are already inside the place of another. */
    private static List<Vec3> places(ScribeEntity s, double apart) {
        var places = new ArrayList<Vec3>();
        for (var foe : s.targets()) { if (places.stream().allMatch(other -> DuelMagic.flat(other, foe.position()) >= apart)) { places.add(foe.position()); } }
        return places;
    }

    /** One turn of the clock: the slices of the dial fall one after another, or the other way round when time runs back. */
    private static void dial(ScribeEntity s, boolean back, int delay, int beat) {
        double slice = Math.TAU / SLICES, last = s.turn + s.gap * slice * (SLICES - 1);
        for (Vec3 at : s.marks()) {
            s.with(1).cue(DuelCue.Shape.DIAL, s.with(1).ground(at), new Vec3(back ? last : s.turn, back ? s.turn : last, back ? 1 : 0), 9, delay, beat * (SLICES - 1), delay + 12);
            for (int i = 0; i < SLICES; i++) { s.with(1).wedge(at, s.turn + s.gap * slice * (back ? SLICES - 1 - i : i), slice / 2, 9, delay + beat * i, 10); }
        }
    }

    private static final Phase LEGENDARY = new Phase(List.of(Guardian.ASTRAEL.book, Guardian.EON.book, Guardian.MAGNA.book), null, List.of(
            // Five doors around each of them. Her beam goes in through one and comes out of another until it has drawn a star; then all of them look inside.
            new Move("portales", Pose.GATES, 0, 0, 40, 6, (s, t) -> {
                if (t == 3) {
                    s.marks().clear();
                    s.marks().addAll(places(s, 7));
                    s.turn = s.getRandom().nextDouble() * Math.TAU;
                    for (Vec3 at : s.marks()) { for (int i = 0; i < POINTS; i++) { s.door(ScribeTrial.around(at, 7.5, s.turn + Math.TAU * i / POINTS), at, 64); } }
                }
                for (Vec3 at : t == 4 || t == 40 ? s.marks() : List.<Vec3>of()) {
                    for (int i = 0; i < POINTS; i++) {
                        Vec3 from = ScribeTrial.around(at, 7.5, s.turn + Math.TAU * (t == 4 ? i * 2 : i) / POINTS);
                        if (t == 4) { s.with(0).line(from, ScribeTrial.around(at, 7.5, s.turn + Math.TAU * (i * 2 + 2) / POINTS), .8, 16 + i * 5, 11); }
                        else { s.with(0).line(from, at.add(at.subtract(from).scale(.12)), .8, 20, 13); }
                    }
                }
            }),
            // Three rocks fall from the sky, and then the star over her bursts: only their shadows are safe.
            new Move("nova", Pose.NOVA, 0, 0, 40, 99, (s, t) -> {
                if (t == 2) {
                    s.turn = s.getRandom().nextDouble() * Math.TAU;
                    for (int i = 0; i < ROCKS; i++) { s.with(0).circle(DuelMagic.shelter(s.position(), s.turn, 6, ROCKS, i), 1.7, 20, 9); }
                }
                if (t == 22) { s.with(0).nova(s.position(), 24, s.turn, 6, ROCKS, 1.5, 48, 18); }
            }),
            // The dial falls slice by slice. When it has gone all the way round, time runs back.
            new Move("horas", Pose.HOURS, 1, 0, 40, 99, (s, t) -> {
                if (t == 3) {
                    s.marks().clear();
                    s.marks().addAll(places(s, 9));
                    s.turn = s.getRandom().nextDouble() * Math.TAU;
                    s.gap = s.getRandom().nextBoolean() ? 1 : -1;
                    dial(s, false, 20, 6);
                }
                if (t == 57) { dial(s, true, 15, 5); }
            }),
            // Each step they take is written down. Then she reads it backwards.
            new Move("huellas", Pose.TRACES, 1, 0, 40, 99, (s, t) -> {
                if (t < 4 || (t - 4) % 5 != 0 || (t - 4) / 5 >= STEPS) { return; }
                int step = (t - 4) / 5;
                s.targets().forEach(foe -> s.with(1).circle(foe.position(), 1.9, 58 + (STEPS - 1 - step) * 3 - t, 10));
            }),
            // Moons that turn one way and the other, further and further away.
            new Move("orbitas", Pose.ORBITS, 2, 0, 14, 99, (s, t) -> {
                if (t != 2 && t != 18) { return; }
                int way = t == 2 ? 1 : -1;
                if (t == 2) { s.gap = s.getRandom().nextBoolean() ? 1 : -1; s.with(2).circle(s.position(), 2.8, 18, 9); }
                s.with(2).orbits(s.position(), 2, 15, t == 2 ? 4 : 5, s.getRandom().nextDouble() * Math.TAU, s.gap * way * (t == 2 ? .045 : .036), 18, 62, 11);
            }),
            // She tears a planet out of the sky. Everything leans towards where it is going to fall, and its blow comes back three times.
            new Move("planeta", Pose.PLANET, 2, 0, 40, 99, (s, t) -> {
                if (t != 3) { return; }
                var places = places(s, 8);
                for (Vec3 at : places) { s.with(2).pull(at, 9, 42, .028); s.with(2).circle(at, 4.8, 42, 17); }
                for (int i = 0; i < 3 && !places.isEmpty(); i++) { s.with(2).wave(places.getFirst(), 15, 43 + i * 14, 9); }
            })));

    /** One phase for each rank of grimoires. */
    static final List<Phase> PHASES = List.of(COMMON, RARE, EPIC, LEGENDARY);

    /**
     * From the first trial of each phase on, the grimoire that she has just used answers by itself when the next one finishes:
     * a small stroke over where each of them is.
     */
    static void answer(ScribeEntity s, int book) {
        DuelMagic magic = s.with(book);
        double turn = s.getRandom().nextDouble() * Math.PI;
        for (var foe : s.targets()) {
            Vec3 at = foe.position(), way = new Vec3(Math.cos(turn), 0, Math.sin(turn)).scale(6.5);
            boolean line = s.phase() == 3 ? book != 1 : s.phase() == 4 ? book == 0 : book == 1;
            if (line) { magic.line(at.subtract(way), at.add(way), .9, 22, 6); } else { magic.circle(at, 2, 22, 6); }
        }
    }

    /** The phase where she has that move, from 1, or 0. */
    static int phaseOf(String name) {
        if (ScribeTrial.NAMES.contains(name)) { return ScribeTrial.NAMES.indexOf(name) / ScribeTrial.EACH + 1; }
        for (int i = 0; i < PHASES.size(); i++) { if (PHASES.get(i).moves().stream().anyMatch(move -> move.name().equals(name))) { return i + 1; } }
        return 0;
    }

    /** What the test command uses to take her straight to a phase. */
    static final String SKIP = "fase";

    /** The phase that the test command asks to go to, or 0. */
    static int skipTo(String name) {
        for (int phase = 2; phase <= PHASES.size(); phase++) { if (name.equals(SKIP + phase)) { return phase; } }
        return 0;
    }

    /** Every name, for the test command. */
    static List<String> names() {
        var names = new ArrayList<>(PHASES.stream().flatMap(phase -> phase.moves().stream()).map(Move::name).toList());
        names.addAll(ScribeTrial.NAMES);
        for (int phase = 2; phase <= PHASES.size(); phase++) { names.add(SKIP + phase); }
        return names;
    }

    /** The grimoires that go around her in a phase, counted from 1. */
    public static List<String> books(int phase) { return PHASES.get(Math.clamp(phase, 1, PHASES.size()) - 1).books(); }

    static boolean reaches(Move move, double distance) { return distance >= move.near() && distance <= move.far(); }
}
