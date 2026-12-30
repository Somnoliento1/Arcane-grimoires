package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.CrimsonCue;
import com.arcanegrimoires.net.CrimsonCue.Kind;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Lanzas de Trueno: five spears thrown one by one, which stay as lightning rods with current between them. */
public final class ThunderSpears {
    public static final int COUNT = 5, SLOT = 3, WAIT = 240, SUMMON = 8, GAP = 5, ROD_LIFE = 160, ARC_INTERVAL = 12;
    public static final double SPEED = 2.2, RANGE = 32, LINK = 9, ARC_HEIGHT = .85;
    public static final float DAMAGE = 8, ARC_DAMAGE = 3;
    private static final Map<ServerPlayer, ThunderSpears> ACTIVE = new IdentityHashMap<>();

    private record Rod(int index, Vec3 tip, Vec3 heading, long until) {
        Vec3 head() { return tip.subtract(heading.scale(ARC_HEIGHT)); }
    }

    private final Cast cast;
    private final long born;
    private final List<Rod> rods = new ArrayList<>();
    private final Map<UUID, Long> nextArc = new HashMap<>();
    private int waiting = (1 << COUNT) - 1, flying;
    private long nextThrow;

    private ThunderSpears(Cast cast) {
        this.cast = cast;
        born = cast.level.getGameTime();
        nextThrow = born + SUMMON;
    }

    public static void start(Cast cast) {
        stop(cast.player);
        var spears = new ThunderSpears(cast);
        ACTIVE.put(cast.player, spears);
        CrimsonCue.aroundCaster(cast, spears.cue());
        cast.sound(SoundEvents.TRIDENT_RETURN, cast.eye, 1, .75F);
        cast.sound(SoundEvents.RESPAWN_ANCHOR_CHARGE, cast.eye, .8F, 1.4F);
        cast.schedule(WAIT + ROD_LIFE + 40, age -> spears.tick(), spears::finish, false);
    }

    static void stop(ServerPlayer player) {
        var spears = ACTIVE.get(player);
        if (spears != null) { spears.finish(); }
    }

    static void snapshot(ServerPlayer player, List<CrimsonCue> cues) {
        var spears = ACTIVE.get(player);
        if (spears == null || player.level() != spears.cast.level) { return; }
        if (spears.waiting != 0) { cues.add(spears.cue()); }
        long now = spears.cast.level.getGameTime();
        for (var rod : spears.rods) {
            cues.add(CrimsonCue.of(spears.cast, Kind.ROD, rod.tip, rod.heading, rod.index, (int) (rod.until - now), 1));
        }
    }

    /** The key throws the next spear for as long as there is one left. */
    public static boolean press(ServerPlayer player) {
        var spears = ACTIVE.get(player);
        if (spears == null || spears.waiting == 0) { return false; }
        if (spears.cast.level.getGameTime() >= spears.nextThrow && SpellEffects.canAttack(player)
                && !MagicRuntime.actionsBlocked(player)) { spears.launch(); }
        return true;
    }

    /** The spears wait in a fan over the shoulders, always behind the caster's current heading. */
    public static Vec3 place(Vec3 feet, float yaw, int index) {
        Vec3 forward = Vec3.directionFromRotation(0, yaw), side = new Vec3(-forward.z, 0, forward.x);
        double from = index - (COUNT - 1) * .5;
        return feet.add(side.scale(from * .62)).add(0, 2.35 - from * from * .17, 0).subtract(forward.scale(.45));
    }

    /** From the middle out, so the fan stays balanced. */
    public static int next(int waiting) {
        for (int index : new int[]{2, 1, 3, 0, 4}) { if ((waiting & 1 << index) != 0) { return index; } }
        return -1;
    }

    public static boolean linked(Vec3 a, Vec3 b) { return a.distanceToSqr(b) <= LINK * LINK; }

