package com.arcanegrimoires.mob;

import com.arcanegrimoires.magic.SpellEffects;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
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

/**
 * A five-block brute that walks on its knuckles, bounds at its target and rakes everything in front of it.
 * {@link HornedYetiMoves} runs its three special attacks.
 */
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
    private static final int LAIR_RADIUS = 28;
    /** Falling this far below its spot means the moat, which it could never climb out of. */
    private static final int LAIR_DROP = 6;
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.horned_yeti.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.horned_yeti.walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("animation.horned_yeti.run");
    private static final RawAnimation ATTACK = RawAnimation.begin().thenPlay("animation.horned_yeti.attack");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("animation.horned_yeti.death");

    /** What a special attack is doing. Each step but NONE plays the clip of the same name. */
    enum Move {
        NONE, LEAP, SLAM, CHARGE_START, CHARGE(true), SKID, CRASH, GRAB, THROW, MISS;

        private final RawAnimation clip;

        Move() { this(false); }

        Move(boolean loops) {
            String name = "animation.horned_yeti." + name().toLowerCase(Locale.ROOT);
            clip = loops ? RawAnimation.begin().thenLoop(name) : RawAnimation.begin().thenPlayAndHold(name);
        }
    }

    private static final Move[] MOVES = Move.values();
    private static final EntityDataAccessor<Byte> MOVE =
            SynchedEntityData.defineId(HornedYetiEntity.class, EntityDataSerializers.BYTE);

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private LivingEntity victim;
    private int attackTick;
    /** Ticks since the current move began, counted on both sides to place whoever is in the hand. */
    private int moveTick;
    private HornedYetiMoves moves;
    /** Where it stands in its cave, or null for a yeti met anywhere else. */
    private BlockPos lair;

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
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MOVE, (byte) 0);
    }

    Move move() { return MOVES[entityData.get(MOVE)]; }
    boolean isSweeping() { return attackTick > 0; }

    void setMove(Move move) {
        entityData.set(MOVE, (byte) move.ordinal());
        moveTick = 0;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MOVE.equals(key)) moveTick = 0;
    }

    @Override
    public void tick() {
        moveTick++;
        super.tick();
        // Nobody rides it outside the throw.
        if (!level().isClientSide() && isVehicle() && move() != Move.THROW) ejectPassengers();
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        moves = new HornedYetiMoves(this);
        goalSelector.addGoal(1, moves);
        // The goal also marks the mob as aggressive, a synced flag that selects the running clip.
        goalSelector.addGoal(2, new MeleeAttackGoal(this, CHASE_SPEED, true));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, STROLL_SPEED));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    /** Makes it the permanent boss of a cave: it never despawns and always finds its way back. */
    public void guardLair(BlockPos spot) {
        lair = spot.immutable();
        restrictTo(lair, LAIR_RADIUS);
        setPersistenceRequired();
    }

    /** Whether this spot of its cave has no floor within reach. */
    boolean overDrop(Vec3 spot) {
        if (lair == null) return false;
        BlockPos.MutableBlockPos pos = BlockPos.containing(spot.x, getY() + 1, spot.z).mutable();
        for (int i = 0; i <= LAIR_DROP; i++, pos.move(0, -1, 0)) if (level().getBlockState(pos).blocksMotion()) return false;
        return true;
    }

    private void returnToLair(ServerLevel level) {
        ejectPassengers();
        getNavigation().stop();
        level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 2, getZ(), 80, 1.4, 2, 1.4, .1);
        Vec3 spot = Vec3.atBottomCenterOf(lair);
        // Whatever players built on the spot, come out above it.
        for (int i = 0; i < 12 && !level.noCollision(this, getType().getDimensions().makeBoundingBox(spot)); i++) spot = spot.add(0, 1, 0);
        teleportTo(spot.x, spot.y, spot.z);
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
        level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 2, getZ(), 80, 1.4, 2, 1.4, .1);
        playSound(SoundEvents.RAVAGER_ROAR, 1.6F, .7F);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (lair != null) tag.putLong("Lair", lair.asLong());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Lair")) guardLair(BlockPos.of(tag.getLong("Lair")));
    }

    /** Nothing would bring a cave's boss back after a while in Peaceful. */
    @Override protected boolean shouldDespawnInPeaceful() { return lair == null; }

    @Override
    protected AABB getAttackBoundingBox() {
        return getBoundingBox().inflate(REACH, 0, REACH);
    }

    /** Starts the swing. The damage waits for the impact tick. */
    @Override
    public boolean doHurtTarget(Entity target) {
        if (attackTick > 0 || move() != Move.NONE || !(target instanceof LivingEntity living) || !SpellEffects.canAttack(this)) return false;
        victim = living;
        attackTick = 1;
        triggerAnim("combat", "attack");
        return true;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (lair != null && getY() < lair.getY() - LAIR_DROP) returnToLair((ServerLevel) level());
        if (attackTick == 0) return;
        // Plant the feet during the swing.
        getNavigation().stop();
        getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0);
        if (victim != null && attackTick < IMPACT_TICK) getLookControl().setLookAt(victim, 30, 30);
        if (attackTick == IMPACT_TICK) sweep();
        if (++attackTick > ATTACK_TICKS) {
            // The swing cancelled the path, and the melee goal is slow to look for a new one.
            if (victim != null && victim.isAlive()) getNavigation().moveTo(victim, CHASE_SPEED);
            attackTick = 0;
            victim = null;
        }
    }

    /** Hits the target and any player caught in the front half of the swing. */
    private void sweep() {
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, .5F);
        if (!SpellEffects.canAttack(this)) return;
        Vec3 front = Vec3.directionFromRotation(0, yBodyRot);
        for (LivingEntity hit : victims(getAttackBoundingBox(), victim)) {
            Vec3 offset = hit.position().subtract(position()).multiply(1, 0, 1);
            if (offset.dot(front) >= 0 && hasLineOfSight(hit)) super.doHurtTarget(hit);
        }
    }

    /** The target and any player inside the area. Other creatures are left alone. */
    List<LivingEntity> victims(AABB area, LivingEntity target) {
        return level().getEntitiesOfClass(LivingEntity.class, area,
                living -> living != this && (living == target || living instanceof Player) && canAttack(living));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide()) moves.hurtWhileActing(amount);
        return hurt;
    }

    /** Keeps the catch in the right palm, held by the waist. */
    @Override
    protected void positionRider(Entity passenger, MoveFunction place) {
        if (!hasPassenger(passenger)) return;
        Vec3 palm = position().add(HornedYetiGrip.offset(moveTick - 2, yBodyRot));
        place.accept(passenger, palm.x, palm.y - passenger.getBbHeight() * .6, palm.z);
    }

    /** A throw starts from the hand, unless that spot is inside a wall. */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return level().noCollision(passenger, passenger.getBoundingBox()) ? passenger.position()
                : super.getDismountLocationForPassenger(passenger);
    }

    /** The catch never steers it. */
    @Override public LivingEntity getControllingPassenger() { return null; }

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
            // Idle for the length of a special attack, or it shows through for a frame between that attack's clips.
            if (isDeadOrDying() || move() != Move.NONE) {
                state.getController().forceAnimationReset();
                return PlayState.STOP;
            }
            if (!state.isMoving()) return state.setAndContinue(IDLE);
            return state.setAndContinue(isAggressive() ? RUN : WALK);
        }));
        controllers.add(new AnimationController<>(this, "combat", 3, state -> PlayState.STOP)
                .triggerableAnim("attack", ATTACK));
        controllers.add(new AnimationController<>(this, "special", 2, state -> {
            Move move = move();
            if (move != Move.NONE && !isDeadOrDying()) return state.setAndContinue(move.clip);
            // Without the reset, using the same attack twice in a row would not replay its clip.
            state.getController().forceAnimationReset();
            return PlayState.STOP;
        }));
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
