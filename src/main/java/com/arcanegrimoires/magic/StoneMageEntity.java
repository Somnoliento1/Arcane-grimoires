package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.MageCue;
import com.arcanegrimoires.net.StoneCue;
import com.arcanegrimoires.net.StoneCue.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;

/** Roca Primordial: slow and hard to bring down. He walks up to his victim, and the ground does the rest. */
public final class StoneMageEntity extends ElementalMageEntity {
    public static final int SPIKES = 0, THROW = 1, SLAM = 2, ARMOR = 3, STONES = 3;
    public static final float SPIKE_DAMAGE = 6, ROCK_DAMAGE = 8, SLAM_DAMAGE = 9, SHELLED = .35F;
    public static final double SLAM_RADIUS = 4.8;
    static final List<Technique> TECHNIQUES = List.of(new Technique("spikes", 36, 60),
            new Technique("throw", 40, 70),
            new Technique("slam", 40, 60),
            new Technique("armor", 30, 260));
    /** Ticks of the clips, the same as in blender/mages.py. */
    private static final int FIST = 15, TEAR = 7, RELEASE = 25, FALL = 17, RISE = 13;
    private static final int LINE = 8, INTERVAL = 2;
    private static final double STRIDE = 1.35, ROCK_SPEED = 1.2;
    private static final EntityDataAccessor<Integer> SHELL = SynchedEntityData.defineId(StoneMageEntity.class, EntityDataSerializers.INT);
    private Vec3 held = Vec3.ZERO;
    private BlockState rock;
    /** The cue of the rock in his hand. */
    private long lifted;

    public StoneMageEntity(EntityType<? extends StoneMageEntity> type, Level level) {
        super(type, level, "primordial_stone", TECHNIQUES);
        xpReward = 16;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return attributes(70, .22).add(Attributes.ARMOR, 6).add(Attributes.KNOCKBACK_RESISTANCE, .7);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(SHELL, 0);
    }

    /** Stones still turning around him. Each one stops a blow. */
    public int shell() { return entityData.get(SHELL); }

    @Override protected double near() { return 0; }
    @Override protected double far() { return 18; }
    @Override protected int locked(int technique) { return technique == SPIKES ? 11 : technique == THROW ? RELEASE - 1 : technique == SLAM ? 12 : 0; }

    @Override
    protected double eagerness(int technique, LivingEntity target, double distance) {
        return switch (technique) {
            case SPIKES -> distance > 2.5 && distance < 11 ? 5 : -1;
            case THROW -> distance > 5 ? 5 : -1;
            case SLAM -> distance < 4 ? 10 : -1;
            default -> shell() == 0 && getHealth() < getMaxHealth() * .75 ? 8 : -1;
        };
    }

    @Override
    protected void act(ServerLevel level, int technique, int tick) {
        if (tick == 1) { rock = Pillars.rock(level, blockPosition().below()); }
        switch (technique) {
            case SPIKES -> {
                if (tick == 4) { playSound(SoundEvents.RAVAGER_AMBIENT, .8F, .7F); }
                if (tick == FIST) { spikes(level); }
            }
            case THROW -> {
                if (tick == TEAR) { tear(level); }
                if (tick > TEAR + 6 && tick < RELEASE) { carry(level, tick); }
                if (tick == RELEASE) { hurl(level); }
            }
            case SLAM -> {
                if (tick == 5) { playSound(SoundEvents.RAVAGER_ROAR, .7F, .8F); }
                if (tick == FALL) { slam(level); }
            }
            default -> {
                if (tick == 5) { playSound(SoundEvents.DEEPSLATE_BREAK, 1, .6F); }
                if (tick == RISE) {
                    entityData.set(SHELL, STONES);
                    Pillars.dust(level, rock, position().add(0, .3, 0), 50, .8);
                    playSound(SoundEvents.DEEPSLATE_PLACE, 1.5F, .5F);
                }
            }
        }
    }

    private void stone(ServerLevel level, Kind kind, long id, Vec3 point, Vec3 other, BlockState state, int a, int b) {
        MageCue.show(level, point, new StoneCue(kind, getId(), id, point, other, state, a, b));
    }

    /** Below zero, so that no pillar has it. */
    private static long burst(ServerLevel level) { return -1 - level.getGameTime(); }

    private Vec3 fist() { return cast().ground(beside(1.35, .25, 0)); }

    private void spikes(ServerLevel level) {
        var cast = cast();
        Vec3 way = facing(), start = fist();
        stone(level, Kind.ECHO, 0, start, new Vec3(1.8, 0, 0), rock, 0, 0);
        Pillars.dust(level, rock, start, 24, .4);
        cast.sound(SoundEvents.DEEPSLATE_BREAK, start, 1.4F, .6F);
        long id = level.getGameTime();
        Vec3[] tip = {start.subtract(way.scale(.4))};
        var hurt = new HashSet<Integer>();
        cast.later(LINE * INTERVAL, age -> {
            if (age % INTERVAL != 0) { return true; }
            Vec3 at = step(level, tip[0], way);
            if (at == null) { return false; }
            tip[0] = at;
            BlockState ground = Pillars.rock(level, BlockPos.containing(at).below());
            stone(level, Kind.SPIKE, id, at, way, ground, age / INTERVAL, 0);
            Pillars.dust(level, ground, at.add(0, .3, 0), 12, .3);
            cast.sound(SoundEvents.POINTED_DRIPSTONE_LAND, at, .8F, .7F);
            for (var hit : cast.enemies(at.add(0, .7, 0), 1.5)) {
                if (hurt.add(hit.getId()) && cast.damage(hit, SPIKE_DAMAGE)) { cast.push(hit, new Vec3(0, .2, 0)); }
            }
            return true;
        });
    }

