package com.arcanegrimoires.duel;

import java.util.List;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

/**
 * What each beast can do. Damage is in health points before armor and before the {@link Beast.Tier} multiplies it, times are in
 * ticks and distances in blocks.
 */
final class BeastMoves {
    private BeastMoves() {}

    interface Play { void at(BeastEntity self, int tick); }

    /**
     * @param ticks how long it keeps the beast busy
     * @param again how long until the same move can come back
     * @param from  the phase that unlocks it, and that starts with it
     * @param lock  the tick from which it stops turning towards its target
     * @param open  how long it is left exposed afterwards
     */
    record Move(String name, Act act, int ticks, int again, double near, double far, int from, int lock, int open, Play play) {}

    static final double ARENA = 24;
    private static final int NEVER = 999;

    private static Move move(String name, Act act, int ticks, int again, double near, double far, int from, int lock, Play play) {
        return new Move(name, act, ticks, again, near, far, from, lock, 0, play);
    }

    private static Move heavy(String name, Act act, int ticks, int again, double near, double far, int from, int lock, int open, Play play) {
        return new Move(name, act, ticks, again, near, far, from, lock, open, play);
    }

    /** A paw and then the other one. */
    private static Move claws(double reach, float damage) {
        return move("zarpazos", Act.SLASH, 40, 34, 0, reach, 1, 16, (b, t) -> {
            if (t == 9 || t == 27) { b.magic.sweep(b.aim(), reach, damage); }
            if (t == 18) { b.pose(Act.BACKHAND); }
        });
    }

