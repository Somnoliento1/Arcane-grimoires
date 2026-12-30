package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.MageCue;
import com.arcanegrimoires.net.MageCue.Kind;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Llama Ceniza: three cinders from afar, a rock from the sky for whoever stands still and a whip for whoever comes close. */
public final class AshMageEntity extends ElementalMageEntity {
    public static final int SPARKS = 0, WHIP = 1, METEOR = 2;
    public static final float CINDER_DAMAGE = 3, WHIP_DAMAGE = 5, METEOR_DAMAGE = 9;
    public static final double WHIP_REACH = 4.4, METEOR_RADIUS = 2.7;
    static final List<Technique> TECHNIQUES = List.of(new Technique("sparks", 30, 50),
            new Technique("whip", 28, 50),
            new Technique("meteor", 46, 150));
    /** Ticks of the clips, the same as in blender/mages.py. */
    private static final int[] JABS = {12, 16, 20};
    private static final int CRACK = 10, LASH = 13, CALL = 9, LANDING = 34;
    private static final double CINDER_SPEED = 1.05, CINDER_RANGE = 24;
    private int cinders;

    public AshMageEntity(EntityType<? extends AshMageEntity> type, Level level) {
        super(type, level, "ash_flame", TECHNIQUES);
    }

    public static AttributeSupplier.Builder createAttributes() { return attributes(45, .27); }

    @Override protected double near() { return 6; }
    @Override protected double far() { return 19; }
    @Override protected int locked(int technique) { return technique == SPARKS ? 20 : technique == WHIP ? CRACK : CALL; }

    @Override
    protected double eagerness(int technique, LivingEntity target, double distance) {
        return switch (technique) {
            case WHIP -> distance < WHIP_REACH - .6 ? 9 : -1;
            case METEOR -> distance > 4 && room(target.position()) > 5 ? 6 : -1;
            default -> 4;
        };
    }

    @Override
    protected void act(ServerLevel level, int technique, int tick) {
        switch (technique) {
            case SPARKS -> {
                if (tick == 3) { playSound(SoundEvents.BLAZE_AMBIENT, .7F, .7F); }
                for (int jab : JABS) { if (tick == jab) { cinder(); } }
            }
            case WHIP -> {
                if (tick == 4) { playSound(SoundEvents.FIRECHARGE_USE, .8F, .6F); }
                if (tick == CRACK) {
                    MageCue.show(this, Kind.WHIP, 0, position(), facing(), 0);
                    playSound(SoundEvents.BLAZE_SHOOT, 1, .7F);
                }
                if (tick == LASH) { lash(); }
            }
            default -> {
                if (tick == 5) { playSound(SoundEvents.BLAZE_AMBIENT, 1, .5F); }
                if (tick == CALL) { call(level); }
            }
        }
    }

    private void cinder() {
        var cast = cast();
        Vec3 palm = beside(.95, .3, 1.55);
        Vec3 aim = ahead(distanceTo(victim) / CINDER_SPEED * .4).add(0, victim.getBbHeight() * .55, 0).subtract(palm).normalize();
        int id = ++cinders;
        MageCue.show(this, Kind.CINDER, id, palm, aim.scale(CINDER_SPEED), (int) Math.ceil(CINDER_RANGE / CINDER_SPEED));
        cast.tracedProjectile(palm, aim, CINDER_SPEED, CINDER_RANGE, .2, hit -> {
            cast.damage(hit, CINDER_DAMAGE);
            cast.ignite(hit, 2);
        }, (step, from, to, impact) -> {
            if (!impact) { return; }
            MageCue.show(this, Kind.CINDER_HIT, id, to, Vec3.ZERO, 0);
            cast.sound(SoundEvents.FIRE_EXTINGUISH, to, .5F, 1.5F);
        });
        cast.sound(SoundEvents.FIRECHARGE_USE, palm, .8F, 1.25F);
    }

    private void lash() {
        var cast = cast();
        Vec3 way = facing();
        for (var hit : cast.enemies(position().add(0, .6, 0), WHIP_REACH)) {
            Vec3 to = hit.position().subtract(position()).multiply(1, 0, 1);
            if (to.lengthSqr() > .4 && to.normalize().dot(way) < -.1 || !hasLineOfSight(hit)) { continue; }
            if (cast.damage(hit, WHIP_DAMAGE)) {
                cast.ignite(hit, 2);
                cast.push(hit, to.normalize().scale(.5).add(0, .05, 0));
            }
        }
    }

    /** Free height over a point, up to the one the rock falls from. */
    private double room(Vec3 ground) {
        Vec3 from = ground.add(0, 1.2, 0), to = ground.add(0, 18, 0);
        var roof = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return (roof.getType() == HitResult.Type.MISS ? to : roof.getLocation()).y - ground.y;
    }

    /** Once called it falls, even if he does not live to see it. */
    private void call(ServerLevel level) {
        var cast = cast();
        Vec3 ground = cast.ground(ahead(6));
        int fall = LANDING - CALL;
        MageCue.show(this, Kind.METEOR, 0, ground, new Vec3(METEOR_RADIUS, Math.max(4, room(ground) - 1), 0), fall);
        cast.sound(SoundEvents.GHAST_SHOOT, ground, 1.2F, .5F);
        MagicRuntime.scheduleWorld(level, fall, age -> {
            if (age < fall - 1) { return true; }
            for (var hit : cast.enemies(ground, METEOR_RADIUS)) {
                cast.blastDamage(hit, METEOR_DAMAGE);
                cast.ignite(hit, 3);
                Vec3 out = hit.position().subtract(ground).multiply(1, 0, 1);
                cast.push(hit, (out.lengthSqr() < .01 ? Vec3.ZERO : out.normalize().scale(.4)).add(0, .2, 0));
            }
            level.sendParticles(ParticleTypes.LAVA, ground.x, ground.y + .3, ground.z, 14, .6, .2, .6, 0);
            cast.sound(SoundEvents.GENERIC_EXPLODE.value(), ground, 1.3F, .8F);
            cast.sound(SoundEvents.FIRECHARGE_USE, ground, 1, .5F);
            return false;
        });
    }

    @Override protected SoundEvent getAmbientSound() { return SoundEvents.BLAZE_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.BLAZE_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.BLAZE_DEATH; }
    @Override public float getVoicePitch() { return super.getVoicePitch() * .7F; }
    @Override protected float getSoundVolume() { return .6F; }
    @Override public SoundSource getSoundSource() { return SoundSource.HOSTILE; }
}
