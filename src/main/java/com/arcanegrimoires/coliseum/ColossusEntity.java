package com.arcanegrimoires.coliseum;

import com.arcanegrimoires.coliseum.ColossusPartEntity.Kind;
import com.arcanegrimoires.coliseum.ColossusPose.Act;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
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
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * The third wave: a giant buried to the waist. Its ribs guard the core. Break both forearms, best while a fist is stuck
 * in the ground, and it collapses with the core open. When it gets up the arms are whole again and it hits faster.
 */
public final class ColossusEntity extends Monster implements GeoEntity, ArenaFighter {
    static final float ARM_HEALTH = 60;
    static final float ARM_SHARE = .35F, HEAD_SHARE = .5F, BODY_SHARE = .12F, CORE_SHARE = 1.5F;
    /** No single blow takes more than this part of its health, so the fight always has its falls. */
    static final float BLOW_LIMIT = .12F;
    private static final double RANGE = 34, CLOSE = 9.4, WAVE_SPEED = .5, WAVE_END = 19;
    private static final float SLAM_DAMAGE = 14, SWEEP_DAMAGE = 10, QUAKE_DAMAGE = 9, BOULDER_BLOW = 34;
    private static final byte WAVE_EVENT = 70;
    private static final ParticleOptions SAND = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState());
    private static final ParticleOptions BONES = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BONE_BLOCK.defaultBlockState());
    private static final ParticleOptions WARNING = new DustParticleOptions(new Vector3f(1, .24F, .1F), 1.8F);

    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(ColossusEntity.class, EntityDataSerializers.INT);
    /** The game time at which the act began. */
    private static final EntityDataAccessor<Long> SINCE = SynchedEntityData.defineId(ColossusEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> AIM = SynchedEntityData.defineId(ColossusEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> BLOW_SIDE = SynchedEntityData.defineId(ColossusEntity.class, EntityDataSerializers.INT);
    /** Bit 0 for the right forearm and bit 1 for the left one. */
    private static final EntityDataAccessor<Integer> BROKEN = SynchedEntityData.defineId(ColossusEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
    private final List<ColossusPartEntity> parts = new ArrayList<>();
    private final float[] arms = {ARM_HEALTH, ARM_HEALTH};
    private final Set<UUID> swept = new HashSet<>();
    private float armHealth = ARM_HEALTH;
    /** Until when a forearm shrugs off more blows, like the pause after any hurt. */
    private final int[] armGrace = new int[2];
    /** How many times it has been knocked out. */
    private int falls;
    private int wait = 30;
    private Act last = Act.IDLE;
    private int repeats;
    private int waveTick = -1;
    private BlockPos arena;
    // Both sides keep their own clock. The client only corrects its own when it drifts.
    private int actTick;
    /** For the renderer: the pose shown when the act changed, to fade from it. */
    public ColossusPose shown, faded;
    public float turnedFrom = Float.NaN;
    private int fade = 99;

    public ColossusEntity(EntityType<? extends ColossusEntity> type, Level level) {
        super(type, level);
        xpReward = 200;
        noPhysics = true;
        setNoGravity(true);
        bar.setVisible(false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 400)
                .add(Attributes.ARMOR, 4)
                .add(Attributes.MOVEMENT_SPEED, 0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.FOLLOW_RANGE, 40);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACT, Act.EMERGE.ordinal());
        builder.define(SINCE, -1L);
        builder.define(AIM, 6F);
        builder.define(BLOW_SIDE, 1);
        builder.define(BROKEN, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (!SINCE.equals(key) || !level().isClientSide()) return;
        int now = (int) Math.max(0, level().getGameTime() - entityData.get(SINCE));
        if (now < actTick || now > actTick + 6) {
            faded = shown;
            fade = 0;
        }
        actTick = now;
    }

    // ---------- shared state ----------

    public Act act() { return Act.values()[entityData.get(ACT)]; }
    public int actTick() { return actTick; }
    public double aim() { return entityData.get(AIM); }
    public int blowSide() { return entityData.get(BLOW_SIDE); }
    public boolean broken(int side) { return (entityData.get(BROKEN) & bit(side)) != 0; }
    public int fade() { return fade; }
    private static int bit(int side) { return side > 0 ? 1 : 2; }
    private static int index(int side) { return side > 0 ? 0 : 1; }

    public ColossusPose pose(float partial) { return ColossusPose.of(act(), actTick + partial, aim(), blowSide(), tickCount + partial); }

    /** From the lengths of ColossusPose to the world. */
    public Vec3 world(Vec3 local) {
        double yaw = Math.toRadians(getYRot()), sin = Math.sin(yaw), cos = Math.cos(yaw);
        return position().add(-cos * local.x + sin * local.z, local.y, -sin * local.x - cos * local.z);
    }

    private Vec3 local(Vec3 world) {
        Vec3 off = world.subtract(position());
        double yaw = Math.toRadians(getYRot()), sin = Math.sin(yaw), cos = Math.cos(yaw);
        return new Vec3(-cos * off.x - sin * off.z, off.y, sin * off.x - cos * off.z);
    }

    Vec3 head() { return world(place(pose(0), Kind.HEAD, 0)); }

    /** The middle of a part. */
    static Vec3 place(ColossusPose pose, Kind kind, int side) {
        return switch (kind) {
            case HAND -> pose.arm(side).along(-.9);
            case FOREARM -> pose.arm(side).along(2);
            case CORE -> pose.trunk(0, 4.6, -.9);
            case BODY -> pose.trunk(0, 2.2, .1);
            case HEAD -> {
                double nod = Math.toRadians(pose.lean + pose.head), twist = Math.toRadians(pose.twist);
                double up = 1.7 * Math.cos(nod), back = -1.7 * Math.sin(nod);
                yield pose.trunk(0, ColossusPose.HEAD_Y, .1).add(back * Math.sin(twist), up, back * Math.cos(twist));
            }
        };
    }

    // ---------- life ----------

    /** Ties it to a trial, like the gladiators. */
    void fightFor(BlockPos altar, int players) {
        arena = altar.immutable();
        setPersistenceRequired();
        var health = getAttribute(Attributes.MAX_HEALTH);
        int more = Mth.clamp(players - 1, 0, 4);
        health.setBaseValue(health.getBaseValue() + 130 * more);
        setHealth(getMaxHealth());
        armHealth = ARM_HEALTH + 18 * more;
        arms[0] = arms[1] = armHealth;
    }

    private void begin(Act next) {
        actTick = 0;
        entityData.set(ACT, next.ordinal());
        entityData.set(SINCE, level().getGameTime(), true);
        swept.clear();
    }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        actTick++;
        fade++;
        yBodyRot = yBodyRotO = yHeadRot = yHeadRotO = getYRot();
        if (level() instanceof ServerLevel level) serverStep(level);
        else if (waveTick >= 0) drawWave();
    }

    private void serverStep(ServerLevel level) {
        if (entityData.get(SINCE) < 0) begin(Act.EMERGE);
        // Whatever stops its ticks also stops the act, so the clients are told again when it began.
        long since = level.getGameTime() - actTick;
        if (Math.abs(since - entityData.get(SINCE)) > 2) entityData.set(SINCE, since);
        if (arena != null && tickCount % 40 == 0 && level.isLoaded(arena) && isAlive()
                && !(level.getBlockEntity(arena) instanceof ColiseumAltarEntity altar && altar.counts(getUUID()))) {
            vanish();
            return;
        }
        bar.setProgress(getHealth() / getMaxHealth());
        if (!isDeadOrDying()) act(level);
        rollWave(level);
        moveParts(level);
    }

    private void act(ServerLevel level) {
        Act act = act();
        switch (act) {
            case IDLE -> think();
            case EMERGE -> emerge(level);
            case SLAM -> slam(level);
            case SWEEP -> sweep(level);
            case HURL -> hurl(level);
            case QUAKE -> quake(level);
            case ROAR -> { if (actTick == 14) roar(level); }
            case DAZE -> { if (actTick == 15) for (int side : new int[]{1, -1}) if (!broken(side)) thud(level, hand(side), 1.4); }
            case KNOCKOUT -> knockout(level);
            case RISE -> {
                if (actTick == 14) mend(level);
            }
            default -> {}
        }
        if (act() != act || actTick < act.ticks) return;
        if (act == Act.KNOCKOUT) begin(Act.RISE);
        else if (act == Act.RISE) begin(Act.ROAR);
        else begin(Act.IDLE);
        wait = Math.max(8, 34 - 12 * falls);
    }

    private List<ServerPlayer> foes() {
        return ((ServerLevel) level()).getPlayers(player -> player.isAlive() && !player.isSpectator() && !player.isCreative() && distanceTo(player) < RANGE);
    }

    private void turnTo(Entity target, float speed) {
        if (target == null) return;
        float want = (float) Math.toDegrees(Mth.atan2(getX() - target.getX(), target.getZ() - getZ()));
        setYRot(Mth.approachDegrees(getYRot(), want, speed));
    }

    private void think() {
        var foes = foes();
        var target = foes.stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        setTarget(target);
        if (target == null) return;
        turnTo(target, 1.6F);
        if (--wait > 0) return;
        double distance = local(target.position()).horizontalDistance();
        boolean whole = !broken(1) && !broken(-1);
        List<Act> options = new ArrayList<>();
        if (distance > CLOSE) {
            options.add(Act.HURL);
            if (whole && distance < WAVE_END - 2) options.add(Act.QUAKE);
        } else {
            options.add(Act.SLAM);
            if (distance > 3.4) options.add(Act.SWEEP);
            if (whole) options.add(Act.QUAKE);
        }
        // The same blow twice at most.
        if (options.size() > 1 && repeats >= 2) options.remove(last);
        Act next = options.get(random.nextInt(options.size()));
        repeats = next == last ? repeats + 1 : 1;
        last = next;
        int side = local(target.position()).x >= 0 ? 1 : -1;
        if (next == Act.HURL && random.nextBoolean()) side = -side;
        if (broken(side)) side = -side;
        entityData.set(BLOW_SIDE, side);
        begin(next);
        sound(SoundEvents.WARDEN_ANGRY, 2, .55F);
    }

    private Vec3 hand(int side) { return world(place(pose(0), Kind.HAND, side)); }

    private void slam(ServerLevel level) {
        if (actTick <= 18) {
            turnTo(getTarget(), 6);
            if (getTarget() != null) entityData.set(AIM, (float) Mth.clamp(local(getTarget().position()).horizontalDistance(), 3.4, 9));
        }
        Vec3 mark = world(new Vec3(.3 * blowSide(), .15, -aim() - .4));
        if (actTick > 4 && actTick < ColossusPose.SLAM_HIT && actTick % 2 == 0) circle(level, mark, 2.9);
        if (actTick == 20) sound(SoundEvents.PLAYER_ATTACK_SWEEP, 2.4F, .35F);
        if (actTick == ColossusPose.SLAM_HIT) {
            thud(level, mark, 2.6);
            strike(mark, 3, SLAM_DAMAGE, 1.1);
        }
        if (actTick == ColossusPose.SLAM_FREE + 3) tear(level, blowSide());
    }

    private void circle(ServerLevel level, Vec3 middle, double radius) {
        for (int i = 0; i < 16; i++) {
            double angle = Mth.TWO_PI * i / 16 + actTick * .06;
            level.sendParticles(WARNING, middle.x + Math.cos(angle) * radius, middle.y + .1, middle.z + Math.sin(angle) * radius, 1, 0, 0, 0, 0);
        }
    }

    private void strike(Vec3 middle, double radius, float damage, double push) {
        for (Player player : level().getEntitiesOfClass(Player.class, new AABB(middle, middle).inflate(radius, 2.6, radius))) {
            Vec3 off = player.position().subtract(middle);
            if (off.horizontalDistance() > radius + .3 || !player.hurt(damageSources().mobAttack(this), damage)) continue;
            player.knockback(push, -off.x, -off.z);
            player.hurtMarked = true;
        }
    }

    private void sweep(ServerLevel level) {
        if (actTick <= 16) turnTo(getTarget(), 5);
        if (actTick == 22) sound(SoundEvents.PLAYER_ATTACK_SWEEP, 3, .3F);
        if (actTick < ColossusPose.SWEEP_START || actTick > ColossusPose.SWEEP_END) return;
        var pose = pose(0);
        Vec3 palm = world(place(pose, Kind.HAND, blowSide())), wrist = world(place(pose, Kind.FOREARM, blowSide()));
        level.sendParticles(SAND, palm.x, getY() + .3, palm.z, 24, .8, .2, .8, .2);
        level.sendParticles(ParticleTypes.CLOUD, palm.x, getY() + .4, palm.z, 3, .5, .1, .5, .05);
        AABB hit = AABB.ofSize(palm, 2.6, 3, 2.6).minmax(AABB.ofSize(wrist, 1.8, 2.4, 1.8));
        for (Player player : level.getEntitiesOfClass(Player.class, hit)) {
            if (!swept.add(player.getUUID()) || !player.hurt(damageSources().mobAttack(this), SWEEP_DAMAGE)) continue;
            Vec3 way = world(new Vec3(-blowSide(), 0, -.7)).subtract(position()).normalize();
            player.setDeltaMovement(way.x * 1.35, .5, way.z * 1.35);
            player.hurtMarked = true;
        }
    }

    private void hurl(ServerLevel level) {
        if (actTick <= 36) turnTo(getTarget(), 4);
        Vec3 palm = hand(blowSide());
        if (actTick == 13) thud(level, palm, 1.2);
        if (actTick == ColossusPose.HURL_GRAB) sound(SoundEvents.GRINDSTONE_USE, 2, .5F);
        if (actTick != ColossusPose.HURL_THROW) return;
        sound(SoundEvents.PLAYER_ATTACK_SWEEP, 3, .4F);
        var target = getTarget();
        if (target == null) return;
        // It leads a runner a little.
        Vec3 goal = target.position().add(0, .8, 0).add(target.getKnownMovement().multiply(7, 0, 7));
        level.addFreshEntity(new ColossusBoulderEntity(this, palm, goal));
    }

    private void quake(ServerLevel level) {
        if (actTick <= 22) turnTo(getTarget(), 3);
        if (actTick == 12) sound(SoundEvents.RAVAGER_ROAR, 3, .4F);
        if (actTick == ColossusPose.QUAKE_HIT) {
            Vec3 middle = world(new Vec3(0, .2, -5.9));
            thud(level, middle, 3.4);
            strike(middle, 3.6, SLAM_DAMAGE, 1);
            waveTick = 0;
            swept.clear();
            level.broadcastEntityEvent(this, WAVE_EVENT);
            level.playSound(null, middle.x, middle.y, middle.z, SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.HOSTILE, 4, .5F);
        }
        if (actTick == ColossusPose.QUAKE_FREE + 3) for (int side : new int[]{1, -1}) if (!broken(side)) tear(level, side);
    }

    // ---------- the wave through the sand ----------

    static double waveRadius(double tick) { return 3 + tick * WAVE_SPEED; }

    /** It catches whoever has their feet on the ground when it passes. */
    static boolean waveCatches(double tick, double distance, double height) {
        return Math.abs(distance - waveRadius(tick)) < .55 && height > -1 && height < .55;
    }

    private void rollWave(ServerLevel level) {
        if (waveTick < 0) return;
        double radius = waveRadius(++waveTick);
        if (radius > WAVE_END) { waveTick = -1; return; }
        Vec3 middle = waveMiddle();
        for (Player player : level.getEntitiesOfClass(Player.class, new AABB(middle, middle).inflate(radius + 1, 2, radius + 1))) {
            Vec3 off = player.position().subtract(middle);
            if (!waveCatches(waveTick, off.horizontalDistance(), off.y) || !swept.add(player.getUUID())) continue;
            if (!player.hurt(damageSources().mobAttack(this), QUAKE_DAMAGE)) continue;
            player.setDeltaMovement(player.getDeltaMovement().add(0, .62, 0));
            player.hurtMarked = true;
        }
    }

    private Vec3 waveMiddle() { return world(new Vec3(0, 0, -5.9)); }

    private void drawWave() {
        double radius = waveRadius(++waveTick);
        if (radius > WAVE_END) { waveTick = -1; return; }
        Vec3 middle = waveMiddle();
        int points = (int) (radius * 5);
        for (int i = 0; i < points; i++) {
            double angle = Mth.TWO_PI * (i + random.nextDouble()) / points, x = middle.x + Math.cos(angle) * radius, z = middle.z + Math.sin(angle) * radius;
            level().addParticle(SAND, x, middle.y + .15, z, Math.cos(angle) * .1, .34, Math.sin(angle) * .1);
            if (i % 3 == 0) level().addParticle(ParticleTypes.POOF, x, middle.y + .2, z, Math.cos(angle) * .12, .07, Math.sin(angle) * .12);
        }
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == WAVE_EVENT) waveTick = 0;
        else super.handleEntityEvent(event);
    }

    // ---------- the entrance ----------

    private void emerge(ServerLevel level) {
        double x = getX(), y = getY() + .15, z = getZ();
        if (actTick < 116) {
            double spread = actTick < 30 ? 1.2 + actTick * .05 : 2.6;
            level.sendParticles(SAND, x, y, z, 26, spread, .1, spread, .15);
            if (actTick % 4 == 0) level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y, z, 2, spread, .1, spread, .015);
        }
        if (actTick % 16 == 2 && actTick < 30) sound(SoundEvents.WARDEN_DIG, 3, .5F);
        if (actTick == 24) for (Player player : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(3.4, 2, 3.4))) {
            Vec3 way = player.position().subtract(position()).multiply(1, 0, 1);
            way = way.lengthSqr() < .01 ? world(new Vec3(0, 0, -1)).subtract(position()) : way.normalize();
            player.setDeltaMovement(way.x * 1.3, .55, way.z * 1.3);
            player.hurtMarked = true;
        }
        if (actTick == 29 || actTick == 56) {
            Vec3 out = world(new Vec3(actTick == 29 ? 3.2 : -3.3, .2, -3));
            level.sendParticles(SAND, out.x, out.y, out.z, 160, .7, .8, .7, .3);
            level.sendParticles(ParticleTypes.EXPLOSION, out.x, out.y + .5, out.z, 2, .4, .3, .4, 0);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 2.4F, .6F);
        }
        if (actTick == 45) thud(level, hand(1), 1.5);
        if (actTick == 70) thud(level, hand(-1), 1.5);
        if (actTick == 78) sound(SoundEvents.WARDEN_EMERGE, 3, .55F);
        if (actTick > 78 && actTick < 116 && actTick % 9 == 0) {
            level.sendParticles(SAND, x, y, z, 120, 2.2, .4, 2.2, .3);
            sound(SoundEvents.BONE_BLOCK_BREAK, 3, .5F);
        }
        if (actTick != 134) return;
        roar(level);
        bar.setVisible(true);
        for (ServerPlayer player : level.getPlayers(player -> distanceTo(player) < 48)) {
            player.connection.send(new ClientboundSetTitlesAnimationPacket(4, 38, 14));
            player.connection.send(new ClientboundSetSubtitleTextPacket(text("sub")));
            player.connection.send(new ClientboundSetTitleTextPacket(getDisplayName().copy().withStyle(ChatFormatting.GOLD)));
        }
    }

    private static net.minecraft.network.chat.MutableComponent text(String key) { return Component.translatable("message.arcane_grimoires.colossus." + key); }

    private void tell(String key) {
        for (ServerPlayer player : foes()) player.displayClientMessage(text(key), true);
    }

    private void roar(ServerLevel level) {
        sound(SoundEvents.RAVAGER_ROAR, 4, .42F);
        sound(SoundEvents.ENDER_DRAGON_GROWL, 2.4F, .55F);
        Vec3 mouth = world(place(pose(0), Kind.HEAD, 0).add(0, 0, -2));
        level.sendParticles(ParticleTypes.SONIC_BOOM, mouth.x, mouth.y, mouth.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.CLOUD, mouth.x, mouth.y, mouth.z, 40, .8, .8, .8, .25);
        for (Player player : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(5, 0, 5))) {
            player.knockback(1.2, getX() - player.getX(), getZ() - player.getZ());
            player.hurtMarked = true;
        }
    }

    private void thud(ServerLevel level, Vec3 at, double size) {
        double y = getY() + .15;
        level.sendParticles(SAND, at.x, y, at.z, (int) (90 * size), size * .6, .2, size * .6, .35);
        level.sendParticles(ParticleTypes.CLOUD, at.x, y, at.z, (int) (10 * size), size * .5, .1, size * .5, .14);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.6F + (float) size * .6F, .55F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.4F, .4F);
    }

    private void tear(ServerLevel level, int side) {
        Vec3 at = hand(side);
        level.sendParticles(SAND, at.x, getY() + .3, at.z, 70, .8, .3, .8, .2);
        sound(SoundEvents.ROOTED_DIRT_BREAK, 2.4F, .5F);
    }

    private void sound(SoundEvent event, float volume, float pitch) { level().playSound(null, this, event, SoundSource.HOSTILE, volume, pitch); }

    // ---------- being hit ----------

    /** What a part does with a blow. The core and the head are only there to be hit in their moment. */
    boolean hurtPart(ColossusPartEntity part, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        if (isDeadOrDying() || act() == Act.EMERGE || amount <= 0 || source.getEntity() instanceof ArenaFighter
                || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING)) return false;
        Vec3 at = part.getBoundingBox().getCenter();
        var level = (ServerLevel) level();
        float limit = getMaxHealth() * BLOW_LIMIT;
        switch (part.kind()) {
            case BODY -> {
                level.playSound(null, at.x, at.y, at.z, SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, .9F, .5F);
                return super.hurt(source, Math.min(limit, amount) * BODY_SHARE);
            }
            case HEAD -> {
                level.sendParticles(BONES, at.x, at.y, at.z, 14, .8, .8, .8, .1);
                return super.hurt(source, Math.min(limit, amount) * HEAD_SHARE);
            }
            case CORE -> {
                if (!super.hurt(source, Math.min(limit, amount * CORE_SHARE))) return false;
                level.sendParticles(ParticleTypes.LAVA, at.x, at.y, at.z, 8, .4, .4, .4, 0);
                level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 20, .6, .6, .6, .4);
                level.playSound(null, at.x, at.y, at.z, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.HOSTILE, 1.4F, 1.4F);
                return true;
            }
            default -> {
                int side = part.side;
                if (broken(side) || armGrace[index(side)] > tickCount) return false;
                armGrace[index(side)] = tickCount + 8;
                float taken = Math.min(armHealth * .5F, amount);
                arms[index(side)] -= taken;
                level.sendParticles(BONES, at.x, at.y, at.z, 24, .6, .6, .6, .12);
                float left = arms[index(side)] / armHealth;
                level.playSound(null, at.x, at.y, at.z, SoundEvents.BONE_BLOCK_HIT, SoundSource.HOSTILE, 2, .6F + left * .5F);
                invulnerableTime = 0;
                super.hurt(source, Math.min(limit, taken) * ARM_SHARE);
                if (left <= 0 && !isDeadOrDying()) shatter(level, side);
                return true;
            }
        }
    }

    private void shatter(ServerLevel level, int side) {
        var pose = pose(0);
        for (Kind kind : new Kind[]{Kind.HAND, Kind.FOREARM}) {
            Vec3 at = world(place(pose, kind, side));
            level.sendParticles(BONES, at.x, at.y, at.z, 130, .8, .8, .8, .25);
            level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 3, .5, .5, .5, 0);
        }
        entityData.set(BROKEN, entityData.get(BROKEN) | bit(side));
        entityData.set(BLOW_SIDE, side);
        sound(SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 2.4F, .45F);
        sound(SoundEvents.WITHER_BREAK_BLOCK, 2, .6F);
        sound(SoundEvents.RAVAGER_HURT, 3, .5F);
        boolean both = broken(1) && broken(-1);
        begin(both ? Act.KNOCKOUT : Act.STAGGER);
        tell(both ? "core" : "arm");
    }

    /** The answer to its own stone in the face. */
    void struckByBoulder(ServerPlayer player) {
        if (isDeadOrDying() || act() == Act.EMERGE || act() == Act.KNOCKOUT || act() == Act.RISE) return;
        invulnerableTime = 0;
        super.hurt(damageSources().playerAttack(player), BOULDER_BLOW);
        if (isDeadOrDying()) return;
        sound(SoundEvents.RAVAGER_STUNNED, 3, .5F);
        begin(Act.DAZE);
        tell("dazed");
    }

    private void knockout(ServerLevel level) {
        if (actTick == ColossusPose.KNOCKOUT_DOWN) {
            thud(level, world(new Vec3(0, .3, -6)), 3);
            sound(SoundEvents.RAVAGER_STUNNED, 3, .4F);
            sound(SoundEvents.BEACON_ACTIVATE, 2.4F, .7F);
        }
        if (actTick <= ColossusPose.KNOCKOUT_DOWN) return;
        Vec3 core = world(place(pose(0), Kind.CORE, 0));
        if (actTick % 3 == 0) level.sendParticles(ParticleTypes.FLAME, core.x, core.y, core.z, 4, .5, .5, .5, .03);
        // The heart beats faster as the time runs out.
        if (actTick % (actTick > 130 ? 8 : 16) == 0) sound(SoundEvents.WARDEN_HEARTBEAT, 3, .8F);
    }

    /** The bones on the ground go back to their arms. */
    private void mend(ServerLevel level) {
        falls++;
        arms[0] = arms[1] = armHealth;
        entityData.set(BROKEN, 0);
        for (int side : new int[]{1, -1}) for (Kind kind : new Kind[]{Kind.HAND, Kind.FOREARM}) {
            Vec3 at = world(place(pose(0), kind, side));
            level.sendParticles(BONES, at.x, at.y, at.z, 70, .9, .9, .9, .1);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y, at.z, 24, .7, .7, .7, .04);
        }
        sound(SoundEvents.WITHER_SPAWN, 1.2F, 1.3F);
        bar.setColor(BossEvent.BossBarColor.YELLOW);
    }

    // ---------- its hitboxes ----------

    private void moveParts(ServerLevel level) {
        if (isDeadOrDying()) { dropParts(); return; }
        if (parts.isEmpty() || parts.stream().anyMatch(Entity::isRemoved)) {
            dropParts();
            for (int side : new int[]{1, -1}) {
                parts.add(new ColossusPartEntity(this, Kind.HAND, side));
                parts.add(new ColossusPartEntity(this, Kind.FOREARM, side));
            }
            for (Kind kind : new Kind[]{Kind.BODY, Kind.HEAD, Kind.CORE}) parts.add(new ColossusPartEntity(this, kind, 0));
            placeParts();
            parts.forEach(level::addFreshEntity);
        } else placeParts();
    }

    private void placeParts() {
        var pose = pose(0);
        Act act = act();
        for (ColossusPartEntity part : parts) {
            Kind kind = part.kind();
            Vec3 at = world(place(pose, kind, part.side));
            part.setPos(at.x, at.y - part.getBbHeight() / 2, at.z);
            boolean there = act != Act.EMERGE && switch (kind) {
                case HAND, FOREARM -> !broken(part.side);
                case CORE -> pose.ribs > .5;
                case BODY, HEAD -> true;
            };
            part.set(there, there && (kind == Kind.BODY || kind == Kind.HAND && ColossusPose.stuck(act, actTick, part.side, blowSide())));
        }
    }

    private void dropParts() {
        parts.forEach(Entity::discard);
        parts.clear();
    }

    /** Blows land on its parts. Only what kills everything reaches it directly. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide()) return;
        begin(Act.DEATH);
        bar.setProgress(0);
        sound(SoundEvents.ENDER_DRAGON_DEATH, 1.6F, 1.25F);
    }

    @Override
    protected void tickDeath() {
        deathTime = Math.min(19, deathTime + 1);
        if (!(level() instanceof ServerLevel level)) return;
        if (act() != Act.DEATH) begin(Act.DEATH);
        if (actTick < 60 && actTick % 5 == 0) {
            Vec3 core = world(place(pose(0), Kind.CORE, 0));
            level.sendParticles(ParticleTypes.LAVA, core.x, core.y, core.z, 14, .6, .6, .6, 0);
            level.sendParticles(ParticleTypes.EXPLOSION, core.x, core.y, core.z, 1, 1, 1, 1, 0);
            sound(SoundEvents.BONE_BLOCK_BREAK, 3, .5F);
        }
        if (actTick == 62) thud(level, world(new Vec3(0, .3, -7)), 4);
        if (actTick > 66) level.sendParticles(SAND, getX(), getY() + .2, getZ(), 60, 2.6, .3, 2.6, .2);
        if (actTick < Act.DEATH.ticks || isRemoved()) return;
        Vec3 end = world(new Vec3(0, .5, -5));
        level.sendParticles(ParticleTypes.POOF, end.x, end.y, end.z, 80, 2, .6, 2, .08);
        remove(RemovalReason.KILLED);
    }

    /** The reward lies in front of it, not under its bones. */
    @Override
    public ItemEntity spawnAtLocation(ItemStack stack, float height) {
        if (stack.isEmpty() || level().isClientSide()) return null;
        Vec3 at = world(new Vec3(0, 1, -5.6));
        var item = new ItemEntity(level(), at.x, at.y, at.z, stack);
        item.setDefaultPickUpDelay();
        level().addFreshEntity(item);
        return item;
    }

    @Override
    public void vanish() {
        if (level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.POOF, getX(), getY() + 3, getZ(), 160, 2.4, 3, 2.4, .05);
        discard();
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        dropParts();
    }

    // ---------- the rest of being a boss that does not walk ----------

    @Override protected void customServerAiStep() {}
    @Override protected void registerGoals() {}
    @Override public void move(MoverType type, Vec3 movement) {}
    @Override public void knockback(double strength, double x, double z) {}
    @Override public void push(double x, double y, double z) {}
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean isPickable() { return false; }
    @Override public boolean isInWall() { return false; }
    @Override public boolean canBeAffected(MobEffectInstance effect) { return false; }
    @Override public boolean fireImmune() { return true; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override protected boolean canRide(Entity vehicle) { return false; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(11, 8, 11); }
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 160 * 160; }
    @Override public int getMaxHeadYRot() { return 1; }
    @Override public void startSeenByPlayer(ServerPlayer player) { super.startSeenByPlayer(player); bar.addPlayer(player); }
    @Override public void stopSeenByPlayer(ServerPlayer player) { super.stopSeenByPlayer(player); bar.removePlayer(player); }

    @Override
    public void setCustomName(Component name) {
        super.setCustomName(name);
        // The constructor of the parent runs before the bar exists.
        if (bar != null) bar.setName(getDisplayName());
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (arena != null) tag.putLong("Arena", arena.asLong());
        tag.putInt("Falls", falls);
        tag.putBoolean("Risen", act() != Act.EMERGE);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Arena")) arena = BlockPos.of(tag.getLong("Arena"));
        falls = tag.getInt("Falls");
        if (!tag.getBoolean("Risen")) return;
        begin(Act.IDLE);
        bar.setVisible(true);
    }

    @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}
    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }
    @Override protected SoundEvent getAmbientSound() { return null; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.SKELETON_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.RAVAGER_DEATH; }
    @Override public float getVoicePitch() { return .4F; }
    @Override protected float getSoundVolume() { return 2.4F; }
}
