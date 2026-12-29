package com.arcanegrimoires.mob;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.net.ArcaneNetwork;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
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

/** Lies on the ground as one of the twelve grimoires until someone comes close, then bites and drinks mana. */
public final class GrimoireMimicEntity extends Monster implements GeoEntity {
    /** Part of the victim's full reserve that each bite drinks, and the bite given to whoever tried to pick the book up. */
    public static final float THEFT = .15F, GREEDY_THEFT = .30F;
    private static final float HEALING_PER_MANA = .25F;
    private static final double NOTICE_RANGE = 2.5, GREEDY_REACH = 3.5, CROWD_RANGE = 64;
    private static final float AMBUSH_DAMAGE = 2;
    private static final int REVEAL_TICKS = 14, SETTLE_TICKS = 16, BORED_TICKS = 100;
    private static final int BITE_TICKS = 12, BITE_IMPACT = 5, DEATH_TICKS = 30;

    public enum Phase { DISGUISED, WAKING, AWAKE, SETTLING }
    private static final Phase[] PHASES = Phase.values();
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(GrimoireMimicEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BOOK = SynchedEntityData.defineId(GrimoireMimicEntity.class, EntityDataSerializers.INT);
    private static final RawAnimation DISGUISE = RawAnimation.begin().thenLoop("animation.grimoire_mimic.disguise");
    private static final RawAnimation REVEAL = RawAnimation.begin().thenPlayAndHold("animation.grimoire_mimic.reveal");
    private static final RawAnimation SETTLE = RawAnimation.begin().thenPlayAndHold("animation.grimoire_mimic.settle");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.grimoire_mimic.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.grimoire_mimic.walk");
    private static final RawAnimation BITE = RawAnimation.begin().thenPlay("animation.grimoire_mimic.bite");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("animation.grimoire_mimic.death");

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    /** Mana drunk from each player, given back when the mimic dies. */
    private final Map<UUID, Integer> stolen = new HashMap<>();
    private LivingEntity victim;
    private int phaseTicks, biteTick, bored;
    private boolean greedyBite;

    public GrimoireMimicEntity(EntityType<? extends GrimoireMimicEntity> type, Level level) {
        super(type, level);
        xpReward = 8;
        if (!level.isClientSide()) entityData.set(BOOK, random.nextInt(Grimoires.ALL.size()));
        refreshDimensions(); // It is born closed, smaller than its type.
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 30)
                .add(Attributes.ARMOR, 4)
                .add(Attributes.ATTACK_DAMAGE, 5)
                .add(Attributes.MOVEMENT_SPEED, .3)
                .add(Attributes.FOLLOW_RANGE, 20);
    }

