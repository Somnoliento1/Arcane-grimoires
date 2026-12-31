package com.arcanegrimoires.magic;

import java.util.*;
import static com.arcanegrimoires.magic.MalakorMoves.*;
import com.arcanegrimoires.net.ChannelPacket;
import com.arcanegrimoires.net.UltimateChannel;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.core.particles.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.*;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.*;
import software.bernie.geckolib.util.GeckoLibUtil;

public final class Malakor extends PathfinderMob implements GeoEntity {
    public static final int OPEN=95, INTRO=125, PREP=24, SWEEP=116, HANDS=PREP+SWEEP, TRAVEL=16, HOLD=34, STEP=TRAVEL+HOLD, CYCLE=HANDS+3*STEP;
    private static final EntityDataAccessor<Integer> AGE=SynchedEntityData.defineId(Malakor.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> OWNER=SynchedEntityData.defineId(Malakor.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> ORIGIN=SynchedEntityData.defineId(Malakor.class,EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Float> YAW=SynchedEntityData.defineId(Malakor.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Vector3f> AIM=SynchedEntityData.defineId(Malakor.class,EntityDataSerializers.VECTOR3);
    private static final DustParticleOptions GREEN=new DustParticleOptions(new Vector3f(.15f,1,.49f),1.25f);
    private final ServerBossEvent bar=new ServerBossEvent(getDisplayName(),BossEvent.BossBarColor.GREEN,BossEvent.BossBarOverlay.NOTCHED_10);
    private final Set<UUID> struck=new HashSet<>();
    private int nextSweep;
    private MalakorDomain room;
    private static final EntityDataAccessor<Integer> MOVE=SynchedEntityData.defineId(Malakor.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> MARK=SynchedEntityData.defineId(Malakor.class,EntityDataSerializers.VECTOR3);
    public static final int SPELL=0, PUNCH=1, DROP=2;
    public static final int WARNING=12, DODGE_TICKS=28, IMPACT=WARNING+DODGE_TICKS, STAGGER=36;
    private static final EntityDataAccessor<Integer> AMBUSH=SynchedEntityData.defineId(Malakor.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> EVADED=SynchedEntityData.defineId(Malakor.class,EntityDataSerializers.BOOLEAN);
    private DodgeWindow dodge;
    private final Map<UUID,DodgeWindow> cutTrials=new HashMap<>();
    private Vec3 dashStart, dash;
    public int ambush(){ return entityData.get(AMBUSH); }
    public boolean evaded(){ return entityData.get(EVADED); }
    public int returnTick(){ return IMPACT+(evaded()?STAGGER:14); }
    private static final EntityDataAccessor<Integer> ACTION=integer(), CLOCK=integer(), SEED=integer(), BEAM=integer(), BEAM_END=integer();
    private static final EntityDataAccessor<Boolean> RAGE=SynchedEntityData.defineId(Malakor.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Vector3f> FROM=vector(), TO=vector();
    private static EntityDataAccessor<Integer> integer(){return SynchedEntityData.defineId(Malakor.class,EntityDataSerializers.INT);}
    private static EntityDataAccessor<Vector3f> vector(){return SynchedEntityData.defineId(Malakor.class,EntityDataSerializers.VECTOR3);}
    private final Malakor[] copies=new Malakor[3];
    private Malakor original;
    private int cloneIndex, previous=-1, repeats, laser=-1, nextLaser=70, cloneCast;
    private final Volley volley=new Volley();
    private boolean nextPunch;
    private Vec3 alignmentStart;
    private boolean split;
    public int action(){return entityData.get(ACTION);}
    public int clock(){return entityData.get(CLOCK);}
    public int seed(){return entityData.get(SEED);}
    public boolean cinematic(){return action()==FURY || action()==DEFEAT;}
    public int beamEnd(){return entityData.get(BEAM_END);}
    public int beam(){return entityData.get(BEAM);}
    public boolean frenzy(){return entityData.get(RAGE);}
    public boolean echo(){return action()==ECHO;}
    public Vec3 entryPoint(){return center().add(new Vec3(entityData.get(FROM)));}
    public Vec3 exitPoint(){return center().add(new Vec3(entityData.get(TO)));}
    public int travelTime(){return frenzy()?6:12;}
    public double gateTime(double frame){return Math.max(0,frame)*TRAVEL/travelTime();}
    public boolean usesRift(){return action()==COLOSSAL_X || action()>=0 && action()<=CUTS && action()!=SURPRISE;}
    public boolean phasing(){return usesRift() && clock()<travelTime();}
    public int elapsed(){return clock()-travelTime();}
    public boolean evading(){return ambush()>0 && ambush()<IMPACT || action()==COPIES && beam()>=0;}
    private float partyScale=1;
    private ServerPlayer cloneTarget;
    private float power(float base){return damage(base,frenzy())*partyScale;}

    void scaleParty(int size){
        float scale=MalakorMoves.scale(size);
        if(scale==partyScale || !isAlive()) return;
        float health=getHealth(),old=getMaxHealth();
        partyScale=scale;
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(HEALTH*scale);
        super.setHealth(MalakorMoves.rescale(health,old,getMaxHealth()));
        bar.setProgress(Mth.clamp(getHealth()/getMaxHealth(),0,1));
    }
    void watch(ServerPlayer member){
        bar.addPlayer(member);
        if(lastLine!=null && level().getGameTime()-lineTime<36) subtitle(member,lastLine);
    }
    void unwatch(ServerPlayer member){
        bar.removePlayer(member);
        closeCut(member);
        if(member!=room.player) return;
        closeNodes(member);
        if(action()==COPIES && laser>=0){
            laser=-1;
            nextLaser=clock()+24;
            entityData.set(BEAM,-1);
        }
        if(action()==SURPRISE){
            entityData.set(AMBUSH,0);
            startAction(-1);
        }
    }
    void retarget(ServerPlayer member){
        room.player=member;
        entityData.set(OWNER,member.getId());
    }
    private void clock(int tick){entityData.set(CLOCK,tick);}
    private void track(int phase){entityData.set(AGE,INTRO+phase);}
    private void target(Vec3 pos){entityData.set(MARK,pos.subtract(center()).toVector3f());}
    public int moveKind(){return entityData.get(MOVE);}
    public Vec3 mark(){return center().add(new Vec3(entityData.get(MARK)));}
    private Vec3 wall;
    private final List<Bolt> bolts=new ArrayList<>();
    private record Bolt(Vec3 from,Vec3 velocity,int ticks) {}

    public Malakor(EntityType<? extends Malakor> type, Level level) {
        super(type,level);
        setNoAi(true);
        setNoGravity(true);
        noPhysics=true;
        setPersistenceRequired();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ACTION,-1); b.define(CLOCK,-1); b.define(SEED,0); b.define(BEAM,-1); b.define(BEAM_END,0);
        b.define(RAGE,false); b.define(FROM,new Vector3f()); b.define(TO,new Vector3f());
        b.define(AMBUSH,0); b.define(EVADED,false);
        b.define(MOVE,SPELL); b.define(MARK,new Vector3f());
        b.define(AGE,0); b.define(OWNER,-1); b.define(ORIGIN,BlockPos.ZERO);
        b.define(YAW,0F); b.define(AIM,new Vector3f());
    }
    void start(MalakorDomain domain) {
        room=domain;
        entityData.set(OWNER,room.player.getId());
        entityData.set(ORIGIN,room.origin);
        var d=room.entry.subtract(center());
        float yaw=d.horizontalDistanceSqr()<1e-6 ? room.player.getYRot()+180 : (float)Math.toDegrees(Math.atan2(-d.x,d.z));
        entityData.set(YAW,yaw);
        yRotO=yBodyRotO=yHeadRotO=yBodyRot=yHeadRot=yaw;
        entityData.set(AIM,local(room.entry).toVector3f());
        var end=room.entry.add(worldOffset(new Vec3(0,0,10.15)));
        var hit=level().clip(new ClipContext(room.entry.add(0,1,0),end.add(0,1,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,room.player));
        double reach=Math.max(0,Math.min(10.15-local(room.entry).z,hit.getLocation().distanceTo(room.entry.add(0,1,0))-.33));
        wall=room.entry;
        for(double i=.2;i<=reach;i+=.2) {
            Vec3 offset=worldOffset(new Vec3(0,0,i));
            if (!level().noCollision(room.player,room.player.getBoundingBox().move(offset))) break;
            wall=room.entry.add(offset);
        }
        moveTo(center().add(0,1,0),heading(),0);
    }
    void endIntro(){
        if(wall!=null && !isRemoved())
            new com.arcanegrimoires.net.MalakorCapture(getId(),owner(),-1,room.entry,wall).send(this);
        entityData.set(OWNER,-1);
        track(CYCLE-1);
        if(room!=null && !room.player.hasDisconnected())
            room.player.connection.send(new ClientboundClearTitlesPacket(true));
    }
    void resume(MalakorDomain domain,float yaw) {
        room=domain;
        entityData.set(OWNER,room.player.getId());
        entityData.set(ORIGIN,room.cell);
        entityData.set(YAW,yaw);
        yRotO=yBodyRotO=yHeadRotO=yBodyRot=yHeadRot=yaw;
        track(CYCLE-1);
        moveTo(center().add(worldOffset(new Vec3(0,.35,-7))),yaw,0);
    }
    // Keep rendering between packet arrivals. The server still owns every swept hit.
    private double visualTick=-1, visualRate=1;
    public double renderTime(float partial) {
        if(visualTick<0 || ambush()>0 || age()<INTRO || (age()-INTRO)%CYCLE>=HANDS)
            return age()+partial;
        return visualTick+visualRate*partial;
    }
    public int age(){ return entityData.get(AGE); }
    public int owner(){ return echo()?-1:entityData.get(OWNER); }
    public Vec3 center(){ return Vec3.atBottomCenterOf(entityData.get(ORIGIN)); }
    public float heading(){ return entityData.get(YAW); }
    public Vec3 worldOffset(Vec3 v){ return v.yRot(-heading()*Mth.DEG_TO_RAD); }
    private Vec3 local(Vec3 p){ return p.subtract(center()).yRot(heading()*Mth.DEG_TO_RAD); }
    public static double ease(double t) {
        t=Mth.clamp(t,0,1);
        return t*t*(3-2*t);
    }
    public boolean performingPattern(){
        return action()==PATTERN && !phasing() && elapsed()<HANDS;
    }
    public boolean immune(){
        if(frenzy()) return false;
        if(ambush()>0) return !evaded() || ambush()<IMPACT || ambush()>=returnTick();
        return age()<INTRO || action()==DEFEAT || action()==FURY || action()==COPIES || action()==DESCENT
                || performingPattern();
    }
    // Vanilla caps the computed attribute at 1024. Keep the extra health local to this boss.
    @Override public double getAttributeValue(Holder<Attribute> key) {
        double value=super.getAttributeValue(key);
        if(key==Attributes.MAX_HEALTH && value==1024 && getAttributeBaseValue(key)>=HEALTH) return getAttributeBaseValue(key);
        return value;
    }
    @Override public void setHealth(float amount) {
        // Preserve the phase transition even on a lethal hit from above the threshold.
        if(room!=null && original==null && !split && age()>=INTRO && isAlive())
            amount=Math.max(amount,getMaxHealth()*.45f);
        super.setHealth(amount);
    }
    @Override public boolean hurt(DamageSource src,float amount) {
        if (immune()) return false;
        if(frenzy()) invulnerableTime=0;
        float before=getHealth();
        boolean hit=super.hurt(src,amount/partyScale);
        if(hit && room!=null && original==null && isAlive() && before>getHealth()
                && (split || getHealth()>getMaxHealth()*.45f)){
            long now=level().getGameTime();
            comboHits=now-lastHit<=24?comboHits+1:1;
            lastHit=now;
            if(before-getHealth()>=35 || comboHits>=3){
                react(room.player,false);
                comboHits=0;
            }
        }
        return hit;
    }
    @Override public void die(DamageSource src) {
        super.die(src);
        if (original!=null) original.lostCopy(this);
        else if (room!=null && isDeadOrDying() && action()!=DEFEAT) {
            closeCuts();
            closeNodes(room.player);
            bolts.clear();
            bar.removeAllPlayers();
            entityData.set(AMBUSH,0);
            entityData.set(BEAM,-1);
            entityData.set(RAGE,false);
            entityData.set(FROM,position().subtract(center()).toVector3f());
            startAction(DEFEAT);
            clock(0);
            speak(room.player,"defeated");
        }
    }
    @Override protected void tickDeath() {
        // The main boss is removed by the domain after its last frame, not by the vanilla death timer.
        if(echo() || owner()<0) super.tickDeath();
    }
    private void defeat(ServerLevel w) {
        int t=clock()+1;
        clock(t);
        float collapse=MalakorMotion.sample(MalakorMotion.COLLAPSE,t);
        setPos(getX(),Mth.lerp(collapse,entryPoint().y,center().y+.12),getZ());
        if(t==21 || t==25) playSound(SoundEvents.IRON_GOLEM_HURT,1,.63f);
        if(t>=26 && t<45) w.sendParticles(ParticleTypes.END_ROD,getX(),getY()+1.8,getZ(),6,.65,1.15,.65,.035);
        if(t==45) {
            burst(w,position().add(0,1.7,0));
            w.sendParticles(ParticleTypes.END_ROD,getX(),getY()+1.8,getZ(),120,.65,.96,.65,.27);
            w.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,getX(),getY()+1.6,getZ(),80,1,1,1,.28);
            playSound(SoundEvents.BEACON_DEACTIVATE,2,.62f);
        }
        if(t>=DEATH_TICKS) room.victory();
    }
    @Override public void remove(RemovalReason reason) {
        if(room!=null && !cutTrials.isEmpty()) closeCuts();
        if(copies!=null) for(var copy:copies) if(copy!=null && !copy.isRemoved()) copy.discard();
        if(room!=null && dodge!=null && !room.player.hasDisconnected()) closeNodes(room.player);
        bar.removeAllPlayers();
        super.remove(reason);
    }
    @Override public void tick() {
        setDeltaMovement(Vec3.ZERO);
        super.tick();
        if(level().isClientSide) {
            visualTick+=visualRate;
            double drift=age()-visualTick;
            if(Math.abs(drift)>3 || ambush()>0 || age()<=INTRO || (age()-INTRO)%CYCLE>=HANDS) {
                visualTick=age();
                visualRate=1;
            } else visualRate=1+Mth.clamp(drift*.12,-.18,.18);
        }
        if (level() instanceof ServerLevel w) {
            if (room==null) { discard(); return; }
            if (room.player.level()!=w || !room.player.isAlive() || room.player.isRemoved()) return;
            if(original!=null) {
                if(original.isRemoved()) discard();
                return;
            }
            if(action()==DEFEAT) { defeat(w); return; }
            if(age()<INTRO-1) {
                entityData.set(AGE,age()+1);
                intro(w,age());
            } else combat(w,room.player);
        }
        if(echo() || action()==DEFEAT) return;
        // Keep the shield pattern aligned to the room. Turn the staff to track during pursuit.
        float facing=heading();
        if (ambush()>=travelTime()/2 && ambush()<returnTick()+travelTime()/2) {
            Vec3 d=hookTarget().subtract(mark());
            facing=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
        } else if (age()>=INTRO && action()!=PATTERN && action()!=COLOSSAL_X && !echo()) {
            Entity target=level().getEntity(owner());
            if (target!=null) {
                Vec3 delta=target.position().subtract(position());
                float toward=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
                facing=Mth.approachDegrees(getYRot(),toward,22);
            }
        }
        setYRot(facing);
        yBodyRot=yHeadRot=facing;
    }

    public Vec3 hookTarget(){ return center().add(new Vec3(entityData.get(AIM))); }

    static final class DodgeWindow {
        final int session;
        private final ChannelTrial trial;
        private int correct;

        DodgeWindow(int session,int pattern) {
            this.session=session;
            trial=new ChannelTrial(pattern);
        }
        boolean accept(int tick,ChannelPacket packet) {
            if(packet.session()!=session) return false;
            if(tick>=WARNING && tick<IMPACT && trial.cursor()<2
                    && trial.press(packet.index(),packet.value())) correct++;
            return true;
        }
        boolean success(){ return correct==2; }
    }
    boolean cutting(ServerPlayer p){return cutTrials.containsKey(p.getUUID());}
    boolean answer(ServerPlayer p,ChannelPacket packet) {
        if(action()==CUTS){
            var trial=cutTrials.get(p.getUUID());
            return trial!=null && trial.accept(WARNING+elapsed(),packet);
        }
        if(room.player!=p) return false;
        return dodge!=null && dodge.accept(action()==COPIES?WARNING+(beam()-ALIGNMENT)%LASER_STEP:ambush(),packet);
    }

    // Prefer directly behind. Fan out along the wall if the player backs into a corner.
    static Vec3 rear(Vec3 at,float yaw) { return rear(at,yaw,null); }
    static Vec3 rear(Vec3 at,float yaw,Vec3 from) {
        Vec3 back=new Vec3(0,0,-1).yRot(-yaw*Mth.DEG_TO_RAD);
        for(int degrees:new int[]{0,28,-28,55,-55,78,-78,100,-100,135,-135,180})
            for(double distance:new double[]{2.65,1.85}) {
                Vec3 pos=at.add(back.yRot(degrees*Mth.DEG_TO_RAD).scale(distance));
                if(pos.horizontalDistanceSqr()<=11.85*11.85 && (from==null || distant(from,pos)))
                    return new Vec3(pos.x,Mth.clamp(pos.y+.35,.35,5),pos.z);
            }
        return null;
    }

    private boolean tickAmbush(ServerLevel w, ServerPlayer p) {
        int tick=ambush()+1;
        if(tick==1) {
            if(UltimateChannel.active(p) || !ServerPlayNetworking.canSend(p,ChannelPacket.ID)) return false;
            Vec3 at=p.position().subtract(center()), exit=rear(at,p.getYRot(),position().subtract(center()));
            if(exit==null) return false;
            entityData.set(MOVE,SPELL);
            entityData.set(MARK,exit.toVector3f());
            entityData.set(AIM,at.toVector3f());
            w.playSound(null,p.blockPosition(),SoundEvents.WARDEN_ATTACK_IMPACT,SoundSource.HOSTILE,1.4f,1.6f);
        }
        int back=returnTick();
        if(tick>=back+travelTime()+(frenzy()?0:3)) {
            entityData.set(AMBUSH,0);
            entityData.set(EVADED,false);
            return false;
        }
        entityData.set(AMBUSH,tick);
        int phase=tick>=back?tick-back:tick;
        if(phase==travelTime()/2) {
            Vec3 exit=tick>=back?entryPoint():mark();
            teleportTo(exit.x,exit.y,exit.z);
            playSound(SoundEvents.ENDERMAN_TELEPORT,1,.68f);
        }
        if(phase==travelTime()/2-3 || phase==travelTime()/2+3) {
            w.sendParticles(ParticleTypes.FLASH,getX(),getY()+2,getZ(),1,0,0,0,0);
            w.sendParticles(GREEN,getX(),getY()+2,getZ(),26,.32,1.1,.32,.045);
        }
        if(tick==WARNING) {
            int pattern=random.nextInt(16);
            dodge=new DodgeWindow(random.nextInt(),pattern);
            ServerPlayNetworking.send(p,new ChannelPacket(dodge.session,ChannelPacket.DODGE,pattern));
            playSound(SoundEvents.BEACON_POWER_SELECT,1.4f,1.55f);
        }
        if(tick>=travelTime()/2 && tick<IMPACT) entityData.set(AIM,p.position().subtract(center()).toVector3f());
        if(tick==IMPACT) {
            ServerPlayNetworking.send(p,new ChannelPacket(dodge.session,ChannelPacket.CLOSE,0));
            playSound(SoundEvents.IRON_GOLEM_ATTACK,1.8f,.57f);
            entityData.set(EVADED,dodge.success());
            if (evaded()) SpiritAffinity.dodge(p);
            dodge=null;
            if(evaded()) {
                react(p,false);
                dashStart=p.position();
                dash=sidestep(w,p);
                p.displayClientMessage(Component.translatable("malakor.arcane_grimoires.counter"),true);
                playSound(SoundEvents.GLASS_BREAK,1,.68f);
            } else {
                w.sendParticles(ParticleTypes.CRIT,p.getX(),p.getY()+1,p.getZ(),38,.42,.35,.42,.26);
                p.hurt(damageSources().mobAttack(this),power(16));
                react(p,true);
                dash=p.position().subtract(position()).normalize().scale(.45);
            }
        }
        int frame=tick-IMPACT;
        if(!evaded() && p.isAlive() && frame>=0 && frame<MalakorMotion.LAUNCH.length) {
            double speed=MalakorMotion.LAUNCH[frame];
            p.setDeltaMovement(dash.x*speed,speed,dash.z*speed);
            p.hurtMarked=true;
        }
        int dashEnd=IMPACT+MalakorMotion.SIDESTEP.length-1;
        if(evaded() && tick>=IMPACT && tick<dashEnd) {
            Vec3 to=dashStart.add(dash.scale(MalakorMotion.sample(MalakorMotion.SIDESTEP,tick-IMPACT+1)));
            w.sendParticles(GREEN,p.getX(),p.getY()+1,p.getZ(),9,.24,.38,.24,.035);
            if(w.noCollision(p,p.getBoundingBox().move(to.subtract(p.position())))) {
                // Finish looking at the exposed boss as control returns from the side camera.
                float yaw=(float)Math.toDegrees(Math.atan2(to.x-getX(),getZ()-to.z));
                p.connection.teleport(to.x,to.y,to.z,Mth.rotLerp(1f/(dashEnd-tick),p.getYRot(),yaw),p.getXRot());
                p.setDeltaMovement(Vec3.ZERO);
            }
        }
        bar.setProgress(getHealth()/getMaxHealth());
        bar.setColor(immune()?BossEvent.BossBarColor.GREEN:BossEvent.BossBarColor.PURPLE);
        return true;
    }

    private Vec3 sidestep(ServerLevel w,ServerPlayer p) {
        Vec3 side=p.position().subtract(position()).cross(new Vec3(0,1,0)).normalize();
        if(side.lengthSqr()<.01) side=worldOffset(new Vec3(1,0,0));
        for(double distance:new double[]{2.65,1.6,.8}) for(int degrees:new int[]{0,30,-30,56,-56}) for(int sign:new int[]{1,-1}) {
            Vec3 offset=side.yRot(degrees*Mth.DEG_TO_RAD).scale(sign*distance);
            if(w.noCollision(p,p.getBoundingBox().expandTowards(offset))) return offset;
        }
        return Vec3.ZERO;
    }

    private long nextReaction,lastHit;
    private int comboHits,lastTaunt=-1,lastComplaint=-1;
    private static final String[] TAUNTS={"slow","weak","footnote","dust","ink","borrowed"};
    private static final String[] COMPLAINTS={"insect","seals","silence","page","trick","patience"};

    private void react(ServerPlayer p,boolean laugh){
        if(level().getGameTime()<nextReaction || cinematic() || !p.isAlive()) return;
        String[] lines=laugh?TAUNTS:COMPLAINTS;
        int previous=laugh?lastTaunt:lastComplaint;
        int index=level().random.nextInt(lines.length-(previous<0?0:1));
        if(previous>=0 && index>=previous) index++;
        if(laugh) lastTaunt=index; else lastComplaint=index;
        speak(p,lines[index]);
    }
    void playerFell(ServerPlayer p){
        var message=Component.translatable("malakor.arcane_grimoires.triumph");
        p.sendSystemMessage(message);
        for(var member:room.fighters()) if(member!=p && member.isAlive() && !member.hasDisconnected())
            member.sendSystemMessage(message);
    }
    private String lastLine;
    private long lineTime;
    private void speak(ServerPlayer p,String line) {
        if(age()<INTRO) subtitle(p,line);
        else {
            lastLine=line;
            lineTime=level().getGameTime();
            for(var member:room.fighters()) subtitle(member,line);
        }
        nextReaction=level().getGameTime()+100;
    }
    private static void subtitle(ServerPlayer p,String line) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(3,33,6));
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("malakor.arcane_grimoires."+line)));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.empty()));
    }
    private void intro(ServerLevel w,int t) {
        ServerPlayer p=room.player;
        if(t==1 || t%8==0)
            new com.arcanegrimoires.net.MalakorCapture(getId(),owner(),t,room.entry,wall).send(this);
        if (t==1) { speak(p,"warning"); playSound(SoundEvents.PORTAL_TRAVEL,.45f,.7f); }
        if (t==30) {
            Vec3 burst=p.getEyePosition();
            w.sendParticles(GREEN,burst.x,burst.y,burst.z,35,.48,.6,.45,.1);
        }
        if (t==30) playSound(SoundEvents.IRON_GOLEM_ATTACK,2,.6f);
        if (t==34) {
            Vec3 impact=wall.add(0,1,0);
            w.playSound(null,wall.x,wall.y,wall.z,SoundEvents.GENERIC_EXPLODE.value(),SoundSource.HOSTILE,1.1f,.58f);
            w.sendParticles(ParticleTypes.POOF,impact.x,impact.y,impact.z,26,.48,.68,.48,.09);
            w.sendParticles(ParticleTypes.CRIT,impact.x,impact.y,impact.z,38,.4,.5,.4,.32);
        }
        if (t==45) speak(p,"return");
        if (t==86) speak(p,"void");
        if (t==OPEN) {
            playSound(SoundEvents.WARDEN_SONIC_BOOM,1,.65f);
        }
        if(t<INTRO){
            var dest=room.entry.lerp(wall,1-Math.pow(1-Mth.clamp((t-30)/4.,0,1),2));
            p.setNoGravity(true);
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance=0;
            if (p.distanceToSqr(dest)>.0001) p.teleportTo(dest.x,dest.y,dest.z);
            p.setSprinting(false);
        }

    }

