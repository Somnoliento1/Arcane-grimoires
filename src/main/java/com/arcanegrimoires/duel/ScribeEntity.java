package com.arcanegrimoires.duel;

import com.arcanegrimoires.duel.DuelCue.Shape;
import com.arcanegrimoires.duel.ScribeMoves.Move;
import com.arcanegrimoires.duel.ScribeMoves.Phase;
import com.arcanegrimoires.duel.ScribeMoves.Pose;
import com.arcanegrimoires.magic.SpellEffects;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ClipContext;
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
 * The corrupted scribe: whoever wields the twelve grimoires ends up like her. In each phase only the three that she is using
 * go around her. She casts once with each of them, and after two rounds the corruption asks for its price: she falls on her
 * knees and everything hurts her more. With the epic ones nothing stops her any more.
 * When a phase runs out of health, the next three come. What each does is in {@link ScribeMoves}.
 */
public final class ScribeEntity extends Monster implements GeoEntity, Duelist {
    public static final int COLOR = 0xB98CFF;
    static final float PHASE_HEALTH = 300;
    /** No blow takes more than this share of a phase. */
    private static final float HARDEST_BLOW = .15F;
    private static final int REST = 16, LATE_REST = 9, ROUNDS = 2, FORGET_AFTER = 200;
    /** When the books break out, when the next three do, and when she is on her knees. */
    private static final int BOOKS_OUT = 36, NEXT_OUT = 46, KNEELS = 9;
    private static final BossEvent.BossBarColor[] COLORS = {BossEvent.BossBarColor.PURPLE, BossEvent.BossBarColor.BLUE, BossEvent.BossBarColor.PINK, BossEvent.BossBarColor.YELLOW};
    private static final double SPEED = .2, DISTANCE = 6.5, TOO_FAR = 22;
    private static final int STUCK = 30;
    /** Stalking: when the floor has closed over her, and when she comes out of it somewhere else. */
    private static final int SINKS = 12, SURFACES = 44;
    /** Players see a pose this much after it began, so what it does waits for it. */
    private static final int SEEN = 2;
    /** Nets, frosts and stuns hold her for this long, and then not again for a while. */
    private static final int HELD_TICKS = 30, HELD_GRACE = 200;
    private static final SpellEffects.Mark[] BONDS = {SpellEffects.Mark.FROZEN, SpellEffects.Mark.DAZED, SpellEffects.Mark.MAGMA_STUN, SpellEffects.Mark.NETTED, SpellEffects.Mark.ROOT_GRIP};

