package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.model.GrandfatherClockModel;
import com.arcanegrimoires.client.model.HourglassModel;
import com.arcanegrimoires.client.model.SkeletonClockModel;
import com.arcanegrimoires.magic.Chronostasis;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/** The independent visual clock stops at the exact server freeze boundary. No model is an entity or block. */
final class ChronostasisArchitecture {
    static final int PILLARS=8, SKY_CLOCKS=4, FRAGMENTS=44;
    private static final Vec3 EAST=new Vec3(1,0,0), NORTH=new Vec3(0,0,-1), UP=new Vec3(0,1,0);
    private static final int AMBER=0xD59A42, GOLD=0xF7CA78, PALE=0xFFF3D4, SILVER=0xDCEBF4, SHADE=0x78644A;
    private static final double TAU=2*Math.PI, RADIUS=Chronostasis.RADIUS, DOMAIN_SCALE=RADIUS/30.0;
    private static final RenderType TOWER=RenderType.entityTranslucent(ArcaneGrimoires.id("textures/entity/clock/grandfather_clock.png"));
    private static final RenderType HOURGLASS=RenderType.entityTranslucent(ArcaneGrimoires.id("textures/entity/clock/hourglass.png"));
    private static final RenderType SKELETON=RenderType.entityTranslucent(ArcaneGrimoires.id("textures/entity/clock/skeleton_clock.png"));
    private static EntityModelSet modelSet;
    private static GrandfatherClockModel<Entity> tower;
    private static HourglassModel<Entity> hourglass;
    private static SkeletonClockModel<Entity> skeleton;

    private record Structure(int kind,Vec3 position,float scale,float yaw,float pitch,float tilt,float alpha,int lane,Vec3 portal,float aperture,float portalAge) {}

    static void register(){
        EntityModelLayerRegistry.registerModelLayer(GrandfatherClockModel.LAYER_LOCATION,GrandfatherClockModel::createBodyLayer);
        EntityModelLayerRegistry.registerModelLayer(HourglassModel.LAYER_LOCATION,HourglassModel::createBodyLayer);
        EntityModelLayerRegistry.registerModelLayer(SkeletonClockModel.LAYER_LOCATION,SkeletonClockModel::createBodyLayer);
    }
    private static void bake(){
        var current=Minecraft.getInstance().getEntityModels();
        if(modelSet==current&&tower!=null)return;
        modelSet=current;
        tower=new GrandfatherClockModel<>(current.bakeLayer(GrandfatherClockModel.LAYER_LOCATION));
        hourglass=new HourglassModel<>(current.bakeLayer(HourglassModel.LAYER_LOCATION));
        skeleton=new SkeletonClockModel<>(current.bakeLayer(SkeletonClockModel.LAYER_LOCATION));
    }
    static float animationTick(float freezeAge){
        return Mth.clamp(freezeAge+Chronostasis.DEPLOY_TICKS,0,Chronostasis.DEPLOY_TICKS);
    }
    static boolean visible(float freezeAge){
        return freezeAge>=-Chronostasis.DEPLOY_TICKS&&freezeAge<Chronostasis.DURATION;
    }
    private static float ease(float value){return ProceduralPlayerPose.outCubic(value);}
    private static float envelope(float t,float start,float end){return ease((t-start)/(end-start));}
    private static int argb(int tint,float alpha){return (Math.round(Mth.clamp(alpha,0,1)*255)<<24)|(tint&0xFFFFFF);}

    static void render(long id,Vec3 center,Vec3 facing,int caster,Vec3 origin,PoseStack stack,MultiBufferSource buffers,
                       ArcaneMesh glow,ArcaneMesh dark,ClientLevel world,Vec3 eye,float freezeAge,float partial){
        if(!visible(freezeAge)||eye.distanceToSqr(center)>120*120)return;
        float t=animationTick(freezeAge);
        float angle=(float)Math.atan2(facing.z,facing.x);
        floor(glow,center,t,angle);
        wave(glow,center,origin,facing,t);
        if(t<Chronostasis.DEPLOY_TICKS)emblems(glow,world,caster,origin,facing,t,partial);
        var structures=structures(center,angle,t);
        if(!structures.isEmpty()){
            bake();
            // Sort translucent structures from the far side of the domain toward the camera.
            structures.sort(Comparator.comparingDouble((Structure a)->a.position.distanceToSqr(eye)).reversed());
            for(Structure model:structures){
                if(model.aperture>.005F)portal(dark,glow,model);
                if(model.alpha>.005F){
                    drawModel(stack,buffers,glow,model,t);
                    if(model.kind<2)pillarLight(glow,center,model,t);
                }
            }
        }
        zenith(glow,center,t,angle);
        flow(glow,center,t,angle);
        TemporalSpirals.render(glow,center,eye,angle,t,freezeAge);
        fragments(dark,glow,center,id,t);
    }

