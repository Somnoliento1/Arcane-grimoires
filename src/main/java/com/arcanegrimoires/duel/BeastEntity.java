package com.arcanegrimoires.duel;

import com.arcanegrimoires.duel.BeastMoves.Move;
import com.arcanegrimoires.duel.DuelCue.Shape;
import com.arcanegrimoires.dungeon.Dungeons;
import com.arcanegrimoires.magic.SpellEffects;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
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
 * The body that the ten beasts share: it fights everyone inside its circle, a phase after another, and some of its moves leave it
 * exposed. What each one does is in {@link BeastMoves}, and how hard it is, in its {@link Beast.Tier}.
 */
public final class BeastEntity extends Monster implements GeoEntity, Duelist {
    /** What each companion takes off the damage it receives. */
    private static final float PER_COMPANION = .5F;
    private static final float EXPOSED_BLOWS = 1.5F;
    private static final int LEAVE_AFTER = 400, MEMORY = 24;
    /** Degrees that it can turn in a tick, and how far off it may be looking when it starts a move. */
    private static final float TURN = 13, READY = 50;
    /** Nets, frosts and stuns hold it for this long, and then not again for a while. */
    private static final int HELD_TICKS = 30, HELD_GRACE = 200;
    private static final SpellEffects.Mark[] BONDS = {SpellEffects.Mark.FROZEN, SpellEffects.Mark.DAZED, SpellEffects.Mark.MAGMA_STUN, SpellEffects.Mark.NETTED, SpellEffects.Mark.ROOT_GRIP};

    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(BeastEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> SINCE = SynchedEntityData.defineId(BeastEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(BeastEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> HOME = SynchedEntityData.defineId(BeastEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Boolean> EXPOSED = SynchedEntityData.defineId(BeastEntity.class, EntityDataSerializers.BOOLEAN);

    public final Beast beast;
    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bar;
    private final List<Move> moves;
    private final int[] waits;

    DuelMagic magic;
    private Move move, lastMove;
    private int moveTick, rest, away, held, exposed, raging;
    private Vec3 aim = new Vec3(0, 0, 1), spot = Vec3.ZERO, landing = Vec3.ZERO, side = new Vec3(1, 0, 0), home;
    private Vec3 glideFrom, glideTo;
    private int glideTick, glideTicks, glideDelay;
    private double glideHeight;
    private boolean entered;
    /** Where each of its foes has been in the last ticks. */
    private final Map<UUID, Deque<Vec3>> trails = new HashMap<>();
    private int defeatTick = -1;
    private DamageSource lastBlow;
    /** Client: the pose that its controller is playing. */
    private long shownSince = Long.MIN_VALUE;

    public BeastEntity(EntityType<? extends BeastEntity> type, Level level, Beast beast) {
        super(type, level);
        this.beast = beast;
        moves = BeastMoves.of(beast);
        waits = new int[moves.size()];
        bar = new ServerBossEvent(Component.translatable("entity.arcane_grimoires." + beast.id).withStyle(style -> style.withColor(beast.color)), beast.bar,
                beast.tier.phases < 2 ? BossEvent.BossBarOverlay.PROGRESS : beast.tier.phases == 3 ? BossEvent.BossBarOverlay.NOTCHED_6 : BossEvent.BossBarOverlay.NOTCHED_12);
        xpReward = beast.tier.experience;
        noPhysics = true;
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes(Beast beast) {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, beast.tier.health).add(Attributes.ARMOR, beast.tier.armor).add(Attributes.ARMOR_TOUGHNESS, beast.tier.armor * .4)
                .add(Attributes.MOVEMENT_SPEED, .3).add(Attributes.FOLLOW_RANGE, 48).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.ATTACK_DAMAGE, 12 * beast.tier.power);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACT, 0);
        builder.define(SINCE, 0L);
        builder.define(PHASE, 1);
        builder.define(HOME, new Vector3f());
        builder.define(EXPOSED, false);
    }

    @Override public Act act() { return Act.at(entityData.get(ACT)); }
    @Override public float actAge(float partial) { return Math.max(0, level().getGameTime() - entityData.get(SINCE) + partial); }
    public int phase() { return entityData.get(PHASE); }
    public boolean exposed() { return entityData.get(EXPOSED); }
    public Vec3 home() { return home != null ? home : new Vec3(entityData.get(HOME)); }

    // ---------- arrival ----------

    /** Both a new one and one that comes back with its chunk find their bearings here. */
    private void awaken() {
        magic = new DuelMagic(this, beast.style, this::foe);
        magic.power = beast.tier.power;
        if (home == null) { home = magic.ground(position()); }
        entityData.set(HOME, home.toVector3f());
        aim = Vec3.directionFromRotation(0, getYRot());
        if (entered) { rest = 40; return; }
        entered = true;
        pose(Act.ENTER);
        rest = Act.ENTER.ticks;
        magic.cue(Shape.CIRCLE, home, home, 6, 0, 26, 18);
        magic.sound(magic.landing(), home, 2, .6F);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Phase", phase());
        tag.putBoolean("Entered", entered);
        if (home != null) {
            tag.putDouble("HomeX", home.x);
            tag.putDouble("HomeY", home.y);
            tag.putDouble("HomeZ", home.z);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Phase")) { entityData.set(PHASE, Mth.clamp(tag.getInt("Phase"), 1, beast.tier.phases)); }
        entered = tag.getBoolean("Entered");
        if (tag.contains("HomeX")) { home = new Vec3(tag.getDouble("HomeX"), tag.getDouble("HomeY"), tag.getDouble("HomeZ")); }
    }

    private boolean foe(LivingEntity living) {
        return living instanceof ServerPlayer player && player.isAlive() && !player.isSpectator() && !player.isCreative()
                && DuelMagic.flat(player.position(), home) < BeastMoves.ARENA * 2 && Math.abs(player.getY() - home.y) < 40;
    }

    /** Everyone it is fighting, the closest first. */
    List<ServerPlayer> foes() {
        return ((ServerLevel) level()).getPlayers(this::foe).stream().sorted(Comparator.comparingDouble(this::distanceToSqr)).toList();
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
    /** Looks towards the half of the circle that is lost first. */
    Vec3 side() { return side; }
    Vec3 ahead(double distance) { return position().add(aim.scale(distance)); }
    Vec3 hand() { return position().add(0, beast.mouth, 0).add(aim.scale(beast.reach)); }
    float wobble(float width) { return (random.nextFloat() - .5F) * width; }
    LivingEntity anyone() {
        var foes = foes();
        return foes.isEmpty() ? getTarget() == null ? this : getTarget() : foes.get(random.nextInt(foes.size()));
    }

    Vec3 toTarget() {
        LivingEntity target = getTarget();
        return target == null ? aim : target.getBoundingBox().getCenter().subtract(hand()).normalize();
    }

    Vec3 scatter(Vec3 middle, double from, double to) {
        double angle = random.nextDouble() * Math.TAU, far = Mth.lerp(random.nextDouble(), from, to);
        return middle.add(Math.cos(angle) * far, 0, Math.sin(angle) * far);
    }

    void volley(int count, double spread, double speed, double turn, float damage) {
        Vec3 way = toTarget();
        magic.fan(hand(), new Vec3(aim.x, Mth.clamp(way.y, -.5, .5), aim.z).normalize(), count, spread, speed, turn, damage, getTarget());
    }

    /** Where someone was a moment ago. */
    Vec3 past(LivingEntity foe) {
        var trail = trails.get(foe.getUUID());
        return trail == null || trail.isEmpty() ? foe.position() : trail.getFirst();
    }

    /** Turns towards its target, as fast as such a body can. */
    void turn() { face(spot, TURN); }
    void snap() { face(getTarget() == null ? spot : getTarget().position(), 180); }

    void leap(Vec3 at, int ticks, double height) {
        landing = magic.ground(within(at, 3));
        glide(landing, ticks, height, 0);
        playSound(magic.voice(), 2, .6F);
    }

    /** Announces a straight way, and runs through it when the blow lands. */
    void charge(double length, int delay, int ticks, double halfWidth, float damage) {
        Vec3 to = within(ahead(length), 2);
        magic.line(position(), to, halfWidth, delay, damage);
        landing = magic.ground(to);
        glide(landing, ticks, 0, Math.max(0, delay - ticks / 3));
    }

    /** The closest place to this one inside its circle. */
    private Vec3 within(Vec3 at, double margin) {
        Vec3 out = at.subtract(home).multiply(1, 0, 1);
        double most = BeastMoves.ARENA - margin;
        return out.length() <= most ? at : home.add(out.normalize().scale(most)).with(net.minecraft.core.Direction.Axis.Y, at.y);
    }

    void blinkBehind(double distance) {
        LivingEntity target = getTarget();
        if (target != null) { appear(target.position().add(Vec3.directionFromRotation(0, target.getYRot()).scale(-distance))); }
    }

    void returnHome() { if (DuelMagic.flat(position(), home) > 1.5) { appear(home); } }

    private void appear(Vec3 at) {
        Vec3 to = magic.ground(within(at, 2));
        magic.cue(Shape.BLINK, position(), to, 1, 0, 0, 14);
        teleportTo(to.x, to.y, to.z);
        magic.sound(magic.voice(), to, 1.6F, .6F);
    }

    /** Chooses the line that splits the circle: whoever it is looking at has to move first. */
    void divide() {
        Vec3 way = spot.subtract(home).multiply(1, 0, 1);
        side = (way.lengthSqr() < .01 ? aim : way.normalize()).yRot(wobble(1.2F));
    }

    void expose(int ticks) {
        exposed = Math.max(exposed, ticks);
        entityData.set(EXPOSED, true);
    }

    // ---------- the fight ----------

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel) || !isAlive()) { return; }
        if (magic == null) { awaken(); }
        setDeltaMovement(Vec3.ZERO);
        if (defeatTick >= 0) { fall(); return; }
        if (act() == Act.BOW) {
            if (actAge(0) >= Act.BOW.ticks) { discard(); }
            return;
        }
        bar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
        List<ServerPlayer> foes = foes();
        if (foes.isEmpty()) {
            setTarget(null);
            // Whoever comes back finds a new attack, never half of one.
            if (move != null || act() != Act.IDLE && act() != Act.ENTER) { calm(); }
            settle();
            if (++away >= LEAVE_AFTER) { leave(); }
            return;
        }
        away = 0;
        remember(foes);
        if (bound() || isNoAi()) { return; }
        if (!(getTarget() instanceof ServerPlayer player) || !foe(player)) { setTarget(foes.get(random.nextInt(foes.size()))); }
        spot = getTarget().position();
        for (int i = 0; i < waits.length; i++) { if (waits[i] > 0) { waits[i]--; } }
        if (exposed > 0 && --exposed == 0) { entityData.set(EXPOSED, false); }
        if (glideTo != null) { advanceGlide(); }

        if (act() == Act.STAGGER || act() == Act.ENTER) {
            settle();
            holdFacing();
            if (act() == Act.ENTER && rest == Act.ENTER.ticks - Act.ENTER.impact) { roar(foes); }
            if (--rest <= 0) { pose(Act.IDLE); rest = 8; }
            return;
        }
        if (raging > 0) { rage(); return; }
        if (phase() < beast.tier.phases && getHealth() <= getMaxHealth() * beast.ends(phase())) { enrage(foes); return; }
        if (move != null) { advanceMove(); return; }
        if (rest > 0) { rest--; }
        else if (choose(foes)) { return; }
        prowl();
    }

    private void roar(List<ServerPlayer> foes) {
        playSound(SoundEvents.ENDER_DRAGON_GROWL, 2, 1.25F - beast.height * .1F);
        for (ServerPlayer player : foes) {
            player.connection.send(new ClientboundSetTitlesAnimationPacket(8, 50, 16));
            player.connection.send(new ClientboundSetSubtitleTextPacket(line(beast.id + ".subtitle").withStyle(ChatFormatting.GRAY)));
            player.connection.send(new ClientboundSetTitleTextPacket(getTypeName().copy().withStyle(style -> style.withColor(beast.color))));
        }
    }

    private void remember(List<ServerPlayer> foes) {
        for (ServerPlayer foe : foes) {
            var trail = trails.computeIfAbsent(foe.getUUID(), id -> new ArrayDeque<>());
            trail.addLast(foe.position());
            if (trail.size() > MEMORY) { trail.removeFirst(); }
        }
    }

    /** A phase ends with a roar that nothing hurts, and the next one starts with what it brings. */
    private void enrage(List<ServerPlayer> foes) {
        move = null;
        glideTo = null;
        magic.hush();
        exposed = 0;
        entityData.set(EXPOSED, false);
        entityData.set(PHASE, phase() + 1);
        raging = Act.RAISE.ticks;
        pose(Act.RAISE);
        playSound(SoundEvents.ENDER_DRAGON_GROWL, 2, 1.1F - beast.height * .1F);
        magic.shatter(position().add(0, beast.height * .6, 0), 4);
        foes.forEach(foe -> foe.displayClientMessage(Component.translatable("beast.arcane_grimoires.rage", getTypeName()).withStyle(style -> style.withColor(beast.color)), true));
    }

    private void rage() {
        settle();
        turn();
        if (raging == Act.RAISE.ticks - 8) { magic.wave(position(), 16, 10, 8); }
        if (--raging > 0) { return; }
        for (int i = 0; i < moves.size(); i++) { if (moves.get(i).from() == phase()) { start(i); return; } }
        pose(Act.IDLE);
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
        if (rest == 0) {
            setTarget(foes.get(random.nextInt(foes.size())));
            spot = getTarget().position();
            rest = -1;
        }
        // It has to face someone before it does anything to them.
        if (off(spot) > READY && --rest > -20) { return false; }
        double distance = DuelMagic.flat(position(), spot), best = 0;
        int chosen = -1;
        for (int i = 0; i < waits.length; i++) {
            Move each = moves.get(i);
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
        lastMove = move = moves.get(index);
        waits[index] = move.again();
        moveTick = 0;
        turn();
        pose(move.act());
    }

    /** For the test command: the next thing it does is this. */
    boolean perform(String name) {
        for (int i = 0; i < waits.length; i++) {
            if (moves.get(i).name().equals(name) && magic != null && defeatTick < 0 && raging == 0 && getTarget() != null) {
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
        if (++moveTick < move.ticks()) { return; }
        int open = move.open();
        move = null;
        rest = Math.max(4, beast.tier.rest - 3 * (phase() - 1));
        if (open == 0) { pose(Act.IDLE); return; }
        rest = open;
        expose(open);
        pose(Act.STAGGER);
        playSound(SoundEvents.SHIELD_BREAK, 1.4F, .6F);
        for (ServerPlayer foe : foes()) { foe.displayClientMessage(Component.translatable("beast.arcane_grimoires.exposed").withStyle(ChatFormatting.GOLD), true); }
    }

    private void calm() {
        move = null;
        glideTo = null;
        raging = 0;
        exposed = 0;
        entityData.set(EXPOSED, false);
        pose(Act.IDLE);
        rest = beast.tier.rest;
    }

    /** Between moves it goes after its target without ever leaving its circle. */
    private void prowl() {
        if (act() != Act.IDLE) { pose(Act.IDLE); }
        turn();
        double gap = DuelMagic.flat(position(), spot), close = beast.width * .5 + 2;
        // It walks where it looks, so it comes round instead of sliding.
        if (gap > close && off(spot) < 70) {
            Vec3 next = within(position().add(aim.scale(Math.min(gap - close, beast.speed * (1 + .12 * (phase() - 1))))), 2);
            setPos(next.x, getY(), next.z);
        }
        settle();
    }

    /** Sinks or rises smoothly to the floor. */
    private void settle() {
        double floor = magic.ground(position()).y;
        setPos(getX(), Mth.lerp(.25, getY(), Mth.clamp(floor, home.y - 12, home.y + 12)), getZ());
    }

    private void glide(Vec3 to, int ticks, double height, int delay) {
        glideTo = to;
        glideTicks = ticks;
        glideTick = 0;
        glideHeight = height;
        glideDelay = delay;
        glideFrom = position();
    }

    private void advanceGlide() {
        if (glideDelay > 0) { glideDelay--; return; }
        float t = ++glideTick / (float) glideTicks;
        setPos(glideFrom.lerp(glideTo, t).add(0, 4 * glideHeight * t * (1 - t), 0));
        if (glideTick >= glideTicks) { glideTo = null; }
    }

    private static float yaw(Vec3 way) { return (float) Math.toDegrees(Mth.atan2(-way.x, way.z)); }

    /** Degrees between where it looks and a place. */
    private float off(Vec3 at) {
        Vec3 way = at.subtract(position());
        return way.horizontalDistanceSqr() < 1 ? 0 : Math.abs(Mth.wrapDegrees(yaw(way) - yaw(aim)));
    }

    private void face(Vec3 at, float most) {
        Vec3 way = at.subtract(position());
        if (way.horizontalDistanceSqr() > .01) { aim = Vec3.directionFromRotation(0, Mth.approachDegrees(yaw(aim), yaw(way), most)); }
        holdFacing();
    }

    private void holdFacing() {
        float yaw = yaw(aim);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    // ---------- blows ----------

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        // Only what somebody does can hurt it: no lava, falls, walls or lightning from the sky.
        return super.isInvulnerableTo(source) || !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && source.getEntity() == null;
    }

    static float share(int foes) { return 1 / (1 + PER_COMPANION * Mth.clamp(foes - 1, 0, 7)); }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) { return super.hurt(source, amount); }
        if (magic == null || defeatTick >= 0 || act() == Act.ENTER || act() == Act.BOW || amount <= 0 || isInvulnerableTo(source)) { return false; }
        Entity attacker = source.getEntity();
        boolean outside = attacker == null || DuelMagic.flat(attacker.position(), home) > BeastMoves.ARENA + 1;
        if (outside || raging > 0) {
            if (invulnerableTime <= 10) {
                invulnerableTime = 20;
                playSound(SoundEvents.AMETHYST_BLOCK_HIT, 1.6F, .6F);
                if (outside && attacker instanceof ServerPlayer player) { player.displayClientMessage(line("outside").withStyle(style -> style.withColor(beast.color)), true); }
            }
            return false;
        }
        boolean hit = super.hurt(source, amount * share(foes().size()) * (exposed > 0 ? EXPOSED_BLOWS : 1));
        if (hit) { lastBlow = source; }
        return hit;
    }

    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) { super.actuallyHurt(source, amount); return; }
        super.actuallyHurt(source, Math.min(amount, getMaxHealth() * beast.tier.guard));
        // However hard they hit, no phase is skipped.
        if (phase() < beast.tier.phases) { setHealth(Math.max(getHealth(), getMaxHealth() * beast.ends(phase()))); }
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
        magic.hush();
        pose(Act.DEFEAT);
        bar.setProgress(0);
        playSound(SoundEvents.ENDER_DRAGON_HURT, 2, .6F);
        magic.sound(SoundEvents.BEACON_DEACTIVATE, position(), 2, .5F);
    }

