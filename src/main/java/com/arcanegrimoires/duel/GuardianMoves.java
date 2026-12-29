package com.arcanegrimoires.duel;

import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** What each guardian can do. Damage is in health points before armor, times in ticks and distances in blocks. */
final class GuardianMoves {
    private GuardianMoves() {}

    interface Play { void at(GuardianEntity self, int tick); }

    /**
     * @param ticks how long it keeps the guardian busy
     * @param again how long until the same move can come back
     * @param lock  the tick from which it stops turning towards its challenger
     * @param late  kept for when it has less than half of its health
     */
    record Move(Act act, int ticks, int again, double near, double far, int lock, boolean late, Play play) {}

    private static Move move(Act act, int ticks, int again, double near, double far, int lock, Play play) {
        return new Move(act, ticks, again, near, far, lock, false, play);
    }

    private static Move late(Act act, int ticks, int again, double near, double far, int lock, Play play) {
        return new Move(act, ticks, again, near, far, lock, true, play);
    }

    static List<Move> of(Guardian guardian) {
        return switch (guardian) {
            case IGNAR -> List.of(
                    // Two cuts; the second one splits the ground.
                    move(Act.SLASH, 40, 34, 0, 5, 14, (g, t) -> {
                        if (t == 9) { g.magic.sweep(g.aim(), 4.4, 11); }
                        if (t == 17) { g.pose(Act.BACKHAND); }
                        if (t == 18) { g.magic.line(g.position(), g.ahead(11), .9, 9, 12); }
                        if (t == 26) { g.magic.sweep(g.aim(), 4.4, 11); }
                    }),
                    // Embers rain and keep burning.
                    move(Act.RAISE, 52, 130, 0, 26, 99, (g, t) -> {
                        if (t >= 10 && t <= 34 && t % 5 == 0) {
                            Vec3 at = t == 10 || t == 30 ? g.spot() : g.scatter(g.spot(), 2, 5);
                            g.magic.circle(at, 2.1, 20, 10);
                            g.magic.zone(at, 1.8, 21, 60, 3);
                        }
                    }),
                    move(Act.LEAP, 48, 110, 6, 24, 8, (g, t) -> {
                        if (t == 6) { g.leap(g.spot(), 18, 5); g.magic.circle(g.landing(), 3.4, 18, 15); }
                        if (t == 25) { g.magic.wave(g.position(), 8, 0, 9); }
                    }),
                    late(Act.SLAM, 50, 150, 0, 16, 10, (g, t) -> {
                        if (t == 12) { for (int i = -2; i <= 2; i++) { g.magic.line(g.position(), g.position().add(g.aim().yRot(i * .5F).scale(14)), .9, 16, 13); } }
                        if (t == 14) { g.magic.wave(g.position(), 7, 14, 9); }
                    }));
            case CEFIRA -> List.of(
                    // Three dashes through whoever is in front.
                    move(Act.THRUST, 58, 70, 3, 16, 99, (g, t) -> {
                        int beat = t % 18;
                        if (t >= 54) { return; }
                        if (beat == 0 || t == 1) { g.pose(Act.THRUST); }
                        if (beat == 2) { g.turn(); g.dash(Math.min(13, g.gap() + 5), 10, 4, .9, 9); }
                    }),
                    move(Act.CAST, 34, 60, 4, 26, 10, (g, t) -> { if (t == 12) { g.volley(5, .22, 1.05, 0, 7); } }),
                    move(Act.SLASH, 34, 28, 0, 5, 14, (g, t) -> {
                        if (t == 9 || t == 25) { g.magic.sweep(g.aim(), 4.6, 9); }
                        if (t == 17) { g.pose(Act.BACKHAND); }
                    }),
                    // The eye drags first and bursts later.
                    move(Act.CHANNEL, 58, 170, 0, 11, 99, (g, t) -> {
                        if (t == 4) { g.magic.pull(g.position(), 12, 30, .075); g.magic.circle(g.position(), 5.5, 38, 14); }
                    }),
                    late(Act.RAISE, 40, 200, 0, 24, 99, (g, t) -> {
                        if (t == 18) {
                            for (int i = 0; i < 4; i++) {
                                g.magic.bolt(g.hand(), g.aim().yRot((i - 1.5F) * 1.1F), .26, .10, 150, 1.3F, 8, 0, g.getTarget());
                            }
                        }
                    }));
            case TECTUS -> List.of(
                    // The hammer gets stuck: that is the time to strike back.
                    move(Act.SLAM, 74, 60, 0, 5.5, 8, (g, t) -> {
                        if (t == 1) { g.magic.circle(g.ahead(2.6), 3.2, 13, 16); }
                        if (t == 14) { g.magic.wave(g.ahead(2.6), 9, 1, 10); g.expose(56); }
                    }),
                    // Pillars walk towards the challenger.
                    move(Act.CAST, 46, 80, 4, 24, 10, (g, t) -> {
                        if (t == 10) {
                            for (int i = 0; i < 7; i++) { g.magic.circle(g.position().add(g.aim().scale(2.8 + i * 2.7)), 1.7, 10 + i * 5, 12); }
                        }
                    }),
                    move(Act.RAISE, 56, 150, 0, 26, 99, (g, t) -> {
                        if (t >= 12 && t <= 40 && t % 4 == 0) { g.magic.circle(t % 12 == 0 ? g.spot() : g.scatter(g.spot(), 1.5, 6), 1.9, 22, 11); }
                    }),
                    late(Act.SLAM, 96, 190, 0, 12, 99, (g, t) -> {
                        if (t == 24 || t == 48) { g.pose(Act.SLAM); }
                        if (t == 14 || t == 38 || t == 62) { g.magic.wave(g.position(), 13, 0, 11); }
                        if (t == 62) { g.expose(34); }
                    }));
            case NEREA -> List.of(
                    move(Act.THRUST, 40, 50, 0, 15, 8, (g, t) -> {
                        if (t == 4) { for (int i = -1; i <= 1; i++) { g.magic.line(g.position(), g.position().add(g.aim().yRot(i * .42F).scale(15)), .8, 14, 12); } }
                    }),
                    // A whole wave: too wide to walk out of late.
                    move(Act.CAST, 48, 120, 4, 22, 10, (g, t) -> { if (t == 10) { g.magic.line(g.position(), g.ahead(20), 3.2, 26, 14); } }),
                    move(Act.RAISE, 40, 100, 4, 26, 99, (g, t) -> {
                        if (t >= 14 && t <= 30 && t % 4 == 2) { g.magic.bolt(g.hand(), g.aim().yRot(g.wobble(1.1F)).add(0, .25, 0), .42, .13, 110, .75F, 7, 0, g.getTarget()); }
                    }),
                    late(Act.CHANNEL, 76, 220, 0, 14, 99, (g, t) -> {
                        if (t == 4) { g.magic.pull(g.position(), 14, 52, .07); g.magic.circle(g.position(), 6.5, 56, 17); }
                        if (t == 24 || t == 40) { g.magic.wave(g.position(), 13, 0, 8); }
                    }));
            case VOLKAR -> List.of(
                    // Whoever hits him before the first bolt makes it fall on him.
                    move(Act.RAISE, 62, 90, 0, 26, 99, (g, t) -> {
                        if (t == 1) { g.brittle(17); }
                        if (t >= 18 && t <= 50 && t % 7 == 4) {
                            g.magic.circle(g.spot(), 2, 15, 13);
                            if (g.weakened()) { g.magic.zone(g.spot(), 1.6, 16, 50, 3); }
                        }
                    }),
                    move(Act.THRUST, 34, 45, 4, 26, 6, (g, t) -> { if (t == 3) { g.magic.line(g.position(), g.ahead(24), .7, 13, 14); } }),
                    move(Act.THRUST, 34, 70, 5, 22, 99, (g, t) -> {
                        if (t == 4) { g.blinkBehind(2.6); g.turn(); }
                        if (t == 6) { g.pose(Act.SLASH); }
                        if (t == 15) { g.magic.sweep(g.aim(), 4.2, 12); }
                    }),
                    move(Act.SLASH, 28, 28, 0, 4.6, 6, (g, t) -> { if (t == 9) { g.magic.sweep(g.aim(), 4.4, 11); } }),
                    late(Act.RAISE, 70, 180, 0, 24, 99, (g, t) -> {
                        if (t == 18 || t == 40) {
                            Vec3 middle = g.spot();
                            for (int i = 0; i < 4; i++) {
                                Vec3 way = new Vec3(1, 0, 0).yRot((float) (Math.PI / 4 * (i + (t == 18 ? 0 : .5)))).scale(11);
                                g.magic.line(middle.subtract(way), middle.add(way), .75, 18, 13);
                            }
                        }
                    }));
            case SYLVARA -> List.of(
                    // The roots hold whoever stays on them.
                    move(Act.SLAM, 40, 70, 0, 24, 99, (g, t) -> {
                        if (t == 12) { g.magic.circle(g.spot(), 2.7, 17, 10, hit -> g.magic.effect(hit, net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 26, 6)); }
                    }),
                    move(Act.SLASH, 38, 40, 0, 10, 8, (g, t) -> {
                        if (t == 1) { g.magic.line(g.position(), g.ahead(9.5), .9, 9, 10); }
                        if (t == 14) { g.turn(); }
                        if (t == 17) { g.pose(Act.BACKHAND); g.magic.line(g.position(), g.ahead(9.5), .9, 9, 10); }
                    }),
                    move(Act.CAST, 40, 55, 4, 26, 10, (g, t) -> { if (t == 12 || t == 24) { g.volley(t == 12 ? 5 : 6, .16, .95, 0, 6); } }),
                    late(Act.RAISE, 60, 170, 0, 22, 99, (g, t) -> {
                        if (t >= 16 && t <= 46 && t % 6 == 4) {
                            Vec3 at = g.scatter(g.spot(), 0, 6);
                            g.magic.circle(at, 2, 18, 9);
                            g.magic.zone(at, 2.2, 20, 90, 2);
                        }
                    }));
            case HIELA -> List.of(
                    move(Act.CAST, 50, 55, 4, 26, 99, (g, t) -> {
                        if (t == 8 || t == 18 || t == 28) { g.turn(); g.magic.line(g.position(), g.ahead(18), .75, 14, 11); }
                    }),
                    // Only the eye of the storm, next to her, is safe; and there she can be hurt.
                    move(Act.CHANNEL, 66, 170, 0, 15, 99, (g, t) -> {
                        if (t == 2) { g.magic.donut(g.position(), 3.6, 16, 46, 17); g.expose(62); g.hint(); }
                    }),
                    move(Act.THRUST, 30, 34, 0, 5.5, 5, (g, t) -> { if (t == 1) { g.magic.line(g.position(), g.ahead(6), 1, 9, 12); } }),
                    move(Act.RAISE, 40, 80, 5, 26, 10, (g, t) -> { if (t == 18) { g.volley(5, .2, .8, .05, 7); } }),
                    late(Act.CHANNEL, 84, 210, 0, 15, 99, (g, t) -> {
                        if (t == 2) { g.magic.donut(g.position(), 3.6, 16, 42, 17); g.expose(80); }
                        if (t == 45) { g.magic.circle(g.position(), 4.6, 22, 15); }
                    }));
            case UMBRA -> List.of(
                    move(Act.SLASH, 40, 50, 4, 24, 99, (g, t) -> {
                        if (t == 1) { g.blinkBehind(2.4); g.turn(); }
                        if (t == 5) { g.pose(Act.SLASH); }
                        if (t == 14) { g.magic.sweep(g.aim(), 4.6, 13); }
                    }),
                    move(Act.SLASH, 36, 30, 0, 5, 14, (g, t) -> {
                        if (t == 9 || t == 25) { g.magic.sweep(g.aim(), 4.8, 10); }
                        if (t == 17) { g.pose(Act.BACKHAND); }
                    }),
                    // Wounds cross where the challenger stands.
                    move(Act.CAST, 54, 80, 0, 26, 99, (g, t) -> {
                        if (t >= 10 && t <= 38 && t % 7 == 3) {
                            Vec3 way = new Vec3(1, 0, 0).yRot(g.wobble(3.1F)).scale(8);
                            g.magic.line(g.spot().subtract(way), g.spot().add(way), .8, 16, 12);
                        }
                    }),
                    late(Act.RAISE, 56, 170, 0, 22, 99, (g, t) -> {
                        if (t == 14) { g.magic.circle(g.spot(), 5.5, 30, 16); }
                        if (t == 30) { g.volley(3, .5, .55, .09, 7); }
                    }));
            case ASTRAEL -> List.of(
                    move(Act.CAST, 44, 60, 4, 28, 99, (g, t) -> {
                        if (t >= 12 && t <= 27 && t % 3 == 0) { g.magic.bolt(g.hand(), g.aim().yRot(g.wobble(1.4F)).add(0, .3, 0), .72, .11, 80, .4F, 6, 0, g.getTarget()); }
                    }),
                    // The sky lets go of its stars around the challenger.
                    move(Act.RAISE, 50, 100, 0, 28, 99, (g, t) -> {
                        if (t == 12) { for (int i = 0; i < 6; i++) { g.magic.circle(g.spot().add(new Vec3(4.2, 0, 0).yRot((float) (Math.TAU * i / 6))), 2.1, 20, 11); } }
                        if (t == 30) { g.magic.circle(g.spot(), 2.6, 18, 12); }
                    }),
                    // Throws the challenger upwards.
                    move(Act.SLAM, 42, 90, 0, 24, 99, (g, t) -> {
                        if (t == 12) { g.magic.circle(g.spot(), 2.8, 20, 9, hit -> g.magic.shove(hit, new Vec3(0, 1.05, 0))); }
                    }),
                    move(Act.THRUST, 32, 40, 0, 18, 7, (g, t) -> { if (t == 3) { g.magic.line(g.position(), g.ahead(18), .8, 12, 12); } }),
                    late(Act.CHANNEL, 90, 240, 0, 24, 99, (g, t) -> {
                        if (t == 4) {
                            Vec3 hole = g.position().add(g.aim().scale(Math.min(8, g.gap())));
                            g.magic.pull(hole, 13, 62, .085);
                            g.magic.zone(hole, 1.7, 8, 56, 5);
                            g.magic.circle(hole, 5.5, 66, 18);
                        }
                    }));
            case EON -> List.of(
                    // The floor becomes a dial: walk with the hands or jump over them.
                    move(Act.CHANNEL, 112, 210, 0, 11, 99, (g, t) -> {
                        if (t == 4) { g.magic.hands(g.position(), 11, g.weakened() ? 3 : 2, Math.atan2(g.aim().z, g.aim().x) + 1, g.getRandom().nextBoolean() ? .052 : -.052, 24, 80, 10); }
                    }),
                    // Strikes where the challenger has been.
                    move(Act.CAST, 60, 90, 0, 26, 99, (g, t) -> { if (t >= 12 && t <= 44 && t % 5 == 2) { g.magic.circle(g.pastSpot(), 1.8, 14, 11); } }),
                    move(Act.THRUST, 34, 45, 3, 22, 7, (g, t) -> { if (t == 3) { g.magic.line(g.position(), g.ahead(20), .7, 13, 12); } }),
                    move(Act.SLASH, 36, 30, 0, 4.8, 14, (g, t) -> {
                        if (t == 9 || t == 25) { g.magic.sweep(g.aim(), 4.5, 10); }
                        if (t == 17) { g.pose(Act.BACKHAND); }
                    }),
                    // The same instant, struck twelve times.
                    late(Act.RAISE, 70, 190, 0, 24, 99, (g, t) -> {
                        if (t == 14) {
                            Vec3 middle = g.spot();
                            for (int i = 0; i < 12; i++) { g.magic.circle(middle.add(new Vec3(5.5, 0, 0).yRot((float) (-Math.TAU * i / 12))), 1.7, 16 + i * 3, 11); }
                            g.magic.circle(middle, 3.4, 56, 15);
                        }
                    }));
            case MAGNA -> List.of(
                    move(Act.LEAP, 50, 90, 5, 24, 8, (g, t) -> {
                        if (t == 6) { g.leap(g.spot(), 18, 7); g.magic.circle(g.landing(), 4, 18, 16); }
                        if (t == 25) { g.magic.wave(g.position(), 8, 0, 9); }
                    }),
                    // Small planets that burst where they fall.
                    move(Act.RAISE, 44, 75, 5, 28, 99, (g, t) -> {
                        if (t == 18 || t == 25 || t == 32) { g.magic.bolt(g.hand(), g.toTarget(), .6, .03, 60, 1.1F, 11, 2.8F, g.getTarget()); }
                    }),
                    move(Act.CAST, 48, 95, 0, 24, 99, (g, t) -> {
                        if (t == 10) { g.magic.pull(g.spot(), 6, 22, .05); g.magic.circle(g.spot(), 3.4, 26, 14); }
                    }),
                    move(Act.SLAM, 40, 34, 0, 5, 8, (g, t) -> { if (t == 1) { g.magic.circle(g.ahead(2.4), 3, 13, 13); } }),
                    // First there is no weight, and then there is too much.
                    late(Act.RAISE, 80, 200, 0, 22, 99, (g, t) -> {
                        if (t == 12) {
                            Vec3 middle = g.spot();
                            g.magic.circle(middle, 5.5, 26, 6, hit -> g.magic.effect(hit, net.minecraft.world.effect.MobEffects.LEVITATION, 26, 3));
                            g.magic.circle(middle, 5.5, 56, 16);
                        }
                    }));
        };
    }