    // Twelve independent gates, staggered 2.6 ticks apart. All finish before the return blend.
    static float gateStart(int ordinal){return 22F+ordinal*2.6F;}
    static float gateAperture(float t,int ordinal){
        float age=t-gateStart(ordinal);
        return ProceduralPlayerPose.inOutSine(age/3.5F)*(1-ProceduralPlayerPose.inOutSine((age-11)/4));
    }
    static float emergence(float t,int ordinal){
        return ProceduralPlayerPose.inOutSine((t-gateStart(ordinal)-3)/10);
    }

    private static List<Structure> structures(Vec3 center,float baseAngle,float t){
        List<Structure> result=new ArrayList<>(PILLARS+SKY_CLOCKS);
        // Alternating models, independent height/inclination, and a different gate for every structure.
        float[] alt={3.2F,9.4F,5.8F,13.8F,7.1F,11.6F,4.0F,12.4F};
        float[] pitch={-.12F,.22F,-.26F,.08F,.18F,-.15F,.28F,-.08F};
        float[] roll={.15F,-.23F,.06F,.27F,-.19F,.13F,-.27F,.09F};
        float[] offset={-.14F,.09F,-.07F,.18F,-.16F,.13F,.04F,-.11F};
        // Start opposite the orbit camera, so its first gates are actually visible.
        int[] order={6,9,10,4,0,1,3,7};
        for(int i=0;i<PILLARS;i++){
            int ordinal=order[i];
            float rise=emergence(t,ordinal),open=gateAperture(t,ordinal);
            if(rise<.005F&&open<.005F)continue;
            double angle=baseAngle+TAU*(i+.5)/PILLARS+offset[i];
            Vec3 radial=new Vec3(Math.cos(angle),0,Math.sin(angle));
            Vec3 inward=radial.reverse();
            float yaw=(float)Math.atan2(inward.x,inward.z)+offset[i]*.45F;
            float scale=(i%2==0?7F:7.5F)*(.12F+.88F*rise);
            Vec3 feet=center.add(radial.scale(RADIUS-(i*3%5)*.55*DOMAIN_SCALE)).add(0,alt[i],0);
            Vec3 gate=feet.add(0,-3.1,0);
            Vec3 emerging=gate.lerp(feet,rise);
            result.add(new Structure(i%2,emerging,scale,yaw,pitch[i],roll[i],rise,i,gate,open,t-gateStart(ordinal)));
        }
        int[] skyOrder={2,5,8,11};
        for(int i=0;i<SKY_CLOCKS;i++){
            int ordinal=skyOrder[i];
            float rise=emergence(t,ordinal),open=gateAperture(t,ordinal);
            if(rise<.005F&&open<.005F)continue;
            Vec3 finalPos;float yaw,pitchAngle,tilt,scale;
            if(i==0){
                finalPos=center.add(-2.2*DOMAIN_SCALE,34*DOMAIN_SCALE,1.8*DOMAIN_SCALE);
                yaw=baseAngle+.24F;pitchAngle=1.41F;tilt=-.23F;scale=10F;
            }else{
                int j=i-1;
                double a=baseAngle+TAU*j/3+.48+(j-1)*.13;
                Vec3 r=new Vec3(Math.cos(a),0,Math.sin(a));
                Vec3 inward=r.reverse();
                finalPos=center.add(r.scale((14.2+j*1.75)*DOMAIN_SCALE)).add(0,(24.5+j*3.2)*DOMAIN_SCALE,0);
                yaw=(float)Math.atan2(inward.x,inward.z)+(j-1)*.18F;
                pitchAngle=.85F+j*.24F;tilt=(j-1)*.31F+.08F;scale=6.5F;
            }
            // The upper gates face the same plane as the celestial clock, then release it down/outward.
            Vec3 gate=finalPos.add(0,4.4,0);
            result.add(new Structure(2,gate.lerp(finalPos,rise),scale*(.12F+.88F*rise),yaw,pitchAngle,tilt,
                    rise,8+i,gate,open,t-gateStart(ordinal)));
        }
        return result;
    }

