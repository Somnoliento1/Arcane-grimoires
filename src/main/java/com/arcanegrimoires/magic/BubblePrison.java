package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** Server-authoritative launch, body prison, then two independent head capsules. */
public final class BubblePrison {
    public static final int REACH=23, LAUNCH=8, MAIN=70, HEAD=40;
    public static final int FIRST_HEAD=LAUNCH+MAIN, SECOND_HEAD=FIRST_HEAD+HEAD, END=SECOND_HEAD+HEAD;
    public static final double LIFT=2.2;
    public static final float DPS=3F;
    /** Ticks a mob can hold someone: less than a third of what a player does, and nothing stays on the head. */
    public static final int MOB_HOLD=20;
    private static final Map<LivingEntity,BubblePrison> ACTIVE=new IdentityHashMap<>();
    private static long nextId;
    private final long id=++nextId;
    private final Cast cast;
    private final LivingEntity target;
    private final long start;
    private final Vec3 origin,facing;
    private final Set<ServerPlayer> viewers=new HashSet<>();
    private Vec3 base;
    private int originalAir;
    private boolean sealed,closed;
    private MobEffectInstance ownedSlow;

    private BubblePrison(Cast c,LivingEntity target){
        this.cast=c;this.target=target;start=c.level.getGameTime();
        origin=c.eye.add(c.look.scale(.86)).add(0,-.14,0);
        facing=c.look.normalize();
    }

    static void cast(Cast c){
        Vec3 end=c.aim(REACH);
        var target=c.hits(c.eye,end,.68).stream()
                .filter(e->!c.caster.isAlliedTo(e)&&!e.isAlliedTo(c.caster)
                        &&e.getBoundingBox().distanceToSqr(c.eye)<=REACH*REACH)
                .findFirst().orElse(null);
        if(target==null){c.fail("message.arcane_grimoires.bubble.range");return;}
        if(ACTIVE.containsKey(target)||Plunge.carries(target)||GravityCollapse.carries(target)||RaisedGround.carries(target)){c.fail("message.arcane_grimoires.bubble.trapped");return;}
        var bubble=new BubblePrison(c,target);
        ACTIVE.put(target,bubble);
        c.focusVisual(target.getBoundingBox().getCenter());
        c.sound(SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT,bubble.origin,.65F,1.4F);
        bubble.sync(0);
        MagicRuntime.scheduleWorld(c.level,END,age->bubble.advance(age+1));
    }

    public static boolean suspended(Entity entity){
        if(!(entity instanceof LivingEntity living)||!(entity.level() instanceof ServerLevel))return false;
        var prison=ACTIVE.get(living);
        return prison!=null&&!prison.closed&&living.isAlive()&&living.level()==prison.cast.level
                &&prison.age()>=LAUNCH&&prison.age()<FIRST_HEAD;
    }

    public static boolean active(LivingEntity entity){return ACTIVE.containsKey(entity);}

    static int phase(int age){return age<LAUNCH?0:age<FIRST_HEAD?1:age<SECOND_HEAD?2:age<END?3:4;}
    static boolean drainPulse(int age){return age>LAUNCH&&age<=END&&(age-LAUNCH)%10==0;}
    static double rise(int age){
        double t=Math.max(0,Math.min(1,(age-LAUNCH)/16.0));
        return LIFT*(1-Math.pow(1-t,3));
    }
    private int age(){return (int)(cast.level.getGameTime()-start);}

    private boolean valid(){
        return target.isAlive()&&!target.isRemoved()&&target.level()==cast.level
                &&cast.validCaster()
                &&cast.enemy(target)&&!cast.caster.isAlliedTo(target)&&!target.isAlliedTo(cast.caster);
    }

