package com.arcanegrimoires.mob;

import com.arcanegrimoires.ArcaneSounds;
import com.arcanegrimoires.coliseum.GladiatorNetEntity;
import com.arcanegrimoires.magic.SpellEffects;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;

/** The last fight of the coliseum. It nets whoever keeps their distance and whirls once it is cornered. */
public final class GladiatorChampionEntity extends SkeletonGladiatorEntity {
    static final int THROW_COOLDOWN = 150;
    static final int SPIN_COOLDOWN = 130;
    private static final double SPIN_REACH = 3.8;
    /** The hand lets go .45 s into the clip, plus the controller's 2-tick blend. */
    private static final int RELEASE_TICK = 11;

    private enum Act {
        NONE(0), TAUNT(40), THROW(18), SPIN(24);

        final int ticks;
        final String clip = name().toLowerCase(Locale.ROOT);

        Act(int ticks) { this.ticks = ticks; }
    }

    private final ServerBossEvent bar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_6);
    private Act act = Act.NONE;
    private int actTick;
    private int throwWait = 60;
    private int spinWait = 60;

    public GladiatorChampionEntity(EntityType<? extends GladiatorChampionEntity> type, Level level) {
        super(type, level);
        xpReward = 60;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return SkeletonGladiatorEntity.createAttributes()
                .add(Attributes.MAX_HEALTH, 160)
                .add(Attributes.ARMOR, 10)
                .add(Attributes.ATTACK_DAMAGE, 11)
                .add(Attributes.MOVEMENT_SPEED, .29)
                .add(Attributes.KNOCKBACK_RESISTANCE, .85)
                .add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.FOLLOW_RANGE, 40);
    }

    /** Its entrance: sword to the sky before the first step. */
    public void announce() { begin(Act.TAUNT); }

    private void begin(Act next) {
        act = next;
        actTick = 0;
        triggerAnim("combat", next.clip);
        if (next == Act.TAUNT) playSound(ArcaneSounds.CHAMPION_ROAR, 3, .8F);
        if (next == Act.THROW) playSound(SoundEvents.ARMOR_EQUIP_CHAIN.value(), 1.4F, .6F);
        if (next == Act.SPIN) playSound(SoundEvents.TRIDENT_RIPTIDE_1.value(), 1, .7F);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        return act == Act.NONE && super.doHurtTarget(target);
    }

    @Override
    protected void customServerAiStep() {
        LivingEntity target = getTarget();
        if (act != Act.NONE) {
            holdGround(target);
            actTick++;
            if (act == Act.THROW && actTick == RELEASE_TICK && target != null) cast(target);
            if (act == Act.SPIN && (actTick == 9 || actTick == 16)) whirl(target);
            if (actTick < act.ticks) return;
            // The act cancelled the path, and the melee goal is slow to look for a new one.
            if (target != null) getNavigation().moveTo(target, 1.2);
            act = Act.NONE;
            return;
        }
        super.customServerAiStep();
        throwWait--;
        spinWait--;
        if (target == null || !target.isAlive() || swinging() || !SpellEffects.canAttack(this)) return;
        double distance = distanceTo(target);
        if (spinWait <= 0 && distance < SPIN_REACH && (getHealth() < getMaxHealth() / 2 || foes(target).size() > 1)) {
            spinWait = SPIN_COOLDOWN;
            begin(Act.SPIN);
        } else if (throwWait <= 0 && distance > 4 && distance < 18 && hasLineOfSight(target)
                && !SpellEffects.has(target, SpellEffects.Mark.NET_GRACE)) {
            throwWait = THROW_COOLDOWN;
            begin(Act.THROW);
        }
    }

    private void cast(LivingEntity target) {
        var net = new GladiatorNetEntity(level(), this);
        Vec3 aim = target.position().add(0, target.getBbHeight() * .5, 0).subtract(net.position());
        net.shoot(aim.x, aim.y + aim.horizontalDistance() * .07, aim.z, 1.25F, 1.5F);
        level().addFreshEntity(net);
        playSound(ArcaneSounds.NET_THROW, 1.5F, .8F);
    }

    private void whirl(LivingEntity target) {
        playSound(ArcaneSounds.CHAMPION_SWEEP, 1.4F, 1);
        if (level() instanceof ServerLevel level) for (int i = 0; i < 8; i++) {
            double angle = Mth.TWO_PI * i / 8;
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, getX() + Math.cos(angle) * 2.4, getY(.5), getZ() + Math.sin(angle) * 2.4, 1, 0, 0, 0, 0);
        }
        float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * .75F;
        for (LivingEntity hit : foes(target)) {
            if (hit.hurt(damageSources().mobAttack(this), damage)) hit.knockback(.9, getX() - hit.getX(), getZ() - hit.getZ());
        }
    }

    /** The target and any player within reach of the whirl. */
    private List<LivingEntity> foes(LivingEntity target) {
        return level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(SPIN_REACH, .5, SPIN_REACH),
                living -> living != this && (living == target || living instanceof Player) && distanceTo(living) <= SPIN_REACH
                        && canAttack(living) && hasLineOfSight(living));
    }

    @Override
    protected AnimationController<SkeletonGladiatorEntity> combatClips(AnimationController<SkeletonGladiatorEntity> controller) {
        super.combatClips(controller);
        for (Act clip : List.of(Act.TAUNT, Act.THROW, Act.SPIN))
            controller.triggerableAnim(clip.clip, RawAnimation.begin().thenPlay("animation.gladiator_champion." + clip.clip));
        return controller;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) bar.setProgress(getHealth() / getMaxHealth());
    }

    @Override
    public void setCustomName(Component name) {
        super.setCustomName(name);
        // The constructor of the parent runs before the bar exists.
        if (bar != null) bar.setName(getDisplayName());
    }

    @Override public void startSeenByPlayer(ServerPlayer player) { super.startSeenByPlayer(player); bar.addPlayer(player); }
    @Override public void stopSeenByPlayer(ServerPlayer player) { super.stopSeenByPlayer(player); bar.removePlayer(player); }
    @Override public float getVoicePitch() { return .62F + Mth.nextFloat(random, -.05F, .05F); }
    @Override protected float getSoundVolume() { return 1.4F; }
}