    /** A separate spatial aperture at the real emergence point, with a dark translucent center and rotating clock runes. */
    private static void portal(ArcaneMesh dark,ArcaneMesh glow,Structure p){
        float a=p.aperture;
        if(a<.005F)return;
        Vec3 c=p.portal,u=EAST,v=NORTH;
        if(p.kind==2){
            var q=new Quaternionf().rotationY(p.yaw).rotateX(p.pitch).rotateZ(p.tilt);
            var x=q.transform(new org.joml.Vector3f(1,0,0));var y=q.transform(new org.joml.Vector3f(0,1,0));
            u=new Vec3(x.x,x.y,x.z);v=new Vec3(y.x,y.y,y.z);
        }
        Vec3 normal=u.cross(v).normalize();
        double finalRadius=p.kind==2?(p.lane==8?11.3:7.5):4.9;
        double r=finalRadius*a;
        if(r<.04)return;
        Vec3 base=c.subtract(normal.scale(.015));
        double rotation=p.portalAge*.16+p.lane*.71;
        // Thin translucent surface, never a solid block; the inner hole is a irregular dimensional seam.
        for(int i=0;i<48;i++){
            double theta=TAU*i/48,next=TAU*(i+1)/48;
            Vec3 b=ArcaneMesh.radial(base,u,v,r*.82,theta),d=ArcaneMesh.radial(base,u,v,r*.82,next);
            dark.quad(base,b,d,d,0x181523,a*.52F);
            Vec3 inner=ArcaneMesh.radial(c,u,v,r*.30,theta),outer=ArcaneMesh.radial(c,u,v,r*.78,theta);
            Vec3 inner2=ArcaneMesh.radial(c,u,v,r*.30,next),outer2=ArcaneMesh.radial(c,u,v,r*.78,next);
            glow.quad(inner,outer,outer2,inner2,AMBER,a*.13F);
        }
        ring(glow,c,u,v,r,.34,GOLD,a*.27F);
        ring(glow,c,u,v,r,.12,PALE,a*.92F);
        ring(glow,c,u,v,r*.91,.072,GOLD,a*.86F);
        ring(glow,c,u,v,r*.73,.075,SILVER,a*.78F);
        for(int i=0;i<48;i++){
            double theta=rotation+i*TAU/48;
            Vec3 radial=u.scale(Math.cos(theta)).add(v.scale(Math.sin(theta)));
            Vec3 tangent=u.scale(-Math.sin(theta)).add(v.scale(Math.cos(theta)));
            glow.line(c.add(radial.scale(r*.91)),c.add(radial.scale(r*(i%4==0?.77:.85))),normal,
                    i%4==0?.08:.035,i%4==0?PALE:GOLD,a*.82F);
            if(i%8==0){
                ClockDial.numeral(glow,i/4,c.add(radial.scale(r*.82)),tangent,radial,normal,r*.39,PALE,GOLD,a*.92F);
            }
        }
        // Two counter-rotating geometric seals, and a jagged vertical-in-plane rift at the center.
        for(int i=0;i<6;i++){
            double theta=-rotation*.65+TAU*i/6;
            glow.line(ArcaneMesh.radial(c,u,v,r*.69,theta),ArcaneMesh.radial(c,u,v,r*.69,theta+TAU*2/6),
                    normal,.045,PALE,a*.66F);
        }
        Vec3 prev=null;
        for(int i=0;i<=14;i++){
            double f=i/14.0,x=Math.sin(f*Math.PI)*Math.sin(i*2.73+p.portalAge*.33)*r*.09;
            Vec3 at=c.add(u.scale(x)).add(v.scale((f-.5)*r*1.37));
            if(prev!=null){
                glow.line(prev,at,normal,.19,GOLD,a*.28F);
                glow.line(prev,at,normal,.045,PALE,a*.92F);
            }
            prev=at;
        }
        glow.glowDisc(c,u,v,r*.60,GOLD,a*.18F);
    }