    // Both the renderer and swept hit tests sample this same arena-local trajectory.
    public Vec3 hand(int side,double time,Vec3 boss) {
        Vec3 rest=local(boss).add(side*1.68,3.78,.26);
        return center().add(worldOffset(path(side,time,rest,new Vec3(entityData.get(AIM)))));
    }

    static Vec3 path(int side,double time,Vec3 rest,Vec3 aim) {
        if(time<INTRO) {
            Vec3 hit=aim.add(side*.55,1,0);
            return rest.lerp(hit,ease((time-17)/13)* (1-ease((time-30)/15)));
        }
        double u=(time-INTRO)%CYCLE-PREP;
        if(u>=HANDS-PREP || u<0) return rest;
        Vec3 front=new Vec3(aim.x+side*.92,1,9),edge=new Vec3(side*9,1,9),rear=new Vec3(-side*9,1,-9);
        Vec3 start=new Vec3(aim.x+side*.92,1,-8);
        Vec3 p;
        if(u<11) return rest.lerp(start,ease(u/11));
        if(u<31) p=start.lerp(front,ease((u-11)/20));
        else if(u<45) p=front.lerp(edge,ease((u-31)/14));
        else if(u<66) p=edge.lerp(rear,ease((u-45)/21));
        else if(u<101) {
            double f=ease((u-66)/35);
            p=new Vec3(-side*(9-3*f)*Math.cos(3*Math.PI*f),1+.38*Math.sin(4*Math.PI*f),-9+18*f);
        } else return new Vec3(side*6,1,9).lerp(rest,ease((u-101)/15));
        return p;
    }

