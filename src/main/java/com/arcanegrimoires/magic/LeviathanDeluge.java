package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class LeviathanDeluge {
    public static final int HEAD_START=25, HEAD_END=42, ARMS_END=50, DIVE_START=75;
    public static final int CAMERA_RETURN=70, CAMERA_END=82, CINEMATIC_TICKS=90;
    // The original 70-tick dive is retained after the new 75-tick manifestation.
    public static final int FLIGHT_TICKS=70, DESCENT_TICKS=DIVE_START+FLIGHT_TICKS, FLOOD_TICKS=140, DRAIN_TICKS=16;
    public static final double SKY_HEIGHT=86;
    public static final int FLOOD_END = DESCENT_TICKS + FLOOD_TICKS, DURATION = FLOOD_END + DRAIN_TICKS;
    public static final double REACH = 32, RADIUS = 18, HEIGHT = 6, LIFT = 3.5;
    public static final int IMPACT_DAMAGE = 34, PRESSURE_DAMAGE = 5;
    private static final int LIFT_TICKS = 24;
    private static final int FALL_IMMUNITY = 100;
    private static final int STORM_TICKS = 800;
    private static final Set<RelativeMovement> KEEP_VIEW = Set.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT);
    private static final Map<LivingEntity, LeviathanDeluge> INVOKING = new IdentityHashMap<>();

    private final Cast cast;
    private final Vec3 origin, center;
    private final boolean previousGravity;
    private int age;
    private boolean cancelled;

    private LeviathanDeluge(Cast cast, Vec3 center) {
        this.cast = cast;
        this.center = center;
        origin = cast.caster.position();
        previousGravity = cast.caster.isNoGravity();
    }

    public static boolean invoking(LivingEntity player) { return INVOKING.containsKey(player); }
    public static boolean cinematic(ServerPlayer player) {
        var deluge=INVOKING.get(player);
        return deluge!=null&&deluge.age<CINEMATIC_TICKS;
    }

    public static void cancelInvocation(LivingEntity player) {
        var deluge = INVOKING.get(player);
        if (deluge != null) { deluge.finish(); }
    }

    static void cast(Cast cast) {
        if (cast.caster.isPassenger() || cast.caster.isFallFlying()) {
            cast.fail("message.arcane_grimoires.flood.space");
            return;
        }
        BlockHitResult ground = findGround(cast);
        if (ground.getType() != HitResult.Type.BLOCK || ground.getDirection() != Direction.UP) {
            cast.fail("message.arcane_grimoires.flood.surface");
            return;
        }
        var deluge = new LeviathanDeluge(cast, ground.getLocation().add(0, .035, 0));
        if (INVOKING.containsKey(cast.caster)) { cast.fail("message.arcane_grimoires.flood.active"); return; }
        INVOKING.put(cast.caster, deluge);
        cast.focusVisual(deluge.center);
        cast.caster.setNoGravity(true);
        cast.move(cast.caster, Vec3.ZERO);
        cast.caster.resetFallDistance();
        cast.sound(SoundEvents.CONDUIT_ACTIVATE, deluge.center, 1.4F, .62F);
        invokeStorm(cast.level);
        deluge.sync(0);
        cast.schedule(DURATION, deluge::tick, deluge::finish, false);
    }

    private static void invokeStorm(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) { return; }
        var weather = level.getServer().getWorldData().overworldData();
        // The stored flags already reflect a storm while the sky is still fading in.
        if (weather.isRaining() && weather.isThundering()) {
            if (weather.getRainTime() < STORM_TICKS) { weather.setRainTime(STORM_TICKS); }
            if (weather.getThunderTime() < STORM_TICKS) { weather.setThunderTime(STORM_TICKS); }
        } else {
            level.setWeatherParameters(0, STORM_TICKS, true, true);
        }
    }

    private static BlockHitResult findGround(Cast cast) {
        var hit = clip(cast, cast.eye, cast.eye.add(cast.look.scale(REACH)));
        var target = cast.target(REACH);
        if (target == null && hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == Direction.UP) { return hit; }
        Vec3 sample = target == null ? hit.getLocation() : target.position();
        Vec3 horizontal = sample.subtract(cast.eye).multiply(1, 0, 1);
        if (horizontal.lengthSqr() > REACH * REACH) {
            Vec3 clamped = cast.eye.add(horizontal.normalize().scale(REACH));
            sample = new Vec3(clamped.x, sample.y, clamped.z);
        }
        if (target == null && hit.getType() == HitResult.Type.BLOCK) {
            sample = sample.add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(.035));
        }
        if (target == null && hit.getType() == HitResult.Type.MISS && cast.look.y > 0) {
            sample = new Vec3(sample.x, cast.eye.y, sample.z);
        }
        return clip(cast, sample.add(0, .08, 0), sample.add(0, -REACH, 0));
    }

    private static BlockHitResult clip(Cast cast, Vec3 from, Vec3 to) {
        return cast.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, cast.caster));
    }

    private boolean tick(int scheduledAge) {
        if (cancelled || cast.caster.isSpectator()) { return false; }
        age = scheduledAge + 1;
        if (age <= DESCENT_TICKS) {
            if (cast.caster.isPassenger() || !SpellEffects.canAttack(cast.caster)) { return false; }
            if (age < DESCENT_TICKS) { lift(); }
            if(age==ARMS_END){
                Vec3 roar=center.add(0,SKY_HEIGHT-26,0);
                cast.sound(SoundEvents.ENDER_DRAGON_GROWL,roar,5.4F,.61F);
                cast.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED,roar,4.8F,.48F);
            }
            if (age == DESCENT_TICKS) {
                releaseLift();
                impact();
                flood(0);
            }
        } else if (age <= FLOOD_END) {
            flood(age - DESCENT_TICKS);
            if (age == FLOOD_END) { cast.sound(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, center, 1.35F, .7F); }
        }
        if (age % 20 == 0 || age == HEAD_START || age == HEAD_END || age == ARMS_END || age == DIVE_START || age == CAMERA_END || age == CINEMATIC_TICKS || age == DESCENT_TICKS || age == FLOOD_END) { sync(age); }
        return age < DURATION;
    }

    private void lift() {
        var player = cast.caster;
        double rise = .5 - .5 * Math.cos(Math.PI * Math.min(1, age / (double) LIFT_TICKS));
        double delta = Math.max(0, origin.y + LIFT * rise - player.getY());
        double allowed = Entity.collideBoundingBox(player, new Vec3(0, delta, 0), player.getBoundingBox(), cast.level, List.of()).y;
        if (allowed > .002) {
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.connection.teleport(player.getX(), player.getY() + allowed, player.getZ(), player.getYRot(), player.getXRot(), KEEP_VIEW);
            } else {
                player.setPos(player.getX(), player.getY() + allowed, player.getZ());
            }
        }
        // The ascent is real server movement; gravity and fall distance are restored at the impact.
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
    }

    private void releaseLift() {
        if (!INVOKING.remove(cast.caster, this)) { return; }
        cast.caster.setNoGravity(previousGravity);
        cast.caster.resetFallDistance();
        if (cast.caster.isAlive()) { SpellEffects.mark(cast.caster, SpellEffects.Mark.DELUGE_FALL, FALL_IMMUNITY); }
    }

    private boolean allied(LivingEntity target) {
        return cast.allied(target);
    }

    private boolean enemy(LivingEntity target) { return cast.enemy(target) && !allied(target); }

    private void impact() {
        var bounds = new AABB(center, center).inflate(cast.radius(RADIUS));
        for (var target : cast.level.getEntitiesOfClass(LivingEntity.class, bounds, this::enemy)) {
            if (target.getBoundingBox().distanceToSqr(center) > cast.radiusSquared(RADIUS)) { continue; }
            cast.magicDamage(target, IMPACT_DAMAGE);
            Vec3 outward = target.position().subtract(center).multiply(1, 0, 1).normalize();
            cast.push(target, outward.scale(.45).add(0, .53, 0));
        }
        cast.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, center, 3.2F, .52F);
        cast.sound(SoundEvents.GENERIC_EXPLODE.value(), center, 1.6F, .75F);
    }

    private boolean submerged(LivingEntity target) {
        var box = target.getBoundingBox();
        double x = Math.clamp(center.x, box.minX, box.maxX) - center.x;
        double z = Math.clamp(center.z, box.minZ, box.maxZ) - center.z;
        return x*x + z*z <= cast.radiusSquared(RADIUS) && box.maxY > center.y - .12 && box.minY < center.y + HEIGHT;
    }

    private void flood(int elapsed) {
        var bounds = new AABB(center.x - cast.radius(RADIUS), center.y - .12, center.z - cast.radius(RADIUS),
                center.x + cast.radius(RADIUS), center.y + HEIGHT, center.z + cast.radius(RADIUS));
        int remaining = FLOOD_TICKS - elapsed;
        boolean pulse = elapsed > 0 && elapsed % 20 == 0;
        if (remaining > 0) { grace(cast.caster, remaining); }
        for (var target : cast.level.getEntitiesOfClass(LivingEntity.class, bounds, LivingEntity::isAlive)) {
            if (!submerged(target) || target.isSpectator()) { continue; }
            if (allied(target)) {
                if (target != cast.caster && remaining > 0) { grace(target, remaining); }
            } else if (enemy(target)) {
                if (remaining > 0) {
                    var slow = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    if (slow == null || slow.getAmplifier() < 3 || slow.getDuration() <= 2) {
                        cast.effect(target, MobEffects.MOVEMENT_SLOWDOWN, Math.min(6, remaining), 3);
                    }
                    Vec3 inward = center.subtract(target.position()).multiply(1, 0, 1);
                    if (inward.lengthSqr() > .30) {
                        Vec3 direction = inward.normalize();
                        double speed = target.getDeltaMovement().dot(direction);
                        double pull = Math.clamp(.20 - speed, 0, .095);
                        if (pull > .001) { cast.push(target, direction.scale(pull)); }
                    }
                }
                if (pulse) { cast.magicDamage(target, PRESSURE_DAMAGE); }
            }
        }
    }

    private void grace(LivingEntity target, int remaining) {
        var grace = target.getEffect(MobEffects.DOLPHINS_GRACE);
        if (grace == null || grace.getDuration() <= 2) {
            target.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, Math.min(6, remaining), 0, false, false, true), cast.caster);
        }
    }

    private void sync(int elapsed) { ArcaneVisuals.delugeState(cast, origin, center, elapsed); }

    private void finish() {
        releaseLift();
        if (!cancelled && age < DURATION) { cancelled = true; sync(-1); }
    }
}

