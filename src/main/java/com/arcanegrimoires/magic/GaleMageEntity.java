package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.MageCue;
import com.arcanegrimoires.net.MageCue.Kind;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Vendaval Cortante: a wanderer who mows the air with his scythe and has five feathers on his shoulder. Whoever gets close is sent back. */
public final class GaleMageEntity extends ElementalMageEntity {
    public static final int BLADE = 0, CYCLONE = 1, REPULSE = 2, FEATHERS = 3;
    public static final float BLADE_DAMAGE = 4, CYCLONE_DAMAGE = 1.5F, REPULSE_DAMAGE = 3, FEATHER_DAMAGE = 3;
    public static final double CYCLONE_RADIUS = 2.4, REPULSE_RADIUS = 4.5, FEATHER_RANGE = 13;
    /** Ticks that the feathers take to go out, stay there and come back. */
    public static final int FEATHER_COUNT = 5, FEATHER_OUT = 9, FEATHER_STAY = 17, FEATHER_BACK = 28;
    static final List<Technique> TECHNIQUES = List.of(new Technique("blade", 34, 40),
            new Technique("cyclone", 38, 170),
            new Technique("repulse", 26, 90),
            new Technique("feathers", 54, 100));
    /** Ticks of the clips, the same as in blender/mages.py. */
    private static final int[] STROKES = {12, 20};
    private static final int RELEASE = 20, OPEN = 10, THROW = 14;
    private static final int CYCLONE_TICKS = 70, CYCLONE_HOLD = 32, CYCLONE_PULSE = 15;
    private static final double GUST_SPEED = 1.15, GUST_RANGE = 23, CYCLONE_SPEED = .17;

    public GaleMageEntity(EntityType<? extends GaleMageEntity> type, Level level) { super(type, level, "cutting_gale", TECHNIQUES); }

    public static AttributeSupplier.Builder createAttributes() { return attributes(36, .33).add(Attributes.SAFE_FALL_DISTANCE, 24); }

    /** Feathers that are not on his mantle at that tick of the spell he is casting. */
    public static int thrown(int technique, double age) { return technique == FEATHERS && age >= THROW && age < THROW + FEATHER_BACK ? FEATHER_COUNT : 0; }

    @Override protected double near() { return 7; }
    @Override protected double far() { return 19; }
    @Override protected int locked(int technique) { return technique == BLADE ? 19 : technique == CYCLONE ? RELEASE - 2 : technique == FEATHERS ? THROW - 1 : 0; }

    @Override
    protected double eagerness(int technique, LivingEntity target, double distance) {
        return switch (technique) {
            case REPULSE -> distance < REPULSE_RADIUS - .5 ? 10 : -1;
            case CYCLONE -> distance > 5 && distance < 15 ? 5.5 : -1;
            case FEATHERS -> distance > 4 && distance < FEATHER_RANGE ? 5 : -1;
            default -> 4;
        };
    }

    @Override
    protected void act(ServerLevel level, int technique, int tick) {
        switch (technique) {
            case BLADE -> { for (int stroke : STROKES) { if (tick == stroke) { gust(); } } }
            case CYCLONE -> {
                if (tick == 6 || tick == 12) { playSound(SoundEvents.BREEZE_INHALE, .8F, 1.2F); }
                if (tick == RELEASE) { cyclone(level); }
            }
            case REPULSE -> {
                if (tick == 2) { playSound(SoundEvents.BREEZE_INHALE, 1, .9F); }
                if (tick == OPEN) { repulse(level); }
            }
            default -> { if (tick == THROW) { feathers(level); } }
        }
    }

    private void gust() {
        Vec3 hand = beside(1, .1, 1.45);
        shoot(Kind.GUST, hand, aim(hand, GUST_SPEED), GUST_SPEED, GUST_RANGE, .45, (cast, hit) -> {
            if (cast.damage(hit, BLADE_DAMAGE)) { cast.push(hit, flat(cast.look).scale(.3)); }
        }, SoundEvents.WIND_CHARGE_BURST.value()).sound(SoundEvents.PLAYER_ATTACK_SWEEP, hand, 1, 1.3F);
    }

