package com.arcanegrimoires.coliseum;

import com.arcanegrimoires.ArcaneEntities;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A piece of the arena, thrown. Whoever strikes it in the air sends it back to the colossus. */
public final class ColossusBoulderEntity extends Projectile {
    private static final double GRAVITY = .05;
    private static final float DAMAGE = 11;
    private static final double RADIUS = 2.7;
    private static final EntityDataAccessor<Boolean> RETURNED = SynchedEntityData.defineId(ColossusBoulderEntity.class, EntityDataSerializers.BOOLEAN);

    private ColossusEntity thrower;

    public ColossusBoulderEntity(EntityType<? extends ColossusBoulderEntity> type, Level level) { super(type, level); }

    ColossusBoulderEntity(ColossusEntity thrower, Vec3 from, Vec3 target) {
        super(ArcaneEntities.COLOSSUS_BOULDER, thrower.level());
        this.thrower = thrower;
        setOwner(thrower);
        setPos(from);
        setDeltaMovement(launch(target.subtract(from)));
    }

    /** The speed that covers this way under gravity, slow enough to see it coming. */
    static Vec3 launch(Vec3 way) {
        double ticks = Math.clamp(way.length() / 1.05, 14, 34);
        return way.scale(1 / ticks).add(0, GRAVITY * (ticks + 1) / 2, 0);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) { builder.define(RETURNED, false); }

    @Override
    public void tick() {
        super.tick();
        boolean returned = entityData.get(RETURNED);
        if (!level().isClientSide()) {
            if (tickCount > 160 || thrower == null || thrower.isRemoved()) { discard(); return; }
            if (returned) setDeltaMovement(thrower.head().subtract(position()).normalize().scale(1.7));
        }
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS && level() instanceof ServerLevel level) {
            setPos(hit.getLocation());
            burst(level);
            return;
        }
        if (returned && level() instanceof ServerLevel level && position().distanceTo(thrower.head()) < 2.6) { burst(level); return; }
        setPos(position().add(getDeltaMovement()));
        if (!returned) setDeltaMovement(getDeltaMovement().add(0, -GRAVITY, 0));
        if (level().isClientSide()) for (int i = 0; i < 2; i++)
            level().addParticle(returned ? ParticleTypes.CRIT : new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SANDSTONE.defaultBlockState()), getRandomX(.5), getRandomY(), getRandomZ(.5), 0, 0, 0);
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (target instanceof ColossusBoulderEntity || target.isSpectator() || !target.isPickable()) return false;
        boolean own = target instanceof ColossusEntity || target instanceof ColossusPartEntity;
        return entityData.get(RETURNED) ? own : !own && !(target instanceof ArenaFighter);
    }

    /** Any blow from a player turns it around. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!(source.getEntity() instanceof ServerPlayer player) || entityData.get(RETURNED) || isRemoved()) return false;
        setOwner(player);
        entityData.set(RETURNED, true);
        level().playSound(null, this, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.4F, 1.3F);
        level().playSound(null, this, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.6F, .7F);
        return true;
    }

    private void burst(ServerLevel level) {
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CUT_SANDSTONE.defaultBlockState()), getX(), getY(.5), getZ(), 90, .8, .7, .8, .2);
        level.sendParticles(ParticleTypes.CLOUD, getX(), getY(.5), getZ(), 14, .7, .5, .7, .06);
        level.playSound(null, this, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.6F, .8F);
        if (entityData.get(RETURNED)) {
            if (getOwner() instanceof ServerPlayer player) thrower.struckByBoulder(player);
        } else for (Player player : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(RADIUS))) {
            if (player.hurt(damageSources().mobProjectile(this, thrower), DAMAGE)) player.knockback(.8, getX() - player.getX(), getZ() - player.getZ());
        }
        discard();
    }

    @Override public boolean isPickable() { return true; }
    @Override public float getPickRadius() { return .5F; }
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 96 * 96; }
}