    private void fall() {
        settle();
        if (++defeatTick < Act.DEFEAT.ticks) { return; }
        magic.cue(Shape.SHATTER, position().add(0, 1.6, 0), position(), 5, 0, 0, 24);
        magic.sound(SoundEvents.GENERIC_EXPLODE.value(), position(), 2, .7F);
        for (ServerPlayer player : foes()) { player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1, .9F); }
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

    private void leave() {
        // In its dungeon it goes back to wait for whoever crosses the gate.
        if (Dungeons.inside(level())) { away = 0; setHealth(getMaxHealth()); entityData.set(PHASE, 1); return; }
        magic.hush();
        pose(Act.BOW);
    }

    private static MutableComponent line(String key) { return Component.translatable("beast.arcane_grimoires." + key); }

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
    @Override protected SoundEvent getDeathSound() { return null; }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return switch (beast) {
            case SALAMANDER, HYDRA -> SoundEvents.HOGLIN_HURT;
            case ROC -> SoundEvents.PHANTOM_HURT;
            case TITAN -> SoundEvents.IRON_GOLEM_HURT;
            case LEVIATHAN -> SoundEvents.ELDER_GUARDIAN_HURT;
            case BEHEMOTH -> SoundEvents.RAVAGER_HURT;
            case DRAGON -> SoundEvents.ENDER_DRAGON_HURT;
            case WOLF -> SoundEvents.WOLF_HURT;
            case SPHINX -> SoundEvents.AMETHYST_CLUSTER_HIT;
            case SOVEREIGN -> SoundEvents.WARDEN_HURT;
        };
    }

    @Override protected float getSoundVolume() { return 1.4F; }
    @Override public float getVoicePitch() { return .7F + random.nextFloat() * .15F; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 5, state -> {
            Act act = act();
            if (act == Act.IDLE) {
                shownSince = Long.MIN_VALUE;
                return state.setAndContinue(state.isMoving() ? WALK : IDLE_CLIP);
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
    private static final RawAnimation IDLE_CLIP = RawAnimation.begin().thenLoop(CLIP + "idle"), WALK = RawAnimation.begin().thenLoop(CLIP + "walk"),
            AURA = RawAnimation.begin().thenLoop(CLIP + "aura");
    private static final RawAnimation[] CLIPS = java.util.Arrays.stream(Act.values()).map(act -> act.loops()
            ? RawAnimation.begin().thenLoop(CLIP + act.clip) : RawAnimation.begin().thenPlayAndHold(CLIP + act.clip)).toArray(RawAnimation[]::new);

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }
}