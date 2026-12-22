package com.arcanegrimoires.client.vfx;

public final class OrbitChecks {
    private OrbitChecks() {}

    public static void verify() {
        for (int step = 0; step < 24; step++) {
            double phase = step * Math.PI / 12;
            var first = com.arcanegrimoires.ritual.GrimoireOrbit.offset(phase);
            var second = com.arcanegrimoires.ritual.GrimoireOrbit.offset(phase + Math.PI);
            if (Math.abs(first.horizontalDistance() - 1.1) > 1e-8
                    || Math.abs(second.horizontalDistance() - 1.1) > 1e-8
                    || first.add(second).horizontalDistance() > 1e-8
                    || Math.abs(first.y - 1.15) > .036 || Math.abs(first.y - second.y) > 1e-8) {
                throw new AssertionError("Both tomes must orbit opposite one another at chest height");
            }
        }
    }
}

