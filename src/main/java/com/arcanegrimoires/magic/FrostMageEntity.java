package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.MageCue;
import com.arcanegrimoires.net.MageCue.Kind;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;

/** Invierno Eterno: slow and heavy, with a blade for whoever comes close and the sky for whoever stays away. */
public final class FrostMageEntity extends ElementalMageEntity {
    public static final int ICICLE = 0, NOVA = 1, ICEFALL = 2, SWEEP = 3;
    public static final float ICICLE_DAMAGE = 5, NOVA_DAMAGE = 3, FALL_DAMAGE = 5, SWEEP_DAMAGE = 7;
    public static final double NOVA_SPEED = .42, NOVA_RADIUS = 6.3, FALL_RADIUS = 1.3, SWEEP_REACH = 4.6;
    /** The ring freezes whoever has the feet lower than this: it can be jumped over. */
    private static final double NOVA_HEIGHT = .55;
    static final List<Technique> TECHNIQUES = List.of(new Technique("icicle", 32, 40),
            new Technique("nova", 42, 150),
            new Technique("icefall", 48, 130),
            new Technique("sweep", 34, 45));
    /** Ticks of the clips, the same as in blender/mages.py. */
    private static final int THRUST = 14, STAB = 18, CUT = 13;
    private static final int[] CALLS = {12, 17, 22, 27, 32};
    private static final int FALL = 17, FREEZE = 24;
    private static final double ICICLE_SPEED = 1.35, ICICLE_RANGE = 25;

    public FrostMageEntity(EntityType<? extends FrostMageEntity> type, Level level) {
        super(type, level, "eternal_winter", TECHNIQUES);
        xpReward = 14;
    }

    public static AttributeSupplier.Builder createAttributes() { return attributes(56, .24).add(Attributes.ARMOR, 4).add(Attributes.KNOCKBACK_RESISTANCE, .4); }

    @Override protected double near() { return 0; }
    @Override protected double far() { return 18; }
    @Override protected int locked(int technique) { return technique == ICICLE ? THRUST - 1 : technique == SWEEP ? 10 : technique == ICEFALL ? 40 : 0; }

    @Override
    protected double eagerness(int technique, LivingEntity target, double distance) {
        return switch (technique) {
            case SWEEP -> distance < SWEEP_REACH - .8 ? 9 : -1;
            case NOVA -> distance < NOVA_RADIUS - 1 ? 7 : -1;
            case ICEFALL -> distance > 4 && room(target.position()) > 4 ? 6 : -1;
            default -> distance > 3 ? 5 : 2;
        };
    }

    @Override
    protected void act(ServerLevel level, int technique, int tick) {
        switch (technique) {
            case ICICLE -> { if (tick == THRUST) { icicle(); } }
            case NOVA -> {
                if (tick == 8) { playSound(SoundEvents.PLAYER_HURT_FREEZE, 1, .6F); }
                if (tick == STAB) { nova(level); }
            }
            case ICEFALL -> { for (int i = 0; i < CALLS.length; i++) { if (tick == CALLS[i]) { call(level, i); } } }
            default -> {
                if (tick == CUT - 2) { playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, .6F); }
                if (tick == CUT) { sweep(level); }
            }
        }
    }

    private void icicle() {
        Vec3 point = beside(1.6, .3, 1.35);
        shoot(Kind.ICICLE, point, aim(point, ICICLE_SPEED), ICICLE_SPEED, ICICLE_RANGE, .3, (cast, hit) -> {
            if (cast.damage(hit, ICICLE_DAMAGE)) { IceSpells.chill(cast, hit, 50, false); }
        }, SoundEvents.GLASS_BREAK).sound(SoundEvents.GLASS_BREAK, point, .8F, 1.4F);
    }

    /** The cold leaves him as a ring along the ground, instead of reaching everyone at once. */
    private void nova(ServerLevel level) {
        var cast = cast();
        Vec3 center = cast.ground(beside(.8, .3, 0));
        MageCue.show(this, Kind.NOVA, 0, center, Vec3.ZERO, 0);
        cast.sound(SoundEvents.GLASS_BREAK, center, 1.5F, .5F);
        var hurt = new HashSet<Integer>();
        cast.later((int) Math.ceil(NOVA_RADIUS / NOVA_SPEED), age -> {
            double front = NOVA_SPEED * (age + 1);
            if (age % 3 == 0) { cast.sound(SoundEvents.SNOW_BREAK, center, 1, .7F); }
            for (var hit : cast.enemies(center, NOVA_RADIUS + .5)) {
                double far = hit.position().subtract(center).horizontalDistance();
                if (far > front + .35 || far < front - 1 || hit.getY() - center.y > NOVA_HEIGHT || !hurt.add(hit.getId())) { continue; }
                if (!cast.damage(hit, NOVA_DAMAGE)) { continue; }
                IceSpells.chill(cast, hit, FREEZE, true);
                com.arcanegrimoires.net.ArcaneVisuals.iceShell(cast, hit.getId(), FREEZE);
            }
            return true;
        });
    }

    /** The first one and the last one fall where his victim is; the rest, around where it is going. */
    private void call(ServerLevel level, int index) {
        var cast = cast();
        Vec3 near = index % 4 == 0 ? ahead(3) : ahead(12).add((random.nextDouble() - .5) * 4, 0, (random.nextDouble() - .5) * 4), ground = cast.ground(near);
        MageCue.show(this, Kind.ICEFALL, index, ground, new Vec3(0, Math.min(10, Math.max(3, room(ground) - 1)), 0), FALL);
        cast.sound(SoundEvents.AMETHYST_BLOCK_RESONATE, ground, 1, 1.3F);
        MagicRuntime.scheduleWorld(level, FALL, age -> {
            if (age < FALL - 1) { return true; }
            for (var hit : cast.enemies(ground, FALL_RADIUS + .2)) { if (cast.damage(hit, FALL_DAMAGE)) { IceSpells.chill(cast, hit, 30, false); } }
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()), ground.x, ground.y + .3, ground.z, 24, .5, .2, .5, .12);
            cast.sound(SoundEvents.GLASS_BREAK, ground, 1.1F, .8F);
            return false;
        });
    }

    private void sweep(ServerLevel level) {
        var cast = cast();
        Vec3 way = facing();
        MageCue.show(this, Kind.SWEEP, 0, position(), way, 0);
        cast.sound(SoundEvents.GLASS_PLACE, position(), 1.3F, .6F);
        for (var hit : cast.enemies(position().add(0, .5, 0), SWEEP_REACH)) {
            Vec3 to = hit.position().subtract(position()).multiply(1, 0, 1);
            if (to.lengthSqr() > .6 && to.normalize().dot(way) < .5 || !hasLineOfSight(hit)) { continue; }
            if (cast.damage(hit, SWEEP_DAMAGE)) {
                IceSpells.chill(cast, hit, 30, false);
                cast.push(hit, way.scale(.35));
            }
        }
    }

    @Override public boolean canFreeze() { return false; }
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.STRAY_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.GLASS_HIT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.STRAY_DEATH; }
    @Override public float getVoicePitch() { return super.getVoicePitch() * .6F; }
}
