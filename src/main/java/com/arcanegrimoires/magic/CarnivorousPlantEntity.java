package com.arcanegrimoires.magic;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** An anchored summon. Its owner's damage and ally rules apply to every bite. */
public final class CarnivorousPlantEntity extends Entity implements GeoEntity {
    private static final int SPAWN = 12;
    private static final int BITE = 20;
    private static final int IMPACT = 6;
    private static final int SEARCH_INTERVAL = 4;
    /** Ticks without prey before it looks for one farther away. */
    private static final int REST = 14;
    private static final EntityDataAccessor<Integer> SIZE = SynchedEntityData.defineId(CarnivorousPlantEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(CarnivorousPlantEntity.class, EntityDataSerializers.INT);
    // Root yaw, body turn from the root, and head turn from the body.
    private static final EntityDataAccessor<Vector3f> FACING = SynchedEntityData.defineId(CarnivorousPlantEntity.class, EntityDataSerializers.VECTOR3);
    private static final RawAnimation EMERGE = RawAnimation.begin().thenPlayAndHold("animation.carnivorous_plant.spawn");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.carnivorous_plant.idle");
    private static final RawAnimation SNAP = RawAnimation.begin().thenPlayAndHold("animation.carnivorous_plant.bite");
    private static final RawAnimation WITHER = RawAnimation.begin().thenPlayAndHold("animation.carnivorous_plant.despawn");
    public enum Phase { SPAWN, IDLE, BITE, DESPAWN }
    private static final Phase[] PHASES = Phase.values();

    public enum Size {
        SMALL(1.25F, 2.25, 2, 12, 50),
        MEDIUM(2, 3.15, 4, 18, 60),
        GIANT(8, 4.25 * 8 / 3, 7, 24, 80);

        public final float height;
        private final double range;
        private final float damage;
        private final int root;
        private final int cadence;

        Size(float height, double range, float damage, int root, int cadence) {
            this.height = height;
            this.range = range;
            this.damage = damage;
            this.root = root;
            this.cadence = cadence;
        }
    }
    private static final Size[] SIZES = Size.values();

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private ServerPlayer caster;
    private Vec3 garden;
    private Cast gardenCast;
    private long gardenStart;
    private long phaseStarted;
    private long nextAttack;
    private long nextSearch;
    private LivingEntity focus;
    /** Where it is going to come out, and for whom. */
    private Vec3 burrow;
    private LivingEntity prey;
    private long idleSince;
    private UUID victim;
    private float homeYaw;
    private float gazeYaw;
    private float biteYaw;
    private float watchPhase;
    private float bodyTurn, previousBodyTurn;
    private float headTurn, previousHeadTurn;

    public CarnivorousPlantEntity(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(SIZE, Size.MEDIUM.ordinal());
        data.define(PHASE, Phase.SPAWN.ordinal());
        data.define(FACING, new Vector3f());
    }

    void configure(Cast cast, Size size, Vec3 garden) {
        gardenCast = cast;
        caster = cast.player;
        this.garden = garden;
        gardenStart = cast.visualSequence;
        entityData.set(SIZE, size.ordinal());
        phaseStarted = level().getGameTime();
        nextAttack = gardenStart + EdenGarden.INVOCATION + caster.getRandom().nextInt(6);
    }

    void plantAt(Vec3 feet) {
        Vec3 outward = feet.subtract(garden);
        float naturalVariation = random.nextFloat() * 64 - 32;
        homeYaw = Mth.wrapDegrees(yawTo(outward) + naturalVariation);
        gazeYaw = homeYaw;
        biteYaw = homeYaw;
        watchPhase = random.nextFloat() * Mth.TWO_PI;
        moveTo(feet.x, feet.y, feet.z, homeYaw, 0);
        entityData.set(FACING, new Vector3f(homeYaw, 0, 0));
    }

    /** Whether it has nobody to bite, so that it can go somewhere else. */
    boolean idle() { return phase() == Phase.IDLE && focus == null && level().getGameTime() - idleSince >= REST; }
    /** Whether it is after this one, or on its way to it. */
    boolean after(LivingEntity enemy) { return !isRemoved() && (burrow != null ? prey == enemy : focus == enemy || canReach(enemy)); }
    double reach() { return plantSize().range; }
    Vec3 lair() { return burrow != null ? burrow : position(); }

    /** It sinks into the ground and comes out at the new place, where the earth is already moving. */
    void burrow(Vec3 to, LivingEntity enemy) {
        burrow = to;
        prey = enemy;
        focus = null;
        change(Phase.DESPAWN);
        level().playSound(null, to.x, to.y, to.z, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.HOSTILE, 1, .7F);
    }

    /** The earth moves where it is about to come out, so that whoever pays attention can step aside. */
    private void warn(ServerLevel level) {
        var ground = level.getBlockState(net.minecraft.core.BlockPos.containing(burrow.add(0, -.3, 0)));
        double wide = getBbWidth() * .3;
        if (!ground.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), burrow.x, burrow.y + .1, burrow.z, 7, wide, .1, wide, .12);
    }