    private static void drawModel(PoseStack stack,MultiBufferSource buffers,ArcaneMesh glow,Structure p,float t){
        float phase=p.lane*.53F;
        float s=p.scale;
        stack.pushPose();
        stack.translate(p.position.x,p.position.y,p.position.z);
        stack.mulPose(new Quaternionf().rotationY(p.yaw).rotateX(p.pitch).rotateZ(p.tilt));
        // Exported models are in pixels, with y downward and front = -Z.
        // Towers have a 24px foot pivot; the exposed dial is centered at its 8px pivot.
        stack.translate(0,s*(p.kind==2?.5F:1.5F),0);
        stack.scale(s,-s,-s);
        int alpha=argb(p.kind==1?0xFFFAE7:0xFFF0D5,p.alpha*(p.kind==2?.40F:p.kind==1?.49F:.46F));
        switch(p.kind){
            case 0 -> {
                tower.pendulum.zRot=.32F*Mth.sin(t*.78F+phase);
                tower.hour_hand.zRot=phase+t*.29F;
                tower.minute_hand.zRot=phase+t*.82F;
                tower.renderToBuffer(stack,buffers.getBuffer(TOWER),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,alpha);
            }
            case 1 -> {
                float progress=Mth.clamp(t/Chronostasis.DEPLOY_TICKS,0,1);
                hourglass.sand_top.yScale=1-.66F*progress;
                hourglass.sand_bot.yScale=.24F+.76F*progress;
                // Keep the sand cones aligned to their fixed chambers as their height changes.
                hourglass.sand_top.y=-17-2*(1-hourglass.sand_top.yScale);
                hourglass.sand_bot.y=-17+13*(1-hourglass.sand_bot.yScale);
                hourglass.sand_stream.xScale=hourglass.sand_stream.zScale=.76F+.23F*Mth.sin(t*1.15F+phase);
                hourglass.sand_stream.yScale=1;
                hourglass.renderToBuffer(stack,buffers.getBuffer(HOURGLASS),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,alpha);
            }
            default -> {
                skeleton.gear_big.zRot=-t*.37F+phase;
                skeleton.hour_hand.zRot=t*.25F+phase;
                skeleton.minute_hand.zRot=t*.89F+phase;
                skeleton.renderToBuffer(stack,buffers.getBuffer(SKELETON),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,alpha);
            }
        }
        // Etch light into the model's own silhouette so the wooden/metal UV artwork
        // still reads through an arcane glass shell. The outline is additive, not a screen veil.
        stack.translate(0,p.kind==2?.5:1.5,0);
        modelAura(glow,p,t,phase);
        stack.popPose();
    }

    private static final Vec3 FACE=new Vec3(0,0,-1);
    private static Vec3 px(double x,double y,double z){return new Vec3(x/16,y/16,z/16);}
    private static void luminous(ArcaneMesh m,Vec3 a,Vec3 b,double width,int color,float alpha){
        m.line(a,b,FACE,width*4,color,alpha*.16F);
        m.line(a,b,FACE,width,color,alpha);
    }
    private static void path(ArcaneMesh m,double z,float alpha,int color,double... xy){
        for(int i=2;i<xy.length;i+=2)luminous(m,px(xy[i-2],xy[i-1],z),px(xy[i],xy[i+1],z),.0105,color,alpha);
    }
    private static void modelAura(ArcaneMesh m,Structure p,float t,float phase){
        float a=p.alpha;
        if(p.kind==0){
            path(m,-6.25,a*.72F,GOLD,-9,0,9,0,9,-2,-9,-2,-9,0);
            path(m,-6.25,a*.80F,PALE,-9,-45,-9,-47,9,-47,9,-45);
            path(m,-4.65,a*.82F,PALE,-7,-11,-7,-41,7,-41,7,-11);
            path(m,-4.72,a*.62F,GOLD,-5.5,-13,-5.5,-39,5.5,-39,5.5,-13);
            Vec3 dial=px(0,-35,-5.30);
            ring(m,dial,EAST,UP,.35,.012,GOLD,.74F*a);
            for(int i=0;i<12;i++){
                double k=TAU*i/12;
                luminous(m,dial.add(Math.cos(k)*.32,Math.sin(k)*.32,0),dial.add(Math.cos(k)*.29,Math.sin(k)*.29,0),.008,PALE,a*.90F);
            }
            double swing=.32*Mth.sin(t*.78F+phase);
            Vec3 pivot=px(0,-29,-4.80),tip=pivot.add(-Math.sin(swing)*.95,Math.cos(swing)*.95,0);
            luminous(m,pivot,tip,.016,GOLD,.84F*a);
            m.glowDisc(tip,EAST,UP,.20,GOLD,.26F*a);
            m.ring(tip,EAST,UP,.085,0,20,.008,PALE,a*.72F);
        }else if(p.kind==1){
            path(m,-8.35,a*.83F,PALE,-8,-2,8,-2,8,0,-8,0,-8,-2);
            path(m,-8.35,a*.86F,GOLD,-8,-32,-8,-34,8,-34,8,-32);
            path(m,-7.0,a*.78F,GOLD,-6,-28,-4.9,-24,-3,-20,-1.6,-17,-3,-14,-5,-10,-6.2,-6);
            path(m,-7.0,a*.78F,SILVER,6,-28,4.9,-24,3,-20,1.6,-17,3,-14,5,-10,6.2,-6);
            path(m,-7.05,a*.48F,PALE,-6,-28,6,-28);
            path(m,-7.05,a*.48F,PALE,-6.2,-6,6.2,-6);
            Vec3 stream=px(0,-17,-4.1);
            luminous(m,stream,px(0,-7.7,-4.1),.012,PALE,a*.78F);
            m.glowDisc(stream,EAST,UP,.26,SILVER,a*.21F);
        }else{
            Vec3 c=px(0,0,-3.4);
            // The octagonal arcs preserve the supplied frame; a separate luminous gear turns in the prelude.
            m.ring(c,EAST,UP,1.06,Math.PI/8,8,.017,GOLD,.84F*a);
            m.ring(c,EAST,UP,1.015,Math.PI/8,8,.009,PALE,.93F*a);
            m.ring(c,EAST,UP,.72,0,52,.008,SILVER,a*.55F);
            for(int i=0;i<32;i++){
                double k=TAU*i/32-t*.37+phase;
                double next=TAU*(i+1)/32-t*.37+phase;
                double r=i%4==1||i%4==2?.66:.59,r2=(i+1)%4==1||(i+1)%4==2?.66:.59;
                luminous(m,c.add(Math.cos(k)*r,Math.sin(k)*r,0),c.add(Math.cos(next)*r2,Math.sin(next)*r2,0),.009,GOLD,a*.70F);
            }
            for(int i=0;i<12;i++){
                double k=TAU*i/12;
                luminous(m,c.add(Math.cos(k)*.91,Math.sin(k)*.91,0),c.add(Math.cos(k)*.79,Math.sin(k)*.79,0),.013,PALE,a*.84F);
            }
            // Hand glyphs follow the very same stopped model angles, not world time.
            double hour=t*.25+phase-2.3562,minute=t*.89+phase-.5672;
            luminous(m,c,c.add(Math.sin(hour)*.49,-Math.cos(hour)*.49,0),.018,GOLD,a*.90F);
            luminous(m,c,c.add(Math.sin(minute)*.72,-Math.cos(minute)*.72,0),.013,PALE,a*.92F);
            m.glowDisc(c,EAST,UP,.20,PALE,a*.23F);
        }
    }

