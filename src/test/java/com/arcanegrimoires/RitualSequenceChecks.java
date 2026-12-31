package com.arcanegrimoires;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.ritual.RitualOrder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.ritual.RitualSequence.*;

final class RitualSequenceChecks {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Ritual continuity or reveal order");
    }

    static void verify() {
        var random = RandomSource.create(95);
        for (var first : Grimoires.ALL) {
            long order = RitualOrder.shuffle(random);
            int winner = RitualOrder.slot(order, first);
            check(winner >= 0 && RitualOrder.book(order, winner) == first);
            int count = 0;
            for (int slot = 0; slot < 12; slot++) {
                check(visibility(slot, winner, 30) == 1);
                if (slot != winner) {
                    check(discardTime(slot, winner) == 52 + count++ * 6);
                    check(visibility(slot, winner, REVEAL) == 0);
                }
                check(visibility(slot, winner, SURPRISE) == 0);
            }
            check(count == 11 && visibility(winner, winner, REVEAL) == 1);
        }
        check(SECOND_REVEAL - 12 > SURPRISE && SURPRISE >= REVEAL + DELIVERED);
        check(duration(true) - duration(false) == SECOND_REVEAL - REVEAL);
        for (int yaw = 0; yaw < 360; yaw += 15) {
            Vec3 front = Vec3.directionFromRotation(0, yaw);
            check(orbit(front, 0, REVEAL).distanceTo(delivery(front, false, 0)) < 1e-6);
            for (boolean extra : new boolean[]{false,true}) {
                Vec3 portrait = delivery(front, extra, 0);
                check(Math.abs(portrait.y - 2.7) < 1e-6 && Math.abs(portrait.horizontalDistance() - 2.2) < .001);
                check(portrait.equals(delivery(front, extra, FLIGHT)));
                for (int frame = -18*4; frame < DELIVERED*4; frame++) {
                    float t = frame / 4F;
                    check(delivery(front, extra, t).distanceTo(delivery(front, extra, t+.25F)) < .09);
                }
                check(delivery(front, extra, BURST).y > 2);
            }
        }
        check(search(-1) < 0 && search(0) == 0 && Math.abs(search(IGNITE) - RitualOrder.SIZE) < 1e-6);
        for (int t = 1; t <= IGNITE; t++) check(search(t) > search(t - 1));
        check(IGNITE < FLIGHT && FLIGHT < OPEN && OPEN < BURST && BURST < DELIVERED);
        check(rotation(1) < .001 && Math.abs(rotation(REVEAL) - Math.TAU * 2) < 1e-7);
        System.out.println("Ritual: checked every winner, eleven discards and both flight paths.");
    }
}