    // Use the same vertical Bézier samples for hitboxes and the animated rig.
    public static float altitude(int cycleTick,double partial) {
        if(cycleTick<HANDS) return MalakorMotion.sample(MalakorMotion.ASCEND,cycleTick+partial);
        if(cycleTick>=HANDS+2*STEP) return MalakorMotion.sample(MalakorMotion.DIVE,cycleTick-HANDS-2*STEP-TRAVEL+partial);
        return 0;
    }
    private void combat(ServerLevel w,ServerPlayer p) {
        bar.addPlayer(p);
        bar.setProgress(getHealth()/getMaxHealth());
        if(!split && getHealth()<=getMaxHealth()*.45f) {
            split=true;
            bolts.clear();
            entityData.set(AMBUSH,0);
            entityData.set(EVADED,false);
            startAction(FURY);
            entityData.set(FROM,position().subtract(center()).toVector3f());
            playSound(SoundEvents.EVOKER_PREPARE_SUMMON,1.3f,.62f);
        }
        if(action()<0){
            chooseAttack(p);
            p=room.player;
        }
        int tick=clock()+1;
        clock(tick);
        if(action()==FURY || action()==COPIES || action()==DESCENT) {
            finalPhase(w,p,tick);
        } else if(action()==SURPRISE) {
            if(!tickAmbush(w,p)) chooseAttack(p);
        } else if(phasing()) {
            int half=travelTime()/2;
            track(HANDS+tick*TRAVEL/travelTime());
            if(tick==half) {
                Vec3 exit=exitPoint();
                teleportTo(exit.x,exit.y,exit.z);
            }
            if(tick==0 || tick==half+1) {
                playSound(SoundEvents.ENDERMAN_TELEPORT,1,.66f);
                w.sendParticles(ParticleTypes.REVERSE_PORTAL,getX(),getY()+2,getZ(),38,.55,1.3,.55,.02);
            }
            if(tick==half-2 || tick==half+2) burst(w,position().add(0,2,0));
        } else {
            int t=elapsed();
            if(t==0) {
                target(new Vec3(p.getX(),center().y+.055,p.getZ()));
                entityData.set(MOVE,action());
                struck.clear();
                playSound(SoundEvents.BEACON_ACTIVATE,1.3f,action()==DROP?1.7f:.72f);
            }
            track(action()==PATTERN && t<HANDS?t:HANDS+2*STEP+TRAVEL+Math.min(t,HOLD-1));
            float rise=action()==PATTERN && t<HANDS?altitude(t,0):
                    action()==DROP?MalakorMotion.sample(MalakorMotion.DIVE,t):0;
            setPos(getX(),center().y+.35+3.45*rise,getZ());
            switch(action()) {
                case COLOSSAL_X -> colossalSweep(w,t);
                case PATTERN -> { if(t<HANDS) pattern(p,t); }
                case PUNCH -> {
                    if(t==10) {
                        playSound(SoundEvents.IRON_GOLEM_ATTACK,1,.72f);
                        if(contact(p,position().add(0,1.4,0),mark().add(0,1,0),.87)) {
                            if(p.hurt(damageSources().mobAttack(this),power(8))) react(p,true);
                            p.knockback(.52,getX()-p.getX(),getZ()-p.getZ());
                            p.hurtMarked=true;
                        }
                    }
                }
                case SPELL -> { if(t==17) castBolt(p); }
                case DROP -> { if(t==24) smash(w,p,mark(),14,2.2); }
                case RAIN -> {
                    if(frenzy()){
                        for(int wave=0;wave<3;wave++){
                            int first=wave*8;
                            if(t==rainImpact(true,first)-GIANT_WARNING)
                                playSound(SoundEvents.BEACON_POWER_SELECT,1,.85f+wave*.15f);
                            if(t!=rainImpact(true,first)) continue;
                            playSound(SoundEvents.WARDEN_SONIC_BOOM,1.8f,.62f);
                            var victims=new HashSet<ServerPlayer>();
                            for(int i=first;i<first+8;i++){
                                Vec3 at=rainTarget(this,i);
                                w.sendParticles(GREEN,at.x,at.y+.2,at.z,18,.88,.32,.88,.16);
                                w.sendParticles(ParticleTypes.EXPLOSION,at.x,at.y+.35,at.z,1,.2,.1,.2,0);
                                for(var member:room.fighters())
                                    if(member.position().subtract(at).horizontalDistanceSqr()<=GIANT_RADIUS*GIANT_RADIUS
                                            && member.getY()<at.y+3) victims.add(member);
                            }
                            for(var victim:victims)
                                if(victim.hurt(damageSources().mobAttack(this),power(9))) react(victim,true);
                        }
                    } else for(int i=0;i<FISTS;i++) if(t==impact(i))
                        smash(w,p,landing(center(),mark(),seed(),i),9,2.45);
                }
                case CUTS -> {
                    if(t==0) beginCuts();
                    if(t==GUIDE) {
                        playSound(SoundEvents.WARDEN_SONIC_BOOM,1,.96f);
                        for(var victim:room.fighters()){
                            var trial=closeCut(victim);
                            if(trial==null || !trial.success()) continue;
                            // Even against a wall the whole sweep misses a successful dodge.
                            SpiritAffinity.dodge(victim);
                            struck.add(victim.getUUID());
                            Vec3 step=sidestep(w,victim).scale(.39);
                            victim.push(step.x,.12,step.z);
                            victim.hurtMarked=true;
                            w.sendParticles(GREEN,victim.getX(),victim.getY()+1,victim.getZ(),16,.3,.5,.3,.04);
                        }
                    }
                    if(t>=GUIDE && t<=GUIDE+SLASH) for(var victim:List.copyOf(room.fighters())){
                        if(struck.contains(victim.getUUID())) continue;
                        for(int i=0;i<3;i++) {
                            Vec3 delta=victim.position().subtract(cutCenter(center(),seed(),i,t));
                            if(delta.y<2.6 && crosses(delta,direction(seed(),i))){
                                struck.add(victim.getUUID());
                                if(victim.hurt(damageSources().indirectMagic(this,this),power(12))) react(victim,true);
                                break;
                            }
                        }
                    }
                }
            }
            int length=switch(action()){
                case COLOSSAL_X -> MalakorSweep.END;
                case RAIN -> rainImpact(frenzy(),rainCount(frenzy())-1)+11;
                case PATTERN -> HANDS;
                case DROP -> HOLD;
                case CUTS -> GUIDE+SLASH+4;
                default -> 26;
            };
            if(t>=length+(frenzy()?0:5)) chooseAttack(p);
        }
        tickBolts(w,p);
        bar.setColor(immune()?BossEvent.BossBarColor.GREEN:frenzy()?BossEvent.BossBarColor.RED:BossEvent.BossBarColor.PURPLE);
    }