    /** It walks in a straight line: whoever steps aside in time does not fly. */
    private void cyclone(ServerLevel level) {
        var cast = cast();
        Vec3 start = cast.ground(beside(2, 0, 0)), way = flat(ahead(12).subtract(start)).scale(CYCLONE_SPEED);
        MageCue.show(this, Kind.CYCLONE, 0, start, way, CYCLONE_TICKS);
        cast.sound(SoundEvents.BREEZE_SHOOT, start, 1.4F, .6F);
        Map<Integer, Integer> held = new HashMap<>();
        cast.later(CYCLONE_TICKS, age -> {
            Vec3 center = cast.ground(start.add(way.scale(age)));
            if (age % 12 == 0) { cast.sound(SoundEvents.BREEZE_IDLE_GROUND, center, 1, .7F); }
            for (var hit : cast.enemies(center.add(0, 1.5, 0), CYCLONE_RADIUS + 1.6)) {
                Vec3 in = center.subtract(hit.position()).multiply(1, 0, 1);
                if (in.length() > CYCLONE_RADIUS) { continue; }
                int time = held.merge(hit.getId(), 1, Integer::sum);
                if (time > CYCLONE_HOLD) { continue; }
                if (time == CYCLONE_HOLD) {
                    cast.move(hit, way.normalize().scale(.6).add(0, .25, 0));
                    continue;
                }
                Vec3 pull = in.lengthSqr() < .01 ? Vec3.ZERO : in.normalize();
                double lift = hit.getY() - center.y < 1.9 ? .2 : -.03;
                cast.move(hit, pull.scale(.16).add(-pull.z * .3, lift, pull.x * .3).add(way));
                if (time % CYCLONE_PULSE == 1) { cast.damage(hit, CYCLONE_DAMAGE); }
            }
            return true;
        });
    }

    private void repulse(ServerLevel level) {
        var cast = cast();
        Vec3 center = position().add(0, .1, 0);
        MageCue.show(this, Kind.REPULSE, 0, center, Vec3.ZERO, 0);
        for (var hit : cast.enemies(center, REPULSE_RADIUS)) {
            Vec3 out = hit.position().subtract(center).multiply(1, 0, 1);
            if (cast.damage(hit, REPULSE_DAMAGE)) { cast.push(hit, (out.lengthSqr() < .01 ? facing() : out.normalize()).scale(1.25).add(0, .08, 0)); }
        }
        level.sendParticles(ParticleTypes.GUST, getX(), getY() + 1, getZ(), 1, 0, 0, 0, 0);
        cast.sound(SoundEvents.WIND_CHARGE_BURST.value(), center, 1.4F, .8F);
    }

    /** Where each feather stops: against a wall if there is one. */
    public static Vec3[] spread(Level level, LivingEntity mage, Vec3 hand, Vec3 aim) {
        var ends = new Vec3[FEATHER_COUNT];
        for (int i = 0; i < ends.length; i++) {
            Vec3 to = hand.add(aim.yRot((float) Math.toRadians((i - (ends.length - 1) / 2.0) * 13)).scale(FEATHER_RANGE));
            ends[i] = level.clip(new ClipContext(hand, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mage)).getLocation();
        }
        return ends;
    }

    /** Where a feather is, for the server and for whoever draws it. */
    public static Vec3 feather(Vec3 hand, Vec3 end, Vec3 home, double age) {
        if (age < FEATHER_OUT) {
            double left = 1 - age / FEATHER_OUT;
            return hand.lerp(end, 1 - left * left);
        }
        if (age < FEATHER_STAY) { return end; }
        double back = Math.min(1, (age - FEATHER_STAY) / (FEATHER_BACK - FEATHER_STAY));
        return end.lerp(home, back * back);
    }

    public Vec3 chest() { return position().add(0, 1.4, 0); }

    /** They cut on the way out and again when they come back to him. */
    private void feathers(ServerLevel level) {
        var cast = cast();
        Vec3 hand = beside(.9, -.5, 1.35), aim = aim(hand, 1.4);
        Vec3[] ends = spread(level, this, hand, aim), last = new Vec3[ends.length];
        java.util.Arrays.fill(last, hand);
        MageCue.show(this, Kind.FEATHERS, 0, hand, aim, FEATHER_BACK);
        cast.sound(SoundEvents.PLAYER_ATTACK_SWEEP, hand, 1, 1.6F);
        var hurt = new HashSet<Integer>();
        cast.later(FEATHER_BACK, age -> {
            if (age == FEATHER_STAY) {
                hurt.clear();
                cast.sound(SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), ends[2], .8F, 1.6F);
            }
            for (int i = 0; i < ends.length; i++) {
                Vec3 at = feather(hand, ends[i], chest(), age + 1);
                if (at.distanceToSqr(last[i]) > .01) {
                    for (var hit : cast.hits(last[i], at, .4)) { if (hurt.add(hit.getId())) { cast.damage(hit, FEATHER_DAMAGE); } }
                }
                last[i] = at;
            }
            return true;
        });
    }

    @Override protected SoundEvent getAmbientSound() { return SoundEvents.PARROT_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.PARROT_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.PARROT_DEATH; }
    @Override public float getVoicePitch() { return super.getVoicePitch() * .5F; }
}
