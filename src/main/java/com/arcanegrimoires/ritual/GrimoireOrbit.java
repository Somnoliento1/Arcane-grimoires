package com.arcanegrimoires.ritual;

import net.minecraft.world.phys.Vec3;

public final class GrimoireOrbit {
    private GrimoireOrbit() {}

    public static double phase(double tick) {
        return tick * .039 % (Math.PI * 2);
    }

    public static Vec3 offset(double phase) {
        return new Vec3(1.1 * Math.cos(phase), 1.15 + .035 * Math.sin(phase * 2), 1.1 * Math.sin(phase));
    }
}