    private static void floor(ArcaneMesh m,Vec3 center,float t,float angle){
        float spread=envelope(t,14,36);
        if(spread<.01F)return;
        Vec3 c=center.add(0,.10,0);
        double r=RADIUS*spread;
        ring(m,c,EAST,NORTH,r,.22,GOLD,.74F*spread);
        ring(m,c,EAST,NORTH,r*.964,.065,SILVER,.80F*spread);
        ring(m,c,EAST,NORTH,r*.91,.052,AMBER,.60F*spread);
        ring(m,c,EAST,NORTH,r*.69,.075,GOLD,.52F*spread);
        ring(m,c,EAST,NORTH,r*.47,.048,SILVER,.49F*spread);
        ring(m,c,EAST,NORTH,r*.205,.085,GOLD,.56F*spread);
        for(int i=0;i<60;i++){
            double a=angle+TAU*i/60;
            Vec3 radial=new Vec3(Math.cos(a),0,Math.sin(a));
            Vec3 tangent=new Vec3(-radial.z,0,radial.x);
            double length=(i%5==0?1.55:.55)*spread;
            Vec3 start=c.add(radial.scale(r*.96));
            m.line(start,start.subtract(radial.scale(length)),UP,i%5==0?.16:.065,i%5==0?PALE:GOLD,spread*.78F);
            if(i%5==0){
                int hour=(i/5)%12;
                ClockDial.numeral(m,hour,c.add(radial.scale(r*.83)),tangent,radial,UP,r*.54,PALE,GOLD,.83F*spread);
                // Architectural runes connect the ring to the inner seal.
                Vec3 a0=c.add(radial.scale(r*.69)),a1=c.add(radial.scale(r*.72)).add(tangent.scale(.50));
                Vec3 a2=c.add(radial.scale(r*.79)),a3=c.add(radial.scale(r*.72)).subtract(tangent.scale(.50));
                m.line(a0,a1,UP,.075,GOLD,spread*.68F);m.line(a1,a2,UP,.075,PALE,spread*.68F);
                m.line(a2,a3,UP,.075,GOLD,spread*.68F);m.line(a3,a0,UP,.075,PALE,spread*.68F);
            }
        }
        for(int i=0;i<8;i++){
            double a=angle+TAU*(i+.5)/8;
            Vec3 radial=new Vec3(Math.cos(a),0,Math.sin(a));
            Vec3 tangent=new Vec3(-radial.z,0,radial.x);
            Vec3 p=c.add(radial.scale(r*.69)),q=c.add(radial.scale(r*.94));
            m.line(p,q,UP,.085,AMBER,.5F*spread);
            m.line(p.add(tangent.scale(.23)),q.add(tangent.scale(.23)),UP,.04,PALE,.54F*spread);
        }
        // The single leading wave expands to the exact domain boundary before the freeze.
        float pulse=envelope(t,14,34);
        float fade=1-ease((t-31)/4);
        if(fade>.005F&&pulse>.01F){
            ring(m,c.add(0,.10,0),EAST,NORTH,RADIUS*pulse,.44,PALE,fade*.76F);
            ring(m,c.add(0,.04,0),EAST,NORTH,Math.max(.2,RADIUS*pulse-1.2),.18,GOLD,fade*.45F);
        }
    }
    private static void wave(ArcaneMesh m,Vec3 center,Vec3 origin,Vec3 facing,float t){
        if(t<14||t>=35)return;
        float progress=ProceduralPlayerPose.outCubic((t-14)/20);
        float opacity=(1-ease((t-30)/5))*(.45F+.55F*ease((t-14)/3));
        Vec3 c=origin.add(0,1.38,0).lerp(center.add(0,1.2,0),progress);
        double radius=.35+(RADIUS-.35)*progress;
        // Sparse great-circle segments produce a spatial shell, not an opaque white sphere.
        for(int lat=-2;lat<=2;lat++){
            double latitude=lat*Math.PI/8;
            double q=radius*Math.cos(latitude);
            Vec3 p=c.add(0,radius*Math.sin(latitude),0);
            m.ring(p,EAST,NORTH,q,0,96,.27,AMBER,opacity*.17F);
            m.ring(p,EAST,NORTH,q,0,96,.086,PALE,opacity*.75F);
        }
        for(int i=0;i<6;i++){
            double a=TAU*i/12;
            Vec3 axis=new Vec3(Math.cos(a),0,Math.sin(a));
            m.ring(c,axis,UP,radius,0,96,.20,SILVER,opacity*.17F);
            m.ring(c,axis,UP,radius,0,96,.043,PALE,opacity*.62F);
        }
        // Brief chromatic fringe tracks the physical expanding edge.
        if(t>=16&&t<20){
            float f=Mth.sin((t-16)/4*Mth.PI)*opacity;
            m.ring(c,EAST,NORTH,radius+.12,0,128,.14,0x9DD9FF,f*.76F);
            m.ring(c,EAST,NORTH,Math.max(.15,radius-.12),0,128,.13,0xFFC38D,f*.76F);
        }
    }

