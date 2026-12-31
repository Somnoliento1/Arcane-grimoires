package com.arcanegrimoires.duel;

import com.arcanegrimoires.duel.DuelCue.Shape;
import com.arcanegrimoires.duel.HeraldMoves.Move;
import com.arcanegrimoires.magic.SpellEffects;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.tags.BlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.ChatFormatting;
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
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * The Herald of the Rupture, the last boss: it fights everyone inside its circle. Between its three phases it opens cracks
 * that have to be closed by standing on them. It drifts through walls, so no terrain can hold it.
 */
public final class HeraldEntity extends Monster implements GeoEntity, Duelist {
    static final float HEALTH = 900;
    /** No blow takes more than this share of its health. */
    private static final float HARDEST_BLOW = .05F;
    /** What each companion takes off the damage it receives: its health cannot grow past the limit of the game. */
    private static final float PER_COMPANION = .5F;
    static final int ARRIVAL = 50;
    private static final int REST = 16, LATE_REST = 8, LEAVE_AFTER = 400;
    static final int TRIAL_TICKS = 280;
    private static final int STAGGER_TICKS = 110;
    static final int SEAM_HOLD = 24;
    static final double SEAM_REACH = 1.8, SEAM_DISTANCE = 9;
    private static final float SEAM_BLOW = 6, SEAM_CURE = .04F;
    /** Nets, frosts and stuns hold it for this long, and then not again for a while. */
    private static final int HELD_TICKS = 30, HELD_GRACE = 200;
    private static final SpellEffects.Mark[] BONDS = {SpellEffects.Mark.FROZEN, SpellEffects.Mark.DAZED, SpellEffects.Mark.MAGMA_STUN, SpellEffects.Mark.NETTED, SpellEffects.Mark.ROOT_GRIP};

    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(HeraldEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> SINCE = SynchedEntityData.defineId(HeraldEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(HeraldEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> HOME = SynchedEntityData.defineId(HeraldEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Boolean> EXPOSED = SynchedEntityData.defineId(HeraldEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> TRIAL = SynchedEntityData.defineId(HeraldEntity.class, EntityDataSerializers.BOOLEAN);
    /** How closed each crack is, from 0 to 15, four bits for each. */
    private static final EntityDataAccessor<Integer> SEAMS = SynchedEntityData.defineId(HeraldEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bar = (ServerBossEvent) new ServerBossEvent(Component.translatable("entity.arcane_grimoires.rupture_herald")
            .withStyle(style -> style.withColor(COLOR)), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS).setDarkenScreen(true);
    public static final int COLOR = 0xD9CCFF;

    DuelMagic magic;
    private final Map<Guardian, DuelMagic> echoes = new EnumMap<>(Guardian.class);
    private final int[] waits = new int[HeraldMoves.ALL.size()];
    private Move move, lastMove;
    private int moveTick, rest, away, held, exposed, arrival;
    private Vec3 aim = new Vec3(0, 0, 1), spot = Vec3.ZERO, landing = Vec3.ZERO, home;
    private Vec3 glideFrom, glideTo;
    private int glideTick, glideTicks;
    private double glideHeight;
    private final Vec3[] sides = new Vec3[3];
    private final List<Vec3> seams = new ArrayList<>();
    private int[] closing = new int[0];
    private int trialTick;
    private int defeatTick = -1;
    private DamageSource lastBlow;
    private boolean proclaimed, halvesTold, edgeTold;
    /** Client: the pose that its controller is playing, and how far apart its halves are drawn. */
    private long shownSince = Long.MIN_VALUE;
    public float split, splitBefore;

    public HeraldEntity(EntityType<? extends HeraldEntity> type, Level level) {
        super(type, level);
        xpReward = 600;
        noPhysics = true;
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, HEALTH).add(Attributes.ARMOR, 10).add(Attributes.ARMOR_TOUGHNESS, 4)
                .add(Attributes.MOVEMENT_SPEED, .3).add(Attributes.FOLLOW_RANGE, 48).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.ATTACK_DAMAGE, 12);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACT, 0);
        builder.define(SINCE, 0L);
        builder.define(PHASE, 1);
        builder.define(HOME, new Vector3f());
        builder.define(EXPOSED, false);
        builder.define(TRIAL, false);
        builder.define(SEAMS, 0);
    }

    @Override public Act act() { return Act.at(entityData.get(ACT)); }
    @Override public float actAge(float partial) { return Math.max(0, level().getGameTime() - entityData.get(SINCE) + partial); }
    public int phase() { return entityData.get(PHASE); }
    public boolean exposed() { return entityData.get(EXPOSED); }
    /** Nothing hurts it while its cracks are open. */
    public boolean onTrial() { return entityData.get(TRIAL); }
    public float closed(int seam) { return (entityData.get(SEAMS) >> seam * 4 & 15) / 15F; }
    public Vec3 home() { return home != null ? home : new Vec3(entityData.get(HOME)); }

    // ---------- arrival and rest ----------

    /** The world cracks open first, and the Herald comes out of it. Called before it joins the world. */
    void arrive() {
        arrival = ARRIVAL;
        setInvisible(true);
        bar.setProgress(0);
    }

    /** Potions have no say here: it is hidden only while its rift opens. Without this, its first tick would reveal it. */
    @Override protected void updateInvisibilityStatus() {}

    /** Both a new one and one that comes back with its chunk find their bearings here. */
    private void awaken(ServerLevel level) {
        magic = new DuelMagic(this, null, this::foe);
        if (home == null) { home = magic.ground(position()); }
        entityData.set(HOME, home.toVector3f());
        aim = Vec3.directionFromRotation(0, getYRot());
        if (arrival > 0) {
            magic.cue(Shape.GATE, home.add(0, 3.2, 0), aim, 4.6, 0, 0, ARRIVAL + 40);
            magic.sound(SoundEvents.END_PORTAL_SPAWN, home, 2, .6F);
            magic.sound(SoundEvents.WARDEN_HEARTBEAT, home, 3, .5F);
        } else {
            setInvisible(false);
            rest = 40;
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Phase", phase());
        if (home != null) {
            tag.putDouble("HomeX", home.x);
            tag.putDouble("HomeY", home.y);
            tag.putDouble("HomeZ", home.z);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Phase")) { entityData.set(PHASE, Mth.clamp(tag.getInt("Phase"), 1, 3)); }
        if (tag.contains("HomeX")) { home = new Vec3(tag.getDouble("HomeX"), tag.getDouble("HomeY"), tag.getDouble("HomeZ")); }
    }

    private boolean foe(LivingEntity living) {
        return living instanceof ServerPlayer player && player.isAlive() && !player.isSpectator() && !player.isCreative()
                && DuelMagic.flat(player.position(), home) < HeraldMoves.ARENA * 2 && Math.abs(player.getY() - home.y) < 40;
    }

    /** Everyone it is fighting, the closest first. */
    List<ServerPlayer> foes() {
        return ((ServerLevel) level()).getPlayers(this::foe).stream().sorted(java.util.Comparator.comparingDouble(this::distanceToSqr)).toList();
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
    Vec3 hand() { return position().add(0, 3.4, 0).add(aim.scale(1.4)); }
    void turn() { face(spot); }

    void leap(Vec3 at, int ticks, double height) {
        landing = magic.ground(at);
        glide(landing, ticks, height);
        playSound(magic.voice(), 2, .7F);
    }

    void blinkBehind(double distance) {
        LivingEntity target = getTarget();
        if (target == null) { return; }
        appear(target.position().add(Vec3.directionFromRotation(0, target.getYRot()).scale(-distance)));
    }

    void returnHome() { if (DuelMagic.flat(position(), home) > 1.5) { appear(home); } }

    /** Steps through a crack. Walls do not matter to it. */
    private void appear(Vec3 at) {
        Vec3 to = magic.ground(at);
        magic.cue(Shape.BLINK, position(), to, 1, 0, 0, 14);
        teleportTo(to.x, to.y, to.z);
        magic.sound(SoundEvents.ENDERMAN_TELEPORT, to, 1.6F, .6F);
    }

    /** Chooses the line that splits the circle: whoever it is looking at has to move first. */
    void divide() {
        Vec3 way = flatAim(spot.subtract(home)).yRot((random.nextFloat() - .5F) * 1.2F);
        sides[0] = way;
        sides[1] = way.scale(-1);
        sides[2] = way.yRot((float) (random.nextBoolean() ? Math.PI / 2 : -Math.PI / 2));
    }

    Vec3 side(int index) { return sides[index]; }

    DuelMagic echo(ServerPlayer foe) {
        Guardian guardian = HeraldMoves.echoOf(foe);
        return guardian == null ? magic : echoes.computeIfAbsent(guardian, kind -> new DuelMagic(this, kind, this::foe));
    }

    void proclaim() {
        playSound(SoundEvents.EVOKER_PREPARE_ATTACK, 2, .6F);
        if (!proclaimed) { proclaimed = true; say("proclaim"); }
    }

    /** The first time that something needs an explanation. */
    void warn(String line) {
        if (line.equals("halves") ? halvesTold : edgeTold) { return; }
        if (line.equals("halves")) { halvesTold = true; } else { edgeTold = true; }
        say(line);
    }

    // ---------- the fight ----------

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            splitBefore = split;
            float wanted = act() == Act.DEFEAT ? 1.8F : phase() - 1 + (onTrial() ? .6F : 0);
            split += (wanted - split) * .08F;
            return;
        }
        if (!(level() instanceof ServerLevel level) || !isAlive()) { return; }
        if (magic == null) { awaken(level); }
        setDeltaMovement(Vec3.ZERO);
        if (defeatTick >= 0) { fall(); return; }
        if (arrival > 0) { emerge(); return; }
        if (act() == Act.BOW) {
            if (actAge(0) >= Act.BOW.ticks) { discard(); }
            return;
        }
        bar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
        List<ServerPlayer> foes = foes();
        if (foes.isEmpty()) {
            setTarget(null);
            // Whoever comes back finds a new attack, never half of one, and the cracks do not wait.
            if (onTrial()) { holdTrial(foes); }
            else if (move != null || act() != Act.IDLE && act() != Act.ENTER) { rest(); }
            settle();
            if (++away >= LEAVE_AFTER) { leave(); }
            return;
        }
        away = 0;
        if (bound() || isNoAi()) { return; }
        if (!(getTarget() instanceof ServerPlayer player) || !foe(player)) { setTarget(foes.get(random.nextInt(foes.size()))); }
        spot = getTarget().position();
        for (int i = 0; i < waits.length; i++) { if (waits[i] > 0) { waits[i]--; } }
        if (exposed > 0 && --exposed == 0) { entityData.set(EXPOSED, false); }
        if (glideTo != null) { advanceGlide(); }
        if (tickCount % Math.max(18, (int) (56 * getHealth() / getMaxHealth())) == 0) { playSound(SoundEvents.WARDEN_HEARTBEAT, 1.6F, .7F); }

        if (act() == Act.STAGGER || act() == Act.ENTER) {
            settle();
            holdFacing();
            if (--rest <= 0) { pose(Act.IDLE); rest = 8; }
            return;
        }
        if (onTrial()) { holdTrial(foes); return; }
        if (phase() < 3 && getHealth() <= getMaxHealth() * (3 - phase()) / 3F) { openTrial(foes); return; }
        if (move != null) { advanceMove(); return; }
        if (rest > 0) { rest--; }
        else if (choose(foes)) { return; }
        drift();
    }

    private void emerge() {
        arrival--;
        bar.setProgress(1 - arrival / (float) ARRIVAL);
        if (arrival % 14 == 0) { playSound(SoundEvents.WARDEN_HEARTBEAT, 3, .5F + .3F * (1 - arrival / (float) ARRIVAL)); }
        if (arrival > 0) { return; }
        setInvisible(false);
        pose(Act.ENTER);
        rest = Act.ENTER.ticks;
        playSound(SoundEvents.WITHER_SPAWN, 1.4F, .6F);
        say("enter");
        for (ServerPlayer player : foes()) {
            player.connection.send(new ClientboundSetTitlesAnimationPacket(8, 50, 16));
            player.connection.send(new ClientboundSetSubtitleTextPacket(line("subtitle").withStyle(ChatFormatting.GRAY)));
            player.connection.send(new ClientboundSetTitleTextPacket(getTypeName().copy().withStyle(style -> style.withColor(COLOR))));
        }
    }

    /** Holds still while something binds it, but not for long and not twice in a row. */
    private boolean bound() {
        if (held < 0) {
            held++;
            loosen();
            return false;
        }
        if (SpellEffects.canAttack(this)) { return false; }
        if (++held < HELD_TICKS) { return true; }
        held = -HELD_GRACE;
        loosen();
        return false;
    }

    private void loosen() { for (var bond : BONDS) { SpellEffects.unmark(this, bond); } }

    private boolean choose(List<ServerPlayer> foes) {
        setTarget(foes.get(random.nextInt(foes.size())));
        spot = getTarget().position();
        double distance = DuelMagic.flat(position(), spot), best = 0;
        int chosen = -1;
        for (int i = 0; i < waits.length; i++) {
            Move each = HeraldMoves.ALL.get(i);
            if (waits[i] > 0 || each == lastMove || phase() < each.from() || distance < each.near() || distance > each.far()) { continue; }
            // What belongs to its present phase comes up more often.
            double weight = 1 + random.nextDouble() + (each.from() == phase() ? .35 : 0);
            if (weight > best) { best = weight; chosen = i; }
        }
        if (chosen < 0) { return false; }
        start(chosen);
        return true;
    }

    private void start(int index) {
        lastMove = move = HeraldMoves.ALL.get(index);
        waits[index] = move.again();
        moveTick = 0;
        turn();
        pose(move.act());
    }

    /** For the test command: the next thing it does is this. */
    boolean perform(String name) {
        for (int i = 0; i < waits.length; i++) {
            if (HeraldMoves.ALL.get(i).name().equals(name) && magic != null && arrival == 0 && defeatTick < 0 && !onTrial() && getTarget() != null) {
                start(i);
                return true;
            }
        }
        return false;
    }

    private void advanceMove() {
        if (moveTick <= move.lock() && glideTo == null) { turn(); }
        holdFacing();
        if (glideTo == null) { settle(); }
        move.play().at(this, moveTick);
        if (++moveTick >= move.ticks()) {
            move = null;
            pose(Act.IDLE);
            rest = phase() > 2 ? LATE_REST : REST;
        }
    }

    private void rest() {
        move = null;
        glideTo = null;
        exposed = 0;
        entityData.set(EXPOSED, false);
        pose(Act.IDLE);
        rest = REST;
    }

    /** Between moves it circles its target without ever leaving its circle. */
    private void drift() {
        if (act() != Act.IDLE) { pose(Act.IDLE); }
        turn();
        Vec3 from = position().subtract(spot).multiply(1, 0, 1);
        from = from.lengthSqr() < .01 ? aim.scale(-1) : from.normalize();
        Vec3 goal = spot.add(from.yRot(tickCount / 100 % 2 == 0 ? .5F : -.5F).scale(6)), out = goal.subtract(home).multiply(1, 0, 1);
        if (out.length() > HeraldMoves.ARENA - 4) { goal = home.add(out.normalize().scale(HeraldMoves.ARENA - 4)); }
        Vec3 way = goal.subtract(position()).multiply(1, 0, 1);
        double step = Math.min(way.length(), .16 + .04 * phase());
        Vec3 next = step < .02 ? position() : position().add(way.normalize().scale(step));
        setPos(next.x, getY(), next.z);
        settle();
    }

    /** Sinks or rises smoothly to the floor. */
    private void settle() {
        double floor = magic.ground(position()).y;
        setPos(getX(), Mth.lerp(.25, getY(), Mth.clamp(floor, home.y - 12, home.y + 12)), getZ());
    }

    private void glide(Vec3 to, int ticks, double height) {
        glideFrom = position();
        glideTo = to;
        glideTicks = ticks;
        glideTick = 0;
        glideHeight = height;
    }

    private void advanceGlide() {
        float t = ++glideTick / (float) glideTicks;
        setPos(glideFrom.lerp(glideTo, t).add(0, 4 * glideHeight * t * (1 - t), 0));
        if (glideTick >= glideTicks) { glideTo = null; }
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

    // ---------- the cracks between two phases ----------

    /** Three for one or two, and one more for each other companion, up to five. */
    static int seams(int foes) { return Mth.clamp(foes + 1, 3, 5); }

    private void openTrial(List<ServerPlayer> foes) {
        move = null;
        glideTo = null;
        magic.hush();
        echoes.values().forEach(DuelMagic::hush);
        returnHome();
        entityData.set(PHASE, phase() + 1);
        entityData.set(TRIAL, true);
        entityData.set(SEAMS, 0);
        exposed = 0;
        entityData.set(EXPOSED, false);
        bar.setColor(BossEvent.BossBarColor.WHITE);
        pose(Act.CHANNEL);
        trialTick = 0;
        seams.clear();
        int count = seams(foes.size());
        closing = new int[count];
        double first = random.nextDouble() * Math.TAU;
        for (int i = 0; i < count; i++) {
            double angle = first + Math.TAU * i / count;
            Vec3 at = crack(foes.get(0), angle);
            seams.add(at);
            magic.cue(Shape.SEAM, at, new Vec3(i, 0, 0), SEAM_REACH, 0, 0, TRIAL_TICKS + 4);
        }
        magic.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, home, 3, .6F);
        magic.sound(SoundEvents.END_PORTAL_SPAWN, home, 1.4F, 1.4F);
        say(phase() == 2 ? "trial" : "trial_last");
        for (ServerPlayer player : foes) { player.displayClientMessage(line("trial_help").withStyle(ChatFormatting.LIGHT_PURPLE), true); }
    }

    /** A place where somebody can stand: not on a treetop, inside a wall or under water. */
    private Vec3 crack(ServerPlayer foe, double angle) {
        for (double nearer : new double[]{0, 2, -2, 4, 6}) {
            for (double turn : new double[]{0, .2, -.2, .4, -.4}) {
                double reach = SEAM_DISTANCE - nearer;
                Vec3 at = magic.standing(foe, home.add(Math.cos(angle + turn) * reach, 0, Math.sin(angle + turn) * reach));
                if (at == null) { continue; }
                BlockPos feet = BlockPos.containing(at);
                if (level().getFluidState(feet).isEmpty() && !level().getBlockState(feet.below()).is(BlockTags.LEAVES)) { return at; }
            }
        }
        return magic.ground(home.add(Math.cos(angle) * SEAM_DISTANCE, 0, Math.sin(angle) * SEAM_DISTANCE));
    }

    private void holdTrial(List<ServerPlayer> foes) {
        settle();
        turn();
        trialTick++;
        int packed = 0;
        boolean open = false;
        for (int i = 0; i < closing.length; i++) {
            Vec3 at = seams.get(i);
            if (closing[i] < SEAM_HOLD && foes.stream().anyMatch(foe -> DuelMagic.flat(foe.position(), at) < SEAM_REACH && Math.abs(foe.getY() - at.y) < 4)) {
                closing[i]++;
                if (closing[i] % 6 == 0) { magic.sound(SoundEvents.AMETHYST_BLOCK_CHIME, at, 1.6F, .7F + .03F * closing[i]); }
                if (closing[i] == SEAM_HOLD) { magic.shatter(at.add(0, .5, 0), 2); }
            }
            open |= closing[i] < SEAM_HOLD;
            packed |= closing[i] * 15 / SEAM_HOLD << i * 4;
        }
        entityData.set(SEAMS, packed);
        if (!open) {
            closeTrial();
            interrupt();
            return;
        }
        // It does not let anyone close them in peace.
        if (trialTick >= 40 && trialTick % 45 == 0 && trialTick < TRIAL_TICKS - 20) { foes.forEach(foe -> magic.circle(foe.position(), 2.6, 24, 11)); }
        if (trialTick < TRIAL_TICKS) { return; }
        int left = 0;
        for (int done : closing) { if (done < SEAM_HOLD) { left++; } }
        for (int i = 0; i < closing.length; i++) { if (closing[i] < SEAM_HOLD) { magic.cue(Shape.CIRCLE, seams.get(i), seams.get(i), 4, 0, 0, 16); } }
        for (ServerPlayer foe : foes) { magic.strike(foe, SEAM_BLOW * left, home); }
        setHealth(Math.min(getMaxHealth() * (4 - phase()) / 3F, getHealth() + getMaxHealth() * SEAM_CURE * left));
        magic.sound(SoundEvents.WARDEN_SONIC_BOOM, home, 3, .7F);
        closeTrial();
        say("trial_lost");
        pose(Act.IDLE);
        rest = 20;
    }

    private void closeTrial() {
        entityData.set(TRIAL, false);
        seams.clear();
        bar.setColor(phase() > 2 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.PURPLE);
    }

    /** With every crack closed at once it loses its hold on both halves. */
    private void interrupt() {
        magic.hush();
        rest = STAGGER_TICKS;
        exposed = STAGGER_TICKS;
        entityData.set(EXPOSED, true);
        pose(Act.STAGGER);
        magic.shatter(position().add(0, 2.6, 0), 4);
        playSound(SoundEvents.SHIELD_BREAK, 2, .5F);
        playSound(SoundEvents.WARDEN_HURT, 2, .6F);
        say("trial_won");
    }

    // ---------- blows ----------

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        // Only what somebody does can hurt it: no lava, falls, walls or lightning from the sky.
        return super.isInvulnerableTo(source) || !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && source.getEntity() == null;
    }

    /** From 1 when it fights alone, down with each companion. */
    static float share(int foes) { return 1 / (1 + PER_COMPANION * Mth.clamp(foes - 1, 0, 7)); }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) { return super.hurt(source, amount); }
        if (magic == null || arrival > 0 || defeatTick >= 0 || act() == Act.ENTER || act() == Act.BOW || amount <= 0 || isInvulnerableTo(source)) { return false; }
        Entity attacker = source.getEntity();
        if (attacker == null || onTrial() || DuelMagic.flat(attacker.position(), home) > HeraldMoves.ARENA + 1) {
            if (invulnerableTime <= 10) {
                invulnerableTime = 20;
                playSound(SoundEvents.AMETHYST_BLOCK_HIT, 1.6F, .6F);
                if (attacker instanceof ServerPlayer player) { player.displayClientMessage(line(onTrial() ? "trial_help" : "outside").withStyle(ChatFormatting.LIGHT_PURPLE), true); }
            }
            return false;
        }
        amount *= share(foes().size()) * (exposed > 0 ? 1.5F : 1);
        boolean hit = super.hurt(source, amount);
        if (hit) { lastBlow = source; }
        return hit;
    }

    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) { super.actuallyHurt(source, amount); return; }
        super.actuallyHurt(source, Math.min(amount, getMaxHealth() * HARDEST_BLOW * 1.4F));
        // However hard they hit while it is staggered, no phase is skipped.
        if (phase() < 3) { setHealth(Math.max(getHealth(), getMaxHealth() * (3 - phase()) / 3F)); }
    }

    @Override
    public void die(DamageSource source) {
        if (!(level() instanceof ServerLevel) || magic == null || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) { super.die(source); return; }
        if (defeatTick >= 0) { return; }
        defeatTick = 0;
        lastBlow = source;
        move = null;
        glideTo = null;
        setHealth(1);
        clearFire();
        removeAllEffects();
        exposed = 0;
        entityData.set(EXPOSED, false);
        entityData.set(TRIAL, false);
        magic.hush();
        echoes.values().forEach(DuelMagic::hush);
        pose(Act.DEFEAT);
        bar.setProgress(0);
        say("defeat");
        magic.sound(SoundEvents.BEACON_DEACTIVATE, position(), 2, .5F);
        // valid() refuses the strokes of whoever has fallen, but a cue is only a picture.
        magic.cue(Shape.GATE, position().add(0, 3.2, 0), aim, 4.6, 0, 0, Act.DEFEAT.ticks + 14);
    }

    private void fall() {
        settle();
        if (++defeatTick < Act.DEFEAT.ticks) { return; }
        magic.cue(Shape.SHATTER, position().add(0, 2, 0), position(), 5, 0, 0, 24);
        magic.sound(SoundEvents.GENERIC_EXPLODE.value(), position(), 2, .6F);
        for (ServerPlayer player : foes()) { player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1, .8F); }
        // The ordinary death, so that loot, kills and whatever listens to them work as with any other creature.
        super.die(lastBlow == null ? damageSources().generic() : lastBlow);
        remove(RemovalReason.KILLED);
    }

    /** What it leaves neither burns nor vanishes, and it can be seen from far away. */
    @Override
    public ItemEntity spawnAtLocation(ItemStack stack, float height) {
        ItemEntity drop = super.spawnAtLocation(stack, height);
        if (drop != null) {
            drop.setUnlimitedLifetime();
            drop.setInvulnerable(true);
            drop.setGlowingTag(true);
        }
        return drop;
    }

    @Override
    public boolean killedEntity(ServerLevel level, LivingEntity victim) {
        if (victim instanceof ServerPlayer player) { player.sendSystemMessage(speech("victory")); }
        return super.killedEntity(level, victim);
    }

    /** Without anybody left it goes back, and the call that brought it stays behind. */
    private void leave() {
        magic.hush();
        say("left");
        pose(Act.BOW);
        magic.cue(Shape.GATE, position().add(0, 3.2, 0), aim, 4.6, 0, 0, Act.BOW.ticks + 6);
        // In its own dungeon the way to it is still open.
        if (!com.arcanegrimoires.dungeon.Dungeons.inside(level())) { spawnAtLocation(HeraldCall.ITEM.getDefaultInstance(), 1); }
    }

    // ---------- voice ----------

    private static net.minecraft.network.chat.MutableComponent line(String key) { return Component.translatable("herald.arcane_grimoires." + key); }

    private Component speech(String key) {
        return Component.empty().append(getTypeName().copy().withStyle(style -> style.withColor(COLOR))).append(Component.literal(": ").withStyle(ChatFormatting.GRAY))
                .append(line(key).withStyle(ChatFormatting.ITALIC));
    }

    private void say(String key) {
        for (ServerPlayer player : ((ServerLevel) level()).players()) {
            if (home.distanceToSqr(player.position()) < 72 * 72) { player.sendSystemMessage(speech(key)); }
        }
    }

    // ---------- body ----------

    @Override public void startSeenByPlayer(ServerPlayer player) { super.startSeenByPlayer(player); bar.addPlayer(player); }
    @Override public void stopSeenByPlayer(ServerPlayer player) { super.stopSeenByPlayer(player); bar.removePlayer(player); }
    @Override public void remove(RemovalReason reason) { bar.removeAllPlayers(); super.remove(reason); }
    @Override protected void registerGoals() {}
    @Override protected void customServerAiStep() {}
    @Override public void travel(Vec3 input) {}
    @Override protected boolean shouldDespawnInPeaceful() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity other) {}
    @Override public void push(double x, double y, double z) {}
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override protected boolean canRide(Entity vehicle) { return false; }
    @Override public boolean canBeAffected(MobEffectInstance effect) { return effect.getEffect().value().isBeneficial(); }
    @Override public boolean canChangeDimensions(Level from, Level to) { return false; }
    @Override public boolean isInWall() { return false; }
    @Override protected SoundEvent getAmbientSound() { return null; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.AMETHYST_CLUSTER_HIT; }
    @Override protected SoundEvent getDeathSound() { return null; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 4, state -> {
            Act act = act();
            if (act == Act.IDLE) {
                shownSince = Long.MIN_VALUE;
                return state.setAndContinue(state.isMoving() ? GLIDE : IDLE_CLIP);
            }
            long since = entityData.get(SINCE);
            if (since != shownSince) {
                shownSince = since;
                state.getController().forceAnimationReset();
            }
            return state.setAndContinue(CLIPS[act.ordinal()]);
        }));
        controllers.add(new AnimationController<>(this, "aura", 0, state -> state.setAndContinue(AURA)));
    }

    private static final String CLIP = "animation.guardian.";
    private static final RawAnimation IDLE_CLIP = RawAnimation.begin().thenLoop(CLIP + "idle"), GLIDE = RawAnimation.begin().thenLoop(CLIP + "glide"),
            AURA = RawAnimation.begin().thenLoop(CLIP + "aura");
    private static final RawAnimation[] CLIPS = java.util.Arrays.stream(Act.values()).map(act -> act.loops()
            ? RawAnimation.begin().thenLoop(CLIP + act.clip) : RawAnimation.begin().thenPlayAndHold(CLIP + act.clip)).toArray(RawAnimation[]::new);

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }
}
