package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.MageCue;
import com.arcanegrimoires.net.MageCue.Kind;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Eclipse Sombrío: nothing of his comes from where he is. He holds, pulls and waits for his own shadow to arrive. */
public final class ShadowMageEntity extends ElementalMageEntity {
    public static final int SLASH = 0, CHAINS = 1, HOLE = 2, CLAWS = 3;
    public static final float SLASH_DAMAGE = 5, CHAIN_DAMAGE = 3, HOLE_DAMAGE = 6, CLAW_DAMAGE = 7;
    public static final double SNARE_RADIUS = 2, HOLE_RADIUS = 4.8, HOLE_CORE = 2.3, CLAW_RADIUS = 1.7;
    static final List<Technique> TECHNIQUES = List.of(new Technique("slash", 30, 40),
            new Technique("chains", 46, 150),
            new Technique("hole", 44, 220),
            new Technique("claws", 50, 110));
    /** Ticks of the clips, the same as in blender/mages.py. */
    private static final int CUT = 12, MARK = 8, CLENCH = 24, RELEASE = 20, LET_GO = 12, ARRIVE = 26, SNAP = 34;
    private static final int CHAINED = 30, HOLE_TICKS = 58, HOLE_FORMS = 12;
    private static final double SLASH_SPEED = 1.2, SLASH_RANGE = 23, CRAWL_SPEED = .8;
    private Vec3 shadow = Vec3.ZERO;

    public ShadowMageEntity(EntityType<? extends ShadowMageEntity> type, Level level) {
        super(type, level, "shadow_eclipse", TECHNIQUES);
        xpReward = 14;
    }

    public static AttributeSupplier.Builder createAttributes() { return attributes(48, .28); }

    @Override protected double near() { return 6; }
    @Override protected double far() { return 19; }
    @Override protected int locked(int technique) { return technique == SLASH ? CUT - 1 : technique == CHAINS ? MARK : technique == HOLE ? RELEASE - 1 : ARRIVE; }

    @Override
    protected double eagerness(int technique, LivingEntity target, double distance) {
        return switch (technique) {
            case CHAINS -> distance < 16 ? 5.5 : -1;
            case HOLE -> distance > 4 ? 5.5 : -1;
            case CLAWS -> distance > 2.5 && distance < 13 ? 6 : -1;
            default -> 4;
        };
    }

    @Override
    protected void act(ServerLevel level, int technique, int tick) {
        switch (technique) {
            case SLASH -> { if (tick == CUT) { slash(); } }
            case CHAINS -> { if (tick == MARK) { snare(level); } }
            case HOLE -> {
                if (tick == 5) { playSound(SoundEvents.WARDEN_SONIC_CHARGE, .6F, 1.4F); }
                if (tick == RELEASE) { hole(level); }
            }
            default -> crawl(level, tick);
        }
    }

    private void slash() {
        Vec3 hand = beside(1.1, .1, 1.45);
        shoot(Kind.DARK_CUT, hand, aim(hand, SLASH_SPEED), SLASH_SPEED, SLASH_RANGE, .5, (cast, hit) -> cast.damage(hit, SLASH_DAMAGE), SoundEvents.SCULK_BLOCK_BREAK)
                .sound(SoundEvents.PLAYER_ATTACK_SWEEP, hand, 1, .6F);
    }

    private void snare(ServerLevel level) {
        var cast = cast();
        Vec3 ground = cast.ground(ahead(7));
        int wait = CLENCH - MARK;
        MageCue.show(this, Kind.SNARE, 0, ground, Vec3.ZERO, wait);
        cast.sound(SoundEvents.SCULK_CLICKING, ground, 1.2F, .6F);
        cast.later(wait, age -> {
            if (age < wait - 1) { return true; }
            cast.sound(SoundEvents.CHAIN_PLACE, ground, 1.5F, .6F);
            for (var hit : cast.enemies(ground.add(0, .3, 0), SNARE_RADIUS + .3)) { bind(cast, hit, ground); }
            return false;
        });
    }

