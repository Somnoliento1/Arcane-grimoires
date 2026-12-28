package com.arcanegrimoires.experimental;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.SpellEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.arcanegrimoires.experimental.WyvernRiding.Attack;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PlayerRideableJumping;
import net.minecraft.world.entity.Saddleable;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;

/** Server-timed flight and attack poses for the experimental Tempest Wyvern. */
public final class WyvernEntity extends Monster implements GeoEntity, PlayerRideableJumping, Saddleable {
    private enum Phase {
        GROUND(0, null, false),
        ROAR(52, "roar", false),
        TAKEOFF(42, "takeoff", false),
        FLIGHT(70, "flight", true),
        GLIDE(35, "glide", true),
        DIVE(36, "dive_strike", false),
        LAND(33, "land", false),
        BITE(17, "bite", false),
        BREATH(76, "storm_breath", false),
        TAIL(27, "tail_sweep", false),
        RIDER_DIVE(0, "rider_dive", true),
        NEST_ALERT(40, "roar", false),
        AIR_BREATH(76, "flight", true);

        final int duration;
        final RawAnimation animation;

        Phase(int duration, String name, boolean loop) {
            this.duration = duration;
            animation = name == null ? null : loop ? loop(name) : once(name);
        }

        boolean airborne() {
            return this == TAKEOFF || this == FLIGHT || this == GLIDE || this == DIVE || this == LAND || this == RIDER_DIVE || this == AIR_BREATH;
        }
    }

