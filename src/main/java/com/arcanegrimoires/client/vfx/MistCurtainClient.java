package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.MistCurtain;
import com.arcanegrimoires.net.ArcaneVisuals.MistZone;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** One lightweight translucent batch per frame, and a capped client-side particle budget. */
public final class MistCurtainClient {
    public static final float FOG_START=2.35F,FOG_END=4.5F;
    public static final float OWNER_FOG_START=6.5F,OWNER_FOG_END=32F;
    static final int NEAR_PUFFS=32,FAR_PUFFS=16,MAX_VISIBLE_ZONES=6,MAX_PARTICLES_PER_PULSE=12;
    private static final double GOLDEN_ANGLE=2.399963229728653;
    private static final Vec3 UP=new Vec3(0,1,0);
    // Same program/vertex format/blending as entityTranslucent, but COLOR_WRITE only.
    // The fog must not erase translucent water or write a depth wall around the viewer.
    private static final RenderType MATERIAL=RenderType.create("arcane_marine_mist",DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS,16384,false,true,RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(ArcaneGrimoires.id("textures/effect/marine_mist.png"),true,false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL).setLightmapState(RenderStateShard.LIGHTMAP)
                    .setOverlayState(RenderStateShard.OVERLAY).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    private static final Map<Long,Zone> ZONES=new LinkedHashMap<>();
    private static ClientLevel world;
    private static int tick;
    private static MultiBufferSource.BufferSource buffer;
    private MistCurtainClient(){}

    static void register(){
        ClientPlayNetworking.registerGlobalReceiver(MistZone.ID,(packet,context)->{
            selectWorld(context.client().level);
            if(world==null)return;
            if(packet.age()<0||packet.age()>=MistCurtain.DURATION){remove(packet.id());return;}
            Zone zone=ZONES.get(packet.id());
            if(zone==null)ZONES.put(packet.id(),new Zone(packet,tick));
            else zone.sync(packet,tick);
        });
        ClientTickEvents.END_CLIENT_TICK.register(MistCurtainClient::update);
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->clear());
        // Draw after vanilla's water/translucent terrain, retaining solid depth testing.
        WorldRenderEvents.AFTER_TRANSLUCENT.register(MistCurtainClient::renderWorld);
    }

    private static final class SurfHush extends AbstractSoundInstance{
        SurfHush(Vec3 center){
            super(SoundEvents.AMBIENT_UNDERWATER_LOOP,SoundSource.PLAYERS,RandomSource.create());
            x=center.x;y=center.y+1.5;z=center.z;attenuation=Attenuation.LINEAR;
            looping=true;volume=.44F;pitch=.86F;
        }
    }

    private static final class Zone{
        final long id;
        final Vec3 center;
        final SurfHush sound;
        boolean rival,owner;
        int baseAge,received;
        Zone(MistZone cue,int now){
            id=cue.id();center=cue.center();sync(cue,now);
            sound=new SurfHush(center);Minecraft.getInstance().getSoundManager().play(sound);
        }
        void sync(MistZone cue,int now){baseAge=cue.age();received=now;rival=cue.rival();owner=cue.owner();}
        float age(float partial){return baseAge+tick-received+partial;}
        boolean live(){return age(0)<MistCurtain.DURATION&&tick-received<=45;}
        void stop(){Minecraft.getInstance().getSoundManager().stop(sound);}
    }

    private static void selectWorld(ClientLevel level){if(world!=level){clear();world=level;}}
    private static void clear(){ZONES.values().forEach(Zone::stop);ZONES.clear();world=null;tick=0;}
    private static void remove(long id){var zone=ZONES.remove(id);if(zone!=null)zone.stop();}
    static boolean fogApplies(boolean rival,Vec3 center,Vec3 point){return rival&&MistCurtain.contains(center,point);}
    static boolean outlineApplies(boolean owner,Vec3 center,Vec3 point){return owner&&MistCurtain.contains(center,point);}
    public static boolean fogActive(Entity viewer,float partial){
        var mc=Minecraft.getInstance();
        if(world==null||mc.level!=world||viewer==null||viewer!=mc.player||!viewer.isAlive()||viewer.isSpectator())return false;
        Vec3 point=viewer.getPosition(partial);
        for(var zone:ZONES.values())if(zone.live()&&fogApplies(zone.rival,zone.center,point))return true;
        return false;
    }