    private boolean advance(int age){
        if(closed)return false;
        if(!valid()){close(false);return false;}
        if(cast.player==null&&age>=LAUNCH+MOB_HOLD){close(true);return false;}
        if(age==LAUNCH){
            sealed=true;originalAir=target.getAirSupply();base=target.position();
            target.stopRiding();target.ejectPassengers();target.stopUsingItem();
            cast.sound(SoundEvents.GENERIC_SPLASH,target.position(),.78F,1.18F);
            burst(target.getBoundingBox().getCenter(),false);
        }
        if(age>=LAUNCH){
            target.setAirSupply(0);
            // Half-second pulses total 10.5 + 6 + 6, without bypassing vanilla damage protection.
            if(drainPulse(age)){
                cast.magicDamage(target,DPS/2F);
                if(!valid()){close(false);return false;}
            }
            if(age<FIRST_HEAD){
                Vec3 at=base.add(0,rise(age),0);
                if(cast.canPlace(target,at)&&target.position().distanceToSqr(at)>1e-7){
                    if(target instanceof ServerPlayer player)
                        player.connection.teleport(at.x,at.y,at.z,player.getYRot(),player.getXRot(),
                                Set.of(RelativeMovement.X_ROT,RelativeMovement.Y_ROT));
                    else target.setPos(at);
                }
                target.setDeltaMovement(Vec3.ZERO);target.resetFallDistance();target.hurtMarked=true;
            }else{
                if(age==FIRST_HEAD){
                    burst(target.getBoundingBox().getCenter(),true);
                    target.resetFallDistance();target.setDeltaMovement(0,-.08,0);target.hurtMarked=true;
                }
                // Undo the lift even for floating/NoAI mobs which do not follow vanilla gravity.
                // Ordinary mobs and players fall naturally and can immediately move horizontally.
                if(age>FIRST_HEAD&&age<=FIRST_HEAD+20&&target.getY()>base.y+.03){
                    if(target instanceof Mob mob&&(mob.isNoAi()||target.isNoGravity())){
                        target.move(MoverType.SELF,new Vec3(0,-Math.min(.23,target.getY()-base.y),0));
                    }
                    target.resetFallDistance();
                }
                if(age==SECOND_HEAD)burst(head(),true);
                if(age<END)slow();
            }
            if(age<END&&age%4==0){
                Vec3 center=age<FIRST_HEAD?target.getBoundingBox().getCenter():head();
                double spread=age<FIRST_HEAD?Math.max(.25,target.getBbWidth()*.35):.23;
                cast.level.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP,center.x,center.y,center.z,4,spread,.28,spread,.035);
                cast.level.sendParticles(ParticleTypes.BUBBLE_POP,center.x,center.y+.2,center.z,2,spread,.12,spread,.015);
            }
        }
        if(age==END){close(true);return false;}
        if(age==LAUNCH||age==FIRST_HEAD||age==SECOND_HEAD||age%10==0)sync(age);
        return true;
    }

    // Short refreshed leases leave stronger and pre-existing status effects intact.
    private void slow(){
        var current=target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        if(current!=null&&current.getAmplifier()>1)return;
        if(current!=null&&current.getAmplifier()==1&&current.getDuration()>3)return;
        var effect=new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,2,1,false,false,true);
        if(target.addEffect(effect,cast.caster)&&current==null)ownedSlow=target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
    }

    private Vec3 head(){return target.position().add(0,target.getEyeHeight(),0);}
    private void burst(Vec3 p,boolean sound){
        cast.level.sendParticles(ParticleTypes.SPLASH,p.x,p.y,p.z,22,.48,.32,.48,.12);
        cast.level.sendParticles(ParticleTypes.BUBBLE_POP,p.x,p.y,p.z,12,.44,.28,.44,.045);
        if(sound){
            cast.sound(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP,p,.92F,1.05F);
            cast.sound(SoundEvents.GENERIC_SPLASH,p,.72F,1.22F);
        }
    }

    private void sync(int age){
        viewers.addAll(PlayerLookup.around(cast.level,origin,56));
        if(target.level()==cast.level){
            viewers.addAll(PlayerLookup.around(cast.level,target.position(),64));
            if(!target.isRemoved())viewers.addAll(PlayerLookup.tracking(target));
        }
        var cue=new ArcaneVisuals.BubbleCue(id,cast.caster.getId(),target.getId(),age,origin,facing,
                target.getBoundingBox().getCenter(),head(),target.getBbWidth(),target.getBbHeight());
        for(var viewer:viewers)if(!viewer.hasDisconnected()&&viewer.level()==cast.level)ArcaneVisuals.bubble(viewer,cue);
    }

    private void close(boolean pop){
        if(closed)return;closed=true;ACTIVE.remove(target,this);
        if(target.isAlive()&&sealed){
            target.setAirSupply(Math.min(originalAir,target.getMaxAirSupply()));
            if(target.getEffect(MobEffects.MOVEMENT_SLOWDOWN)==ownedSlow&&ownedSlow!=null
                    &&ownedSlow.getAmplifier()==1&&ownedSlow.getDuration()<=2)
                target.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            if(target.level()==cast.level){
                if(age()<FIRST_HEAD){target.setDeltaMovement(0,-.08,0);target.resetFallDistance();target.hurtMarked=true;}
                if(pop)burst(head(),true);
            }
        }
        sync(-1);
    }
    public static void died(Entity entity){
        if(entity instanceof LivingEntity living){
            var prison=ACTIVE.get(living);if(prison!=null)prison.close(false);
        }
    }
    static void stop(ServerLevel level){ACTIVE.values().removeIf(prison->prison.cast.level==level);}
}
