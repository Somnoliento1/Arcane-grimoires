package com.arcanegrimoires.coliseum;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.ArcaneSounds;
import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.magic.SpellEffects.Mark;
import java.util.Comparator;
import net.minecraft.core.particles.BlockParticleOption;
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
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A thrown net. Once it catches something it stays on it until the hold ends, so whoever comes into view sees it too.
 * A mob in it cannot act. A player in it cannot walk but can still fight.
 */
public final class GladiatorNetEntity extends ThrowableProjectile {
    static final int HOLD_TICKS = 80;
    static final int PLAYER_TICKS = 40;
    static final int BOSS_TICKS = 30;
    /** After getting out, how long the same creature slips through any other net. */
    static final int GRACE_TICKS = 60;
    private static final int FLIGHT_TICKS = 50;
    private static final float DAMAGE = 2;
    private static final TagKey<EntityType<?>> RESISTANT = TagKey.create(Registries.ENTITY_TYPE, ArcaneGrimoires.id("net_resistant"));
    /** Entity id of the catch plus one, or 0 while flying. */
    private static final EntityDataAccessor<Integer> CATCH = SynchedEntityData.defineId(GladiatorNetEntity.class, EntityDataSerializers.INT);

    private int holdLeft;

    public GladiatorNetEntity(EntityType<? extends GladiatorNetEntity> type, Level level) { super(type, level); }

    public GladiatorNetEntity(Level level, LivingEntity thrower) {
        super(ArcaneEntities.GLADIATOR_NET, thrower, level);
    }

    static int holdTicks(boolean player, boolean resistant) { return player ? PLAYER_TICKS : resistant ? BOSS_TICKS : HOLD_TICKS; }

    /** Whether some net is holding this entity. Works on both sides. */
    public static boolean holds(Entity entity) {
        return entity != null && !entity.level().getEntitiesOfClass(GladiatorNetEntity.class, entity.getBoundingBox().inflate(2),
                net -> net.entityData.get(CATCH) == entity.getId() + 1).isEmpty();
    }

    public boolean caught() { return entityData.get(CATCH) != 0; }
    public Entity prey() { return caught() ? level().getEntity(entityData.get(CATCH) - 1) : null; }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) { builder.define(CATCH, 0); }
    @Override protected double getDefaultGravity() { return .035; }

    @Override
    public void tick() {
        if (caught()) {
            hold();
            return;
        }
        if (level() instanceof ServerLevel level) {
            if (tickCount > FLIGHT_TICKS) {
                fray(level);
                return;
            }
            // The open net is wider than the line the projectile follows.
            LivingEntity near = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().expandTowards(getDeltaMovement()).inflate(.4),
                            living -> canHitEntity(living) && reaches(living)).stream()
                    .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            if (near != null) {
                ensnare(level, near);
                return;
            }
        }
        super.tick();
    }

    private boolean reaches(LivingEntity target) {
        return level().clip(new ClipContext(position(), target.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (!(target instanceof LivingEntity living) || !super.canHitEntity(target) || target == getOwner()) return false;
        if (living instanceof Player player && (player.isCreative() || player.isSpectator())) return false;
        if (getOwner() instanceof ServerPlayer thrower)
            return SpellEffects.validTarget(thrower, living) && !(living instanceof TamableAnimal pet && pet.isOwnedBy(thrower));
        return living instanceof Player || getOwner() instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() == living;
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        if (level() instanceof ServerLevel level && hit.getEntity() instanceof LivingEntity target) ensnare(level, target);
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        if (level() instanceof ServerLevel level) fray(level);
    }

    private void ensnare(ServerLevel level, LivingEntity target) {
        boolean hurt = target.hurt(damageSources().thrown(this, getOwner()), DAMAGE);
        // A raised shield, or a ward, stops the net as it stops an arrow.
        if (!target.isAlive() || SpellEffects.has(target, Mark.NET_GRACE) || target instanceof Player && !hurt) {
            fray(level);
            return;
        }
        holdLeft = holdTicks(target instanceof Player, target.getType().is(RESISTANT));
        SpellEffects.mark(target, Mark.NETTED, holdLeft);
        SpellEffects.mark(target, Mark.NET_GRACE, holdLeft + GRACE_TICKS);
        target.stopRiding();
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        if (target instanceof net.minecraft.world.entity.Mob mob) mob.getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        setNoGravity(true);
        setPos(target.position());
        entityData.set(CATCH, target.getId() + 1);
        level.playSound(null, target, ArcaneSounds.NET_CATCH, getSoundSource(), 1.6F, 1);
        level.playSound(null, target, SoundEvents.LEASH_KNOT_PLACE, getSoundSource(), 1.6F, .6F);
    }

    private void hold() {
        Entity prey = prey();
        if (!(level() instanceof ServerLevel level)) {
            if (prey != null) setPos(prey.position());
            return;
        }
        if (prey == null || !prey.isAlive() || --holdLeft <= 0) {
            if (prey != null) SpellEffects.unmark(prey, Mark.NETTED);
            fray(level);
            return;
        }
        setPos(prey.position());
    }

    private void fray(ServerLevel level) {
        AABB box = prey() == null ? getBoundingBox() : prey().getBoundingBox();
        Vec3 middle = box.getCenter();
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.HAY_BLOCK.defaultBlockState()), middle.x, middle.y, middle.z,
                18, box.getXsize() * .4, box.getYsize() * .3, box.getZsize() * .4, .05);
        level.playSound(null, middle.x, middle.y, middle.z, SoundEvents.LEASH_KNOT_BREAK, getSoundSource(), 1.2F, .7F);
        discard();
    }

    /** The draped net is as large as what it holds. */
    @Override
    public AABB getBoundingBoxForCulling() {
        Entity prey = prey();
        return prey == null ? getBoundingBox().inflate(1.5) : prey.getBoundingBox().inflate(1);
    }
}
