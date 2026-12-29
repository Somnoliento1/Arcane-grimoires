package com.arcanegrimoires.duel;

import com.arcanegrimoires.data.GrimoireHolder;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** What the Herald can do. Damage is in health points before armor, times in ticks and distances in blocks. */
final class HeraldMoves {
    private HeraldMoves() {}

    interface Play { void at(HeraldEntity self, int tick); }

    /**
     * @param ticks how long it keeps the Herald busy
     * @param again how long until the same move can come back
     * @param far   how far the target may be
     * @param from  the phase, from 1 to 3, that unlocks it
     * @param lock  the tick from which it stops turning towards its target
     */
    record Move(String name, Act act, int ticks, int again, double near, double far, int from, int lock, Play play) {}

    static final double ARENA = 24;
    private static final double INNER = 8;

    static final List<Move> ALL = List.of(
            // Two sweeps of the glaive, and the third one leaves it.
            new Move("tajo", Act.SLASH, 58, 50, 0, 8.5, 1, 24, (h, t) -> {
                if (t == 9) { h.magic.sweep(h.aim(), 7.5, 12); }
                if (t == 17) { h.pose(Act.BACKHAND); }
                if (t == 26) { h.magic.sweep(h.aim(), 7.5, 12); }
                if (t == 28) { h.magic.wound(h.position(), h.ahead(20), 1, 14, 13); }
            }),
            new Move("horizonte", Act.THRUST, 46, 70, 0, 30, 1, 5, (h, t) -> {
                if (t != 3) { return; }
                int wings = h.phase() > 1 ? 1 : 0;
                for (int i = -wings; i <= wings; i++) { h.magic.wound(h.position(), h.position().add(h.aim().yRot(i * .5F).scale(26)), .9, 14, 14); }
            }),
            // Cracks cross under everyone.
            new Move("grietas", Act.RAISE, 56, 110, 0, 40, 1, 99, (h, t) -> {
                if (t != 10 && t != 21 && t != 32) { return; }
                for (ServerPlayer foe : h.foes()) {
                    Vec3 way = new Vec3(1, 0, 0).yRot(h.getRandom().nextFloat() * 3.14F).scale(8);
                    h.magic.line(foe.position().subtract(way), foe.position().add(way), .85, 17, 12);
                }
            }),
            new Move("caida", Act.LEAP, 50, 120, 6, 40, 1, 7, (h, t) -> {
                if (t == 6) { h.leap(h.spot(), 18, 7); h.magic.circle(h.landing(), 5, 18, 16); }
                if (t == 25) { h.magic.wave(h.position(), 16, 0, 10); }
            }),
            new Move("umbral", Act.CHANNEL, 40, 90, 5, 40, 1, 99, (h, t) -> {
                if (t == 6) { h.blinkBehind(3.4); h.turn(); }
                if (t == 9) { h.pose(Act.SLASH); }
                if (t == 18) { h.magic.sweep(h.aim(), 7, 14); }
            }),
            // It answers each bearer with the magic of their own grimoire.
            new Move("proclama", Act.CAST, 62, 170, 0, 40, 1, 99, (h, t) -> {
                if (t == 6) { h.proclaim(); }
                if (t == 12) { h.foes().forEach(foe -> h.echo(foe).circle(foe.position(), 3, 22, 12)); }
                if (t == 26) { h.pose(Act.CAST); }
                if (t == 38) { h.foes().forEach(foe -> h.echo(foe).fan(h.hand(), foe.getBoundingBox().getCenter().subtract(h.hand()).normalize(), 5, .17, .95, 0, 8, foe)); }
            }),

            // The world is torn in two: first one half is lost, and then the other.
            new Move("mitades", Act.CHANNEL, 112, 230, 0, 40, 2, 0, (h, t) -> {
                if (t == 1) { h.returnHome(); h.divide(); h.warn("halves"); }
                if (t == 6) { h.magic.half(h.home(), h.side(0), ARENA, 34, 18); }
                if (t == 40) { h.magic.half(h.home(), h.side(1), ARENA, 26, 18); }
                if (t == 66 && h.phase() > 2) { h.magic.half(h.home(), h.side(2), ARENA, 26, 18); }
            }),
            new Move("puertas", Act.RAISE, 74, 150, 0, 40, 2, 99, (h, t) -> {
                if (t != 12) { return; }
                double first = h.getRandom().nextDouble() * Math.TAU;
                List<ServerPlayer> foes = h.foes();
                for (int i = 0; i < 7 && !foes.isEmpty(); i++) {
                    ServerPlayer foe = foes.get(i % foes.size());
                    double angle = first + Math.TAU * i / 7;
                    Vec3 at = foe.position().add(Math.cos(angle) * 9, 2.2, Math.sin(angle) * 9);
                    h.magic.gate(at, foe.getBoundingBox().getCenter(), 18 + i * 5, .85, 9, foe);
                }
            }),

            // The edge falls first, and what was safe falls after it.
            new Move("borde", Act.CHANNEL, 104, 230, 0, 40, 3, 0, (h, t) -> {
                if (t == 1) { h.returnHome(); h.warn("edge"); }
                if (t == 6) { h.magic.donut(h.home(), INNER, ARENA, 46, 18); }
                if (t == 52) { h.magic.circle(h.home(), INNER + .5, 30, 18); }
            }),
            // A crack that turns around the middle: it is jumped over or walked with.
            new Move("costura", Act.CHANNEL, 150, 300, 0, 40, 3, 0, (h, t) -> {
                if (t == 1) { h.returnHome(); }
                if (t == 6) { h.magic.hands(h.home(), ARENA, 2, h.getRandom().nextDouble() * Math.PI, h.getRandom().nextBoolean() ? .034 : -.034, 30, 108, 11); }
                if (t == 60 || t == 95) { h.foes().forEach(foe -> h.magic.circle(foe.position(), 2.4, 22, 11)); }
            }));

    /** The magic of a bearer's active grimoire, or null for Phantom Steel and for whoever has none. */
    static Guardian echoOf(ServerPlayer foe) { return Guardian.of(GrimoireHolder.of(foe).activeBook()); }
}
