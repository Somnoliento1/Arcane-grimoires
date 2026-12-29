package com.arcanegrimoires.workshop;

import net.minecraft.world.phys.Vec3;

public final class WorkshopChecks {
    private WorkshopChecks() {}

    public static void verify() {
        check(ManaCondenserItem.transfer(true, 0, 70, 100) == 70 && ManaCondenserItem.transfer(true, 80, 70, 100) == 20, "storing stops when full");
        check(ManaCondenserItem.transfer(false, 90, 60, 100) == 40 && ManaCondenserItem.transfer(false, 0, 0, 100) == 0, "taking stops at a full reserve");
        check(GearGrenadeEntity.damage(0) == GearGrenadeEntity.DAMAGE && GearGrenadeEntity.damage(GearGrenadeEntity.RADIUS) == 0, "grenade reach");
        check(GearGrenadeEntity.damage(3.99) > 3.9F && GearGrenadeEntity.damage(2) > GearGrenadeEntity.damage(3), "grenade falloff");
        check(PocketTurretItem.COOLDOWN_TICKS > PocketTurretEntity.LIFE_TICKS, "one turret at a time");
        // A player reeled from the farthest hook arrives before the pull gives up, and never at a speed the server rejects.
        Vec3 at = Vec3.ZERO, speed = Vec3.ZERO, hook = new Vec3(20, 19, 5);
        int ticks = 0;
        while (at.distanceTo(hook) > 1.7 && ticks++ < 60) {
            speed = GrappleHookEntity.reel(speed, hook.subtract(at));
            check(speed.length() < 1.6, "reel speed");
            at = at.add(speed);
        }
        check(ticks < 45, "the reel arrives, " + ticks);
        System.out.println("Verificados los artefactos del gnomo.");
    }

    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