    public Size plantSize() { return SIZES[entityData.get(SIZE)]; }
    public Phase phase() { return PHASES[entityData.get(PHASE)]; }
    public float anchorYaw() { return entityData.get(FACING).x; }
    public float bodyTurn(float partial) { return Mth.rotLerp(partial, previousBodyTurn, bodyTurn); }
    public float headTurn(float partial) { return Mth.lerp(partial, previousHeadTurn, headTurn); }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        float height = plantSize().height;
        return EntityDimensions.scalable(height * .84F, height);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SIZE.equals(key)) refreshDimensions();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "plant", 0, state -> state.setAndContinue(switch (phase()) {
            case SPAWN -> EMERGE;
            case IDLE -> IDLE;
            case BITE -> SNAP;
            case DESPAWN -> WITHER;
        })));
    }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            var facing = entityData.get(FACING);
            previousBodyTurn = bodyTurn;
            previousHeadTurn = headTurn;
            bodyTurn = Mth.rotLerp(.72F, bodyTurn, facing.y);
            headTurn = Mth.lerp(.72F, headTurn, facing.z);
            return;
        }
        long now = level.getGameTime();
        if (caster == null) {
            discard();
            return;
        }
        if (phase() == Phase.DESPAWN) {
            if (burrow != null) warn(level);
            if (now - phaseStarted < EdenGarden.WITHER) return;
            if (burrow == null) {
                discard();
                return;
            }
            plantAt(burrow);
            burrow = null;
            nextAttack = nextSearch = now + SPAWN;
            change(Phase.SPAWN);
            return;
        }
        if (now >= gardenStart + EdenGarden.LONGEST || !caster.isAlive() || caster.hasDisconnected() || caster.level() != level) {
            retire();
            return;
        }
        if (phase() == Phase.SPAWN) {
            if (now - phaseStarted < SPAWN) return;
            idleSince = now;
            change(Phase.IDLE);
        }

        if (phase() == Phase.BITE) {
            if (focus != null && canReach(focus)) aimAt(focus);
            turnTowards(biteYaw, true);
            if (now - phaseStarted == IMPACT) bite(level);
            if (now - phaseStarted >= BITE) {
                change(Phase.IDLE);
                idleSince = now;
                nextSearch = now;
            }
            return;
        }

        if (now >= nextSearch) {
            focus = targets(level).stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            nextSearch = now + SEARCH_INTERVAL;
        }
        if (focus == null || !canReach(focus)) {
            focus = null;
            float scan = watchPhase + tickCount * .049F;
            turnTowards(homeYaw + Mth.sin(scan) * 30, false);
            return;
        }

        aimAt(focus);
        turnTowards(biteYaw, true);
        if (now >= gardenStart + EdenGarden.INVOCATION && now >= nextAttack
                && Math.abs(Mth.wrapDegrees(biteYaw - getYRot())) <= 24 && clearBite(level, focus)) {
            victim = focus.getUUID();
            nextAttack = now + plantSize().cadence;
            change(Phase.BITE);
        }
    }

    private void aimAt(LivingEntity target) {
        Vec3 delta = target.position().subtract(position());
        if (delta.horizontalDistanceSqr() > 1.0E-6) biteYaw = yawTo(delta);
    }

    private static float yawTo(Vec3 delta) {
        return (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
    }

    private void turnTowards(float goal, boolean hunting) {
        float body = Mth.wrapDegrees(getYRot() + turnStep(getYRot(), goal, hunting ? .34F : .16F, hunting ? 15 : 3));
        float glance = hunting ? goal : homeYaw + Mth.sin(watchPhase + tickCount * .049F + .38F) * 43;
        gazeYaw = Mth.wrapDegrees(gazeYaw + turnStep(gazeYaw, glance, hunting ? .48F : .22F, hunting ? 24 : 4));
        setYRot(body);
        entityData.set(FACING, new Vector3f(homeYaw, Mth.wrapDegrees(body - homeYaw),
                Mth.clamp(Mth.wrapDegrees(gazeYaw - body), -36, 36)));
    }

    private static float turnStep(float current, float target, float follow, float max) {
        return Mth.clamp(Mth.wrapDegrees(target - current) * follow, -max, max);
    }

    private boolean canReach(LivingEntity target) {
        double range = gardenCast.radius(plantSize().range);
        return target.position().distanceToSqr(garden) <= gardenCast.radiusSquared(EdenGarden.RADIUS)
                && target.position().distanceToSqr(position()) <= range * range
                && !caster.isAlliedTo(target) && SpellEffects.validTarget(caster, target);
    }

    private List<LivingEntity> targets(ServerLevel level) {
        return level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(gardenCast.radius(plantSize().range)),
                target -> canReach(target) && clearBite(level, target));
    }

    private boolean clearBite(ServerLevel level, LivingEntity target) {
        return level.clip(new ClipContext(position().add(0, getBbHeight() * .70, 0), target.getBoundingBox().getCenter(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    private void bite(ServerLevel level) {
        Size size = plantSize();
        Vec3 forward = Vec3.directionFromRotation(0, biteYaw);
        var source = level.damageSources().indirectMagic(this, caster);
        boolean fed = false;
        for (LivingEntity target : targets(level)) {
            if (size != Size.GIANT && !target.getUUID().equals(victim)) continue;
            Vec3 direction = target.position().subtract(position()).multiply(1, 0, 1).normalize();
            if (direction.dot(forward) < -.05 || !Cast.spellHit(gardenCast.player, gardenCast.book.id, target, source, gardenCast.scaledDamage(size.damage))) continue;
            MagicRuntime.pin(caster, target, size.root);
            target.addEffect(new MobEffectInstance(MobEffects.POISON, 60), caster);
            fed = true;
        }
        if (fed) EdenGarden.bitten(caster);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.PLAYER_ATTACK_CRIT,
                SoundSource.HOSTILE, .68F, size == Size.GIANT ? .65F : 1.08F);
    }

    void retire() {
        burrow = null;
        if (!isRemoved() && phase() != Phase.DESPAWN) change(Phase.DESPAWN);
    }

    private void change(Phase phase) {
        phaseStarted = level().getGameTime();
        entityData.set(PHASE, phase.ordinal());
    }
}
