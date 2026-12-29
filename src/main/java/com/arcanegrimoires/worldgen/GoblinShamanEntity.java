package com.arcanegrimoires.worldgen;

import com.arcanegrimoires.magic.SpellEffects;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animation.RawAnimation;

/** Stays behind the other goblins, mending the wounded and stirring up the ones that fight. Any blow breaks his spell. */
public final class GoblinShamanEntity extends GoblinEntity {
    public static final float HEALING = 6;
    public static final int HEAL_TARGETS = 3, EMPOWER_TARGETS = 4;
    public static final int HEAL_COOLDOWN = 120, EMPOWER_COOLDOWN = 320, INTERRUPTED_COOLDOWN = 60;
    /** Lengths of the clips, and the tick of each one when the spell lands. */
    public static final int HEAL_TICKS = 24, HEAL_IMPACT = 18, EMPOWER_TICKS = 28, EMPOWER_IMPACT = 22;
    private static final int EMPOWERED_TICKS = 200, STAFF_COOLDOWN = 25;
    private static final double SPELL_RANGE = 10, TOO_CLOSE = 5, TOO_FAR = 11;
    private static final float WORTH_HEALING = 4;

    private static final RawAnimation HEAL = RawAnimation.begin().thenPlayAndHold("animation.goblin.heal");
    private static final RawAnimation EMPOWER = RawAnimation.begin().thenPlayAndHold("animation.goblin.empower");
    private static final DustParticleOptions MENDING = new DustParticleOptions(new Vector3f(.3F, .95F, .5F), 1);
    private static final DustParticleOptions FURY = new DustParticleOptions(new Vector3f(1, .32F, .12F), 1.1F);

    /** Those he stirred up: they lose it when he dies. */
    private final Set<UUID> empowered = new HashSet<>();
    private int healCooldown = 20, empowerCooldown = 40, staffCooldown;

    public GoblinShamanEntity(EntityType<? extends GoblinShamanEntity> type, Level level) {
        super(type, level);
        xpReward = 12;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return GoblinEntity.createAttributes()
                .add(Attributes.MAX_HEALTH, 28)
                .add(Attributes.MOVEMENT_SPEED, .3)
                .add(Attributes.ATTACK_DAMAGE, 3)
                .add(Attributes.ATTACK_KNOCKBACK, 1);
    }

    @Override protected Goal combatGoal() { return new KeepBehindGoal(); }

