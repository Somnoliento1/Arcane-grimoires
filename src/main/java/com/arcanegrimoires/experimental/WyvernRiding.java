package com.arcanegrimoires.experimental;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Pose and timing shared by the mounted entity and the renderer (model units are sixteenths). */
public final class WyvernRiding {
    public static final float SEAT_HEIGHT = 28.2F;
    public static final float SEAT_BACK = 8.5F;

    private WyvernRiding() {}

    public enum Attack {
        BITE(7, 17, 33), BREATH(32, 76, 200);

        public final int hit, duration, cooldown;

        Attack(int hit, int duration, int cooldown) {
            this.hit = hit;
            this.duration = duration;
            this.cooldown = cooldown;
        }

        // Zero means idle. One synchronized value carries the attack and its start to late observers.
        public long start(long tick) {
            return (tick + 1) * (this == BITE ? 1 : -1);
        }

        public static Attack from(long stamp) {
            return stamp == 0 ? null : stamp > 0 ? BITE : BREATH;
        }

        public static long age(long stamp, long tick) {
            return tick - (Math.abs(stamp) - 1);
        }
    }

    public static float climbPitch(float vertical, float horizontal) {
        float angle = (float) Math.toDegrees(Math.atan2(vertical, Math.max(.12F, horizontal)));
        return Mth.clamp(angle * .86F, 0F, 59F);
    }

    // Apply the inverse displacement of the saddle point under GeckoLib's T * Rz * Ry * Rx.
    public static Vector3f seatOffset(float pivotX, float pivotY, float pivotZ,
                                      float x, float y, float z, float pitch, float yaw, float roll) {
        float dx = -pivotX, dy = SEAT_HEIGHT - pivotY, dz = SEAT_BACK - pivotZ;
        Vector3f rotated = new Vector3f(dx, dy, dz).rotateX(pitch).rotateY(yaw).rotateZ(roll);
        return rotated.set(dx + x - rotated.x, dy - y - rotated.y, dz - z - rotated.z).div(16F);
    }

    public static float envelope(float time, float start, float peak, float release, float end) {
        return ease((time - start) / (peak - start)) * ease((end - time) / (end - release));
    }

    private static float ease(float x) {
        x = Mth.clamp(x, 0F, 1F);
        return x * x * (3F - 2F * x);
    }

    public static Vec3 aim(float yaw, float pitch) {
        return Vec3.directionFromRotation(Mth.clamp(pitch, -89F, 89F), yaw);
    }
}
