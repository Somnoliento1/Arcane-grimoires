package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** An anchored, server-owned mist zone. No blocks, decoys or extra entities are spawned. */
public final class MistCurtain {
    public static final int DURATION=260,WANDER_INTERVAL=30;
    public static final double RADIUS=14,HEIGHT=6;
    public static final float DODGE_CHANCE=.35F;
    private static final double TRACK_DISTANCE=72;
    private static final Map<ServerLevel,Field> FIELDS=new IdentityHashMap<>();
    private static long sequence;
    private MistCurtain(){}

    public static boolean contains(Vec3 center,Vec3 point){
        double dx=point.x-center.x,dz=point.z-center.z,dy=point.y-center.y;
        return dy>=0&&dy<=HEIGHT&&dx*dx+dz*dz<=RADIUS*RADIUS;
    }

    static void cast(Cast c){
        c.effect(c.caster,MobEffects.INVISIBILITY,DURATION,0);
        SpellEffects.conceal(c,DURATION);
        // Preserve the existing 35% evasion of entity-sourced attacks, replacing the decoys with vapor.
        SpellEffects.ward(c.caster,SpellEffects.Ward.MIST,DURATION,(source,amount)->{
            if(!(source.getEntity() instanceof LivingEntity)||c.caster.getRandom().nextFloat()>=DODGE_CHANCE)return true;
            Vec3 at=c.caster.getBoundingBox().getCenter();
            c.level.sendParticles(ParticleTypes.CLOUD,at.x,at.y,at.z,13,.38,.55,.38,.037);
            c.level.sendParticles(ParticleTypes.BUBBLE_POP,at.x,at.y,at.z,6,.45,.28,.45,.018);
            c.level.playSound(null,at.x,at.y,at.z,SoundEvents.BUBBLE_COLUMN_BUBBLE_POP,SoundSource.PLAYERS,.7F,.8F);
            return false;
        });
        for(var target:c.enemies(c.caster.position(),30)){
            if(target instanceof Mob mob){
                boolean chasing=mob.getTarget()==c.caster;
                if(chasing){mob.setTarget(null);mob.getNavigation().stop();}
                if(mob.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET)
                        &&mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null)==c.caster){
                    mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);mob.getNavigation().stop();
                }
            }
        }
        var field=FIELDS.computeIfAbsent(c.level,ignored->new Field());
        var zone=new Zone(++sequence,c,c.caster.position(),c.level.getGameTime());
        field.zones.add(zone);
        zone.sync(c.level,0);
        updateMobs(c.level,field);
    }

    private static final class Field {
        final List<Zone> zones=new ArrayList<>();
        final Map<Mob,Long> nextWander=new IdentityHashMap<>();
    }

    private static final class Zone {
        final long id,start;
        final LivingEntity owner;
        final Cast cast;
        final Vec3 center;
        final AABB bounds;
        final Map<ServerPlayer,Boolean> viewers=new IdentityHashMap<>();
        Zone(long id,Cast cast,Vec3 center,long start){
            this.id=id;this.cast=cast;this.owner=cast.caster;this.center=center;this.start=start;
            bounds=new AABB(center.x-RADIUS,center.y,center.z-RADIUS,center.x+RADIUS,center.y+HEIGHT,center.z+RADIUS);
        }
        boolean active(ServerLevel level){return cast.validCaster()&&level.getGameTime()-start<DURATION;}
        boolean enemy(Mob mob){return mob.isAlive()&&!mob.isAlliedTo(owner)&&!(owner instanceof ServerPlayer p && SpellEffects.alliedSummon(p,mob)) && !(owner instanceof CorruptedMageEntity && mob instanceof CorruptedMageEntity)&&contains(center,mob.position());}
        boolean rival(ServerPlayer viewer){return viewer!=owner&&!owner.isAlliedTo(viewer)&&!viewer.isSpectator()&&cast.enemy(viewer);}
        void sync(ServerLevel level,int age){
            viewers.entrySet().removeIf(entry->{
                var p=entry.getKey();
                if(p.level()==level&&p.isAlive()&&!p.hasDisconnected()&&p.position().distanceToSqr(center)<=TRACK_DISTANCE*TRACK_DISTANCE)return false;
                if(p.level()==level&&!p.hasDisconnected())ArcaneVisuals.mist(p,new ArcaneVisuals.MistZone(id,center,-1,false,false));
                return true;
            });
            for(var p:level.players()){
                if(!p.isAlive()||p.hasDisconnected()||p.position().distanceToSqr(center)>TRACK_DISTANCE*TRACK_DISTANCE)continue;
                boolean rival=rival(p);
                Boolean previous=viewers.put(p,rival);
                // Owner status is addressed to this viewer, never inferred from team or combat permissions.
                if(previous==null||previous!=rival||age%20==0)ArcaneVisuals.mist(p,new ArcaneVisuals.MistZone(id,center,age,rival,p==owner));
            }
        }
        void close(ServerLevel level){
            for(var p:viewers.keySet())if(p.level()==level&&!p.hasDisconnected())ArcaneVisuals.mist(p,new ArcaneVisuals.MistZone(id,center,-1,false,false));
            viewers.clear();
        }
    }

    /** Used by vanilla targeting/retaliation hooks; geometric check also covers a mob entering mid-tick. */
    public static boolean disorients(Mob mob){
        if(!(mob.level() instanceof ServerLevel level))return false;
        var field=FIELDS.get(level);
        if(field==null)return false;
        for(var zone:field.zones)if(zone.active(level)&&zone.enemy(mob))return true;
        return false;
    }

    static void tick(ServerLevel level){
        var field=FIELDS.get(level);if(field==null)return;
        field.zones.removeIf(zone->{
            if(zone.active(level)){zone.sync(level,(int)(level.getGameTime()-zone.start));return false;}
            zone.close(level);return true;
        });
        if(field.zones.isEmpty()){FIELDS.remove(level);return;}
        updateMobs(level,field);
    }

    private static void updateMobs(ServerLevel level,Field field){
        Set<Mob> inside=Collections.newSetFromMap(new IdentityHashMap<>());
        for(var zone:field.zones)inside.addAll(level.getEntitiesOfClass(Mob.class,zone.bounds,zone::enemy));
        field.nextWander.keySet().removeIf(mob->!inside.contains(mob));
        long now=level.getGameTime();
        for(var mob:inside){
            boolean entering=!field.nextWander.containsKey(mob);
            if(mob.getTarget()!=null){mob.setTarget(null);mob.getNavigation().stop();}
            var brain=mob.getBrain();
            if(brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)){
                brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);mob.getNavigation().stop();
            }
            if(entering)mob.getNavigation().stop();
            if(!mob.isNoAi()&&now>=field.nextWander.getOrDefault(mob,now)){
                field.nextWander.put(mob,now+WANDER_INTERVAL);
                if(!SpellEffects.has(mob,SpellEffects.Mark.FROZEN))wander(mob);
            }else if(entering)field.nextWander.put(mob,now+WANDER_INTERVAL);
        }
    }

    private static void wander(Mob mob){
        // Navigation chooses a passable random destination; no teleporting or knockback.
        Vec3 point=mob instanceof PathfinderMob path?DefaultRandomPos.getPos(path,5,2):null;
        if(point==null){
            double a=mob.getRandom().nextDouble()*Math.PI*2;
            point=mob.position().add(Math.cos(a)*3,0,Math.sin(a)*3);
        }
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(point.x,point.y+mob.getEyeHeight(),point.z);
        mob.getNavigation().moveTo(point.x,point.y,point.z,.85);
    }

    static void clearOwner(ServerPlayer player){
        var field=FIELDS.get(player.serverLevel());if(field==null)return;
        field.zones.removeIf(zone->{if(zone.owner!=player)return false;zone.close(player.serverLevel());return true;});
        if(field.zones.isEmpty())FIELDS.remove(player.serverLevel());
    }
    static void stop(ServerLevel level){var field=FIELDS.remove(level);if(field!=null)field.zones.forEach(zone->zone.close(level));}
}

