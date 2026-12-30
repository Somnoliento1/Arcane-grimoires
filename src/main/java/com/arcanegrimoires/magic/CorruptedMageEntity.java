package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.MageCue;
import com.arcanegrimoires.net.MageCue.Kind;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Mareas Abisales, the first of the corrupted mages: a drowned man under a jellyfish. No spell of his is one a player has.
 * His anchor drags whoever keeps away, the wave sends back whoever comes close, and he crosses the field as a puddle.
 */
public final class CorruptedMageEntity extends ElementalMageEntity {
    public static final int ANCHOR = 0, TENTACLES = 1, WAVE = 2, SINK = 3;
    public static final float ANCHOR_DAMAGE = 5, TENTACLE_DAMAGE = 6, WAVE_DAMAGE = 5, GEYSER_DAMAGE = 5;
    public static final double ANCHOR_RANGE = 17, TENTACLE_REACH = 6, WAVE_WIDTH = 8, WAVE_HEIGHT = .9, WAVE_SPEED = .55, GEYSER_RADIUS = 2.2;
    static final List<Technique> TECHNIQUES = List.of(new Technique("anchor", 44, 80),
            new Technique("tentacles", 48, 130),
            new Technique("wave", 40, 110),
            new Technique("sink", 46, 120));
    /** Ticks of the clips, the same as in blender/mages.py. */
    public static final int AIMED = 12, THROW = 16, PULL = 28, PULLED = 38, SCOOP = 16, MELTED = 9, SETTLED = 24, RISE = 30;
    private static final int[] CALLS = {12, 17, 22};
    private static final int SLAM = 22, WAVE_LIFE = 26;
    private static final double ANCHOR_SPEED = 1.7, ARM = 2.2, TENTACLE_AWAY = 3.4;

    private Vec3 anchor, way = Vec3.ZERO, from = Vec3.ZERO, to = Vec3.ZERO;
    private LivingEntity hooked;
    private boolean submerged;

    public CorruptedMageEntity(EntityType<? extends CorruptedMageEntity> type, Level level) {
        super(type, level, "abyssal_tides", TECHNIQUES);
        xpReward = 9;
    }

    public static AttributeSupplier.Builder createAttributes() { return attributes(45, .28).add(Attributes.WATER_MOVEMENT_EFFICIENCY, 1); }

    @Override protected double near() { return 5; }
    @Override protected double far() { return 18; }
    @Override protected int locked(int technique) { return technique == ANCHOR ? AIMED : technique == WAVE ? 11 : technique == TENTACLES ? 40 : 0; }
    @Override public boolean isPushedByFluid() { return false; }

    @Override
    protected double eagerness(int technique, LivingEntity target, double distance) {
        return switch (technique) {
            case ANCHOR -> distance > 6 && distance < ANCHOR_RANGE - 2 ? 7 : -1;
            case TENTACLES -> distance > 3 ? 5.5 : -1;
            case WAVE -> distance < 5 ? 9 : distance < 11 ? 5 : -1;
            default -> distance < 4.5 ? 8.5 : distance > 7 && distance < 13 ? 4.5 : -1;
        };
    }

    @Override
    public void begin(int technique, LivingEntity target) {
        anchor = null;
        hooked = null;
        submerged = false;
        super.begin(technique, target);
    }

    @Override
    protected void interrupt() {
        super.interrupt();
        submerged = false;
        hooked = null;
        anchor = null;
    }

    @Override
    protected void act(ServerLevel level, int technique, int tick) {
        switch (technique) {
            case ANCHOR -> anchor(tick);
            case TENTACLES -> { for (int i = 0; i < CALLS.length; i++) { if (tick == CALLS[i]) { call(level, i); } } }
            case WAVE -> {
                if (tick == 7) { playSound(SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, 1.2F, .7F); }
                if (tick == SCOOP) { wave(level); }
            }
            default -> sink(level, tick);
        }
    }

