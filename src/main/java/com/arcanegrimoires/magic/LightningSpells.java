package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.CrimsonCue;
import com.arcanegrimoires.net.CrimsonCue.Kind;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Relámpago Carmesí. The quick techniques leave charges on the enemy, see {@link StaticCharge},
 * and the great ones spend them.
 */
public final class LightningSpells {
    public static final int CHAIN_LINKS = 4, CHAIN_DELAY = 2, CONVULSION = 60, OVERLOAD_BURST = 44;
    public static final int JUDGMENT_DELAY = 20, ECHO_WAIT = 7, ECHO_GAP = 3, MAX_ECHOES = 8;
    public static final double CHAIN_RANGE = 20, CHAIN_REACH = 6, BLINK_RANGE = 8, HUNT_RANGE = 20, BEHIND = 1.25;
    public static final double OVERLOAD_RADIUS = 8, BURST_RADIUS = 3.2, JUDGMENT_RADIUS = 4.7, ECHO_REACH = 18, ECHO_RADIUS = 1.7;
    public static final float BURST_DAMAGE = 13, SPLASH_DAMAGE = 6, JUDGMENT_DAMAGE = 29, ECHO_DAMAGE = 10;

    private LightningSpells() {}

    public static void stop(ServerPlayer player) {
        MagneticField.stop(player);
        ThunderSpears.stop(player);
        ThunderGod.stop(player);
        PlasmaStorm.stop(player);
    }

    /** What someone who starts seeing this player now has missed. */
    public static List<CrimsonCue> snapshots(ServerPlayer player) {
        var cues = new ArrayList<CrimsonCue>(4);
        MagneticField.snapshot(player, cues);
        ThunderSpears.snapshot(player, cues);
        ThunderGod.snapshot(player, cues);
        PlasmaStorm.snapshot(player, cues);
        return cues;
    }

    /** The key acts on the running technique instead of casting it again. */
    public static boolean press(ServerPlayer player, int slot) {
        return slot == 2 && MagneticField.release(player) || slot == ThunderSpears.SLOT && ThunderSpears.press(player);
    }

    /** The enemies of an area, where a colossus counts as one and not as all of its parts. */
    static List<LivingEntity> near(Cast c, Vec3 center, double radius) { return Weight.once(c.enemies(center, radius)); }

