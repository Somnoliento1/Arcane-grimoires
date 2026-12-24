package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.SteelCue;
import com.arcanegrimoires.net.SteelCue.Kind;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Arsenal del Rey: a crown of twelve weapons that sends three of them after every basic attack. */
public final class RoyalArsenal {
    public static final int DURATION = 300, CROWN = 12, VOLLEY = 3;
    public static final float DAMAGE = 3.4F;
    private static final double REACH = 16;
    private static final Map<ServerPlayer, RoyalArsenal> ACTIVE = new IdentityHashMap<>();

    private final Cast cast;
    private final long end;
    private int thrown;

    private RoyalArsenal(Cast cast) {
        this.cast = cast;
        end = cast.level.getGameTime() + DURATION;
    }

    public static void start(Cast cast) {
        if (TwinBlades.linked(cast.player)) { cast.fail("Las espadas gemelas ya están con vos."); return; }
        stop(cast.player);
        var arsenal = new RoyalArsenal(cast);
        ACTIVE.put(cast.player, arsenal);
        SpellEffects.onBasicAttack(cast.player, DURATION, (target, amount) -> arsenal.volley(target));
        SteelCue.sendAroundCaster(cast, arsenal.cue());
        cast.sound(SoundEvents.TRIDENT_RETURN, cast.eye, 1.1F, .7F);
        cast.sound(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), cast.eye, 1, .9F);
        cast.schedule(DURATION, age -> ACTIVE.get(cast.player) == arsenal, arsenal::finish, false);
    }

    static void stop(ServerPlayer player) {
        var arsenal = ACTIVE.get(player);
        if (arsenal != null) { arsenal.finish(); }
    }

    static void snapshot(ServerPlayer player, List<SteelCue> cues) {
        var arsenal = ACTIVE.get(player);
        if (arsenal != null && player.level() == arsenal.cast.level) { cues.add(arsenal.cue()); }
    }

    /** Successive throws leave from distant places of the crown. */
    static int crownSlot(int thrown) { return thrown * 5 % CROWN; }

    public static Vec3 crownDirection(float yaw, int slot) {
        Vec3 forward = Vec3.directionFromRotation(0, yaw);
        double angle = Math.PI * slot / (CROWN - 1);
        return new Vec3(-forward.z * Math.cos(angle), Math.sin(angle), forward.x * Math.cos(angle));
    }

    /** Grip of a weapon resting in the crown, which always stands behind the wielder's current heading. */
    public static Vec3 crownPoint(Vec3 feet, float yaw, int slot) {
        return feet.add(0, 1.15, 0).subtract(Vec3.directionFromRotation(0, yaw).scale(.62))
                .add(crownDirection(yaw, slot).scale(1.02));
    }

    static int flightTicks(double distance) { return Math.clamp((int) Math.ceil(distance / 1.1), 5, 10); }

    private void volley(LivingEntity target) {
        if (ACTIVE.get(cast.player) != this) { return; }
        for (int i = 0; i < VOLLEY; i++) {
            int slot = crownSlot(thrown++);
            Vec3 origin = crownPoint(cast.player.position(), cast.player.getYRot(), slot);
            Vec3 center = target.getBoundingBox().getCenter();
            int flight = flightTicks(origin.distanceTo(center)) + i;
            SteelCue.send(cast, Kind.THROW, origin, center, slot, flight, target.getId());
            cast.later(flight + 1, age -> {
                if (age == flight) { strike(target); }
                return true;
            });
        }
        cast.sound(SoundEvents.TRIDENT_THROW.value(), cast.player.getEyePosition(), .6F, 1.35F);
    }

    private void strike(LivingEntity target) {
        if (target.distanceTo(cast.player) <= REACH && cast.spectralDamage(target, DAMAGE)) {
            cast.fx(target.getBoundingBox().getCenter(), 4);
            cast.sound(SoundEvents.TRIDENT_HIT, target.position(), .4F, 1.5F);
        }
    }

    private void finish() {
        if (!ACTIVE.remove(cast.player, this)) { return; }
        SteelCue.sendAroundCaster(cast, SteelCue.of(cast, Kind.ARSENAL, cast.player.position(), Vec3.ZERO, 0, 0, 0));
    }

    private SteelCue cue() {
        return SteelCue.of(cast, Kind.ARSENAL, cast.player.position(), Vec3.ZERO,
                (int) Math.max(0, end - cast.level.getGameTime()), 0, 0);
    }
}
