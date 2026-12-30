package com.arcanegrimoires.boss;

import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Saber, in a duel of three phases. While Invisible Air hides the sword there is only her body to read. At 60 % of her health she
 * lets all that wind go in one blow, and from then on she is faster and links her attacks. At 30 % Avalon covers her from the front,
 * and when it breaks she releases Excalibur. When each blow lands and how far it takes her comes from its animation: see
 * {@link SaberClip}.
 */
public final class SaberBossEntity extends PathfinderMob implements GeoEntity {
    /** What she can be doing, each with its animation of assets/arcane_grimoires/saber. */
    public enum Action {
        IDLE("guardia"), ARRIVAL("llegada"), DRAW("desenvaina"), SHEATHE("guarda"),
        COMBO("combo", true), THRUST("estocada", true), HAMMER("martillo"),
        AVALON("avalon"), BREAK("quiebra"), EXCALIBUR("excalibur"),
        PARRY("para", true), RIPOSTE("desvia", true), DODGE("esquiva", true),
        VICTORY("victoria"), DEFEAT("derrota");

        public final String clip;
        /** Whether a spell or a change of phase can cut it short. */
        private final boolean brief;

        Action(String clip) { this(clip, false); }
        Action(String clip, boolean brief) {
            this.clip = clip;
            this.brief = brief;
        }

        public SaberClip clip() { return SaberClip.of(clip); }
        public int mark(String name) { return clip().mark(name); }
    }

    private static final Action[] ACTIONS = Action.values();
    /** How the action is sent: which one, whether it is one of the faster ones, whether the camera shows it, whether a spell holds it, and since when. */
    private static final int ORDINAL = 31, FAST = 1 << 5, SCENE = 1 << 6, HELD = 1 << 7, TIME = 8;

    static final float DAMAGE = 12;
    private static final float FASTER = 1.25F, EXPOSED = 1.5F;
    /** The part of her health at which each phase starts. She does not go below it until she has shown it. */
    private static final float UNVEIL = .6F, SHEATHED = .3F, LAST = .1F;
    /** How near the blade gets her, the longest thrust, and how near she comes to her rival on her own. */
    private static final double CUT = 3.4, LUNGE = 8.5, CLOSEST = 1.4;
    private static final int THRUST_COOLDOWN = 60, HAMMER_COOLDOWN = 240, BEAM_COOLDOWN = 500, PARRY_COOLDOWN = 110;
    private static final int PARRY_RESISTANCE_TICKS = 100;
    private static final double PARRY_FACING_DOT = .5;
    private static final int SHIELD_TICKS = 500, SHIELD_CRACKS = 4;
    /** Ticks during which the light of Excalibur still burns whoever walks into it. */
    static final int BURNING = 12;
    /** When the player has the camera back in the first Excalibur. */
    private static final int SEEN = 76;

