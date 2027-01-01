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
        TURN(88, Act.STAGGER), TIDE(62, Act.CAST), WHIRL(60, Act.CAST), STORM(68, Act.CAST), STEPS(58, Act.CAST), BRAMBLES(50, Act.CAST), THORNS(54, Act.CAST), FALTER_BRIEF(54, Act.STAGGER);

        public final int ticks;
        public final Act like;
        public final String clip = name().toLowerCase(Locale.ROOT);

        Pose(int ticks, Act like) {
            this.ticks = ticks;
            this.like = like;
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

    /** Three grimoires and what she does with them. Only these three are with her while the phase lasts. */
    record Phase(List<Guardian> books, Price price, List<Move> moves) {
        /** One move for each grimoire, in no particular order, so that none is left out nor comes twice in a row. */
        List<Integer> round(RandomSource random, int last) {
            var order = new ArrayList<>(List.of(0, 1, 2));
            Collections.shuffle(order, new java.util.Random(random.nextLong()));
            if (order.getFirst() == last) { Collections.rotate(order, 1); }
            return order;
        }
    }

    static final double ARENA = 20;

    private static final Phase COMMON = new Phase(List.of(Guardian.IGNAR, Guardian.CEFIRA, Guardian.TECTUS), new Price(Pose.FALTER, 66, 1.5F), List.of(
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

    private static final Phase RARE = new Phase(List.of(Guardian.NEREA, Guardian.VOLKAR, Guardian.SYLVARA), new Price(Pose.FALTER_BRIEF, 36, 1.25F), List.of(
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
            // Three open hands of thorns. In the second one the gap is where the first one aimed.
            new Move("espinas", Pose.THORNS, 2, 0, 40, 34, (s, t) -> {
                if (t == 12) { s.volley(5, .24); }
                if (t == 23) { s.volley(6, .24); }
                if (t == 34) { s.volley(7, .24); }
            })));

    /** The phases that exist. What comes after the rare grimoires is added here. */
    static final List<Phase> PHASES = List.of(COMMON, RARE);

    /** The phase where she has that move, from 1, or 0. */
    static int phaseOf(String name) {
        for (int i = 0; i < PHASES.size(); i++) { if (PHASES.get(i).moves().stream().anyMatch(move -> move.name().equals(name))) { return i + 1; } }
        return 0;
    }

    /** What the test command uses to take her straight to a phase. */
    static final String SKIP = "fase";

    /** Every name, for the test command. */
    static List<String> names() {
        var names = new ArrayList<>(PHASES.stream().flatMap(phase -> phase.moves().stream()).map(Move::name).toList());
        for (int phase = 2; phase <= PHASES.size(); phase++) { names.add(SKIP + phase); }
        return names;
    }

    /** The grimoires that go around her in a phase, counted from 1. */
    public static List<String> books(int phase) { return PHASES.get(Math.clamp(phase, 1, PHASES.size()) - 1).books().stream().map(guardian -> guardian.book).toList(); }

    static boolean reaches(Move move, double distance) { return distance >= move.near() && distance <= move.far(); }
}
