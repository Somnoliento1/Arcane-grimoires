package com.arcanegrimoires.magic;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.net.MageCue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumSet;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * A corrupted mage. He opens his book when he sees someone to fight, and every spell of his is a clip made in Blender: he stops, the clip plays and {@link #act} does what has to happen on each of its ticks.
 */
public abstract class ElementalMageEntity extends Monster implements GeoEntity, GrimoireMage {
    /** @param clip name in the animation file; @param ticks how long it is; @param cooldown ticks until he can repeat it, from its end */
    protected record Technique(String clip, int ticks, int cooldown) {}

    public enum BookPhase { CLOSED, OPENING, OPEN, CLOSING }

    public static final double SIGHT = 24;
    private static final int OPEN_TICKS = 40, CLOSE_TICKS = 24, STAGGER_REST = 30;
    private static final BookPhase[] PHASES = BookPhase.values();
    private static final EntityDataAccessor<Integer> BOOK = SynchedEntityData.defineId(ElementalMageEntity.class, EntityDataSerializers.INT);
    /** The technique he is casting, counting from 1, or 0. */
    private static final EntityDataAccessor<Integer> CASTING = SynchedEntityData.defineId(ElementalMageEntity.class, EntityDataSerializers.INT);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle"), WALK = RawAnimation.begin().thenLoop("walk"),
            OPEN = RawAnimation.begin().thenPlayAndHold("abrir_grimorio"), HOLD = RawAnimation.begin().thenLoop("grimorio_abierto"),
            CLOSE = RawAnimation.begin().thenPlayAndHold("cerrar_grimorio");

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private final List<Technique> techniques;
    private final RawAnimation[] clips;
    private final int[] cooldowns;
    private final String grimoire;
    private int phaseTicks, castTick, rest, last = -1, shots;
    protected LivingEntity victim;

    protected ElementalMageEntity(EntityType<? extends ElementalMageEntity> type, Level level, String grimoire, List<Technique> techniques) {
        super(type, level);
        this.grimoire = grimoire;
        this.techniques = techniques;
        clips = techniques.stream().map(technique -> RawAnimation.begin().thenPlayAndHold(technique.clip())).toArray(RawAnimation[]::new);
        cooldowns = new int[techniques.size()];
        xpReward = 12;
    }

    protected static AttributeSupplier.Builder attributes(double health, double speed) {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.MOVEMENT_SPEED, speed).add(Attributes.FOLLOW_RANGE, SIGHT);
    }

    /** At night in the Overworld, as the first of them. */
    public static <T extends ElementalMageEntity> boolean spawnAtNight(EntityType<T> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (natural(reason)) {
            long clock = Math.floorMod(level.getLevel().getDayTime(), 24000);
            if (level.getLevel().dimension() != Level.OVERWORLD || clock < 13000 || clock >= 23000) { return false; }
        }
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random);
    }

    protected static boolean natural(MobSpawnType reason) { return reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION; }
    static TagKey<Biome> biomes(String mage) { return TagKey.create(Registries.BIOME, com.arcanegrimoires.ArcaneGrimoires.id("has_" + mage)); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(BOOK, BookPhase.CLOSED.ordinal());
        data.define(CASTING, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new KeepDistance());
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, .65));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(5, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, GrimoireMage.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, IronGolem.class, true));
    }

    public BookPhase bookPhase() { return PHASES[entityData.get(BOOK)]; }
    /** Index of the technique being cast, or -1. */
    public int casting() { return entityData.get(CASTING) - 1; }

    @Override public boolean isAlliedTo(Entity entity) { return entity instanceof GrimoireMage || super.isAlliedTo(entity); }

    @Override
    public boolean spellEnemy(LivingEntity entity) {
        if (entity == this || !entity.isAlive() || entity.level() != level() || entity.isSpectator() || isAlliedTo(entity) || entity.isAlliedTo(this)) { return false; }
        if (entity instanceof Player player) { return !player.isCreative(); }
        return entity instanceof IronGolem || entity == getTarget() || entity instanceof Mob mob && mob.getTarget() == this;
    }

    // ---------- what each of them decides ----------
    /** The closest he lets anyone come and the farthest he casts from. */
    protected abstract double near();
    protected abstract double far();
    /** How much he wants to cast it now. Nothing below zero is cast. */
    protected abstract double eagerness(int technique, LivingEntity target, double distance);
    /** One tick of a technique, from 1 to its length. */
    protected abstract void act(ServerLevel level, int technique, int tick);
    /** Until when he keeps turning towards his victim: after that tick, moving aside is enough. */
    protected abstract int locked(int technique);

    /** The spell as his grimoire casts it, aimed at the victim. */
    protected Cast cast() { return new Cast(this, victim, Grimoires.get(grimoire), 1); }

    /** A spell of the players, by its place in the book, with only part of its damage. */
    protected void recite(int slot, float power) {
        var book = Grimoires.get(grimoire);
        book.spells.get(slot).effect().accept(new Cast(this, victim, book, power));
    }

    /** The victim where it will be in a moment, if it keeps running. */
    protected Vec3 ahead(double ticks) {
        Vec3 moved = victim.position().subtract(victim.xo, victim.yo, victim.zo);
        double speed = moved.horizontalDistance();
        double most = speed > .5 ? .5 / speed : 1;
        return victim.position().add(moved.x * ticks * most, 0, moved.z * ticks * most);
    }

    /** Free height over a point, up to the one things fall from. */
    protected double room(Vec3 ground) {
        Vec3 from = ground.add(0, 1.2, 0), to = ground.add(0, 18, 0);
        var roof = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return (roof.getType() == HitResult.Type.MISS ? to : roof.getLocation()).y - ground.y;
    }

    /** From his hand to the middle of his victim, a little ahead of it if it runs. */
    protected Vec3 aim(Vec3 from, double speed) {
        return ahead(distanceTo(victim) / speed * .4).add(0, victim.getBbHeight() * .55, 0).subtract(from).normalize();
    }

    /** Something that flies straight and stops at the first thing it touches. The client moves it alone until it hears where that was. */
    protected Cast shoot(MageCue.Kind kind, Vec3 from, Vec3 way, double speed, double range, double width, BiConsumer<Cast, LivingEntity> hit, SoundEvent end) {
        var cast = cast();
        int id = ++shots;
        MageCue.show(this, kind, id, from, way.scale(speed), (int) Math.ceil(range / speed));
        cast.tracedProjectile(from, way, speed, range, width, struck -> hit.accept(cast, struck), (step, before, after, impact) -> {
            if (!impact) { return; }
            MageCue.show(this, MageCue.Kind.HIT, id, after, Vec3.ZERO, 0);
            cast.sound(end, after, .7F, 1.5F);
        });
        return cast;
    }

    /** Has to be renewed every tick, so that nobody stays held if the spell is lost. */
    protected static void hold(LivingEntity caught) {
        SpellEffects.mark(caught, SpellEffects.Mark.ROOT_GRIP, 2);
        caught.setDeltaMovement(Vec3.ZERO);
        caught.resetFallDistance();
    }

    protected static Vec3 flat(Vec3 way) { return way.multiply(1, 0, 1).normalize(); }

    protected Vec3 facing() { return Vec3.directionFromRotation(0, yBodyRot); }

    /** A point next to his body: to the front, to his right and up. */
    protected Vec3 beside(double front, double right, double up) {
        Vec3 way = facing();
        return position().add(way.x * front - way.z * right, up, way.z * front + way.x * right);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world) || !isAlive()) { return; }
        for (int i = 0; i < cooldowns.length; i++) { if (cooldowns[i] > 0) { cooldowns[i]--; } }
        if (rest > 0) { rest--; }
        if (isNoAi()) { return; }
        if (!SpellEffects.canAttack(this)) {
            interrupt();
            return;
        }
        LivingEntity target = getTarget();
        if (target != null && !spellEnemy(target)) {
            setTarget(null);
            target = null;
        }
        if (casting() >= 0) {
            channel(world);
            return;
        }
        turnPages(target != null);
        if (target == null || bookPhase() != BookPhase.OPEN || rest > 0 || !onGround() && !isInWater()) { return; }
        double distance = distanceTo(target);
        if (distance <= far() && getSensing().hasLineOfSight(target)) { choose(target, distance); }
    }

    private void choose(LivingEntity target, double distance) {
        int best = -1;
        double most = 0;
        for (int i = 0; i < cooldowns.length; i++) {
            if (cooldowns[i] > 0) { continue; }
            double wish = eagerness(i, target, distance);
            if (wish < 0) { continue; }
            wish += random.nextFloat() * 2 - (i == last ? 1.5 : 0) + .01;
            if (best < 0 || wish > most) {
                best = i;
                most = wish;
            }
        }
        if (best >= 0) { begin(best, target); }
    }

    /** Starts a technique at once. */
    public void begin(int technique, LivingEntity target) {
        victim = target;
        last = technique;
        castTick = 0;
        getNavigation().stop();
        entityData.set(CASTING, technique + 1);
    }

    private void channel(ServerLevel world) {
        int technique = casting();
        var spell = techniques.get(technique);
        getNavigation().stop();
        castTick++;
        if (castTick <= locked(technique) && victim.isAlive() && victim.level() == level()) { face(victim.position()); }
        else { setYBodyRot(getYRot()); }
        act(world, technique, castTick);
        if (castTick < spell.ticks()) { return; }
        entityData.set(CASTING, 0);
        cooldowns[technique] = spell.cooldown();
        rest = 8 + random.nextInt(10);
    }

    private void face(Vec3 point) {
        Vec3 way = point.subtract(position());
        if (way.horizontalDistanceSqr() < .01) { return; }
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        setYRot(Mth.approachDegrees(getYRot(), yaw, 24));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
        getLookControl().setLookAt(point.x, point.y + 1.4, point.z, 30, 30);
    }

    /** What he was casting is lost, and he needs a moment before the next one. */
    protected void interrupt() {
        if (casting() < 0) { return; }
        cooldowns[casting()] = Math.max(40, techniques.get(casting()).cooldown() / 2);
        entityData.set(CASTING, 0);
        rest = STAGGER_REST;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        entityData.set(CASTING, 0);
    }

    private void turnPages(boolean engaged) {
        switch (bookPhase()) {
            case CLOSED -> { if (engaged) { book(BookPhase.OPENING, OPEN_TICKS); playSound(SoundEvents.AMETHYST_BLOCK_CHIME, .8F, .7F); } }
            case OPENING -> { if (--phaseTicks <= 0) { book(BookPhase.OPEN, 0); } }
            case OPEN -> { if (!engaged) { book(BookPhase.CLOSING, CLOSE_TICKS); playSound(SoundEvents.BOOK_PUT, .7F, .9F); } }
            case CLOSING -> { if (--phaseTicks <= 0) { book(BookPhase.CLOSED, 0); } }
        }
    }

    private void book(BookPhase phase, int ticks) {
        phaseTicks = ticks;
        entityData.set(BOOK, phase.ordinal());
    }

    /** Walks until he has his victim in reach and backs away from whoever comes too close. */
    private final class KeepDistance extends Goal {
        private int thinking;

        KeepDistance() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override public boolean canUse() { return getTarget() != null && getTarget().isAlive(); }
        @Override public void stop() { getNavigation().stop(); }
        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null || casting() >= 0) { return; }
            getLookControl().setLookAt(target, 30, 30);
            if (bookPhase() != BookPhase.OPEN) {
                getNavigation().stop();
                return;
            }
            if (--thinking > 0) { return; }
            thinking = 10;
            double distance = distanceTo(target);
            if (distance > far() * .8 || !getSensing().hasLineOfSight(target)) { getNavigation().moveTo(target, 1); }
            else if (distance < near()) {
                Vec3 away = DefaultRandomPos.getPosAway(ElementalMageEntity.this, 7, 4, target.position());
                if (away != null) { getNavigation().moveTo(away.x, away.y, away.z, 1.05); }
            } else if (random.nextInt(3) == 0) {
                // Never quite still, so that he is not an easy target.
                Vec3 aside = target.position().subtract(position()).yRot(random.nextBoolean() ? 1.35F : -1.35F).normalize().scale(3);
                getNavigation().moveTo(getX() + aside.x, getY(), getZ() + aside.z, .8);
            }
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 3, state -> {
            int technique = casting();
            return state.setAndContinue(technique >= 0 && technique < clips.length ? clips[technique] : state.isMoving() ? WALK : IDLE);
        }));
        controllers.add(new AnimationController<>(this, "book", 0, state -> switch (bookPhase()) {
            case CLOSED -> PlayState.STOP;
            case OPENING -> state.setAndContinue(OPEN);
            case OPEN -> state.setAndContinue(HOLD);
            case CLOSING -> state.setAndContinue(CLOSE);
        }));
    }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }

}
