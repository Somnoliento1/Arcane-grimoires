package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.net.StoneCue;
import com.arcanegrimoires.net.StoneCue.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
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
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * A warrior of baked clay that fights for its caster. It hits harder than an iron golem, and it tears the caster's
 * pillars out of the ground to throw them. Monsters see it as the iron golem it extends, so they turn on it.
 */
public final class TerracottaColossus extends IronGolem implements GeoEntity {
    public static final int LIFE = 600;
    static final float PUNCH = 16, SLAM = 16, LANCE = 20, BLAST = 12;
    static final double SLAM_RADIUS = 3.5, BLAST_RADIUS = 3.5;
    /** Blocks per tick of a thrown pillar, and what it falls by every tick. */
    static final double SPEED = 1.45, FALL = .045;
    static final double SIGHT = 22, THROW_RANGE = 28, PILLAR_RANGE = 14;
    /** Where the pillar stands while it is being pulled out. The clip holds it at the same distance. */
    static final double GRIP = 2;
    private static final int THROW_REST = 50, SLAM_REST = 110, CHASE_LIMIT = 80;
    private static final double REACH = 1.7;

    /** What it is doing. Every step but NONE plays the clip of the same name; the blow lands on its key tick, which counts the two it takes to blend in. */
    public enum Move {
        NONE(0, 0), RISE(34, 0), PUNCH_RIGHT(21, 12), PUNCH_LEFT(21, 12), SLAM(29, 15), UPROOT(27, 12), THROW(21, 9), CRUMBLE(30, 0);

        public final int ticks, key;
        private final RawAnimation clip = RawAnimation.begin().thenPlayAndHold(name().toLowerCase(Locale.ROOT));

        Move(int ticks, int key) {
            this.ticks = ticks;
            this.key = key;
        }
    }

    private static final Move[] MOVES = Move.values();
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle"), WALK = RawAnimation.begin().thenLoop("walk"),
            CARRY = RawAnimation.begin().thenLoop("carry");
    private static final EntityDataAccessor<Byte> MOVE = SynchedEntityData.defineId(TerracottaColossus.class, EntityDataSerializers.BYTE);
    /** The pillar in its hands, by the number its cues carry, or -1. */
    private static final EntityDataAccessor<Long> HELD = SynchedEntityData.defineId(TerracottaColossus.class, EntityDataSerializers.LONG);
    private static final Map<ServerPlayer, TerracottaColossus> ACTIVE = new IdentityHashMap<>();

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private Cast cast;
    private LivingEntity prey;
    private Pillars.Pillar pillar;
    private BlockState stone;
    private int moveTick, throwRest = 20, slamRest = 40, chase;
    private boolean leftNext;

    public TerracottaColossus(EntityType<? extends TerracottaColossus> type, Level level) { super(type, level); }

