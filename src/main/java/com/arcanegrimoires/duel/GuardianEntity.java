package com.arcanegrimoires.duel;

import com.arcanegrimoires.duel.DuelCue.Shape;
import com.arcanegrimoires.duel.GuardianMoves.Move;
import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.magic.Weight;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** The guardian of a grimoire. It only fights whoever challenged it, and it leaves with the duel. */
public final class GuardianEntity extends Monster implements GeoEntity, Duelist {
    /** No blow takes more than this share of its health, so that no single technique ends the duel. */
    private static final float HARDEST_BLOW = .10F;
    private static final int LEAVE_AFTER = 300, REST = 14, LATE_REST = 7;
    private static final double LEASH = 48;
    /** A shell breaks after this much damage, and it lasts this long. */
    private static final float SHELL = 60;
    private static final int SHELL_TICKS = 110, SHELL_EVERY = 460, STAGGER_TICKS = 60;
    private static final float REBIRTH_AT = .25F, REWIND_AT = .35F, RECOVERY = .25F;
    private static final int SEED_TICKS = 170, SEEDS_EVERY = 520, REFLECTIONS = 3, REFLECTION_TICKS = 110, MOONS = 3, MOONS_EVERY = 440;
    private static final double SEED_REACH = 1.5;

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(GuardianEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(GuardianEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> SINCE = SynchedEntityData.defineId(GuardianEntity.class, EntityDataSerializers.LONG);
    /** What is left of its shell from 0 to 1, or the moons that still protect Magna. */
    private static final EntityDataAccessor<Float> SHIELD = SynchedEntityData.defineId(GuardianEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> REFLECTION = SynchedEntityData.defineId(GuardianEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> EXPOSED = SynchedEntityData.defineId(GuardianEntity.class, EntityDataSerializers.BOOLEAN);

    private record Seed(Vec3 at, int until) {}

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.NOTCHED_10);
    private final List<Seed> seeds = new ArrayList<>();
    private final List<GuardianEntity> reflections = new ArrayList<>();
    private final ArrayDeque<Vec3> trail = new ArrayDeque<>();
    DuelMagic magic;
    private UUID challenger;
    /** The body behind a reflection. */
    private GuardianEntity original;
    private Move move, lastMove;
    private int[] waits = new int[0];
    private List<Move> moves = List.of();
    private int moveTick, rest, away, blocked, exposed, brittle, blinkWait, trickWait = 200, reflectionTicks, reflectionsUsed;
    private int shellTicks, shellLength;
    private float shell;
    private boolean recovering, recovered, hinted;
    private Vec3 aim = new Vec3(0, 0, 1), spot = Vec3.ZERO, landing = Vec3.ZERO;
    private Vec3 glideFrom, glideTo;
    private int glideTick, glideTicks;
    private double glideHeight;
    private int defeatTick = -1;
    /** Client: the pose that its controller is playing. */
    private long shownSince = Long.MIN_VALUE;

    public GuardianEntity(EntityType<? extends GuardianEntity> type, Level level) {
        super(type, level);
        xpReward = 80;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 330).add(Attributes.ARMOR, 10).add(Attributes.ARMOR_TOUGHNESS, 4)
                .add(Attributes.MOVEMENT_SPEED, .3).add(Attributes.FOLLOW_RANGE, 40).add(Attributes.KNOCKBACK_RESISTANCE, .8)
                .add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.ATTACK_DAMAGE, 10);
    }

    /** Called before it joins the world. */
    void become(Guardian kind, ServerPlayer player) {
        entityData.set(KIND, kind.ordinal());
        challenger = player.getUUID();
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(kind.health);
        getAttribute(Attributes.ARMOR).setBaseValue(kind.armor);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(kind.speed);
        setHealth(kind.health);
        moves = GuardianMoves.of(kind);
        waits = new int[moves.size()];
        magic = new DuelMagic(this, kind, this::foe);
        spot = player.position();
        aim = flatAim(player.position().subtract(position()));
        bar.setName(kind.title().copy().withStyle(style -> style.withColor(kind.color())));
        bar.setColor(kind.bar);
        if (kind == Guardian.MAGNA) { entityData.set(SHIELD, (float) MOONS); }
        pose(Act.ENTER);
        rest = Act.ENTER.ticks;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(KIND, 0);
        builder.define(ACT, 0);
        builder.define(SINCE, 0L);
        builder.define(SHIELD, 0F);
        builder.define(REFLECTION, false);
        builder.define(EXPOSED, false);
    }

    public Guardian kind() { return Guardian.at(entityData.get(KIND)); }
    public Act act() { return Act.at(entityData.get(ACT)); }
    public float actAge(float partial) { return Math.max(0, level().getGameTime() - entityData.get(SINCE) + partial); }
    public float shield() { return entityData.get(SHIELD); }
    public boolean reflection() { return entityData.get(REFLECTION); }
    public boolean exposed() { return entityData.get(EXPOSED); }
    public boolean challenges(UUID player) { return player.equals(challenger); }

    private boolean foe(LivingEntity living) {
        return living instanceof ServerPlayer player && challenges(player.getUUID()) && player.isAlive() && !player.isSpectator() && !player.isCreative();
    }

    private ServerPlayer challenger() {
        return challenger != null && level().getPlayerByUUID(challenger) instanceof ServerPlayer player && foe(player) ? player : null;
    }

    // ---------- what the moves use ----------

    void pose(Act act) {
        entityData.set(ACT, act.ordinal());
        // Two poses may start on the same tick: the clip has to notice the second one.
        long now = level().getGameTime();
        entityData.set(SINCE, entityData.get(SINCE) == now ? now + 1 : now);
    }

    Vec3 aim() { return aim; }
    Vec3 spot() { return spot; }
    Vec3 landing() { return landing; }
    Vec3 ahead(double distance) { return position().add(aim.scale(distance)); }
    double gap() { return DuelMagic.flat(position(), spot); }
    boolean weakened() { return getHealth() < getMaxHealth() * .5F; }
    float wobble(float width) { return (random.nextFloat() - .5F) * width; }
    void turn() { face(spot); }
    void expose(int ticks) { exposed = Math.max(exposed, ticks); entityData.set(EXPOSED, true); }
    void brittle(int ticks) { brittle = ticks; hint(); }
    Vec3 pastSpot() { return trail.isEmpty() ? spot : trail.peekFirst(); }

    /** The hand that casts, high enough to clear its own feet. */
    Vec3 hand() { return position().add(0, getBbHeight() * .78, 0).add(aim.scale(.7)); }

    Vec3 toTarget() {
        LivingEntity target = getTarget();
        return target == null ? aim : target.getBoundingBox().getCenter().subtract(hand()).normalize();
    }

    Vec3 scatter(Vec3 middle, double near, double far) {
        double angle = random.nextDouble() * Math.TAU, distance = near + random.nextDouble() * (far - near);
        return middle.add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
    }

    void volley(int count, double spread, double speed, double turn, float damage) {
        magic.fan(hand(), toTarget(), count, spread, speed, turn, damage, getTarget());
    }

    void leap(Vec3 at, int ticks, double height) {
        Vec3 room = magic.standing(this, at);
        landing = room == null ? position() : room;
        glide(landing, ticks, height);
        playSound(magic.voice(), 1.4F, .8F);
    }

    /** Announces the cut and then goes through it. */
    void dash(double length, int delay, int ticks, double halfWidth, float damage) {
        Vec3 from = position(), axis = aim;
        magic.line(from, from.add(axis.scale(length)), halfWidth, delay, damage);
        magic.after(delay - 1, () -> {
            for (double reach = length; reach > 1; reach -= 1) {
                Vec3 at = magic.standing(this, from.add(axis.scale(reach)));
                if (at != null && clear(from, at)) { glide(at, ticks, 0); break; }
            }
            playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 1.3F);
        });
    }