    /** Mild atmospheric haze applies only while the actual caster stands in their mist. */
    public static boolean ownerFogActive(Entity viewer,float partial){
        var mc=Minecraft.getInstance();
        if(world==null||mc.level!=world||viewer==null||viewer!=mc.player||!viewer.isAlive()||viewer.isSpectator())return false;
        Vec3 point=viewer.getPosition(partial);
        for(var zone:ZONES.values())if(zone.live()&&outlineApplies(zone.owner,zone.center,point))return true;
        return false;
    }

    /** Feed the vanilla spectral-arrow outline renderer locally; never alter synced entity data or potion effects. */
    public static boolean shouldOutline(Entity target){
        var mc=Minecraft.getInstance();
        if(world==null||mc.level!=world||mc.player==null||!mc.player.isAlive()||mc.player.isSpectator()
                ||!(target instanceof LivingEntity)||target==mc.player||!target.isAlive()||target.isSpectator()||target.level()!=world)return false;
        Vec3 position=target.position();
        for(var zone:ZONES.values())if(zone.live()&&outlineApplies(zone.owner,zone.center,position))return true;
        return false;
    }

    static float envelope(float age){return Math.max(0,Math.min(1,Math.min(age/12F,(MistCurtain.DURATION-age)/15F)));}

    private static void update(Minecraft mc){
        selectWorld(mc.level);
        if(world==null||mc.isPaused())return;
        tick++;
        ZONES.values().removeIf(zone->{if(zone.live())return false;zone.stop();return true;});
        if(mc.player==null||!mc.player.isAlive()||ZONES.isEmpty()||tick%3!=0)return;
        var mode=mc.options.particles().get();
        int budget=mode==ParticleStatus.MINIMAL?2:mode==ParticleStatus.DECREASED?6:MAX_PARTICLES_PER_PULSE;
        Vec3 eye=mc.gameRenderer.getMainCamera().getPosition(),viewer=mc.player.position();
        for(var zone:nearest(eye)){
            if(budget<=0)break;
            boolean protectedInside=!zone.rival&&MistCurtain.contains(zone.center,viewer);
            boolean allyInside=protectedInside&&!zone.owner,ownerInside=protectedInside&&zone.owner;
            // The owner sees moving marine clouds, while ordinary allies still only see peripheral traces.
            int count=allyInside?1:ownerInside?2:3;
            for(int n=0;n<count&&budget>0;n++){
                var rng=world.random;
                double a=rng.nextDouble()*Math.PI*2;
                double r=allyInside?11+rng.nextDouble()*2:Math.sqrt(rng.nextDouble())*12.7;
                Vec3 pos=zone.center.add(Math.cos(a)*r,.35+rng.nextDouble()*4.6,Math.sin(a)*r);
                if(pos.distanceToSqr(eye)<(allyInside?36:ownerInside?16:6)||pos.distanceToSqr(eye)>48*48)continue;
                ParticleOptions kind=n==0?ParticleTypes.CLOUD:n==1?ParticleTypes.CAMPFIRE_COSY_SMOKE:ParticleTypes.BUBBLE_POP;
                if(allyInside)kind=ParticleTypes.BUBBLE_POP;
                var particle=mc.particleEngine.createParticle(kind,pos.x,pos.y,pos.z,Math.cos(a+.8)*.018,.003,Math.sin(a+.8)*.018);
                if(particle!=null){
                    particle.setColor(.90F,.97F,1F);
                    if(kind==ParticleTypes.CLOUD){particle.scale(1.4F);particle.setLifetime(37);}
                    if(kind==ParticleTypes.CAMPFIRE_COSY_SMOKE){particle.scale(.88F);particle.setLifetime(55);}
                    budget--;
                }
            }
        }
    }

    private static List<Zone> nearest(Vec3 eye){
        return ZONES.values().stream().filter(z->z.live()&&eye.distanceToSqr(z.center)<=64*64)
                .sorted(Comparator.comparingDouble(z->eye.distanceToSqr(z.center)))
                .limit(MAX_VISIBLE_ZONES).toList();
    }