    private static final TargetingConditions TRACKING = TargetingConditions.forCombat().range(36).ignoreLineOfSight();
    private static final EntityDataAccessor<Long> ACT = SynchedEntityData.defineId(SaberBossEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(SaberBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> RIVAL = SynchedEntityData.defineId(SaberBossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> ARMED = SynchedEntityData.defineId(SaberBossEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SHIELD = SynchedEntityData.defineId(SaberBossEntity.class, EntityDataSerializers.BOOLEAN);
    private static final RawAnimation BLINK = RawAnimation.begin().thenLoop("parpadeo2");
    private static final RawAnimation EYES = RawAnimation.begin().thenLoop("movimiento_ojos");

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent healthBar = new ServerBossEvent(
            Component.translatable("entity.arcane_grimoires.saber").withStyle(ChatFormatting.GOLD),
            BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_10);
    private UUID challenger;
    /** Ticks since the action started. In a client it is one ahead of what is seen, like the position. */
    private int actionTick;
    /** Counts the actions, for the client to tell one from the next of the same kind. */
    private int serial;
    /** The tick of the animation in the last one and in this one. */
    private float before, now;
    /** How much of the way of the animation she makes. */
    private double stretch = 1;
    private Vec3 aim = new Vec3(0, 0, 1);
    private Vec3 beamAim = aim, beamFrom = aim;
    private com.arcanegrimoires.magic.ExcaliburScar beamScar;
    private int beamTicks;
    private SaberGust gust;
    /** Those that the action has already hit. */
    private final Set<UUID> struck = new HashSet<>();
    private int recovery = 16;
    private int links;
    private int thrustCooldown, hammerCooldown, beamCooldown, dodgeCooldown, parryCooldown;
    private int circling, side;
    private boolean parryRewarded;
    /** Whether she has already released Excalibur once, and whether she has stepped back for it. */
    private boolean released, steppedBack;
    /** Whether she has jumped away to come back with a thrust. */
    private boolean lunges;
    private int shieldTicks, cracks, deflected, told;
    /** Ticks that her rival has been out of the reach of the sword. */
    private int above;
    private int challengerAway;
    private int ticksWithoutTarget;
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
                .add(Attributes.ATTACK_DAMAGE, DAMAGE);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACT, (long) Action.IDLE.ordinal());
        builder.define(PHASE, 1);
        builder.define(RIVAL, -1);
        builder.define(ARMED, false);
        builder.define(SHIELD, false);
    }

    // What the client sees.

    public Action action() { return ACTIONS[(int) (entityData.get(ACT) & ORDINAL)]; }
    private boolean has(int flag) { return (entityData.get(ACT) & flag) != 0; }
    private boolean held() { return has(HELD); }
    /** Whether the camera of her rival shows this action. */
    public boolean isScene() { return has(SCENE); }
    public int serial() { return serial; }
    public float pace() { return has(FAST) ? FASTER : 1; }
    /** The tick of the animation of her action, in step with where she is seen. */
    public float clipTime(float partial) { return Math.max(0, actionTick - 1 + (held() ? 1 : partial)) * pace(); }
    public int phase() { return entityData.get(PHASE); }
    /** Whether Invisible Air hides her sword. */
    public boolean isVeiled() { return phase() == 1; }
    public boolean isShielded() { return entityData.get(SHIELD); }
    public boolean isArmed() { return entityData.get(ARMED); }
    /** The id of the player she is fighting. */
    public int rival() { return entityData.get(RIVAL); }
    public boolean isDyingSequence() { return action() == Action.DEFEAT; }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (!ACT.equals(key) || !level().isClientSide) return;
        long time = entityData.get(ACT) >> TIME;
        if (held()) {
            actionTick = (int) time + 1;
            return;
        }
        long late = level().getGameTime() - time;
        // Whoever starts to see her halfway through an action sees it where it is.
        actionTick = late > 4 ? (int) Math.min(late, 1 << 20) : -1;
        serial++;
    }

    /** While an animation moves her, she is seen exactly where it has her. */
    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        super.lerpTo(x, y, z, yaw, pitch, action() == Action.IDLE ? steps : 1);
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        // Her feet and her chest are turned by the animations.
        return new BodyRotationControl(this) {
            @Override public void clientTick() { yBodyRot = getYRot(); }
        };
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Everything else is played by SaberRig.
        controllers.add(new AnimationController<>(this, "blink", 0, state ->
                isDyingSequence() ? PlayState.STOP : state.setAndContinue(BLINK)));
        controllers.add(new AnimationController<>(this, "eyes", 0, state ->
                isDyingSequence() ? PlayState.STOP : state.setAndContinue(EYES)));
    }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }

    // The duel.

    public boolean challenges(UUID player) { return player.equals(challenger); }
    boolean isDueling() { return challenger != null; }
    public void challenge(ServerPlayer player) {
        challenger = player.getUUID();
        entityData.set(RIVAL, player.getId());
    }

    /** She appears on her knee, stands up and only then fights. */
    public void arrive() {
        entityData.set(ARMED, true);
        begin(Action.ARRIVAL, challenger != null, 0);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, SpawnGroupData data) {
        arrive();
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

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
        if (!(level() instanceof ServerLevel level)) {
            if (!held()) actionTick++;
            return;
        }
        if (!isAlive()) return;
        showHealth();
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
        if (isNoAi()) return;
        if (gust != null && !gust.tick(level)) gust = null;
        if (beamTicks > 0) burn(level);
        if (!SpellEffects.canAttack(this)) {
            // A spell cuts an attack short, but what opens a phase only waits.
            if (action().brief) rest(14);
            else hold(true);
            setXxa(0);
            return;
        }
        hold(false);
        if (dodgeCooldown > 0) dodgeCooldown--;
        if (parryCooldown > 0) parryCooldown--;
        if (thrustCooldown > 0) thrustCooldown--;
        if (hammerCooldown > 0) hammerCooldown--;
        if (beamCooldown > 0) beamCooldown--;
        if (recovery > 0) recovery--;
        if (isShielded() && --shieldTicks <= 0) {
            entityData.set(SHIELD, false);
            playSound(SoundEvents.BEACON_DEACTIVATE, 1.2F, 1.5F);
        }

        ServerPlayer target = target(level);
        if (action().brief || action() == Action.IDLE && isArmed()) {
            if (onGround() && changePhase(target)) return;
        }
        if (action() != Action.IDLE) {
            advance(level, target);
            return;
        }
        if (target == null) {
            waitForSomeone();
            return;
        }
        if (!isArmed()) {
            entityData.set(ARMED, true);
            begin(Action.DRAW);
            return;
        }
        stalk(target);
    }

    private void showHealth() {
        float life = getHealth() / getMaxHealth();
        healthBar.setProgress(action() == Action.ARRIVAL ? life * Mth.clamp(now / Action.ARRIVAL.mark("guardia"), 0, 1) : life);
        healthBar.setName(getDisplayName().copy().withStyle(ChatFormatting.GOLD));
        healthBar.setColor(switch (phase()) {
            case 1 -> BossEvent.BossBarColor.BLUE;
            case 2 -> BossEvent.BossBarColor.WHITE;
            default -> BossEvent.BossBarColor.YELLOW;
        });
    }

    private ServerPlayer target(ServerLevel level) {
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
        if (target != null) entityData.set(RIVAL, target.getId());
        return target;
    }

    boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative()
                && (challenger == null || challenges(player.getUUID()));
    }

    private boolean canTrack(ServerPlayer player) {
        return eligible(player) && TRACKING.test(this, player);
    }

    private void waitForSomeone() {
        getNavigation().stop();
        setXxa(0);
        if (ticksWithoutTarget < 24) return;
        if (isArmed()) {
            begin(Action.SHEATHE);
        } else if (getHealth() >= getMaxHealth() && phase() > 1) {
            entityData.set(PHASE, 1);
            released = steppedBack = false;
        }
    }

    // Choosing what to do.

    private float life(float part) { return getMaxHealth() * part; }

    /** The health she keeps until she has shown what comes next. */
    private float floor() {
        return switch (phase()) {
            case 1 -> life(UNVEIL);
            case 2 -> life(SHEATHED);
            default -> released ? 0 : life(LAST);
        };
    }

    /** @return whether she has started what opens a phase */
    private boolean changePhase(ServerPlayer target) {
        boolean low = getHealth() <= floor() + .01F;
        if (phase() == 1) {
            if (low) begin(Action.HAMMER);
            return low;
        }
        if (phase() == 2) {
            if (low) begin(Action.AVALON);
            return low;
        }
        if (released) return false;
        if (isShielded()) {
            if (low) shatter();
            return low;
        }
        if (target == null || action() != Action.IDLE) return false;
        turn(target, 180);
        if (!steppedBack && distanceTo(target) < 6 && canStepBack(target)) {
            steppedBack = true;
            begin(Action.DODGE);
        } else {
            begin(Action.EXCALIBUR, true, 0);
        }
        return true;
    }

    /** Keeps her eyes on the player, and attacks when it is within reach of something. */
    private void stalk(ServerPlayer target) {
        double distance = Math.sqrt(flat(target.position().subtract(position())).lengthSqr());
        double rise = target.getY() - getY();
        boolean sees = hasLineOfSight(target), climbed = isAbove(target);
        getLookControl().setLookAt(target, 30, 30);
        // Whoever climbs to where the sword does not reach is brought down with the wind, but not from right below, where the edge would stop it.
        above = sees && climbed ? above + 1 : Math.max(0, above - 2);
        if (above > 50 && recovery == 0 && hammerCooldown == 0 && onGround()) {
            if (distance < rise * .8 && canStepBack(target)) {
                start(Action.DODGE, target);
                return;
            }
            above = 0;
            start(Action.HAMMER, target);
            hammerCooldown = 80;
            return;
        }
        if (recovery == 0 && sees && onGround() && attack(target, distance)) return;
        if (!sees || distance > (climbed ? rise + 2.5 : recovery == 0 ? CUT : CUT + 1.2)) {
            setXxa(0);
            if (tickCount % 5 == 0 || getNavigation().isDone()) getNavigation().moveTo(target, isShielded() ? .92 : 1.12);
            return;
        }
        getNavigation().stop();
        turn(target, isShielded() ? 3.2F : 14);
        if (--circling <= 0) {
            circling = 25 + random.nextInt(35);
            side = random.nextInt(5) == 0 ? 0 : random.nextBoolean() ? 1 : -1;
        }
        getMoveControl().strafe(distance < (climbed ? rise * .8 : 2.4) ? -.3F : distance > (climbed ? rise + 2 : 3.9) ? .3F : 0, side * .3F);
    }

    private boolean isAbove(Entity target) { return target.getY() - getY() > 2.2; }

    /** Whether no wall stops her if she jumps away from someone. */
    private boolean canStepBack(Entity from) {
        Vec3 chest = position().add(0, 1, 0), way = flat(position().subtract(from.position())).normalize();
        return level().clip(new ClipContext(chest, chest.add(way.scale(2.4)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    private boolean attack(ServerPlayer target, double distance) {
        boolean level = Math.abs(target.getY() - getY()) < 1.6;
        if (phase() == 3 && !isShielded() && beamCooldown == 0 && distance > 4.5 && distance < ExcaliburBeam.RANGE - 4) return start(Action.EXCALIBUR, target);
        if (phase() > 1 && hammerCooldown == 0 && distance > 5 && distance < SaberGust.LENGTH - 2) return start(Action.HAMMER, target);
        if (distance <= CUT && level) {
            if (parryCooldown == 0 && !isShielded() && random.nextFloat() < .5F) {
                parryCooldown = PARRY_COOLDOWN;
                parryRewarded = false;
                return start(Action.PARRY, target);
            }
            // At arm's length she also makes room for what needs it: the wind throws her rival back, or she jumps away and comes with the point.
            if (phase() > 1 && hammerCooldown == 0 && random.nextFloat() < .4F) return start(Action.HAMMER, target);
            if (thrustCooldown == 0 && !isShielded() && random.nextFloat() < .4F && canStepBack(target)) {
                lunges = true;
                return start(Action.DODGE, target);
            }
            return start(Action.COMBO, target);
        }
        if (distance > CUT && distance <= LUNGE && thrustCooldown == 0 && level) return start(Action.THRUST, target);
        return false;
    }

    private boolean start(Action action, ServerPlayer target) {
        turn(target, isShielded() ? 12 : 45);
        begin(action);
        return true;
    }

    /** With the sword in sight she does not always stop after an attack. */
    private boolean link(ServerPlayer target) {
        if (phase() == 1 || target == null || links >= 2 || random.nextFloat() > .6F || !hasLineOfSight(target)) return false;
        double distance = Math.sqrt(flat(target.position().subtract(position())).lengthSqr());
        if (distance > LUNGE || Math.abs(target.getY() - getY()) > 1.6) return false;
        links++;
        return start(distance <= CUT ? Action.COMBO : Action.THRUST, target);
    }

    // Doing it.

    private void begin(Action action) { begin(action, false, 0); }

    private void begin(Action action, boolean scene, int age) {
        actionTick = age;
        now = before = age;
        stretch = 1;
        struck.clear();
        if (action != Action.DODGE) lunges = false;
        boolean fast = phase() > 1 && (action.brief || action == Action.HAMMER);
        entityData.set(ACT, level().getGameTime() - age << TIME | (fast ? FAST : 0) | (scene ? SCENE : 0) | action.ordinal());
        getNavigation().stop();
        setXxa(0);
        if (action == Action.THRUST) thrustCooldown = THRUST_COOLDOWN;
        if (action == Action.HAMMER) hammerCooldown = HAMMER_COOLDOWN;
        if (action == Action.EXCALIBUR) beamCooldown = BEAM_COOLDOWN;
    }

    private void rest(int ticks) {
        recovery = ticks;
        links = 0;
        begin(Action.IDLE);
    }

    private void hold(boolean still) {
        if (held() == still || action() == Action.IDLE) return;
        long kind = entityData.get(ACT) & (1 << TIME) - 1 & ~HELD;
        entityData.set(ACT, (still ? actionTick : level().getGameTime() - actionTick) << TIME | (still ? HELD : 0) | kind);
    }

    private boolean passes(String mark) {
        int at = action().mark(mark);
        return before < at && now >= at;
    }

    private void advance(ServerLevel level, ServerPlayer target) {
        Action action = action();
        actionTick++;
        before = now;
        now = actionTick * pace();
        getNavigation().stop();
        steer(target);
        Vec3 was = position();
        stride(target);
        switch (action) {
            case ARRIVAL -> arrival(level);
            case DRAW -> {
                if (passes("aparece")) wind(SoundEvents.AMETHYST_BLOCK_CHIME, 1.15F, .83F);
            }
            case SHEATHE -> {
                if (passes("desaparece")) wind(SoundEvents.AMETHYST_BLOCK_CHIME, .7F, 1.25F);
            }
            case COMBO -> combo(level);
            case THRUST -> thrust(level, target, was);
            case HAMMER -> hammer(level, target);
            case AVALON -> avalon(level);
            case BREAK -> {
                if (passes("cae")) {
                    playSound(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), 1.4F, .7F);
                    dust(level, 12, .5);
                }
                if (passes("levanta")) playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), .9F, .9F);
            }
            case EXCALIBUR -> excalibur(level, target);
            case DODGE -> {
                if (passes("salta") || passes("cae")) dust(level, 6, .3);
            }
            default -> { }
        }
        if (action() == action && now >= action.clip().ticks()) finish(action, target);
    }

    private void finish(Action action, ServerPlayer target) {
        switch (action) {
            case VICTORY -> {
                if (challenger != null) discard();
                else rest(12);
            }
            case SHEATHE -> {
                entityData.set(ARMED, false);
                rest(12);
            }
            case ARRIVAL, DRAW -> rest(6);
            case RIPOSTE -> {
                // What she has turned aside, she answers.
                if (target == null || distanceTo(target) > CUT || !start(Action.COMBO, target)) rest(4);
            }
            case DODGE -> {
                if (lunges && target != null && hasLineOfSight(target) && Math.abs(target.getY() - getY()) < 1.6) {
                    start(Action.THRUST, target);
                } else if (phase() == 1 || steppedBack && !released || target == null || !link(target)) rest(phase() == 1 ? 8 : 2);
            }
            case EXCALIBUR -> rest(25);
            case AVALON -> {
                if (level() instanceof ServerLevel level) announce(level, Component.empty(), Component.translatable("message.arcane_grimoires.saber.behind"));
                rest(4);
            }
            case BREAK -> rest(4);
            case PARRY -> rest(6);
            default -> rest(phase() == 1 ? 20 + random.nextInt(10) : 10 + 7 * links + random.nextInt(6));
        }
    }

    /** Turns to her rival as long as the animation lets her choose where the blow goes. */
    private void steer(ServerPlayer target) {
        float most = switch (action()) {
            case ARRIVAL -> now < Action.ARRIVAL.mark("ojos") ? 0 : 5;
            case DRAW, PARRY, RIPOSTE, SHEATHE -> 12;
            case COMBO -> now < 9 ? 14 : now > 13 && now < 18 || now > 24 && now < 32 ? 7 : 0;
            case THRUST -> now < Action.THRUST.mark("sale") - 2 ? 14 : 0;
            case HAMMER -> now < Action.HAMMER.mark("suelta") - 3 ? 9 : 0;
            case AVALON -> now < Action.AVALON.mark("abre") ? 9 : 3;
            case EXCALIBUR -> now < Action.EXCALIBUR.mark("fija") ? 5 : 0;
            default -> 0;
        };
        if (isShielded()) most *= .33F;
        if (target != null && most > 0) turn(target, most);
        else look(getYRot());
    }

    private void turn(Entity target, float most) {
        Vec3 way = flat(target.position().subtract(position()));
        look(way.lengthSqr() < .01 ? getYRot() : Mth.approachDegrees(getYRot(), (float) Math.toDegrees(Mth.atan2(-way.x, way.z)), most));
    }

    private void look(float yaw) {
        aim = Vec3.directionFromRotation(0, yaw);
        setYRot(yaw);
        setYBodyRot(yaw);
        if (action() != Action.IDLE) setYHeadRot(yaw);
    }

    /** Goes to the front as much as her body does in the animation, but not through her rival. */
    private void stride(ServerPlayer target) {
        SaberClip clip = action().clip();
        double step = (clip.ahead(now) - clip.ahead(before)) * stretch;
        if (step > 0 && target != null) {
            Vec3 way = flat(target.position().subtract(position()));
            double along = way.dot(aim);
            if (along > 0 && way.subtract(aim.scale(along)).lengthSqr() < 1) step = Math.min(step, Math.max(0, along - CLOSEST));
        }
        if (Math.abs(step) > 1.0E-4) move(MoverType.SELF, aim.scale(step).add(0, onGround() ? -.1 : 0, 0));
    }

    private static Vec3 flat(Vec3 way) { return way.multiply(1, 0, 1); }

    private void arrival(ServerLevel level) {
        if (actionTick == 1) {
            playSound(SoundEvents.BEACON_ACTIVATE, 1.6F, 1.35F);
            playSound(SoundEvents.TRIDENT_THUNDER.value(), .7F, 1.7F);
        }
        if (passes("levanta")) playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), 1, .85F);
        if (passes("guardia")) {
            if (challenger != null) {
                announce(level, Component.translatable("entity.arcane_grimoires.saber").withStyle(ChatFormatting.GOLD),
                        Component.translatable("message.arcane_grimoires.saber.title"));
            }
            wind(SoundEvents.BREEZE_IDLE_GROUND, 1.2F, 1.3F);
            dust(level, 14, .7);
        }
    }

    private void combo(ServerLevel level) {
        if (passes("corte 1")) cut(level, CUT, .2, .3, 1.15F);
        if (passes("corte 2")) cut(level, CUT, -.1, .3, .98F);
        if (passes("corte 3")) {
            // The last one comes down with all her weight: it reaches further, but only what is in front.
            cut(level, CUT + .5, .78, .95, .72F);
            playSound(SoundEvents.MACE_SMASH_GROUND, .8F, 1.25F);
            dust(level, 18, 1.4);
        }
        if (passes("encadena")) link(getTarget() instanceof ServerPlayer player ? player : null);
    }

    private void cut(ServerLevel level, double reach, double facing, double push, float pitch) {
        wind(SoundEvents.PLAYER_ATTACK_SWEEP, 1.15F, pitch);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(reach + 1, 1.2, reach + 1), this::eligible)) {
            Vec3 way = flat(player.position().subtract(position()));
            double far = way.length();
            if (far - player.getBbWidth() / 2 <= reach && (far < .7 || way.dot(aim) > facing * far) && hasLineOfSight(player)) strike(player, DAMAGE, push);
        }
    }

    private void thrust(ServerLevel level, ServerPlayer target, Vec3 was) {
        SaberClip clip = action().clip();
        int leaves = clip.mark("sale"), arrives = clip.mark("llega");
        if (passes("sale")) {
            double far = target == null ? 5 : Math.sqrt(flat(target.position().subtract(position())).lengthSqr());
            stretch = Mth.clamp((far + 1.2) / clip.ahead(clip.ticks()), .4, 1);
            wind(SoundEvents.PLAYER_ATTACK_STRONG, 1.2F, .7F);
            playSound(SoundEvents.BREEZE_SHOOT, .8F, 1.5F);
            dust(level, 14, .5);
        }
        if (now > leaves && before < arrives + 1) {
            Vec3 from = was.add(0, .95, 0), tip = position().add(aim.scale(2.2)).add(0, .95, 0);
            for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, new AABB(from, tip).inflate(1.5), this::eligible)) {
                AABB body = player.getBoundingBox().inflate(.4);
                if ((body.contains(from) || body.clip(from, tip).isPresent()) && hasLineOfSight(player) && struck.add(player.getUUID())) strike(player, DAMAGE, .9);
            }
        }
        if (passes("encadena")) link(target);
    }

    private void hammer(ServerLevel level, ServerPlayer target) {
        if (actionTick == 1) playSound(SoundEvents.BREEZE_INHALE, 1.6F, .75F);
        if (passes("suelta")) {
            if (phase() == 1 && getHealth() <= floor() + .01F) {
                entityData.set(PHASE, 2);
                announce(level, Component.empty(), Component.translatable("message.arcane_grimoires.saber.hammer").withStyle(ChatFormatting.AQUA));
                playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F, .7F);
            }
            Vec3 from = position().add(0, 1.05, 0).add(aim.scale(.8));
            gust = new SaberGust(level, this, from, towards(target, from));
            playSound(SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 2, .7F);
            playSound(SoundEvents.GENERIC_EXPLODE.value(), .9F, 1.5F);
            dust(level, 24, 1.2);
        }
        if (passes("encadena")) link(target);
    }

    /** Where she faces, a little up or down if that is where her rival is, and as much as it takes if they have climbed. */
    private Vec3 towards(ServerPlayer target, Vec3 from) {
        if (target == null) return aim;
        Vec3 way = target.getBoundingBox().getCenter().subtract(from);
        double slope = Mth.clamp(way.y / Math.max(1, Math.sqrt(flat(way).lengthSqr())), -.45, isAbove(target) ? 3 : .45);
        return aim.add(0, slope, 0).normalize();
    }

    private void avalon(ServerLevel level) {
        if (passes("aparece")) playSound(SoundEvents.BEACON_POWER_SELECT, 1.2F, 1.5F);
        if (!passes("abre")) return;
        entityData.set(PHASE, 3);
        entityData.set(SHIELD, true);
        shieldTicks = SHIELD_TICKS;
        cracks = 0;
        announce(level, Component.empty(), Component.translatable("message.arcane_grimoires.saber.avalon").withStyle(ChatFormatting.GOLD));
        playSound(SoundEvents.BEACON_ACTIVATE, 1.6F, 1.4F);
        playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.8F, .8F);
        push(level, 4, .8);
    }

    /** Avalon falls apart and leaves her on her knee. */
    private void shatter() {
        entityData.set(SHIELD, false);
        begin(Action.BREAK);
        playSound(SoundEvents.GLASS_BREAK, 1.6F, .7F);
        playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.8F, .6F);
        playSound(SoundEvents.BEACON_DEACTIVATE, 1.4F, 1.2F);
    }

    private void excalibur(ServerLevel level, ServerPlayer target) {
        if (actionTick == 1) playSound(SoundEvents.BEACON_POWER_SELECT, 1.4F, .72F);
        if (passes("alza")) {
            announce(level, Component.empty(), Component.translatable("message.arcane_grimoires.saber.excalibur").withStyle(ChatFormatting.GOLD));
            playSound(SoundEvents.BEACON_ACTIVATE, 2, .8F);
            push(level, 6, 1.3);
        }
        int charging = Action.EXCALIBUR.mark("alza"), locks = Action.EXCALIBUR.mark("fija"), falls = Action.EXCALIBUR.mark("suelta");
        if (now > charging && now < falls && actionTick % 9 == 0)
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.5F, .6F + .9F * (now - charging) / (falls - charging));
        if (actionTick == (isScene() ? SEEN : charging + 25)) announce(level, Component.empty(), Component.translatable("message.arcane_grimoires.saber.cover"));
        if (passes("fija")) {
            beamAim = towards(target, position().add(0, 1.15, 0));
            playSound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 1.6F, .7F);
        }
        if (!passes("suelta")) return;
        released = true;
        beamFrom = position().add(0, 1.15, 0);
        beamScar = ExcaliburBeam.release(level, this, ArcaneVisuals.SaberEffect.BEAM, beamFrom, beamAim);
        beamTicks = BURNING;
        burn(level);
    }

    /** The light stays for a moment, so walking into it is no better than having waited there. */
    private void burn(ServerLevel level) {
        beamTicks--;
        if (beamFrom.distanceToSqr(beamScar.end()) < .01) return;
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, ExcaliburBeam.bounds(beamFrom, beamScar.end()), this::eligible)) {
            if (ExcaliburBeam.reaches(player, beamFrom, beamScar) && struck.add(player.getUUID())) strike(player, ExcaliburBeam.FULL_DAMAGE, 1.15);
        }
    }

    /** Each blow counts, however close to the one before. */
    boolean strike(ServerPlayer player, float damage, double push) {
        player.invulnerableTime = Math.min(player.invulnerableTime, 10);
        if (!player.hurt(damageSources().mobAttack(this), damage)) return false;
        if (push > 0) player.knockback(push, -aim.x, -aim.z);
        return true;
    }

    /** Throws back whoever is this close, without hurting. */
    private void push(ServerLevel level, double radius, double strength) {
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(radius), this::eligible)) {
            Vec3 way = flat(player.position().subtract(position()));
            if (way.lengthSqr() > radius * radius) continue;
            way = way.lengthSqr() < .01 ? aim : way.normalize();
            player.setDeltaMovement(way.scale(strength).add(0, .32, 0));
            player.hurtMarked = true;
        }
    }

    // What is heard and read.

    /** The sound of a movement of the sword, with the wind around it as long as it is hidden. */
    private void wind(SoundEvent sound, float volume, float pitch) {
        playSound(sound, volume, pitch);
        if (isVeiled()) playSound(SoundEvents.BREEZE_IDLE_AIR, .7F, 1.4F);
    }

    private void dust(ServerLevel level, int amount, double spread) {
        BlockState ground = level.getBlockState(BlockPos.containing(getX(), getY() - .4, getZ()));
        if (!ground.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX() + aim.x * spread, getY() + .1, getZ() + aim.z * spread, amount, spread * .6, .05, spread * .6, .12);
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        super.playStepSound(pos, state);
        playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), .13F, 1.5F + random.nextFloat() * .3F);
    }

    private List<ServerPlayer> duelists(ServerLevel level) {
        return level.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(48), this::eligible);
    }

    private void announce(ServerLevel level, Component title, Component subtitle) {
        for (ServerPlayer player : duelists(level)) announce(player, title, subtitle);
    }

    static void announce(ServerPlayer player, Component title, Component subtitle) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(5, 28, 12));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
        player.connection.send(new ClientboundSetTitleTextPacket(title));
    }

    // Being hit.

    /** A blow does not take her out of what she is doing, and it never makes her hop. */
    @Override
    public void knockback(double strength, double x, double z) {
        if (action() != Action.IDLE) return;
        super.knockback(strength, x, z);
        setDeltaMovement(getDeltaMovement().multiply(1, .25, 1));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isDyingSequence()) return false;
        boolean plain = !(level() instanceof ServerLevel) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        if (!plain && action() == Action.ARRIVAL) return false;
        boolean rewardParry = false, behind = false;
        if (!plain && source.getEntity() instanceof LivingEntity attacker) {
            if (challenger != null && !challenges(attacker.getUUID())) return false;
            Vec3 way = incomingDirection(source, attacker);
            double facing = way.dot(Vec3.directionFromRotation(0, getYRot()));
            behind = facing < 0;
            if (amount > 0 && isShielded() && !behind) {
                deflect(attacker, way);
                return false;
            }
            if (action() == Action.BREAK && now < Action.BREAK.mark("levanta")) {
                amount *= EXPOSED;
            } else if (amount > 0 && (action() == Action.PARRY || action() == Action.RIPOSTE) && attacker instanceof ServerPlayer && SpellEffects.canAttack(this)) {
                if (facing <= -PARRY_FACING_DOT) amount *= EXPOSED;
                rewardParry = facing >= PARRY_FACING_DOT && !parryRewarded;
            } else if (amount > 0 && action() == Action.IDLE && isArmed() && dodgeCooldown == 0 && !isShielded() && onGround() && SpellEffects.canAttack(this)
                    && !isInvulnerableTo(source) && random.nextFloat() < .14F && canStepBack(attacker)) {
                dodgeCooldown = 100;
                turn(attacker, 180);
                begin(Action.DODGE);
                playSound(SoundEvents.PLAYER_ATTACK_NODAMAGE, .8F, 1.45F);
                return false;
            }
        }
        float before = getHealth();
        boolean hit = super.hurt(source, amount);
        if (hit && !level().isClientSide && !dead && !isDyingSequence()) {
            if (!plain && getHealth() < floor()) setHealth(Math.min(before, floor()));
            if (getHealth() <= life(.01F)) startDefeat(source);
            else if (rewardParry) riposte((ServerLevel) level());
            else if (behind && isShielded()) crack();
        }
        return hit;
    }

    private Vec3 incomingDirection(DamageSource source, LivingEntity attacker) {
        if (source.getDirectEntity() instanceof Projectile projectile) {
            Vec3 incoming = flat(projectile.getDeltaMovement()).scale(-1).normalize();
            if (incoming.lengthSqr() > 0) return incoming;
        }
        return flat(attacker.position().subtract(position())).normalize();
    }

    private void riposte(ServerLevel level) {
        parryRewarded = true;
        begin(Action.RIPOSTE);
        addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, PARRY_RESISTANCE_TICKS));
        playSound(SoundEvents.SHIELD_BLOCK, 1, 1.35F);
        playSound(SoundEvents.ANVIL_LAND, .5F, 1.9F);
        Vec3 contact = position().add(aim.scale(.6)).add(0, 1.05, 0);
        level.sendParticles(ParticleTypes.CRIT, contact.x, contact.y, contact.z, 16, .19, .18, .19, .3);
    }

    /** A blow against Avalon from the front does nothing at all, and pushes back whoever gave it. */
    private void deflect(LivingEntity attacker, Vec3 way) {
        if (tickCount - deflected < 8) return;
        deflected = tickCount;
        playSound(SoundEvents.SHIELD_BLOCK, 1, 1.6F);
        playSound(SoundEvents.AMETHYST_BLOCK_HIT, 1.8F, .9F);
        ArcaneVisuals.saber(this, ArcaneVisuals.SaberEffect.DEFLECT, position().add(0, .9, 0).add(way.scale(1)), way.lengthSqr() < .5 ? aim : way, 0);
        if (attacker.distanceToSqr(this) < 16) {
            attacker.knockback(.45, -way.x, -way.z);
            attacker.hurtMarked = true;
        }
        if (attacker instanceof ServerPlayer player && tickCount - told > 100) {
            told = tickCount;
            announce(player, Component.empty(), Component.translatable("message.arcane_grimoires.saber.behind"));
        }
    }

    /** A blow from behind while Avalon covers her. */
    private void crack() {
        if (++cracks >= SHIELD_CRACKS) {
            shatter();
            return;
        }
        playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.4F, .8F + .15F * cracks);
    }

    @Override
    public void die(DamageSource source) {
        if (!(level() instanceof ServerLevel)) {
            super.die(source);
        } else if (!dead && !isRemoved() && !isDyingSequence()) {
            // Nobody skips a phase with one great blow.
            if (floor() > 0 && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) setHealth(floor());
            else startDefeat(source);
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

    // Her defeat.

    private void startDefeat(DamageSource source) {
        var attacker = source.getEntity();
        if (attacker == null && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) attacker = getKillCredit();
        if (attacker instanceof ServerPlayer player && challenges(player.getUUID())) defeatWinner = player.getUUID();
        defeatSource = source;
        setHealth(getHealth() > 0 ? Math.min(getHealth(), life(.01F)) : life(.01F));
        enterDefeat(0);
        playSound(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), 1.5F, .65F);
    }

    private void enterDefeat(int age) {
        entityData.set(PHASE, Math.max(2, phase()));
        entityData.set(SHIELD, false);
        entityData.set(ARMED, true);
        begin(Action.DEFEAT, false, age);
        gust = null;
        beamTicks = 0;
        setTarget(null);
        setNoAi(true);
        setDeltaMovement(Vec3.ZERO);
        setSpeed(0);
        hurtTime = 0;
        clearFire();
        removeAllEffects();
    }

    private void tickDefeat(ServerLevel level) {
        actionTick++;
        before = now;
        now = actionTick;
        SaberClip clip = Action.DEFEAT.clip();
        look(getYRot());
        move(MoverType.SELF, aim.scale(clip.ahead(now) - clip.ahead(before)).add(0, onGround() ? -.1 : -.5, 0));
        if (passes("rodilla")) {
            playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), 1.4F, .7F);
            dust(level, 10, .4);
        }
        if (now >= clip.ticks()) {
            var winner = defeatWinner == null ? null : level.getServer().getPlayerList().getPlayer(defeatWinner);
            var source = defeatSource != null ? defeatSource
                    : new DamageSource(damageSources().generic().typeHolder(), winner);
            if (winner != null) setLastHurtByPlayer(winner);
            setHealth(0);
            super.die(source);
            if (defeatWinner != null) SaberChallenge.rewardVictory(level, position(), defeatWinner, winner);
            remove(RemovalReason.KILLED);
        } else if (passes("disuelve")) {
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.12F, .96F);
        }
    }

    @Override
    public boolean killedEntity(ServerLevel level, LivingEntity victim) {
        if (victim instanceof ServerPlayer && !isDyingSequence()) {
            entityData.set(SHIELD, false);
            begin(Action.VICTORY);
        }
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
        tag.putInt("Phase", phase());
        tag.putBoolean("HasUsedExcalibur", released);
        tag.putInt("ShieldTicks", isShielded() ? shieldTicks : 0);
        tag.putInt("ShieldCracks", cracks);
        if (isDyingSequence()) {
            tag.putInt("DefeatAge", actionTick);
            if (defeatWinner != null) tag.putUUID("DefeatWinner", defeatWinner);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        challenger = tag.hasUUID("Challenger") ? tag.getUUID("Challenger") : null;
        released = tag.getBoolean("HasUsedExcalibur");
        entityData.set(PHASE, tag.contains("Phase") ? Mth.clamp(tag.getInt("Phase"), 1, 3) : 1);
        shieldTicks = tag.getInt("ShieldTicks");
        cracks = tag.getInt("ShieldCracks");
        entityData.set(SHIELD, phase() == 3 && shieldTicks > 0);
        if (tag.contains("DefeatAge") && getHealth() > 0) {
            defeatWinner = tag.hasUUID("DefeatWinner") ? tag.getUUID("DefeatWinner") : null;
            enterDefeat(Mth.clamp(tag.getInt("DefeatAge"), 0, Action.DEFEAT.clip().ticks() - 1));
        }
    }
}