    private void bind(Cast cast, LivingEntity caught, Vec3 ground) {
        cast.magicDamage(caught, CHAIN_DAMAGE);
        MageCue.show(this, Kind.CHAINS, caught.getId(), ground, Vec3.ZERO, CHAINED);
        cast.later(CHAINED, age -> {
            if (!cast.enemy(caught)) { return false; }
            hold(caught);
            if (age == CHAINED - 1) { cast.sound(SoundEvents.CHAIN_BREAK, caught.position(), 1.2F, .8F); }
            return true;
        });
    }

    /** Running is enough to get out of it, but not to forget about it. */
    private void hole(ServerLevel level) {
        var cast = cast();
        Vec3 center = cast.ground(ahead(5)).add(0, 1.5, 0);
        MageCue.show(this, Kind.HOLE, 0, center, Vec3.ZERO, HOLE_TICKS);
        cast.sound(SoundEvents.PORTAL_TRIGGER, center, .5F, 1.7F);
        cast.later(HOLE_TICKS, age -> {
            if (age < HOLE_FORMS) { return true; }
            if (age % 10 == 0) { cast.sound(SoundEvents.SCULK_CATALYST_BLOOM, center, 1.2F, .5F); }
            if (age == HOLE_TICKS - 1) {
                for (var hit : cast.enemies(center.add(0, -.9, 0), HOLE_CORE)) {
                    cast.magicDamage(hit, HOLE_DAMAGE);
                    cast.push(hit, flat(hit.position().subtract(center)).scale(.6));
                }
                level.sendParticles(ParticleTypes.SQUID_INK, center.x, center.y, center.z, 16, .8, .5, .8, .12);
                cast.sound(SoundEvents.GENERIC_EXPLODE.value(), center, 1, 1.4F);
                return true;
            }
            for (var hit : cast.enemies(center.add(0, -.9, 0), HOLE_RADIUS)) {
                Vec3 in = center.subtract(hit.position().add(0, .9, 0));
                double far = in.length();
                if (far < .5) { continue; }
                cast.push(hit, in.scale((.055 + .05 * (1 - far / HOLE_RADIUS)) / far).multiply(1, .5, 1));
            }
            return true;
        });
    }

    /** It leaves his feet, goes after his victim along the ground and, where it stops, five claws come up and close. */
    private void crawl(ServerLevel level, int tick) {
        if (tick < LET_GO || tick > ARRIVE) { return; }
        var cast = cast();
        if (tick == LET_GO) {
            shadow = cast.ground(position());
            cast.sound(SoundEvents.WARDEN_DIG, shadow, .7F, 1.6F);
        }
        if (tick < ARRIVE) {
            if ((tick - LET_GO) % 2 != 0) { return; }
            Vec3 way = victim.position().subtract(shadow).multiply(1, 0, 1);
            double step = Math.min(way.length(), CRAWL_SPEED * 2);
            Vec3 next = step < .05 ? shadow : cast.ground(new Vec3(shadow.x, victim.getY() + (shadow.y - victim.getY()) * .7, shadow.z).add(way.normalize().scale(step)));
            MageCue.show(this, Kind.CRAWL, tick, shadow, next, 2);
            shadow = next;
            return;
        }
        Vec3 ground = shadow;
        int close = SNAP - ARRIVE;
        MageCue.show(this, Kind.CLAWS, 0, ground, Vec3.ZERO, close);
        cast.sound(SoundEvents.WARDEN_EMERGE, ground, .5F, 1.8F);
        cast.later(close, age -> {
            if (age < close - 1) { return true; }
            for (var hit : cast.enemies(ground.add(0, .5, 0), CLAW_RADIUS)) {
                if (cast.damage(hit, CLAW_DAMAGE)) { cast.effect(hit, MobEffects.DARKNESS, 50, 0); }
            }
            cast.sound(SoundEvents.EVOKER_FANGS_ATTACK, ground, 1.2F, .6F);
            return false;
        });
    }

    @Override protected SoundEvent getAmbientSound() { return SoundEvents.WARDEN_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.ENDERMAN_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.ENDERMAN_DEATH; }
    @Override public float getVoicePitch() { return super.getVoicePitch() * .7F; }
    @Override protected float getSoundVolume() { return .7F; }
}