    // ---------- the anchor ----------
    private void anchor(int tick) {
        if (tick == 4 || tick == 9) { playSound(SoundEvents.CHAIN_STEP, 1.2F, .6F + tick * .03F); }
        if (tick == AIMED) {
            // From here on it goes where he was looking: a step aside is enough.
            Vec3 hand = beside(.9, .3, 1.7);
            way = ahead(3).add(0, victim.getBbHeight() * .55, 0).subtract(hand).normalize();
            MageCue.show(this, Kind.ANCHOR_AIM, 0, position().add(0, .06, 0), way, THROW - AIMED);
        }
        if (tick == THROW) {
            anchor = beside(.9, .3, 1.7);
            MageCue.show(this, Kind.ANCHOR, 0, anchor, way.scale(ANCHOR_SPEED), PULL - THROW);
            playSound(SoundEvents.TRIDENT_THROW.value(), 1.2F, .6F);
            playSound(SoundEvents.CHAIN_PLACE, 1.2F, .7F);
        }
        if (anchor == null) { return; }
        if (hooked == null && tick > THROW && tick < PULL) { fly(tick); }
        if (hooked == null) { return; }
        if (!hooked.isAlive() || hooked.level() != level() || !spellEnemy(hooked)) {
            hooked = null;
            anchor = null;
            return;
        }
        if (tick == PULL) { playSound(SoundEvents.CHAIN_BREAK, 1.3F, .6F); }
        if (tick < PULL || tick >= PULLED) { return; }
        Vec3 back = position().subtract(hooked.position());
        double far = back.horizontalDistance() - ARM;
        if (far <= 0) { return; }
        double speed = Math.min(1.25, far / Math.max(1.5, (PULLED - tick) * .7));
        Vec3 pull = back.multiply(1, 0, 1).normalize().scale(speed);
        cast().move(hooked, new Vec3(pull.x, Mth.clamp(back.y * .15 + .12, -.3, .45), pull.z));
        hooked.resetFallDistance();
    }

    private void fly(int tick) {
        var cast = cast();
        Vec3 next = anchor.add(way.scale(ANCHOR_SPEED)), end = cast.clip(anchor, next);
        for (var hit : cast.hits(anchor, end, .45)) {
            if (!cast.damage(hit, ANCHOR_DAMAGE)) {
                // A raised shield stops it: it neither hurts nor holds.
                MageCue.show(this, Kind.ANCHOR_HIT, -1, hit.getBoundingBox().getCenter(), Vec3.ZERO, PULL - tick);
                anchor = null;
                return;
            }
            hooked = hit;
            cast.effect(hit, MobEffects.MOVEMENT_SLOWDOWN, PULLED - tick + 6, 2);
            MageCue.show(this, Kind.ANCHOR_HIT, hit.getId(), hit.getBoundingBox().getCenter(), Vec3.ZERO, PULL - tick);
            cast.sound(SoundEvents.TRIDENT_HIT, hit.position(), 1.2F, .6F);
            return;
        }
        anchor = end;
        if (end.distanceToSqr(next) < .01 && tick < THROW + ANCHOR_RANGE / ANCHOR_SPEED) { return; }
        MageCue.show(this, Kind.ANCHOR_HIT, -1, end, Vec3.ZERO, PULL - tick);
        if (end.distanceToSqr(next) >= .01) { cast.sound(SoundEvents.ANVIL_LAND, end, .35F, .8F); }
        anchor = null;
    }