    private static final EntityDataAccessor<Integer> POSE = SynchedEntityData.defineId(ScribeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> SINCE = SynchedEntityData.defineId(ScribeEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(ScribeEntity.class, EntityDataSerializers.INT);
    /** The grimoire that she has open, from 0 to 2, or -1. */
    private static final EntityDataAccessor<Integer> BOOK = SynchedEntityData.defineId(ScribeEntity.class, EntityDataSerializers.INT);
    /** What her trial shows: three bits of grimoires that are away or rings that are written, three of what is broken, and the ring that she is writing. */
    private static final EntityDataAccessor<Integer> SIGN = SynchedEntityData.defineId(ScribeEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private static final Component NAME = Component.translatable("entity.arcane_grimoires.corrupted_scribe").withStyle(style -> style.withColor(COLOR));
    private final ServerBossEvent bar = new ServerBossEvent(NAME,
            BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);

    /** The corruption itself, which has no grimoire, and the magic of the three that she is using. */
    private DuelMagic own;
    private final DuelMagic[] magics = new DuelMagic[3];
    private final List<Integer> round = new ArrayList<>();
    private int rounds, lastBook = -1;
    private Move move;
    private int moveTick, rest, away, held, stuck, rushing;
    private Vec3 aim = new Vec3(0, 0, 1), spot = Vec3.ZERO, landing = Vec3.ZERO, home, pace = Vec3.ZERO;
    private final List<Vec3> marks = new ArrayList<>();
    private final List<DuelBoltEntity> thorns = new ArrayList<>();
    private boolean met, explained;
    /** The trial that is going on, whether another one is about to begin, and how many of this phase have already come. */
    private ScribeTrial trial;
    private boolean due;
    private int tried;
    /** The grimoire that answers by itself after the next move, and when she last laughed and was last touched in vain. */
    private int ally = -1, gloated, shrugged;
    /** What a move remembers between its strokes. */
    int gap;
    double turn;
    private int defeatTick = -1;
    private DamageSource lastBlow;
    /** Whoever asked to see a move, who may be in creative mode. */
    private ServerPlayer viewer;

    /** Client: how far each book has come forward, and how far the three are from her chest and from the floor. */
    public final float[] out = new float[3], outBefore = new float[3];
    public float gathered, gatheredBefore, fallen, fallenBefore;
    private long shownSince = Long.MIN_VALUE;
    private int shownSign, signedAt, breaking, previous = -1;

    public ScribeEntity(EntityType<? extends ScribeEntity> type, Level level) {
        super(type, level);
        xpReward = 150;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, PHASE_HEALTH * ScribeMoves.PHASES.size()).add(Attributes.ARMOR, 8).add(Attributes.ARMOR_TOUGHNESS, 2)
                .add(Attributes.MOVEMENT_SPEED, .3).add(Attributes.FOLLOW_RANGE, 48).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.STEP_HEIGHT, 1.25).add(Attributes.ATTACK_DAMAGE, 8);
    }

    /** The game allows no more than 1024, and her four phases need more. */
    @Override
    public double getAttributeValue(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> key) {
        double value = super.getAttributeValue(key);
        return key == Attributes.MAX_HEALTH && value == 1024 ? Math.max(value, getAttributeBaseValue(key)) : value;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(POSE, 0);
        builder.define(SINCE, 0L);
        builder.define(PHASE, 1);
        builder.define(BOOK, -1);
        builder.define(SIGN, 0);
    }

    public Pose pose() { return Pose.at(entityData.get(POSE)); }
    @Override public Act act() { return pose().like; }
    @Override public float actAge(float partial) { return Math.max(0, level().getGameTime() - entityData.get(SINCE) + partial); }
    /** From 1. */
    public int phase() { return entityData.get(PHASE); }
    public int book() { return entityData.get(BOOK); }
    public boolean exposed() { return kneeling() && volume().price() != null && actAge(0) >= KNEELS && actAge(0) < volume().price().rises(); }
    /** While she is inside her own shadow there is nobody to see nor to hit. */
    public boolean hidden() { return isInvisible() && (pose() == Pose.LURK || pose() == Pose.LUNGE || pose() == Pose.PARRIED) || pose() == Pose.STALK && actAge(0) >= SINKS && actAge(0) < SURFACES; }
    /** A grimoire that is not with her, or a ring of her seal that is finished. */
    public boolean apart(int book) { return (entityData.get(SIGN) >> book & 1) != 0; }
    public boolean broken(int book) { return (entityData.get(SIGN) >> book + 3 & 1) != 0; }
    /** Client: it is the last thing that has happened. */
    public boolean breaking(int book) { return (breaking >> book & 1) != 0; }
    /** The ring that she is writing, from 0, or -1. */
    public int writing() { return (entityData.get(SIGN) >> 6) - 1; }
    /** Client: ticks since any of that changed. */
    public float signAge(float partial) { return tickCount - signedAt + partial; }
    void sign(int apart, int broken, int writing) { entityData.set(SIGN, apart | broken << 3 | writing << 6); }
    /** At midnight the same number is twelve bits of grimoires that are closed, twelve of those that nobody closed, and the hour that the hand points to. */
    public boolean closed(int hour) { return (entityData.get(SIGN) >> hour & 1) != 0; }
    public boolean missed(int hour) { return (entityData.get(SIGN) >> hour + 12 & 1) != 0; }
    public int pointed() { return (entityData.get(SIGN) >> 24 & 15) - 1; }
    /** Client: the hour before that one. */
    public int pointedBefore() { return previous; }
    /** Client: the hour of the last stroke. */
    public int latest() { return previous; }
    /** How many times it has already struck. */
    public int struck() { return Integer.bitCount(entityData.get(SIGN) & 0xFFFFFF); }
    void hours(int closed, int missed, int pointed) { entityData.set(SIGN, closed | missed << 12 | pointed + 1 << 24); }
    private boolean kneeling() { return pose() == Pose.FALTER || pose() == Pose.FALTER_BRIEF; }
    /** Client: how much of her is under the floor while she goes into her shadow or comes out of it. */
    public float sunk(float partial) {
        float age = actAge(partial);
        return pose() != Pose.STALK ? 0 : age < SURFACES ? Mth.clamp((age - SINKS + 7) / 7, 0, 1) : Mth.square(Mth.clamp((SURFACES + 8 - age) / 8, 0, 1));
    }
    /** The health with which this phase ends. */
    private float floor() { return PHASE_HEALTH * (ScribeMoves.PHASES.size() - phase()); }
    /** The health with which the next trial begins. */
    private float ordeal() { return floor() + PHASE_HEALTH * (ScribeTrial.EACH - tried) / (ScribeTrial.EACH + 1F); }
    /** How much of this phase is left. */
    private float left() { return Mth.clamp((getHealth() - floor()) / PHASE_HEALTH, 0, 1); }
    private Phase volume() { return ScribeMoves.PHASES.get(phase() - 1); }

    // ---------- arrival and rest ----------

    /** Both a new one and one that comes back with its chunk find their bearings here. */
    private void awaken() {
        own = new DuelMagic(this, null, this::foe);
        int before = tried;
        open(phase());
        tried = before;
        if (home == null) { home = own.ground(position()); }
        aim = Vec3.directionFromRotation(0, getYRot());
        if (met) { rest = 30; return; }
        met = true;
        pose(Pose.ENTER);
        own.sound(SoundEvents.SOUL_ESCAPE.value(), position(), 2, .6F);
    }

    /** Takes up the three grimoires of a phase. */
    private void open(int phase) {
        for (DuelMagic magic : magics) { if (magic != null) { magic.hush(); } }
        entityData.set(PHASE, phase);
        for (int i = 0; i < magics.length; i++) { magics[i] = DuelMagic.of(this, volume().books().get(i), this::foe); }
        round.clear();
        rounds = 0;
        lastBook = ally = -1;
        tried = 0;
        due = false;
        bar.setColor(COLORS[Math.min(phase, COLORS.length) - 1]);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Phase", phase());
        tag.putBoolean("Met", met);
        tag.putInt("Tried", tried);
        if (home != null) {
            tag.putDouble("HomeX", home.x);
            tag.putDouble("HomeY", home.y);
            tag.putDouble("HomeZ", home.z);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        met = tag.getBoolean("Met");
        tried = tag.getInt("Tried");
        entityData.set(PHASE, Mth.clamp(tag.getInt("Phase"), 1, ScribeMoves.PHASES.size()));
        if (tag.contains("HomeX")) { home = new Vec3(tag.getDouble("HomeX"), tag.getDouble("HomeY"), tag.getDouble("HomeZ")); }
    }

    private boolean foe(LivingEntity living) {
        return living instanceof ServerPlayer player && player.isAlive() && !player.isSpectator() && !player.isCreative() && near(player);
    }

    private boolean near(Entity entity) { return entity.level() == level() && DuelMagic.flat(entity.position(), home) < ScribeMoves.ARENA * 2 && Math.abs(entity.getY() - home.y) < 24; }

    // ---------- what the moves use ----------

    private void pose(Pose pose) {
        entityData.set(POSE, pose.ordinal());
        // Two poses may start on the same tick: the clip has to notice the second one.
        long now = level().getGameTime();
        entityData.set(SINCE, entityData.get(SINCE) == now ? now + 1 : now);
    }

    DuelMagic with(int book) { return magics[book]; }
    Vec3 aim() { return aim; }
    Vec3 spot() { return spot; }
    Vec3 landing() { return landing; }
    Vec3 ahead(double distance) { return position().add(aim.scale(distance)); }

    /** Everyone she is fighting, or whoever asked to see the move. */
    List<ServerPlayer> targets() {
        List<ServerPlayer> foes = ((ServerLevel) level()).getPlayers(this::foe).stream().sorted(Comparator.comparingDouble(this::distanceToSqr)).toList();
        return foes.isEmpty() && viewer != null && !viewer.isRemoved() && near(viewer) ? List.of(viewer) : foes;
    }

    /** Remembers where each of them is now. */
    void mark() {
        marks.clear();
        targets().forEach(foe -> marks.add(foe.position()));
    }

    List<Vec3> marks() { return marks; }

    /** What her bar says while a trial counts something; null for her name again. */
    void banner(Component text) { bar.setName(text == null ? NAME : text); }

    /** The magic of any grimoire, also of those that are not of this phase. */
    DuelMagic grimoire(String book) { return DuelMagic.of(this, book, this::foe); }

    /** A door in the air that looks somewhere. What goes through it is another matter. */
    void door(Vec3 at, Vec3 towards, int life) {
        Vec3 middle = magics[0].ground(at).add(0, 1.5, 0);
        magics[0].cue(Shape.GATE, middle, towards.subtract(at).multiply(1, 0, 1).normalize(), 1.7, 0, 0, life);
        magics[0].sound(SoundEvents.RESPAWN_ANCHOR_CHARGE, middle, .9F, 1.5F);
    }

    void crescents(int count, double spread) {
        Vec3 from = position().add(0, 1.35, 0).add(aim.scale(.9)), way = spot.add(0, .9, 0).subtract(from);
        way = way.multiply(1, 0, 1).lengthSqr() < 2 ? aim : way.normalize();
        for (int i = 0; i < count; i++) { magics[1].bolt(from, way.yRot((float) ((i - (count - 1) * .5) * spread)), 1, 0, 45, .95F, 6, 0, null); }
        magics[1].sound(magics[1].voice(), from, 1.6F, 1.1F + .1F * count);
    }

    /** Thorns that grow around her hand before she throws them. */
    void sprout(int count) {
        thorns.clear();
        for (int i = 0; i < count; i++) {
            var thorn = new DuelBoltEntity(magics[2], position(), aim, 0, 84, .45F, 6, 0, null);
            thorns.add(thorn);
        }
        volley(.24, false);
        thorns.forEach(level()::addFreshEntity);
        magics[2].sound(SoundEvents.AZALEA_LEAVES_PLACE, position(), 1.4F, .7F);
    }

    /** They follow her aim, open like a hand, until she lets them go. */
    void volley(double spread, boolean loose) {
        Vec3 from = position().add(0, 1.5, 0).add(aim.scale(.5)), way = spot.add(0, .9, 0).subtract(from);
        way = way.multiply(1, 0, 1).lengthSqr() < 2 ? aim : way.normalize();
        for (int i = 0; i < thorns.size(); i++) {
            double place = i - (thorns.size() - 1) * .5;
            Vec3 own = way.yRot((float) (place * spread));
            thorns.get(i).hold(from.add(aim.yRot((float) (place * .42)).scale(1.15)).add(0, .5 - Math.abs(place) * .22, 0), own);
            if (loose) { thorns.get(i).loose(own.scale(.85)); }
        }
        if (!loose) { return; }
        thorns.clear();
        magics[2].sound(magics[2].voice(), from, 1.4F, 1.1F);
        magics[2].sound(SoundEvents.CROSSBOW_SHOOT, from, 1, .8F);
    }

    void turnTo() { face(spot); }

    /** Where a rush of that length would end: before the first wall. */
    void plan(double distance) {
        Vec3 from = position().add(0, 1.1, 0), to = from.add(aim.scale(distance));
        var wall = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        landing = position().add(aim.scale(Math.max(1, wall.getLocation().distanceTo(from) - (wall.getLocation().equals(to) ? 0 : .7))));
    }

    /** A step towards her target that stops before running into them. */
    void step(double longest) {
        turnTo();
        plan(Math.clamp(DuelMagic.flat(position(), spot) - 1.6, .1, longest));
    }

    /** Comes out of the floor somewhere else, already looking at where she is going to go through. */
    void emerge(Vec3 at, Vec3 way, double distance) {
        Vec3 floor = magics[2].standing(this, at);
        if (floor != null) {
            teleportTo(floor.x, floor.y, floor.z);
            resetFallDistance();
        }
        aim = floor != null ? way : aim;
        holdFacing();
        plan(distance);
    }

    /** The nearest place inside her hall. */
    Vec3 inside(Vec3 at) { return inside(at, 2); }

    Vec3 inside(Vec3 at, double margin) {
        Vec3 off = at.subtract(home).multiply(1, 0, 1);
        return off.length() <= ScribeMoves.ARENA - margin ? at : home.add(off.normalize().scale(ScribeMoves.ARENA - margin)).add(0, at.y - home.y, 0);
    }

    // ---------- her trials ----------

    DuelMagic own() { return own; }
    Vec3 home() { return home; }
    /** Where her seal is written: standing behind her. */
    Vec3 sealAt() { return position().add(0, 2.9, 0).subtract(aim.scale(.9)); }
    void regard(Vec3 at) { face(at); }

    /** To a place near hers, over whatever floor there is. */
    void walk(Vec3 at) {
        Vec3 floor = own.standing(this, at);
        if (floor != null) { setPos(floor.x, floor.y, floor.z); }
    }

    /** A clip of hers, without the strokes that it usually goes with. */
    void gesture(Pose pose) { pose(pose); }

    /** Her own magic comes back against her. It never ends a phase. */
    void wound(float amount) {
        setHealth(Math.max(floor() + 1, getHealth() - amount));
        playSound(SoundEvents.WARDEN_HURT, 2, 1.2F);
        own.shatter(position().add(0, 1.4, 0), 2.6);
    }

    /** Everything stops, and it is the turn of the trial of this phase. */
    private void begin() {
        due = false;
        calm();
        own.hush();
        for (DuelMagic magic : magics) { magic.hush(); }
        trial = ScribeTrial.of(this, phase(), Math.min(tried++, ScribeTrial.EACH - 1));
        if (trial.athome() && DuelMagic.flat(position(), home) > 2) { own.blink(this, home); }
        pose(trial.pose());
        playSound(SoundEvents.EVOKER_PREPARE_SUMMON, 2, .7F);
        say(trial.name());
        help();
    }

    private void help() { for (ServerPlayer player : targets()) { player.displayClientMessage(line(trial.name() + "_help").withStyle(ChatFormatting.LIGHT_PURPLE), true); } }

    /** What she pays when she has lost it is what each phase allows. */
    void endTrial(boolean won) {
        trial = null;
        if (won && volume().price() != null) { falter(); } else { calm(); }
    }

    private void dropTrial() {
        if (trial == null) { return; }
        trial.close();
        trial = null;
    }

    /** One of her blows has landed. She does not say it every time. */
    void gloat() {
        if (tickCount - gloated < 500 || trial != null || random.nextInt(3) > 0) { return; }
        gloated = tickCount;
        say("gloat_" + (1 + random.nextInt(4)));
    }

    void rush(int ticks) {
        rushing = ticks;
        pace = landing.subtract(position()).multiply(1, 0, 1).scale(1.0 / ticks);
        playSound(SoundEvents.BREEZE_JUMP, 2, .9F);
    }

    // ---------- the fight ----------

    @Override
    public void tick() {
        // The ordinary walk of a mob carries her, so that walls and steps stop her and lift her as they do with anyone.
        if (!level().isClientSide()) { setDeltaMovement(pace.x, isInWater() ? .12 : getDeltaMovement().y, pace.z); }
        super.tick();
        if (level().isClientSide()) { shown(); return; }
        if (!(level() instanceof ServerLevel level) || !isAlive()) { return; }
        if (own == null) { awaken(); }
        if (rushing > 0) { rushing--; }
        if (rushing == 0) { pace = Vec3.ZERO; }
        if (tickCount % 10 == 1) { announce(level); }
        if (defeatTick >= 0) { fall(); return; }
        bar.setProgress(pose() == Pose.TURN ? Mth.clamp((actAge(0) - NEXT_OUT) / (Pose.TURN.ticks - NEXT_OUT), 0, 1) : left());
        if (pose() == Pose.ENTER) { emerge(); return; }
        if (pose() == Pose.TURN) { turnPage(); return; }
        List<ServerPlayer> foes = targets();
        if (foes.isEmpty()) {
            setTarget(null);
            // It will be for whoever comes next.
            if (trial != null) { dropTrial(); tried--; }
            if (pose() != Pose.IDLE) { calm(); }
            if (++away == FORGET_AFTER) { forget(); }
            return;
        }
        away = 0;
        if (due && !isNoAi()) { begin(); }
        if (trial != null) {
            // Nothing holds her while it lasts.
            for (var bond : BONDS) { SpellEffects.unmark(this, bond); }
            pace = Vec3.ZERO;
            if (!isNoAi()) { trial.advance(foes); }
            return;
        }
        if (bound() || isNoAi()) { return; }
        if (!(getTarget() instanceof ServerPlayer player) || !foes.contains(player)) { setTarget(foes.get(random.nextInt(foes.size()))); }
        // In creative mode nobody can be a target, but may be watching.
        spot = getTarget() == null ? foes.getFirst().position() : getTarget().position();
        if (kneeling()) {
            if (actAge(0) == KNEELS) { playSound(SoundEvents.WARDEN_HURT, 1.4F, 1.3F); }
            if (actAge(0) >= pose().ticks) { calm(); }
            return;
        }
        if (move != null) { advance(); return; }
        // Whoever only watches sees what was asked for and nothing else.
        if (foes.getFirst() == viewer && !foe(viewer)) { face(spot); return; }
        if (rest > 0) { rest--; }
        else if (rounds >= ROUNDS && volume().price() != null) { falter(); return; }
        else if (choose(foes)) { return; }
        drift();
    }

    private void emerge() {
        float age = actAge(0);
        if (age < BOOKS_OUT && age % 12 == 0) { playSound(SoundEvents.WARDEN_HEARTBEAT, 2, .8F + age * .01F); }
        if (age == BOOKS_OUT) {
            own.cue(Shape.SHATTER, position().add(0, 1.2, 0), position(), 2.6, 0, 0, 20);
            own.sound(SoundEvents.EVOKER_PREPARE_ATTACK, position(), 2, .7F);
            own.sound(SoundEvents.BOOK_PAGE_TURN, position(), 2, .6F);
            say("enter");
            for (ServerPlayer player : ((ServerLevel) level()).getPlayers(this::near)) {
                player.connection.send(new ClientboundSetTitlesAnimationPacket(8, 50, 16));
                player.connection.send(new ClientboundSetSubtitleTextPacket(line("subtitle").withStyle(ChatFormatting.GRAY)));
                player.connection.send(new ClientboundSetTitleTextPacket(getTypeName().copy().withStyle(style -> style.withColor(COLOR))));
            }
        }
        if (age >= Pose.ENTER.ticks) { calm(); }
    }

    /** The three grimoires go back into her, and the next three break out with more of the corruption. */
    private void turnPage() {
        float age = actAge(0);
        if (age < NEXT_OUT && age % 9 == 0) { playSound(SoundEvents.WARDEN_HEARTBEAT, 2, .8F + age * .012F); }
        if (age == NEXT_OUT - 22) { own.circle(position(), 4.5, 22, 6); }
        if (age == NEXT_OUT) {
            open(phase() + 1);
            own.cue(Shape.SHATTER, position().add(0, 1.2, 0), position(), 3.2, 0, 0, 22);
            own.sound(SoundEvents.EVOKER_PREPARE_ATTACK, position(), 2, .6F);
            own.sound(SoundEvents.BOOK_PAGE_TURN, position(), 2, .5F);
            say("phase_" + phase());
        }
        if (age >= Pose.TURN.ticks) { calm(); }
    }

    private void endPhase() {
        dropTrial();
        setHealth(floor());
        move = null;
        pace = Vec3.ZERO;
        rushing = 0;
        own.hush();
        for (DuelMagic magic : magics) { magic.hush(); }
        entityData.set(BOOK, -1);
        pose(Pose.TURN);
        playSound(SoundEvents.BEACON_DEACTIVATE, 2, .6F);
    }

    /** Holds still while something binds her, but not for long and not twice in a row. */
    private boolean bound() {
        if (held < 0) {
            held++;
            for (var bond : BONDS) { SpellEffects.unmark(this, bond); }
            return false;
        }
        if (SpellEffects.canAttack(this)) { return false; }
        if (++held < HELD_TICKS) { return true; }
        held = -HELD_GRACE;
        return false;
    }

    /** One move of each grimoire, and then another round in a different order. */
    private boolean choose(List<ServerPlayer> foes) {
        if (round.isEmpty()) { round.addAll(volume().round(random, lastBook)); }
        setTarget(foes.get(random.nextInt(foes.size())));
        spot = foes.contains(getTarget()) ? getTarget().position() : foes.getFirst().position();
        double distance = DuelMagic.flat(position(), spot);
        int book = round.getFirst();
        List<Move> able = volume().moves().stream().filter(each -> each.book() == book && ScribeMoves.reaches(each, distance)).toList();
        if (able.isEmpty()) { return false; }
        round.removeFirst();
        start(able.get(random.nextInt(able.size())));
        return true;
    }

    private void start(Move next) {
        move = next;
        moveTick = 0;
        ally = lastBook;
        lastBook = next.book();
        pace = Vec3.ZERO;
        face(spot);
        entityData.set(BOOK, next.book());
        pose(next.pose());
        playSound(SoundEvents.BOOK_PAGE_TURN, 2, .8F);
    }

    /** For the test command: the next thing she does is this. Works for whoever watches in creative mode too. */
    boolean perform(ServerPlayer player, String name) {
        if (own == null || defeatTick >= 0 || pose() == Pose.ENTER || pose() == Pose.TURN || !near(player)) { return false; }
        dropTrial();
        int asked = ScribeMoves.phaseOf(name);
        if (asked == 0) {
            int next = ScribeMoves.skipTo(name);
            if (next <= phase()) { return false; }
            viewer = player;
            if (next - 1 != phase()) { open(next - 1); }
            endPhase();
            return true;
        }
        if (asked != phase()) {
            open(asked);
            setHealth(floor() + PHASE_HEALTH);
        }
        if (ScribeTrial.NAMES.contains(name)) {
            viewer = player;
            spot = player.position();
            tried = ScribeTrial.NAMES.indexOf(name) % ScribeTrial.EACH;
            setHealth(ordeal());
            due = true;
            return true;
        }
        for (Move each : volume().moves()) {
            if (each.name().equals(name)) {
                viewer = player;
                spot = player.position();
                own.hush();
                for (DuelMagic magic : magics) { magic.hush(); }
                start(each);
                return true;
            }
        }
        return false;
    }

    private void advance() {
        int tick = moveTick++ - SEEN;
        if (tick <= move.lock() && rushing == 0) { face(spot); }
        holdFacing();
        if (tick >= 0) { move.play().at(this, tick); }
        if (moveTick == move.pose().ticks - 10 && tried > 0 && ally >= 0 && ally != move.book() && targets().stream().anyMatch(this::foe)) {
            entityData.set(BOOK, ally);
            playSound(SoundEvents.BOOK_PAGE_TURN, 2, 1.2F);
            ScribeMoves.answer(this, ally);
        }
        if (moveTick < move.pose().ticks + SEEN) { return; }
        move = null;
        if (round.isEmpty()) { rounds++; }
        calm();
    }

    /** The price of so many grimoires. */
    private void falter() {
        rounds = 0;
        for (DuelMagic magic : magics) { magic.hush(); }
        entityData.set(BOOK, -1);
        pose(volume().price().pose());
        playSound(SoundEvents.BEACON_DEACTIVATE, 2, .7F);
        own.cue(Shape.SHATTER, position().add(0, 1.3, 0), position(), 1.6, 0, 0, 16);
        if (explained) { return; }
        explained = true;
        say("falter");
        for (ServerPlayer player : targets()) { player.displayClientMessage(line("falter_help").withStyle(ChatFormatting.LIGHT_PURPLE), true); }
    }

    private void calm() {
        move = null;
        pace = Vec3.ZERO;
        rushing = 0;
        entityData.set(BOOK, -1);
        pose(Pose.IDLE);
        rest = left() < .5F ? LATE_REST : REST;
    }

    /** With nobody left to fight she goes back to where she was, whole again. */
    private void forget() {
        dropTrial();
        open(1);
        viewer = null;
        setHealth(getMaxHealth());
        if (DuelMagic.flat(position(), home) > 2) { own.blink(this, home); }
    }

    /** Between moves she floats around her target. Where she cannot get through, she steps out of the air. */
    private void drift() {
        face(spot);
        Vec3 from = position().subtract(spot).multiply(1, 0, 1);
        from = from.lengthSqr() < .01 ? aim.scale(-1) : from.normalize();
        Vec3 goal = spot.add(from.yRot(tickCount / 90 % 2 == 0 ? .5F : -.5F).scale(DISTANCE)), off = goal.subtract(home).multiply(1, 0, 1);
        if (off.length() > ScribeMoves.ARENA) { goal = home.add(off.normalize().scale(ScribeMoves.ARENA)); }
        Vec3 way = goal.subtract(position()).multiply(1, 0, 1);
        double gone = Math.hypot(getX() - xo, getZ() - zo);
        stuck = way.length() > 2 && gone < SPEED * .3 ? stuck + 1 : Math.max(0, stuck - 2);
        boolean lost = DuelMagic.flat(position(), spot) > TOO_FAR || Math.abs(getY() - spot.y) > 5;
        if (stuck > STUCK || lost && tickCount % 20 == 0) {
            stuck = 0;
            for (float turn : new float[]{0, .8F, -.8F, 1.6F, -1.6F, 3.1F}) { if (own.blink(this, spot.add(from.yRot(turn).scale(DISTANCE)))) { return; } }
        }
        pace = way.length() < .3 ? Vec3.ZERO : way.normalize().scale(Math.min(SPEED, way.length() * .2));
    }

    private void face(Vec3 at) {
        Vec3 flat = at.subtract(position()).multiply(1, 0, 1);
        if (flat.lengthSqr() > .01) { aim = flat.normalize(); }
        holdFacing();
    }

    private void holdFacing() {
        float yaw = (float) Math.toDegrees(Mth.atan2(-aim.x, aim.z));
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    // ---------- blows ----------

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        // Only what somebody does can hurt her: no lava, falls, walls or lightning from the sky.
        return super.isInvulnerableTo(source) || !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && source.getEntity() == null;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) { return super.hurt(source, amount); }
        if (own == null || defeatTick >= 0 || pose() == Pose.ENTER || pose() == Pose.TURN || hidden() || amount <= 0 || isInvulnerableTo(source)) { return false; }
        if (trial != null && !trial.open()) {
            if (tickCount - shrugged > 30) {
                shrugged = tickCount;
                playSound(SoundEvents.SHIELD_BLOCK, 1.4F, .7F);
                help();
            }
            return false;
        }
        int foes = (int) targets().stream().filter(this::foe).count();
        boolean hit = super.hurt(source, amount * HeraldEntity.share(foes) * (exposed() ? volume().price().exposed() : 1));
        if (!hit) { return false; }
        lastBlow = source;
        if (trial != null) { trial.wounded(); }
        // However hard the blow, no phase ends without its trials.
        if (trial == null && tried < ScribeTrial.EACH && getHealth() <= ordeal()) { setHealth(ordeal()); due = true; }
        if (phase() < ScribeMoves.PHASES.size() && getHealth() <= floor()) { endPhase(); }
        return true;
    }

    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        super.actuallyHurt(source, source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) ? amount : Math.min(amount, PHASE_HEALTH * HARDEST_BLOW));
    }

    @Override
    public void die(DamageSource source) {
        if (!(level() instanceof ServerLevel) || own == null || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) { super.die(source); return; }
        if (defeatTick >= 0) { return; }
        dropTrial();
        defeatTick = 0;
        lastBlow = source;
        move = null;
        pace = Vec3.ZERO;
        rushing = 0;
        setHealth(1);
        clearFire();
        removeAllEffects();
        own.hush();
        for (DuelMagic magic : magics) { magic.hush(); }
        entityData.set(BOOK, -1);
        pose(Pose.DEFEAT);
        bar.setProgress(0);
        say("defeat");
        playSound(SoundEvents.BEACON_DEACTIVATE, 2, .5F);
    }

    private void fall() {
        if (++defeatTick < Pose.DEFEAT.ticks) { return; }
        // valid() refuses the strokes of whoever has fallen, but a cue is only a picture.
        own.cue(Shape.SHATTER, position().add(0, 1, 0), position(), 2.8, 0, 0, 24);
        own.cue(Shape.BLINK, position(), position(), 1, 0, 0, 14);
        own.sound(SoundEvents.SOUL_ESCAPE.value(), position(), 2, .6F);
        super.die(lastBlow == null ? damageSources().generic() : lastBlow);
        remove(RemovalReason.KILLED);
    }

    // ---------- voice ----------

    private static MutableComponent line(String key) { return Component.translatable("scribe.arcane_grimoires." + key); }

    void say(String key) {
        Component speech = Component.empty().append(getTypeName().copy().withStyle(style -> style.withColor(COLOR))).append(Component.literal(": ").withStyle(ChatFormatting.GRAY))
                .append(line(key).withStyle(ChatFormatting.ITALIC));
        for (ServerPlayer player : ((ServerLevel) level()).getPlayers(this::near)) { player.sendSystemMessage(speech); }
    }

    /** Her bar is for those who are in her hall. */
    private void announce(ServerLevel level) {
        for (ServerPlayer player : List.copyOf(bar.getPlayers())) { if (!near(player)) { bar.removePlayer(player); } }
        level.getPlayers(this::near).forEach(bar::addPlayer);
    }

    // ---------- body ----------

    /** Client: where her books are going, and the ink that comes off her. */
    private void shown() {
        Pose pose = pose();
        float age = actAge(0);
        for (int i = 0; i < out.length; i++) {
            outBefore[i] = out[i];
            out[i] = Mth.clamp(out[i] + (book() == i ? .12F : -.09F), 0, 1);
        }
        int sign = entityData.get(SIGN);
        if (sign != shownSign) { previous = (shownSign >> 24 & 15) - 1; breaking = (sign & ~shownSign) >> 3 & 7; shownSign = sign; signedAt = tickCount; }
        gatheredBefore = gathered;
        gathered = Mth.clamp(gathered + (pose == Pose.STALK && age < SURFACES ? (age < 4 ? 0 : -.12F) : pose == Pose.ENTER && age < BOOKS_OUT ? -1 : pose == Pose.TURN && age <= NEXT_OUT ? (age < 10 ? 0 : -.045F) : pose == Pose.ENTER || pose == Pose.TURN ? .06F : 1), 0, 1);
        fallenBefore = fallen;
        // While she is on her knees they only sink; when she is defeated they end on the floor.
        float low = pose == Pose.DEFEAT && age > 8 ? 1 : kneeling() && volume().price() != null && age > 4 && age < volume().price().rises() ? .45F : 0;
        fallen += Mth.clamp(low - fallen, -.05F, .07F);
        int drops = exposed() || pose == Pose.DEFEAT || pose == Pose.TURN ? 3 : phase();
        for (int i = 0; i < drops && !hidden(); i++) {
            if (random.nextInt(3) == 0) { continue; }
            double angle = random.nextDouble() * Math.TAU, reach = .25 + random.nextDouble() * .35;
            level().addParticle(random.nextInt(3) == 0 ? GLOW : INK, getX() + Math.cos(angle) * reach, getY() + .3 + random.nextDouble() * 1.6, getZ() + Math.sin(angle) * reach, 0, .04, 0);
        }
    }

    private static final DustParticleOptions INK = new DustParticleOptions(new Vector3f(.07F, .03F, .12F), .9F), GLOW = new DustParticleOptions(new Vector3f(.58F, .22F, 1), .7F);

    /** At midnight the dial is around her, and whoever looks at it may have her behind. */
    @Override public net.minecraft.world.phys.AABB getBoundingBoxForCulling() { return pose() == Pose.MIDNIGHT || pose() == Pose.BEAM || pose() == Pose.DROWN || pose() == Pose.INSTANT || phase() == 4 && struck() > 0 ? getBoundingBox().inflate(10, 4, 10) : super.getBoundingBoxForCulling(); }
    @Override public void stopSeenByPlayer(ServerPlayer player) { super.stopSeenByPlayer(player); bar.removePlayer(player); }
    @Override public void remove(RemovalReason reason) { bar.removeAllPlayers(); super.remove(reason); }
    @Override protected void registerGoals() {}
    @Override protected void customServerAiStep() {}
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
    @Override protected void playStepSound(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {}
    @Override protected SoundEvent getAmbientSound() { return null; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.AMETHYST_CLUSTER_HIT; }
    @Override protected SoundEvent getDeathSound() { return null; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 4, state -> {
            Pose pose = pose();
            // Every clip starts from her rest, and a longer blend would make her late for her own blows.
            state.getController().transitionLength(pose == Pose.IDLE ? 5 : 1);
            if (pose == Pose.IDLE) {
                shownSince = Long.MIN_VALUE;
                return state.setAndContinue(state.isMoving() ? GLIDE : CLIPS[0]);
            }
            long since = entityData.get(SINCE);
            if (since != shownSince) {
                shownSince = since;
                state.getController().forceAnimationReset();
            }
            return state.setAndContinue(CLIPS[pose.ordinal()]);
        }));
    }

    private static final RawAnimation GLIDE = RawAnimation.begin().thenLoop("glide");
    private static final RawAnimation[] CLIPS = java.util.Arrays.stream(Pose.values()).map(pose -> pose == Pose.IDLE
            ? RawAnimation.begin().thenLoop(pose.clip) : pose.holds ? RawAnimation.begin().thenPlay(pose.clip).thenLoop(pose.clip + "_hold")
            : RawAnimation.begin().thenPlayAndHold(pose.clip)).toArray(RawAnimation[]::new);

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }
}
