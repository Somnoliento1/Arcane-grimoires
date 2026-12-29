package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

/**
 * Pulso de Peso. The victim is crushed to its knees, and when it gets up it is still heavy for a while.
 * With the gravity of Lanzamiento Planetario, everyone around falls too.
 * Both stages are one status effect: level II while it kneels, level I afterwards. Clients read the stage
 * from the gravity attribute, which vanilla already synchronizes to everyone who can see the victim.
 */
public final class Weight {
    /** Ticks on its knees, and ticks until it is rid of the extra weight. */
    public static final int KNEEL = 50, HEAVY = 110;
    /** The first knee holds until this tick. Then the arms give in too. */
    public static final int COLLAPSE = 14;
    /** How far the weight spreads from the victim when the caster had the fist full of gravity, in blocks. */
    private static final double SPREAD = 7;
    public enum Load { NONE, HEAVY, CRUSHED }

    private static final ResourceLocation ID = ArcaneGrimoires.id("weight");
    private static final MobEffect WEIGHT = new MobEffect(MobEffectCategory.HARMFUL, 0xAE78ED) {}
            .addAttributeModifier(Attributes.GRAVITY, ID, 1, Operation.ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, ID, -.45, Operation.ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.FLYING_SPEED, ID, -.45, Operation.ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.JUMP_STRENGTH, ID, -.5, Operation.ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.FALL_DAMAGE_MULTIPLIER, ID, .5, Operation.ADD_MULTIPLIED_TOTAL);
    private static Holder<MobEffect> effect;

    private Weight() {}

    public static void register() { effect = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, ID, WEIGHT); }

    /** Works on both sides. */
    public static Load load(LivingEntity entity) {
        var gravity = entity.getAttribute(Attributes.GRAVITY);
        var modifier = gravity == null ? null : gravity.getModifier(ID);
        return modifier == null ? Load.NONE : modifier.amount() > 1.5 ? Load.CRUSHED : Load.HEAVY;
    }

    static void burden(LivingEntity target, LivingEntity source) {
        // The longer, weaker effect waits hidden under the strong one and takes over when it runs out.
        target.addEffect(new MobEffectInstance(effect, KNEEL, 1, false, false, true), source);
        target.addEffect(new MobEffectInstance(effect, HEAVY, 0, false, false, true), source);
    }

    /** Heavy for a moment, for as long as something keeps doing it. */
    static void load(LivingEntity target, LivingEntity source) {
        target.addEffect(new MobEffectInstance(effect, 12, 0, false, false, true), source);
    }

    public static void pulse(Cast c) {
        var hit = c.target(21);
        if (hit == null) { c.fail("message.arcane_grimoires.weight.target"); return; }
        var floor = c.floorBelow(hit, 3).getLocation();
        if (Imbue.spend(c, floor, SPREAD)) {
            for (var near : c.enemies(hit.position(), SPREAD)) { if (near != hit && !(near instanceof ArmorStand)) { kneel(c, near); } }
        }
        kneel(c, hit);
    }

    /** Brings someone to its knees and hurts it. */
    private static void kneel(Cast c, LivingEntity hit) {
        c.magicDamage(hit, 10);
        crush(c, hit);
    }

    static void crush(Cast c, LivingEntity hit) {
        MagicRuntime.pin(c.player, hit, KNEEL);
        burden(hit, c.player);
        c.move(hit, new Vec3(0, -.8, 0));
        c.sound(SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), hit.position(), 0.75F, 0.82F);

        var ground = new CrackedGround(c, hit);
        c.schedule(HEAVY, age -> {
            if (!hit.isAlive() || hit.isRemoved() || hit.level() != c.level) { return false; }
            Vec3 feet = hit.position();
            if (age >= KNEEL) {
                if (age % 6 == 0) { c.particles(ParticleTypes.REVERSE_PORTAL, feet.add(0, .1, 0), 6, hit.getBbWidth() * .5, .01); }
                return true;
            }
            if (!hit.onGround() && !hit.noPhysics && !hit.isPassenger()) {
                // Wings do not help either.
                c.move(hit, new Vec3(0, Mth.clamp(hit.getDeltaMovement().y - .2, -1.4, -.5), 0));
            } else if (!ground.struck()) {
                ground.strike(feet, 5);
                c.sound(SoundEvents.MACE_SMASH_GROUND, feet, .55F, .8F);
            }
            if (age == COLLAPSE && ground.struck()) {
                ground.strike(feet, 8);
                c.sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, feet, .5F, .72F);
            }
            return true;
        }, ground::heal, true);
    }

    /** Cracks drawn over the blocks under the victim. The blocks themselves are never touched. */
    static final class CrackedGround {
        private static int nextId = Integer.MIN_VALUE / 2;
        private final Cast c;
        private final int reach;
        private final int id;
        private BlockPos center;

        CrackedGround(Cast c, LivingEntity victim) {
            this.c = c;
            reach = Mth.clamp(Mth.ceil(victim.getBbWidth() / 2), 1, 2);
            id = nextId;
            nextId += (reach * 2 + 1) * (reach * 2 + 1);
        }

        boolean struck() { return center != null; }

        void strike(Vec3 feet, int depth) {
            if (center == null) { center = BlockPos.containing(feet.add(0, -.2, 0)); }
            draw(depth);
            var state = c.level.getBlockState(center);
            if (!state.isAir()) {
                c.particles(new BlockParticleOption(ParticleTypes.BLOCK, state), feet.add(0, .1, 0), 24, .35 + reach * .3, .3);
            }
        }

        void heal() { if (center != null) { draw(-1); } }

        private void draw(int depth) {
            int next = id;
            for (int x = -reach; x <= reach; x++) {
                for (int z = -reach; z <= reach; z++, next++) {
                    var pos = center.offset(x, 0, z);
                    int crack = depth < 0 ? -1 : depth - 2 * (Math.abs(x) + Math.abs(z)) + (int) (Mth.getSeed(pos) & 1);
                    if (crack >= 0 && !c.level.getBlockState(pos).isAir()) { c.level.destroyBlockProgress(next, pos, crack); }
                    else if (depth < 0) { c.level.destroyBlockProgress(next, pos, -1); }
                }
            }
        }
    }
}
