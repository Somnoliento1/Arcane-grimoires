package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.MageCue;
import com.arcanegrimoires.net.MageCue.Kind;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Bosque Espinado: he hardly walks. The roots go and look for whoever does not come to him. */
public final class ThornMageEntity extends ElementalMageEntity {
    public static final int DARTS = 0, ROOTS = 1, SPORES = 2, BRAMBLE = 3;
    public static final float BRAMBLE_DAMAGE = 1.5F;
    public static final double BRAMBLE_RADIUS = 2.7, ROOT_RADIUS = 1.5;
    static final List<Technique> TECHNIQUES = List.of(new Technique("darts", 30, 45),
            new Technique("roots", 52, 150),
            new Technique("spores", 38, 320),
            new Technique("bramble", 36, 170));
    /** Places in the book of the spells he reads from it, and how much of their damage they keep. */
    private static final int THORN_DARTS = 0, WILD_SPORES = 4;
    private static final float DART_POWER = .6F, ROOT_POWER = .6F;
    /** Ticks of the clips, the same as in blender/mages.py. */
    private static final int AIMED = 12, BURY = 14, BLOOM = 16, PLUCK = 7, THROW = 18;
    private static final int GRIP = 32, FLIGHT = 14, BRAMBLE_TICKS = 110, PRICK = 15;
    private static final double ROOT_SPEED = .85, ROOT_RANGE = 15;

    public ThornMageEntity(EntityType<? extends ThornMageEntity> type, Level level) {
        super(type, level, "thornwood", TECHNIQUES);
        xpReward = 14;
    }

    public static AttributeSupplier.Builder createAttributes() { return attributes(54, .23).add(Attributes.KNOCKBACK_RESISTANCE, .5); }

    @Override protected double near() { return 5; }
    @Override protected double far() { return 18; }
    @Override protected int locked(int technique) { return technique == DARTS ? AIMED : technique == ROOTS ? BURY - 1 : technique == BRAMBLE ? THROW - 1 : BLOOM; }

    @Override
    protected double eagerness(int technique, LivingEntity target, double distance) {
        return switch (technique) {
            case ROOTS -> distance < ROOT_RANGE - 2 ? 6 : -1;
            case SPORES -> distance > 4 ? 5 : -1;
            case BRAMBLE -> distance > 3 && distance < 15 ? 6 : -1;
            default -> 4;
        };
    }

    @Override
    protected void act(ServerLevel level, int technique, int tick) {
        switch (technique) {
            case DARTS -> { if (tick == AIMED) { recite(THORN_DARTS, DART_POWER); } }
            case ROOTS -> {
                if (tick == 5) { playSound(SoundEvents.RAVAGER_AMBIENT, .7F, .6F); }
                if (tick == BURY) { roots(level); }
            }
            case SPORES -> {
                if (tick < BLOOM && tick % 3 == 1) { playSound(SoundEvents.AZALEA_LEAVES_HIT, 1.2F, .7F); }
                if (tick == BLOOM) {
                    recite(WILD_SPORES, 1);
                    level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, getX(), getY() + 2.4, getZ(), 30, .7, .4, .7, .02);
                    playSound(SoundEvents.SPORE_BLOSSOM_BREAK, 1.4F, .6F);
                }
            }
            default -> {
                if (tick == PLUCK) { playSound(SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, 1, .8F); }
                if (tick == THROW) { sow(level); }
            }
        }
    }

    /** They go under the ground to where his victim was. The furrow they leave is the warning. */
    private void roots(ServerLevel level) {
        var cast = new Cast(this, victim, com.arcanegrimoires.book.Grimoires.get("thornwood"), ROOT_POWER);
        Vec3 from = cast.ground(beside(1.3, .3, 0)), way = ahead(8).subtract(from).multiply(1, 0, 1);
        Vec3 to = cast.ground(from.add(way.length() > ROOT_RANGE ? way.normalize().scale(ROOT_RANGE) : way));
        int travel = Math.max(7, (int) Math.ceil(from.distanceTo(to) / ROOT_SPEED));
        MageCue.show(this, Kind.ROOTS, 0, from, to, travel);
        cast.sound(SoundEvents.ROOTED_DIRT_BREAK, from, 1.4F, .6F);
        cast.later(travel + 1, age -> {
            if (age < travel) {
                Vec3 at = from.lerp(to, age / (double) travel);
                if (age % 3 == 0) { cast.sound(SoundEvents.MANGROVE_ROOTS_BREAK, at, .8F, .7F); }
                return true;
            }
            var wood = ThornWoodSpecies.detectBlend(level, to).at(0).species();
            for (var hit : cast.enemies(to.add(0, .5, 0), ROOT_RADIUS + .5)) { StranglingRoots.grip(cast, hit, to, wood, GRIP); }
            cast.sound(SoundEvents.MANGROVE_ROOTS_PLACE, to, 1.3F, .5F);
            return false;
        });
    }

    private void sow(ServerLevel level) {
        var cast = cast();
        Vec3 hand = beside(.9, .3, 1.5), ground = cast.ground(ahead(FLIGHT * .6));
        MageCue.show(this, Kind.SEED, 0, hand, ground, FLIGHT);
        cast.sound(SoundEvents.EGG_THROW, hand, 1, .6F);
        cast.later(FLIGHT + BRAMBLE_TICKS, time -> {
            int age = time - FLIGHT;
            if (age < 0) { return true; }
            if (age == 0) {
                MageCue.show(this, Kind.BRAMBLE, 0, ground, Vec3.ZERO, BRAMBLE_TICKS);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AZALEA_LEAVES.defaultBlockState()), ground.x, ground.y + .3, ground.z, 40, 1.2, .2, 1.2, .1);
                cast.sound(SoundEvents.SWEET_BERRY_BUSH_PLACE, ground, 1.5F, .5F);
            }
            // The first ticks are to get out of there.
            if (age < 10) { return true; }
            for (var hit : cast.enemies(ground.add(0, .5, 0), BRAMBLE_RADIUS)) {
                cast.effect(hit, MobEffects.MOVEMENT_SLOWDOWN, 8, 2);
                if (age % PRICK == 0 && cast.damage(hit, BRAMBLE_DAMAGE)) { cast.sound(SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, hit.position(), .8F, 1); }
            }
            return true;
        });
    }

    @Override protected SoundEvent getAmbientSound() { return SoundEvents.AZALEA_LEAVES_STEP; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.MANGROVE_ROOTS_HIT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.CHERRY_WOOD_BREAK; }
    @Override public float getVoicePitch() { return super.getVoicePitch() * .55F; }
    @Override protected float getSoundVolume() { return 1.4F; }
}
