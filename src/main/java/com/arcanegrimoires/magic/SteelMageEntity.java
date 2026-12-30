package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.MageCue;
import com.arcanegrimoires.net.MageCue.Kind;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;

/** Acero Fantasmal: the only one of them who does not run away. He floats over a ring of six swords, and they do what the big one does not reach. */
public final class SteelMageEntity extends ElementalMageEntity {
    public static final int DAGGERS = 0, GUILLOTINE = 1, CAGE = 2, THRUST = 3, SWORDS = 6;
    public static final float CAGE_DAMAGE = 7, THRUST_DAMAGE = 8;
    public static final double CAGE_RADIUS = 3.2;
    static final List<Technique> TECHNIQUES = List.of(new Technique("daggers", 36, 50),
            new Technique("guillotine", 52, 130),
            new Technique("cage", 56, 160),
            new Technique("thrust", 38, 70));
    /** Places in the book of the spells he reads from it, and how much of their damage they keep. */
    private static final int FLYING_DAGGER = 0, SPECTRAL_GUILLOTINE = 3;
    private static final float DAGGER_POWER = .35F, GUILLOTINE_POWER = .45F;
    /** Ticks of the clips, the same as in blender/mages.py. */
    private static final int[] ORDERS = {12, 17, 22};
    private static final int RAISE = 12, TRACE = 14, CLOSE = 40, AIMED = 13, DASH = 15, STOP = 21;
    private static final double DASH_SPEED = .85;
    private final HashSet<Integer> run = new HashSet<>();
    private Vec3 line = Vec3.ZERO, start = Vec3.ZERO;

    public SteelMageEntity(EntityType<? extends SteelMageEntity> type, Level level) {
        super(type, level, "phantom_steel", TECHNIQUES);
        xpReward = 16;
    }

    public static AttributeSupplier.Builder createAttributes() { return attributes(60, .25).add(Attributes.ARMOR, 8).add(Attributes.KNOCKBACK_RESISTANCE, .6); }

    /** Swords that are not in his ring at that tick of the spell he is casting. */
    public static int thrown(int technique, double age) {
        if (technique == CAGE) { return age >= TRACE && age < CLOSE + 8 ? SWORDS : 0; }
        if (technique != DAGGERS) { return 0; }
        int gone = 0;
        for (int order : ORDERS) { if (age >= order) { gone++; } }
        return gone;
    }

    @Override protected double near() { return 0; }
    @Override protected double far() { return 17; }
    @Override protected int locked(int technique) { return technique == DAGGERS ? ORDERS[2] : technique == THRUST ? AIMED : technique == GUILLOTINE ? RAISE : TRACE; }

    @Override
    protected double eagerness(int technique, LivingEntity target, double distance) {
        return switch (technique) {
            case THRUST -> distance < 7.5 && Math.abs(target.getY() - getY()) < 1.5 ? 8 : -1;
            case GUILLOTINE -> distance > 2 ? 5.5 : -1;
            case CAGE -> distance > 2.5 ? 6 : -1;
            default -> distance > 3 ? 5 : 2;
        };
    }

    @Override
    protected void act(ServerLevel level, int technique, int tick) {
        switch (technique) {
            case DAGGERS -> { for (int order : ORDERS) { if (tick == order) { recite(FLYING_DAGGER, DAGGER_POWER); } } }
            case GUILLOTINE -> { if (tick == RAISE) { recite(SPECTRAL_GUILLOTINE, GUILLOTINE_POWER); } }
            case CAGE -> { if (tick == TRACE) { cage(level); } }
            default -> thrust(level, tick);
        }
    }

    /** A circle of swords with the points inwards. The way out is between them, before they close. */
    private void cage(ServerLevel level) {
        var cast = cast();
        Vec3 ground = cast.ground(ahead(5));
        int wait = CLOSE - TRACE;
        MageCue.show(this, Kind.CAGE, 0, ground, Vec3.ZERO, wait);
        cast.sound(SoundEvents.TRIDENT_RETURN, ground, 1.2F, .8F);
        cast.later(wait, age -> {
            if (age < 8) { cast.sound(SoundEvents.CHAIN_HIT, ground, .5F, 1.2F + age * .08F); }
            if (age == wait - 4) { cast.sound(SoundEvents.TRIDENT_THROW.value(), ground, 1.4F, .8F); }
            if (age < wait - 1) { return true; }
            for (var hit : cast.enemies(ground.add(0, .5, 0), CAGE_RADIUS)) { cast.damage(hit, CAGE_DAMAGE); }
            cast.sound(SoundEvents.ANVIL_LAND, ground, .5F, 1.5F);
            return false;
        });
    }

    private void thrust(ServerLevel level, int tick) {
        if (tick == 4) { playSound(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), 1.4F, .7F); }
        if (tick == AIMED) { line = flat(victim.position().subtract(position())); }
        if (tick == DASH) {
            start = position();
            run.clear();
            playSound(SoundEvents.TRIDENT_RIPTIDE_1.value(), 1, 1.2F);
        }
        if (tick < DASH || tick > STOP) { return; }
        var cast = cast();
        setDeltaMovement(line.x * DASH_SPEED, Math.min(0, getDeltaMovement().y), line.z * DASH_SPEED);
        hasImpulse = true;
        for (var hit : cast.enemies(position().add(line.scale(1.2)).add(0, .3, 0), 1.7)) {
            if (run.add(hit.getId()) && cast.damage(hit, THRUST_DAMAGE)) { cast.push(hit, line.scale(.7)); }
        }
        if (tick == STOP) {
            setDeltaMovement(getDeltaMovement().multiply(.2, 1, .2));
            MageCue.show(this, Kind.THRUST, 0, start, position(), 0);
        }
    }

    @Override protected SoundEvent getAmbientSound() { return SoundEvents.ARMOR_EQUIP_IRON.value(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.IRON_GOLEM_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.IRON_GOLEM_DEATH; }
    @Override public float getVoicePitch() { return super.getVoicePitch() * 1.3F; }
    @Override protected float getSoundVolume() { return .7F; }
}