    private boolean casting() { return action() == Action.HEAL || action() == Action.EMPOWER; }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world) || !isAlive() || isNoAi() || !SpellEffects.canAttack(this)) return;
        if (healCooldown > 0) healCooldown--;
        if (empowerCooldown > 0) empowerCooldown--;
        if (staffCooldown > 0) staffCooldown--;
        if (action() != Action.NONE || tickCount % 5 != 0) return;
        if (healCooldown == 0 && !wounded(world).isEmpty()) begin(Action.HEAL, HEAL_TICKS);
        else if (empowerCooldown == 0 && !fighters(world).isEmpty()) begin(Action.EMPOWER, EMPOWER_TICKS);
    }

    private void begin(Action spell, int ticks) {
        getNavigation().stop();
        changeAction(spell, ticks);
        if (spell == Action.HEAL) playSound(SoundEvents.EVOKER_PREPARE_SUMMON, .5F, 1.7F);
    }

    @Override
    protected void channel(ServerLevel level, int left) {
        if (!casting()) return;
        getNavigation().stop();
        if (!SpellEffects.canAttack(this)) {
            interrupt(level);
            return;
        }
        boolean healing = action() == Action.HEAL;
        int tick = (healing ? HEAL_TICKS : EMPOWER_TICKS) - left;
        var targets = healing ? wounded(level) : fighters(level);
        if (!targets.isEmpty() && targets.getFirst() != this) getLookControl().setLookAt(targets.getFirst(), 30, 30);
        if (!healing && (tick == 6 || tick == 12)) {
            playSound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.6F, .6F);
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX(), getY() + .1, getZ(), 3, .25, .05, .25, .01);
        }
        if (tick < (healing ? HEAL_IMPACT : EMPOWER_IMPACT)) {
            // The ground draws the reach of the spell while there is still time to stop it.
            var color = healing ? MENDING : FURY;
            for (int i = 0; i < 3; i++) {
                double angle = tick * .35 + i * Mth.TWO_PI / 3;
                level.sendParticles(color, getX() + Math.cos(angle) * 1.1, getY() + .15 + tick * .06, getZ() + Math.sin(angle) * 1.1, 1, 0, 0, 0, 0);
            }
        } else if (tick == HEAL_IMPACT && healing) heal(level, targets);
        else if (tick == EMPOWER_IMPACT && !healing) empower(level, targets);
    }

    private void heal(ServerLevel level, List<GoblinEntity> targets) {
        healCooldown = HEAL_COOLDOWN;
        for (var goblin : targets) {
            goblin.heal(HEALING);
            ribbon(level, goblin, MENDING);
            level.sendParticles(ParticleTypes.HEART, goblin.getX(), goblin.getY(1.1), goblin.getZ(), 3, .25, .15, .25, 0);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, goblin.getX(), goblin.getY(.5), goblin.getZ(), 10, .35, .4, .35, 0);
        }
        playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.5F, .8F);
    }

    private void empower(ServerLevel level, List<GoblinEntity> targets) {
        empowerCooldown = EMPOWER_COOLDOWN;
        empowered.clear();
        for (var goblin : targets) {
            goblin.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, EMPOWERED_TICKS), this);
            goblin.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, EMPOWERED_TICKS), this);
            empowered.add(goblin.getUUID());
            ribbon(level, goblin, FURY);
            level.sendParticles(ParticleTypes.ANGRY_VILLAGER, goblin.getX(), goblin.getY(1.1), goblin.getZ(), 3, .25, .1, .25, 0);
            level.sendParticles(ParticleTypes.FLAME, goblin.getX(), goblin.getY(.3), goblin.getZ(), 10, .25, .3, .25, .02);
        }
        playSound(SoundEvents.PILLAGER_CELEBRATE, 1.4F, .9F);
        playSound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 2, .5F);
    }

    private void ribbon(ServerLevel level, LivingEntity to, DustParticleOptions color) {
        Vec3 from = position().add(0, 1.7, 0), path = to.getBoundingBox().getCenter().subtract(from);
        int steps = Mth.ceil(path.length() * 4);
        for (int i = 0; i <= steps; i++) {
            double along = (double) i / steps;
            level.sendParticles(color, from.x + path.x * along, from.y + path.y * along + Math.sin(along * Math.PI) * .8, from.z + path.z * along, 1, 0, 0, 0, 0);
        }
    }

    /** The goblins he can see that need it most, himself included. */
    private List<GoblinEntity> wounded(ServerLevel level) {
        var found = nearby(level);
        found.add(this);
        found.removeIf(goblin -> goblin.getMaxHealth() - goblin.getHealth() < WORTH_HEALING);
        found.sort(Comparator.comparingDouble(goblin -> goblin.getHealth() / goblin.getMaxHealth()));
        return found.subList(0, Math.min(HEAL_TARGETS, found.size()));
    }

    /** The goblins he can see that have an enemy and are not stirred up yet. */
    private List<GoblinEntity> fighters(ServerLevel level) {
        var found = nearby(level);
        found.removeIf(goblin -> goblin instanceof GoblinShamanEntity || goblin.getTarget() == null || goblin.hasEffect(MobEffects.DAMAGE_BOOST));
        found.sort(Comparator.comparingDouble(this::distanceToSqr));
        return found.subList(0, Math.min(EMPOWER_TARGETS, found.size()));
    }

    private List<GoblinEntity> nearby(ServerLevel level) {
        return new ArrayList<>(level.getEntitiesOfClass(GoblinEntity.class, getBoundingBox().inflate(SPELL_RANGE), goblin ->
                goblin != this && goblin.isAlive() && distanceToSqr(goblin) <= SPELL_RANGE * SPELL_RANGE && hasLineOfSight(goblin)));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean casting = casting();
        boolean damaged = super.hurt(source, amount);
        if (damaged && casting && isAlive() && level() instanceof ServerLevel level) interrupt(level);
        return damaged;
    }

    /** The spell is lost and he needs a moment before the next one. */
    private void interrupt(ServerLevel level) {
        if (casting()) changeAction(Action.NONE, 0);
        healCooldown = Math.max(healCooldown, INTERRUPTED_COOLDOWN);
        empowerCooldown = Math.max(empowerCooldown, INTERRUPTED_COOLDOWN);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.6, getZ(), 10, .2, .2, .2, .02);
        playSound(SoundEvents.FIRE_EXTINGUISH, .6F, 1.4F);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!(level() instanceof ServerLevel level) || !isDeadOrDying()) return;
        for (UUID id : empowered) {
            if (!(level.getEntity(id) instanceof GoblinEntity goblin) || !goblin.isAlive() || !goblin.hasEffect(MobEffects.DAMAGE_BOOST)) continue;
            goblin.removeEffect(MobEffects.DAMAGE_BOOST);
            goblin.removeEffect(MobEffects.MOVEMENT_SPEED);
            level.sendParticles(ParticleTypes.SMOKE, goblin.getX(), goblin.getY(.8), goblin.getZ(), 12, .25, .3, .25, .01);
        }
        empowered.clear();
    }

    /** Leaves the front to the others: backs away when someone comes close and uses the staff only as a last resort. */
    private final class KeepBehindGoal extends Goal {
        private int thinking;

        KeepBehindGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override public boolean canUse() { return getTarget() != null && getTarget().isAlive(); }
        @Override public void start() { setAggressive(true); }

        @Override
        public void stop() {
            setAggressive(false);
            getNavigation().stop();
        }

        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void tick() {
            LivingEntity enemy = getTarget();
            if (enemy == null || action() != Action.NONE) return;
            getLookControl().setLookAt(enemy, 30, 30);
            if (staffCooldown == 0 && isWithinMeleeAttackRange(enemy) && hasLineOfSight(enemy) && SpellEffects.canAttack(GoblinShamanEntity.this)) {
                attackTarget = enemy;
                staffCooldown = STAFF_COOLDOWN;
                getNavigation().stop();
                changeAction(Action.ATTACK, ATTACK_TICKS);
                return;
            }
            if (--thinking > 0) return;
            thinking = 10;
            double distance = distanceTo(enemy);
            if (distance < TOO_CLOSE) {
                Vec3 refuge = DefaultRandomPos.getPosAway(GoblinShamanEntity.this, 8, 4, enemy.position());
                if (refuge != null && enemy.distanceToSqr(refuge) > distance * distance) getNavigation().moveTo(refuge.x, refuge.y, refuge.z, 1.1);
            } else if (distance > TOO_FAR || !hasLineOfSight(enemy)) getNavigation().moveTo(enemy, .9);
            else if (getNavigation().getTargetPos() != null && enemy.distanceToSqr(Vec3.atCenterOf(getNavigation().getTargetPos())) < TOO_CLOSE * TOO_CLOSE) getNavigation().stop();
        }
    }

    @Override protected RawAnimation clip(Action action) { return action == Action.HEAL ? HEAL : action == Action.EMPOWER ? EMPOWER : super.clip(action); }
    @Override protected SoundEvent getAmbientSound() { return expression() == Expression.NEUTRAL ? SoundEvents.WITCH_AMBIENT : null; }
    @Override public float getVoicePitch() { return super.getVoicePitch() * .8F; }
}