    private static void ring(ArcaneMesh m,Vec3 c,Vec3 u,Vec3 v,double radius,double width,int color,float alpha){
        int steps=Math.max(32,Math.min(168,(int)(radius*5.5)));
        m.ring(c,u,v,radius,0,steps,width*3,color,alpha*.12F);
        m.ring(c,u,v,radius,0,steps,width,color,alpha);
    }

    private static void pillarLight(ArcaneMesh m,Vec3 center,Structure s,float t){
        float a=s.alpha;
        Vec3 foot=s.position.add(0,.04,0);
        double radius=s.kind==0?4.15:4.05;
        ring(m,foot,EAST,NORTH,radius,.105,GOLD,a*.72F);
        ring(m,foot,EAST,NORTH,radius*.82,.055,SILVER,a*.56F);
        double height=s.kind==0?s.scale*2.88:s.scale*2.07;
        Vec3 top=s.position.add(0,height,0);
        ring(m,top,EAST,NORTH,radius*.88,.070,PALE,a*.70F);
        // Four transparent filaments run outside the body, leaving its dial and sand unobscured.
        for(int i=0;i<4;i++){
            double angle=s.yaw+Math.PI*.25+i*Math.PI*.5;
            Vec3 offset=new Vec3(Math.cos(angle),0,Math.sin(angle)).scale(radius*.87);
            Vec3 from=foot.add(offset),to=top.add(offset.scale(.79));
            Vec3 mid=from.lerp(to,.45).add(offset.scale(.14));
            m.line(from,mid,offset,.14,GOLD,a*.18F);m.line(mid,to,offset,.14,PALE,a*.18F);
            m.line(from,mid,offset,.035,PALE,a*.45F);m.line(mid,to,offset,.035,GOLD,a*.45F);
        }
    }

