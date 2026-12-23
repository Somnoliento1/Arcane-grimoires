package com.arcanegrimoires.experimental;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Movement in rider-view coordinates, independent of the animation or mount's body yaw. */
final class WyvernFlightMotion {
    enum Style { FLAP, GLIDE, DIVE }

    private WyvernFlightMotion() {}

    static Vec3 steer(Vec3 previous, float yaw, float pitch, Vec3 input, boolean saddled,
                      boolean boost, boolean rising, double launchLift) {
        return steer(previous, yaw, pitch, input, saddled, boost, rising, launchLift, 0);
    }

    // A full tuck takes about fourteen blocks of actual descent. No charge for staring at the
    // ground while stationary, or for pitching repeatedly up and down in level flight.
    static double diveEnergy(double energy, double verticalSpeed, float pitch, double forward,
                             boolean climbing, boolean blocked) {
        if (blocked || forward < 0) return 0;
        double tuck = Mth.clamp((pitch - 35) / 30.0, 0, 1);
        double gain = climbing ? 0 : Math.max(0, -verticalSpeed) * tuck / 14;
        return Mth.clamp(energy + (gain > 0 ? gain : climbing || pitch < -8 ? -.11 : -.035), 0, 1);
    }

    static Vec3 steer(Vec3 previous, float yaw, float pitch, Vec3 input, boolean saddled,
                      boolean boost, boolean rising, double launchLift, double energy) {
        double look = Math.toRadians(Mth.clamp(pitch, -89F, 89F));
        double forward = Mth.clamp(input.z, -1, 1);
        double strafe = Mth.clamp(input.x, -1, 1);
        double descent = descentWeight(pitch, boost);
        double speed = (saddled ? .78 : .60) * (boost ? 1.50 : 1.0);
        if (forward >= 0 && !rising) speed *= 1 + .32 * descent;

        // Convert stored descent into forward glide on pull-out. Speed tapers off even if W stays down.
        double carry = !rising && forward >= 0 ? energy * (saddled ? 1 : .77) : 0;
        speed += carry * (boost ? .40 : .59);

        // The mouse sets the desired flight vector immediately. Momentum makes the turn gradual.
        double throttle = forward < 0 ? forward * .45 : forward;
        if (forward == 0 && !rising) throttle = .44 * descent + .36 * carry;
        Vec3 heading = Vec3.directionFromRotation(0, yaw);
        Vec3 lateral = new Vec3(heading.z, 0, -heading.x);
        double along = throttle > 0 ? throttle * Math.cos(look) : throttle;
        double sideways = strafe * (saddled ? .68 : .52);
        double up = throttle > 0 ? -Math.sin(look) * throttle : 0;
        double length = Math.sqrt(along * along + sideways * sideways + up * up);
        double divisor = Math.max(1, length);
        Vec3 desired = heading.scale(along * speed / divisor).add(lateral.scale(sideways * speed / divisor));
        double vertical = up * speed / divisor;
        // Release W to drift and descend gently; a positive look angle makes the glide progressive.
        if (Math.abs(throttle) < .015) vertical = saddled ? -.035 : -.075;
        if (rising) vertical = Math.max(vertical, saddled ? .34 : .27);
        else if (launchLift > 0) vertical = Mth.lerp(launchLift, vertical, Math.max(vertical, saddled ? .28 : .23));

        // Preserve forward momentum when levelling out of a dive, without slowing steering.
        double horizontalResponse = saddled ? .45 : .25;
        double pullOut = carry * (1 - descent);
        horizontalResponse += .15 * pullOut;
        if (forward > 0 && Math.abs(strafe) < .01 && previous.dot(heading) > desired.horizontalDistance()
                && Math.abs(previous.dot(lateral)) < .08) horizontalResponse *= .48;
        double verticalResponse = (saddled ? .48 : .28) + .21 * pullOut;
        if (Math.abs(throttle) < .015 && Math.abs(strafe) < .01) horizontalResponse *= .78;
        Vec3 velocity = new Vec3(Mth.lerp(horizontalResponse, previous.x, desired.x),
                Mth.lerp(verticalResponse, previous.y, vertical),
                Mth.lerp(horizontalResponse, previous.z, desired.z));
        double max = saddled ? (boost ? 1.50 : 1.04) : (boost ? 1.16 : .80);
        max += carry * (boost ? .40 : .59);
        // As boost is released, let momentum decay instead of snapping to the slower cap.
        return velocity.length() > max && velocity.length() > previous.length()
                ? velocity.normalize().scale(max) : velocity;
    }

    static double descentWeight(float pitch, boolean boost) {
        double start = boost ? 3 : 8;
        double fraction = Mth.clamp((pitch - start) / 38.0, 0, 1);
        return fraction * fraction * (3 - 2 * fraction);
    }

    static Style glideOut(Style style, float pitch, double forward, boolean rising, double horizontalSpeed,
                          boolean saddled, boolean boost) {
        if (style != Style.FLAP || rising || forward < 0 || pitch < -5) return style;
        double cruise = (saddled ? .78 : .60) * (boost ? 1.50 : 1.0);
        return horizontalSpeed > cruise + .055 ? Style.GLIDE : style;
    }

    static Style style(Style current, float pitch, double forward, boolean boost, boolean rising,
                       double verticalSpeed) {
        // Hysteresis prevents repeated changes when the mouse hovers around either threshold.
        if (rising || forward > 0 && pitch < -5 || verticalSpeed > .10) return Style.FLAP;
        if (forward < 0) return Style.FLAP;
        float diveAngle = current == Style.DIVE ? 33F : 44F;
        if (pitch >= diveAngle && verticalSpeed <= .04) return Style.DIVE;
        float glideAngle = boost ? 5F : 12F;
        if (current != Style.FLAP) glideAngle -= 4F;
        if (pitch > glideAngle || forward == 0 && pitch >= -10F) return Style.GLIDE;
        return Style.FLAP;
    }
}