    private static Vec3 round(Vec3 middle, double radius, double angle) { return middle.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius); }

    static List<Move> of(Beast beast) {
        return switch (beast) {
            case SALAMANDER -> List.of(
                    claws(6.5, 11),
                    // Its breath leaves the floor burning.
                    move("aliento", Act.CAST, 44, 70, 0, 40, 1, 10, (b, t) -> {
                        if (t == 6) { b.magic.line(b.position(), b.ahead(20), 1.7, 20, 13); }
                        if (t == 26) { for (int i = 1; i <= 4; i++) { b.magic.zone(b.ahead(i * 4.5), 1.9, 4, 70, 4); } }
                    }),
                    move("brasas", Act.RAISE, 62, 130, 0, 40, 1, NEVER, (b, t) -> {
                        if (t >= 14 && t <= 44 && t % 6 == 2) { b.foes().forEach(foe -> b.magic.circle(t < 20 ? foe.position() : b.scatter(foe.position(), 1, 5), 2.2, 24, 11)); }
                    }),
                    // It falls on its belly, and it needs a while to get up.
                    heavy("vientre", Act.LEAP, 46, 150, 5, 40, 1, 7, 70, (b, t) -> {
                        if (t == 6) { b.leap(b.spot(), 18, 4); b.magic.circle(b.landing(), 4.6, 18, 15); }
                        if (t == 25) { b.magic.wave(b.position(), 12, 2, 9); }
                    }));
            case ROC -> List.of(
                    claws(6.5, 10),
                    move("plumas", Act.CAST, 40, 60, 4, 40, 1, 12, (b, t) -> { if (t == 12) { b.volley(7, .17, .95, 0, 7); } }),
                    // It crosses the whole circle, twice.
                    move("picada", Act.THRUST, 64, 90, 5, 40, 1, NEVER, (b, t) -> {
                        if (t == 32) { b.pose(Act.THRUST); }
                        if (t == 1 || t == 33) { b.turn(); b.charge(24, 16, 12, 1.7, 12); }
                    }),
                    heavy("ojo", Act.CHANNEL, 72, 190, 0, 40, 1, NEVER, 60, (b, t) -> {
                        if (t == 4) { b.magic.pull(b.position(), 17, 40, .062); b.magic.circle(b.position(), 7, 50, 15); }
                        if (t == 56) { b.magic.wave(b.position(), 18, 4, 9); }
                    }));
            case TITAN -> List.of(
                    claws(6.8, 12),
                    // Both fists get stuck: that is the time to strike back.
                    heavy("punos", Act.SLAM, 34, 90, 0, 9, 1, 6, 70, (b, t) -> {
                        if (t == 1) { b.magic.circle(b.ahead(4), 4.4, 14, 16); }
                        if (t == 15) { b.magic.wave(b.ahead(4), 15, 2, 10); }
                    }),
                    move("columnas", Act.CAST, 58, 80, 5, 40, 1, 10, (b, t) -> {
                        if (t == 10) { for (int i = 0; i < 9; i++) { b.magic.circle(b.ahead(3.5 + i * 2.7), 1.9, 12 + i * 4, 12); } }
                    }),
                    move("penascos", Act.RAISE, 60, 120, 6, 40, 1, NEVER, (b, t) -> {
                        if (t == 18 || t == 28 || t == 38) { b.turn(); b.magic.bolt(b.hand(), b.toTarget().add(0, .12, 0), .62, .02, 70, 1.3F, 11, 3, b.getTarget()); }
                    }));
            case LEVIATHAN -> List.of(
                    claws(8, 11),
                    move("mordisco", Act.THRUST, 34, 50, 0, 13, 1, 6, (b, t) -> { if (t == 3) { b.magic.line(b.position(), b.ahead(12), 1.8, 9, 14); } }),
                    // Too wide to walk out of late.
                    move("marejada", Act.CAST, 52, 110, 0, 40, 1, 10, (b, t) -> { if (t == 10) { b.magic.line(b.position(), b.ahead(26), 3.6, 26, 14); } }),
                    // It sinks and comes out under someone.
                    heavy("emerger", Act.LEAP, 44, 130, 4, 40, 1, 8, 50, (b, t) -> {
                        if (t == 7) { b.leap(b.spot(), 17, 0); b.magic.circle(b.landing(), 4.4, 17, 16); }
                        if (t == 25) { b.magic.wave(b.position(), 13, 1, 9); }
                    }),
                    move("remolino", Act.CHANNEL, 96, 240, 0, 40, 2, NEVER, (b, t) -> {
                        if (t == 4) { b.magic.pull(b.position(), 20, 66, .06); b.magic.circle(b.position(), 8, 72, 17); }
                        if (t == 24 || t == 46) { b.magic.wave(b.position(), 20, 0, 8); }
                    }),
                    move("burbujas", Act.RAISE, 52, 120, 0, 40, 2, NEVER, (b, t) -> {
                        if (t >= 14 && t <= 38 && t % 4 == 2) { b.magic.bolt(b.hand(), b.aim().yRot(b.wobble(1.5F)).add(0, .3, 0), .42, .12, 110, .8F, 7, 0, b.anyone()); }
                    }));
            case BEHEMOTH -> List.of(
                    // Whoever steps aside finds it dazed at the other end.
                    heavy("embestida", Act.THRUST, 46, 100, 6, 40, 1, 7, 64, (b, t) -> { if (t == 6) { b.charge(27, 20, 16, 2.3, 16); } }),
                    claws(7, 12),
                    move("pisoton", Act.SLAM, 42, 80, 0, 14, 1, NEVER, (b, t) -> {
                        if (t == 1) { b.magic.circle(b.position(), 5.5, 13, 14); }
                        if (t == 14) { b.magic.wave(b.position(), 18, 2, 10); }
                    }),
                    move("rayos", Act.RAISE, 64, 110, 0, 40, 1, NEVER, (b, t) -> {
                        if (t >= 16 && t <= 52 && t % 9 == 7) { b.foes().forEach(foe -> b.magic.circle(foe.position(), 2.3, 17, 13)); }
                    }),
                    // Lightning runs through the floor, first straight and then between the first lines.
                    move("malla", Act.CHANNEL, 92, 210, 0, 40, 2, NEVER, (b, t) -> {
                        if (t != 8 && t != 44) { return; }
                        for (int i = 0; i < 8; i++) {
                            Vec3 way = new Vec3(1, 0, 0).yRot((float) (Math.PI / 4 * (i + (t == 8 ? 0 : .5))));
                            b.magic.line(b.position().add(way.scale(2)), b.position().add(way.scale(24)), 1.1, 24, 14);
                        }
                    }),
                    move("descarga", Act.CAST, 58, 120, 0, 40, 2, NEVER, (b, t) -> {
                        if (t == 24) { b.pose(Act.CAST); }
                        if (t == 12 || t == 36) { b.turn(); b.volley(t == 12 ? 7 : 8, .2, 1.05, 0, 8); }
                    }));
            case HYDRA -> List.of(
                    // Three heads, three bites.
                    move("mordiscos", Act.THRUST, 48, 46, 0, 15, 1, NEVER, (b, t) -> {
                        if (t == 2 || t == 12 || t == 22) { b.turn(); b.magic.line(b.position(), b.ahead(14), 1.5, 10, 11); }
                        if (t == 20) { b.pose(Act.THRUST); }
                    }),
                    move("raices", Act.SLAM, 46, 90, 0, 40, 1, NEVER, (b, t) -> {
                        if (t == 12) { b.foes().forEach(foe -> b.magic.circle(foe.position(), 2.9, 20, 10, hit -> b.magic.effect(hit, MobEffects.MOVEMENT_SLOWDOWN, 30, 5))); }
                    }),
                    move("semillas", Act.CAST, 54, 70, 5, 40, 1, NEVER, (b, t) -> { if (t == 12 || t == 22 || t == 32) { b.turn(); b.volley(5, .16, .85, 0, 6); } }),
                    // It spits all that it has and its heads fall.
                    heavy("esporas", Act.RAISE, 58, 160, 0, 40, 1, NEVER, 64, (b, t) -> {
                        if (t >= 14 && t <= 44 && t % 6 == 2) {
                            Vec3 at = b.scatter(b.spot(), 0, 7);
                            b.magic.circle(at, 2.4, 20, 9);
                            b.magic.zone(at, 2.6, 22, 110, 3);
                        }
                    }),
                    move("espinar", Act.CHANNEL, 96, 210, 0, 40, 2, NEVER, (b, t) -> {
                        if (t == 6) { b.magic.donut(b.position(), 7, ARENA, 36, 14); }
                        if (t == 46) { b.magic.circle(b.position(), 8.5, 30, 14); }
                    }),
                    move("brotes", Act.RAISE, 66, 130, 0, 40, 2, NEVER, (b, t) -> {
                        if (t != 14) { return; }
                        for (var foe : b.foes()) {
                            for (int i = 0; i < 8; i++) { b.magic.circle(round(foe.position(), 4.6, Math.PI / 4 * i), 1.9, 18 + i * 3, 10); }
                            b.magic.circle(foe.position(), 2.6, 46, 12);
                        }
                    }));
            case DRAGON -> List.of(
                    claws(7.5, 12),
                    move("aliento", Act.CAST, 58, 70, 0, 40, 1, NEVER, (b, t) -> {
                        if (t == 8 || t == 20 || t == 32) { b.turn(); b.magic.line(b.position(), b.ahead(26), 1.6, 16, 12); }
                    }),
                    // Only next to its body is it calm, and there it can be hurt.
                    move("ventisca", Act.CHANNEL, 66, 170, 0, 40, 1, NEVER, (b, t) -> { if (t == 3) { b.expose(60); b.magic.donut(b.position(), 6, ARENA, 48, 17); } }),
                    heavy("vuelo", Act.LEAP, 48, 130, 6, 40, 1, 7, 46, (b, t) -> {
                        if (t == 6) { b.leap(b.spot(), 18, 8); b.magic.circle(b.landing(), 5.2, 18, 16); }
                        if (t == 25) { b.magic.wave(b.position(), 16, 1, 10); }
                    }),
                    move("granizo", Act.RAISE, 76, 140, 0, 40, 2, NEVER, (b, t) -> {
                        if (t >= 14 && t <= 58 && t % 5 == 4) { b.magic.circle(t % 15 == 4 ? b.anyone().position() : b.scatter(b.anyone().position(), 2, 8), 2.4, 22, 12); }
                    }),
                    move("esquirlas", Act.SLAM, 60, 120, 0, 40, 2, NEVER, (b, t) -> {
                        if (t == 26) { b.pose(Act.CAST); }
                        if (t != 12 && t != 38) { return; }
                        for (int i = 0; i < 7; i++) {
                            Vec3 way = b.aim().yRot((i - 3) * .42F + (t == 12 ? 0 : .21F));
                            b.magic.line(b.position().add(way.scale(2)), b.position().add(way.scale(23)), .95, 18, 13);
                        }
                    }),
                    // Two walls of ice turn around the middle while it rains.
                    move("invierno", Act.CHANNEL, 156, 330, 0, 40, 3, NEVER, (b, t) -> {
                        if (t == 1) { b.returnHome(); }
                        if (t == 6) { b.magic.hands(b.home(), ARENA, 2, b.getRandom().nextDouble() * Math.PI, b.getRandom().nextBoolean() ? .036 : -.036, 30, 112, 12); }
                        if (t == 56 || t == 86 || t == 116) { b.foes().forEach(foe -> b.magic.circle(foe.position(), 2.5, 22, 11)); }
                    }));
            case WOLF -> List.of(
                    claws(6.8, 12),
                    // It is gone, and it bites from behind.
                    move("acecho", Act.CHANNEL, 40, 70, 4, 40, 1, NEVER, (b, t) -> {
                        if (t == 6) { b.blinkBehind(4); b.snap(); }
                        if (t == 8) { b.pose(Act.SLASH); }
                        if (t == 17) { b.magic.sweep(b.aim(), 7, 14); }
                    }),
                    move("caceria", Act.THRUST, 66, 110, 5, 40, 1, NEVER, (b, t) -> {
                        if (t == 22 || t == 44) { b.pose(Act.THRUST); }
                        if (t == 1 || t == 23 || t == 45) { b.turn(); b.charge(18, 12, 8, 1.5, 12); }
                    }),
                    heavy("aullido", Act.RAISE, 52, 170, 0, 40, 1, NEVER, 50, (b, t) -> {
                        if (t == 16) { b.magic.circle(b.position(), 8, 26, 16); }
                        if (t == 42) { b.magic.wave(b.position(), 20, 1, 10); }
                    }),
                    move("jirones", Act.CAST, 62, 110, 0, 40, 2, NEVER, (b, t) -> {
                        if (t < 10 || t > 46 || t % 9 != 1) { return; }
                        for (var foe : b.foes()) {
                            Vec3 way = new Vec3(9, 0, 0).yRot(b.wobble(3.1F));
                            b.magic.line(foe.position().subtract(way), foe.position().add(way), .95, 17, 12);
                        }
                    }),
                    move("jauria", Act.RAISE, 74, 160, 0, 40, 2, NEVER, (b, t) -> {
                        if (t != 12) { return; }
                        double first = b.getRandom().nextDouble() * Math.TAU;
                        var foes = b.foes();
                        for (int i = 0; i < 8 && !foes.isEmpty(); i++) {
                            var foe = foes.get(i % foes.size());
                            b.magic.gate(round(foe.position(), 9, first + Math.TAU * i / 8).add(0, 1.6, 0), foe.getBoundingBox().getCenter(), 18 + i * 5, .85, 10, foe);
                        }
                    }),
                    // The shadow covers one half of the circle, and then the other.
                    move("eclipse", Act.CHANNEL, 112, 260, 0, 40, 3, NEVER, (b, t) -> {
                        if (t == 1) { b.returnHome(); b.divide(); }
                        if (t == 6) { b.magic.half(b.home(), b.side(), ARENA, 34, 18); }
                        if (t == 40) { b.magic.half(b.home(), b.side().scale(-1), ARENA, 28, 18); }
                        if (t == 72) { b.magic.circle(b.home(), 9, 28, 16); }
                    }));
            case SPHINX -> List.of(
                    claws(7.2, 12),
                    move("rayo", Act.THRUST, 40, 50, 0, 40, 1, 8, (b, t) -> { if (t == 5) { for (int i = -1; i <= 1; i++) { b.magic.line(b.position(), b.position().add(b.aim().yRot(i * .4F).scale(26)), 1, 15, 13); } } }),
                    // It strikes where they have been.
                    move("ayer", Act.CAST, 66, 90, 0, 40, 1, NEVER, (b, t) -> { if (t >= 12 && t <= 52 && t % 5 == 2) { b.foes().forEach(foe -> b.magic.circle(b.past(foe), 2.1, 14, 12)); } }),
                    heavy("acertijo", Act.SLAM, 44, 150, 0, 40, 1, NEVER, 46, (b, t) -> {
                        if (t == 12) { b.foes().forEach(foe -> { b.magic.donut(foe.position(), 2.6, 7.5, 26, 14); }); }
                        if (t == 20) { b.magic.wave(b.position(), 20, 4, 10); }
                    }),
                    move("cuadrante", Act.CHANNEL, 132, 250, 0, 40, 2, NEVER, (b, t) -> {
                        if (t == 1) { b.returnHome(); }
                        if (t == 6) { b.magic.hands(b.home(), ARENA, b.phase() > 2 ? 3 : 2, b.getRandom().nextDouble() * Math.PI, b.getRandom().nextBoolean() ? .04 : -.04, 30, 90, 12); }
                    }),
                    move("campanadas", Act.RAISE, 84, 170, 0, 40, 2, NEVER, (b, t) -> {
                        if (t != 14) { return; }
                        Vec3 middle = b.spot();
                        for (int i = 0; i < 12; i++) { b.magic.circle(round(middle, 6.4, Math.TAU * i / 12), 2, 16 + i * 3, 12); }
                        b.magic.circle(middle, 4.4, 58, 16);
                    }),
                    // The same blow twice: what was safe the first time is not safe the second.
                    move("vaiven", Act.CHANNEL, 118, 240, 0, 40, 3, NEVER, (b, t) -> {
                        if (t == 1) { b.returnHome(); }
                        if (t == 6) { b.magic.circle(b.home(), 9, 36, 17); }
                        if (t == 44) { b.magic.donut(b.home(), 8.5, ARENA, 30, 17); }
                        if (t == 78) { b.magic.circle(b.home(), 9, 28, 17); }
                    }),
                    move("ultima_hora", Act.CHANNEL, 176, 420, 0, 40, 4, NEVER, (b, t) -> {
                        if (t == 1) { b.returnHome(); b.divide(); }
                        if (t == 6 || t == 44 || t == 80 || t == 114) { b.magic.half(b.home(), b.side().yRot((float) (Math.PI / 2) * (t < 10 ? 0 : t < 50 ? 2 : t < 90 ? 1 : 3)), ARENA, 32, 18); }
                        if (t == 24 || t == 98) { b.foes().forEach(foe -> b.magic.circle(b.past(foe), 2.2, 24, 11)); }
                    }));
            case SOVEREIGN -> List.of(
                    claws(7.5, 12),
                    move("martillo", Act.SLAM, 46, 60, 0, 12, 1, 8, (b, t) -> {
                        if (t == 1) { b.magic.circle(b.ahead(5), 5, 13, 16); }
                        if (t == 14) { b.magic.wave(b.ahead(5), 18, 2, 10); }
                    }),
                    move("planetas", Act.RAISE, 58, 90, 5, 40, 1, NEVER, (b, t) -> {
                        if (t >= 16 && t <= 44 && t % 7 == 2) { b.turn(); b.magic.bolt(b.hand(), b.toTarget(), .62, .035, 70, 1.2F, 11, 3, b.anyone()); }
                    }),
                    heavy("caida", Act.LEAP, 48, 140, 6, 40, 1, 7, 44, (b, t) -> {
                        if (t == 6) { b.leap(b.spot(), 18, 6); b.magic.pull(b.landing(), 9, 17, .05); b.magic.circle(b.landing(), 5.4, 18, 17); }
                        if (t == 25) { b.magic.wave(b.position(), 18, 1, 10); }
                    }),
                    move("ingravidez", Act.RAISE, 88, 200, 0, 40, 2, NEVER, (b, t) -> {
                        if (t == 14) { b.foes().forEach(foe -> {
                            Vec3 at = foe.position();
                            b.magic.circle(at, 5, 26, 6, hit -> b.magic.effect(hit, MobEffects.LEVITATION, 26, 3));
                            b.magic.circle(at, 5, 58, 15);
                        }); }
                    }),
                    move("horizonte", Act.CHANNEL, 104, 250, 0, 40, 2, NEVER, (b, t) -> {
                        if (t == 1) { b.returnHome(); }
                        if (t == 4) { b.magic.pull(b.home(), ARENA, 74, .06); b.magic.zone(b.home(), 3, 10, 64, 6); b.magic.circle(b.home(), 9, 80, 19); }
                        if (t == 30 || t == 54) { b.foes().forEach(foe -> b.magic.circle(foe.position(), 2.3, 20, 10)); }
                    }),
                    move("mareas", Act.CHANNEL, 122, 260, 0, 40, 3, NEVER, (b, t) -> {
                        if (t == 1) { b.returnHome(); b.divide(); }
                        if (t == 6) { b.magic.half(b.home(), b.side(), ARENA, 34, 18); }
                        if (t == 42) { b.magic.half(b.home(), b.side().scale(-1), ARENA, 28, 18); }
                        if (t == 76) { b.magic.wave(b.home(), ARENA, 8, 11); }
                    }),
                    // Everything falls inwards: the edge, the middle, and the edge again.
                    move("colapso", Act.CHANNEL, 172, 420, 0, 40, 4, NEVER, (b, t) -> {
                        if (t == 1) { b.returnHome(); }
                        if (t == 6) { b.magic.donut(b.home(), 8, ARENA, 40, 18); }
                        if (t == 48) { b.magic.circle(b.home(), 9, 32, 18); }
                        if (t == 84) { b.magic.donut(b.home(), 8, ARENA, 34, 18); }
                        if (t == 122) { b.magic.hands(b.home(), ARENA, 4, b.getRandom().nextDouble() * Math.PI, b.getRandom().nextBoolean() ? .03 : -.03, 20, 28, 12); }
                    }));
        };
    }
}