    private void startAction(int next) {
        entityData.set(ACTION,next);
        entityData.set(EVADED,false);
        entityData.set(MOVE,-1);
        entityData.set(SEED,random.nextInt(6283));
        clock(-1);
        track(CYCLE-1);
    }
    static boolean distant(Vec3 from,Vec3 to){
        return from.subtract(to).horizontalDistanceSqr()>=64;
    }
    static Vec3 riftExit(Vec3 from,Vec3 preferred,int start){
        if(distant(from,preferred)) return preferred;
        for(int i=0;i<8;i++){
            double angle=(start+i)*Math.PI/4;
            Vec3 candidate=new Vec3(10*Math.cos(angle),.35,10*Math.sin(angle));
            if(distant(from,candidate)) return candidate;
        }
        throw new IllegalStateException("No distant arena exit");
    }
    private void chooseAttack(ServerPlayer p) {
        if(action()>=0 && room.fighters().size()>1){
            p=room.rotate(p,1);
            retarget(p);
        }
        boolean nodes=!UltimateChannel.active(p) && ServerPlayNetworking.canSend(p,ChannelPacket.ID);
        int next=choose(random,frenzy(),nodes,previous,repeats);
        if(frenzy() && MalakorSweep.eligible(frenzy(),tickCount,nextSweep,random.nextInt(100))){
            next=COLOSSAL_X;
            nextSweep=tickCount+MalakorSweep.COOLDOWN;
        } else if(frenzy() && random.nextInt(4)!=0){
            int[] pool={RAIN,CUTS,DROP,SURPRISE};
            do next=pool[random.nextInt(nodes?4:3)]; while(next==previous);
        }
        Vec3 from=position().subtract(center());
        if(next==SURPRISE && rear(p.position().subtract(center()),p.getYRot(),from)==null)
            next=frenzy()?CUTS:RAIN;
        repeats=next==previous?repeats+1:1;
        previous=next;
        startAction(next);
        entityData.set(FROM,position().subtract(center()).toVector3f());
        Vec3 exit=worldOffset(route(random.nextInt(3)));
        if(next==PATTERN || next==RAIN || next==CUTS || next==COLOSSAL_X) {
            // Rotate the entire attack basis so the parallel sweep still starts behind the boss.
            for(int i=0;i<4 && !distant(from,worldOffset(route(0)));i++)
                entityData.set(YAW,(heading()+90)%360);
            exit=worldOffset(route(0));
        }
        else if(next==PUNCH) {
            Vec3 near=rear(p.position().subtract(center()),p.getYRot()+180,from);
            if(near!=null) exit=new Vec3(near.x,.35,near.z);
        }
        exit=riftExit(from,exit,random.nextInt(8));
        entityData.set(TO,exit.toVector3f());
    }
    private void burst(ServerLevel w,Vec3 at) {
        w.sendParticles(ParticleTypes.FLASH,at.x,at.y,at.z,1,0,0,0,0);
        w.sendParticles(GREEN,at.x,at.y,at.z,24,.22,1.24,.22,.025);
    }
    private void smash(ServerLevel w,ServerPlayer p,Vec3 at,float damage,double radius) {
        w.playSound(null,at.x,at.y,at.z,SoundEvents.WARDEN_SONIC_BOOM,SoundSource.HOSTILE,1,.62f);
        w.sendParticles(GREEN,at.x,at.y+.2,at.z,48,1,.28,1,.25);
        w.sendParticles(ParticleTypes.EXPLOSION,at.x,at.y+.4,at.z,2,.6,.2,.6,0);
        for(var victim:room.fighters()) if(victim.position().subtract(at).horizontalDistance()<=radius && victim.getY()<at.y+3)
            if(victim.hurt(damageSources().mobAttack(this),power(damage))) react(victim,true);
    }
    private void colossalSweep(ServerLevel w,int t) {
        if(t==MalakorSweep.CHARGE || t==MalakorSweep.BACK) {
            struck.clear();
            playSound(SoundEvents.TRIDENT_THROW.value(),1.6f,.52f);
        }
        if(t==MalakorSweep.CHARGE+9 || t==MalakorSweep.BACK+9)
            burst(w,center().add(0,2.05,0));
        if(t<MalakorSweep.CHARGE || t>MalakorSweep.RETURN) return;
        for(int side:new int[]{-1,1}){
            Vec3 rest=local(position()).add(side*1.68,3.78,.26);
            Vec3 b=center().add(worldOffset(MalakorSweep.path(side,t,rest)));
            if(t==MalakorSweep.CHARGE || t==MalakorSweep.BACK) {
                burst(w,b);
                continue;
            }
            if(t>MalakorSweep.EDGE && t<MalakorSweep.BACK) continue;
            Vec3 a=center().add(worldOffset(MalakorSweep.path(side,t-1,rest)));
            // A double contact at the crossing counts only once per player per pass.
            for(var victim:room.fighters()){
                if(!contact(victim,a,b,1.95) || !struck.add(victim.getUUID())) continue;
                if(victim.hurt(damageSources().mobAttack(this),power(14))){
                    react(victim,true);
                    Vec3 push=b.subtract(a).normalize().scale(.72);
                    victim.push(push.x,.31,push.z);
                    victim.hurtMarked=true;
                }
            }
        }
    }