    /** The relic of each guardian repeats the stroke that made it known. */
    static boolean relic(DuelMagic magic, net.minecraft.server.level.ServerPlayer player) {
        Vec3 aim = Vec3.directionFromRotation(0, player.getYRot()), feet = player.position();
        LivingEntity seen = Relics.aimed(player, magic, 24);
        Vec3 spot = seen != null ? seen.position() : Relics.aimedFloor(player, magic, 20);
        switch (magic.style) {
            case IGNAR -> { for (int i = -1; i <= 1; i++) { magic.line(feet, feet.add(aim.yRot(i * .35F).scale(14)), 1.1, 6, 16); } }
            case CEFIRA -> Relics.dash(magic, player, aim, 10);
            case TECTUS -> { magic.circle(feet.add(aim.scale(2.4)), 3.6, 5, 20); magic.wave(feet.add(aim.scale(2.4)), 10, 6, 12); }
            case NEREA -> {
                for (int i = -1; i <= 1; i++) { magic.line(feet, feet.add(aim.yRot(i * .42F).scale(15)), 1, 6, 14); }
                magic.effect(player, net.minecraft.world.effect.MobEffects.ABSORPTION, 240, 2);
            }
            case VOLKAR -> {
                var victims = magic.around(spot, 9).stream().sorted(java.util.Comparator.comparingDouble(hit -> hit.position().distanceToSqr(spot))).limit(5).toList();
                if (victims.isEmpty()) { return false; }
                for (int i = 0; i < victims.size(); i++) { magic.circle(victims.get(i).position(), 2, 5 + i * 3, 16); }
            }
            case SYLVARA -> magic.circle(spot, 4, 8, 12, hit -> {
                magic.effect(hit, net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 60, 6);
                player.heal(2);
            });
            case HIELA -> magic.donut(feet, 2, 10, 8, 17);
            case UMBRA -> {
                if (seen == null) { return false; }
                Vec3 behind = Vec3.directionFromRotation(0, seen.getYRot()).scale(-(1.4 + seen.getBbWidth() * .5));
                if (!magic.blink(player, seen.position().add(behind))) { return false; }
                Vec3 face = seen.position().subtract(player.position()).multiply(1, 0, 1).normalize();
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), (float) Math.toDegrees(Math.atan2(-face.x, face.z)), player.getXRot());
                magic.sweep(face, 4, 22);
            }
            case ASTRAEL -> { magic.pull(spot, 9, 50, .12); magic.zone(spot, 2, 8, 42, 5); magic.circle(spot, 5, 52, 20); }
            case EON -> {
                magic.hands(feet, 8, 3, 0, .12, 4, 70, 11);
                Relics.hasten(player, 160);
            }
            case MAGNA -> {
                magic.circle(spot, 4.5, 8, 6, hit -> magic.shove(hit, new Vec3(0, 1.9, 0)));
                magic.circle(spot, 4.5, 26, 20);
            }
        }
        return true;
    }
}
