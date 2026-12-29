package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.HallucinogenicSpores;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.HashMap;
import java.util.Map;

final class SporeFieldView {
    private record Key(int caster, long sequence) {}
    private static final Map<Key,SporeFieldView> FIELDS=new HashMap<>();
    private static ClientLevel world;
    private static LocalPlayer victim;
    private static int onset;
    private static float yaw, pitch;
    private static final int PURPLE=0xC043FF, GREEN=0x56FF7D;
    private final Vec3 center;
    private final Glowcap[] caps;
    private final long start;

    private SporeFieldView(ArcaneVisuals.SporeField packet) {
        center=packet.center();
        start=world.getGameTime()-packet.age();
        caps=new Glowcap[packet.sites().size()];
        for(int i=0;i<caps.length;i++) caps[i]=new Glowcap(packet.sites().get(i),i);
    }

    private static void select(ClientLevel current) {
        if (current!=world) {
            FIELDS.clear();
            victim=null;
            world=current;
        }
    }

    private static MultiBufferSource.BufferSource mushrooms;

    static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
            if (FIELDS.isEmpty() || ctx.world()!=world || ctx.matrixStack()==null) return;
            if (mushrooms==null) {
                var layers = new java.util.LinkedHashMap<RenderType, ByteBufferBuilder>();
                Glowcap.addBuffers(layers);
                layers.put(RenderType.lightning(),new ByteBufferBuilder(65536));
                mushrooms=MultiBufferSource.immediateWithBuffers(layers,new ByteBufferBuilder(256));
            }
            RenderSystem.enableDepthTest();
            Vec3 eye=ctx.camera().getPosition();
            var particles=new PoseStack();
            particles.last().pose().set(ctx.matrixStack().last().pose());
            particles.translate(-eye.x,-eye.y,-eye.z);
            var glow=new ArcaneMesh(particles,mushrooms.getBuffer(RenderType.lightning())).twoSided();
            render(ctx.matrixStack(),mushrooms,glow,eye,ctx.tickCounter().getGameTimeDeltaPartialTick(true));
            mushrooms.endBatch();
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.SporeField.ID,(packet,ctx)->{
            select(ctx.client().level);
            if(world==null) return;
            Key key=new Key(packet.caster(),packet.sequence());
            if(packet.age()<0) FIELDS.remove(key);
            else if(packet.age()<HallucinogenicSpores.DURATION) FIELDS.computeIfAbsent(key,k->new SporeFieldView(packet));
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.Hallucination.ID,(packet,ctx)->{
            select(ctx.client().level);
            var player=ctx.client().player;
            if(player==null || player.getId()!=packet.player()) return;
            victim=player;
            onset=player.tickCount;
            deflect();
        });
        ClientTickEvents.END_CLIENT_TICK.register(SporeFieldView::tick);
        HudRenderCallback.EVENT.register((g,timer)->screen(g,timer.getGameTimeDeltaPartialTick(true)));
    }

    private static void deflect() {
        var rng=victim.getRandom();
        yaw=(rng.nextBoolean()?1:-1)*(.9F+rng.nextFloat()*1.3F);
        pitch=(rng.nextFloat()-.5F)*2.5F;
    }

    private static void tick(Minecraft client) {
        select(client.level);
        if(world==null || client.isPaused()) return;
        FIELDS.values().removeIf(v->world.getGameTime()-v.start>=HallucinogenicSpores.DURATION);
        if(victim==null) return;
        int age=victim.tickCount-onset;
        if(victim!=client.player || age<0 || age>=HallucinogenicSpores.PLAYER_TICKS
                || !victim.isAlive() || victim.isSpectator()) {
            victim=null;
            return;
        }
        if(client.screen!=null || client.getCameraEntity()!=victim || ChronostasisClient.frozen(victim)) return;
        int step=age%20;
        if(step==0) deflect();
        // Add a short eased drift to the live aim. Never override movement or mouse input.
        if(step>=1 && step<=4) {
            float weight=(step==1 || step==4) ? .15F : .35F;
            victim.setYRot(victim.getYRot()+yaw*weight);
            victim.setXRot(Math.clamp(victim.getXRot()+pitch*weight,-90F,90F));
        }
    }

    private static void screen(GuiGraphics g,float partial) {
        var client=Minecraft.getInstance();
        if(victim==null || victim!=client.player || client.getCameraEntity()!=victim || client.screen!=null) return;
        float age=victim.tickCount-onset+partial;
        float alpha=ease(age/6)*ease((HallucinogenicSpores.PLAYER_TICKS-age)/10);
        int w=g.guiWidth(),h=g.guiHeight();
        for(int i=0;i<38;i++) {
            double a=i*2.39996+age*.014, r=.39+.084*Math.sin(age*.082+i*1.76);
            int x=(int)(w*(.5+Math.cos(a)*r)), y=(int)(h*(.5+Math.sin(a)*r));
            int rgb=i%3==0 ? GREEN : PURPLE;
            int op=(int)(alpha*(100+74*Math.sin(i+age*.18)));
            int s=i%4==0 ? 2 : 1;
            g.fill(x-s-2,y-s-2,x+s+2,y+s+2,rgb|((op/6)<<24));
            g.fill(x-s,y-s,x+s,y+s,rgb|(op<<24));
            g.fill(x-1,y-1,x,y,0xEDFFDD|(op<<24));
        }
    }



    static void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, Vec3 eye, float partial) {
        if(world==null || world!=Minecraft.getInstance().level) return;
        for(var field:FIELDS.values()) {
            float age=world.getGameTime()-field.start+partial;
            float fade=ease((HallucinogenicSpores.DURATION-age)/7);
            for(int i=0;i<field.caps.length;i++) {
                float growth=ease((age+1)/5);
                if(growth<=.001F) continue;
                var cap=field.caps[i];
                if (!cap.visibleFrom(eye)) continue;
                Vec3 vent=cap.draw(eye,stack,buffers,world,age,growth);
                field.plume(glow,vent,eye,age,growth,i);
            }
            if (field.center.distanceToSqr(eye)<=64*64) field.haze(glow,eye,age,fade*ease(age/12));
        }
    }

    private static float ease(float x) {
        x=Math.clamp(x,0F,1F);
        return x*x*(3-2*x);
    }

    // Deterministic looping sprites keep density independent of particle settings and frame rate.
    private void plume(ArcaneMesh glow,Vec3 vent,Vec3 eye,float age,float growth,int index) {
        int n=eye.distanceToSqr(vent)<32*32 ? 34 : 12;
        for(int i=0;i<n;i++) {
            double t=(i*.618034+age*.026)%1, angle=index+i*2.4+t*2.3;
            double spread=.12+t*1.35;
            Vec3 p=vent.add(Math.sin(angle)*spread,t*(1.3+.2*(i%4)),Math.cos(angle)*spread);
            float alpha=growth*(float)Math.sin(Math.PI*t);
            glow.cross(p,p.add(.012,.047,.008),.042+i%3*.014,i%3==0?GREEN:PURPLE,alpha);
        }
    }

    private void haze(ArcaneMesh glow,Vec3 eye,float age,float opacity) {
        int count=eye.distanceToSqr(center)<28*28 ? 156 : 64;
        for(int i=0;i<count;i++) {
            double a=i*2.39996+age*.005;
            double r=Math.sqrt((i*.754878)%1)*(HallucinogenicSpores.RADIUS-.55);
            double h=.4+1.95*((i*.41421+age*.009)%1);
            Vec3 p=center.add(r*Math.cos(a),h,r*Math.sin(a));
            Vec3 facing=eye.subtract(p);
            double distance=facing.length();
            if(distance<.42) continue;
            Vec3 side=new Vec3(facing.z,0,-facing.x).normalize().scale(.84+.27*Math.sin(i+age*.08));
            Vec3 top=facing.normalize().cross(side).scale(.78);
            int rgb=i%4==0 ? GREEN : PURPLE;
            float alpha=opacity*(float)(.52+.46*Math.sin(age*.078+i));
            glow.cross(p,p.add(0,.061,0),.055,rgb,alpha);
            float mist=.105F*alpha;
            glow.shaded(p,rgb,mist,p.add(side),rgb,0,p.add(top),rgb,0,p.subtract(side),rgb,0);
            glow.shaded(p,rgb,mist,p.subtract(side),rgb,0,p.subtract(top),rgb,0,p.add(side),rgb,0);
        }
    }
}