    public static AttributeSupplier.Builder createAttributes() {
        return IronGolem.createAttributes()
                .add(Attributes.MAX_HEALTH, 140)
                .add(Attributes.ARMOR, 8)
                .add(Attributes.ATTACK_DAMAGE, PUNCH)
                .add(Attributes.MOVEMENT_SPEED, .26)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.FOLLOW_RANGE, 32);
    }

    static void cast(Cast c) {
        var colossus = ArcaneEntities.TERRACOTTA_COLOSSUS.create(c.level);
        if (colossus == null) {
            c.fail("message.arcane_grimoires.colossus.failed");
            return;
        }
        if (!colossus.stand(c)) {
            c.fail("message.arcane_grimoires.colossus.space");
            return;
        }
        colossus.cast = c;
        colossus.setPlayerCreated(true);
        SpellEffects.ownSummon(c.player, colossus);
        colossus.begin(Move.RISE);
        if (!c.level.addFreshEntity(colossus)) {
            c.fail("message.arcane_grimoires.colossus.failed");
            return;
        }
        var last = ACTIVE.put(c.player, colossus);
        if (last != null) { last.retire(); }
        Vec3 at = colossus.position();
        c.focusVisual(at);
        colossus.erupt(at, 1);
        c.sound(SoundEvents.DEEPSLATE_BREAK, at, 1.6F, .5F);
        c.schedule(LIFE, age -> colossus.isAlive(), colossus::retire, false);
    }

    /** In front of the caster, or beside them where that is blocked. */
    private boolean stand(Cast c) {
        Vec3[] offsets = {c.forward.scale(3.2), c.forward.scale(2.2).add(c.right.scale(2)), c.forward.scale(2.2).subtract(c.right.scale(2)),
                c.right.scale(3), c.right.scale(-3), c.forward.scale(-3)};
        for (Vec3 offset : offsets) {
            Vec3 at = c.ground(c.player.position().add(offset));
            if (Math.abs(at.y - c.player.getY()) > 4) { continue; }
            moveTo(at.x, at.y, at.z, c.player.getYRot(), 0);
            yBodyRot = yHeadRot = getYRot();
            if (c.level.noCollision(this)) { return true; }
        }
        return false;
    }

    static void dismiss(ServerPlayer player) {
        var colossus = ACTIVE.get(player);
        if (colossus != null) { colossus.retire(); }
    }

    // ---- state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MOVE, (byte) 0);
        builder.define(HELD, -1L);
    }

    public Move move() { return MOVES[entityData.get(MOVE)]; }
    public long held() { return entityData.get(HELD); }
    public boolean crumbling() { return isDeadOrDying() || move() == Move.CRUMBLE; }

    private void begin(Move move) {
        entityData.set(MOVE, (byte) move.ordinal());
        moveTick = 0;
    }

    /** Falls apart, whether its time ran out or its caster is gone. */
    void retire() {
        if (isRemoved() || crumbling()) { return; }
        begin(Move.CRUMBLE);
        shatter();
    }

    /** The fire goes out: the sound, the dust, and whatever it was holding. */
    private void shatter() {
        drop();
        playSound(SoundEvents.DECORATED_POT_SHATTER, 1.6F, .5F);
        playSound(SoundEvents.DEEPSLATE_BREAK, 1.2F, .6F);
    }

    private void drop() {
        if (held() < 0) { return; }
        StoneCue.send(cast, Kind.SHATTER, held(), position(), Vec3.ZERO, stone, 2, 1);
        entityData.set(HELD, -1L);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (cast != null) { ACTIVE.remove(cast.player, this); }
    }

    // ---- will

    @Override protected void registerGoals() {}

    @Override
    protected void customServerAiStep() {
        // Without a caster it is a leftover that nobody commands.
        if (cast == null) {
            discard();
            return;
        }
        if (!crumbling() && !cast.validCaster()) { retire(); }
        moveTick++;
        throwRest--;
        slamRest--;
        if (move() != Move.NONE) {
            act();
            if (moveTick < move().ticks) { return; }
            if (move() == Move.CRUMBLE) {
                discard();
                return;
            }
            begin(Move.NONE);
        }
        if (SpellEffects.canAttack(this)) { decide(); }
    }

    private void decide() {
        if (tickCount % 5 == 0 || !worthy(prey)) { prey = choose(); }
        if (prey == null) {
            pillar = null;
            follow();
            return;
        }
        getLookControl().setLookAt(prey, 30, 30);
        if (held() >= 0) {
            if (throwRest <= 0 && distanceToSqr(prey) < THROW_RANGE * THROW_RANGE && clear(prey)) { begin(Move.THROW); }
            else { walk(prey.position()); }
            return;
        }
        double gap = gap(prey);
        if (throwRest <= 0 && pillar == null) {
            // It leaves a fight at arm's length only for a pillar that is right there.
            pillar = Pillars.near(cast.player, position(), PILLAR_RANGE).stream().filter(this::ripe)
                    .filter(p -> gap > REACH || p.foot().distanceToSqr(position()) < 16).findFirst().orElse(null);
            chase = 0;
        }
        if (pillar != null) {
            if (!ripe(pillar) || ++chase > CHASE_LIMIT) {
                pillar = null;
                throwRest = THROW_REST;
            } else if (flat(pillar.foot()) < 2.7 && Math.abs(pillar.foot().y - getY()) < 1.2) { begin(Move.UPROOT); }
            else { walk(pillar.foot()); }
            return;
        }
        if (gap > REACH) {
            walk(prey.position());
            return;
        }
        if (slamRest <= 0) {
            slamRest = SLAM_REST;
            begin(Move.SLAM);
        } else {
            begin(leftNext ? Move.PUNCH_LEFT : Move.PUNCH_RIGHT);
            leftNext = !leftNext;
        }
    }

    private void follow() {
        if (distanceToSqr(cast.player) > 25) { walk(cast.player.position()); }
        else { getNavigation().stop(); }
    }

    private void walk(Vec3 to) {
        if (tickCount % 8 == 0 || getNavigation().isDone()) { getNavigation().moveTo(to.x, to.y, to.z, 1); }
    }

    private double flat(Vec3 to) { return to.subtract(position()).horizontalDistance(); }

    /** Space between both bodies. */
    private double gap(LivingEntity target) {
        return Math.sqrt(getBoundingBox().distanceToSqr(target.getBoundingBox().getCenter())) - target.getBbWidth() * .5;
    }

    private boolean ripe(Pillars.Pillar p) { return p.raised == p.height && p.remaining() > 40 && Pillars.standing(p); }

    private boolean foe(LivingEntity target) {
        return target != this && cast.enemy(target) && !cast.allied(target)
                && !(target instanceof OwnableEntity pet && cast.player.getUUID().equals(pet.getOwnerUUID()));
    }

    private boolean worthy(LivingEntity target) {
        return target != null && foe(target) && !TectonicPrison.jailed(target)
                && target.distanceToSqr(cast.player) < SIGHT * SIGHT * 1.6;
    }

    /** Monsters, and anyone its caster is fighting. It never bothers whoever is just passing by. */
    private LivingEntity choose() {
        var rival = rival();
        var bully = bully();
        return level().getEntitiesOfClass(LivingEntity.class, cast.player.getBoundingBox().inflate(SIGHT, SIGHT * .6, SIGHT),
                        e -> worthy(e) && wanted(e)).stream()
                .sorted(Comparator.comparingDouble(e -> distanceTo(e) - (e == rival ? 9 : e == bully ? 5 : e == prey ? 2 : 0))).limit(8)
                .filter(e -> e == rival || hasLineOfSight(e) || cast.player.hasLineOfSight(e)).findFirst().orElse(null);
    }

    /** The last one its caster hit, and the last one that hit them. */
    private LivingEntity rival() { return recent(cast.player.getLastHurtMob(), cast.player.getLastHurtMobTimestamp()); }
    private LivingEntity bully() { return recent(cast.player.getLastHurtByMob(), cast.player.getLastHurtByMobTimestamp()); }

    private boolean wanted(LivingEntity target) { return target == prey || target == rival() || target == bully() || hostile(target); }

    private LivingEntity recent(LivingEntity target, int when) { return cast.player.tickCount - when < 160 ? target : null; }

    private boolean hostile(LivingEntity target) {
        if (target instanceof Mob mob && (mob.getTarget() == cast.player || mob.getTarget() == this)) { return true; }
        // The arena colossus is fought through its parts, which are not monsters themselves.
        if (target instanceof com.arcanegrimoires.coliseum.ColossusPartEntity) { return true; }
        return target instanceof Enemy && !(target instanceof NeutralMob calm && !calm.isAngry());
    }

    // ---- blows

    private void act() {
        Move move = move();
        getNavigation().stop();
        getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0);
        switch (move) {
            case RISE -> {
                if (moveTick == 4 || moveTick == 7 || moveTick == 10) {
                    Vec3 hand = position().add(side(moveTick == 7 ? -1.1 : 1.1));
                    dust(hand, 18, .3);
                    playSound(SoundEvents.ROOTED_DIRT_BREAK, 1.6F, .6F);
                }
                if (moveTick == 16) { dust(position(), 40, .8); }
                if (moveTick == 26) { playSound(SoundEvents.RAVAGER_ROAR, 1, .55F); }
            }
            case PUNCH_RIGHT, PUNCH_LEFT -> {
                if (moveTick <= move.key && prey != null) { face(prey.position(), 30); }
                if (moveTick == move.key) { punch(); }
            }
            case SLAM -> {
                if (moveTick <= move.key - 3 && prey != null) { face(prey.position(), 25); }
                if (moveTick == move.key) { slam(); }
            }
            case UPROOT -> uproot(move);
            case THROW -> {
                if (moveTick < move.key && prey != null) { face(prey.position(), 40); }
                if (moveTick == move.key) { hurl(); }
            }
            case CRUMBLE -> rubble(moveTick);
            default -> {}
        }
    }

    private void face(Vec3 point, float turn) {
        Vec3 way = point.subtract(position());
        if (way.horizontalDistanceSqr() < .01) { return; }
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        setYRot(Mth.approachDegrees(getYRot(), yaw, turn));
        yBodyRot = yHeadRot = getYRot();
    }

    private Vec3 ahead() { return Vec3.directionFromRotation(0, getYRot()); }

    private Vec3 side(double right) {
        Vec3 ahead = ahead();
        return new Vec3(-ahead.z, 0, ahead.x).scale(right).add(ahead.scale(.6));
    }

    private void dust(Vec3 at, int count, double spread) {
        Pillars.dust(cast.level, Pillars.rock(cast.level, BlockPos.containing(at).below()), at.add(0, .2, 0), count, spread);
    }

    /**
     * Its own blow, so the victim turns on it, but the loot and the experience belong to the caster.
     * Nobody aims it, so whoever is just standing there, like a villager or a cow, is spared.
     */
    private boolean strike(LivingEntity hit, float damage) {
        if (!foe(hit) || !wanted(hit)) { return false; }
        hit.setLastHurtByPlayer(cast.player);
        return hit.hurt(damageSources().mobAttack(this), damage);
    }

    private void punch() {
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, .5F);
        if (prey == null || gap(prey) > REACH + .8 || !strike(prey, PUNCH)) { return; }
        playSound(SoundEvents.IRON_GOLEM_ATTACK, 1.2F, .6F);
        cast.push(prey, ahead().scale(.75).add(0, .3, 0));
    }

    private void slam() {
        Vec3 at = position().add(ahead().scale(1.7));
        erupt(at, 1);
        StoneCue.send(cast, Kind.ECHO, cast.visualSequence, at, new Vec3(SLAM_RADIUS + .5, 0, 0), groundAt(at), 0, 0);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), .9F, .8F);
        playSound(SoundEvents.DECORATED_POT_SHATTER, 1.4F, .5F);
        for (var hit : cast.enemies(at, SLAM_RADIUS)) {
            if (strike(hit, SLAM)) { cast.push(hit, Pillars.outward(at, hit, ahead()).scale(.45).add(0, .5, 0)); }
        }
    }

    private BlockState groundAt(Vec3 at) { return cast.level.getBlockState(BlockPos.containing(at.x, at.y - .5, at.z)); }

    /** Earth thrown up around a point. */
    private void erupt(Vec3 at, int height) {
        BlockState rock = Pillars.column(cast.level, BlockPos.containing(at.x, at.y - .5, at.z), 1).getFirst();
        StoneCue.send(cast, Kind.SHATTER, -2, at, Vec3.ZERO, rock, height, 1);
    }

    // ---- pillars

    private void uproot(Move move) {
        if (moveTick > move.key) { return; }
        if (pillar == null || !Pillars.standing(pillar)) {
            pillar = null;
            begin(Move.NONE);
            return;
        }
        Vec3 foot = pillar.foot();
        face(foot, 45);
        Vec3 away = position().subtract(foot).multiply(1, 0, 1), wanted = foot.add(away.normalize().scale(GRIP)).subtract(position());
        if (moveTick < move.key) {
            Vec3 slide = wanted.multiply(1, 0, 1);
            setDeltaMovement(slide.scale(Math.min(1, .16 / Math.max(.01, slide.length()))).add(0, getDeltaMovement().y, 0));
            if (moveTick == 6 || moveTick == 9) {
                dust(foot, 16, .5);
                playSound(SoundEvents.ROOTED_DIRT_BREAK, 1.4F, .55F);
            }
            return;
        }
        stone = pillar.stone;
        Pillars.uproot(pillar);
        entityData.set(HELD, pillar.id);
        pillar = null;
        Pillars.dust(cast.level, stone, foot.add(0, .3, 0), 60, .6);
        playSound(SoundEvents.DEEPSLATE_BREAK, 1.8F, .5F);
    }

    private Vec3 hands() { return position().add(ahead().scale(.7)).add(0, 3.5, 0); }

    private boolean clear(LivingEntity target) {
        return level().clip(new ClipContext(hands(), target.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this))
                .getType() == HitResult.Type.MISS;
    }

    private void hurl() {
        throwRest = THROW_REST;
        if (held() < 0) { return; }
        long id = held();
        entityData.set(HELD, -1L);
        Vec3 from = hands(), aim = prey != null && prey.isAlive() ? prey.getBoundingBox().getCenter() : from.add(ahead().scale(16)).add(0, -3, 0);
        Vec3 pace = prey == null ? Vec3.ZERO : new Vec3(prey.getX() - prey.xo, 0, prey.getZ() - prey.zo);
        int flight = flight(from.distanceTo(aim));
        Vec3[] state = {from, launch(aim.add(pace.scale(flight)).subtract(from), flight)};
        playSound(SoundEvents.TRIDENT_THROW.value(), 1.8F, .5F);
        MagicRuntime.scheduleWorld(cast.level, 50, age -> fly(id, state, age));
    }

    static int flight(double distance) { return Math.max(2, (int) Math.ceil(distance / SPEED)); }

    /** The speed that covers a distance in so many ticks while it falls. */
    static Vec3 launch(Vec3 distance, int ticks) { return distance.scale(1.0 / ticks).add(0, FALL * (ticks - 1) / 2, 0); }

    /** One tick of the pillar in the air. The colossus may be gone by the time it lands. */
    private boolean fly(long id, Vec3[] state, int age) {
        Vec3 from = state[0], to = from.add(state[1]);
        if (!cast.validCaster() || !cast.level.isInWorldBounds(BlockPos.containing(to))) { return false; }
        var wall = cast.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        Vec3 end = wall.getLocation();
        var struck = cast.projectileContacts(from, end, .7).stream().filter(contact -> foe(contact.entity()) && wanted(contact.entity())).findFirst().orElse(null);
        if (struck != null) { end = struck.point(); }
        boolean landed = struck != null || wall.getType() != HitResult.Type.MISS;
        StoneCue.send(cast, Kind.LANCE, id, from, end, stone, age, landed ? 1 : 0);
        if (!landed) {
            Pillars.dust(cast.level, stone, end, 3, .3);
            state[0] = to;
            state[1] = state[1].add(0, -FALL, 0);
            return true;
        }
        land(id, end, state[1], struck == null ? null : struck.entity());
        return false;
    }

    private void land(long id, Vec3 at, Vec3 course, LivingEntity struck) {
        var floor = cast.level.clip(new ClipContext(at.add(0, .3, 0), at.add(0, -4, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        Vec3 foot = floor.getType() == HitResult.Type.MISS ? at : floor.getLocation();
        StoneCue.send(cast, Kind.SHATTER, id, foot, Vec3.ZERO, stone, 2, 1);
        Pillars.dust(cast.level, stone, at, 90, .8);
        cast.sound(SoundEvents.GENERIC_EXPLODE.value(), at, 1.3F, .75F);
        cast.sound(SoundEvents.DEEPSLATE_BREAK, at, 1.8F, .5F);
        if (struck != null && strike(struck, LANCE)) { cast.push(struck, course.multiply(1, 0, 1).normalize().scale(.8).add(0, .35, 0)); }
        for (var hit : cast.enemies(at, BLAST_RADIUS)) {
            if (hit != struck && strike(hit, BLAST)) { cast.push(hit, Pillars.outward(at, hit, cast.forward).scale(.55).add(0, .32, 0)); }
        }
        // A pillar thrown at another one breaks it too.
        var other = Pillars.struck(cast.player, at, course);
        if (other != null) { Pillars.detonate(cast, other, EarthSpells.SHARD_DAMAGE, EarthSpells.SHARD_RADIUS); }
    }

    // ---- body

    /** Its caster and their allies cannot hurt it by accident. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && (move() == Move.CRUMBLE || cast != null
                && source.getEntity() instanceof LivingEntity attacker && cast.allied(attacker))) { return false; }
        return super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (cast != null) { shatter(); }
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        if (level().isClientSide() || isRemoved()) { return; }
        rubble(deathTime);
        if (deathTime >= Move.CRUMBLE.ticks) { remove(RemovalReason.KILLED); }
    }

    /** The arms, the head and the chest hit the ground one after another. */
    private void rubble(int tick) {
        if (tick != 13 && tick != 16 && tick != 18 || !(level() instanceof ServerLevel level)) { return; }
        Pillars.dust(level, Blocks.TERRACOTTA.defaultBlockState(), position().add(0, .4, 0), 45, .9);
        playSound(SoundEvents.DECORATED_POT_SHATTER, 1.2F, .45F + tick * .01F);
    }

    /** While it acts, the body turns with the blow instead of trailing behind the head. */
    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                if (move() == Move.NONE) { super.clientTick(); }
                else { yBodyRot = yHeadRot = getYRot(); }
            }
        };
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide() || crumbling() || move() == Move.RISE || tickCount % 3 != 0) { return; }
        // Smoke from the tall chimney on its back.
        float yaw = yBodyRot * Mth.DEG_TO_RAD;
        double x = -.62, z = -.85;
        level().addParticle(ParticleTypes.SMOKE, getX() - x * Mth.cos(yaw) - z * Mth.sin(yaw), getY() + 3, getZ() - x * Mth.sin(yaw) + z * Mth.cos(yaw),
                0, .03, 0);
    }

    @Override protected void doPush(Entity other) { other.push(this); }
    @Override public boolean canAttackType(EntityType<?> type) { return true; }
    @Override protected InteractionResult mobInteract(Player player, InteractionHand hand) { return InteractionResult.PASS; }
    @Override public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }
    @Override protected boolean shouldDropLoot() { return false; }
    @Override public boolean shouldDropExperience() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public int getMaxHeadYRot() { return 45; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(3, 2, 3); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.DECORATED_POT_HIT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.DECORATED_POT_SHATTER; }
    @Override public float getVoicePitch() { return .5F + random.nextFloat() * .1F; }
    @Override protected void playStepSound(BlockPos pos, BlockState state) { playSound(SoundEvents.RAVAGER_STEP, .5F, .7F); }

    // ---- clips

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement", 4, state -> {
            if (crumbling() || move() != Move.NONE) {
                state.getController().forceAnimationReset();
                return PlayState.STOP;
            }
            return state.setAndContinue(state.isMoving() ? WALK : IDLE);
        }));
        controllers.add(new AnimationController<>(this, "arms", 0, state ->
                held() >= 0 && move() == Move.NONE && !crumbling() ? state.setAndContinue(CARRY) : PlayState.STOP));
        controllers.add(new AnimationController<>(this, "action", 0, state -> {
            Move move = crumbling() ? Move.CRUMBLE : move();
            if (move == Move.NONE) {
                state.getController().forceAnimationReset();
                return PlayState.STOP;
            }
            // It comes out of the ground at once; everything else starts from the pose it is in.
            state.getController().transitionLength(move == Move.RISE || move == Move.THROW ? 0 : 2);
            return state.setAndContinue(move.clip);
        }));
    }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }
}
