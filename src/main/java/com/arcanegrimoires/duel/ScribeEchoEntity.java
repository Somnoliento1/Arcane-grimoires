package com.arcanegrimoires.duel;

import com.arcanegrimoires.ArcaneEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Something of the corrupted scribe that can be struck apart from her during one of her trials: a grimoire that has broken
 * loose, a false image of her, or what the other trials throw, grow and feed on. It has no life without the trial that made it.
 */
public final class ScribeEchoEntity extends Monster {
    static final float BOOK_HEALTH = 36;
    /** So that nobody tears a grimoire apart with a single spell. */
    private static final float HARDEST_BLOW = 13;
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(ScribeEchoEntity.class, EntityDataSerializers.INT);
    /** From 0 to 2, a grimoire of her phase; from 3 to 5, an image of her that lacks the grimoire kind - 3; then a shadow without a sword and the rest. */
    public static final int SHADE = 6, ORB = 7, ROOT = 10, STAR = 11, HOLE = 12;
    /** What a ball of hers is doing. */
    public static final int HELD = 0, COMING = 1, LEAVING = 2;
    /** What a star is doing. */
    public static final int LOOSE = 0, CARRIED = 1, SWALLOWED = 2;
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(ScribeEchoEntity.class, EntityDataSerializers.INT);
    /** A ball or a star: see above. A root: how many times it has burnt. The hole: how much it has eaten. */
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(ScribeEchoEntity.class, EntityDataSerializers.INT);
    /** When it came and when it cast last, for whoever draws it. */
    private static final EntityDataAccessor<Long> CAST = SynchedEntityData.defineId(ScribeEchoEntity.class, EntityDataSerializers.LONG);
    private ScribeTrial trial;

    public ScribeEchoEntity(EntityType<? extends ScribeEchoEntity> type, Level level) {
        super(type, level);
        setNoAi(true);
        setNoGravity(true);
        noPhysics = true;
        xpReward = 0;
    }

    static ScribeEchoEntity make(ScribeEntity owner, ScribeTrial trial, int kind, Vec3 at) {
        var echo = new ScribeEchoEntity(ArcaneEntities.SCRIBE_ECHO, owner.level());
        echo.trial = trial;
        echo.entityData.set(OWNER, owner.getId());
        echo.entityData.set(KIND, kind);
        echo.entityData.set(CAST, kind >= ORB ? owner.level().getGameTime() : owner.level().getGameTime() - 100);
        echo.moveTo(at.x, at.y, at.z, owner.getYRot(), 0);
        owner.level().addFreshEntity(echo);
        return echo;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, BOOK_HEALTH).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, -1);
        builder.define(KIND, 0);
        builder.define(CAST, 0L);
        builder.define(STATE, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (KIND.equals(key)) { refreshDimensions(); }
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) { return kind() >= ORB && kind() < ROOT || kind() > ROOT ? EntityDimensions.fixed(1.3F, 1.2F).withEyeHeight(.6F) : super.getDefaultDimensions(pose); }

    /** A ball comes too fast to be drawn three ticks late. */
    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) { super.lerpTo(x, y, z, yaw, pitch, orb() || kind() == STAR ? 1 : steps); }

    public int kind() { return entityData.get(KIND); }
    public boolean image() { return kind() > 2 && kind() <= SHADE; }
    public boolean loose() { return kind() < 3; }
    public boolean orb() { return kind() >= ORB && kind() < ROOT; }
    /** The grimoire that a ball comes from. */
    int element() { return kind() - ORB; }
    public int state() { return entityData.get(STATE); }
    /** Client: ticks since it came, or since what it does changed. */
    public float since(float partial) { return castAge(partial); }
    void turn(int state) { entityData.set(STATE, state); cast(); }
    void become(int kind) { entityData.set(KIND, kind); }
    public ScribeEntity owner() { return level().getEntity(entityData.get(OWNER)) instanceof ScribeEntity scribe ? scribe : null; }
    /** Ticks since it cast. */
    public float castAge(float partial) { return level().getGameTime() - entityData.get(CAST) + partial; }
    void cast() { entityData.set(CAST, level().getGameTime()); }

    void look(Vec3 at) {
        float yaw = (float) Math.toDegrees(Mth.atan2(getX() - at.x, at.z - getZ()));
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    @Override
    public void tick() {
        setDeltaMovement(Vec3.ZERO);
        super.tick();
        if (!level().isClientSide() && (trial == null || trial.over() || owner() == null || !owner().isAlive())) { discard(); }
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return super.isInvulnerableTo(source) || !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && source.getEntity() == null;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) { return super.hurt(source, amount); }
        if (trial == null || amount <= 0 || isInvulnerableTo(source) || source.getEntity() == owner() || !isAlive()) { return false; }
        if (kind() == SHADE || kind() >= ROOT) { playSound(SoundEvents.SHIELD_BLOCK, 1, .8F); return false; }
        if (!loose()) { trial.touched(this); return true; }
        return super.hurt(source, Math.min(amount, HARDEST_BLOW));
    }

    @Override
    public void die(DamageSource source) {
        if (level().isClientSide()) { return; }
        if (trial != null) { trial.touched(this); }
        discard();
    }

    @Override public boolean shouldBeSaved() { return false; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {}
    @Override public void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void registerGoals() {}
    @Override protected boolean shouldDespawnInPeaceful() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean isPickable() { return super.isPickable() && kind() != STAR && kind() != HOLE; }
    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity other) {}
    @Override public void push(double x, double y, double z) {}
    @Override public boolean canBeLeashed() { return false; }
    @Override protected boolean canRide(Entity vehicle) { return false; }
    @Override public boolean canBeAffected(MobEffectInstance effect) { return false; }
    @Override public boolean canChangeDimensions(Level from, Level to) { return false; }
    @Override public boolean isInWall() { return false; }
    @Override protected SoundEvent getAmbientSound() { return null; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.BOOK_PUT; }
    @Override protected SoundEvent getDeathSound() { return null; }
}