    public static final float MODEL_SCALE = 1.30F;
    private static final EntityDataAccessor<Integer> STAGE = SynchedEntityData.defineId(WyvernEntity.class, EntityDataSerializers.INT);
    private final WyvernBrood brood = new WyvernBrood();
    private int beggingTicks;
    private int rageTicks;
    private static final net.minecraft.resources.ResourceLocation RAGE_MODIFIER = ArcaneGrimoires.id("wyvern_rage");
    private static final Phase[] PHASES = Phase.values();
    private static final net.minecraft.resources.ResourceLocation BUILD_MODIFIER = ArcaneGrimoires.id("wyvern_build");
    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(WyvernEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BREATH_FRAME = SynchedEntityData.defineId(WyvernEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> BREATH_END = SynchedEntityData.defineId(WyvernEntity.class, EntityDataSerializers.VECTOR3);
    private Vec3 previousJetEnd, jetEnd;
    private static final EntityDataAccessor<Long> MOUNTED_ATTACK = SynchedEntityData.defineId(WyvernEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(WyvernEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(WyvernEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> SADDLED = SynchedEntityData.defineId(WyvernEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> ENRAGED = SynchedEntityData.defineId(WyvernEntity.class, EntityDataSerializers.BOOLEAN);
    private static final RawAnimation IDLE = loop("idle");
    private static final RawAnimation WATCH = once("idle_watch");
    private static final RawAnimation SCENT = once("idle_scent");
    private static final RawAnimation STRETCH = once("idle_stretch");
    private static final RawAnimation HOVER = loop("hover");
    private static final RawAnimation BRAKE = loop("brake");
    private static final RawAnimation WALK = loop("walk");
    private static final RawAnimation RUN = loop("run");
    private static final RawAnimation DEATH = once("death");
    private static final int DEATH_TICKS = 50;
    private static final double BREATH_RANGE = 16;
    private static final double BITE_RANGE = 5.6;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int phaseAge, sequence;
    private int idleFlightWait = 100, patrolRemaining, rideLift;
    public static final int RIDE_FORWARD = 1, RIDE_BACK = 2, RIDE_LEFT = 4, RIDE_RIGHT = 8, RIDE_BOOST = 16, RIDE_JUMP = 32;
    private int riderKeys;
    private long lastRiderInput = Long.MIN_VALUE;
    private UUID inputRider;
    private boolean localRiderActive, ridingFlight;
    private int riderGroundTicks;
    private Vec3 previousRiddenPosition;
    private WyvernFlightMotion.Style localFlightStyle = WyvernFlightMotion.Style.FLAP;
    private UUID rageTarget;
    private boolean patrolling, wasMounted, naturalFlock;
    private Vec3 patrolCenter = Vec3.ZERO;
    private BlockPos nest;
    private Vec3 previousVisualPosition;
    private float previousVisualYaw, visualBank, visualBankOld, visualPitch, visualPitchOld;
    private float visualAir, visualAirOld, visualClimb, visualClimbOld, visualRush, visualRushOld;
    private Vec3 visualWind = Vec3.ZERO;
    private float visualGlide, visualGlideOld, visualDive, visualDiveOld, visualMoveSpeed;
    private boolean visualWalking, visualRunning, visualHover;
    private int restingTicks, hoverTicks;
    private float hoverWeight, previousHoverWeight;
    private int attackCooldown, breathCooldown, flightCooldown, roarCooldown, tailCooldown;
    private boolean alerted, diveHit, landingSound;
    private Vec3 divePoint = Vec3.ZERO;
    private double orbitAngle, diveEnergy;

    public WyvernEntity(EntityType<? extends WyvernEntity> type, Level level) {
        super(type, level);
        xpReward = 18;
    }

    public WyvernVariant variant() { return WyvernVariant.byIndex(entityData.get(VARIANT)); }

    private void setVariant(WyvernVariant variant) {
        entityData.set(VARIANT, variant.ordinal());
        int stage = WyvernBrood.stage(brood.age);
        entityData.set(STAGE, stage);
        double multiplier = variant.scale * brood.build * WyvernBrood.size(stage);
        var hp = getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) {
            hp.removeModifier(BUILD_MODIFIER);
            if (stage != WyvernBrood.GROWN) hp.addTransientModifier(new AttributeModifier(BUILD_MODIFIER,
                    stage == WyvernBrood.CHILD ? -90 : -60, AttributeModifier.Operation.ADD_VALUE));
        }
        // Vanilla SCALE synchronizes both the hitbox and GeckoLib model. Keep external scale modifiers.
        var scale = getAttribute(Attributes.SCALE);
        if (scale != null) {
            scale.removeModifier(BUILD_MODIFIER);
            if (multiplier != 1F) scale.addTransientModifier(new AttributeModifier(BUILD_MODIFIER,
                    multiplier - 1D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            refreshDimensions();
        }
    }

    @Override protected Component getTypeName() {
        return Component.translatable("entity.arcane_grimoires.wyvern." + variant().id);
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                                   MobSpawnType reason, SpawnGroupData group) {
        brood.randomizeSize(random);
        if (reason == MobSpawnType.SPAWN_EGG) setVariant(WyvernVariant.byIndex(random.nextInt(4)));
        return super.finalizeSpawn(level, difficulty, reason, group);
    }

    void setNest(WyvernVariant variant, BlockPos center) {
        setVariant(variant);
        nest = center.immutable();
        restrictTo(nest, 24);
        setPersistenceRequired();
        idleFlightWait = 180 + random.nextInt(300);
    }

    void joinFlock(WyvernVariant variant, Vec3 origin, double bearing) {
        setVariant(variant);
        naturalFlock = patrolling = true;
        patrolCenter = origin;
        patrolRemaining = 300 + random.nextInt(120);
        begin(Phase.FLIGHT);
        orbitAngle = bearing;
    }

    @Override public boolean requiresCustomPersistence() {
        return !naturalFlock || isTamed() || super.requiresCustomPersistence();
    }

    private static RawAnimation loop(String name) {
        return RawAnimation.begin().thenLoop("animation.wyvern." + name);
    }

    private static RawAnimation once(String name) {
        return RawAnimation.begin().thenPlayAndHold("animation.wyvern." + name);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 110)
                .add(Attributes.ARMOR, 6)
                .add(Attributes.ARMOR_TOUGHNESS, 2)
                .add(Attributes.ATTACK_DAMAGE, 11)
                .add(Attributes.MOVEMENT_SPEED, .27)
                .add(Attributes.FLYING_SPEED, .52)
                .add(Attributes.FOLLOW_RANGE, 28)
                .add(Attributes.KNOCKBACK_RESISTANCE, .45)
                .add(Attributes.STEP_HEIGHT, 1);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STAGE, WyvernBrood.GROWN);
        builder.define(VARIANT, WyvernVariant.ASH.ordinal());
        builder.define(ACTION, 0);
        builder.define(MOUNTED_ATTACK, 0L);
        builder.define(BREATH_FRAME, 0);
        builder.define(BREATH_END, new Vector3f());
        builder.define(OWNER, Optional.empty());
        builder.define(SADDLED, false);
        builder.define(ENRAGED, false);
    }

    private Phase phase() { return PHASES[entityData.get(ACTION) & 15]; }

    public boolean isHatchling() { return entityData.get(STAGE) == WyvernBrood.CHILD; }
    public boolean isYoung() { return entityData.get(STAGE) != WyvernBrood.GROWN; }
    public boolean isTamed() { return entityData.get(OWNER).isPresent(); }
    public boolean isEnraged() { return entityData.get(ENRAGED); }
    public boolean isAirbornePose() { return phase().airborne(); }
    public float visualBank(float partial) { return Mth.lerp(partial, visualBankOld, visualBank); }
    public float visualPitch(float partial) { return Mth.lerp(partial, visualPitchOld, visualPitch); }
    public float visualAir(float partial) { return Mth.lerp(partial, visualAirOld, visualAir); }
    public float visualClimb(float partial) { return Mth.lerp(partial, visualClimbOld, visualClimb); }
    public float visualRush(float partial) { return Mth.lerp(partial, visualRushOld, visualRush); }
    public float visualHover(float partial) { return Mth.lerp(partial, previousHoverWeight, hoverWeight); }
    public Vec3 visualWind() { return visualWind; }
    public float visualGlide(float partial) { return Mth.lerp(partial, visualGlideOld, visualGlide); }
    public float visualDive(float partial) { return Mth.lerp(partial, visualDiveOld, visualDive); }
    public boolean isOwnedBy(Player player) { return entityData.get(OWNER).filter(player.getUUID()::equals).isPresent(); }
    @Override public boolean isSaddled() { return entityData.get(SADDLED); }
    @Override public boolean isSaddleable() { return isAlive() && isTamed() && !isYoung() && !isSaddled(); }

    @Override public void equipSaddle(ItemStack stack, SoundSource source) {
        if (!level().isClientSide() && isSaddleable()) {
            entityData.set(SADDLED, true);
            playSound(SoundEvents.HORSE_SADDLE, 1F, .9F);
        }
    }

    BlockPos nestHome() { return nest; }

    boolean isDefendingAgainst(Player player) {
        return isAlive() && !isTamed() && player.getUUID().equals(rageTarget);
    }

    void defendNest(ServerPlayer intruder, boolean eggDisturbed) {
        if (nest == null || isTamed() || !isAlive() || isNoAi()) return;
        if (intruder == null) {
            if (rageTarget == null) return;
            rageTarget = null;
            rageTicks = 0;
            if (isEnraged()) setRage(false);
            setTarget(null);
            setAggressive(false);
            alerted = false;
            getNavigation().stop();
            restrictTo(nest, 24);
            begin(onGround() ? Phase.GROUND : Phase.LAND);
            return;
        }
        boolean changed = !isDefendingAgainst(intruder);
        if (!changed && !eggDisturbed && getTarget() == intruder) return;
        rageTarget = intruder.getUUID();
        clearRestriction();
        setTarget(intruder);
        patrolling = false;
        alerted = true;
        if (eggDisturbed) {
            rageTicks = 600;
            setRage(true);
        }
        if (changed || (eggDisturbed && phase() != Phase.NEST_ALERT)) begin(Phase.NEST_ALERT);
    }

    void hatch(WyvernVariant element, UUID owner) {
        entityData.set(OWNER, Optional.of(owner));
        brood.age = 0;
        setVariant(element);
        setHealth(getMaxHealth());
        setPersistenceRequired();
    }

    private static void message(Player player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("message.arcane_grimoires.wyvern." + key, args), true);
    }

    private void showCare(Player player) {
        if (brood.food == 0 && !isHatchling()) {
            message(player, "teen_hungry");
        } else if (brood.food == 0) {
            message(player, "hungry", (Math.max(0, WyvernBrood.GRACE - brood.hungry) + 19) / 20);
        } else {
            int next = isHatchling() ? WyvernBrood.JUVENILE : WyvernBrood.ADULT;
            message(player, isHatchling() ? "baby" : "teen", (brood.food + 19) / 20, (next - brood.age + 19) / 20);
        }
    }

    private void stopBegging() {
        beggingTicks = 0;
        if (phase() == Phase.BITE) begin(Phase.GROUND);
    }

    // Use the bite clip without the combat hit, knockback or retaliation effects.
    private void begForMeat(ServerLevel world, Player owner) {
        if (owner.isSpectator() || !SpellEffects.canAttack(this) || distanceToSqr(owner) > 3 * 3
                || !getSensing().hasLineOfSight(owner)) {
            stopBegging();
            return;
        }
        if (beggingTicks < 60) {
            turnTo(owner.position(), 28);
            if (beggingTicks % 20 == 0) begin(Phase.BITE);
            if (beggingTicks % 20 == 7) {
                playSound(WyvernContent.BITE, .55F, 1.45F);
                world.sendParticles(ParticleTypes.CRIT, owner.getX(), owner.getY() + .7, owner.getZ(),
                        4, .18, .14, .18, .02);
                showCare(owner);
            }
            if (beggingTicks % 20 == Phase.BITE.duration) begin(Phase.GROUND);
        }
        beggingTicks = (beggingTicks + 1) % 600;
    }

    private void tendYoung(ServerLevel world) {
        Player owner = entityData.get(OWNER).map(world::getPlayerByUUID).orElse(null);
        // No starvation when the owner is offline or in another dimension.
        if (owner == null || !owner.isAlive()) {
            stopBegging();
            return;
        }
        boolean begging = !isHatchling() && brood.food == 0;
        if (begging) begForMeat(world, owner);
        if (tickCount % 20 == 0 && !isLeashed() && !owner.isSpectator() && distanceToSqr(owner) > (begging ? 9 : 16) && distanceToSqr(owner) < 32 * 32)
            getNavigation().moveTo(owner, 1.05);
        int stage = WyvernBrood.stage(brood.age);
        int next = WyvernBrood.stage(brood.age + 1);
        if (stage != next && brood.food > 0) {
            double ratio = WyvernBrood.size(next) / WyvernBrood.size(stage);
            if (!world.noCollision(this, getBoundingBox().inflate(getBbWidth() * (ratio - 1) / 2, 0,
                    getBbWidth() * (ratio - 1) / 2).expandTowards(0, getBbHeight() * (ratio - 1), 0))) {
                if (tickCount % 200 == 0) message(owner, "more_space");
                return;
            }
        }
        if (brood.tick()) hurt(damageSources().starve(), 2F);
        if (stage != WyvernBrood.stage(brood.age)) {
            float fraction = getHealth() / getMaxHealth();
            setVariant(variant());
            setHealth(getMaxHealth() * fraction);
            world.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + getBbHeight() * .6, getZ(),
                    24, .6, .4, .6, .03);
            playSound(WyvernContent.GROWL, .6F, isYoung() ? 1.3F : 1F);
            message(owner, isYoung() ? "grew" : "adult");
        } else if (brood.food == 0 && (brood.hungry == 1 || brood.hungry % 600 == 0)) {
            showCare(owner);
            playSound(WyvernContent.GROWL, .5F, 1.65F);
        }
    }

    private void setRage(boolean value) {
        entityData.set(ENRAGED, value);
        for (var attribute : java.util.List.of(Attributes.MOVEMENT_SPEED, Attributes.ATTACK_DAMAGE, Attributes.FOLLOW_RANGE)) {
            var instance = getAttribute(attribute);
            if (instance == null) continue;
            instance.removeModifier(RAGE_MODIFIER);
            if (value) instance.addTransientModifier(new AttributeModifier(RAGE_MODIFIER,
                    attribute == Attributes.FOLLOW_RANGE ? .65 : .35, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private float bonusDamage(float normal) { return isEnraged() ? normal * 1.30F : normal; }

    @Override protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!isAlive() || !SpellEffects.canAttack(this) || !SpellEffects.canAttack(player)) return InteractionResult.PASS;
        if (!isTamed()) {
            if (!held.is(Items.SADDLE)) return super.mobInteract(player, hand);
            if (!level().isClientSide()) message(player, "wild");
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        if (!isOwnedBy(player)) {
            if (held.is(Items.SADDLE) || held.isEmpty()) {
                if (!level().isClientSide()) player.displayClientMessage(Component.translatable("message.arcane_grimoires.wyvern.not_owner"), true);
                return InteractionResult.sidedSuccess(level().isClientSide());
            }
            return super.mobInteract(player, hand);
        }
        if (isYoung()) {
            if (!level().isClientSide()) {
                if (WyvernBrood.meat(held) && brood.feed()) {
                    stopBegging();
                    held.consume(1, player);
                    heal(6F);
                    playSound(SoundEvents.GENERIC_EAT, 1F, 1.3F);
                    ((ServerLevel) level()).sendParticles(ParticleTypes.HEART, getX(), getY() + getBbHeight(), getZ(),
                            4, .25, .15, .25, .01);
                }
                showCare(player);
            }
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        if (held.is(Items.SADDLE) && !isSaddled()) {
            if (!level().isClientSide()) {
                equipSaddle(held, SoundSource.NEUTRAL);
                held.consume(1, player);
                player.displayClientMessage(Component.translatable("message.arcane_grimoires.wyvern.saddled"), true);
            }
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        if (player.isShiftKeyDown() && held.isEmpty() && isSaddled() && !isVehicle()) {
            if (!level().isClientSide()) {
                entityData.set(SADDLED, false);
                ItemStack saddle = new ItemStack(Items.SADDLE);
                if (!player.addItem(saddle)) spawnAtLocation(saddle);
                playSound(SoundEvents.HORSE_SADDLE, .8F, 1.08F);
                player.displayClientMessage(Component.translatable("message.arcane_grimoires.wyvern.unsaddled"), true);
            }
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        if (WyvernBrood.meat(held)) {
            if (getHealth() >= getMaxHealth()) return InteractionResult.PASS;
            if (!level().isClientSide()) {
                heal(8F);
                held.consume(1, player);
                playSound(SoundEvents.GENERIC_EAT, 1F, .75F);
                if (level() instanceof ServerLevel world) world.sendParticles(ParticleTypes.HEART,
                        getX(), getY() + getBbHeight(), getZ(), 5, .5, .25, .5, .01);
            }
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        if (held.isEmpty() && !player.isShiftKeyDown() && !isVehicle()) {
            if (!level().isClientSide()) {
                getNavigation().stop();
                setTarget(null);
                patrolling = false;
                if (!phase().airborne()) begin(Phase.GROUND);
                if (player.startRiding(this)) player.displayClientMessage(Component.translatable(
                        isSaddled() ? "message.arcane_grimoires.wyvern.controls" : "message.arcane_grimoires.wyvern.controls_rough",
                        Component.keybind("key.arcane_grimoires.wyvern_bite"), Component.keybind("key.arcane_grimoires.wyvern_breath"),
                        Component.translatable("message.arcane_grimoires.wyvern.breath." + variant().id)), true);
            }
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        return super.mobInteract(player, hand);
    }

    @Override protected boolean canAddPassenger(Entity passenger) {
        return !isYoung() && getPassengers().isEmpty() && passenger instanceof Player player && isOwnedBy(player);
    }

    @Override public LivingEntity getControllingPassenger() {
        // The server admits only the owner. The client may receive the passenger before the owner data.
        return getFirstPassenger() instanceof Player player && (level().isClientSide() || isOwnedBy(player)) ? player : null;
    }

    @Override protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
        // The saddle sits just above the chest plates, behind the neck pivot.
        return new Vec3(0, WyvernRiding.SEAT_HEIGHT, -WyvernRiding.SEAT_BACK).scale(MODEL_SCALE * getScale() / 16)
                .yRot(-getYRot() * Mth.DEG_TO_RAD);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        LivingEntity rider = getControllingPassenger();
        if (rider != null && (source.getEntity() == rider || source.getDirectEntity() == rider)) return false;
        return super.hurt(source, amount);
    }

    @Override public AABB getBoundingBoxForCulling() {
        var bounds = getBoundingBox().inflate(8.5 * getScale());
        return breathFrame() >= Attack.BREATH.hit ? bounds.expandTowards(breathEnd(1)) : bounds;
    }

    public int breathFrame() { return entityData.get(BREATH_FRAME); }

    // Remote observers interpolate server endpoints. The local rider aims every render frame.
    public Vec3 riderBreathEnd(Player rider, float partial) {
        Vec3 aim = WyvernRiding.aim(rider.getViewYRot(partial), rider.getViewXRot(partial));
        Vec3 base = getPosition(partial);
        Vec3 start = base.add(0, 1.83 * MODEL_SCALE * getScale(), 0).add(aim.scale(2.6 * MODEL_SCALE * getScale()));
        Vec3 heading = breathHeading(rider.getEyePosition(partial), aim, start);
        return level().clip(new ClipContext(start, start.add(heading.scale(BREATH_RANGE)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getLocation().subtract(base);
    }

    private static Vec3 breathHeading(Vec3 eyes, Vec3 aim, Vec3 start) {
        return eyes.add(aim.scale(BREATH_RANGE + 3)).subtract(start).normalize();
    }

    public Vec3 breathEnd(float partial) {
        Vec3 target = new Vec3(entityData.get(BREATH_END));
        if (previousJetEnd == null || jetEnd == null || !target.equals(jetEnd)
                || target.lengthSqr() < previousJetEnd.lengthSqr() - 4 || target.distanceToSqr(previousJetEnd) > 16) {
            return target;
        }
        return previousJetEnd.lerp(target, partial);
    }

    @Override public boolean canJump() { return isAlive() && getControllingPassenger() instanceof Player && SpellEffects.canAttack(this); }
    @Override public void onPlayerJump(int strength) {
        // The vanilla jump packet is also sent when releasing Space. Do not inject a
        // second climb if the rider is already airborne and aiming into a descent.
        if (canJump() && !isInWater() && supportedForRiding() && !ridingFlight) {
            if (isControlledByLocalInstance()) startLocalFlight();
            else if (!level().isClientSide() && (phase() == Phase.GROUND || phase() == Phase.LAND)) begin(Phase.TAKEOFF);
        }
    }
    @Override public void handleStartJump(int strength) {
        onPlayerJump(strength);
    }
    @Override public void handleStopJump() {}
    @Override public int getJumpCooldown() { return 0; }

    public void setRideControls(Player player, int keys) {
        if (getControllingPassenger() != player || !player.isAlive()) return;
        riderKeys = keys & 63;
        inputRider = player.getUUID();
        lastRiderInput = level().getGameTime();
    }

    private int rideControls(Player player) {
        long now = level().getGameTime();
        // A stale input packet must never keep a mount accelerating after disconnection.
        return player.getUUID().equals(inputRider) && now >= lastRiderInput && now - lastRiderInput <= 10 ? riderKeys : 0;
    }

    private static boolean pressed(int keys, int key) { return (keys & key) != 0; }

    private boolean supportedForRiding() {
        // The ground flag fluctuates during client vehicle packets and horizontal travel.
        // A short block-collision probe detects the actual floor beneath the hitbox.
        return !level().noBlockCollision(this, getBoundingBox().move(0, -.075, 0));
    }

    private boolean wantsTakeoff(Player rider, int keys) {
        return !isInWater() && (pressed(keys, RIDE_JUMP)
                || pressed(keys, RIDE_FORWARD) && !pressed(keys, RIDE_BACK) && rider.getXRot() < -18F);
    }

    private void startLocalFlight() {
        localRiderActive = true;
        ridingFlight = true;
        diveEnergy = 0;
        rideLift = 10;
        riderGroundTicks = 0;
        localFlightStyle = WyvernFlightMotion.Style.FLAP;
        setNoGravity(true);
    }

    @Override protected Vec3 getRiddenInput(Player player, Vec3 ignored) {
        int keys = rideControls(player);
        return new Vec3((pressed(keys, RIDE_LEFT) ? 1 : 0) - (pressed(keys, RIDE_RIGHT) ? 1 : 0),
                0, (pressed(keys, RIDE_FORWARD) ? 1 : 0) - (pressed(keys, RIDE_BACK) ? 1 : 0));
    }
    @Override protected float getRiddenSpeed(Player player) {
        return (isSaddled() ? .26F : .20F) * (pressed(rideControls(player), RIDE_BOOST) ? 1.35F : 1F);
    }

    @Override protected void tickRidden(Player player, Vec3 input) {
        super.tickRidden(player, input);
        // A remote rider is simulated by vanilla vehicle packets. Re-solving his yaw
        // on the server or another client would fight interpolation and cause snapping.
        if (!isControlledByLocalInstance()) return;
        getNavigation().stop();
        boolean saddle = isSaddled();
        float steering = Mth.wrapDegrees(player.getYRot() - getYRot());
        float yaw = getYRot() + Mth.clamp(steering * (saddle ? .68F : .40F),
                saddle ? -42F : -23F, saddle ? 42F : 23F);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        int keys = rideControls(player);
        boolean supported = supportedForRiding();
        boolean takeoff = wantsTakeoff(player, keys) && SpellEffects.canAttack(this) && SpellEffects.canAttack(player);
        if (!localRiderActive) {
            localRiderActive = true;
            ridingFlight = !supported && !isInWater();
            riderGroundTicks = 0;
            localFlightStyle = WyvernFlightMotion.Style.FLAP;
        }
        // The flight latch is local to the controlling rider. The synchronized animation
        // phase may arrive a few ticks later without interrupting input or momentum.
        if (!ridingFlight && takeoff && supported) startLocalFlight();
        else if (!ridingFlight && !supported && !isInWater()) {
            ridingFlight = true;
            riderGroundTicks = 0;
        }
        if (ridingFlight && rideLift == 0 && !takeoff && supported && getDeltaMovement().y <= .05) {
            if (++riderGroundTicks >= 2) {
                ridingFlight = false;
                riderGroundTicks = 0;
            }
        } else riderGroundTicks = 0;
        if (isInWater() && rideLift == 0) ridingFlight = false;
        setSprinting(pressed(keys, RIDE_BOOST) && input.horizontalDistanceSqr() > .01);
        if (!ridingFlight) diveEnergy = 0;
        setNoGravity(ridingFlight);
    }

    @Override public void travel(Vec3 input) {
        if (!(getControllingPassenger() instanceof Player player) || !ridingFlight) {
            super.travel(input);
            return;
        }
        if (!isControlledByLocalInstance()) return;
        if (!SpellEffects.canAttack(this) || !SpellEffects.canAttack(player)) {
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        int keys = rideControls(player);
        boolean boost = pressed(keys, RIDE_BOOST), jumping = pressed(keys, RIDE_JUMP);
        Vec3 velocity = WyvernFlightMotion.steer(getDeltaMovement(), player.getYRot(), player.getXRot(),
                input, isSaddled(), boost, jumping, rideLift / 10.0, diveEnergy);
        if (rideLift > 0) rideLift--;
        if (!level().hasChunkAt(BlockPos.containing(position().add(velocity)))) velocity = Vec3.ZERO;
        setDeltaMovement(velocity);
        move(MoverType.SELF, velocity);
        // Entity.move clips the affected components individually. Keep the other components
        // so a wing brushing a wall doesn't stop all forward and sideways motion.
        boolean climbing = rideLift > 2 || jumping;
        diveEnergy = WyvernFlightMotion.diveEnergy(diveEnergy, getDeltaMovement().y, player.getXRot(),
                input.z, climbing, verticalCollision || horizontalCollision);
        var style = WyvernFlightMotion.style(localFlightStyle, player.getXRot(), input.z, boost,
                climbing, getDeltaMovement().y);
        localFlightStyle = WyvernFlightMotion.glideOut(style, player.getXRot(), input.z, climbing,
                getDeltaMovement().horizontalDistance(), isSaddled(), boost);
        resetFallDistance();
        calculateEntityAnimation(false);
    }

    private void riddenServerTick(ServerLevel world, Player rider) {
        Vec3 currentPosition = position();
        Vec3 movement = !wasMounted || previousRiddenPosition == null ? Vec3.ZERO : currentPosition.subtract(previousRiddenPosition);
        previousRiddenPosition = currentPosition;
        wasMounted = true;
        patrolling = false;
        setTarget(null);
        setAggressive(false);
        getNavigation().stop();
        // Vehicle packets are authoritative for the actual motion. The server's delta
        // movement is cleared by LivingEntity.travelRidden for a remote player.
        boolean supported = supportedForRiding();
        int keys = rideControls(rider);
        boolean takeoff = wantsTakeoff(rider, keys) && SpellEffects.canAttack(rider);
        boolean boost = pressed(keys, RIDE_BOOST);
        boolean rising = pressed(keys, RIDE_JUMP);
        double forward = (pressed(keys, RIDE_FORWARD) ? 1 : 0) - (pressed(keys, RIDE_BACK) ? 1 : 0);
        double vertical = movement.lengthSqr() <= 16 ? movement.y : 0;
        boolean moving = forward != 0 || pressed(keys, RIDE_LEFT) || pressed(keys, RIDE_RIGHT);
        setSprinting(boost && moving);
        if (supported && !takeoff && vertical <= .05) riderGroundTicks = Math.min(3, riderGroundTicks + 1);
        else riderGroundTicks = 0;
        Phase current = phase();
        if (current == Phase.GROUND) {
            if (takeoff) begin(Phase.TAKEOFF);
            else if (!supported && !isInWater()) begin(Phase.FLIGHT);
            return;
        }
        if (!current.airborne()) {
            begin(supported ? Phase.GROUND : Phase.FLIGHT);
            return;
        }
        phaseAge++;
        if (current == Phase.TAKEOFF) {
            if (phaseAge == 11 || phaseAge == 24 || phaseAge == 37) flap();
            // When safely in the air, hand over to the continuous flight loop early.
            if (phaseAge >= 17 && !supported) begin(Phase.FLIGHT);
            else if (phaseAge >= 17 && riderGroundTicks >= 3 || phaseAge >= current.duration) begin(supported ? Phase.LAND : Phase.FLIGHT);
        } else if (cruisePhase(current)) {
            if (riderGroundTicks >= 3 || isInWater()) begin(Phase.LAND);
            else {
                var style = WyvernFlightMotion.style(styleForPhase(current), rider.getXRot(),
                        forward, boost, rising, vertical);
                Phase next = phaseForStyle(WyvernFlightMotion.glideOut(style, rider.getXRot(), forward,
                        rising, movement.horizontalDistance(), isSaddled(), boost));
                if (current != next && phaseAge >= 5) begin(next);
                else if (current == Phase.FLIGHT && phaseAge % 24 == 15) flap();
            }
        } else if (current == Phase.LAND) {
            if (takeoff) begin(supported ? Phase.TAKEOFF : Phase.FLIGHT);
            else if (supported || isInWater()) {
                if (!landingSound) {
                    landingSound = true;
                    playSound(WyvernContent.LAND, 1.2F, .90F);
                    ring(world, 2.2, ParticleTypes.CLOUD);
                }
                if (phaseAge >= current.duration || phaseAge >= 10 && moving) begin(Phase.GROUND);
            } else if (phaseAge >= current.duration) begin(Phase.FLIGHT);
        } else if (current == Phase.DIVE) begin(Phase.FLIGHT);
    }

    private static boolean cruisePhase(Phase phase) {
        return phase == Phase.FLIGHT || phase == Phase.GLIDE || phase == Phase.RIDER_DIVE;
    }

    private static WyvernFlightMotion.Style styleForPhase(Phase phase) {
        return phase == Phase.RIDER_DIVE ? WyvernFlightMotion.Style.DIVE
                : phase == Phase.GLIDE ? WyvernFlightMotion.Style.GLIDE : WyvernFlightMotion.Style.FLAP;
    }

    private static Phase phaseForStyle(WyvernFlightMotion.Style style) {
        return switch (style) {
            case FLAP -> Phase.FLIGHT;
            case GLIDE -> Phase.GLIDE;
            case DIVE -> Phase.RIDER_DIVE;
        };
    }

    private void idleFlight(ServerLevel world) {
        if (idleFlightWait > 0) { idleFlightWait--; return; }
        if (!onGround() || isInWater() || !clearAscent(world)) {
            idleFlightWait = 60 + random.nextInt(50);
            return;
        }
        patrolling = true;
        patrolCenter = nest == null ? position() : Vec3.atBottomCenterOf(nest).add(0, 9, 0);
        patrolRemaining = 180 + random.nextInt(180);
        begin(Phase.TAKEOFF);
    }

    private void begin(Phase next) {
        if (phase() == Phase.BREATH || airBreath()) setXRot(0);
        phaseAge = 0;
        entityData.set(ACTION, (++sequence << 4) | next.ordinal());
        getNavigation().stop();
        setNoGravity(next.airborne() || (next == Phase.NEST_ALERT && !onGround()));
        if (next == Phase.NEST_ALERT) setDeltaMovement(Vec3.ZERO);
        if (next == Phase.ROAR || next == Phase.NEST_ALERT) {
            playSound(WyvernContent.ROAR, 2.1F, .93F + random.nextFloat() * .12F);
        } else if (next == Phase.TAKEOFF) {
            orbitAngle = random.nextDouble() * Math.TAU;
            flightCooldown = 240;
        } else if (next == Phase.DIVE) {
            diveHit = false;
            LivingEntity target = getTarget();
            divePoint = target == null ? position() : target.position();
        } else if (next == Phase.LAND) {
            landingSound = false;
        }
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new HuntGoal());
        goalSelector.addGoal(2, new MoveTowardsRestrictionGoal(this, 1.0));
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, .72));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 10));
        goalSelector.addGoal(5, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, WyvernEntity.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true, entity -> nest == null && !isTamed()));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, IronGolem.class, true, entity -> !isTamed()));
    }

    private final class HuntGoal extends Goal {
        HuntGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean canUse() { return isVehicle() || getTarget() != null || phase() != Phase.GROUND; }
        @Override public boolean canContinueToUse() { return canUse(); }
        @Override public void stop() { getNavigation().stop(); }
    }

    @Override public boolean isAlliedTo(Entity entity) {
        return entity instanceof WyvernEntity || entity instanceof Player player && isOwnedBy(player) || super.isAlliedTo(entity);
    }

    private boolean enemy(LivingEntity entity) {
        if (isTamed() || entity == null || entity == this || !entity.isAlive() || entity.level() != level()
                || entity.isSpectator() || isAlliedTo(entity) || entity.isAlliedTo(this)) return false;
        if (entity instanceof Player player) return !player.isCreative();
        return entity == getTarget() || entity instanceof IronGolem || entity instanceof Mob mob && mob.getTarget() == this;
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide()) {
            if (localRiderActive && (!isVehicle() || !isControlledByLocalInstance())) {
                localRiderActive = ridingFlight = false;
                diveEnergy = 0;
                rideLift = riderGroundTicks = 0;
                inputRider = null;
                riderKeys = 0;
                localFlightStyle = WyvernFlightMotion.Style.FLAP;
            }
            if (isVehicle()) {
                // Preserve the actual received body heading after vanilla body tracking.
                setYBodyRot(getYRot());
                setYHeadRot(getYRot());
            }
            previousJetEnd = jetEnd;
            jetEnd = breathFrame() >= Attack.BREATH.hit ? new Vec3(entityData.get(BREATH_END)) : null;
            updateVisualSteering();
            return;
        }
        if (!(level() instanceof ServerLevel world) || !isAlive()) return;
        // Only publish a stream on ticks where the server actually emitted it.
        if (breathFrame() != 0) entityData.set(BREATH_FRAME, 0);
        if (isNoAi() && !isVehicle()) {
            if (phase() != Phase.GROUND) begin(Phase.GROUND);
            return;
        }
        if (attackCooldown > 0) attackCooldown--;
        if (breathCooldown > 0) breathCooldown--;
        if (flightCooldown > 0) flightCooldown--;
        if (roarCooldown > 0) roarCooldown--;
        if (tailCooldown > 0) tailCooldown--;
        if (rageTicks > 0 && --rageTicks == 0) {
            setRage(false);
            // A stolen egg's damage bonus expires independently of the territorial pursuit.
            if (nest == null) rageTarget = null;
        }
        if (isYoung()) {
            setTarget(null);
            tendYoung(world);
            return;
        }
        if (mountedAttack() != null) tickMountedAttack(world);
        if (!SpellEffects.canAttack(this)) {
            getNavigation().stop();
            return;
        }

        if (getControllingPassenger() instanceof Player rider) {
            riddenServerTick(world, rider);
            return;
        }
        if (wasMounted) {
            wasMounted = false;
            rideLift = 0;
            riderGroundTicks = 0;
            previousRiddenPosition = null;
            riderKeys = 0;
            inputRider = null;
            setSprinting(false);
            idleFlightWait = 240;
            begin(onGround() ? Phase.GROUND : Phase.LAND);
        }
        if (nest != null && rageTarget != null) {
            Player intruder = world.getPlayerByUUID(rageTarget);
            if (!enemy(intruder)) defendNest(null, false);
            else if (getTarget() != intruder) setTarget(intruder);
        } else if (isEnraged() && rageTarget != null) {
            Player provoker = world.getPlayerByUUID(rageTarget);
            if (enemy(provoker) && distanceToSqr(provoker) <= 48 * 48) setTarget(provoker);
        }
        LivingEntity target = getTarget();
        if (!enemy(target)) {
            setTarget(null);
            target = null;
        }
        setAggressive(target != null);
        Phase current = phase();
        if (current.airborne() && isInWater()) {
            begin(Phase.GROUND);
            return;
        }
        if (target == null) {
            alerted = false;
            if (current.airborne() && current != Phase.LAND && !patrolling) begin(Phase.LAND);
            else if (!current.airborne() && current != Phase.GROUND && !(isEnraged() && current == Phase.ROAR)) begin(Phase.GROUND);
        } else if (patrolling) {
            patrolling = false;
            if (current == Phase.GLIDE) begin(Phase.FLIGHT);
        }

        current = phase();
        if (current == Phase.GROUND) {
            if (target != null) groundCombat(world, target);
            else idleFlight(world);
            return;
        }

        phaseAge++;
        if (current.airborne()) {
            airborneTick(world, target, current);
        } else {
            actionTick(world, target, current);
        }
    }

    private void updateVisualSteering() {
        visualBankOld = visualBank;
        visualPitchOld = visualPitch;
        visualAirOld = visualAir;
        visualClimbOld = visualClimb;
        visualRushOld = visualRush;
        visualGlideOld = visualGlide;
        visualDiveOld = visualDive;
        Vec3 position = position();
        Vec3 movement = previousVisualPosition == null ? Vec3.ZERO : position.subtract(previousVisualPosition);
        float turn = previousVisualPosition == null ? 0F : Mth.wrapDegrees(getYRot() - previousVisualYaw);
        previousVisualPosition = position;
        previousVisualYaw = getYRot();
        if (!isAlive() || movement.lengthSqr() > 16) {
            visualWind = Vec3.ZERO;
            visualBank = visualPitch = visualAir = visualClimb = visualRush = visualGlide = visualDive = visualMoveSpeed = 0F;
            visualWalking = visualRunning = visualHover = false;
            hoverWeight = previousHoverWeight = 0;
            restingTicks = hoverTicks = 0;
            return;
        }
        Phase current = phase();
        boolean localRider = localRiderActive && isControlledByLocalInstance();
        boolean airborne = localRider ? ridingFlight : current.airborne() && !onGround();
        visualMoveSpeed = Mth.lerp(.22F, visualMoveSpeed, (float) movement.horizontalDistance());
        visualWalking = visualMoveSpeed > (visualWalking ? .014F : .035F);
        visualRunning = visualWalking && (isAggressive() || isSprinting()
                || visualMoveSpeed > (visualRunning ? .21F : .27F));
        restingTicks = current == Phase.GROUND && !visualWalking && !isAggressive() && onGround()
                ? restingTicks + 1 : 0;
        WyvernFlightMotion.Style style = styleForPhase(current);
        if (localRider && cruisePhase(current) && ridingFlight) style = localFlightStyle;
        boolean cruising = airborne && cruisePhase(current);
        visualWind = visualWind.lerp(airborne ? movement : Vec3.ZERO, .36);
        // Use measured velocity so remote riders, wild wyverns and the local mount agree.
        // Avoid a false hover on the first few packets of a fast pass.
        boolean slow = cruising && style != WyvernFlightMotion.Style.DIVE
                && visualWind.horizontalDistance() < (visualHover ? .205 : .105)
                && Math.abs(visualWind.y) < (visualHover ? .20 : .115);
        hoverTicks = slow ? hoverTicks + 1 : 0;
        visualHover = hoverTicks >= 4;
        previousHoverWeight = hoverWeight;
        hoverWeight = Mth.clamp(hoverWeight + (visualHover ? .2F : -.2F), 0F, 1F);
        if (visualHover && current == Phase.GLIDE && hoverTicks % 24 == 19) {
            level().playLocalSound(getX(), getY(), getZ(), WyvernContent.FLAP, SoundSource.HOSTILE, .65F, .89F, false);
        }
        float climb = airborne ? Mth.clamp((float) (visualWind.y - .05) * 2.7F, 0F, 1F) : 0F;
        float rush = cruising ? Mth.clamp(((float) visualWind.length() - .76F) * 2.5F, 0F, 1F) : 0F;
        visualClimb = Mth.lerp(.24F, visualClimb, climb);
        visualRush = Mth.lerp(.22F, visualRush, rush);
        visualAir = Mth.lerp(.20F, visualAir, airborne ? 1F : 0F);
        // Fast level flight stretches the wingbeat into a coast. Pulling up restores full strokes.
        float glideTarget = cruising && style != WyvernFlightMotion.Style.FLAP ? 1F
                : cruising ? visualRush * .64F * (1F - visualClimb) : 0F;
        if (visualHover) glideTarget = 0F;
        float diveTarget = cruising && style == WyvernFlightMotion.Style.DIVE
                ? Mth.clamp(.57F + (float) (-visualWind.y - .6) * .52F, .47F, 1F) : 0F;
        if (current == Phase.DIVE && airborne) {
            // Autonomous strike: fold while accelerating and flare just before contact.
            diveTarget = Mth.clamp((float) (-visualWind.y * 2.4), 0, 1);
            glideTarget = 1F;
        }
        // The same wing cycle keeps running through all three flight styles. Only the
        // glide/dive weights change, so crossing either threshold never restarts a flap.
        visualGlide = Mth.lerp(.17F + .09F * visualClimb, visualGlide, glideTarget);
        visualDive = Mth.lerp(diveTarget < visualDive ? .32F : .19F, visualDive, diveTarget);
        if (visualDiveOld >= .50F && visualDive < .50F && airborne) {
            level().playLocalSound(getX(), getY(), getZ(), WyvernContent.FLAP, SoundSource.HOSTILE, .83F, 1.15F, false);
        }
        float bankLimit = airborne ? 25F : 6F;
        float desiredBank = Mth.clamp(-turn * (airborne ? 1.25F : .65F), -bankLimit, bankLimit);
        float desiredPitch = airborne && movement.lengthSqr() > .0004
                ? Mth.clamp((float) Math.toDegrees(Math.atan2(movement.y, Math.max(.15, movement.horizontalDistance()))) * .72F, -48F, 32F)
                : 0F;
        if (localRider && airborne && getControllingPassenger() instanceof Player rider) {
            int keys = rideControls(rider);
            if (pressed(keys, RIDE_FORWARD) || style != WyvernFlightMotion.Style.FLAP) {
                float aimedPitch = Mth.clamp(-rider.getXRot() * .60F, -48F, 34F);
                desiredPitch = Mth.lerp(.35F, desiredPitch, aimedPitch);
            }
            if (pressed(keys, RIDE_LEFT) != pressed(keys, RIDE_RIGHT))
                desiredBank = Mth.clamp(desiredBank + (pressed(keys, RIDE_LEFT) ? -8F : 8F), -bankLimit, bankLimit);
        }
        // A mounted rider's seat remains stable while the chest and hips absorb the turn.
        float riding = isVehicle() ? .82F : 1F;
        // Hanging in the air and flaring for landing have their own upright poses.
        desiredPitch *= current == Phase.LAND ? .18F : 1F - hoverWeight;
        visualBank = Mth.lerp(.20F, visualBank, desiredBank * riding);
        float pathPitch = (float) Math.toDegrees(Math.atan2(visualWind.y, Math.max(.08, visualWind.horizontalDistance())));
        if (cruising && visualWind.y > .05 && !visualHover) {
            float upward = WyvernRiding.climbPitch((float) visualWind.y, (float) visualWind.horizontalDistance());
            desiredPitch = Mth.lerp(visualClimb, desiredPitch, upward / riding);
        }
        float flightPitch = Mth.lerp(visualDive, desiredPitch * riding, Mth.clamp(pathPitch, -83F, 0F));
        visualPitch = Mth.lerp(.20F + visualDive * .14F, visualPitch, flightPitch);
        if (airborne && current == Phase.TAKEOFF && visualAirOld < .68F && visualAir >= .68F) {
            // A single downwash at liftoff, including for observers on other clients.
            for (int i = 0; i < 16; i++) {
                double angle = Math.TAU * i / 16, x = Math.cos(angle), z = Math.sin(angle);
                level().addParticle(ParticleTypes.CLOUD, getX() + 1.6 * x, getY() + .12, getZ() + 1.6 * z,
                        x * .19, -.04, z * .19);
            }
        }
    }

    private void groundCombat(ServerLevel world, LivingEntity target) {
        double range = distanceTo(target);
        boolean visible = getSensing().hasLineOfSight(target);
        if (!alerted && roarCooldown == 0 && visible) {
            alerted = true;
            roarCooldown = 200;
            begin(Phase.ROAR);
            return;
        }
        if (range <= 5.8 && tailCooldown == 0 && (range > BITE_RANGE || nearbyEnemies(world, 5.8).size() >= 2)) {
            tailCooldown = 105;
            attackCooldown = 28;
            begin(Phase.TAIL);
            return;
        }
        if (range <= BITE_RANGE && visible && attackCooldown == 0) {
            attackCooldown = isEnraged() ? 21 : 33;
            begin(Phase.BITE);
            return;
        }
        if (range >= 5 && range <= BREATH_RANGE && visible && breathCooldown == 0) {
            breathCooldown = isEnraged() ? 115 : 200;
            attackCooldown = 45;
            begin(Phase.BREATH);
            return;
        }
        if (range > 7 && flightCooldown == 0 && onGround() && !isInWater() && clearAscent(world)) {
            begin(Phase.TAKEOFF);
            return;
        }
        if (tickCount % 8 == 0 || getNavigation().isDone()) {
            getNavigation().moveTo(target, 1.12);
        }
        getLookControl().setLookAt(target, 18, 18);
    }

    private boolean clearAscent(ServerLevel world) {
        for (int y = 1; y <= 5; y++) {
            if (!world.noBlockCollision(this, getBoundingBox().move(0, y, 0))) return false;
        }
        return true;
    }

    private void actionTick(ServerLevel world, LivingEntity target, Phase current) {
        getNavigation().stop();
        Vec3 motion = getDeltaMovement();
        setDeltaMovement(motion.x * .35, motion.y, motion.z * .35);
        if (target != null) turnTo(target.position(), 8);
        switch (current) {
            case ROAR, NEST_ALERT -> {
                if (phaseAge >= 10 && phaseAge <= 32 && phaseAge % 4 == 0) {
                    Vec3 muzzle = muzzle();
                    world.sendParticles(ParticleTypes.CLOUD, muzzle.x, muzzle.y, muzzle.z, 6, .28, .2, .28, .045);
                }
            }
            case BITE -> {
                if (phaseAge == 7) {
                    playSound(WyvernContent.BITE, 1.3F, .93F);
                    if (enemy(target) && distanceTo(target) <= BITE_RANGE && getSensing().hasLineOfSight(target)) {
                        doHurtTarget(target);
                    }
                }
            }
            case BREATH -> {
                if (target != null) wildBreath(world, target);
            }
            case TAIL -> {
                if (phaseAge == 15) {
                    playSound(WyvernContent.TAIL, 1.65F, .93F);
                    for (LivingEntity hit : nearbyEnemies(world, 5.8)) {
                        if (!getSensing().hasLineOfSight(hit)) continue;
                        if (hit.hurt(world.damageSources().mobAttack(this), bonusDamage(13F))) pushAway(hit, .70, .23);
                    }
                    ring(world, 5.6, ParticleTypes.CLOUD);
                }
            }
            default -> { }
        }
        if (phaseAge >= current.duration) {
            begin(current == Phase.NEST_ALERT && !onGround() && !isInWater() ? Phase.FLIGHT : Phase.GROUND);
        }
    }

    private void airborneTick(ServerLevel world, LivingEntity target, Phase current) {
        getNavigation().stop();
        switch (current) {
            case TAKEOFF -> {
                if (phaseAge <= 12 && target != null) turnTo(target.position(), 8);
                double lift = phaseAge < 9 ? .035 : phaseAge < 30 ? .26 : .13;
                flyTowards(world, position().add(0, 2, 0), lift);
                if (phaseAge == 11 || phaseAge == 24 || phaseAge == 37) flap();
                if (horizontalCollision || (verticalCollision && phaseAge > 15)) {
                    begin(Phase.LAND);
                } else if (phaseAge >= current.duration) begin(Phase.FLIGHT);
            }
            case AIR_BREATH -> {
                if (target == null || onGround()) {
                    begin(onGround() ? Phase.GROUND : Phase.LAND);
                    return;
                }
                setDeltaMovement(getDeltaMovement().scale(.72));
                turnTo(target.position(), 12);
                if (phaseAge % 24 == 15) flap();
                wildBreath(world, target);
                if (phaseAge >= current.duration) begin(Phase.FLIGHT);
            }
            case FLIGHT, GLIDE -> {
                if (!isTamed() && target != null && breathCooldown == 0 && getY() > target.getY(.5)
                        && distanceToSqr(target) <= BREATH_RANGE * BREATH_RANGE && getSensing().hasLineOfSight(target)) {
                    breathCooldown = isEnraged() ? 115 : 200;
                    begin(Phase.AIR_BREATH);
                    return;
                }
                boolean pursuingIntruder = nest != null && rageTarget != null;
                if (target == null ? !patrolling : !pursuingIntruder && distanceToSqr(target) > 36 * 36) {
                    patrolling = false;
                    begin(Phase.LAND);
                    return;
                }
                if (patrolling && --patrolRemaining <= 0) {
                    patrolling = false;
                    begin(Phase.LAND);
                    return;
                }
                orbitAngle += patrolling ? .036 : current == Phase.FLIGHT ? .057 : .044;
                double radius = patrolling ? 12 : current == Phase.FLIGHT ? 9.5 : 11;
                Vec3 center = patrolling ? patrolCenter : target.position();
                Vec3 desired = center.add(Math.cos(orbitAngle) * radius,
                        (patrolling ? 8.5 : 6.5) + Math.sin(orbitAngle * 1.6) * 2.4, Math.sin(orbitAngle) * radius);
                flyTowards(world, desired, current == Phase.FLIGHT ? .42 : .48);
                if (current == Phase.FLIGHT && phaseAge % 24 == 15) flap();
                if (horizontalCollision && phaseAge > 12) { begin(Phase.LAND); return; }
                if (phaseAge >= current.duration) begin(current == Phase.FLIGHT ? Phase.GLIDE : patrolling ? Phase.FLIGHT : Phase.DIVE);
            }
            case DIVE -> {
                if (phaseAge < 12 && target != null) divePoint = target.position();
                double plunge = Mth.clamp((phaseAge - 2) / 11.0, 0, 1);
                flyTowards(world, divePoint.add(0, .45, 0), diveHit ? .24 : .30 + 1.06 * plunge);
                if (!diveHit && (position().distanceToSqr(divePoint) < 8.2 || onGround() || horizontalCollision || phaseAge == 27)) {
                    diveHit = true;
                    playSound(WyvernContent.LAND, 1.55F, .81F);
                    for (LivingEntity hit : nearbyEnemies(world, 5.2)) {
                        if (getSensing().hasLineOfSight(hit) && hit.hurt(world.damageSources().mobAttack(this), bonusDamage(16F))) {
                            pushAway(hit, .65, .40);
                        }
                    }
                    ring(world, 4.8, ParticleTypes.CLOUD);
                }
                if (phaseAge >= current.duration || horizontalCollision || onGround()) begin(Phase.LAND);
            }
            case LAND -> {
                if (onGround()) {
                    if (!landingSound) {
                        landingSound = true;
                        playSound(WyvernContent.LAND, 1.35F, .93F);
                        ring(world, 2.2, ParticleTypes.CLOUD);
                    }
                    setDeltaMovement(Vec3.ZERO);
                } else {
                    var below = world.clip(new ClipContext(position(), position().add(0, -8, 0),
                            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
                    double descent = below.getType() == HitResult.Type.BLOCK
                            ? Math.min(.37, Math.max(.08, (getY() - below.getLocation().y) * .28))
                            : .36;
                    setDeltaMovement(getDeltaMovement().multiply(.56, 0, .56).add(0, -descent, 0));
                }
                if (phaseAge >= current.duration && onGround() || phaseAge >= 100) {
                    patrolling = false;
                    idleFlightWait = 180 + random.nextInt(180);
                    begin(Phase.GROUND);
                    resetFallDistance();
                }
            }
            default -> { }
        }
    }

    private void flyTowards(ServerLevel world, Vec3 destination, double speed) {
        Vec3 offset = destination.subtract(position()), desired = offset.normalize().scale(speed);
        if (offset.lengthSqr() < .10) desired = Vec3.ZERO;
        Vec3 horizontal = desired.multiply(1, 0, 1);
        if (horizontal.lengthSqr() > .002) turnTo(position().add(horizontal), 5.5F);
        Vec3 adjusted = getDeltaMovement().lerp(desired, .19);
        // Never teleport through terrain or into unloaded chunks.
        if (!world.hasChunkAt(BlockPos.containing(position().add(adjusted)))) adjusted = Vec3.ZERO;
        else if (!world.noBlockCollision(this, getBoundingBox().move(adjusted))) {
            Vec3 climb = new Vec3(0, Math.min(.26, speed), 0);
            if (desired.y > 0 && world.noBlockCollision(this, getBoundingBox().move(climb))) adjusted = climb;
            else adjusted = new Vec3(0, Math.min(0, adjusted.y), 0);
        }
        setDeltaMovement(adjusted);
        resetFallDistance();
    }

    private void turnTo(Vec3 point, float maxStep) {
        Vec3 delta = point.subtract(position()).multiply(1, 0, 1);
        if (delta.lengthSqr() < .001) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        float angle = Mth.approachDegrees(getYRot(), yaw, maxStep);
        setYRot(angle);
        setYBodyRot(angle);
        setYHeadRot(angle);
    }

    private Vec3 muzzle() {
        return position().add(0, 2.05 * MODEL_SCALE * getScale(), 0).add(Vec3.directionFromRotation(0, getYRot()).scale(2.6 * MODEL_SCALE * getScale()));
    }

    public Attack mountedAttack() { return Attack.from(entityData.get(MOUNTED_ATTACK)); }

    public float mountedAttackAge(float partial) {
        long stamp = entityData.get(MOUNTED_ATTACK);
        return stamp == 0 ? 0 : Math.max(0, Attack.age(stamp, level().getGameTime()) + partial);
    }

    public void requestAttack(ServerPlayer rider, Attack attack) {
        if (getControllingPassenger() != rider || !isOwnedBy(rider) || !isAlive() || !rider.isAlive()
                || rider.isSpectator() || !SpellEffects.canAttack(this) || !SpellEffects.canAttack(rider)
                || mountedAttack() != null) return;
        int remaining = attack == Attack.BITE ? attackCooldown : breathCooldown;
        if (remaining > 0) {
            rider.displayClientMessage(Component.translatable("message.arcane_grimoires.wyvern.recharging",
                    Component.translatable(attack == Attack.BITE ? "key.arcane_grimoires.wyvern_bite"
                            : "message.arcane_grimoires.wyvern.breath." + variant().id), (remaining + 19) / 20), true);
            return;
        }
        if (attack == Attack.BITE) attackCooldown = attack.cooldown;
        else breathCooldown = attack.cooldown;
        entityData.set(MOUNTED_ATTACK, attack.start(level().getGameTime()));
    }

    private boolean mountTarget(ServerPlayer rider, LivingEntity target) {
        return target != this && !target.isPassengerOfSameVehicle(this)
                && !(target instanceof Player player && player.isCreative())
                && !rider.isAlliedTo(target) && !target.isAlliedTo(rider)
                && !(target instanceof net.minecraft.world.entity.TamableAnimal pet && pet.isOwnedBy(rider))
                && SpellEffects.validTarget(rider, target);
    }

    private void tickMountedAttack(ServerLevel world) {
        Attack attack = mountedAttack();
        int age = (int) Attack.age(entityData.get(MOUNTED_ATTACK), world.getGameTime());
        if (!(getControllingPassenger() instanceof ServerPlayer rider) || !rider.isAlive() || rider.isSpectator()
                || !SpellEffects.canAttack(this) || !SpellEffects.canAttack(rider) || age >= attack.duration) {
            entityData.set(MOUNTED_ATTACK, 0L);
            return;
        }
        Vec3 aim = WyvernRiding.aim(rider.getYRot(), rider.getXRot());
        Vec3 origin = position().add(0, 1.83 * MODEL_SCALE * getScale(), 0);
        if (attack == Attack.BITE) {
            if (age != attack.hit) return;
            playSound(WyvernContent.BITE, 1.3F, .93F);
            Vec3 end = world.clip(new ClipContext(origin, origin.add(aim.scale(BITE_RANGE)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getLocation();
            LivingEntity closest = null;
            double distance = Double.MAX_VALUE;
            for (LivingEntity target : world.getEntitiesOfClass(LivingEntity.class, new AABB(origin, end).inflate(1.35),
                    candidate -> mountTarget(rider, candidate))) {
                AABB box = target.getBoundingBox().inflate(1.35);
                if (!box.contains(origin) && box.clip(origin, end).isEmpty()) continue;
                Vec3 center = target.getBoundingBox().getCenter();
                double d = origin.distanceToSqr(center);
                if (d >= distance || center.subtract(origin).dot(aim) < 0
                        || world.clip(new ClipContext(origin, center, ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) continue;
                closest = target;
                distance = d;
            }
            if (closest != null) doHurtTarget(closest);
            return;
        }
        if (age == 18) playSound(WyvernContent.GROWL, 1.25F, 1.08F);
        if (age == attack.hit) playSound(WyvernContent.BREATH, 1.8F, 1F);
        if (age < 16 || age > 56) return;
        // Follow the rider's aim but never project the muzzle through a wall.
        Vec3 mouth = origin.add(aim.scale(2.6 * MODEL_SCALE * getScale()));
        if (world.clip(new ClipContext(origin, mouth, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) return;
        if (age < attack.hit) {
            entityData.set(BREATH_FRAME, age);
        } else {
            breath(world, mouth, breathHeading(rider.getEyePosition(), aim, mouth), age, target -> mountTarget(rider, target));
        }
    }

    public boolean airBreath() { return phase() == Phase.AIR_BREATH; }

    private void wildBreath(ServerLevel world, LivingEntity target) {
        if (phaseAge == 18) playSound(WyvernContent.GROWL, 1.25F, 1.08F);
        if (phaseAge == 32) playSound(WyvernContent.BREATH, 1.8F, 1F);
        if (phaseAge < 16 || phaseAge > 56) return;
        Vec3 center = new Vec3(target.getX(), target.getY(.5), target.getZ());
        Vec3 origin = position().add(0, 2.05 * MODEL_SCALE * getScale(), 0);
        Vec3 offset = center.subtract(origin);
        if (offset.lengthSqr() < 1e-6) return;
        Vec3 mouth = origin.add(offset.normalize().scale(Math.min(2.6 * MODEL_SCALE * getScale(), offset.length() * .8)));
        if (world.clip(new ClipContext(origin, mouth, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) return;
        Vec3 direction = center.subtract(mouth).normalize();
        setXRot((float) -Math.toDegrees(Math.atan2(direction.y, direction.horizontalDistance())));
        setYHeadRot((float) Math.toDegrees(Math.atan2(-direction.x, direction.z)));
        if (phaseAge < Attack.BREATH.hit) entityData.set(BREATH_FRAME, phaseAge);
        else breath(world, mouth, direction, phaseAge, this::enemy);
    }

    private void breath(ServerLevel world, Vec3 start, Vec3 heading, int age,
                        java.util.function.Predicate<LivingEntity> targets) {
        var impact = world.clip(new ClipContext(start, start.add(heading.scale(BREATH_RANGE)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (isTamed() && impact.getType() == HitResult.Type.BLOCK
                && world.getBlockEntity(impact.getBlockPos()) instanceof com.arcanegrimoires.metallurgy.CrucibleEntity crucible)
            crucible.overheat();
        Vec3 end = impact.getLocation();
        entityData.set(BREATH_END, end.subtract(position()).toVector3f());
        entityData.set(BREATH_FRAME, age);
        double length = start.distanceTo(end);
        // Only impact debris stays in world space. The stream itself follows the animated mouth.
        if (length < BREATH_RANGE - .01 && age % 2 == 0) {
            impactParticles(world, end.subtract(heading.scale(.12)));
        }
        if (age % 5 != 2) return;
        for (LivingEntity hit : world.getEntitiesOfClass(LivingEntity.class,
                new AABB(start, end).inflate(2), targets)) {
            Vec3 offset = hit.getBoundingBox().getCenter().subtract(start);
            double along = offset.dot(heading);
            if (along < 0 || along > length || offset.subtract(heading.scale(along)).length() > .65 + along * .08 + hit.getBbWidth() * .5) continue;
            if (world.clip(new ClipContext(start, hit.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) continue;
            if (hit.hurt(world.damageSources().indirectMagic(this, this), bonusDamage(4F))) {
                impactParticles(world, hit.getBoundingBox().getCenter());
                switch (variant()) {
                    case ASH -> { } // Preserve the original electrical hit.
                    case CRIMSON -> hit.igniteForSeconds(3);
                    case MOSS -> hit.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0), this);
                    case AZURE -> {
                        hit.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), this);
                        if (hit.canFreeze()) hit.setTicksFrozen(Math.max(hit.getTicksFrozen(), 100));
                    }
                }
                hit.setDeltaMovement(hit.getDeltaMovement().add(heading.scale(.15)));
                hit.hurtMarked = true;
            }
        }
    }

    private void impactParticles(ServerLevel world, Vec3 p) {
        var spark = switch (variant()) {
            case ASH -> ParticleTypes.ELECTRIC_SPARK;
            case CRIMSON -> ParticleTypes.FLAME;
            case MOSS -> ParticleTypes.SPORE_BLOSSOM_AIR;
            case AZURE -> ParticleTypes.SNOWFLAKE;
        };
        world.sendParticles(spark, p.x, p.y, p.z, 9, .32, .32, .32, .065);
    }

    private java.util.List<LivingEntity> nearbyEnemies(ServerLevel world, double radius) {
        return world.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius),
                entity -> enemy(entity) && entity.position().distanceToSqr(position()) <= radius * radius);
    }

    private void pushAway(LivingEntity target, double horizontal, double lift) {
        Vec3 outward = target.position().subtract(position()).multiply(1, 0, 1).normalize();
        target.setDeltaMovement(target.getDeltaMovement().add(outward.scale(horizontal)).add(0, lift, 0));
        target.hurtMarked = true;
    }

    private void ring(ServerLevel world, double radius, net.minecraft.core.particles.ParticleOptions particle) {
        for (int i = 0; i < 20; i++) {
            double a = i * Math.TAU / 20;
            Vec3 point = position().add(Math.cos(a) * radius, .20, Math.sin(a) * radius);
            world.sendParticles(particle, point.x, point.y, point.z, 2, .16, .1, .16, .03);
        }
    }

    private void flap() {
        playSound(WyvernContent.FLAP, 1.3F, .95F + random.nextFloat() * .12F);
    }

    @Override protected SoundEvent getAmbientSound() {
        return phase() == Phase.GROUND && getTarget() == null ? WyvernContent.GROWL : null;
    }
    @Override public int getAmbientSoundInterval() { return 180; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return WyvernContent.HURT; }
    @Override protected SoundEvent getDeathSound() { return WyvernContent.DEATH; }
    @Override public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }
    @Override protected boolean shouldDespawnInPeaceful() { return !isTamed(); }

    @Override protected void dropCustomDeathLoot(ServerLevel world, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(world, source, recentlyHit);
        if (isSaddled()) { spawnAtLocation(Items.SADDLE); entityData.set(SADDLED, false); }
    }

    @Override protected void tickDeath() {
        setNoGravity(false);
        ++deathTime;
        if (deathTime >= DEATH_TICKS && !level().isClientSide() && !isRemoved()) {
            remove(RemovalReason.KILLED);
        }
    }

    private RawAnimation restingPose() {
        if (restingTicks < 48) return IDLE;
        // Offset the quiet intervals per individual to keep a flock from moving in unison.
        int cycle = Math.floorMod(restingTicks - 48 + Math.floorMod(getId() * 31, 96), 540);
        if (cycle >= 96 && cycle < 174) return WATCH;
        if (cycle >= 262 && cycle < 332) return SCENT;
        if (cycle >= 432 && cycle < 518 && !isVehicle()) return STRETCH;
        return IDLE;
    }

    private double strideRate() {
        if (phase() == Phase.NEST_ALERT) return (double) Phase.ROAR.duration / Phase.NEST_ALERT.duration;
        if (phase() != Phase.GROUND || !visualWalking || isDeadOrDying()) return 1;
        return Mth.clamp(visualMoveSpeed / (visualRunning ? .295 : .145), .72, 1.35);
    }

    @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<WyvernEntity>(this, "body", 5, state -> {
            if (isDeadOrDying()) {
                state.getController().transitionLength(5);
                return state.setAndContinue(DEATH);
            }
            Phase current = phase();
            if (current == Phase.LAND && !onGround() && !isInWater()) {
                state.getController().transitionLength(5);
                return state.setAndContinue(BRAKE);
            }
            if (cruisePhase(current)) {
                state.getController().transitionLength(5);
                return state.setAndContinue(visualHover ? HOVER : Phase.FLIGHT.animation);
            }
            if (current != Phase.GROUND) {
                // Leave the wind-up inside the clip. The bite and sweep connect on ticks 7 and 15.
                state.getController().transitionLength(switch (current) {
                    case BITE, TAIL, BREATH -> 1;
                    case TAKEOFF, LAND, ROAR, NEST_ALERT -> 2;
                    default -> 4;
                });
                return state.setAndContinue(current.animation);
            }
            state.getController().transitionLength(5);
            if (!visualWalking) return state.setAndContinue(restingPose());
            return state.setAndContinue(visualRunning ? RUN : WALK);
        }).setAnimationSpeedHandler(WyvernEntity::strideRate));
    }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        // An unloaded prototype resumes on the ground instead of retaining an in-progress aerial attack.
        tag.putBoolean("NoGravity", false);
        tag.putString("WyvernVariant", variant().id);
        // Expose the actual growth stage to the entity loot predicate, independent of age thresholds.
        tag.putBoolean("WyvernAdult", !isYoung());
        tag.putBoolean("WyvernNaturalFlock", naturalFlock);
        if (nest != null) tag.putLong("WyvernNest", nest.asLong());
        tag.putInt("WyvernBreathCooldown", breathCooldown);
        tag.putInt("WyvernBiteCooldown", attackCooldown);
        tag.putInt("WyvernFlightCooldown", flightCooldown);
        entityData.get(OWNER).ifPresent(uuid -> tag.putUUID("WyvernOwner", uuid));
        tag.putBoolean("WyvernSaddled", isSaddled());
        tag.putBoolean("WyvernEnraged", isEnraged());
        brood.save(tag);
        tag.putInt("WyvernRageTicks", rageTicks);
        if (rageTarget != null) tag.putUUID("WyvernRageTarget", rageTarget);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        brood.load(tag);
        setVariant(WyvernVariant.fromId(tag.getString("WyvernVariant")));
        naturalFlock = tag.getBoolean("WyvernNaturalFlock");
        setNoGravity(false);
        breathCooldown = Mth.clamp(tag.getInt("WyvernBreathCooldown"), 0, 200);
        attackCooldown = Mth.clamp(tag.getInt("WyvernBiteCooldown"), 0, 45);
        flightCooldown = Mth.clamp(tag.getInt("WyvernFlightCooldown"), 0, 240);
        entityData.set(OWNER, tag.hasUUID("WyvernOwner") ? Optional.of(tag.getUUID("WyvernOwner")) : Optional.empty());
        if (!isTamed() && tag.contains("WyvernNest")) setNest(variant(), BlockPos.of(tag.getLong("WyvernNest")));
        entityData.set(SADDLED, isTamed() && !isYoung() && tag.getBoolean("WyvernSaddled"));
        rageTicks = Mth.clamp(tag.getInt("WyvernRageTicks"), 0, 600);
        setRage(!isTamed() && rageTicks > 0 && tag.getBoolean("WyvernEnraged"));
        rageTarget = !isTamed() && tag.hasUUID("WyvernRageTarget") ? tag.getUUID("WyvernRageTarget") : null;
        if (nest != null && rageTarget != null) {
            clearRestriction();
            alerted = true;
        }
    }
}