    private static void zenith(ArcaneMesh m,Vec3 center,float t,float angle){
        float rise=emergence(t,2);
        if(rise<.01F)return;
        Vec3 c=center.add(-2.2*DOMAIN_SCALE,32.5*DOMAIN_SCALE+4.4*(1-rise),1.8*DOMAIN_SCALE);
        double r=12.3*rise;
        ring(m,c,EAST,NORTH,r,.10,SILVER,.78F*rise);
        ring(m,c,EAST,NORTH,r*.93,.082,GOLD,.72F*rise);
        ring(m,c,EAST,NORTH,r*.75,.044,PALE,.56F*rise);
        for(int i=0;i<12;i++){
            double a=angle+TAU*i/12;
            Vec3 radial=new Vec3(Math.cos(a),0,Math.sin(a));
            Vec3 tangent=new Vec3(-radial.z,0,radial.x);
            ClockDial.numeral(m,i,c.add(radial.scale(r*.85)),tangent,radial,UP,r*.78,PALE,GOLD,rise*.92F);
            m.line(c.add(radial.scale(r*.96)),c.add(radial.scale(r*.92)),UP,.07,SILVER,rise);
        }
        // An airy crown joins the three tilted clocks without adding a solid ceiling.
        for(int i=0;i<3;i++){
            double a=angle+.48+i*TAU/3;
            Vec3 radial=new Vec3(Math.cos(a),0,Math.sin(a));
            Vec3 p=c.add(radial.scale(r*.97));
            Vec3 q=center.add(radial.scale((14.2+i*1.75)*DOMAIN_SCALE)).add(0,(24.5+i*3.2)*DOMAIN_SCALE,0);
            m.ribbon(f->p.lerp(q,f).add(0,Math.sin(f*Math.PI)*1.4,0),8,UP,.20,AMBER,PALE,.66F*rise);
        }
    }

    private static void flow(ArcaneMesh m,Vec3 center,float t,float angle){
        for(int lane=0;lane<3;lane++){
            float v=envelope(t,22+lane*5,65);
            if(v<.01F)continue;
            double radius=(27.5-lane*.9)*DOMAIN_SCALE*(.65+.35*v),baseY=(2.6+lane*6.4)*DOMAIN_SCALE;
            double sign=lane%2==0?1:-1;
            double rotation=angle+sign*t*.095+lane*.73;
            double arc=TAU*(.85+.08*v);
            Vec3 prev=null;
            for(int j=0;j<=108;j++){
                double f=j/108.0,theta=rotation+arc*f;
                double y=baseY+(f-.5)*(2.5+lane*.4)+2.15*Math.sin(theta+lane*.82);
                Vec3 p=center.add(Math.cos(theta)*radius,y*v,Math.sin(theta)*radius);
                if(prev!=null){
                    float fade=(float)(Math.sin(Math.PI*f)*.7+.3)*v;
                    m.line(prev,p,UP,.68,GOLD,fade*.17F);
                    Vec3 radialNormal=new Vec3(Math.cos(theta),0,Math.sin(theta));
                    m.line(prev,p,radialNormal,.72,GOLD,fade*.16F);
                    m.line(prev,p,radialNormal,.23,lane%2==0?GOLD:SILVER,fade*.58F);
                    m.line(prev,p,radialNormal,.072,PALE,fade*.84F);
                    m.line(prev,p,UP,.17,lane%2==0?GOLD:SILVER,fade*.60F);
                    m.line(prev.add(0,.1,0),p.add(0,.1,0),UP,.044,PALE,fade*.88F);
                    if(j%12==0){
                        Vec3 tangent=p.subtract(prev).normalize();
                        m.line(p,p.add(tangent.scale(.45)).add(0,.28,0),new Vec3(Math.cos(theta),0,Math.sin(theta)),.045,SILVER,fade);
                    }
                }
                prev=p;
            }
        }
    }