    public static void chain(Cast c) {
        var first = c.target(CHAIN_RANGE);
        if (first == null) { c.fail("message.arcane_grimoires.chain.target"); return; }
        var struck = new HashSet<Integer>();
        Vec3 from = c.eye.add(c.right.scale(.36)).add(0, -.42, 0).add(c.look.scale(.6));
        LivingEntity hit = first;
        for (int i = 0; i < CHAIN_LINKS && hit != null; i++) {
            Vec3 to = hit.getBoundingBox().getCenter();
            c.markChainLink(hit);
            CrimsonCue.send(c, Kind.CHAIN, from, to, hit.getId(), i, i * CHAIN_DELAY);
            c.magicDamage(hit, 9 - i);
            StaticCharge.add(c, hit);
            struck.add(ElementalCombos.body(hit).getId());
            from = to;
            hit = c.enemies(to, CHAIN_REACH).stream().filter(next -> !struck.contains(ElementalCombos.body(next).getId()))
                    .min(Comparator.comparingDouble(next -> next.distanceToSqr(to))).orElse(null);
        }
        c.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, c.eye, .66F, 1.55F);
        c.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, from, .5F, 1.85F);
    }

    /** Where to appear at the back of an enemy, or null if there is no room around it. */
    private static Vec3 behind(Cast c, LivingEntity target) {
        double away = BEHIND + target.getBbWidth() * .5;
        float back = target.getYRot() + 180;
        for (int turn : new int[]{0, 35, -35, 70, -70, 110, -110}) {
            Vec3 way = Vec3.directionFromRotation(0, back + turn);
            for (double lift : new double[]{0, .5, 1}) {
                Vec3 spot = target.position().add(way.scale(away)).add(0, lift, 0);
                Vec3 floor = c.clip(spot.add(0, .2, 0), spot.add(0, -2.5, 0));
                Vec3 feet = floor.y > spot.y - 2.45 ? floor.add(0, .01, 0) : spot;
                if (c.canPlace(c.player, feet) && c.clip(target.getEyePosition(), feet.add(0, 1, 0)).distanceToSqr(feet.add(0, 1, 0)) < .01) {
                    return feet;
                }
            }
        }
        return null;
    }

    /** Looking a little down would end inside the ground, so it looks for the first gap above. */
    private static Vec3 landing(Cast c, Vec3 point, double highest) {
        for (double y = point.y; y <= Math.max(point.y, highest); y += .25) {
            Vec3 feet = new Vec3(point.x, y, point.z);
            if (c.canPlace(c.player, feet)) { return feet; }
        }
        return null;
    }

    public static void blink(Cast c) {
        Vec3 origin = c.player.position();
        LivingEntity charged = c.target(HUNT_RANGE);
        Vec3 destination = charged != null && StaticCharge.of(charged) > 0 ? behind(c, charged) : null;
        boolean hunted = destination != null;
        if (!hunted) {
            double reach = Math.min(BLINK_RANGE, c.aim(BLINK_RANGE).distanceTo(c.eye));
            for (double d = reach; d >= .8 && destination == null; d -= .25) { destination = landing(c, origin.add(c.look.scale(d)), origin.y + 1); }
        }
        if (destination == null || !c.blink(destination)) {
            c.fail("message.arcane_grimoires.blink.space");
            return;
        }
        Vec3 end = destination;
        if (hunted) {
            // It arrives already facing the enemy's back.
            Vec3 gaze = charged.getEyePosition().subtract(end.add(0, c.player.getEyeHeight(), 0));
            float yaw = (float) Math.toDegrees(Math.atan2(-gaze.x, gaze.z));
            float pitch = (float) Math.toDegrees(Math.atan2(-gaze.y, gaze.horizontalDistance()));
            c.player.teleportTo(c.level, end.x, end.y, end.z, yaw, Math.clamp(pitch, -45, 45));
            c.player.setYHeadRot(yaw);
        }
        c.focusVisual(end);
        CrimsonCue.send(c, Kind.BLINK, origin, end, hunted ? 1 : 0, hunted ? charged.getId() : -1, 0);
        var crossed = new LinkedHashSet<LivingEntity>();
        if (hunted) { crossed.add(charged); }
        crossed.addAll(c.hits(origin.add(0, .7, 0), end.add(0, .7, 0), .65));
        Weight.once(crossed).forEach(hit -> {
            c.magicDamage(hit, 4);
            StaticCharge.add(c, hit);
            MagicRuntime.pin(c.player, hit, 23);
        });
        c.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, origin, .5F, 1.7F);
        c.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, end, .7F, 1.37F);
    }

    public static void overload(Cast c) {
        Vec3 center = c.player.position();
        CrimsonCue.send(c, Kind.OVERLOAD, center, Vec3.ZERO, (int) (OVERLOAD_RADIUS * 100), 0, 0);
        near(c, center, OVERLOAD_RADIUS).forEach(hit -> {
            boolean bursts = StaticCharge.full(hit);
            if (bursts) { StaticCharge.spend(c, hit); } else { StaticCharge.add(c, hit); }
            MagicRuntime.pin(c.player, hit, CONVULSION);
            c.effect(hit, MobEffects.MOVEMENT_SLOWDOWN, CONVULSION, 6);
            ElementalCombos.touch(c, hit);
            CrimsonCue.send(c, Kind.CONVULSE, hit.getBoundingBox().getCenter(), Vec3.ZERO, hit.getId(), CONVULSION, bursts ? 1 : 0);
            if (bursts) {
                c.later(OVERLOAD_BURST + 1, age -> {
                    if (!c.enemy(hit)) { return false; }
                    if (age == OVERLOAD_BURST) { burst(c, hit); }
                    return true;
                });
            }
        });
        c.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, center, 1.05F, .75F);
        c.sound(SoundEvents.WARDEN_SONIC_BOOM, center, .35F, 1.7F);
    }

    /** Three charges are too much for one body: they go off all at once. */
    private static void burst(Cast c, LivingEntity host) {
        Vec3 heart = host.getBoundingBox().getCenter();
        CrimsonCue.send(c, Kind.BURST, heart, host.position(), (int) (BURST_RADIUS * 100), 0, 0);
        c.sound(SoundEvents.GENERIC_EXPLODE.value(), heart, .9F, 1.35F);
        c.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, heart, .5F, 1.6F);
        var near = near(c, host.position(), BURST_RADIUS);
        CrimsonDamage.jolt(c, host, BURST_DAMAGE);
        for (var hit : near) {
            if (ElementalCombos.body(hit) == ElementalCombos.body(host)) { continue; }
            CrimsonDamage.jolt(c, hit, SPLASH_DAMAGE);
            StaticCharge.add(c, hit);
            c.push(hit, hit.position().subtract(host.position()).multiply(1, 0, 1).normalize().scale(.5).add(0, .25, 0));
        }
    }

    static void strike(Cast c, Vec3 at, double radius, float damage) {
        c.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, at, 1.12F, .72F);
        near(c, at, radius).forEach(hit -> {
            c.magicDamage(hit, damage);
            StaticCharge.add(c, hit);
            c.push(hit, hit.position().subtract(at).normalize().scale(.65).add(0, .36, 0));
        });
    }

    public static void judgment(Cast c) {
        Vec3 at = c.aimGround(34);
        c.focusVisual(at);
        CrimsonCue.send(c, Kind.BOLT, at, Vec3.ZERO, (int) (JUDGMENT_RADIUS * 100), JUDGMENT_DELAY, CrimsonCue.JUDGMENT_BOLT);
        c.sound(SoundEvents.BEACON_POWER_SELECT, at, .85F, .65F);
        c.later(JUDGMENT_DELAY + 1, age -> {
            if (age < JUDGMENT_DELAY) { return true; }
            // Judged before the great bolt, whose own charge does not count.
            var judged = near(c, at, ECHO_REACH).stream().filter(StaticCharge::full)
                    .sorted(Comparator.comparingDouble(enemy -> enemy.distanceToSqr(at))).limit(MAX_ECHOES).toList();
            judged.forEach(enemy -> StaticCharge.spend(c, enemy));
            strike(c, at, JUDGMENT_RADIUS, JUDGMENT_DAMAGE);
            c.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, at, 1.2F, .9F);
            for (int i = 0; i < judged.size(); i++) { echo(c, judged.get(i), i * ECHO_GAP); }
            return false;
        });
    }

    /** One more bolt, only for this enemy, which follows it until the last moment. */
    private static void echo(Cast c, LivingEntity judged, int delay) {
        c.later(delay + ECHO_WAIT + 1, age -> {
            if (!c.enemy(judged)) { return false; }
            if (age == delay) {
                CrimsonCue.send(c, Kind.BOLT, judged.position(), new Vec3(judged.getId(), 0, 0), (int) (ECHO_RADIUS * 100), ECHO_WAIT, CrimsonCue.ECHO_BOLT);
            }
            if (age < delay + ECHO_WAIT) { return true; }
            c.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, judged.position(), 1, 1.2F);
            for (var hit : near(c, judged.position(), ECHO_RADIUS)) { CrimsonDamage.jolt(c, hit, ECHO_DAMAGE); }
            return false;
        });
    }
}
