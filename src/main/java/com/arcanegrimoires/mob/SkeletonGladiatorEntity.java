package com.arcanegrimoires.mob;

import com.arcanegrimoires.magic.SpellEffects;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** A melee undead. It walks while idle, runs at its target, and its sword lands partway through the swing. */
public final class SkeletonGladiatorEntity extends Monster implements GeoEntity {
    // The clips' foot speed matches these modifiers at MOVEMENT_SPEED .27. Change them together.
    private static final double STROLL_SPEED = .68;
    private static final double CHASE_SPEED = 1.2;
    private static final int ATTACK_TICKS = 18;
    private static final int IMPACT_TICK = 8;
    /** The collapse lasts 32 ticks. The remains stay on the ground for 8 more. */
    private static final int DEATH_TICKS = 40;
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.skeleton_gladiator.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.skeleton_gladiator.walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("animation.skeleton_gladiator.run");
    private static final RawAnimation ATTACK = RawAnimation.begin().thenPlay("animation.skeleton_gladiator.attack");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("animation.skeleton_gladiator.death");

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private LivingEntity victim;
    private int attackTick;

    public SkeletonGladiatorEntity(EntityType<? extends SkeletonGladiatorEntity> type, Level level) {
        super(type, level);
        xpReward = 10;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 40)
                .add(Attributes.ARMOR, 6)
                .add(Attributes.ATTACK_DAMAGE, 7)
                .add(Attributes.MOVEMENT_SPEED, .27)
                .add(Attributes.KNOCKBACK_RESISTANCE, .4)
                .add(Attributes.FOLLOW_RANGE, 24);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        // The goal also marks the mob as aggressive, a synced flag that selects the running clip.
        goalSelector.addGoal(2, new MeleeAttackGoal(this, CHASE_SPEED, true));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, STROLL_SPEED));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    /** Starts the swing. The damage waits for the impact tick. */
    @Override
    public boolean doHurtTarget(Entity target) {
        if (attackTick > 0 || !(target instanceof LivingEntity living) || !SpellEffects.canAttack(this)) return false;
        victim = living;
        attackTick = 1;
        triggerAnim("combat", "attack");
        return true;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (attackTick == 0) return;
        // Plant the feet during the swing.
        getNavigation().stop();
        getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0);
        if (victim != null) getLookControl().setLookAt(victim, 30, 30);
        if (attackTick == IMPACT_TICK) {
            playSound(SoundEvents.PLAYER_ATTACK_SWEEP, .8F, .8F);
            if (victim != null && victim.isAlive() && SpellEffects.canAttack(this)
                    && isWithinMeleeAttackRange(victim) && hasLineOfSight(victim)) super.doHurtTarget(victim);
        }
        if (++attackTick > ATTACK_TICKS) {
            attackTick = 0;
            victim = null;
        }
    }

    @Override
    protected void tickDeath() {
        if (++deathTime >= DEATH_TICKS && !level().isClientSide() && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(RemovalReason.KILLED);
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement", 3, state -> {
            if (isDeadOrDying()) return PlayState.STOP;
            if (!state.isMoving()) return state.setAndContinue(IDLE);
            return state.setAndContinue(isAggressive() ? RUN : WALK);
        }));
        controllers.add(new AnimationController<>(this, "combat", 2, state -> PlayState.STOP)
                .triggerableAnim("attack", ATTACK));
        // Registered last, so the collapse overrides a swing in progress.
        controllers.add(new AnimationController<>(this, "death", 0, state ->
                isDeadOrDying() ? state.setAndContinue(DEATH) : PlayState.STOP));
    }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.SKELETON_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.SKELETON_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.SKELETON_DEATH; }
}
