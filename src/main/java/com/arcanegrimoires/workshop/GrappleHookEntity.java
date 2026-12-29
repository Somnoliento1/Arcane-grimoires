package com.arcanegrimoires.workshop;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.coliseum.GladiatorNetEntity;
import com.arcanegrimoires.magic.SpellEffects;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The hook in flight, and the pull once it holds. A player moves on their own client, so the pull runs there. The server
 * only decides when it ends.
 */
public final class GrappleHookEntity extends Projectile {
    static final float SPEED = 2.4F;
    static final double RANGE = 28;
    private static final int PULL_TICKS = 60;
    private static final int DRAG_TICKS = 24;
    private static final double ARRIVAL = 1.7;
    private static final TagKey<EntityType<?>> RESISTANT = TagKey.create(Registries.ENTITY_TYPE, ArcaneGrimoires.id("net_resistant"));
    /** 0 in flight, -1 in a block, or the id of the hooked creature plus one. */
    private static final EntityDataAccessor<Integer> CATCH = SynchedEntityData.defineId(GrappleHookEntity.class, EntityDataSerializers.INT);

    private int pulled;
    private int stuck;
    private boolean arrived;
    private Vec3 last = Vec3.ZERO;

    public GrappleHookEntity(EntityType<? extends GrappleHookEntity> type, Level level) { super(type, level); }

    GrappleHookEntity(Level level, Player owner) {
        super(ArcaneEntities.GRAPPLE_HOOK, level);
        setOwner(owner);
        setPos(owner.getX(), owner.getEyeY() - .1, owner.getZ());
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) { builder.define(CATCH, 0); }

    public boolean holding() { return entityData.get(CATCH) != 0; }
    private Entity victim() { return entityData.get(CATCH) > 0 ? level().getEntity(entityData.get(CATCH) - 1) : null; }

    @Override
    public void tick() {
        super.tick();
        if (!(getOwner() instanceof Player owner) || !owner.isAlive() || owner.level() != level()) {
            if (!level().isClientSide()) discard();
        } else if (entityData.get(CATCH) < 0) {
            pull(owner);
        } else if (holding()) {
            drag(owner);
        } else {
            fly(owner);
        }
    }

    private void fly(Player owner) {
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() == HitResult.Type.MISS) {
            setPos(position().add(getDeltaMovement()));
            if (level() instanceof ServerLevel level && distanceToSqr(owner) > RANGE * RANGE) {
                level.playSound(null, owner, SoundEvents.CHAIN_BREAK, getSoundSource(), .7F, 1.4F);
                discard();
            }
            return;
        }
        if (level().isClientSide()) {
            setPos(hit.getLocation());
            setDeltaMovement(Vec3.ZERO);
        } else {
            hitTargetOrDeflectSelf(hit);
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return super.canHitEntity(target) && target instanceof LivingEntity living && !(living instanceof Player) && !(living instanceof PocketTurretEntity)
                && getOwner() instanceof ServerPlayer owner && SpellEffects.validTarget(owner, living);
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        setPos(hit.getLocation());
        setDeltaMovement(Vec3.ZERO);
        entityData.set(CATCH, -1);
        if (level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.CRIT, getX(), getY(), getZ(), 8, .1, .1, .1, .2);
            playSound(SoundEvents.CHAIN_PLACE, 1.4F, .7F);
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        var target = (LivingEntity) hit.getEntity();
        target.hurt(damageSources().thrown(this, getOwner()), 2);
        playSound(SoundEvents.CHAIN_HIT, 1.4F, .7F);
        if (!target.isAlive() || target.getType().is(RESISTANT) || target.getBbWidth() > 1.6 || target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) >= .8) {
            discard();
            return;
        }
        target.stopRiding();
        setDeltaMovement(Vec3.ZERO);
        setPos(target.getBoundingBox().getCenter());
        entityData.set(CATCH, target.getId() + 1);
    }

    /** The speed of the next tick: it turns toward the hook without a jolt. */
    static Vec3 reel(Vec3 speed, Vec3 way) {
        return speed.lerp(way.normalize().scale(Math.min(1.25, .35 + way.length() * .16)), .35);
    }

    private void pull(Player owner) {
        Vec3 way = position().subtract(owner.position().add(0, owner.getBbHeight() * .6, 0));
        boolean end = ++pulled > PULL_TICKS || way.length() < ARRIVAL || owner.isShiftKeyDown() || owner.isPassenger() || GladiatorNetEntity.holds(owner);
        if (level().isClientSide()) {
            if (!owner.isLocalPlayer() || arrived) return;
            if (end) {
                arrived = true;
                // A last hop, to clear the edge the hook is on.
                Vec3 speed = owner.getDeltaMovement();
                owner.setDeltaMovement(speed.x * .6, way.y > -.6 ? Math.max(.44, speed.y * .5) : speed.y * .5, speed.z * .6);
            } else {
                owner.setDeltaMovement(reel(owner.getDeltaMovement(), way));
            }
            return;
        }
        owner.resetFallDistance();
        // Something is in the way.
        stuck = pulled > 6 && owner.position().distanceToSqr(last) < .01 ? stuck + 1 : 0;
        last = owner.position();
        if (pulled % 5 == 1) level().playSound(null, owner, SoundEvents.CHAIN_STEP, getSoundSource(), .8F, 1.3F);
        if (end || stuck > 8) discard();
    }

    private void drag(Player owner) {
        Entity victim = victim();
        if (victim != null) setPos(victim.getBoundingBox().getCenter());
        if (level().isClientSide()) return;
        if (victim == null || !victim.isAlive() || ++pulled > DRAG_TICKS || victim.distanceTo(owner) < 2.6) {
            if (victim != null) victim.setDeltaMovement(victim.getDeltaMovement().scale(.2));
            discard();
            return;
        }
        victim.setDeltaMovement(reel(victim.getDeltaMovement(), owner.position().add(0, .6, 0).subtract(victim.position())));
        victim.resetFallDistance();
        victim.hurtMarked = true;
    }

    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 96 * 96; }

    /** The chain reaches back to the owner. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getOwner() == null ? getBoundingBox() : getBoundingBox().minmax(getOwner().getBoundingBox()).inflate(.5);
    }
}
