package com.arcanegrimoires.magic;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.IdentityHashMap;
import java.util.Map;

public final class MeteorShower {
    public static final int SLOT = 4;
    public static final int SHOTS = 15;
    public static final int INTERVAL = 6;
    public static final int CHANNEL_TICKS = SHOTS * INTERVAL;
    public static final double HEIGHT = 4;
    public static final double SPEED = 1.68;
    public static final double RANGE = 42;
    public static final double IMPACT_RADIUS = 2.1;
    private static final double AIM_RANGE = 28;
    private static final Map<ServerPlayer, MeteorShower> ACTIVE = new IdentityHashMap<>();
    private static final Vec3 UP = new Vec3(0, 1, 0);

    public record GateFrame(Vec3 center, Vec3 right, Vec3 up, Vec3 normal) {}

    private final Cast cast;
    private final int cooldownSlot;
    private ArcaneVisuals.MeteorGate gate;
    private int elapsed;

    private MeteorShower(Cast cast) {
        this.cast = cast;
        cooldownSlot = GrimoireHolder.of(cast.player).active * 8 + SLOT;
        locate();
    }

    public static boolean isSpell(AbstractGrimoire book, int slot) { return slot == SLOT && "ash_flame".equals(book.id); }

    public static GateFrame frame(Vec3 feet, float pitch, float yaw) {
        Vec3 normal = Vec3.directionFromRotation(pitch, yaw);
        Vec3 right = Vec3.directionFromRotation(0, yaw).cross(UP).normalize();
        return new GateFrame(feet.add(0, HEIGHT, 0), right, right.cross(normal).normalize(), normal);
    }

    public static ArcaneVisuals.MeteorGate snapshot(ServerPlayer player) {
        var channel = ACTIVE.get(player);
        return channel == null || player.level() != channel.cast.level ? null : channel.gate;
    }

    public static int heldCooldown(ServerPlayer player) {
        var channel = ACTIVE.get(player);
        return channel == null ? -1 : channel.cooldownSlot;
    }

    static void start(Cast cast) {
        if (ACTIVE.containsKey(cast.player)) {
            cast.fail("Ya estás canalizando Lluvia de Escoria.");
            return;
        }
        var channel = new MeteorShower(cast);
        cast.focusVisual(channel.gate.feet().add(0, HEIGHT, 0), cast.look);
        ACTIVE.put(cast.player, channel);
        ArcaneVisuals.meteorGate(cast, channel.gate);
        cast.sound(SoundEvents.FIRECHARGE_USE, channel.gate.feet().add(0, HEIGHT, 0), .72F, 1.18F);
        MagicRuntime.schedule(cast.player, CHANNEL_TICKS, channel::tick, channel::finish, false);
    }

    public static void release(ServerPlayer player) {
        var channel = ACTIVE.get(player);
        if (channel != null) { channel.finish(); }
    }

    private void locate() {
        var player = cast.player;
        gate = new ArcaneVisuals.MeteorGate(player.getId(), cast.visualSequence, player.position(),
                player.getXRot(), player.getYRot(), elapsed, true);
    }

    private boolean tick(int scheduledAge) {
        if (ACTIVE.get(cast.player) != this) { return false; }
        var data = GrimoireHolder.of(cast.player);
        if (cast.player.isSpectator() || data.binding || !data.assigned()
                || !isSpell(data.activeBook(), SLOT) || !SpellEffects.canAttack(cast.player)) { return false; }
        elapsed = scheduledAge + 1;
        locate();
        int shot = shotAt(elapsed);
        if (shot >= 0) { launch(shot); }
        return elapsed < CHANNEL_TICKS;
    }

    static int shotAt(int tick) {
        return tick > 0 && tick <= CHANNEL_TICKS && tick % INTERVAL == 0 ? tick / INTERVAL - 1 : -1;
    }

    private void finish() {
        if (!ACTIVE.remove(cast.player, this)) { return; }
        boolean sameWorld = cast.player.level() == cast.level && !cast.player.hasDisconnected();
        if (sameWorld) { locate(); }
        ArcaneVisuals.meteorGate(cast, new ArcaneVisuals.MeteorGate(gate.player(), gate.sequence(), gate.feet(),
                gate.pitch(), gate.yaw(), gate.age(), false));
        if (sameWorld) {
            cast.sound(SoundEvents.FIRE_EXTINGUISH, gate.feet().add(0, HEIGHT, 0), .36F, 1.55F);
            ArcaneNetwork.send(cast.player);
        }
    }

    private void launch(int index) {
        GateFrame portal = frame(gate.feet(), gate.pitch(), gate.yaw());
        double angle = index * 2.39996323;
        double offset = .17 + .46 * Math.sqrt((index + .5) / SHOTS);
        Vec3 mouth = portal.center().add(portal.right().scale(offset * Math.cos(angle)))
                .add(portal.up().scale(offset * Math.sin(angle)));
        Vec3 eye = cast.player.getEyePosition();
        BlockHitResult hit = clip(eye, eye.add(portal.normal().scale(AIM_RANGE)));
        var enemy = cast.aimedEnemy(eye, hit.getLocation(), .3);
        var target = java.util.Optional.ofNullable(enemy).map(aimed -> Cast.bodyPoint(aimed, eye, hit.getLocation()));
        if (target.isEmpty() && hit.getType() == HitResult.Type.BLOCK) {
            target = java.util.Optional.of(hit.getLocation());
        }
        Vec3 direction = target.map(point -> point.subtract(mouth).normalize()).orElse(portal.normal());
        if (direction.lengthSqr() < .5) { direction = portal.normal(); }

        Vec3 velocity = direction.scale(SPEED);
        ArcaneVisuals.meteorFlight(cast, index, mouth, direction, false);
        cast.sound(SoundEvents.BLAZE_SHOOT, mouth, .42F, 1.42F + .045F * (index % 4));
        Vec3[] expected = {mouth};
        cast.tracedProjectile(mouth, direction, SPEED, RANGE, .19, ignored -> {}, (step, from, to, contact) -> {
            if (contact) {
                explode(index, from, to);
            } else if (from.distanceToSqr(expected[0]) > .04) {
                ArcaneVisuals.meteorFlight(cast, index, from, velocity.normalize(), false);
            }
            expected[0] = to;
        });
    }

    private BlockHitResult clip(Vec3 from, Vec3 to) {
        return cast.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, cast.player));
    }

    private void explode(int index, Vec3 from, Vec3 point) {
        Vec3 velocity = point.subtract(from);
        var block = clip(from, point.add(velocity.normalize().scale(.025)));
        Vec3 normal = block.getType() == HitResult.Type.BLOCK && block.getLocation().distanceToSqr(point) < .004
                ? Vec3.atLowerCornerOf(block.getDirection().getNormal()) : UP;
        var bounds = new AABB(point, point).inflate(IMPACT_RADIUS);
        for (var hit : cast.level.getEntitiesOfClass(LivingEntity.class, bounds, cast::enemy)) {
            var box = hit.getBoundingBox();
            Vec3 nearest = new Vec3(Math.clamp(point.x, box.minX, box.maxX), Math.clamp(point.y, box.minY, box.maxY),
                    Math.clamp(point.z, box.minZ, box.maxZ));
            if (nearest.distanceToSqr(point) <= IMPACT_RADIUS * IMPACT_RADIUS) {
                cast.damage(hit, 8);
                cast.ignite(hit, 5);
            }
        }
        ArcaneVisuals.meteorFlight(cast, index, point, normal, true);
        cast.sound(SoundEvents.GENERIC_EXPLODE.value(), point, .46F, 1.57F);
    }
}
