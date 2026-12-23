package com.arcanegrimoires.mob;

import com.arcanegrimoires.magic.SpellEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** A five-block brute that walks on its knuckles, bounds at its target and rakes everything in front of it. */
public final class HornedYetiEntity extends Monster implements GeoEntity {
    // The clips' foot speed matches these modifiers at MOVEMENT_SPEED .3. Change them together.
    private static final double STROLL_SPEED = .59;
    private static final double CHASE_SPEED = 1.05;
    private static final int ATTACK_TICKS = 29;
    /** The sweep crosses the front .65 s into the clip, plus the controller's 3-tick blend. */
    private static final int IMPACT_TICK = 16;
    /** Horizontal reach of the sweep beyond the hitbox. */
    private static final double REACH = 2;
    /** The collapse lasts 44 ticks. The body stays on the ground for 16 more. */
    private static final int DEATH_TICKS = 60;
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.horned_yeti.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.horned_yeti.walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("animation.horned_yeti.run");
    private static final RawAnimation ATTACK = RawAnimation.begin().thenPlay("animation.horned_yeti.attack");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("animation.horned_yeti.death");

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private LivingEntity victim;
    private int attackTick;

    public HornedYetiEntity(EntityType<? extends HornedYetiEntity> type, Level level) {
        super(type, level);
        xpReward = 40;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 150)
                .add(Attributes.ARMOR, 8)
                .add(Attributes.ATTACK_DAMAGE, 14)
                .add(Attributes.ATTACK_KNOCKBACK, 1.5)
                .add(Attributes.MOVEMENT_SPEED, .3)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.FOLLOW_RANGE, 32);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        // The goal also marks the mob as aggressive, a synced flag that selects the running clip.
        goalSelector.addGoal(2, new MeleeAttackGoal(this, CHASE_SPEED, true));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, STROLL_SPEED));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected AABB getAttackBoundingBox() {
        return getBoundingBox().inflate(REACH, 0, REACH);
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
        if (victim != null && attackTick < IMPACT_TICK) getLookControl().setLookAt(victim, 30, 30);
        if (attackTick == IMPACT_TICK) sweep();
        if (++attackTick > ATTACK_TICKS) {
            attackTick = 0;
            victim = null;
        }
    }

    /** Hits the target and any player caught in the front half of the swing. */
    private void sweep() {
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, .5F);
        if (!SpellEffects.canAttack(this)) return;
        Vec3 front = Vec3.directionFromRotation(0, yBodyRot);
        for (LivingEntity hit : level().getEntitiesOfClass(LivingEntity.class, getAttackBoundingBox(),
                living -> living != this && (living == victim || living instanceof Player) && canAttack(living))) {
            Vec3 offset = hit.position().subtract(position()).multiply(1, 0, 1);
            if (offset.dot(front) >= 0 && hasLineOfSight(hit)) super.doHurtTarget(hit);
        }
    }

    @Override
    protected void tickDeath() {
        if (++deathTime == 30) playSound(SoundEvents.RAVAGER_STEP, 2, .5F);
        if (deathTime >= DEATH_TICKS && !level().isClientSide() && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(RemovalReason.KILLED);
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement", 5, state -> {
            if (isDeadOrDying()) return PlayState.STOP;
            if (!state.isMoving()) return state.setAndContinue(IDLE);
            return state.setAndContinue(isAggressive() ? RUN : WALK);
        }));
        controllers.add(new AnimationController<>(this, "combat", 3, state -> PlayState.STOP)
                .triggerableAnim("attack", ATTACK));
        // Registered last, so the collapse overrides a swing in progress.
        controllers.add(new AnimationController<>(this, "death", 0, state ->
                isDeadOrDying() ? state.setAndContinue(DEATH) : PlayState.STOP));
    }

    /** The horns and forearms reach past the hitbox, so keep drawing them at the edge of the screen. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(2, 1, 2);
    }

    @Override public int getMaxHeadYRot() { return 40; }
    @Override public int getAmbientSoundInterval() { return 160; }
    @Override public float getVoicePitch() { return .55F + Mth.nextFloat(random, -.05F, .05F); }
    @Override protected float getSoundVolume() { return 1.6F; }
    @Override protected void playStepSound(BlockPos pos, BlockState state) { playSound(SoundEvents.RAVAGER_STEP, .6F, .7F); }
    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.POLAR_BEAR_WARNING; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.POLAR_BEAR_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.POLAR_BEAR_DEATH; }
}