    /** In the dark like any monster, and never two in the same place: a lone book is what makes it tempting. */
    public static boolean canSpawn(EntityType<GrimoireMimicEntity> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random)
                && (reason != MobSpawnType.NATURAL || level.getEntitiesOfClass(GrimoireMimicEntity.class, new AABB(pos).inflate(CROWD_RANGE)).isEmpty());
    }

    /** Mana a bite takes from a reserve of this size, never more than what is left in it. */
    public static int theft(int maxMana, int mana, boolean greedy) {
        return Mth.clamp(Math.round(maxMana * (greedy ? GREEDY_THEFT : THEFT)), 0, Math.max(0, mana));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(PHASE, Phase.DISGUISED.ordinal());
        data.define(BOOK, 0);
    }

    public Phase phase() { return PHASES[entityData.get(PHASE)]; }
    public AbstractGrimoire book() { return Grimoires.ALL.get(entityData.get(BOOK)); }

    private void enter(Phase phase) {
        phaseTicks = 0;
        bored = 0;
        entityData.set(PHASE, phase.ordinal());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new LeapAtTargetGoal(this, .36F));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    /** Only the awake mimic thinks: the goals wait while it plays the book. */
    @Override protected boolean isImmobile() { return super.isImmobile() || phase() != Phase.AWAKE; }
    @Override public boolean isPushable() { return phase() != Phase.DISGUISED && super.isPushable(); }

    @Override
    public void tick() {
        super.tick();
        if (!isAlive()) return;
        if (level().isClientSide()) {
            if (phase() == Phase.DISGUISED && random.nextInt(10) == 0) level().addParticle(ParticleTypes.ENCHANT,
                    getRandomX(.6), getY() + .5, getRandomZ(.6), random.nextGaussian() * .3, .4 + random.nextFloat() * .4, random.nextGaussian() * .3);
            return;
        }
        if (isNoAi() || !SpellEffects.canAttack(this)) return;
        phaseTicks++;
        switch (phase()) {
            case DISGUISED -> {
                noActionTime++; // The goals would count it; without them nothing would let it despawn.
                if (tickCount % 5 == 0) {
                    var prey = level().getNearestPlayer(getX(), getY(), getZ(), NOTICE_RANGE, near ->
                            near instanceof Player player && !player.isShiftKeyDown() && canAttack(player) && hasLineOfSight(player));
                    if (prey != null) wake(prey, false);
                }
            }
            case WAKING -> {
                if (victim != null) turnTo(victim);
                if (greedyBite && phaseTicks == REVEAL_TICKS - BITE_IMPACT) triggerAnim("combat", "bite");
                if (phaseTicks >= REVEAL_TICKS) {
                    enter(Phase.AWAKE);
                    if (greedyBite && victim != null && distanceToSqr(victim) < GREEDY_REACH * GREEDY_REACH) bite(victim);
                    greedyBite = false;
                    victim = null;
                }
            }
            case AWAKE -> {
                tickBite();
                bored = getTarget() == null && biteTick == 0 ? bored + 1 : 0;
                if (bored > BORED_TICKS && onGround() && !isInWater()) {
                    getNavigation().stop();
                    playSound(SoundEvents.BOOK_PUT, .9F, .7F);
                    enter(Phase.SETTLING);
                }
            }
            case SETTLING -> { if (phaseTicks >= SETTLE_TICKS) enter(Phase.DISGUISED); }
        }
    }

    private void turnTo(LivingEntity target) {
        float yaw = (float) (Mth.atan2(target.getZ() - getZ(), target.getX() - getX()) * Mth.RAD_TO_DEG) - 90;
        setYRot(Mth.approachDegrees(getYRot(), yaw, 40));
        yBodyRot = yHeadRot = getYRot();
    }

    /** Drops the act. Whoever reached for the book gets bitten as soon as the mouth opens. */
    private void wake(LivingEntity prey, boolean greedy) {
        if (phase() == Phase.WAKING || phase() == Phase.AWAKE) return;
        victim = prey;
        greedyBite = greedy;
        biteTick = 0;
        if (prey != null && canAttack(prey)) setTarget(prey);
        enter(Phase.WAKING);
        playSound(SoundEvents.EVOKER_PREPARE_ATTACK, .7F, 1.7F);
        playSound(SoundEvents.BOOK_PAGE_TURN, 1.2F, .6F);
        ((ServerLevel) level()).sendParticles(ParticleTypes.WITCH, getX(), getY(.6), getZ(), 14, .35, .25, .35, .05);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (phase() != Phase.DISGUISED || player.isSpectator()) return super.mobInteract(player, hand);
        if (!level().isClientSide()) wake(player, canAttack(player));
        return InteractionResult.sidedSuccess(level().isClientSide());
    }

    /** The first blow on the closed book counts double when a player lands it. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide() || phase() != Phase.DISGUISED) {
            boolean hurt = super.hurt(source, amount);
            if (hurt && isAlive() && phase() == Phase.SETTLING) wake(attacker(source), false);
            return hurt;
        }
        boolean ambush = source.getEntity() instanceof Player;
        if (!super.hurt(source, ambush ? amount * AMBUSH_DAMAGE : amount)) return false;
        if (ambush) ((ServerLevel) level()).sendParticles(ParticleTypes.CRIT, getX(), getY(.6), getZ(), 12, .3, .2, .3, .3);
        if (isAlive()) wake(attacker(source), false);
        return true;
    }

    private static LivingEntity attacker(DamageSource source) { return source.getEntity() instanceof LivingEntity living ? living : null; }

    /** Starts the bite. The damage waits for the mouth to close. */
    @Override
    public boolean doHurtTarget(Entity target) {
        if (biteTick > 0 || phase() != Phase.AWAKE || !(target instanceof LivingEntity living) || !SpellEffects.canAttack(this)) return false;
        victim = living;
        biteTick = 1;
        triggerAnim("combat", "bite");
        return true;
    }

    private void tickBite() {
        if (biteTick == 0) return;
        if (biteTick == BITE_IMPACT && victim != null && victim.isAlive() && isWithinMeleeAttackRange(victim) && hasLineOfSight(victim)) bite(victim);
        if (++biteTick > BITE_TICKS) {
            biteTick = 0;
            victim = null;
        }
    }

    private void bite(LivingEntity target) {
        playSound(SoundEvents.EVOKER_FANGS_ATTACK, .8F, 1.4F);
        if (super.doHurtTarget(target) && target instanceof ServerPlayer player) drink(player);
    }

    private void drink(ServerPlayer player) {
        var data = GrimoireHolder.of(player);
        if (!data.assigned() || data.binding) return;
        int taken = theft(data.maxMana(), data.mana, greedyBite);
        if (taken == 0) return;
        data.mana -= taken;
        stolen.merge(player.getUUID(), taken, Integer::sum);
        heal(taken * HEALING_PER_MANA);
        stream(player.getEyePosition().subtract(0, .4, 0), getBoundingBox().getCenter(), taken);
        playSound(SoundEvents.SOUL_ESCAPE.value(), 1, .7F);
        ArcaneNetwork.send(player);
        ArcaneNetwork.tell(player, "message.arcane_grimoires.mimic.stolen", taken);
    }

    /** Runes that fly from one body to the other. This particle travels from its offset to its origin. */
    private void stream(Vec3 from, Vec3 to, int mana) {
        var path = from.subtract(to);
        for (int i = 0; i < 10 + mana; i++) {
            ((ServerLevel) level()).sendParticles(ParticleTypes.ENCHANT, to.x, to.y, to.z, 0,
                    path.x + random.nextGaussian() * .25, path.y + random.nextGaussian() * .25, path.z + random.nextGaussian() * .25, 1);
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!(level() instanceof ServerLevel level) || !isDeadOrDying()) return;
        stolen.forEach((id, mana) -> {
            if (!(level.getPlayerByUUID(id) instanceof ServerPlayer player) || !player.isAlive()) return;
            var data = GrimoireHolder.of(player);
            int before = data.mana;
            data.restoreMana(mana);
            if (data.mana == before) return;
            stream(getBoundingBox().getCenter(), player.getBoundingBox().getCenter(), data.mana - before);
            player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, getSoundSource(), 1, 1.2F);
            ArcaneNetwork.send(player);
            ArcaneNetwork.tell(player, "message.arcane_grimoires.mimic.returned", data.mana - before);
        });
        stolen.clear();
    }

    @Override
    protected void tickDeath() {
        if (++deathTime >= DEATH_TICKS && !level().isClientSide() && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(RemovalReason.KILLED);
        }
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return phase() == Phase.DISGUISED ? EntityDimensions.scalable(.75F, .3F).withEyeHeight(.25F) : super.getDefaultDimensions(pose);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (PHASE.equals(key)) refreshDimensions();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Book", book().id);
        tag.putBoolean("Awake", phase() != Phase.DISGUISED);
        var debts = new CompoundTag();
        stolen.forEach((id, mana) -> debts.putInt(id.toString(), mana));
        if (!debts.isEmpty()) tag.put("Stolen", debts);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        var saved = Grimoires.get(tag.getString("Book"));
        if (saved != null) entityData.set(BOOK, Grimoires.ALL.indexOf(saved));
        enter(tag.getBoolean("Awake") ? Phase.AWAKE : Phase.DISGUISED);
        stolen.clear();
        var debts = tag.getCompound("Stolen");
        for (String id : debts.getAllKeys()) {
            try { stolen.put(UUID.fromString(id), debts.getInt(id)); } catch (IllegalArgumentException ignored) { /* Edited by hand. */ }
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 0, state -> isDeadOrDying() ? PlayState.STOP : state.setAndContinue(switch (phase()) {
            case DISGUISED -> DISGUISE;
            case WAKING -> REVEAL;
            case AWAKE -> state.isMoving() ? WALK : IDLE;
            case SETTLING -> SETTLE;
        })));
        controllers.add(new AnimationController<>(this, "combat", 1, state -> PlayState.STOP).triggerableAnim("bite", BITE));
        // Registered last, so the collapse overrides a bite in progress.
        controllers.add(new AnimationController<>(this, "death", 0, state -> isDeadOrDying() ? state.setAndContinue(DEATH) : PlayState.STOP));
    }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }
    @Override protected SoundEvent getAmbientSound() { return phase() == Phase.AWAKE ? SoundEvents.BOOK_PAGE_TURN : null; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.SILVERFISH_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.SILVERFISH_DEATH; }
    @Override public float getVoicePitch() { return super.getVoicePitch() * .6F; }
    @Override protected void playStepSound(BlockPos pos, BlockState state) { playSound(SoundEvents.SPIDER_STEP, .15F, 1.5F); }
}
