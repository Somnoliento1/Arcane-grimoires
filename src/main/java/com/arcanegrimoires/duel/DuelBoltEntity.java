package com.arcanegrimoires.duel;

import com.arcanegrimoires.ArcaneEntities;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A loose piece of magic: ember, blade of wind, star, small planet. Some of them turn after their target. */
public final class DuelBoltEntity extends Projectile {
    private static final EntityDataAccessor<Integer> STYLE = SynchedEntityData.defineId(DuelBoltEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(DuelBoltEntity.class, EntityDataSerializers.FLOAT);

    private static final int LONGEST_HOLD = 14;
    /** Hardly a movement: what it looks at while it is held. */
    private static final double AIM = .012;

    private DuelMagic magic;
    private LivingEntity target;
    private double turn;
    private int life;
    private float damage, blast;
    /** In the air next to whoever is going to throw it. */
    private boolean held;

    public DuelBoltEntity(EntityType<? extends DuelBoltEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    DuelBoltEntity(DuelMagic magic, Vec3 from, Vec3 speed, double turn, int life, float size, float damage, float blast, LivingEntity target) {
        this(ArcaneEntities.DUEL_BOLT, magic.level);
        this.magic = magic;
        this.target = target;
        this.turn = turn;
        this.life = life;
        this.damage = damage;
        this.blast = blast;
        setOwner(magic.caster);
        setPos(from);
        setDeltaMovement(speed);
        entityData.set(STYLE, magic.ink());
        entityData.set(SIZE, size);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STYLE, 0);
        builder.define(SIZE, .45F);
    }

    /** Null for the ones that the Herald throws and for those of steel. */
    public Guardian style() { return ink() >= DuelCue.RUPTURE ? null : Guardian.at(ink()); }
    public int ink() { return entityData.get(STYLE); }
    public float size() { return entityData.get(SIZE); }

    /** Keeps it at a spot, looking where it will go. */
    void hold(Vec3 at, Vec3 way) {
        held = true;
        setPos(at);
        setDeltaMovement(way.normalize().scale(AIM));
    }

    void loose(Vec3 speed) {
        held = false;
        setDeltaMovement(speed);
        hasImpulse = true;
    }

    /** Client: whether it is still waiting to be thrown. */
    public boolean waiting() { return getDeltaMovement().lengthSqr() < AIM * AIM * 4; }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            setPos(position().add(getDeltaMovement()));
            return;
        }
        if (magic == null || !magic.valid() || tickCount > life + 40) { discard(); return; }
        if (held) {
            if (tickCount > LONGEST_HOLD) { discard(); }
            return;
        }
        if (tickCount > life) { burst(position()); return; }
        if (turn > 0 && target != null && target.isAlive() && target.level() == level()) {
            Vec3 way = target.getBoundingBox().getCenter().subtract(position());
            double speed = getDeltaMovement().length();
            // Passing by loses the trail, so that a dodge at the last moment is worth it.
            if (way.length() > 2.2) { setDeltaMovement(getDeltaMovement().normalize().lerp(way.normalize(), turn).normalize().scale(speed)); }
        }
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS) { burst(hit.getLocation()); return; }
        Vec3 next = position().add(getDeltaMovement());
        // The box of a big one is wider than the line that its middle draws.
        for (LivingEntity near : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().move(getDeltaMovement()).inflate(size() * .5), this::canHitEntity)) {
            setPos(next);
            burst(near.getBoundingBox().getCenter());
            return;
        }
        setPos(next);
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return entity instanceof LivingEntity living && magic != null && magic.isFoe(living);
    }

    private void burst(Vec3 at) {
        if (isRemoved()) { return; }
        discard();
        if (blast > 0) {
            magic.cue(DuelCue.Shape.CIRCLE, magic.ground(at), at, blast, 0, 0, 14);
            magic.sound(magic.landing(), at, 1, 1);
            for (LivingEntity hit : magic.around(at, blast)) { magic.strike(hit, damage, at); }
            return;
        }
        magic.cue(DuelCue.Shape.SHATTER, at, at, size() * 1.8, 0, 0, 8);
        for (LivingEntity hit : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(.45 + size() * .5), this::canHitEntity)) {
            magic.strike(hit, damage, at.subtract(getDeltaMovement()));
        }
    }

    @Override public boolean isPickable() { return false; }
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 80 * 80; }
}
