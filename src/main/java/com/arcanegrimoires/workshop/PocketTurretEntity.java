package com.arcanegrimoires.workshop;

import com.arcanegrimoires.magic.SpellEffects;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** Shoots at hostile creatures, and at whatever fights its owner, until its spring runs down. */
public final class PocketTurretEntity extends Mob implements GeoEntity {
    static final int LIFE_TICKS = 800;
    private static final int SHOT_TICKS = 14;
    private static final double RANGE = 16;
    private static final double MUZZLE = .72;
    private static final float SHOT_SPEED = 2.2F;
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.pocket_turret.idle");
    private static final RawAnimation DEPLOY = RawAnimation.begin().thenPlay("animation.pocket_turret.deploy");
    private static final RawAnimation SHOOT = RawAnimation.begin().thenPlay("animation.pocket_turret.shoot");
    /** Each player has one turret at a time. */
    private static final Map<UUID, PocketTurretEntity> DEPLOYED = new HashMap<>();

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private UUID owner;
    private LivingEntity prey;
    private int life = LIFE_TICKS;
    private int reload = 24;

    public PocketTurretEntity(EntityType<? extends PocketTurretEntity> type, Level level) {
        super(type, level);
        // It aims by itself, and its feet never turn.
        lookControl = new LookControl(this) { @Override public void tick() {} };
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 30).add(Attributes.ARMOR, 8)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.MOVEMENT_SPEED, 0);
    }

    void deploy(Player player, Vec3 spot, float yaw) {
        owner = player.getUUID();
        moveTo(spot.x, spot.y, spot.z, yaw, 0);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        var previous = DEPLOYED.put(owner, this);
        if (previous != null && !previous.isRemoved()) previous.fold();
        playSound(SoundEvents.IRON_TRAPDOOR_OPEN, 1, 1.5F);
        playSound(SoundEvents.CROSSBOW_LOADING_END.value(), 1, .8F);
    }

    @Override protected BodyRotationControl createBodyControl() { return new BodyRotationControl(this) { @Override public void clientTick() {} }; }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        var player = (ServerPlayer) (owner == null ? null : level().getPlayerByUUID(owner));
        if (--life <= 0 || player == null || !player.isAlive() || distanceTo(player) > 48) {
            fold();
            return;
        }
        if (reload > 0) reload--;
        if (!SpellEffects.canAttack(this)) return;
        if (tickCount % 5 == 0 && (prey == null || !wants(player, prey))) prey = choose(player);
        if (prey == null) {
            setXRot(Mth.approachDegrees(getXRot(), 0, 3));
            return;
        }
        Vec3 way = prey.getBoundingBox().getCenter().subtract(getX(), getEyeY(), getZ());
        // The arrow drops a little on its way.
        double flat = way.horizontalDistance(), ticks = flat / SHOT_SPEED;
        float yaw = (float) Math.toDegrees(Mth.atan2(-way.x, way.z)), pitch = (float) -Math.toDegrees(Mth.atan2(way.y + .025 * ticks * ticks, flat));
        setYHeadRot(Mth.approachDegrees(getYHeadRot(), yaw, 24));
        setXRot(Mth.approachDegrees(getXRot(), Mth.clamp(pitch, -70, 60), 16));
        if (reload == 0 && Mth.degreesDifferenceAbs(getYHeadRot(), yaw) < 4 && Mth.degreesDifferenceAbs(getXRot(), pitch) < 6) shoot(player);
    }

    private LivingEntity choose(ServerPlayer player) {
        return level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(RANGE), living -> wants(player, living)).stream()
                .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
    }

    private boolean wants(ServerPlayer player, LivingEntity target) {
        if (target == this || target instanceof PocketTurretEntity || distanceTo(target) > RANGE || !SpellEffects.validTarget(player, target)) return false;
        boolean hostile = target instanceof Enemy && !(target instanceof NeutralMob neutral && !neutral.isAngry());
        boolean fight = target == player.getLastHurtByMob() || target == player.getLastHurtMob() && player.tickCount - player.getLastHurtMobTimestamp() < 100;
        return (hostile || fight) && hasLineOfSight(target);
    }

    private void shoot(ServerPlayer player) {
        Vec3 way = Vec3.directionFromRotation(getXRot(), getYHeadRot()), muzzle = getEyePosition().add(way.scale(MUZZLE));
        // Not through its owner.
        if (player.getBoundingBox().inflate(.35).clip(muzzle, prey.getBoundingBox().getCenter()).isPresent()) return;
        reload = SHOT_TICKS;
        var arrow = new Arrow(level(), muzzle.x, muzzle.y, muzzle.z, new ItemStack(Items.ARROW), null);
        arrow.setOwner(player);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        arrow.setBaseDamage(2.2);
        arrow.shoot(way.x, way.y, way.z, SHOT_SPEED, 1);
        level().addFreshEntity(arrow);
        triggerAnim("gun", "shoot");
        playSound(SoundEvents.CROSSBOW_SHOOT, .8F, 1.5F);
        ((ServerLevel) level()).sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 3, .04, .04, .04, .01);
    }

    private void fold() {
        if (level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.CLOUD, getX(), getY(.5), getZ(), 14, .25, .3, .25, .03);
            playSound(SoundEvents.IRON_TRAPDOOR_CLOSE, 1, 1.4F);
        }
        discard();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (hand != InteractionHand.MAIN_HAND || !player.getUUID().equals(owner)) return InteractionResult.PASS;
        fold();
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // Its owner's own swings and spells do nothing to it.
        return (source.getEntity() == null || !source.getEntity().getUUID().equals(owner)) && super.hurt(source, amount);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (owner != null) DEPLOYED.remove(owner, this);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "spring", 0, state -> state.setAndContinue(tickCount < 14 ? DEPLOY : IDLE)));
        controllers.add(new AnimationController<>(this, "gun", 0, state -> PlayState.STOP).triggerableAnim("shoot", SHOOT));
    }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity entity) {}
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean isAffectedByPotions() { return false; }
    @Override protected boolean shouldDropLoot() { return false; }
    @Override public int getMaxHeadYRot() { return 360; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.IRON_GOLEM_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.IRON_GOLEM_DEATH; }
    @Override public float getVoicePitch() { return 1.6F; }
}