    private void launch() {
        var player = cast.player;
        int index = next(waiting);
        waiting &= ~(1 << index);
        flying++;
        nextThrow = cast.level.getGameTime() + GAP;
        var aim = new Cast(player, cast.book);
        Vec3 start = place(player.position(), player.getYRot(), index);
        Vec3 heading = aim.aimPoint(RANGE).subtract(start).normalize();
        if (heading.dot(aim.look) < .2) { heading = aim.look; }
        Vec3 way = heading;
        boolean[] pierced = {false};
        CrimsonCue.send(cast, Kind.THROW, start, way.scale(SPEED), index, (int) Math.ceil(RANGE / SPEED), 0);
        CrimsonCue.aroundCaster(cast, cue());
        cast.sound(SoundEvents.TRIDENT_THROW.value(), start, .9F, 1.25F);
        cast.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, start, .35F, 1.9F);
        player.swing(InteractionHand.MAIN_HAND, true);
        cast.projectile(start, way, SPEED, RANGE, .26, false, hit -> {
            pierced[0] = true;
            cast.magicDamage(hit, DAMAGE);
            StaticCharge.add(cast, hit);
            MagicRuntime.pin(player, hit, 15);
            var floor = cast.floorBelow(hit, 6);
            // It goes through the body and stays nailed to the ground under it.
            if (floor.getType() != HitResult.Type.MISS) {
                Vec3 lean = new Vec3(way.x * .45, -1, way.z * .45).normalize();
                plant(index, floor.getLocation(), lean, true);
            } else { plant(index, hit.getBoundingBox().getCenter(), way, false); }
        }, ignored -> {}, (step, from, to, impact) -> {
            if (impact && !pierced[0]) { plant(index, to, way, true); }
        });
        cast.schedule((int) Math.ceil(RANGE / SPEED) + 1, age -> true, () -> flying--, false);
    }

    private void plant(int index, Vec3 tip, Vec3 heading, boolean nailed) {
        if (ACTIVE.get(cast.player) != this) { return; }
        cast.sound(SoundEvents.TRIDENT_HIT_GROUND, tip, .9F, .9F);
        cast.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, tip, .6F, 1.5F);
        if (!nailed) { CrimsonCue.send(cast, Kind.ROD, tip, heading, index, 0, 0); return; }
        rods.add(new Rod(index, tip, heading, cast.level.getGameTime() + ROD_LIFE));
        CrimsonCue.send(cast, Kind.ROD, tip, heading, index, ROD_LIFE, 0);
    }

    private boolean tick() {
        if (ACTIVE.get(cast.player) != this) { return false; }
        long now = cast.level.getGameTime();
        if (waiting != 0 && now >= born + WAIT) {
            waiting = 0;
            CrimsonCue.aroundCaster(cast, cue());
        }
        rods.removeIf(rod -> rod.until <= now);
        for (int i = 0; i < rods.size(); i++) {
            for (int j = i + 1; j < rods.size(); j++) { arc(rods.get(i).head(), rods.get(j).head(), now); }
        }
        return waiting != 0 || flying > 0 || !rods.isEmpty();
    }

    private void arc(Vec3 a, Vec3 b, long now) {
        if (!linked(a, b) || cast.clip(a, b).distanceToSqr(b) > .04) { return; }
        for (var contact : cast.projectileContacts(a, b, .22)) {
            LivingEntity crossing = contact.entity();
            var body = ElementalCombos.body(crossing).getUUID();
            if (nextArc.getOrDefault(body, 0L) > now) { continue; }
            nextArc.put(body, now + ARC_INTERVAL);
            if (CrimsonDamage.jolt(cast, crossing, ARC_DAMAGE)) {
                StaticCharge.add(cast, crossing);
                CrimsonCue.send(cast, Kind.ROD_HIT, a.distanceToSqr(contact.point()) < b.distanceToSqr(contact.point()) ? a : b,
                        contact.point(), crossing.getId(), 0, 0);
                cast.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, contact.point(), .35F, 1.95F);
            }
        }
    }

    private void finish() {
        if (!ACTIVE.remove(cast.player, this)) { return; }
        waiting = 0;
        CrimsonCue.aroundCaster(cast, cue());
        for (var rod : rods) { CrimsonCue.send(cast, Kind.ROD, rod.tip, rod.heading, rod.index, 0, 0); }
        rods.clear();
    }

    private CrimsonCue cue() {
        return CrimsonCue.of(cast, Kind.SPEARS, cast.player.position(), Vec3.ZERO, waiting,
                (int) Math.max(0, born + WAIT - cast.level.getGameTime()), 0);
    }
}
