package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.Chronostasis;
import com.arcanegrimoires.net.ArcaneVisuals.ChronoPose;
import com.arcanegrimoires.net.ArcaneVisuals.ChronoSynchrony;
import com.arcanegrimoires.net.ArcaneVisuals.ChronoZone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class ChronostasisClient {
    private static final Map<Long, ChronostasisView> ZONES = new HashMap<>();
    private static final Map<Integer, Hold> HELD = new HashMap<>();
    private record SynchronyKey(long field,int target){}
    private static final Map<SynchronyKey,TemporalSynchronyView> SYNCHRONIES = new HashMap<>();
    private static ClientLevel level;
    private static int localTick;
    private static long soundField;
    private static ClockSound clockSound;
    private static boolean gradedBeforeHand;

    private static final class ClockSound extends AbstractSoundInstance {
        ClockSound() {
            super(ArcaneGrimoires.CHRONOSTASIS_TICK, SoundSource.PLAYERS, RandomSource.create());
            attenuation = Attenuation.NONE;
            relative = true;
            looping = true;
            delay = 0;
            volume = .85F;
        }
    }

    private static final class Hold {
        final Set<Long> fields = new HashSet<>();
        final ChronoPose pose;
        Entity applied;
        int expires;

        Hold(ChronoPose pose) { this.pose = pose; }
    }

    static void register() {
        ChronostasisGrade.register();ChronostasisArchitecture.register();
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.LAST.register(context->{
            gradedBeforeHand=false;
            ChronostasisGrade.capture(context);
        });
    }

    static void zone(Minecraft client, ChronoZone packet, int tick) {
        level = client.level;
        localTick = tick;
        ZONES.put(packet.id(), new ChronostasisView(packet.id(), packet.center(), packet.facing(), packet.caster(), packet.origin(), tick - packet.age(), packet.age() >= 0));
        if(packet.age()>=Chronostasis.DURATION)SYNCHRONIES.keySet().removeIf(key->key.field()==packet.id());
        updateSound(client);
        ChronostasisCamera.update(client,cinematicZone(client));
    }

    static void synchrony(ClientLevel world,ChronoSynchrony packet,int tick){
        if(world==null)return;
        var key=new SynchronyKey(packet.field(),packet.target());
        if(packet.remaining()==0){SYNCHRONIES.remove(key);return;}
        if(packet.age()<0||packet.remaining()<0||packet.age()+packet.remaining()>Chronostasis.SYNCHRONY_TICKS)return;
        var zone=ZONES.get(packet.field());
        if(zone!=null&&zone.age(tick,0)>=Chronostasis.DURATION)return;
        level=world;
        localTick=tick;
        SYNCHRONIES.put(key,new TemporalSynchronyView(packet,tick-packet.age(),tick+packet.remaining()));
    }

    static void pose(ClientLevel world, ChronoPose packet, int tick) {
        if (world == null) { return; }
        Entity entity = world.getEntity(packet.entity());
        if (packet.frozen()) {
            Hold hold = HELD.computeIfAbsent(packet.entity(), id -> new Hold(packet));
            hold.fields.add(packet.field());
            ChronostasisView zone = ZONES.get(packet.field());
            hold.expires = Math.max(hold.expires, zone == null ? tick + Chronostasis.DURATION + 5
                    : zone.start() + Chronostasis.DURATION + 5);
            if (entity != null && hold.applied != entity) {
                apply(entity, hold.pose);
                hold.applied = entity;
            }
        } else {
            Hold hold = HELD.get(packet.entity());
            if (hold != null && hold.fields.remove(packet.field()) && hold.fields.isEmpty()) {
                HELD.remove(packet.entity());
                if (entity != null) { apply(entity, packet); }
            }
        }
    }

    private static void apply(Entity entity, ChronoPose pose) {
        Vec3 feet = pose.feet();
        entity.setPos(feet.x, feet.y, feet.z);
        entity.syncPacketPositionCodec(feet.x, feet.y, feet.z);
        if (!(entity instanceof LocalPlayer)) {
            entity.lerpTo(feet.x, feet.y, feet.z, pose.yaw(), pose.pitch(), 0);
            entity.setYRot(pose.yaw());
            entity.setXRot(pose.pitch());
            entity.lerpHeadTo(pose.head(), 0);
            entity.setYHeadRot(pose.head());
        }
        entity.setOldPosAndRot();
        entity.setDeltaMovement(pose.frozen() ? Vec3.ZERO : pose.velocity());
        if (pose.frozen() && entity instanceof LivingEntity living) {
            living.swinging = false;
            living.swingTime = 0;
            living.attackAnim = living.oAttackAnim = 0;
        }
    }

    public static boolean frozen(Entity entity) {
        return entity != null && entity.isAlive() && HELD.containsKey(entity.getId());
    }

    static void tick(Minecraft client, ClientLevel world, int tick) {
        localTick = tick;
        ZONES.values().removeIf(zone -> zone.age(tick, 0) >= Chronostasis.DURATION + Chronostasis.SHARD_TICKS);
        SYNCHRONIES.entrySet().removeIf(entry -> {
            var view=entry.getValue();
            var zone=ZONES.get(entry.getKey().field());
            var target=world.getEntity(entry.getKey().target());
            return view.finished(tick)||zone!=null&&zone.age(tick,0)>=Chronostasis.DURATION||target!=null&&!target.isAlive();
        });
        HELD.entrySet().removeIf(entry -> {
            Hold hold = entry.getValue();
            if (tick >= hold.expires) { return true; }
            var entity = world.getEntity(entry.getKey());
            if (entity != null && !entity.isAlive()) { return true; }
            if (entity != null && hold.applied != entity) {
                apply(entity, hold.pose);
                hold.applied = entity;
            }
            return false;
        });
        updateSound(client);
        ChronostasisCamera.update(client,cinematicZone(client));
    }

    static boolean hasZones() { return !ZONES.isEmpty() || !SYNCHRONIES.isEmpty(); }

    static boolean hasSynchronies(){return !SYNCHRONIES.isEmpty();}

    static void renderSynchronies(ArcaneMesh mesh,Vec3 eye,int tick,float partial){
        if(level==null)return;
        for(var view:SYNCHRONIES.values())
            view.render(mesh,level.getEntity(view.cue().target()),eye,tick,partial);
    }

    static void renderSynchronies(ArcaneMesh mesh,Vec3 eye,float partial){
        renderSynchronies(mesh,eye,localTick,partial);
    }

    static void render(com.mojang.blaze3d.vertex.PoseStack stack,net.minecraft.client.renderer.MultiBufferSource buffers,ArcaneMesh mesh,ArcaneMesh dark, Vec3 eye, int tick, float partial) {
        ZONES.values().forEach(zone -> zone.render(stack,buffers,mesh,dark,level,eye,zone.age(tick,partial),partial));
        renderSynchronies(mesh,eye,tick,partial);
    }

    private static LocalPlayer viewer(Minecraft client) {
        return client.level == level && client.player != null && client.player.isAlive()
                && !(client.screen instanceof DeathScreen) ? client.player : null;
    }

    private static boolean inside(ChronostasisView zone, Entity viewer) {
        return viewer.distanceToSqr(zone.center()) <= Chronostasis.RADIUS * Chronostasis.RADIUS;
    }

    private static ChronostasisView cinematicZone(Minecraft client){
        LocalPlayer p=viewer(client);
        if(p==null)return null;
        ChronostasisView selected=null;
        for(var z:ZONES.values()){
            float age=z.age(localTick,0);
            if(z.caster()==p.getId()&&age<0&&age>=-Chronostasis.DEPLOY_TICKS&&(selected==null||z.id()>selected.id()))selected=z;
        }
        return selected;
    }

    public static boolean cinematicActive(){return cinematicZone(Minecraft.getInstance())!=null;}

    public static ChronostasisCamera.Shot cameraShot(net.minecraft.world.level.BlockGetter world,Entity entity,float partial){
        var client=Minecraft.getInstance();
        var z=cinematicZone(client);
        if(z==null||entity!=client.player)return null;
        return ChronostasisCamera.compose(z,client.player,world,partial,z.age(localTick,partial)+Chronostasis.DEPLOY_TICKS);
    }

    /** The camera setup uses the stored vanilla type during the final blend. */
    public static net.minecraft.client.CameraType returnCameraType(float partial){
        var z=cinematicZone(Minecraft.getInstance());
        if(z==null)return null;
        float t=z.age(localTick,partial)+Chronostasis.DEPLOY_TICKS;
        return ChronostasisCamera.returning(t)?ChronostasisCamera.previousType():null;
    }

    public static float cameraReturnWeight(float partial){
        var z=cinematicZone(Minecraft.getInstance());
        return z==null?0:ChronostasisCamera.returnWeight(z.age(localTick,partial)+Chronostasis.DEPLOY_TICKS);
    }

    public static double cinematicFov(float partial){
        var client=Minecraft.getInstance();
        if(client.level==null||client.player==null)return -1;
        var shot=cameraShot(client.level,client.player,partial);
        return shot==null?-1:shot.fov();
    }

    private static long activeField(Minecraft client) {
        LocalPlayer viewer = viewer(client);
        if (viewer == null) { return 0; }
        long newest = 0;
        for (var entry : ZONES.entrySet()) {
            ChronostasisView zone = entry.getValue();
            float age = zone.age(localTick, 0);
            if (age >= 0 && age < Chronostasis.DURATION && inside(zone, viewer)) {
                newest = Math.max(newest, entry.getKey());
            }
        }
        return newest;
    }

    private static void updateSound(Minecraft client) {
        long field = activeField(client);
        if (field == soundField) { return; }
        stopSound();
        if (field != 0) {
            soundField = field;
            clockSound = new ClockSound();
            client.getSoundManager().play(clockSound);
        }
    }

    static void stopSound() {
        if (clockSound != null) { Minecraft.getInstance().getSoundManager().stop(clockSound); }
        if(cinematicZone(Minecraft.getInstance())==null)ChronostasisCamera.restore(Minecraft.getInstance());
        soundField = 0;
        clockSound = null;
    }



    static boolean gradeActive(Minecraft client){return activeField(client)!=0;}

    static boolean colorImmune(Entity entity){
        var avatar=ArcaneScene.avatar(entity);
        if(avatar!=null&&((avatar.first!=null&&avatar.first.id.equals("eternal_clock"))
                ||(avatar.second!=null&&avatar.second.id.equals("eternal_clock"))))return true;
        for(var z:ZONES.values())if(z.caster()==entity.getId()&&z.age(localTick,0)>=0&&z.age(localTick,0)<Chronostasis.DURATION)return true;
        for(var entry:SYNCHRONIES.entrySet()){
            if(entry.getKey().target()==entity.getId()&&!entry.getValue().finished(localTick)){
                var field=ZONES.get(entry.getKey().field());
                if(field!=null&&field.age(localTick,0)>=0&&field.age(localTick,0)<Chronostasis.DURATION)return true;
            }
        }
        return false;
    }

    private static float inversion(Minecraft client,float partial){
        var p=viewer(client);if(p==null)return -1;
        for(var z:ZONES.values()){
            float elapsed=z.age(localTick,partial)+Chronostasis.DEPLOY_TICKS;
            if(elapsed>=16&&elapsed<20&&(z.caster()==p.getId()||inside(z,p)))return (elapsed-16)/4;
        }
        return -1;
    }

    /** Immune local first-person hands are drawn by vanilla after the world grade, retaining their exact colors. */
    public static void gradeBeforeHand(Minecraft client,float delta){
        if(gradeActive(client)&&client.player!=null&&colorImmune(client.player)&&client.options.getCameraType().isFirstPerson()){
            ChronostasisGrade.render(client,delta,-1);
            gradedBeforeHand=true;
        }
    }

    public static void grade(Minecraft client,float delta){
        if(gradedBeforeHand){gradedBeforeHand=false;return;}
        if(gradeActive(client)){ChronostasisGrade.render(client,delta,-1);return;}
        float pulse=inversion(client,client.getTimer().getGameTimeDeltaPartialTick(true));
        if(pulse>=0)ChronostasisGrade.render(client,delta,pulse);
    }
    public static void screen(GuiGraphics graphics, float partial) {
        LocalPlayer viewer = viewer(Minecraft.getInstance());
        if (viewer == null) { return; }
        float phase = -1;
        for (var zone : ZONES.values()) {
            float age = zone.age(localTick, partial);
            if (age >= Chronostasis.CRACK_AT && age < Chronostasis.DURATION + Chronostasis.SHARD_TICKS && inside(zone, viewer)) {
                phase = Math.max(phase, age);
            }
        }
        if (phase >= 0) { ChronostasisGlass.render(graphics, phase); }
    }

    static void clear() {
        stopSound();
        ChronostasisCamera.restore(Minecraft.getInstance());
        level = null;
        localTick = 0;
        gradedBeforeHand=false;
        HELD.clear();
        ZONES.clear();
        SYNCHRONIES.clear();
    }

    private ChronostasisClient() {}
}