    private void pattern(ServerPlayer p,int u) {
        if(u==PREP) entityData.set(AIM,new Vector3f((float)Mth.clamp(local(p.position()).x,-8,8),0,9));
        u-=PREP;
        if(u==11 || u==31 || u==45 || u==66) {
            struck.clear();
            playSound(SoundEvents.TRIDENT_THROW.value(),1,.6f);
        }
        if(u>=11 && u<=101) for(var victim:room.fighters()) for(int s=-1;s<=1;s+=2) {
            Vec3 a=hand(s,age()-1,position()), b=hand(s,age(),position());
            if(!struck.contains(victim.getUUID()) && contact(victim,a,b,1.05)){
                struck.add(victim.getUUID());
                if(victim.hurt(damageSources().mobAttack(this),power(9))) react(victim,true);
                var impulse=b.subtract(a).normalize().scale(.5);
                victim.push(impulse.x,.22,impulse.z);
                victim.hurtMarked=true;
                break;
            }
        }
    }
    private void castBolt(ServerPlayer p) {
        Vec3 tip=position().add(new Vec3(1.75,2.9,1).yRot(-getYRot()*Mth.DEG_TO_RAD));
        bolts.add(new Bolt(tip,p.getEyePosition().subtract(tip).normalize().scale(.85),32));
        playSound(SoundEvents.EVOKER_CAST_SPELL,1,.8f);
    }
    private void tickBolts(ServerLevel w,ServerPlayer p) {
        for(int i=bolts.size()-1;i>=0;i--){
            Bolt bolt=bolts.get(i);
            Vec3 a=bolt.from,b=a.add(bolt.velocity);
            w.sendParticles(GREEN,b.x,b.y,b.z,10,.14,.14,.14,0);
            w.sendParticles(ParticleTypes.END_ROD,b.x,b.y,b.z,2,.08,.08,.08,0);
            boolean expired=bolt.ticks<=1 || b.subtract(center()).horizontalDistanceSqr()>MalakorArena.RADIUS*MalakorArena.RADIUS;
            for(var victim:room.fighters()) if(contact(victim,a,b,.35)){
                victim.hurt(damageSources().indirectMagic(this,this),power(echo()?4:7));
                expired=true;
                break;
            }
            if(expired) bolts.remove(i);
            else bolts.set(i,new Bolt(b,bolt.velocity,bolt.ticks-1));
        }
    }
    private void finalPhase(ServerLevel w, ServerPlayer p, int t) {
        if(action()==FURY) {
            Vec3 goal=center().add(worldOffset(new Vec3(0,7.6,-2)));
            Vec3 point=entryPoint().lerp(goal,MalakorMotion.sample(MalakorMotion.FURY,t));
            setPos(point.x,point.y,point.z);
            if(t==17) {
                playSound(SoundEvents.RAVAGER_ROAR,1.9f,.68f);
                burst(w,position().add(0,2.5,0));
            }
            if(t==48) {
                speak(p,"fury");
                startAction(COPIES);
                for(int i=0;i<3;i++) {
                    Malakor copy=new Malakor(SealedReliquary.BOSS,w);
                    copy.original=this;
                    copy.cloneIndex=i;
                    copy.resume(room,heading());
                    copy.startAction(ECHO);
                    copy.setCustomName(Component.translatable("malakor.arcane_grimoires.echo"));
                    copy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(38);
                    copy.setHealth(38);
                    copy.nextPunch=i!=1;
                    copy.cloneCast=32+random.nextInt(9);
                    copy.moveTo(station(center(),i),heading(),0);
                    if(w.addFreshEntity(copy)) {
                        copies[i]=copy;
                        burst(w,copy.position().add(0,2,0));
                    }
                }
            }
            return;
        }
        if(action()==DESCENT) {
            double k=MalakorMotion.sample(MalakorMotion.DESCEND,t);
            setPos(getX(),center().y+.35+7.25*k,getZ());
            if(t>=21) chooseAttack(p);
            return;
        }
        for(Malakor copy:copies) if(copy!=null && !copy.isAlive()) lostCopy(copy);
        if(Arrays.stream(copies).allMatch(Objects::isNull)) {
            closeNodes(p);
            entityData.set(BEAM,-1);
            entityData.set(RAGE,true);
            startAction(DESCENT);
            speak(p,"frenzy");
            burst(w,position().add(0,2,0));
            return;
        }
        int living=0;
        for(int i=0;i<copies.length;i++) if(copies[i]!=null) living|=1<<i;
        if(laser<0 && t>=nextLaser && room.fighters().size()>1){
            for(int n=1;n<=room.fighters().size();n++){
                var candidate=room.rotate(p,n);
                if(!UltimateChannel.active(candidate) && ServerPlayNetworking.canSend(candidate,ChannelPacket.ID)){
                    p=candidate;
                    retarget(p);
                    break;
                }
            }
        }
        if(laser<0 && t>=nextLaser && !UltimateChannel.active(p) && ServerPlayNetworking.canSend(p,ChannelPacket.ID)) {
            laser=0;
            volley.begin(living);
            for(var c:copies) if(c!=null) {
                c.alignmentStart=c.position();
                c.bolts.clear();
                c.cloneCast=24+random.nextInt(32);
                c.entityData.set(MOVE,-1);
            }
        }
        volley.prune(living);
        if(laser>=ALIGNMENT && (laser-ALIGNMENT)%LASER_STEP!=0 && dodge!=null && copies[volley.shooter]==null) {
            // A defeated caster cannot finish its charge. Close only its own prompt.
            closeNodes(p);
            laser+=LASER_STEP-(laser-ALIGNMENT)%LASER_STEP;
        }
        if(laser>=0) {
            int started=Math.max(0,(laser-ALIGNMENT+LASER_STEP-1)/LASER_STEP);
            int end=seriesTicks(started+volley.left());
            entityData.set(BEAM_END,end);
            if(laser>=end) {
                laser=-1;
                nextLaser=t+95;
            }
        }
        entityData.set(BEAM,laser);
        for(var c:copies) if(c!=null) c.tickCopy(w,p,t,laser);
        if(laser<0) return;
        if(laser>=ALIGNMENT) {
            int step=(laser-ALIGNMENT)%LASER_STEP;
            if(step==0) {
                int index=volley.launch();
                entityData.set(TO,station(center(),index).subtract(center()).toVector3f());
                entityData.set(EVADED,false);
                int pattern=random.nextInt(16);
                dodge=new DodgeWindow(random.nextInt(),pattern);
                ServerPlayNetworking.send(p,new ChannelPacket(dodge.session,ChannelPacket.LASER,pattern));
                copies[index].playSound(SoundEvents.BEACON_POWER_SELECT,1.4f,1.6f);
            }
            if(step<=DODGE_TICKS) target(p.position().add(0,1,0));
            if(step==DODGE_TICKS) {
                entityData.set(EVADED,dodge.success());
                if (evaded()) SpiritAffinity.dodge(p);
                closeNodes(p);
                playSound(SoundEvents.WARDEN_SONIC_BOOM,1,1.5f);
                if(evaded()) {
                    dashStart=p.position();
                    dash=sidestep(w,p);
                } else {
                    p.hurt(damageSources().indirectMagic(this,this),power(10));
                    react(p,true);
                    burst(w,mark());
                }
            }
            if(step>=DODGE_TICKS && evaded()) {
                Vec3 pos=dashStart.add(dash.scale(MalakorMotion.SIDESTEP[step-DODGE_TICKS+1]));
                if(w.noCollision(p,p.getBoundingBox().move(pos.subtract(p.position()))))
                    p.teleportTo(pos.x,pos.y,pos.z);
            }
        }
        laser++;
    }

