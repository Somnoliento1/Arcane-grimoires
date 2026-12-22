package com.arcanegrimoires.magic;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** Input split, server-owned shell visuals and independent oxygen wards. */
public final class WaterShell {
    public static final int SLOT=2, HOLD_TICKS=10, BODY_TICKS=220, OXYGEN_COOLDOWN=64, TRANSFER_TICKS=6;
    public static final double ALLY_REACH=12;
    public static final int BODY=0, PERSONAL=1, ALLY=2;
    private static final int CONDUIT_LEASE=8;
    private record Press(ServerLevel level,long at,int lane){}
    private static final Map<ServerPlayer,Press> PRESSES=new IdentityHashMap<>();
    private static final Map<LivingEntity,Ward> BODIES=new IdentityHashMap<>();
    private static final Map<ServerPlayer,Ward> OXYGEN=new IdentityHashMap<>();
    private static long sequence;
    private WaterShell(){}

    public static boolean isSpell(AbstractGrimoire book,int slot){return slot==SLOT&&book!=null&&"abyssal_tides".equals(book.id);}
    public static boolean hold(long ticks){return ticks>=HOLD_TICKS;}
    public static boolean validCaster(ServerPlayer player){
        var data=GrimoireHolder.of(player);
        return player.isAlive()&&!player.isSpectator()&&!player.hasDisconnected()&&!player.isChangingDimension()
                &&data.assigned()&&!data.binding&&isSpell(data.activeBook(),SLOT)&&SpellEffects.canAttack(player)
                &&!SolarPillar.channeling(player)&&!Supernova.charging(player)&&!LeviathanDeluge.invoking(player)
                &&player.containerMenu==player.inventoryMenu;
    }
    private static boolean validPress(ServerPlayer p,Press press){
        return validCaster(p)&&p.serverLevel()==press.level&&GrimoireHolder.of(p).active==press.lane;
    }
    public static void press(ServerPlayer p){
        if(validCaster(p))PRESSES.putIfAbsent(p,new Press(p.serverLevel(),p.serverLevel().getGameTime(),GrimoireHolder.of(p).active));
    }
    public static void release(ServerPlayer p){
        var press=PRESSES.remove(p);
        if(press==null||!validPress(p,press))return;
        if(hold(p.serverLevel().getGameTime()-press.at))ArcaneNetwork.castOxygen(p,false);
        else ArcaneNetwork.cast(p,SLOT);
    }
    public static void cancelPress(ServerPlayer p){PRESSES.remove(p);}
    public static void tickInput(ServerPlayer p){
        var press=PRESSES.get(p);
        if(press==null)return;
        if(!validPress(p,press)){PRESSES.remove(p);return;}
        if(hold(p.serverLevel().getGameTime()-press.at)){
            PRESSES.remove(p);ArcaneNetwork.castOxygen(p,false);
        }
    }

    static void body(Cast c){
        c.effect(c.caster,MobEffects.ABSORPTION,BODY_TICKS,2);
        var old=BODIES.get(c.caster);if(old!=null)old.close(false);
        var ward=new Ward(c,c.caster,BODY);
        BODIES.put(c.caster,ward);ward.sync();
        // Exactly the existing eleven 1.2-point heals, independent of early visual
        // depletion of the absorption. Do not alter the original potion or its job.
        c.later(BODY_TICKS,age->{if(age%20==0)c.caster.heal(1.2F);return true;});
    }

    public static boolean bodyActive(LivingEntity p){return BODIES.containsKey(p);}
    public static boolean oxygenActive(ServerPlayer p){return OXYGEN.containsKey(p);}

    /** Manual dismissal never spends mana nor starts another cooldown. */
    public static boolean dismissPersonal(ServerPlayer p){
        var existing=OXYGEN.get(p);
        if(existing==null)return false;
        existing.close(true);return true;
    }

    public static ServerPlayer aimedAlly(Cast c){
        var ally=c.aimedAlly(ALLY_REACH);
        return ally!=null&&ally!=c.player&&ally.isAlive()&&!ally.isSpectator()&&!ally.hasDisconnected()
                &&!ally.isChangingDimension()&&ally.level()==c.level?ally:null;
    }

    public static boolean oxygen(Cast c,ServerPlayer target,boolean ally){
        if(OXYGEN.containsKey(target)){c.fail("Ese jugador ya tiene una burbuja de oxígeno.");return false;}
        var ward=new Ward(c,target,ally?ALLY:PERSONAL);
        OXYGEN.put(target,ward);
        target.setAirSupply(target.getMaxAirSupply());ward.vision();
        c.sound(SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT,target.getEyePosition(),.65F,1.5F);
        ward.sync();
        return true;
    }

    public static void tickWorld(ServerLevel level){
        for(var ward:new ArrayList<>(BODIES.values()))if(ward.level==level)ward.tick();
        for(var ward:new ArrayList<>(OXYGEN.values()))if(ward.level==level)ward.tick();
    }
    /** Fabric's accepted hurt callback includes damage sources fully absorbed by yellow hearts. */
    public static void afterDamage(LivingEntity target,DamageSource source,float base,float damage,boolean blocked){
        if(!(base>0||damage>0))return;
        var oxygen=OXYGEN.get(target);if(oxygen!=null)oxygen.close(true);
        var body=BODIES.get(target);if(body!=null&&target.getAbsorptionAmount()<=.001F)body.close(true);
    }

