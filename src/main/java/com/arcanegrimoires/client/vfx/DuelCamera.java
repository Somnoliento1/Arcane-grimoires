package com.arcanegrimoires.client.vfx;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** What the blows of a duel do to the head of whoever is close. */
public final class DuelCamera {
    private DuelCamera() {}

    public static Vec3 shake(Entity viewer, float partial) { return DuelView.shake(viewer, partial); }
}
