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
        PILLARS(56, Act.CAST), CAGE(54, Act.CAST), FALTER(84, Act.STAGGER), DEFEAT(80, Act.DEFEAT);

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

    /** Three grimoires and what she does with them. Only these three are with her while the phase lasts. */
    record Phase(List<Guardian> books, List<Move> moves) {
        /** One move for each grimoire, in no particular order, so that none is left out nor comes twice in a row. */
        List<Integer> round(RandomSource random, int last) {
            var order = new ArrayList<>(List.of(0, 1, 2));
            Collections.shuffle(order, new java.util.Random(random.nextLong()));
            if (order.getFirst() == last) { Collections.rotate(order, 1); }
            return order;
        }
    }

    static final double ARENA = 20;

    private static final Phase COMMON = new Phase(List.of(Guardian.IGNAR, Guardian.CEFIRA, Guardian.TECTUS), List.of(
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

    /** The phases that exist. What comes after the common grimoires is added here. */
    static final List<Phase> PHASES = List.of(COMMON);

    /** Every name, for the test command. */
    static List<String> names() { return PHASES.stream().flatMap(phase -> phase.moves().stream()).map(Move::name).toList(); }

    /** The grimoires that go around her in a phase, counted from 1. */
    public static List<String> books(int phase) { return PHASES.get(Math.clamp(phase, 1, PHASES.size()) - 1).books().stream().map(guardian -> guardian.book).toList(); }

    static boolean reaches(Move move, double distance) { return distance >= move.near() && distance <= move.far(); }
}