    private void tickCopy(ServerLevel w, ServerPlayer p,int t,int sequence) {
        int i=cloneIndex;
        if(cloneTarget==null || !room.fighters().contains(cloneTarget)) cloneTarget=room.rotate(p,i);
        else if(sequence<0 && cloneCast<=1) cloneTarget=room.rotate(cloneTarget,1);
        p=cloneTarget;
        Vec3 spot=station(center(),i);
        if(sequence>=0) {
            spot=alignmentStart.lerp(spot,MalakorMotion.sample(MalakorMotion.ALIGN,sequence));
            clock(sequence);
            track(CYCLE-1);
        } else {
            double a=i*Math.TAU/3+.44*Math.sin(t*.03+i);
            double r=7.5+1.35*Math.sin(t*.047+i);
            Vec3 patrol=center().add(r*Math.cos(a),.35+.21*Math.sin(t*.096+i),r*Math.sin(a));
            spot=position().lerp(patrol,.09);
            if(--cloneCast<=0) {
                cloneCast=47+random.nextInt(25);
                clock(0);
                entityData.set(MOVE,nextPunch?PUNCH:SPELL);
                nextPunch=!nextPunch;
                struck.clear();
                target(p.position());
            } else clock(clock()+1);
            track(HANDS+TRAVEL+Math.min(clock(),HOLD-1));
            if(moveKind()==SPELL && clock()==17) castBolt(p);
            if(moveKind()==PUNCH) {
                for(int side:new int[]{1,-1}){
                    int frame=clock()-(side<0?12:0);
                    if(frame==0) struck.clear();
                    if(frame==6) playSound(SoundEvents.TRIDENT_THROW.value(),.8f,1.43f);
                    if(frame<6 || frame>14 || !struck.isEmpty()) continue;
                    Vec3 previous=echoHand(spot,side,frame-1),b=echoHand(spot,side,frame);
                    if(contact(p,previous,b,.66)){
                        struck.add(p.getUUID());
                        p.hurt(damageSources().mobAttack(this),power(4));
                        w.sendParticles(GREEN,b.x,b.y,b.z,12,.2,.28,.2,.025);
                    }
                }
            }
            tickBolts(w,p);
        }
        setPos(spot.x,spot.y,spot.z);
        Vec3 d=p.position().subtract(spot);
        float facing=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
        setYRot(facing);
        yBodyRot=yHeadRot=facing;
    }
    private Vec3 echoHand(Vec3 pos,int side,int frame) {
        float yaw=getYRot()*Mth.DEG_TO_RAD;
        Vec3 goal=mark().subtract(pos).yRot(yaw);
        Vec3 fist=echoOffset(goal,side,frame).add(side*1.68,3.78,.26);
        return pos.add(fist.yRot(-yaw));
    }
    private void beginCuts(){
        playSound(SoundEvents.BEACON_POWER_SELECT,1.4f,1.6f);
        for(var member:room.fighters()){
            if(UltimateChannel.active(member) || !ServerPlayNetworking.canSend(member,ChannelPacket.ID)) continue;
            int pattern=random.nextInt(16);
            var trial=new DodgeWindow(random.nextInt(),pattern);
            cutTrials.put(member.getUUID(),trial);
            ServerPlayNetworking.send(member,new ChannelPacket(trial.session,ChannelPacket.LASER,pattern));
        }
    }
    private DodgeWindow closeCut(ServerPlayer p){
        var trial=cutTrials.remove(p.getUUID());
        if(trial!=null && !p.hasDisconnected())
            ServerPlayNetworking.send(p,new ChannelPacket(trial.session,ChannelPacket.CLOSE,0));
        return trial;
    }
    private void closeCuts(){
        for(var member:room.fighters()) closeCut(member);
        cutTrials.clear();
    }
    private void closeNodes(ServerPlayer p) {
        if(dodge!=null && !p.hasDisconnected()) ServerPlayNetworking.send(p,new ChannelPacket(dodge.session,ChannelPacket.CLOSE,0));
        dodge=null;
    }
    private void lostCopy(Malakor c) {
        if(copies[c.cloneIndex]!=c) return;
        copies[c.cloneIndex]=null;
        setHealth(getHealth()-getMaxHealth()*.035f);
        if(level() instanceof ServerLevel w) burst(w,c.position().add(0,2,0));
    }
    public static Vec3 route(int n) {
        return switch(n) {
            case 1 -> new Vec3(-7,.35,2);
            case 2 -> new Vec3(6,.35,6);
            default -> new Vec3(0,.35,-7);
        };
    }
    public static double visibility(double phase) {
        return MalakorMotion.sample(MalakorMotion.FOLD,phase);
    }
    private static boolean contact(Entity p,Vec3 a,Vec3 b,double radius) {
        var box=p.getBoundingBox().inflate(radius);
        return box.contains(a)||box.contains(b)||box.clip(a,b).isPresent();
    }
    private final AnimatableInstanceCache cache=GeckoLibUtil.createInstanceCache(this);
    private static final RawAnimation IDLE=RawAnimation.begin().thenLoop("animation.malakor.idle"),
            GLIDE=RawAnimation.begin().thenLoop("animation.malakor.glide"),
            CAST=RawAnimation.begin().thenPlay("animation.malakor.cast");
    @Override public AnimatableInstanceCache getAnimatableInstanceCache(){ return cache; }
    @Override public void registerControllers(AnimatableManager.ControllerRegistrar c) {
        c.add(new AnimationController<>(this,"flight",7,state ->
                state.setAndContinue(age()>=45 && age()<OPEN ? CAST : IDLE)));
    }
}
