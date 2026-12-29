package com.arcanegrimoires.workshop;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.magic.SpellEffects;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class GearGrenadeEntity extends ThrowableItemProjectile {
    static final float DAMAGE = 12;
    static final double RADIUS = 4;

    public GearGrenadeEntity(EntityType<? extends GearGrenadeEntity> type, Level level) { super(type, level); }
    GearGrenadeEntity(Level level, LivingEntity thrower) { super(ArcaneEntities.GEAR_GRENADE, thrower, level); }

    @Override protected Item getDefaultItem() { return Workshop.GRENADE; }
    @Override protected double getDefaultGravity() { return .045; }

    /** Full strength up to a block away, a third of it at the rim. */
    static float damage(double distance) {
        return distance >= RADIUS ? 0 : DAMAGE * (float) (1 - Math.max(0, distance - 1) / (RADIUS - 1) * 2 / 3);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) level().addParticle(ParticleTypes.SMOKE, getX(), getY(.8), getZ(), 0, .02, 0);
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (level() instanceof ServerLevel level && !isRemoved()) burst(level, hit.getLocation().subtract(getDeltaMovement().normalize().scale(.15)));
    }

    private void burst(ServerLevel level, Vec3 at) {
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(RADIUS + 1))) {
            Vec3 middle = target.getBoundingBox().getCenter();
            float damage = damage(Math.max(0, middle.distanceTo(at) - target.getBbWidth() / 2));
            boolean self = target == getOwner();
            if (damage <= 0 || !self && getOwner() instanceof ServerPlayer thrower && !SpellEffects.validTarget(thrower, target)) continue;
            if (level.clip(new ClipContext(at, middle, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) continue;
            if (target.hurt(damageSources().explosion(this, getOwner()), self ? damage / 3 : damage))
                target.knockback(.7, at.x - target.getX(), at.z - target.getZ());
        }
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 2, .4, .3, .4, 0);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 40, .3, .3, .3, .7);
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.COPPER_INGOT)), at.x, at.y, at.z, 30, .2, .2, .2, .32);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.2F, 1.5F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 1.4F, .7F);
        discard();
    }
}