    public static void clear(ServerPlayer p){
        cancelPress(p);
        var body=BODIES.get(p);if(body!=null)body.close(false);
        var oxygen=OXYGEN.get(p);if(oxygen!=null)oxygen.close(false);
    }
    public static void stop(ServerLevel level){
        for(var ward:new ArrayList<>(BODIES.values()))if(ward.level==level)ward.close(false);
        for(var ward:new ArrayList<>(OXYGEN.values()))if(ward.level==level)ward.close(false);
        PRESSES.values().removeIf(press->press.level==level);
    }
    public static void tracking(ServerPlayer target,ServerPlayer viewer){
        var body=BODIES.get(target);if(body!=null)body.sendTo(viewer);
        var oxygen=OXYGEN.get(target);if(oxygen!=null)oxygen.sendTo(viewer);
    }

    private static final class Ward {
        final long id=++sequence;
        final int mode,casterId;
        final LivingEntity target;
        final ServerLevel level;
        final Vec3 origin;
        final long start;
        final Set<ServerPlayer> viewers=new HashSet<>();
        MobEffectInstance ownedConduit;
        boolean closed;

        Ward(Cast c,LivingEntity target,int mode){
            this.mode=mode;this.casterId=c.caster.getId();this.target=target;level=c.level;start=level.getGameTime();
            origin=c.eye.add(c.look.scale(.52)).add(c.right.scale(.24)).add(0,-.23,0);
        }
        int age(){return (int)Math.min(Integer.MAX_VALUE,Math.max(0,level.getGameTime()-start));}
        Vec3 point(){return mode==BODY?target.getBoundingBox().getCenter():target.getEyePosition();}
        boolean valid(){return target.isAlive()&&!target.isRemoved()&&!target.isSpectator()
                &&(!(target instanceof ServerPlayer p)||!p.hasDisconnected()&&!p.isChangingDimension())&&target.level()==level;}
        void tick(){
            if(closed)return;
            if(!valid()){close(false);return;}
            int age=age();
            if(mode==BODY){
                if(age>=BODY_TICKS||target.getAbsorptionAmount()<=.001F){close(true);return;}
                if(age%4==0)healingSpiral(age);
            }else{
                target.setAirSupply(target.getMaxAirSupply());
                vision();
            }
            if(age%20==0)sync();
        }
        void healingSpiral(int age){
            // A few points rising around the bubble instead of the old horizontal rings.
            for(int i=0;i<3;i++){
                double t=(age*.018+i/3.0)%1,a=age*.16+i*Math.PI*2/3;
                double radius=.77+.15*Math.sin(Math.PI*t);
                Vec3 p=target.position().add(Math.cos(a)*radius,.15+2*t,Math.sin(a)*radius);
                var type=i==0?ParticleTypes.NAUTILUS:i==1?ParticleTypes.GLOW:ParticleTypes.BUBBLE_POP;
                level.sendParticles(type,p.x,p.y,p.z,1,.025,.045,.025,.008);
            }
        }
        void vision(){
            if(!target.isEyeInFluid(FluidTags.WATER)){clearVision();return;}
            var current=target.getEffect(MobEffects.CONDUIT_POWER);
            if(current!=null&&current!=ownedConduit)return; // a real conduit or other magic is never overwritten
            if(current!=null&&(current.getAmplifier()!=0||current.getDuration()>CONDUIT_LEASE)){ownedConduit=null;return;}
            if(current==null||current.getDuration()<=3){
                target.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER,CONDUIT_LEASE,0,true,false,false));
                ownedConduit=target.getEffect(MobEffects.CONDUIT_POWER);
            }
        }
        void clearVision(){
            if(ownedConduit!=null&&target.getEffect(MobEffects.CONDUIT_POWER)==ownedConduit
                    &&ownedConduit.getAmplifier()==0&&ownedConduit.getDuration()<=CONDUIT_LEASE
                    &&ownedConduit.isAmbient()&&!ownedConduit.isVisible())target.removeEffect(MobEffects.CONDUIT_POWER);
            ownedConduit=null;
        }
        ArcaneVisuals.ShellCue cue(int age){
            return new ArcaneVisuals.ShellCue(id,casterId,target.getId(),mode,age,origin,point());
        }
        void sendTo(ServerPlayer viewer){
            if(viewer.level()==level&&!viewer.hasDisconnected()){viewers.add(viewer);ArcaneVisuals.shell(viewer,cue(age()));}
        }
        void sync(){
            Set<ServerPlayer> next=new HashSet<>(PlayerLookup.tracking(target));if(target instanceof ServerPlayer p)next.add(p);
            var packet=cue(age());var removal=cue(-1);
            for(var viewer:viewers)if(!next.contains(viewer)&&viewer.level()==level&&!viewer.hasDisconnected())ArcaneVisuals.shell(viewer,removal);
            viewers.clear();
            for(var viewer:next)if(viewer.level()==level&&!viewer.hasDisconnected()){
                viewers.add(viewer);ArcaneVisuals.shell(viewer,packet);
            }
        }
        void close(boolean pop){
            if(closed)return;closed=true;
            if(mode==BODY)BODIES.remove(target,this);
            else {OXYGEN.remove(target,this);clearVision();}
            if(pop&&target.level()==level){
                Vec3 p=point();
                level.playSound(null,p.x,p.y,p.z,SoundEvents.BUBBLE_COLUMN_BUBBLE_POP,SoundSource.PLAYERS,.92F,1.18F);
                double spread=mode==BODY?.66:.23;
                level.sendParticles(ParticleTypes.SPLASH,p.x,p.y,p.z,mode==BODY?24:12,spread,spread,spread,.06);
                level.sendParticles(ParticleTypes.BUBBLE_POP,p.x,p.y,p.z,mode==BODY?16:8,spread,spread,spread,.04);
            }
            var packet=cue(-1);
            for(var viewer:viewers)if(viewer.level()==level&&!viewer.hasDisconnected())ArcaneVisuals.shell(viewer,packet);
            viewers.clear();
        }
    }
}