    private static void emblems(ArcaneMesh m,ClientLevel world,int caster,Vec3 origin,Vec3 facing,float t,float partial){
        Entity entity=world==null?null:world.getEntity(caster);
        Vec3 feet=entity==null?origin:entity.getPosition(partial);
        Vec3 right=new Vec3(facing.z,0,-facing.x).normalize();
        if(right.lengthSqr()<.01)right=EAST;
        Vec3 normal=right.cross(UP);
        for(int i=0;i<3;i++){
            float open=envelope(t,i*1.8F+.2F,9+i*1.8F)*(1-ease((t-20)/5));
            if(open<.005F)continue;
            double side=i==0?-1.38:i==1?0:1.38;
            Vec3 c=feet.add(right.scale(side*open)).add(0,i==1?3.28:2.70,0).add(facing.scale(.16));
            double r=.64*open;
            m.glowDisc(c,right,UP,r*1.48,GOLD,open*.20F);
            ring(m,c,right,UP,r,.035,PALE,open*.95F);
            ring(m,c,right,UP,r*.84,.022,GOLD,open*.82F);
            for(int hour=0;hour<12;hour++){
                double a=TAU*hour/12;
                m.line(ArcaneMesh.radial(c,right,UP,r*.86,a),ArcaneMesh.radial(c,right,UP,r*.73,a),normal,.028,PALE,open*.90F);
            }
            if(i==0){
                ClockDial.hand(m,c,right,UP,normal,r*.56,t*.60,.032,PALE,GOLD,open);
                ClockDial.hand(m,c,right,UP,normal,r*.38,t*.22,.035,GOLD,AMBER,open);
            }else if(i==1){
                ClockDial.gear(m,c,right,UP,normal,r*.69,t*.23,GOLD,open);
                m.ring(c,right,UP,r*.19,0,20,.027,PALE,open);
            }else {
                Vec3 a=c.add(right.scale(-r*.40)).add(UP.scale(r*.48));
                Vec3 b=c.add(right.scale(r*.40)).add(UP.scale(r*.48));
                Vec3 d=c.add(right.scale(-r*.40)).subtract(UP.scale(r*.48));
                Vec3 e=c.add(right.scale(r*.40)).subtract(UP.scale(r*.48));
                m.line(a,b,normal,.05,PALE,open);m.line(d,e,normal,.05,PALE,open);
                m.line(a,c,normal,.045,GOLD,open);m.line(b,c,normal,.045,GOLD,open);
                m.line(c,d,normal,.045,GOLD,open);m.line(c,e,normal,.045,GOLD,open);
                m.line(c.add(0,.22*open,0),c.subtract(UP.scale(.26*open)),normal,.024,SILVER,open);
            }
        }
    }

    private static void fragments(ArcaneMesh dark,ArcaneMesh glow,Vec3 center,long id,float t){
        Random random=new Random(id*0x4D97B39L+0x68C13L);
        for(int i=0;i<FRAGMENTS;i++){
            double r=(9+random.nextDouble()*20)*DOMAIN_SCALE,spin=random.nextDouble()*TAU,alt=(3+random.nextDouble()*22)*DOMAIN_SCALE;
            double shape=.25+random.nextDouble()*.56;
            float reveal=envelope(t,25+(float)random.nextDouble()*17,66);
            double direction=random.nextBoolean()?1:-1;
            double angle=spin+direction*t*.017,rot=spin+t*.18*direction;
            double xrad=r*(.85+.15*reveal);
            if(reveal<.005F)continue;
            Vec3 at=center.add(Math.cos(angle)*xrad,alt*reveal,Math.sin(angle)*xrad);
            double size=shape*(.56+.44*reveal);
            Vec3 top=at.add(Math.cos(rot)*size*.36,size*(.66+.26*Math.sin(spin)),Math.sin(rot)*size*.25),bottom=at.add(-Math.sin(rot)*size*.31,-size*(.61+.24*Math.cos(spin)),-Math.cos(rot)*size*.25);
            Vec3[] mid=new Vec3[5];
            for(int k=0;k<5;k++){
                double a=rot+TAU*k/5;
                double jitter=.72+.23*Math.sin(k*2.19+spin);
                mid[k]=at.add(Math.cos(a)*size*jitter,Math.sin(k*1.9+rot)*size*.24,Math.sin(a)*size*jitter);
            }
            for(int k=0;k<5;k++){
                Vec3 a=mid[k],b=mid[(k+1)%5];
                dark.quad(top,a,b,b,k%2==0?0x9B8762:0x695B46,reveal*.51F);
                dark.quad(bottom,b,a,a,k%2==0?0x71624B:0xBA9F6D,reveal*.43F);
                if(k%2==0){
                    glow.line(top,a,at.subtract(center).normalize(),.022,PALE,.64F*reveal);
                    glow.line(a,b,UP,.031,GOLD,.50F*reveal);
                }
            }
            if(i%5==0){
                Vec3 ray=mid[0].add(Math.cos(rot)*size*.55,.2,Math.sin(rot)*size*.55);
                glow.cross(mid[0],ray,.048,PALE,reveal*.72F);
            }
        }
    }
    private ChronostasisArchitecture(){}
}