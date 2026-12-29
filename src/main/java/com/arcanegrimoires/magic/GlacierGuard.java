package com.arcanegrimoires.magic;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.List;

/** Server-only behaviour. Clients use the regular snow golem and snowball renderers. */
public final class GlacierGuard extends SnowGolem {
    static final int COUNT = 6;
    private static final int SIGHT = 60;
    private final Cast cast;
    private final Vec3 center;
    private final List<Snowball> shots = new ArrayList<>();

    private GlacierGuard(Cast cast, Vec3 center) {
        super(EntityType.SNOW_GOLEM,cast.level);
        this.cast = cast;
        this.center = center;
        SpellEffects.ownSummon(cast.player,this);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(32);
        getAttribute(Attributes.ARMOR).setBaseValue(6);
        getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(SIGHT);
        setHealth(getMaxHealth());
        setPersistenceRequired();
    }

    static void summon(Cast cast, Vec3 center, GlacierField field, List<GlacierGuard> guards) {
        double turn = cast.level.random.nextDouble()*Math.PI*2;
        for (int i=0;i<COUNT;i++) {
            var guard = new GlacierGuard(cast,center);
            // Try other cells in the same sector if the first is occupied or powder snow.
            for (int n=0;n<36;n++) {
                double a = turn+i*Math.PI*2/COUNT+(n%2==0 ? 1 : -1)*(n%9)*.05;
                double r = n==0 ? 42+i*2 : 21+(i*17+n*11)%34;
                Vec3 at = field.guardSite(r*Math.cos(a),r*Math.sin(a));
                if (at==null) continue;
                guard.moveTo(at);
                if (!cast.level.noCollision(guard) || !cast.level.isUnobstructed(guard)) continue;
                if (cast.level.addFreshEntity(guard)) {
                    guards.add(guard);
                    guard.flurry();
                }
                break;
            }
        }
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new RangedAttackGoal(this,1.16,16,26));
    }

    @Override public PlayerTeam getTeam() { return cast==null ? null : cast.player.getTeam(); }
    @Override public boolean isAlliedTo(Entity other) {
        return cast!=null && (other==cast.player || cast.player.isAlliedTo(other)) || super.isAlliedTo(other);
    }

    private boolean hostile(LivingEntity target) {
        if (!cast.enemy(target) || cast.allied(target) || target.isAlliedTo(cast.player)
                || !(target instanceof Mob || target instanceof ServerPlayer p && !p.isCreative())) return false;
        double x = target.getX()-center.x, z = target.getZ()-center.z;
        return x*x+z*z<=cast.radiusSquared(IceAge.RADIUS);
    }

    @Override public void setTarget(LivingEntity target) {
        super.setTarget(target!=null && hostile(target) ? target : null);
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if ((tickCount+getId())%10!=0) return;
        LivingEntity best = null;
        double score = Double.MAX_VALUE;
        for (var foe : cast.level.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(SIGHT),this::hostile)) {
            double distance = distanceToSqr(foe);
            if (distance>SIGHT*SIGHT || distance>=score || !canAttack(foe)) continue;
            double cost = distance + (getSensing().hasLineOfSight(foe) ? 0 : SIGHT*SIGHT);
            if (cost<score) { score=cost; best=foe; }
        }
        if (best!=getTarget()) setTarget(best);
        shots.removeIf(Entity::isRemoved);
    }

    @Override public void performRangedAttack(LivingEntity target,float power) {
        if (!hostile(target) || !hasLineOfSight(target)) return;
        var shot = new FrostBall(this);
        Vec3 aim = target.getBoundingBox().getCenter().subtract(shot.position());
        shot.shoot(aim.x,aim.y+aim.horizontalDistance()*.09,aim.z,1.85F,.45F);
        if (cast.level.addFreshEntity(shot)) {
            shots.add(shot);
            playSound(SoundEvents.SNOW_GOLEM_SHOOT,1,1.08F);
        }
    }

    private void flurry() {
        cast.level.sendParticles(ParticleTypes.SNOWFLAKE,getX(),getY()+.9,getZ(),36,.46,.65,.46,.09);
    }

    void dismiss() {
        shots.forEach(Entity::discard);
        shots.clear();
        if (!isRemoved()) {
            flurry();
            discard();
        }
    }

    @Override public boolean isSensitiveToWater() { return false; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean saveAsPassenger(CompoundTag data) { return false; }
    @Override public boolean canUsePortal(boolean passengers) { return false; }
    @Override protected boolean shouldDropLoot() { return false; }
    @Override public boolean shouldDropExperience() { return false; }
    @Override public boolean readyForShearing() { return false; }

    private static final class FrostBall extends Snowball {
        private final GlacierGuard guard;

        FrostBall(GlacierGuard guard) {
            super(guard.level(),guard);
            this.guard = guard;
        }

        @Override protected boolean canHitEntity(Entity entity) {
            return entity instanceof LivingEntity living && guard.hostile(living) && super.canHitEntity(entity);
        }

        @Override protected void onHitEntity(EntityHitResult hit) {
            // Recheck on contact: a player can change teams after the shot was fired.
            if (!(hit.getEntity() instanceof LivingEntity victim) || !guard.hostile(victim)) return;
            Cast c = guard.cast;
            c.magicDamage(victim,3);
            c.effect(victim,MobEffects.MOVEMENT_SLOWDOWN,40,1);
            int cap = victim.getTicksRequiredToFreeze()+4;
            if (victim.getTicksFrozen()<cap) victim.setTicksFrozen(Math.min(cap,victim.getTicksFrozen()+40));
            c.level.sendParticles(ParticleTypes.SNOWFLAKE,getX(),getY(),getZ(),12,.22,.22,.22,.06);
        }

        @Override public boolean shouldBeSaved() { return false; }
        @Override public boolean saveAsPassenger(CompoundTag data) { return false; }
        @Override public boolean canUsePortal(boolean passengers) { return false; }
    }
}