    // ---------- the tentacles ----------
    /** Each one rises beside the victim, on another side, and falls across the place where it stood. */
    private void call(ServerLevel level, int index) {
        var cast = cast();
        double angle = (index * 2.1 + random.nextDouble() * .7) + Math.atan2(getZ() - victim.getZ(), getX() - victim.getX()) + .7;
        Vec3 center = ahead(6), root = center.add(Math.cos(angle) * TENTACLE_AWAY, 0, Math.sin(angle) * TENTACLE_AWAY);
        // Never on the other side of a wall.
        Vec3 chest = center.add(0, .8, 0);
        root = cast.ground(cast.clip(chest, root.add(0, .8, 0)).lerp(chest, .12).add(0, -.8, 0));
        Vec3 foot = root, along = center.subtract(root).multiply(1, 0, 1).normalize();
        MageCue.show(level, foot, new MageCue(Kind.TENTACLE, getId(), index, foot, along.scale(TENTACLE_REACH), SLAM));
        cast.sound(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE, foot, 1.2F, .7F);
        MagicRuntime.scheduleWorld(level, SLAM + 1, age -> {
            if (age == 6) { cast.sound(SoundEvents.PLAYER_SPLASH, foot, .8F, .7F); }
            if (age < SLAM) { return true; }
            for (var hit : level.getEntitiesOfClass(LivingEntity.class, new AABB(foot, foot.add(along.scale(TENTACLE_REACH))).inflate(1, 1.6, 1), cast::enemy)) {
                Vec3 apart = hit.position().subtract(foot);
                double far = apart.dot(along);
                if (far < -.4 || far > TENTACLE_REACH + .3 || apart.subtract(along.scale(far)).horizontalDistance() > .65 + hit.getBbWidth() / 2) { continue; }
                if (cast.damage(hit, TENTACLE_DAMAGE)) { cast.effect(hit, MobEffects.MOVEMENT_SLOWDOWN, 30, 1); }
            }
            Vec3 middle = foot.add(along.scale(TENTACLE_REACH * .6));
            cast.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, middle, 1, .7F);
            cast.sound(SoundEvents.SLIME_BLOCK_FALL, middle, 1.2F, .5F);
            return false;
        });
    }

    // ---------- the wave ----------
    /** It is as low as a jump and as wide as a road. It climbs steps and dies against a wall. */
    private void wave(ServerLevel level) {
        var cast = cast();
        Vec3 ahead = facing(), side = new Vec3(-ahead.z, 0, ahead.x), start = cast.ground(position().add(ahead.scale(1.4)));
        double[] heights = new double[WAVE_LIFE + 1];
        heights[0] = start.y;
        int life = 0;
        while (life < WAVE_LIFE) {
            Vec3 at = start.add(ahead.scale(WAVE_SPEED * (life + 1)));
            double floor = floor(level, new Vec3(at.x, heights[life], at.z));
            if (Double.isNaN(floor)) { break; }
            heights[++life] = floor;
        }
        if (life < 3) { return; }
        int last = life;
        MageCue.show(level, start, new MageCue(Kind.WAVE, getId(), 0, start, ahead.scale(WAVE_SPEED), last));
        cast.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, start, 1.4F, .6F);
        Set<UUID> struck = new HashSet<>();
        MagicRuntime.scheduleWorld(level, last + 1, age -> {
            int now = Math.min(age, last);
            Vec3 at = start.add(ahead.scale(WAVE_SPEED * now));
            at = new Vec3(at.x, heights[now], at.z);
            double reach = WAVE_WIDTH / 2 + .5;
            for (var hit : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(reach, 1.6, reach), cast::enemy)) {
                Vec3 apart = hit.position().subtract(at);
                if (Math.abs(apart.dot(ahead)) > .5 + hit.getBbWidth() / 2 || Math.abs(apart.dot(side)) > WAVE_WIDTH / 2 + hit.getBbWidth() / 2 || apart.y > WAVE_HEIGHT || apart.y < -1.5) { continue; }
                if (!struck.add(hit.getUUID())) { continue; }
                if (cast.damage(hit, WAVE_DAMAGE)) { cast.push(hit, ahead.scale(1.05)); }
                hit.clearFire();
            }
            if (age % 5 == 0) { cast.sound(SoundEvents.GENERIC_SPLASH, at, .8F, .7F); }
            return age < last;
        });
    }

    /** Height of the floor next to a point, or not a number if it is a wall or a drop. */
    private double floor(ServerLevel level, Vec3 near) {
        var hit = level.clip(new ClipContext(near.add(0, 1.3, 0), near.add(0, -3, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
        return hit.getType() == HitResult.Type.MISS || hit.isInside() ? Double.NaN : hit.getLocation().y;
    }

    // ---------- the puddle ----------
    private void sink(ServerLevel level, int tick) {
        if (tick == 3) { playSound(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT, 1.3F, .8F); }
        if (tick == MELTED) {
            submerged = true;
            from = to = position();
            playSound(SoundEvents.PLAYER_SPLASH, 1, .6F);
            course(level);
        }
        if (tick > MELTED && tick <= SETTLED) {
            double t = Mth.smoothstep((tick - MELTED) / (double) (SETTLED - MELTED));
            Vec3 at = from.lerp(to, t);
            double floor = floor(level, new Vec3(at.x, getY(), at.z));
            setPos(at.x, Double.isNaN(floor) ? getY() : floor, at.z);
            setDeltaMovement(Vec3.ZERO);
            resetFallDistance();
            if (tick % 4 == 0) { playSound(SoundEvents.GENERIC_SWIM, .7F, .6F); }
        }
        if (tick != RISE) { return; }
        submerged = false;
        face();
        var cast = cast();
        MageCue.show(this, Kind.GEYSER, 0, position(), Vec3.ZERO, 0);
        for (var hit : cast.enemies(position(), GEYSER_RADIUS + .4)) {
            Vec3 out = hit.position().subtract(position()).multiply(1, 0, 1);
            if (cast.damage(hit, GEYSER_DAMAGE)) { cast.push(hit, (out.lengthSqr() < .01 ? facing() : out.normalize()).scale(.35).add(0, .25, 0)); }
        }
        cast.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, position(), 1.4F, .7F);
        cast.sound(SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE, position(), 1.4F, .8F);
        level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + .3, getZ(), 40, .8, .4, .8, .2);
    }

    /** Whoever is on top of him is left behind. Whoever is far finds him under their feet. */
    private void course(ServerLevel level) {
        Vec3 apart = victim.position().subtract(position()).multiply(1, 0, 1);
        double distance = apart.length();
        Vec3 best = from;
        if (distance > 6) {
            best = seep(level, apart.scale(1 / distance), Math.min(distance, 13));
        } else {
            Vec3 away = distance < .1 ? facing().scale(-1) : apart.scale(-1 / distance);
            for (float turn : new float[]{0, .6F, -.6F, 1.2F, -1.2F, 1.9F, -1.9F, 3.1F}) {
                Vec3 reached = seep(level, away.yRot(turn), 9);
                if (reached.distanceToSqr(from) > best.distanceToSqr(from) + 4) { best = reached; }
            }
        }
        to = best;
    }

    /** How far the puddle gets over the floor: it stops before walls, drops and places where he does not fit. */
    private Vec3 seep(ServerLevel level, Vec3 direction, double most) {
        var cast = cast();
        Vec3 good = from;
        double y = from.y;
        for (double far = .5; far <= most; far += .5) {
            Vec3 at = from.add(direction.scale(far));
            double floor = floor(level, new Vec3(at.x, y, at.z));
            if (Double.isNaN(floor) || floor - y > 1.05) { break; }
            y = floor;
            Vec3 spot = new Vec3(at.x, y + .01, at.z);
            if (cast.canPlace(this, spot)) { good = spot; }
        }
        return good;
    }

    private void face() {
        Vec3 back = victim.position().subtract(position());
        if (back.horizontalDistanceSqr() < .01) { return; }
        float yaw = (float) Math.toDegrees(Math.atan2(-back.x, back.z));
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    /** Nothing can hit a puddle. */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return submerged && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || super.isInvulnerableTo(source);
    }

    @Override public boolean isPushable() { return !submerged && super.isPushable(); }
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.DROWNED_AMBIENT_WATER; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.DROWNED_HURT_WATER; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.DROWNED_DEATH_WATER; }
    @Override public float getVoicePitch() { return super.getVoicePitch() * .7F; }
}
