package com.arcanegrimoires.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.IronGolem;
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

/** Small camp guard whose server-controlled alert and dagger windup drive the client animations. */
public class GoblinEntity extends Monster implements GeoEntity {
    public static final int ALERT_TICKS = 29;
    public static final int ATTACK_TICKS = 9;
    private static final int IMPACT_TICK = 4;
    private static final int HURT_TICKS = 9;
    private static final int HOME_RADIUS = 20;
    private static final double SIGHT_RADIUS = 16;
    private static final double REINFORCEMENT_RADIUS = 14;

    public enum Expression { NEUTRAL, ALERT, ANGRY }
    public enum Action { NONE, ATTACK, HURT, HEAL, EMPOWER }
    private static final Expression[] EXPRESSIONS = Expression.values();
    private static final Action[] ACTIONS = Action.values();
    private static final EntityDataAccessor<Integer> EXPRESSION = SynchedEntityData.defineId(GoblinEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(GoblinEntity.class, EntityDataSerializers.INT);

    private static final RawAnimation BLINK = RawAnimation.begin().thenLoop("animation.goblin.blink");
    private static final RawAnimation NEUTRAL = RawAnimation.begin().thenLoop("animation.goblin.face_neutral");
    private static final RawAnimation ALERT = RawAnimation.begin().thenPlayAndHold("animation.goblin.face_alert");
    private static final RawAnimation ANGRY = RawAnimation.begin().thenPlayAndHold("animation.goblin.face_angry");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.goblin.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.goblin.walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("animation.goblin.run");
    private static final RawAnimation SWIM = RawAnimation.begin().thenLoop("animation.goblin.swim");
    private static final RawAnimation JUMP = RawAnimation.begin().thenPlayAndHold("animation.goblin.jump");
    private static final RawAnimation HURT = RawAnimation.begin().thenPlayAndHold("animation.goblin.hurt");
    private static final RawAnimation ATTACK = RawAnimation.begin().thenPlayAndHold("animation.goblin.attack");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("animation.goblin.death");

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private BlockPos campHome;
    private LivingEntity noticed;
    protected LivingEntity attackTarget;
    private int alertTicks;
    private int actionTicks;
    private int renderedAction = -1;

    public GoblinEntity(EntityType<? extends GoblinEntity> type, Level level) {
        super(type, level);
        xpReward = 5;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 22)
                .add(Attributes.MOVEMENT_SPEED, .34)
                .add(Attributes.ATTACK_DAMAGE, 4.5)
                .add(Attributes.FOLLOW_RANGE, 20);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(EXPRESSION, Expression.NEUTRAL.ordinal());
        builder.define(ACTION, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, combatGoal());
        goalSelector.addGoal(2, new MoveTowardsRestrictionGoal(this, .85));
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, .62));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    protected Goal combatGoal() { return new DaggerGoal(); }

    public void guardCamp(BlockPos home) {
        campHome = home.immutable();
        restrictTo(campHome, HOME_RADIUS);
        setPersistenceRequired();
    }

    public boolean hasCampHome() { return campHome != null; }
    public Expression expression() { return EXPRESSIONS[entityData.get(EXPRESSION)]; }
    public Action action() { return ACTIONS[entityData.get(ACTION) & 7]; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "expression", 2, state -> {
            if (!isAlive()) return PlayState.STOP;
            return state.setAndContinue(switch (expression()) {
                case NEUTRAL -> NEUTRAL;
                case ALERT -> ALERT;
                case ANGRY -> ANGRY;
            });
        }));
        controllers.add(new AnimationController<>(this, "blink", 0, state ->
                isAlive() ? state.setAndContinue(BLINK) : PlayState.STOP));
        controllers.add(new AnimationController<>(this, "body", 1, state -> {
            int synced = entityData.get(ACTION);
            if (synced != renderedAction) {
                state.getController().forceAnimationReset();
                renderedAction = synced;
            }
            if (isDeadOrDying()) return state.setAndContinue(DEATH);
            if (action() != Action.NONE) return state.setAndContinue(clip(action()));
            if (isInWater()) return state.setAndContinue(SWIM);
            if (!onGround()) return state.setAndContinue(JUMP);
            if (state.isMoving()) return state.setAndContinue(expression() == Expression.ANGRY ? RUN : WALK);
            return state.setAndContinue(IDLE);
        }));
    }

    protected RawAnimation clip(Action action) { return action == Action.ATTACK ? ATTACK : HURT; }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world) || !isAlive() || isNoAi()) return;
        updateAwareness(world);
        if (actionTicks > 0) {
            channel(world, actionTicks);
            if (action() == Action.ATTACK) {
                getNavigation().stop();
                if (attackTarget != null) {
                    getLookControl().setLookAt(attackTarget, 30, 30);
                    if (actionTicks == ATTACK_TICKS - IMPACT_TICK && validTarget(attackTarget)
                            && isWithinMeleeAttackRange(attackTarget) && getSensing().hasLineOfSight(attackTarget)) {
                        swing(InteractionHand.MAIN_HAND);
                        if (doHurtTarget(attackTarget)) playSound(SoundEvents.PLAYER_ATTACK_SWEEP, .65F, 1.5F);
                    }
                }
            }
            if (--actionTicks == 0) {
                attackTarget = null;
                changeAction(Action.NONE, 0);
            }
        }
    }

    /** Runs on every tick of an action, before its last ones are counted down. */
    protected void channel(ServerLevel level, int ticksLeft) {}

    private void updateAwareness(ServerLevel level) {
        LivingEntity current = getTarget();
        if (current != null && !validTarget(current)) {
            setTarget(null);
            current = null;
        }
        if (current != null) {
            noticed = null;
            alertTicks = 0;
            entityData.set(EXPRESSION, Expression.ANGRY.ordinal());
            return;
        }
        if (noticed != null) {
            if (!validTarget(noticed)) {
                noticed = null;
                alertTicks = 0;
            } else {
                getNavigation().stop();
                getLookControl().setLookAt(noticed, 30, 30);
                if (--alertTicks <= 0) {
                    setTarget(noticed);
                    noticed = null;
                    entityData.set(EXPRESSION, Expression.ANGRY.ordinal());
                }
                return;
            }
        }
        entityData.set(EXPRESSION, Expression.NEUTRAL.ordinal());
        if (tickCount % 5 != 0) return;
        LivingEntity nearest = null;
        double best = SIGHT_RADIUS * SIGHT_RADIUS;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(SIGHT_RADIUS),
                entity -> (entity instanceof Player || entity instanceof IronGolem) && validTarget(entity))) {
            double distance = distanceToSqr(entity);
            boolean audible = entity instanceof Player player && (distance < 12.25 && !player.isShiftKeyDown()
                    || distance < 36 && (player.isSprinting() || player.swinging));
            if (distance < best && (audible || getSensing().hasLineOfSight(entity))) {
                nearest = entity;
                best = distance;
            }
        }
        if (nearest != null) notice(nearest);
    }

    private boolean validTarget(LivingEntity target) {
        return target != null && target.isAlive() && target.level() == level() && target != this
                && !(target instanceof GoblinEntity) && !isAlliedTo(target) && canAttack(target)
                && (!(target instanceof Player player) || !player.isCreative() && !player.isSpectator())
                && distanceToSqr(target) <= 24 * 24 && (campHome == null || isWithinRestriction(target.blockPosition()));
    }

    private void notice(LivingEntity target) {
        if (getTarget() != null || noticed != null || !validTarget(target)) return;
        noticed = target;
        alertTicks = ALERT_TICKS;
        entityData.set(EXPRESSION, Expression.ALERT.ordinal());
        playSound(SoundEvents.PILLAGER_AMBIENT, .55F, getVoicePitch() * 1.15F);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean damaged = super.hurt(source, amount);
        if (damaged && isAlive() && level() instanceof ServerLevel world) {
            attackTarget = null;
            changeAction(Action.HURT, HURT_TICKS);
            if (source.getEntity() instanceof LivingEntity attacker && validTarget(attacker)) {
                notice(attacker);
                for (GoblinEntity guard : world.getEntitiesOfClass(GoblinEntity.class,
                        getBoundingBox().inflate(REINFORCEMENT_RADIUS), guard -> guard != this && guard.isAlive())) {
                    if (guard.distanceToSqr(this) <= REINFORCEMENT_RADIUS * REINFORCEMENT_RADIUS) guard.notice(attacker);
                }
            }
        }
        return damaged;
    }

    protected final void changeAction(Action action, int duration) {
        actionTicks = duration;
        // A new sequence number restarts repeated attacks or hurt clips on tracking clients.
        int sequence = (entityData.get(ACTION) >>> 3) + 1;
        entityData.set(ACTION, (sequence << 3) | action.ordinal());
    }

    private final class DaggerGoal extends MeleeAttackGoal {
        DaggerGoal() { super(GoblinEntity.this, 1.05, true); }

        @Override protected int getAttackInterval() { return 12; }

        @Override
        protected void checkAndPerformAttack(LivingEntity target) {
            if (action() == Action.NONE && isTimeToAttack() && canPerformAttack(target)) {
                attackTarget = target;
                changeAction(Action.ATTACK, ATTACK_TICKS);
                resetAttackCooldown();
                getNavigation().stop();
            }
        }
    }

    @Override
    protected void tickDeath() {
        // Preserve the vanilla removal/particle event, with time to show the last pose.
        if (++deathTime >= 25 && !level().isClientSide() && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(RemovalReason.KILLED);
        }
    }

    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.PILLAGER_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.PILLAGER_DEATH; }
    @Override public float getVoicePitch() { return super.getVoicePitch() * 1.35F; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (campHome != null) tag.putLong("CampHome", campHome.asLong());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("CampHome")) guardCamp(BlockPos.of(tag.getLong("CampHome")));
    }
}
