package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneSounds;
import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Supernova {
    public static final int SLOT = 7, CHARGE = 120, COLOSSAL_AT = 90, PRESSURE = 30, FALL_IMMUNITY = 200;
    public static final double LIFT = 14, MEDIUM_RADIUS = 5, COLOSSAL_RADIUS = 13, BLAST_RADIUS = 32, COLUMN_HEIGHT = 12;
    private static final int RISE = 50;
    private static final double AIM = 64;
    static final SpellCrater.Shape MEDIUM_CRATER = new SpellCrater.Shape(18, 8, .30F, false, false);
    static final SpellCrater.Shape COLOSSAL_CRATER = new SpellCrater.Shape(38, 18, .48F, true, true);
    private static final Set<RelativeMovement> KEEP_VIEW = Set.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT);
    private static final Map<ServerPlayer, Supernova> ACTIVE = new IdentityHashMap<>();

    private final Cast cast;
    private final Vec3 origin;
    private final int cooldown;
    private final boolean priorGravityOff;
    private static final int AUTO_RISE = 16;
    private final int initialCharge;
    private int age;

    private Supernova(Cast cast) {
        this.cast = cast;
        // Nodes decide the tier. Play only the last part of the charge during the ascent.
        initialCharge = cast.channelResult() == null ? 0
                : (cast.channelResult() == ChannelTrial.Result.PERFECT ? CHARGE : COLOSSAL_AT / 2) - AUTO_RISE;
        age = initialCharge;
        origin = cast.player.position();
        cooldown = GrimoireHolder.of(cast.player).active * 8 + SLOT;
        priorGravityOff = cast.player.isNoGravity();
    }

    public static boolean isSpell(AbstractGrimoire book, int slot) { return slot == SLOT && "ash_flame".equals(book.id); }

    public static boolean charging(ServerPlayer player) { return ACTIVE.containsKey(player); }

    public static int heldCooldown(ServerPlayer player) {
        var charge = ACTIVE.get(player);
        return charge == null ? -1 : charge.cooldown;
    }

    public static ArcaneVisuals.NovaCue snapshot(ServerPlayer player) {
        var charge = ACTIVE.get(player);
        return charge == null || player.level() != charge.cast.level ? null
                : charge.cue(ArcaneVisuals.NovaStage.CHARGE, player.position(), player.position(), CHARGE, false, List.of());
    }

    public static void release(ServerPlayer player, boolean launch) {
        var charge = ACTIVE.get(player);
        if (charge != null && (!launch || charge.cast.channelResult() == null)) charge.finish(launch);
    }

    static void start(Cast cast) {
        if (cast.player.isPassenger() || cast.player.isFallFlying() || cast.player.isInWater()) {
            cast.fail("message.arcane_grimoires.supernova.space");
            return;
        }
        var charge = new Supernova(cast);
        ACTIVE.put(cast.player, charge);
        cast.player.setNoGravity(true);
        cast.move(cast.player, Vec3.ZERO);
        cast.player.resetFallDistance();
        cast.focusVisual(cast.player.position().add(0, 2.8, 0));
        cast.sound(ArcaneSounds.NOVA_CHARGE, charge.origin, 3, 1);
        ArcaneVisuals.nova(cast, snapshot(cast.player));
        MagicRuntime.schedule(cast.player, CHARGE, charge::tick, () -> charge.finish(false), false);
    }

    private boolean tick(int scheduledAge) {
        if (ACTIVE.get(cast.player) != this) { return false; }
        var data = GrimoireHolder.of(cast.player);
        if (cast.player.isSpectator() || !data.assigned() || data.binding || !isSpell(data.activeBook(), SLOT)
                || cast.player.isPassenger() || !SpellEffects.canAttack(cast.player)) { return false; }
        int elapsed = scheduledAge + 1;
        boolean automatic = cast.channelResult() != null;
        age = initialCharge + elapsed;
        float rise = .5F - .5F * (float) Math.cos(Math.PI * Math.min(1, elapsed / (float) (automatic ? AUTO_RISE : RISE)));
        var player = cast.player;
        double delta = Math.max(0, origin.y + LIFT * rise - player.getY());
        double allowed = Entity.collideBoundingBox(player, new Vec3(0, delta, 0), player.getBoundingBox(), cast.level, List.of()).y;
        if (allowed > .002) {
            player.connection.teleport(player.getX(), player.getY() + allowed, player.getZ(),
                    player.getYRot(), player.getXRot(), KEEP_VIEW);
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        if (age == COLOSSAL_AT || (automatic && elapsed == 1 && colossal(age))) { cast.sound(SoundEvents.RESPAWN_ANCHOR_CHARGE, player.position(), 1, .69F); }
        if (elapsed >= (automatic ? AUTO_RISE : CHARGE)) {
            finish(true);
            return false;
        }
        return true;
    }

    private void finish(boolean launch) {
        if (!ACTIVE.remove(cast.player, this)) { return; }
        if (age < CHARGE) { ArcaneSounds.silence(cast.level, ArcaneSounds.NOVA_CHARGE, SoundSource.PLAYERS); }
        var player = cast.player;
        player.setNoGravity(priorGravityOff);
        player.resetFallDistance();
        boolean present = player.level() == cast.level && player.isAlive() && !player.hasDisconnected();
        if (present) {
            SpellEffects.mark(player, SpellEffects.Mark.NOVA_FALL, FALL_IMMUNITY);
            ArcaneNetwork.send(player);
        }
        BlockHitResult floor = launch && present && !player.isSpectator() && SpellEffects.canAttack(player) ? aim() : null;
        if (floor == null || floor.getType() == HitResult.Type.MISS) {
            Vec3 point = present ? player.position() : origin;
            ArcaneVisuals.nova(cast, cue(ArcaneVisuals.NovaStage.CANCEL, point, point, 0, false, List.of()));
            if (floor != null) { ArcaneNetwork.tell(player, "message.arcane_grimoires.supernova.missed"); }
            return;
        }

        boolean colossal = colossal(age);
        BlockPos ground = floor.getBlockPos();
        Vec3 contact = new Vec3(ground.getX(), floor.getLocation().y, ground.getZ());
        Vec3 departure = player.position().add(0, 2.8 + chargeRadius(age), 0);
        int flight = Math.clamp((int) (departure.distanceTo(contact) / 2.1), 13, 36);
        cast.sound(ArcaneSounds.NOVA_LAUNCH, player.position(), 3, .9F);
        ArcaneVisuals.nova(cast, cue(ArcaneVisuals.NovaStage.FLIGHT, departure, contact, flight, colossal, List.of()));
        MagicRuntime.scheduleWorld(cast.level, flight, tick -> {
            if (tick + 1 == flight) { arrive(ground, contact, colossal); }
            return true;
        });
    }

    private BlockHitResult aim() {
        Vec3 eye = cast.player.getEyePosition();
        Vec3 look = cast.player.getLookAngle();
        var hit = clip(eye, eye.add(look.scale(AIM)));
        var enemy = cast.aimedEnemy(eye, hit.getLocation(), .68);
        if (enemy != null) { return cast.floorBelow(enemy, enemy.getY() - cast.level.getMinBuildHeight() + 1); }
        if (hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == Direction.UP) { return hit; }
        Vec3 target = hit.getLocation();
        if (hit.getType() == HitResult.Type.MISS && look.y > 0) {
            target = new Vec3(target.x, eye.y, target.z);
        } else if (hit.getType() == HitResult.Type.BLOCK) {
            target = target.add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(.035));
        }
        return clip(target.add(0, .06, 0), new Vec3(target.x, cast.level.getMinBuildHeight() - 1, target.z));
    }

    private BlockHitResult clip(Vec3 from, Vec3 to) {
        return cast.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, cast.player));
    }

    private void arrive(BlockPos ground, Vec3 contact, boolean colossal) {
        if (!colossal) {
            detonate(ground, contact, false);
            return;
        }
        List<Vec3> vents = fissures(contact, true);
        cast.sound(ArcaneSounds.NOVA_PRESSURE, contact, 6, 1);
        ArcaneVisuals.nova(cast, cue(ArcaneVisuals.NovaStage.PRESSURE, contact, contact, PRESSURE, true, vents));
        pulse(vents);
        MagicRuntime.scheduleWorld(cast.level, PRESSURE, tick -> {
            int elapsed = tick + 1;
            if (elapsed == 10 || elapsed == 20) { pulse(vents); }
            if (elapsed == PRESSURE) { detonate(ground, contact, true); }
            return true;
        });
    }

    private void pulse(List<Vec3> vents) {
        Set<LivingEntity> hit = new HashSet<>();
        for (Vec3 vent : vents) {
            var reach = new AABB(vent.x - 2, vent.y - .35, vent.z - 2, vent.x + 2, vent.y + COLUMN_HEIGHT, vent.z + 2);
            for (var target : cast.level.getEntitiesOfClass(LivingEntity.class, reach, cast::enemy)) {
                var box = target.getBoundingBox();
                double x = Math.clamp(vent.x, box.minX, box.maxX) - vent.x;
                double z = Math.clamp(vent.z, box.minZ, box.maxZ) - vent.z;
                if (x * x + z * z <= 4 && hit.add(target)) {
                    cast.magicDamage(target, 7);
                    cast.ignite(target, 6);
                }
            }
        }
    }

    private void detonate(BlockPos ground, Vec3 contact, boolean colossal) {
        for (var target : cast.enemies(contact, colossal ? BLAST_RADIUS : MEDIUM_RADIUS)) {
            cast.magicDamage(target, colossal ? 50 : 28);
            cast.ignite(target, colossal ? 14 : 7);
            if (colossal) {
                Vec3 impulse = target.position().subtract(contact).multiply(1, 0, 1).normalize();
                cast.push(target, impulse.scale(2.1).add(0, .74, 0));
            }
        }
        cast.sound(colossal ? ArcaneSounds.NOVA_BLAST : ArcaneSounds.NOVA_BURST, contact, colossal ? 8 : 5, 1);
        ArcaneVisuals.nova(cast, cue(ArcaneVisuals.NovaStage.BLAST, contact, contact, 26, colossal, List.of()));
        SpellCrater.excavate(cast.level, ground, colossal ? COLOSSAL_CRATER : MEDIUM_CRATER);
        if (!colossal) { fissures(contact, false); }
    }

    private List<Vec3> fissures(Vec3 contact, boolean colossal) {
        var leases = TerrainLeases.of(cast.level);
        int length = fissureLength(colossal);
        var vents = new ArrayList<Vec3>();
        Map<Long, BlockPos> opened = new HashMap<>();
        for (int ray = 0; ray < fissureCount(colossal); ray++) {
            Vec3 vent = fissurePoint(contact, colossal, ray, length * .5);
            for (int step = 0; step <= length; step++) {
                Vec3 path = fissurePoint(contact, colossal, ray, step);
                Vec3 spine = fissurePoint(contact, colossal, ray, step + 1).subtract(path).normalize();
                Vec3 side = spine.cross(new Vec3(0, 1, 0));
                for (int width = colossal && step % 4 == 1 ? -1 : 0; width <= 0; width++) {
                    Vec3 sample = path.add(side.scale(width));
                    long key = BlockPos.asLong(Mth.floor(sample.x), 0, Mth.floor(sample.z));
                    BlockPos previous = opened.get(key);
                    if (previous != null) {
                        if (width == 0 && step == length / 2) { vent = Vec3.atBottomCenterOf(previous).add(0, 1, 0); }
                        continue;
                    }
                    var probe = clip(new Vec3(sample.x, contact.y + 8, sample.z),
                            new Vec3(sample.x, contact.y - 8, sample.z));
                    if (probe.getType() != HitResult.Type.BLOCK) { continue; }
                    BlockPos top = probe.getBlockPos();
                    opened.put(key, top);
                    if (width == 0 && step == length / 2) { vent = Vec3.atBottomCenterOf(top).add(0, 1, 0); }
                    if (!SpellCrater.clear(cast.level, leases, top, colossal)) { continue; }
                    if (colossal) { SpellCrater.clear(cast.level, leases, top.below(), true); }
                    BlockPos bed = top.below(colossal ? 2 : 1);
                    SpellCrater.magmaFloor(cast.level, leases, bed, colossal);
                    if ((step + ray) % 4 == 0) { SpellCrater.fire(cast.level, bed.above()); }
                }
            }
            vents.add(vent);
        }
        return List.copyOf(vents);
    }

    private ArcaneVisuals.NovaCue cue(ArcaneVisuals.NovaStage stage, Vec3 start, Vec3 contact, int duration,
                                      boolean colossal, List<Vec3> vents) {
        return new ArcaneVisuals.NovaCue(cast.player.getId(), cast.visualSequence, stage, start, contact, age, duration, colossal, vents);
    }

    public static boolean colossal(int ticks) { return ticks >= COLOSSAL_AT; }
    public static int fissureCount(boolean colossal) { return colossal ? 8 : 4; }
    public static int fissureLength(boolean colossal) { return colossal ? 16 : 6; }

    public static Vec3 fissurePoint(Vec3 center, boolean colossal, int ray, double distance) {
        double theta = Math.PI * 2 * ray / fissureCount(colossal);
        double radius = (colossal ? 19 : 9) + distance;
        double twist = Math.sin(distance * .57 + ray * 1.9) * Math.min(1, distance * .27) * (colossal ? 1.05 : .52);
        return center.add(Math.cos(theta) * radius - Math.sin(theta) * twist, 0,
                Math.sin(theta) * radius + Math.cos(theta) * twist);
    }

    public static double chargeRadius(float ticks) {
        double first = Math.clamp(ticks / COLOSSAL_AT, 0, 1);
        double second = Math.clamp((ticks - COLOSSAL_AT) / 30, 0, 1);
        return .62 + 4.38 * (first * first * (3 - 2 * first)) + 8 * second * second * (3 - 2 * second);
    }
}
