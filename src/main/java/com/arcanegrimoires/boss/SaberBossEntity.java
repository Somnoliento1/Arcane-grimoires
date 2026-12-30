package com.arcanegrimoires.boss;

import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.animation.state.BoneSnapshot;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Comparator;
import java.util.Map;
import java.util.UUID;

public final class SaberBossEntity extends PathfinderMob implements GeoEntity {
    public static final int DRAW_TICKS = 42;
    public static final int SHEATHE_TICKS = 14;
    public static final int BEAM_TICK = 92;
    public static final int CHARGE_TICKS = BEAM_TICK;
    public static final int DEFEAT_POSE_TICKS = 30;
    public static final int DEFEAT_TICKS = 40;
    private static final double SLASH_RANGE = 6;
    private static final int FIRST_CUT = 12;
    private static final int SECOND_CUT = 25;
    private static final int LOCK_AIM_TICK = 72;
    private static final int PARRY_TICKS = 10;
    private static final int PARRY_SUCCESS_TICKS = 5;
    private static final int PARRY_RESISTANCE_TICKS = 100;
    private static final int PARRY_COOLDOWN = 110;
    private static final double PARRY_RANGE = 3.75;
    private static final double PARRY_FACING_DOT = .5;
    private static final float BACKSTAB_MULTIPLIER = 1.5F;
    private static final TargetingConditions TRACKING = TargetingConditions.forCombat().range(36).ignoreLineOfSight();
    private static final EntityDataAccessor<Integer> ATTACK = SynchedEntityData.defineId(SaberBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> ARMED = SynchedEntityData.defineId(SaberBossEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> DEFEAT_START = SynchedEntityData.defineId(SaberBossEntity.class, EntityDataSerializers.LONG);
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("caminar");
    private static final RawAnimation BLINK = RawAnimation.begin().thenLoop("parpadeo2");
    private static final RawAnimation EYES = RawAnimation.begin().thenLoop("movimiento_ojos");
    private static final RawAnimation DRAW = RawAnimation.begin().thenPlayAndHold("reposo_con_excalibur_apoyada_en_el_suelo");
    private static final RawAnimation SHEATHE = RawAnimation.begin().thenPlayAndHold("excalibur_fade");
    private static final RawAnimation SLASH = RawAnimation.begin().thenPlayAndHold("attack");
    private static final RawAnimation ULTIMATE = RawAnimation.begin().thenPlayAndHold("EXCALIBUR");
    private static final RawAnimation REACTION = RawAnimation.begin().thenPlayAndHold("palm_face");
    private static final RawAnimation PARRY = RawAnimation.begin().thenPlayAndHold("parry");
    private static final RawAnimation PARRY_SUCCESS = RawAnimation.begin().thenPlayAndHold("parry succes");
    private static final RawAnimation DODGE = RawAnimation.begin().thenPlayAndHold("esquive");
    private static final RawAnimation DEFEAT = RawAnimation.begin().thenPlayAndHold("death");
    private static final DustParticleOptions GOLD_DUST = new DustParticleOptions(new Vector3f(1, .77F, .24F), .62F);

    public enum Action {
        IDLE(0), SLASH(32), ULTIMATE(100), DODGE(12), VICTORY(49), DRAW(DRAW_TICKS),
        SHEATHE(SHEATHE_TICKS), DEFEAT(DEFEAT_TICKS), PARRY(PARRY_TICKS),
        PARRY_SUCCESS(PARRY_SUCCESS_TICKS);

        final int duration;
        Action(int duration) { this.duration = duration; }
    }
    private static final Action[] ACTIONS = Action.values();

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent healthBar = new ServerBossEvent(
            Component.translatable("entity.arcane_grimoires.saber").withStyle(ChatFormatting.GOLD),
            BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
    private UUID challenger;
    private int actionTick;
    private int recovery = 16;
    private int ultimateCooldown = 85;
    private boolean hasUsedExcalibur;
    private int dodgeCooldown;
    private int parryCooldown;
    private boolean parryRewarded;
    private int challengerAway;
    private int ticksWithoutTarget;
    private Vec3 aim = new Vec3(0, 0, 1);
    private DamageSource defeatSource;
    private UUID defeatWinner;

    public SaberBossEntity(EntityType<? extends SaberBossEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 350)
                .add(Attributes.ARMOR, 22)
                .add(Attributes.ARMOR_TOUGHNESS, 8)
                .add(Attributes.KNOCKBACK_RESISTANCE, .25)
                .add(Attributes.MOVEMENT_SPEED, .30)
                .add(Attributes.FOLLOW_RANGE, 36)
                .add(Attributes.ATTACK_DAMAGE, 12);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ATTACK, Action.IDLE.ordinal());
        builder.define(ARMED, false);
        builder.define(DEFEAT_START, -1L);
    }

    public Action action() { return ACTIONS[entityData.get(ATTACK)]; }
    private boolean isParrying() { return action() == Action.PARRY || action() == Action.PARRY_SUCCESS; }
    public boolean isArmed() { return entityData.get(ARMED); }
    public boolean isDyingSequence() { return entityData.get(DEFEAT_START) >= 0; }
    public float defeatAge(float partial) {
        return Math.max(0, level().getGameTime() - entityData.get(DEFEAT_START) + partial);
    }
    public boolean challenges(UUID player) { return player.equals(challenger); }
    boolean isDueling() { return challenger != null; }
    public void challenge(ServerPlayer player) { challenger = player.getUUID(); }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "walk", 4, state ->
                action() == Action.IDLE && state.isMoving() ? state.setAndContinue(WALK) : PlayState.STOP));
        controllers.add(new AnimationController<>(this, "blink", 0, state ->
                isDyingSequence() ? PlayState.STOP : state.setAndContinue(BLINK)));
        controllers.add(new AnimationController<>(this, "eyes", 0, state ->
                isDyingSequence() ? PlayState.STOP : state.setAndContinue(EYES)));
        controllers.add(new AnimationController<>(this, "combat", 0, state -> {
            return switch (action()) {
                case DRAW -> state.setAndContinue(DRAW);
                case SHEATHE -> state.setAndContinue(SHEATHE);
                case SLASH -> state.setAndContinue(SLASH);
                case ULTIMATE -> state.setAndContinue(ULTIMATE);
                case DODGE -> state.setAndContinue(DODGE);
                case VICTORY -> state.setAndContinue(REACTION);
                case PARRY -> state.setAndContinue(PARRY);
                case PARRY_SUCCESS -> state.setAndContinue(PARRY_SUCCESS);
                case IDLE, DEFEAT -> {
                    state.resetCurrentAnimation();
                    yield PlayState.STOP;
                }
            };
        }).setAnimationSpeedHandler(saber -> switch (saber.action()) {
            case DRAW -> 60.0 / DRAW_TICKS;
            case SLASH -> 35.0 / Action.SLASH.duration;
            default -> 1.0;
        }));
        controllers.add(new DefeatController());
    }

    private final class DefeatController extends AnimationController<SaberBossEntity> {
        private double poseTime;

        private DefeatController() {
            super(SaberBossEntity.this, "defeat", 0, state ->
                    state.getAnimatable().isDyingSequence() ? state.setAndContinue(DEFEAT) : PlayState.STOP);
        }

        @Override
        public void process(GeoModel<SaberBossEntity> model, AnimationState<SaberBossEntity> state,
                            Map<String, GeoBone> bones, Map<String, BoneSnapshot> snapshots, double tick, boolean strict) {
            poseTime = Math.min(defeatAge(state.getPartialTick()), Math.nextDown((double) DEFEAT_POSE_TICKS));
            super.process(model, state, bones, snapshots, tick, strict);
        }

        @Override
        protected double adjustTick(double tick) {
            // Enter on the synchronized pose even when a client starts rendering Saber late.
            return getAnimationState() == State.RUNNING ? poseTime : super.adjustTick(tick);
        }
    }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }
    @Override public boolean isPushable() { return false; }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (challenger == null || challenges(player.getUUID())) healthBar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        healthBar.removePlayer(player);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || !isAlive()) return;
        healthBar.setProgress(getHealth() / getMaxHealth());
        healthBar.setName(getDisplayName().copy().withStyle(ChatFormatting.GOLD));
        if (isDyingSequence()) {
            tickDefeat(level);
            return;
        }
        if (challenger != null && action() != Action.VICTORY) {
            ServerPlayer player = level.getPlayerByUUID(challenger) instanceof ServerPlayer serverPlayer ? serverPlayer : null;
            if (player == null || !eligible(player) || distanceToSqr(player) > 48 * 48) {
                if (++challengerAway >= 300) discard();
            } else {
                challengerAway = 0;
            }
        }
        if (isNoAi() || !SpellEffects.canAttack(this)) return;
        if (dodgeCooldown > 0) dodgeCooldown--;
        if (parryCooldown > 0) parryCooldown--;
        if (ultimateCooldown > 0) ultimateCooldown--;
        if (recovery > 0) recovery--;

        ServerPlayer target = getTarget() instanceof ServerPlayer player && canTrack(player) ? player : null;
        if (target == null) {
            if (getTarget() != null) setTarget(null);
            if (tickCount % 10 == 0) {
                target = level.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(32), this::canTrack)
                        .stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
                setTarget(target);
            }
        }
        ticksWithoutTarget = target == null ? Math.min(24, ticksWithoutTarget + 1) : 0;

        if (action() != Action.IDLE) {
            advanceAttack(level, target);
            return;
        }
        if (target == null) {
            getNavigation().stop();
            if (isArmed() && ticksWithoutTarget >= 24) {
                begin(Action.SHEATHE);
                ArcaneVisuals.saber(this, ArcaneVisuals.SaberEffect.SHEATHE, position(), aim, 0);
                playSound(SoundEvents.BREEZE_IDLE_AIR, .63F, 1.25F);
            } else if (!isArmed() && ticksWithoutTarget >= 24 && getHealth() >= getMaxHealth()) {
                hasUsedExcalibur = false;
            }
            return;
        }
        if (!isArmed()) {
            face(target);
            entityData.set(ARMED, true);
            begin(Action.DRAW);
            ArcaneVisuals.saber(this, ArcaneVisuals.SaberEffect.DRAW, position(), aim, 0);
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.15F, .83F);
            return;
        }

        double distance = distanceToSqr(target);
        if (recovery == 0 && hasLineOfSight(target)) {
            if (!hasUsedExcalibur && ultimateCooldown == 0
                    && getHealth() < getMaxHealth() * .5F && distance <= ExcaliburBeam.RANGE * ExcaliburBeam.RANGE) {
                face(target);
                hasUsedExcalibur = true;
                begin(Action.ULTIMATE);
                ArcaneVisuals.saber(this, ArcaneVisuals.SaberEffect.CHARGE, position(), aim, 0);
                playSound(SoundEvents.BEACON_POWER_SELECT, 1.4F, .72F);
                return;
            }
            if (parryCooldown == 0 && distance <= PARRY_RANGE * PARRY_RANGE && onGround()) {
                face(target);
                parryCooldown = PARRY_COOLDOWN;
                parryRewarded = false;
                begin(Action.PARRY);
                playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), .65F, 1.35F);
                return;
            }
            if (distance <= SLASH_RANGE * SLASH_RANGE) {
                face(target);
                begin(Action.SLASH);
                return;
            }
        }
        getLookControl().setLookAt(target, 30, 30);
        if (distance > 2.2 * 2.2 && tickCount % 6 == 0) getNavigation().moveTo(target, 1.12);
        if (distance <= 2.2 * 2.2) getNavigation().stop();
    }

    private boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative()
                && (challenger == null || challenges(player.getUUID()));
    }

    private boolean canTrack(ServerPlayer player) {
        return eligible(player) && TRACKING.test(this, player);
    }

    private void begin(Action action) {
        actionTick = 0;
        entityData.set(ATTACK, action.ordinal());
        getNavigation().stop();
    }

    private void face(ServerPlayer target) {
        Vec3 delta = target.position().subtract(position()).multiply(1, 0, 1);
        if (delta.lengthSqr() > .001) aim = delta.normalize();
        holdFacing();
    }

    private void holdFacing() {
        float yaw = (float) Math.toDegrees(Mth.atan2(-aim.x, aim.z));
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    private void advanceAttack(ServerLevel level, ServerPlayer target) {
        Action action = action();
        actionTick++;
        getNavigation().stop();
        if (isParrying()) {
            holdFacing();
        } else if (action == Action.DRAW || action == Action.SLASH || action == Action.ULTIMATE) {
            int trackingWindow = action == Action.ULTIMATE ? LOCK_AIM_TICK
                    : action == Action.DRAW ? DRAW_TICKS : FIRST_CUT;
            if (target != null && actionTick < trackingWindow) face(target);
            else holdFacing();
        }
        if (action == Action.SLASH && (actionTick == FIRST_CUT || actionTick == SECOND_CUT)) slash(level);
        if (action == Action.ULTIMATE) {
            if (actionTick == BEAM_TICK) {
                beam(level);
            } else if (actionTick < BEAM_TICK && actionTick % 4 == 0) {
                level.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 1, getZ(), 3, .55, .35, .55, .075);
            }
        }

        if (actionTick >= action.duration) {
            if (action == Action.VICTORY && challenger != null) {
                discard();
                return;
            }
            if (action == Action.SHEATHE) entityData.set(ARMED, false);
            recovery = action == Action.ULTIMATE ? 25 : action == Action.DRAW ? 3 : 12;
            begin(Action.IDLE);
        }
    }

    private void slash(ServerLevel level) {
        Vec3 origin = position().add(0, 1.08, 0);
        ArcaneVisuals.saber(this, ArcaneVisuals.SaberEffect.SLASH, origin, aim, SLASH_RANGE);
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.15F, actionTick == FIRST_CUT ? 1.15F : .87F);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(SLASH_RANGE), this::eligible)) {
            Vec3 delta = player.getBoundingBox().getCenter().subtract(origin);
            if (delta.lengthSqr() <= SLASH_RANGE * SLASH_RANGE && delta.normalize().dot(aim) > .45
                    && hasLineOfSight(player) && player.hurt(damageSources().mobAttack(this), 12)) {
                player.knockback(.48, -aim.x, -aim.z);
            }
        }
    }

    private void beam(ServerLevel level) {
        Vec3 from = position().add(0, 1.15, 0);
        Vec3 end = ExcaliburBeam.release(level, this, ArcaneVisuals.SaberEffect.BEAM, from, aim);
        if (from.distanceToSqr(end) < .01) return;
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, ExcaliburBeam.bounds(from, end), this::eligible)) {
            if (ExcaliburBeam.reaches(this, player, from, end)
                    && player.hurt(damageSources().mobAttack(this), ExcaliburBeam.FULL_DAMAGE)) {
                player.knockback(1.15, -aim.x, -aim.z);
            }
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isDyingSequence()) return false;
        boolean rewardParry = false;
        if (level() instanceof ServerLevel && source.getEntity() instanceof LivingEntity attacker
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (challenger != null && !challenges(attacker.getUUID())) return false;
            if (amount > 0 && isParrying() && attacker instanceof ServerPlayer && SpellEffects.canAttack(this)) {
                double facing = incomingDirection(source, attacker).dot(aim);
                if (facing <= -PARRY_FACING_DOT) amount *= BACKSTAB_MULTIPLIER;
                rewardParry = facing >= PARRY_FACING_DOT && !parryRewarded;
            } else if (amount > 0 && action() == Action.IDLE && dodgeCooldown == 0 && SpellEffects.canAttack(this)
                    && !isInvulnerableTo(source) && random.nextFloat() < .14F) {
                dodgeCooldown = 100;
                begin(Action.DODGE);
                ArcaneVisuals.saber(this, ArcaneVisuals.SaberEffect.DODGE, position().add(0, .9, 0), aim, 0);
                playSound(SoundEvents.PLAYER_ATTACK_NODAMAGE, .8F, 1.45F);
                return false;
            }
        }
        boolean hit = super.hurt(source, amount);
        if (hit && level() instanceof ServerLevel server && !dead && !isDyingSequence()) {
            if (getHealth() <= getMaxHealth() * .01F) startDefeat(source);
            else if (rewardParry) rewardParry(server);
        }
        return hit;
    }

    private Vec3 incomingDirection(DamageSource source, LivingEntity attacker) {
        if (source.getDirectEntity() instanceof Projectile projectile) {
            Vec3 incoming = projectile.getDeltaMovement().multiply(-1, 0, -1).normalize();
            if (incoming.lengthSqr() > 0) return incoming;
        }
        return attacker.position().subtract(position()).multiply(1, 0, 1).normalize();
    }

    private void rewardParry(ServerLevel server) {
        parryRewarded = true;
        begin(Action.PARRY_SUCCESS);
        addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, PARRY_RESISTANCE_TICKS));
        playSound(SoundEvents.SHIELD_BLOCK, 1, 1.35F);
        Vec3 contact = position().add(aim.scale(.45)).add(0, 1.05, 0);
        server.sendParticles(ParticleTypes.CRIT, contact.x, contact.y, contact.z, 10, .19, .18, .19, .14);
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel) {
            if (!dead && !isRemoved() && !isDyingSequence()) startDefeat(source);
        } else {
            super.die(source);
        }
    }

    @Override
    protected SoundEvent getDeathSound() {
        return null;
    }

    @Override
    public void travel(Vec3 input) {
        if (isDyingSequence()) setDeltaMovement(Vec3.ZERO);
        else super.travel(input);
    }

    private void startDefeat(DamageSource source) {
        var attacker = source.getEntity();
        if (attacker == null && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) attacker = getKillCredit();
        if (attacker instanceof ServerPlayer player && challenges(player.getUUID())) defeatWinner = player.getUUID();
        defeatSource = source;
        float threshold = getMaxHealth() * .01F;
        setHealth(getHealth() > 0 ? Math.min(getHealth(), threshold) : threshold);
        enterDefeat(0);
    }

    private void enterDefeat(int age) {
        entityData.set(DEFEAT_START, level().getGameTime() - age);
        begin(Action.DEFEAT);
        entityData.set(ARMED, true);
        setTarget(null);
        setNoAi(true);
        setDeltaMovement(Vec3.ZERO);
        setSpeed(0);
        hurtTime = 0;
        clearFire();
    }

    private void tickDefeat(ServerLevel level) {
        int age = (int) defeatAge(0);
        if (age >= DEFEAT_TICKS) {
            var winner = defeatWinner == null ? null : level.getServer().getPlayerList().getPlayer(defeatWinner);
            var source = defeatSource != null ? defeatSource
                    : new DamageSource(damageSources().generic().typeHolder(), winner);
            if (winner != null) setLastHurtByPlayer(winner);
            setHealth(0);
            super.die(source);
            if (defeatWinner != null) SaberChallenge.rewardVictory(level, position(), defeatWinner, winner);
            remove(RemovalReason.KILLED);
        } else if (age >= DEFEAT_POSE_TICKS) {
            if (age == DEFEAT_POSE_TICKS) {
                playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.12F, .96F);
                ArcaneVisuals.saber(this, ArcaneVisuals.SaberEffect.DEFEAT, position(),
                        Vec3.directionFromRotation(0, getYRot()), 0);
            }
            double height = .75 + (age - DEFEAT_POSE_TICKS) * .058;
            level.sendParticles(GOLD_DUST, getX(), getY() + height, getZ(), 7, .29, .43, .34, .038);
            level.sendParticles(ParticleTypes.GLOW, getX(), getY() + height, getZ(), 3, .32, .30, .32, .025);
            var sparkle = position().add(Math.cos(age * .83) * .32, height - .44, Math.sin(age * .83) * .32);
            level.sendParticles(ParticleTypes.END_ROD, sparkle.x, sparkle.y, sparkle.z, 0, 0, .12, 0, 1);
        }
    }

    @Override
    public boolean killedEntity(ServerLevel level, LivingEntity victim) {
        if (victim instanceof ServerPlayer && !isDyingSequence()) begin(Action.VICTORY);
        return super.killedEntity(level, victim);
    }

    @Override
    public void remove(RemovalReason reason) {
        healthBar.removeAllPlayers();
        super.remove(reason);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (challenger != null) tag.putUUID("Challenger", challenger);
        tag.putInt("UltimateCooldown", ultimateCooldown);
        tag.putBoolean("HasUsedExcalibur", hasUsedExcalibur);
        if (isDyingSequence()) {
            tag.putInt("DefeatAge", (int) defeatAge(0));
            if (defeatWinner != null) tag.putUUID("DefeatWinner", defeatWinner);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        challenger = tag.hasUUID("Challenger") ? tag.getUUID("Challenger") : null;
        if (tag.contains("UltimateCooldown")) ultimateCooldown = Math.max(0, tag.getInt("UltimateCooldown"));
        hasUsedExcalibur = tag.getBoolean("HasUsedExcalibur");
        if (tag.contains("DefeatAge") && getHealth() > 0) {
            defeatWinner = tag.hasUUID("DefeatWinner") ? tag.getUUID("DefeatWinner") : null;
            enterDefeat(Mth.clamp(tag.getInt("DefeatAge"), 0, DEFEAT_TICKS - 1));
        }
    }
}