    private boolean clear(Vec3 from, Vec3 to) {
        return magic.level.clip(new net.minecraft.world.level.ClipContext(from.add(0, 1.2, 0), to.add(0, 1.2, 0),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    private void glide(Vec3 to, int ticks, double height) {
        glideFrom = position();
        glideTo = to;
        glideTicks = Math.max(1, ticks);
        glideTick = 0;
        glideHeight = height;
    }

    boolean blinkBehind(double distance) {
        LivingEntity target = getTarget();
        if (target == null) { return false; }
        Vec3 back = Vec3.directionFromRotation(0, target.getYRot()).scale(-distance);
        return magic.blink(this, target.position().add(back)) || magic.blink(this, target.position().subtract(back));
    }

    // ---------- the duel ----------

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || !isAlive()) { return; }
        if (magic == null) { discard(); return; }           // Not born from a challenge.
        if (defeatTick >= 0) { fall(level); return; }
        if (reflection()) { reflect(); return; }
        bar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
        ServerPlayer player = challenger();
        if (act() == Act.BOW) {
            if (actAge(0) >= Act.BOW.ticks) { magic.cue(Shape.BLINK, position(), position(), 1, 0, 0, 14); discard(); }
            return;
        }
        if (player == null || distanceToSqr(player) > LEASH * LEASH) {
            setTarget(null);
            if (++away >= LEAVE_AFTER) { leave("left"); }
            return;
        }
        away = 0;
        setTarget(player);
        if (glideTo != null && Weight.grounds(this)) { land(); }
        if (glideTo != null) { advanceGlide(); }
        if (isNoAi() || !SpellEffects.canAttack(this)) { return; }
        spot = player.position();
        trail.addLast(magic.ground(spot));
        while (trail.size() > 24) { trail.removeFirst(); }
        timers();
        trick(level, player);
        if (act() == Act.STAGGER || act() == Act.ENTER) {
            getNavigation().stop();
            holdFacing();
            if (--rest <= 0) { pose(Act.IDLE); rest = 6; }
            return;
        }
        if (recovering || reflectionTicks > 0) { getNavigation().stop(); turn(); return; }
        if (move != null) { advanceMove(); return; }
        if (rest > 0) { rest--; }
        else if (choose(player)) { return; }
        stroll(player);
    }

    private void timers() {
        for (int i = 0; i < waits.length; i++) { if (waits[i] > 0) { waits[i]--; } }
        if (brittle > 0) { brittle--; }
        if (blinkWait > 0) { blinkWait--; }
        if (exposed > 0 && --exposed == 0) { entityData.set(EXPOSED, false); }
    }

    private boolean choose(ServerPlayer player) {
        double distance = distanceTo(player);
        boolean sees = hasLineOfSight(player);
        blocked = sees && distance < 24 ? 0 : blocked + 1;
        if (blocked > 50) {                                    // Hidden or out of reach: it comes in person.
            blocked = 0;
            Vec3 near = scatter(player.position(), 3, 5);
            if (!magic.blink(this, near)) { blinkBehind(3); }
            rest = 10;
            return true;
        }
        if (!sees) { return false; }
        double best = 0;
        int chosen = -1;
        for (int i = 0; i < moves.size(); i++) {
            Move each = moves.get(i);
            if (waits[i] > 0 || each.late() && !weakened() || distance < each.near() || distance > each.far()) { continue; }
            // Up on a pillar, only what flies is of any use.
            double weight = random.nextDouble() + (each.late() ? .5 : 0) + (each == lastMove ? -.7 : 0) + 1;
            if (weight > best) { best = weight; chosen = i; }
        }
        if (player.getY() > getY() + 4.5 && tickCount % 40 < 2) { chosen = -1; pose(Act.CAST); volley(3, .2, 1, .06, 8); rest = 24; return true; }
        if (chosen < 0) { return false; }
        lastMove = move = moves.get(chosen);
        waits[chosen] = move.again();
        moveTick = 0;
        turn();
        getNavigation().stop();
        pose(move.act());
        return true;
    }

    private void advanceMove() {
        getNavigation().stop();
        if (moveTick <= move.lock() && glideTo == null) { turn(); }
        holdFacing();
        move.play().at(this, moveTick);
        if (move == null) { return; }                       // Something interrupted it.
        if (++moveTick >= move.ticks()) {
            move = null;
            pose(Act.IDLE);
            rest = weakened() ? LATE_REST : REST;
        }
    }

    /** Whatever it had already announced is lost with it. */
    private void interrupt(int stagger) {
        move = null;
        magic.hush();
        glideTo = null;
        setNoGravity(false);
        brittle = 0;
        rest = stagger;
        pose(Act.STAGGER);
        expose(stagger);
        playSound(SoundEvents.SHIELD_BREAK, 1.4F, .7F);
    }

    /** Between moves it keeps its distance and circles, instead of waiting still. */
    private void stroll(ServerPlayer player) {
        if (act() != Act.IDLE) { pose(Act.IDLE); }
        getLookControl().setLookAt(player, 30, 30);
        if (tickCount % 8 != 0) { return; }
        double reach = kind().reach, distance = gap();
        if (distance > reach + 1.5) { getNavigation().moveTo(player, 1.15); return; }
        double side = (getId() + tickCount / 90) % 2 == 0 ? .5 : -.5;
        Vec3 from = position().subtract(spot).multiply(1, 0, 1).normalize().yRot((float) side);
        Vec3 to = spot.add(from.scale(Math.max(reach, 2)));
        getNavigation().moveTo(to.x, to.y, to.z, distance < reach - 2 ? 1.1 : .75);
    }

    /** Under that much gravity no jump gets anywhere. */
    private void land() {
        glideTo = null;
        setNoGravity(false);
    }

    private void advanceGlide() {
        float t = ++glideTick / (float) glideTicks;
        Vec3 at = glideFrom.lerp(glideTo, t).add(0, 4 * glideHeight * t * (1 - t), 0);
        setDeltaMovement(Vec3.ZERO);
        setNoGravity(true);
        setPos(at);
        resetFallDistance();
        if (glideTick >= glideTicks) { glideTo = null; setNoGravity(false); }
    }

    private void face(Vec3 at) {
        aim = flatAim(at.subtract(position()));
        holdFacing();
    }

    private Vec3 flatAim(Vec3 way) {
        Vec3 flat = way.multiply(1, 0, 1);
        return flat.lengthSqr() < .01 ? aim : flat.normalize();
    }

    private void holdFacing() {
        float yaw = (float) Math.toDegrees(Mth.atan2(-aim.x, aim.z));
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    // ---------- the trick of each one ----------

    private void trick(ServerLevel level, ServerPlayer player) {
        if (shellTicks > 0) { holdShell(); }
        if (trickWait > 0) { trickWait--; }
        boolean free = act() != Act.ENTER && act() != Act.STAGGER && !recovering;
        switch (kind()) {
            case IGNAR -> { if (!recovered && free && getHealth() <= getMaxHealth() * REBIRTH_AT) { recover(); } }
            case EON -> { if (!recovered && free && getHealth() <= getMaxHealth() * REWIND_AT) { recover(); } }
            case NEREA -> { if (trickWait == 0 && free) { trickWait = SHELL_EVERY; raiseShell(SHELL_TICKS + 40); hint(); } }
            case SYLVARA -> tendSeeds(level, player, free);
            case UMBRA -> {
                if (reflectionTicks > 0) { holdReflections(); }
                else if (free && move == null && reflectionsUsed < 2 && getHealth() <= getMaxHealth() * (reflectionsUsed == 0 ? .65F : .35F)) { split(level, player); }
            }
            case MAGNA -> {
                if (shield() < 1 && trickWait == 0 && free) {
                    entityData.set(SHIELD, (float) MOONS);
                    playSound(SoundEvents.BEACON_POWER_SELECT, 1.2F, .7F);
                }
            }
            case HIELA -> { if (gap() < 5 && tickCount % 10 == 0 && player.canFreeze()) { player.setTicksFrozen(Math.min(130, player.getTicksFrozen() + 24)); } }
            default -> { }
        }
    }

    private void raiseShell(int ticks) {
        shell = SHELL;
        shellTicks = shellLength = ticks;
        entityData.set(SHIELD, 1F);
        bar.setColor(BossEvent.BossBarColor.WHITE);
        playSound(kind() == Guardian.NEREA ? SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE : SoundEvents.BEACON_ACTIVATE, 1.6F, .8F);
    }

    /** Close to defeat, it stops fighting to mend itself. Breaking the shell in time prevents it. */
    private void recover() {
        recovered = recovering = true;
        move = null;
        glideTo = null;
        setNoGravity(false);
        pose(Act.CHANNEL);
        raiseShell(SHELL_TICKS);
        hint();
    }

    private void holdShell() {
        shellTicks--;
        if (recovering && kind() == Guardian.IGNAR) { setHealth(getHealth() + getMaxHealth() * RECOVERY / shellLength); }
        if (shellTicks > 0) { return; }
        dropShell();
        if (recovering) {
            recovering = false;
            if (kind() == Guardian.EON) { setHealth(getHealth() + getMaxHealth() * RECOVERY); }
            magic.wave(position(), 8, 6, 8);
            pose(Act.IDLE);
            rest = 10;
        } else {
            setHealth(getHealth() + getMaxHealth() * .08F);
        }
        playSound(SoundEvents.TOTEM_USE, .7F, 1.2F);
    }

    private void dropShell() {
        shell = 0;
        shellTicks = 0;
        entityData.set(SHIELD, 0F);
        bar.setColor(kind().bar);
    }

    private void breakShell() {
        dropShell();
        recovering = false;
        magic.shatter(position().add(0, 1.2, 0), 2);
        interrupt(STAGGER_TICKS);
    }

    private void tendSeeds(ServerLevel level, ServerPlayer player, boolean free) {
        if (trickWait == 0 && free && seeds.isEmpty()) {
            trickWait = SEEDS_EVERY;
            double first = random.nextDouble() * Math.TAU;
            for (int i = 0; i < 3; i++) {
                double angle = first + Math.TAU * i / 3;
                Vec3 at = magic.ground(position().add(Math.cos(angle) * 8, 0, Math.sin(angle) * 8));
                seeds.add(new Seed(at, tickCount + SEED_TICKS));
                magic.cue(Shape.SEED, at, at, SEED_REACH, 0, 0, SEED_TICKS);
            }
            playSound(SoundEvents.AZALEA_LEAVES_PLACE, 1.6F, .6F);
            hint();
        }
        seeds.removeIf(seed -> {
            if (player.position().distanceTo(seed.at) < SEED_REACH + .3) {
                magic.shatter(seed.at.add(0, .5, 0), 1.4);
                return true;
            }
            if (tickCount < seed.until) { return false; }
            setHealth(getHealth() + getMaxHealth() * .06F);
            magic.cue(Shape.LINE, seed.at, position(), .25, 0, 0, 12);
            playSound(SoundEvents.TOTEM_USE, .5F, 1.4F);
            return true;
        });
    }

    /** Umbra hides among mirrored copies of herself. */
    private void split(ServerLevel level, ServerPlayer player) {
        reflectionsUsed++;
        reflectionTicks = REFLECTION_TICKS;
        double first = random.nextDouble() * Math.TAU;
        int mine = random.nextInt(REFLECTIONS + 1);
        for (int i = 0; i <= REFLECTIONS; i++) {
            double angle = first + Math.TAU * i / (REFLECTIONS + 1);
            Vec3 at = player.position().add(Math.cos(angle) * 6, 0, Math.sin(angle) * 6);
            if (i == mine) { magic.blink(this, at); continue; }
            var copy = new GuardianEntity(com.arcanegrimoires.ArcaneEntities.GUARDIAN, level);
            copy.become(kind(), player);
            copy.entityData.set(REFLECTION, true);
            copy.original = this;
            copy.moveTo(getX(), getY(), getZ(), getYRot(), 0);
            if (!copy.magic.blink(copy, at)) { continue; }
            copy.face(player.position());
            copy.pose(Act.CHANNEL);
            level.addFreshEntity(copy);
            reflections.add(copy);
        }
        turn();
        pose(Act.CHANNEL);
        playSound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.6F, .7F);
        hint();
    }

    private void holdReflections() {
        if (--reflectionTicks > 0) { return; }
        // Nobody found her: all of them throw at once.
        for (GuardianEntity copy : reflections) {
            if (!copy.isRemoved()) { copy.magic.line(copy.position(), copy.position().add(copy.flatAim(spot.subtract(copy.position())).scale(13)), .9, 16, 12); }
        }
        magic.line(position(), ahead(13), .9, 16, 12);
        pose(Act.THRUST);
        magic.after(24, this::dismiss);
        rest = 30;
    }

    private void dismiss() {
        for (GuardianEntity copy : reflections) {
            if (!copy.isRemoved()) { copy.magic.shatter(copy.position().add(0, 1.2, 0), 1.2); copy.discard(); }
        }
        reflections.clear();
        reflectionTicks = 0;
    }

    private void reflect() {
        ServerPlayer player = challenger();
        if (player == null || original == null || original.isRemoved() || !original.isAlive() || original.act() == Act.DEFEAT) { discard(); return; }
        face(player.position());
        setDeltaMovement(getDeltaMovement().multiply(0, 1, 0));
    }

    // ---------- blows ----------

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return super.isInvulnerableTo(source) || !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && source.getEntity() == null
                && (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING) || source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.LAVA)
                || source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.CAMPFIRE) || source.is(DamageTypes.HOT_FLOOR) || source.is(DamageTypes.CACTUS)
                || source.is(DamageTypes.CRAMMING) || source.is(DamageTypes.FREEZE) || source.is(DamageTypes.SWEET_BERRY_BUSH) || source.is(DamageTypes.LIGHTNING_BOLT)
                || kind() == Guardian.IGNAR && source.is(DamageTypeTags.IS_FIRE));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) { return super.hurt(source, amount); }
        if (magic == null || defeatTick >= 0 || act() == Act.ENTER || act() == Act.BOW || isInvulnerableTo(source) || amount <= 0) { return false; }
        var attacker = source.getEntity();
        if (attacker != null && !challenges(attacker.getUUID())) { return false; }
        if (reflection()) {
            if (attacker == null) { return false; }
            magic.shatter(position().add(0, 1.2, 0), 1.4);
            // The body casts the blow, because this one is about to be gone.
            original.magic.circle(position(), 2.6, 8, 7);
            discard();
            return true;
        }
        if (reflectionTicks > 0 && attacker != null) { dismiss(); interrupt(STAGGER_TICKS); }
        if (kind() == Guardian.CEFIRA && source.getDirectEntity() instanceof Projectile && act() != Act.STAGGER) {
            playSound(SoundEvents.BREEZE_DEFLECT, 1, 1.1F);
            hint();
            return false;
        }
        if (kind() == Guardian.MAGNA && shield() >= 1 && attacker != null) {
            if (invulnerableTime > 10) { return false; }
            invulnerableTime = 20;
            entityData.set(SHIELD, shield() - 1);
            hint();
            magic.shatter(position().add(0, 1.5, 0), 1.2);
            if (shield() < 1) { trickWait = MOONS_EVERY; interrupt(STAGGER_TICKS - 15); }
            return true;
        }
        if (shell > 0) {
            if (invulnerableTime > 10 && amount <= lastHurt) { return false; }
            invulnerableTime = 20;
            lastHurt = amount;
            shell -= Math.min(amount, SHELL * .5F);
            entityData.set(SHIELD, Math.max(.05F, shell / SHELL));
            playSound(SoundEvents.AMETHYST_BLOCK_HIT, 1.4F, 1.4F - shell / SHELL * .6F);
            if (shell <= 0) { breakShell(); }
            return true;
        }
        if (brittle > 0 && attacker != null && attacker == source.getDirectEntity() && distanceTo(attacker) < 6) {
            interrupt(STAGGER_TICKS);
            magic.cue(Shape.CIRCLE, position(), position(), 2, 0, 0, 14);
            playSound(magic.landing(), 1.6F, 1);
            amount += 14;
        }
        if (exposed > 0) { amount *= 1.5F; }
        else if (kind() == Guardian.TECTUS) { amount *= .5F; hint(); }
        boolean hit = super.hurt(source, amount);
        if (hit && kind() == Guardian.ASTRAEL && blinkWait == 0 && attacker != null && distanceTo(attacker) < 5 && act() != Act.STAGGER && act() != Act.CHANNEL && !isDeadOrDying()) {
            blinkWait = 110;
            Vec3 from = position();
            if (magic.blink(this, scatter(spot, 9, 12))) { magic.circle(from, 2.8, 16, 10); hint(); }
        }
        return hit;
    }

    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        super.actuallyHurt(source, source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) ? amount : Math.min(amount, blowLimit()));
    }

    /** Before armor, so the real wound is always a little smaller. */
    private float blowLimit() { return getMaxHealth() * HARDEST_BLOW * 1.4F; }

    @Override
    public void die(DamageSource source) {
        if (!(level() instanceof ServerLevel) || magic == null || reflection() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) { super.die(source); return; }
        if (defeatTick >= 0) { return; }
        defeatTick = 0;
        dismiss();
        dropShell();
        seeds.clear();
        move = null;
        glideTo = null;
        setNoGravity(false);
        setHealth(1);
        setNoAi(true);
        setDeltaMovement(Vec3.ZERO);
        clearFire();
        removeAllEffects();
        exposed = 0;
        entityData.set(EXPOSED, false);
        pose(Act.DEFEAT);
        bar.setProgress(0);
        say("defeat");
        playSound(SoundEvents.BEACON_DEACTIVATE, 1.6F, .7F);
    }

    private void fall(ServerLevel level) {
        if (++defeatTick < Act.DEFEAT.ticks) { return; }
        ServerPlayer winner = level.getServer().getPlayerList().getPlayer(challenger);
        Duels.won(level, position(), kind(), challenger, winner);
        net.minecraft.world.entity.ExperienceOrb.award(level, position(), xpReward);
        remove(RemovalReason.KILLED);
    }

    @Override
    public boolean killedEntity(ServerLevel level, LivingEntity victim) {
        if (challenges(victim.getUUID())) { leave("victory"); }
        return super.killedEntity(level, victim);
    }

    /** Ends the duel without a reward. */
    private void leave(String line) {
        if (act() == Act.BOW || defeatTick >= 0 || magic == null) { return; }
        dismiss();
        dropShell();
        seeds.clear();
        move = null;
        glideTo = null;
        setNoGravity(false);
        getNavigation().stop();
        say(line);
        pose(Act.BOW);
    }

    /** It explains its trick the first time that the challenger runs into it. */
    void hint() {
        if (hinted) { return; }
        hinted = true;
        say("trick");
    }

    void say(String line) {
        if (level().getServer() == null || !(level().getServer().getPlayerList().getPlayer(challenger) instanceof ServerPlayer player)) { return; }
        String key = line.equals("left") ? "message.arcane_grimoires.duel.left" : "guardian.arcane_grimoires." + kind().id + "." + line;
        Component name = kind().shortName().copy().withStyle(style -> style.withColor(kind().color()));
        player.sendSystemMessage(line.equals("left") ? Component.translatable(key, name).withStyle(ChatFormatting.GRAY)
                : Component.empty().append(name).append(Component.literal(": ").withStyle(ChatFormatting.GRAY)).append(Component.translatable(key).withStyle(ChatFormatting.ITALIC)));
    }

    // ---------- body ----------

    @Override public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (!reflection()) { bar.addPlayer(player); }
    }
    @Override public void stopSeenByPlayer(ServerPlayer player) { super.stopSeenByPlayer(player); bar.removePlayer(player); }

    @Override
    public void remove(RemovalReason reason) {
        bar.removeAllPlayers();
        if (!level().isClientSide()) { reflections.forEach(Entity::discard); }
        super.remove(reason);
    }

    @Override protected boolean shouldDespawnInPeaceful() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity other) {}
    @Override public boolean canBeLeashed() { return false; }
    @Override protected boolean canRide(Entity vehicle) { return false; }
    @Override public boolean canChangeDimensions(Level from, Level to) { return false; }
    @Override protected Component getTypeName() { return kind().shortName(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) {
        return switch (kind()) {
            case TECTUS -> SoundEvents.IRON_GOLEM_HURT;
            case HIELA -> SoundEvents.GLASS_HIT;
            case NEREA -> SoundEvents.DROWNED_HURT_WATER;
            case SYLVARA -> SoundEvents.CHERRY_WOOD_HIT;
            default -> SoundEvents.PLAYER_ATTACK_WEAK;
        };
    }
    @Override protected SoundEvent getDeathSound() { return null; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 4, state -> {
            Act act = act();
            var controller = state.getController();
            if (act == Act.IDLE) {
                shownSince = Long.MIN_VALUE;
                return state.setAndContinue(state.isMoving() ? kind().floats ? GLIDE : WALK : IDLE_CLIP);
            }
            long since = entityData.get(SINCE);
            if (since != shownSince) {
                shownSince = since;
                controller.forceAnimationReset();
            }
            return state.setAndContinue(CLIPS[act.ordinal()]);
        }));
        controllers.add(new AnimationController<>(this, "aura", 0, state -> state.setAndContinue(AURA)));
    }

    private static final String CLIP = "animation.guardian.";
    private static final RawAnimation IDLE_CLIP = RawAnimation.begin().thenLoop(CLIP + "idle"), WALK = RawAnimation.begin().thenLoop(CLIP + "walk"),
            GLIDE = RawAnimation.begin().thenLoop(CLIP + "glide"), AURA = RawAnimation.begin().thenLoop(CLIP + "aura");
    private static final RawAnimation[] CLIPS = java.util.Arrays.stream(Act.values()).map(act -> act.loops()
            ? RawAnimation.begin().thenLoop(CLIP + act.clip) : RawAnimation.begin().thenPlayAndHold(CLIP + act.clip)).toArray(RawAnimation[]::new);

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }
}