    /** Where the next spike comes out, or null at a wall or a cliff. */
    private Vec3 step(ServerLevel level, Vec3 from, Vec3 way) {
        Vec3 above = from.add(0, 1.3, 0), ahead = above.add(way.scale(STRIDE));
        if (level.clip(new ClipContext(above, ahead, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) { return null; }
        var floor = level.clip(new ClipContext(ahead, ahead.add(0, -4.3, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return floor.getType() == HitResult.Type.MISS ? null : floor.getLocation().add(0, .05, 0);
    }

    // It goes with the fist of the clip: off the ground, over his head and then back.
    private Vec3 palm(int tick) {
        double up = Math.clamp((tick - 13) / 5.0, 0, 1), back = Math.clamp((tick - 18) / 4.0, 0, 1);
        return beside(1.7 - 1.1 * up - .9 * back, .55, 1.35 + 1.75 * up - .1 * back);
    }

    private void tear(ServerLevel level) {
        Vec3 ground = fist();
        held = palm(TEAR + 6);
        lifted = burst(level);
        stone(level, Kind.ROCK, lifted, ground, held, rock, -1, 0);
        Pillars.dust(level, rock, ground, 30, .4);
        playSound(SoundEvents.DEEPSLATE_BREAK, 1.2F, .7F);
    }

    private void carry(ServerLevel level, int tick) {
        Vec3 now = palm(tick);
        stone(level, Kind.ROCK, lifted, held, now, rock, tick, 0);
        held = now;
    }

    private void hurl(ServerLevel level) {
        var cast = cast();
        Vec3 from = held, aim = ahead(distanceTo(victim) / ROCK_SPEED * .5).add(0, victim.getBbHeight() * .5, 0).subtract(from).normalize();
        long id = lifted;
        BlockState state = rock;
        playSound(SoundEvents.RAVAGER_ATTACK, 1, .7F);
        cast.projectile(from, aim, ROCK_SPEED, 26, .5, false, hit -> {
            if (cast.damage(hit, ROCK_DAMAGE)) { cast.push(hit, aim.multiply(1, 0, 1).scale(.5).add(0, .05, 0)); }
        }, trail -> {}, (step, start, end, impact) -> {
            stone(level, Kind.ROCK, id, start, end, state, step, impact ? 1 : 0);
            if (!impact) { return; }
            stone(level, Kind.SHATTER, id, end.add(0, -.4, 0), Vec3.ZERO, state, 1, 1);
            Pillars.dust(level, state, end, 30, .4);
            cast.sound(SoundEvents.DEEPSLATE_BREAK, end, 1.4F, .8F);
        });
    }

    /** It runs along the ground: whoever jumps in time is not touched. */
    private void slam(ServerLevel level) {
        var cast = cast();
        Vec3 at = fist();
        stone(level, Kind.ECHO, 0, at, new Vec3(SLAM_RADIUS, 0, 0), rock, 0, 0);
        stone(level, Kind.SHATTER, burst(level), at, Vec3.ZERO, rock, 1, 1);
        Pillars.dust(level, rock, at, 60, 1.2);
        cast.sound(SoundEvents.GENERIC_EXPLODE.value(), at, .9F, .6F);
        cast.sound(SoundEvents.DEEPSLATE_BREAK, at, 1.6F, .5F);
        for (var hit : cast.enemies(at, SLAM_RADIUS)) {
            if (!hit.onGround() && hit.getY() > at.y + .35) { continue; }
            Vec3 out = hit.position().subtract(at).multiply(1, 0, 1);
            if (cast.damage(hit, SLAM_DAMAGE)) { cast.push(hit, (out.lengthSqr() < .01 ? facing() : out.normalize()).scale(.45).add(0, .15, 0)); }
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean shelled = !level().isClientSide && shell() > 0 && amount > 1 && invulnerableTime <= 10
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && source.getEntity() != null;
        if (!super.hurt(source, shelled ? amount * SHELLED : amount)) { return false; }
        if (shelled) {
            entityData.set(SHELL, shell() - 1);
            var level = (ServerLevel) level();
            Pillars.dust(level, Pillars.rock(level, blockPosition().below()), position().add(0, 1.4, 0), 24, .6);
            playSound(SoundEvents.DEEPSLATE_BREAK, 1.3F, .9F);
            // The last one takes his spell with it.
            if (shell() == 0) { interrupt(); }
        }
        return true;
    }

    @Override protected SoundEvent getAmbientSound() { return SoundEvents.RAVAGER_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.DEEPSLATE_HIT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.RAVAGER_DEATH; }
    @Override public float getVoicePitch() { return super.getVoicePitch() * .7F; }
    @Override protected float getSoundVolume() { return .5F; }
    @Override protected void playStepSound(BlockPos pos, BlockState state) { playSound(SoundEvents.DEEPSLATE_STEP, .5F, .6F); }
}
