package com.arcanegrimoires.mob;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** A peaceful tinkerer. It strolls, stops to work with its wrench, waves when used, and runs away when hurt. */
public final class GnomeEngineerEntity extends PathfinderMob implements GeoEntity {
    // The clips' foot speed matches these modifiers at MOVEMENT_SPEED .2. Change them together.
    private static final double STROLL_SPEED = .68;
    private static final double PANIC_SPEED = 1.05;
    private static final int WORK_TICKS = 80;
    private static final int GREET_TICKS = 46;
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.gnome_engineer.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.gnome_engineer.walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("animation.gnome_engineer.run");
    private static final RawAnimation WORK = RawAnimation.begin().thenPlay("animation.gnome_engineer.work");
    private static final RawAnimation GREET = RawAnimation.begin().thenPlay("animation.gnome_engineer.greet");

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private int workTick;
    private int greetTick;
    private int nextWork = 200;
    private Player greeted;

    public GnomeEngineerEntity(EntityType<? extends GnomeEngineerEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 24)
                .add(Attributes.ARMOR, 8)
                .add(Attributes.MOVEMENT_SPEED, .2);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, PANIC_SPEED));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, STROLL_SPEED));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || player.isSecondaryUseActive()
                || player.getItemInHand(hand).getItem() instanceof SpawnEggItem) return super.mobInteract(player, hand);
        if (!level().isClientSide() && greetTick == 0 && hurtTime == 0) {
            stopWorking();
            greetTick = GREET_TICKS;
            greeted = player;
            triggerAnim("action", "greet");
            playSound(SoundEvents.VILLAGER_YES, .8F, 1.5F);
        }
        return InteractionResult.sidedSuccess(level().isClientSide());
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide()) {
            stopWorking();
            if (greetTick > 0) stopTriggeredAnim("action", "greet");
            greetTick = 0;
            greeted = null;
        }
        return hurt;
    }

    private void stopWorking() {
        if (workTick > 0) stopTriggeredAnim("action", "work");
        workTick = 0;
        nextWork = 300 + random.nextInt(400);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (greetTick > 0) {
            stand();
            if (greeted != null) getLookControl().setLookAt(greeted, 30, 30);
            if (--greetTick == 0) greeted = null;
        } else if (workTick > 0) {
            stand();
            // The wrench turns at .95, 1.6 and 2.25 seconds.
            int elapsed = WORK_TICKS - workTick;
            if (elapsed == 19 || elapsed == 32 || elapsed == 45) tighten();
            if (--workTick == 0) stopWorking();
        } else if (--nextWork <= 0 && onGround() && getNavigation().isDone() && hurtTime == 0) {
            workTick = WORK_TICKS;
            triggerAnim("action", "work");
        }
    }

    private void stand() {
        getNavigation().stop();
        getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0);
    }

    private void tighten() {
        playSound(SoundEvents.CHAIN_PLACE, .5F, 1.5F + random.nextFloat() * .2F);
        Vec3 tip = bodyPoint(0.50, 0.97, 0.68);
        ((ServerLevel) level()).sendParticles(ParticleTypes.ELECTRIC_SPARK, tip.x, tip.y, tip.z, 5, .06, .06, .06, .12);
    }

    /** A point given in blocks to the gnome's right, up and forward. */
    private Vec3 bodyPoint(double right, double up, double forward) {
        double yaw = Math.toRadians(yBodyRot), sin = Math.sin(yaw), cos = Math.cos(yaw);
        return new Vec3(getX() - cos * right - sin * forward, getY() + up, getZ() - sin * right + cos * forward);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        // The backpack chimney.
        if (level().isClientSide() && isAlive() && random.nextInt(14) == 0) {
            Vec3 chimney = bodyPoint(.15, .96, -.27);
            level().addParticle(ParticleTypes.SMOKE, chimney.x, chimney.y, chimney.z, 0, .03, 0);
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement", 4, state -> {
            // GeckoLib's own movement check misses a stroll this slow. This speed settles near .16 walking and .4 fleeing.
            float speed = walkAnimation.speed(state.getPartialTick());
            if (speed < .05F) return state.setAndContinue(IDLE);
            return state.setAndContinue(speed > .27F ? RUN : WALK);
        }));
        controllers.add(new AnimationController<>(this, "action", 4, state -> PlayState.STOP)
                .triggerableAnim("work", WORK)
                .triggerableAnim("greet", GREET));
    }

    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return animations; }
    @Override public float getVoicePitch() { return super.getVoicePitch() * 1.45F; }
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.VILLAGER_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.VILLAGER_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.VILLAGER_DEATH; }
}