    private static void renderWorld(WorldRenderContext context){
        if(world==null||context.world()!=world||ZONES.isEmpty()||context.matrixStack()==null)return;
        var mc=Minecraft.getInstance();if(mc.player==null||!mc.player.isAlive())return;
        Vec3 eye=context.camera().getPosition(),viewer=mc.player.position();
        var zones=nearest(eye);if(zones.isEmpty())return;
        if(buffer==null)buffer=MultiBufferSource.immediate(new ByteBufferBuilder(16384));
        var stack=context.matrixStack();stack.pushPose();stack.translate(-eye.x,-eye.y,-eye.z);
        var out=buffer.getBuffer(MATERIAL);
        // Back-to-front across zones, with RenderType's built-in quad sorting within the batch.
        for(int i=zones.size()-1;i>=0;i--){
            var z=zones.get(i);
            if(context.frustum()!=null&&!context.frustum().isVisible(new AABB(z.center.x-14,z.center.y,z.center.z-14,z.center.x+14,z.center.y+6,z.center.z+14)))continue;
            renderZone(stack,out,z,eye,viewer,context.tickCounter().getGameTimeDeltaPartialTick(true));
        }
        buffer.endBatch(MATERIAL);stack.popPose();
    }

    private static void renderZone(PoseStack stack,VertexConsumer out,Zone zone,Vec3 eye,Vec3 viewer,float partial){
        float age=zone.age(partial),fade=envelope(age);if(fade<=0)return;
        boolean inside=MistCurtain.contains(zone.center,viewer),protectedInside=inside&&!zone.rival;
        boolean allyInside=protectedInside&&!zone.owner,ownerInside=protectedInside&&zone.owner;
        // The rival's actual fog pass does the heavy lifting inside. Do not put a sheet in the camera.
        if(inside&&zone.rival)return;
        int count=eye.distanceToSqr(zone.center)>34*34?FAR_PUFFS:NEAR_PUFFS;
        float opacity=zone.rival?.56F:allyInside?.14F:ownerInside?.26F:.30F;
        for(int i=0;i<count;i++){
            double ring=i%2==0?9.7:5.5+(i%5)*.79;
            if(allyInside&&i%2!=0)continue;
            double a=(i+zone.id%31)*GOLDEN_ANGLE+age*(i%2==0?.0028:-.0021);
            double radius=ring*(.86+.14*fade)+.42*Math.sin(age*.018+i);
            double y=1.05+(i%4)*1.03+.20*Math.sin(age*.026+i*1.7);
            double halfY=Math.min(2.4,Math.min(y,6-y));
            double halfX=4.3+(i%3)*.55;
            Vec3 point=zone.center.add(Math.cos(a)*radius,y,Math.sin(a)*radius);
            if(point.distanceToSqr(eye)<(allyInside?36:ownerInside?16:9))continue;
            Vec3 normal=eye.subtract(point).normalize();
            // Cylindrical billboards stay upright and meet the floor organically.
            Vec3 side=new Vec3(normal.z,0,-normal.x).normalize();if(side.lengthSqr()<.01)side=new Vec3(1,0,0);
            // Contain the outer extent within the requested radius; the texture fades before its edge.
            double projection=Math.abs(Math.cos(a)*side.x+Math.sin(a)*side.z);
            double allowance=Math.sqrt(Math.max(0,14*14-radius*radius*(1-projection*projection)))-radius*projection;
            halfX=Math.min(halfX,allowance);if(halfX<.2)continue;
            float a0=opacity*fade*(.84F+.16F*(float)Math.sin(i*2.3+age*.029));
            int rgb=i%3==0?0xD3E8F1:0xF1FCFF;
            int color=(Math.round(255*a0)<<24)|rgb;
            Vec3 x=side.scale(halfX),h=UP.scale(halfY);
            vertex(stack,out,point.subtract(x).subtract(h),0,1,color);
            vertex(stack,out,point.add(x).subtract(h),1,1,color);
            vertex(stack,out,point.add(x).add(h),1,0,color);
            vertex(stack,out,point.subtract(x).add(h),0,0,color);
        }
    }

    private static void vertex(PoseStack stack,VertexConsumer out,Vec3 p,float u,float v,int color){
        out.addVertex(stack.last().pose(),(float)p.x,(float)p.y,(float)p.z).setColor(color).setUv(u,v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                // Volumetric vapor has no hard surface; use a stable sky-lit normal
                // so cloud cards do not turn dark when the camera rotates around them.
                .setNormal(stack.last(),0,1,0);
    }
}
