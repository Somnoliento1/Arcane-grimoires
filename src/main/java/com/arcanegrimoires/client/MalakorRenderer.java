package com.arcanegrimoires.client;

import static com.arcanegrimoires.magic.MalakorMotion.*;
import static com.arcanegrimoires.magic.MalakorMoves.*;
import com.arcanegrimoires.magic.MalakorMoves;
import com.arcanegrimoires.magic.MalakorSweep;
import com.arcanegrimoires.magic.MalakorMotion;
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.ArcaneMesh;
import com.arcanegrimoires.magic.Malakor;
import com.arcanegrimoires.magic.SealedReliquary;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.Util;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.*;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public final class MalakorRenderer extends GeoEntityRenderer<Malakor> {
    private static final Vec3 UP=new Vec3(0,1,0), X=new Vec3(1,0,0), Z=new Vec3(0,0,1);
    private static final int JADE=0x35FF99;
    private MalakorRenderer(EntityRendererProvider.Context ctx) { super(ctx,new Model()); }

    static void register() {
        MalakorGauntletLayer.register();
        MalakorIntro.register();
        MalakorMusic.register();
        MalakorVoice.register();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(mc.level!=lastLevel){
                lastLevel=mc.level;
                revealStart=inVoid()?0:-1;
            }
            if((mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen ||
                    mc.screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen)
                    && silentShot()) mc.screen.onClose();
        });
        com.arcanegrimoires.client.vfx.MalakorSky.register();
        EntityRendererRegistry.register(SealedReliquary.BOSS,MalakorRenderer::new);
        BlockEntityRenderers.register(SealedReliquary.DISPLAY,ctx -> (display,partial,stack,buffers,light,overlay) -> {
            var level=display.getLevel();
            if (level==null || display.spent) return;
            if(display.open){
                stack.pushPose();
                stack.translate(.5,3.3,.5);
                stack.scale(2.42f,1.53f,2.42f);
                fissure(stack,buffers,UP.scale(-2),6+.84*Math.sin((level.getGameTime()+partial)*.09),
                        X.yRot(-display.gateYaw*Mth.DEG_TO_RAD));
                stack.popPose();
                return;
            }
            Vec3 center=Vec3.atBottomCenterOf(display.getBlockPos());
            if(!level.getEntitiesOfClass(Malakor.class,new AABB(display.getBlockPos()).inflate(4),
                    m->m.center().equals(center) && m.age()>=44).isEmpty()) return;
            double t=level.getGameTime()%3600+partial;
            relic(stack,buffers,new Vec3(.5,.56+.04*Math.sin(t*.1),.5),t,.48);
        });
    }
    private static void relic(PoseStack pose,MultiBufferSource buffers,Vec3 p,double t,double scale) {
        pose.pushPose();
        pose.translate(p.x,p.y,p.z);
        pose.mulPose(Axis.YP.rotationDegrees((float)t*3));
        pose.scale((float)scale,(float)scale,(float)scale);
        Minecraft.getInstance().getItemRenderer().renderStatic(SealedReliquary.reward(),ItemDisplayContext.FIXED,
                LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,pose,buffers,Minecraft.getInstance().level,0);
        pose.popPose();
    }

    private static net.minecraft.client.multiplayer.ClientLevel lastLevel;
    private static long revealStart=-1;
    static boolean inVoid(){
        var level=Minecraft.getInstance().level;
        return level!=null && level.dimension().location().equals(ArcaneGrimoires.id("malakor_void"));
    }
    private static void black(GuiGraphics g,double opacity){
        int alpha=(int)Math.round(255*Malakor.ease(opacity));
        if(alpha>0) g.fill(0,0,g.guiWidth(),g.guiHeight(),alpha<<24);
    }
    public static void fade(GuiGraphics g,float partial){
        var p=Minecraft.getInstance().player;
        if(p==null || inVoid()) return;
        for(var m:p.level().getEntitiesOfClass(Malakor.class,p.getBoundingBox().inflate(22),b->b.owner()==p.getId())){
            double alpha=(m.age()+partial-(Malakor.INTRO-6))/4;
            if(alpha>0) black(g,alpha);
        }
    }
    public static boolean loadingVoid(GuiGraphics g){
        if(!inVoid()) return false;
        revealStart=0;
        black(g,1);
        return true;
    }
    public static void fadeBack(GuiGraphics g){
        if(revealStart<0) return;
        if(!inVoid()){ revealStart=-1; return; }
        if(Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen) return;
        if(revealStart==0) revealStart=Util.getMillis();
        double opacity=1-(Util.getMillis()-revealStart)/200.;
        if(opacity<=0) revealStart=-1;
        else black(g,opacity);
    }

    public static boolean defeatShot(){
        var p=Minecraft.getInstance().player;
        return p!=null && !p.level().getEntitiesOfClass(Malakor.class,p.getBoundingBox().inflate(34),
                m->!m.echo() && m.action()==DEFEAT).isEmpty();
    }
    public static boolean silentShot() {
        var p=Minecraft.getInstance().player;
        return p!=null && inVoid() && !p.level().getEntitiesOfClass(Malakor.class,p.getBoundingBox().inflate(34),
                m->!m.echo() && m.cinematic()).isEmpty();
    }
    public static boolean inIntro() {
        if(silentShot()) return true;
        var viewer=Minecraft.getInstance().player;
        return viewer!=null && !inVoid() && !viewer.level().getEntitiesOfClass(Malakor.class,viewer.getBoundingBox().inflate(22),
                m->m.owner()==viewer.getId() && m.age()<Malakor.INTRO).isEmpty();
    }

    // Render-only: the server keeps the stunned player at the wall until the dimension transfer.
    private static final Vec3 GATE_CENTER=new Vec3(0,2.3,-2.8);
    public static Malakor grabbing(Entity player){
        if(!(player instanceof net.minecraft.world.entity.player.Player) || inVoid()) return null;
        for(var m:player.level().getEntitiesOfClass(Malakor.class,player.getBoundingBox().inflate(22),
                b->b.owner()==player.getId() && b.age()>=28 && b.age()<Malakor.INTRO)) return m;
        return null;
    }
    private static Vec3 carried(Malakor m,Vec3 start,double t){
        start=MalakorIntro.base(m,start,t);
        double lift=Malakor.ease((t-96)/9), pull=Malakor.ease((t-101)/20);
        Vec3 end=m.position().add(m.worldOffset(GATE_CENTER.add(0,-1,-1.5)));
        // Bow around the caster's left side rather than crossing his torso.
        return start.add(0,1.55*lift,0).lerp(end,pull)
                .add(m.worldOffset(new Vec3(-2.6,.86,0)).scale(Math.sin(Math.PI*pull)));
    }
    public static Vec3 carryOffset(Entity player,float partial){
        Malakor m=grabbing(player);
        if(m==null) return Vec3.ZERO;
        Vec3 start=player.getPosition(partial);
        return carried(m,start,MalakorIntro.time(m,partial)).subtract(start);
    }

    public static void impactPose(net.minecraft.client.model.PlayerModel<?> model,Entity player,float partial){
        if(inVoid() && player!=Minecraft.getInstance().player) return;
        for(var m:player.level().getEntitiesOfClass(Malakor.class,player.getBoundingBox().inflate(22),
                b->b.owner()==player.getId() && (!inVoid() && b.age()<Malakor.INTRO || b.ambush()>0))){
            if(m.ambush()>0){
                double clock=m.ambush()+partial-Malakor.WARNING;
                float brace=sample(WINDUP,clock);
                float slip=m.evaded()?sample(RECOIL,clock-Malakor.DODGE_TICKS):0;
                float recoil=m.evaded()?0:sample(RECOIL,clock-Malakor.DODGE_TICKS)
                        *(float)(1-Malakor.ease((clock-Malakor.DODGE_TICKS-7)/6));
                model.body.xRot+=.21f*brace+.38f*slip-.46f*recoil;
                model.head.xRot-=.39f*recoil;
                model.rightArm.zRot+=.67f*recoil;
                model.leftArm.zRot-=.58f*recoil;
                model.head.yRot+=.74f*brace;
                model.head.xRot+=.14f*slip;
                model.rightArm.xRot-=.72f*brace+.44f*slip;
                model.leftArm.xRot-=.32f*brace;
                model.leftArm.zRot-=.69f*slip;
                model.rightLeg.xRot-=.46f*slip;
                model.leftLeg.xRot+=.52f*slip;
                continue;
            }
            float k=sample(STUN,MalakorIntro.time(m,partial)-24);
            model.body.xRot+=.55f*k;
            model.head.xRot+=.43f*k;
            model.rightArm.xRot=Mth.lerp(k,model.rightArm.xRot,-2.42f);
            model.leftArm.xRot=Mth.lerp(k,model.leftArm.xRot,-2.25f);
            model.rightArm.zRot-=.49f*k;
            model.leftArm.zRot+=.49f*k;
            model.rightLeg.xRot-=.46f*k;
            model.leftLeg.xRot+=.31f*k;
            double t=MalakorIntro.time(m,partial);
            float grip=(float)Malakor.ease((t-93)/8);
            float drag=(float)Math.sin(Math.PI*Malakor.ease((t-101)/20));
            model.body.xRot-=.27f*grip;
            model.head.xRot-=.35f*grip;
            model.leftArm.zRot-=.65f*grip;
            model.rightArm.zRot+=.65f*grip;
            model.leftLeg.xRot+=.52f*drag;
            model.rightLeg.xRot+=.33f*drag;
        }
    }
    public record Shot(Vec3 position,Vec3 focus,double weight) {}
    public static Shot shot(Entity viewer,float partial) {
        if(viewer!=Minecraft.getInstance().player) return null;
        for(var m:viewer.level().getEntitiesOfClass(Malakor.class,viewer.getBoundingBox().inflate(32),
                b->!b.echo() && (b.cinematic() || b.action()==CUTS && b.elapsed()>=0
                        && com.arcanegrimoires.client.vfx.ChannelHud.laserWindow() || b.owner()==viewer.getId()
                        && (!inVoid() && b.age()<Malakor.INTRO || b.ambush()>0 || b.beam()>=0)))){
            if(m.cinematic()){
                double frame=m.clock()+partial;
                boolean ending=m.action()==DEFEAT;
                double rise=ending?sample(COLLAPSE,frame):sample(ROAR,frame);
                Vec3 focus=m.getPosition(partial).add(0,ending?2.2-.55*rise:2.65+.33*rise,0);
                float facing=Mth.rotLerp(partial,m.yBodyRotO,m.yBodyRot);
                Vec3 front=new Vec3(0,0,1).yRot(-facing*Mth.DEG_TO_RAD);
                Vec3 camera=focus.add(front.scale(ending?4.6+.85*rise:4.2+.57*rise))
                        .add(front.cross(UP).scale(1.1-frame*.043)).add(0,ending?.42:-.62,0);
                var hit=viewer.level().clip(new net.minecraft.world.level.ClipContext(focus,camera,
                        net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,viewer));
                return new Shot(focus.lerp(hit.getLocation(),.96),focus,sample(ending?FINAL_SHOT:REVEAL,frame));
            }
            if(m.beam()>=0 || m.action()==CUTS) {
                boolean cuts=m.action()==CUTS;
                double frame=(cuts?m.elapsed():m.beam())+partial;
                Vec3 victim=viewer.getPosition(partial).add(0,1,0);
                Vec3 focus=victim.lerp(m.center().add(0,1.6,0),.38);
                Vec3 radial=victim.subtract(m.center()).multiply(1,0,1);
                Vec3 side=radial.lengthSqr()<1?X:radial.normalize().cross(UP);
                Vec3 camera=focus.add(side.scale(5)).add(0,5.4,0);
                double end=cuts?GUIDE+4:m.beamEnd();
                double mix=Malakor.ease(frame/(cuts?6:12))*(1-Malakor.ease((frame-end+7)/7));
                return new Shot(camera,focus,mix);
            }
            if(m.ambush()>0) {
                double clock=m.ambush()+partial-Malakor.WARNING;
                double after=clock-Malakor.DODGE_TICKS;
                float mix=sample(ORBIT,clock+4);
                if(mix<=0) return null;
                Vec3 victim=viewer.getPosition(partial).add(0,1.25,0);
                Vec3 forward=m.hookTarget().subtract(m.mark()).multiply(1,0,1).normalize();
                Vec3 side=forward.cross(UP);
                Vec3 focus=victim.lerp(m.mark().add(0,2.12,0),.48);
                if(side.dot(m.center().subtract(m.mark()))<0) side=side.scale(-1);
                double widen=Malakor.ease(after/9);
                Vec3 location=focus.add(side.scale(3.52+1.05*widen))
                        .add(forward.scale(1.34-clock*.04)).add(0,.68-clock*.012,0);
                var clip=viewer.level().clip(new net.minecraft.world.level.ClipContext(focus,location,
                        net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,viewer));
                return new Shot(focus.lerp(clip.getLocation(),.95),focus,mix);
            }
            double t=MalakorIntro.time(m,partial);
            Vec3 eye=viewer.getEyePosition(partial);
            double close=sample(CLOSE,t), pan=sample(PAN,t);
            Vec3 target=m.getPosition(partial).add(0,2.83,0);
            Vec3 focus=eye.add(0,-.32,0).lerp(target,pan);
            double shake=t<34?0:.32*(1-Malakor.ease((t-34)/9));
            Vec3 shoulder=new Vec3(3.15,.62,-1.37).lerp(new Vec3(1.14,.14,-1.64),close);
            Vec3 angle=shoulder.lerp(new Vec3(1.25-.9*Malakor.ease((t-69)/54),-.58,3.47),pan);
            Vec3 desired=focus.add(m.worldOffset(angle))
                    .add(0,shake*Math.sin(t*3),shake*Math.cos(t*2.6));
            if(t>81){
                double cut=Malakor.ease((t-81)/14), wide=Malakor.ease((t-97)/19);
                Vec3 held=carried(m,viewer.getPosition(partial),t).add(0,1,0);
                Vec3 gate=m.position().add(m.worldOffset(GATE_CENTER));
                Vec3 follow=held.lerp(gate,.12+.43*wide);
                focus=focus.lerp(follow,cut);
                Vec3 side=m.worldOffset(new Vec3(-5.6+2.7*wide,1.1,1.2+5.7*wide));
                desired=desired.lerp(follow.add(side),cut);
            }
            var hit=viewer.level().clip(new net.minecraft.world.level.ClipContext(focus,desired,
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,viewer));
            return new Shot(focus.lerp(hit.getLocation(),.95),focus,1);
        }
        return null;
    }

    @Override protected float getDeathMaxRotation(Malakor m) {return 0;}
    @Override public RenderType getRenderType(Malakor m,ResourceLocation texture,MultiBufferSource buffers,float partial){
        return m.echo() || m.action()==DEFEAT ? RenderType.entityTranslucent(texture) : super.getRenderType(m,texture,buffers,partial);
    }
    @Override public software.bernie.geckolib.util.Color getRenderColor(Malakor m,float partial,int light){
        if(m.echo()) return software.bernie.geckolib.util.Color.ofRGBA(.56f,1f,.82f,.55f);
        if(m.action()!=DEFEAT) return super.getRenderColor(m,partial,light);
        return software.bernie.geckolib.util.Color.ofRGBA(1f,1f,1f,1-sample(DISSOLVE,m.clock()+partial));
    }
    @Override public void renderRecursively(PoseStack stack,Malakor m,software.bernie.geckolib.cache.object.GeoBone bone,
            RenderType type,MultiBufferSource buffers,com.mojang.blaze3d.vertex.VertexConsumer vertices,boolean rerender,
            float partial,int light,int overlay,int color){
        if(m.action()==DEFEAT && bone.getName().endsWith("_titan")){
            float fade=(float)Malakor.ease((m.clock()+partial)/18);
            int gray=(int)(255-172*fade);
            color=(color&0xff000000)|gray*0x010101;
            light=LightTexture.pack((int)(15-11*fade),(int)(15-11*fade));
        }
        super.renderRecursively(stack,m,bone,type,buffers,vertices,rerender,partial,light,overlay,color);
    }
    @Override public boolean shouldRender(Malakor m,Frustum f,double x,double y,double z) {
        return m.distanceToSqr(x,y,z)<1600 || super.shouldRender(m,f,x,y,z);
    }
    @Override public void render(Malakor m,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        double t=MalakorIntro.time(m,partial);
        Vec3 boss=m.getPosition(partial), origin=m.center().subtract(boss);
        if(m.age()<Malakor.INTRO) m.yBodyRotO=m.yBodyRot=m.yHeadRotO=m.yHeadRot=m.heading();
        if(t>82 && t<Malakor.INTRO){
            double open=Malakor.ease((t-82)/16);
            pose.pushPose();
            Vec3 gate=m.worldOffset(GATE_CENTER);
            pose.translate(gate.x,gate.y,gate.z);
            pose.scale(2.42f,1.53f,2.42f);
            fissure(pose,buffers,UP.scale(-2),open*5,m.worldOffset(X));
            pose.popPose();
        }
        pose.pushPose();
        float rise=(float)Malakor.ease((t-4)/14);
        double flight=(t-Malakor.INTRO)%Malakor.CYCLE-Malakor.HANDS;
        if(m.ambush()>0) {
            boolean returning=m.ambush()>=m.returnTick();
            double phase=m.gateTime(m.ambush()+partial-(returning?m.returnTick():0));
            Vec3 home=m.entryPoint().subtract(boss), rear=m.mark().subtract(boss);
            Vec3 from=returning?rear:home, to=returning?home:rear;
            fissure(pose,buffers,from,phase);
            fissure(pose,buffers,to,phase-6);
            rise=(float)Malakor.visibility(phase);
            if(phase<Malakor.TRAVEL) {
                Vec3 anchor=phase<8?from:to;
                pose.translate(anchor.x,anchor.y+2*(1-rise),anchor.z);
            }
        } else if(m.usesRift()) {
            double phase=m.gateTime(m.clock()+partial);
            rise*=(float)Malakor.visibility(phase);
            Vec3 entry=m.entryPoint().subtract(boss);
            Vec3 exit=m.exitPoint().subtract(boss);
            if(phase<15) fissure(pose,buffers,entry,phase);
            if(phase>6 && phase<21) fissure(pose,buffers,exit,phase-6);
            if(phase<Malakor.TRAVEL){
                Vec3 anchor=phase<8?entry:exit;
                pose.translate(anchor.x,anchor.y+2*(1-rise),anchor.z);
            }
        }
        if(rise>0) {
            pose.scale(rise,flight>=0 ? .55f+.45f*rise : rise,rise);
            super.render(m,yaw,partial,pose,buffers,m.echo()?LightTexture.FULL_BRIGHT:Math.max(light,0xB000B0));
        }
        pose.popPose();
        if(t>=44 && t<84) {
            double f=Malakor.ease((t-44)/40);
            relic(pose,buffers,origin.add(0,.56,0).lerp(m.worldOffset(new Vec3(0,2.5,.48)),f)
                    .add(0,Math.sin(f*Math.PI)*1.25,0),t,.48*(1-Malakor.ease((t-73)/11)));
        }
        if(m.action()==RAIN && m.elapsed()>=0) rainHands(m,partial,pose,buffers,boss);
        var mesh=new ArcaneMesh(pose,buffers.getBuffer(RenderType.lightning()));
        if(m.echo()) {
            mesh.circle(UP.scale(.15),1.16,t*.12,32,JADE,.86f);
            mesh.ring(UP.scale(3.67),X,Z,.74,(m.tickCount+partial)*.06,6,.06,0x85FFCC,.88f);
        } else if(t>=Malakor.INTRO){
            MalakorEffects.draw(m,mesh,boss,partial);
            Vec3 floor=origin.add(0,.028,0);
            float opacity=.83f+.12f*Mth.sin((m.tickCount+partial)*.055f);
            for(double radius:new double[]{3.4,6.1,11.55,12.25}){
                mesh.ring(floor,X,Z,radius,0,120,.22,0x08F29E,opacity*.26f);
                mesh.ring(floor,X,Z,radius,0,120,.054,0x69FFCC,opacity);
            }
            mesh.circle(floor,9.86,0,96,JADE,opacity);
            mesh.circle(floor,8.95,0,96,JADE,opacity*.64f);

            for(int i=0;i<24;i++){
                double a=i*Math.PI/12;
                Vec3 ray=new Vec3(Math.cos(a),0,Math.sin(a)),side=ray.cross(UP);
                Vec3 rune=floor.add(ray.scale(9.4));
                mesh.ring(rune,ray,side,.28,0,4,.048,JADE,opacity);
                if(i%2==0) mesh.line(rune.subtract(ray.scale(.41)),rune.add(ray.scale(.41)),UP,.04,JADE,opacity);
                Vec3 start=floor.add(ray.scale(5.24)), tip=start.add(ray.scale(.68));
                mesh.line(start,tip,UP,.055,JADE,opacity);
                mesh.line(tip,start.add(side.scale(.31)),UP,.05,JADE,opacity);
                mesh.line(start.add(ray.scale(.31)),start.subtract(side.scale(.33)),UP,.053,0x98FFDE,opacity);
                if(i%4==0) {
                    mesh.line(tip,floor.add(ray.scale(8.95)),UP,.04,JADE,opacity*.6f);
                    mesh.ring(floor.add(ray.scale(7.6)),ray,side,.57,0,4,.06,JADE,opacity);
                }
            }
        }
        trails.draw(m,getGeoModel(),boss,mesh,partial,rise);
        double shock=impactTime(m,partial);
        if(shock>=0 && shock<10){
            Vec3 at=m.mark().subtract(boss);
            double radius=.34+5.1*(1-Math.pow(1-shock/10,2));
            float alpha=(float)(1-shock/10);
            mesh.ring(at,X,Z,radius,0,72,.54,JADE,.36f*alpha);
            mesh.ring(at,X,Z,radius,0,72,.11,0xCFFFF2,alpha);
            mesh.ring(at,X,Z,radius*.75,0,72,.067,JADE,alpha);
        }
        if(t<37) {
            double f=Math.sin(Math.PI*t/37);
            for(int i=0;i<6;i++) mesh.ring(UP.scale(2),UP,m.worldOffset(X.scale(.36)),f*(2+i*.09),t*.13+i,18,.067,JADE,.65f);
        }
        if(m.ambush()>0 || m.action()==DEFEAT) return;
        if(t>=Malakor.INTRO && m.immune()) {
            mesh.sphere(UP.scale(2),2.25,t*.045,JADE,0x5085EB,.46f);
            for(int i=0;i<12;i++){
                Vec3 a=ArcaneMesh.radial(UP.scale(2),X,Z,2.27,t*.045+i*Math.PI/6);
                mesh.ring(a,UP,a.cross(UP).normalize(),.18,Math.PI/2,4,.05,JADE,.95f);
            }
        }
        if(t>=Malakor.INTRO && !m.immune() && !m.performingPattern()) {
            double charge=(m.echo()?m.clock():m.elapsed())+partial;
            if(m.moveKind()==Malakor.DROP && charge>=0 && charge<24){
                Vec3 z=m.mark().subtract(boss);
                Vec3[] points={z.add(-1.6,0,-1.5),z.add(1.6,0,-1.5),z.add(-1.6,0,1.5),z.add(1.6,0,1.5)};
                mesh.circle(z,2.2,t*.1,48,JADE,.86f);
                for(int i=1;i<4;i++){
                    mesh.line(points[i-1],points[i],UP,.36,JADE,.75f);
                    mesh.line(points[i-1],points[i],UP,.13,0xbaffcd,1);
                }
            }
            if(m.moveKind()==Malakor.SPELL && charge>=0 && charge<18) {
                Vec3 tip=new Vec3(1.75,2.9,1).yRot(-m.getYRot()*Mth.DEG_TO_RAD);
                mesh.sphere(tip,.13+.32*Malakor.ease(charge/17),t*.32,JADE,0xffffff,.81f);
            }
            return;
        }
        for(int s=-1;s<=1;s+=2){
            Vec3 p=m.hand(s,t,boss).subtract(boss);
            double phase=(t-Malakor.INTRO)%Malakor.CYCLE;
            if(t>=Malakor.INTRO && phase<Malakor.PREP){
                double power=Malakor.ease(phase/Malakor.PREP);
                Vec3 right=m.worldOffset(X);
                for(int i=0;i<2;i++) mesh.ring(p,right,UP,1.1-.5*power+i*.13,
                        s*t*.15,8,.045,JADE,(float)power);
                continue;
            }
        }
    }

    private void rainHands(Malakor m,float partial,PoseStack pose,MultiBufferSource buffers,Vec3 boss) {
        var type=RenderType.entityCutoutNoCull(Model.SKIN);
        var vertices=buffers.getBuffer(type);
        var glove=getGeoModel().getBone("right_titan").orElseThrow();
        double time=m.elapsed()+partial;
        // Re-render only the gauntlet subtree. Keep the real wrist matrix for its ribbon.
        boolean tracking=glove.isTrackingMatrices();
        glove.setTrackingMatrices(false);
        try {
            for(int i=0;i<rainCount(m.frenzy());i++) {
                double age=time-rainImpact(m.frenzy(),i);
                float size=(float)((m.frenzy()?1.42*Malakor.ease((age+GIANT_WARNING)/5):Malakor.ease((time-i*.68)/9))*(1-Malakor.ease(age/3)));
                if(size<=0) continue;
                Vec3 point=rainHand(m,boss,rainTarget(m,i),i,time).subtract(boss);
                pose.pushPose();
                pose.translate(point.x,point.y,point.z);
                pose.mulPose(Axis.YP.rotationDegrees(180-m.heading()));
                pose.mulPose(Axis.XP.rotationDegrees((float)(130+50*Malakor.ease((age+FALL)/FALL))));
                pose.scale(size,size,size);
                pose.translate((glove.getPosX()-glove.getPivotX())/16.,
                        -(glove.getPosY()+glove.getPivotY())/16.,-(glove.getPosZ()+glove.getPivotZ())/16.);
                renderRecursively(pose,m,glove,type,buffers,vertices,true,partial,LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY,-1);
                pose.popPose();
            }
        } finally { glove.setTrackingMatrices(tracking); }
    }

    private static void fissure(PoseStack stack,MultiBufferSource buffers,Vec3 base,double age) {
        fissure(stack,buffers,base,age,null);
    }
    private static void fissure(PoseStack stack,MultiBufferSource buffers,Vec3 base,double age,Vec3 axis) {
        if(age<=0 || age>=17) return;
        double width=sample(GATE,age);
        Vec3 mid=base.add(0,2,0);
        Vec3 view=
                new Vec3(Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector());
        Vec3 right=axis==null?view.cross(UP).normalize():axis;
        var dark=new ArcaneMesh(stack,buffers.getBuffer(RenderType.debugQuads()));
        Vec3[] a=new Vec3[17],b=new Vec3[17];
        for(int i=0;i<=16;i++){
            double y=i/8.-1, span=width*(1-y*y)*(1.52+.18*Math.sin(i*8+age*.5));
            Vec3 line=mid.add(0,y*2.9,0).add(right.scale(width*.13*Math.sin(i*4)));
            a[i]=line.subtract(right.scale(span));
            b[i]=line.add(right.scale(span));
            if(i>0){
                dark.quad(a[i-1],b[i-1],b[i],a[i],0x080516,1);
                dark.quad(a[i],b[i],b[i-1],a[i-1],0x080516,1);
            }
        }
        var glow=new ArcaneMesh(stack,buffers.getBuffer(RenderType.lightning()));
        double burst=Math.max(0,1-Math.abs(age-5)/1.6);
        if(burst>0) glow.line(mid.subtract(UP.scale(2.7)),mid.add(UP.scale(2.7)),view,.48*burst,0xd8ffef,(float)burst);
        for(int i=1;i<=16;i++)for(var edge:new Vec3[][]{a,b}){
            glow.line(edge[i-1],edge[i],view,.12*width,JADE,.95f);
            if(axis!=null){
                glow.line(edge[i-1],edge[i],view,.34*width,JADE,.32f);
                glow.line(edge[i-1],edge[i],view,.046*width,0xE4FFF3,1);
            }
        }
    }

    private final MalakorTrails trails=new MalakorTrails();

    private static double impactTime(Malakor m,float partial) {
        if(m.moveKind()!=Malakor.DROP || m.ambush()!=0) return -1;
        return (m.age()-Malakor.INTRO)%Malakor.CYCLE-Malakor.HANDS-2*Malakor.STEP-Malakor.TRAVEL-24+partial;
    }
    public static Vec3 shake(Entity viewer,float partial) {
        if(!inVoid() || viewer!=Minecraft.getInstance().player) return Vec3.ZERO;
        for(var boss:viewer.level().getEntitiesOfClass(Malakor.class,viewer.getBoundingBox().inflate(34),
                b->b.owner()==viewer.getId() && b.moveKind()==Malakor.DROP)){
            double t=impactTime(boss,partial);
            if(t<0 || t>=8) continue;
            double power=Math.pow(1-t/8,2)*Math.max(0,1-viewer.distanceToSqr(boss.mark())/144);
            return new Vec3(.54*Math.sin(t*2.6),.89*Math.sin(t*2.1),0).scale(power);
        }
        return Vec3.ZERO;
    }

    private static final class Model extends GeoModel<Malakor> {
        private final java.util.WeakHashMap<Malakor,ArmPose> arms=new java.util.WeakHashMap<>();
        private static final class ArmPose {
            final float[] angles=new float[6];
            double last=-100;
            float axis(int i,float radians,float low,float high,float mix){
                float target=Mth.clamp(Mth.wrapDegrees(radians*Mth.RAD_TO_DEG),low,high);
                float delta=Mth.wrapDegrees(target-angles[i]);
                // Keep the joint inside its anatomical range even at the +/-180 seam.
                if(angles[i]+delta<low-.01f || angles[i]+delta>high+.01f) delta=target-angles[i];
                angles[i]=Mth.clamp(angles[i]+mix*delta,low,high);
                return angles[i]*Mth.DEG_TO_RAD;
            }
            void apply(double now,software.bernie.geckolib.cache.object.GeoBone arm,
                       software.bernie.geckolib.cache.object.GeoBone staff){
                double dt=now-last;
                float mix=dt<0 || dt>5?1:(float)(1-Math.exp(-1.2*dt));
                last=now;
                arm.setRotX(axis(0,arm.getRotX(),-48,133,mix));
                arm.setRotY(axis(1,arm.getRotY(),-46,46,mix));
                arm.setRotZ(axis(2,arm.getRotZ(),-62,62,mix));
                staff.setRotX(axis(3,staff.getRotX(),-79,55,mix));
                staff.setRotY(axis(4,staff.getRotY(),-35,35,mix));
                staff.setRotZ(axis(5,staff.getRotZ(),-56,56,mix));
            }
        }
        private static final ResourceLocation GEO=ArcaneGrimoires.id("geo/malakor.geo.json"),
                SKIN=ArcaneGrimoires.id("textures/entity/malakor.png"), CLIP=ArcaneGrimoires.id("animations/malakor.animation.json");
        public ResourceLocation getModelResource(Malakor e){return GEO;}
        public ResourceLocation getTextureResource(Malakor e){return SKIN;}
        public ResourceLocation getAnimationResource(Malakor e){return CLIP;}
        @Override public void setCustomAnimations(Malakor m,long id,AnimationState<Malakor> state) {
            double t=MalakorIntro.time(m,state.getPartialTick());
            for(String anchor:MalakorTrails.ANCHORS) getBone(anchor).orElseThrow().setTrackingMatrices(true);
            Vec3 boss=m.getPosition(state.getPartialTick());
            double u=(t-Malakor.INTRO)%Malakor.CYCLE-Malakor.PREP;

            double lift=t<Malakor.INTRO?0:sample(ARM,u+Malakor.PREP);
            int tick=Math.max(0,m.age()-Malakor.INTRO)%Malakor.CYCLE;
            boolean airborne=m.action()==PATTERN || m.action()==Malakor.DROP;
            float ascent=airborne?Malakor.altitude(tick,state.getPartialTick()):0;
            float lean=airborne?Malakor.altitude(tick,1)-Malakor.altitude(tick,-1):0;
            var torso=getBone("torso").orElseThrow();
            var cloak=getBone("robe").orElseThrow();
            var staff=getBone("staff").orElseThrow();
            var arm=getBone("right_arm").orElseThrow();
            // Only the cast clip keys X. Never accumulate procedural roll on a shared GeckoLib bone.
            arm.setRotZ(0); arm.setRotY(0);
            staff.setRotZ(0); staff.setRotY(0);
            if(t<45){arm.setRotX(0); staff.setRotX(0);}
            double phase=(u-Malakor.SWEEP)%Malakor.STEP, elapsed=phase-Malakor.TRAVEL;
            double breathTime=m.tickCount+state.getPartialTick();
            float sway=sample(BREATH,breathTime%52), lag=sample(BREATH,(breathTime+45)%52);
            float portal=u>=Malakor.SWEEP?sample(RIFT,phase):0;
            double hookTime=m.ambush()+state.getPartialTick()-Malakor.WARNING;
            float wind=sample(WINDUP,hookTime), hook=sample(HOOK,hookTime);
            float stagger=m.evaded()?sample(RECOIL,hookTime-Malakor.DODGE_TICKS):0;
            if(m.ambush()>0){
                double travel=m.ambush()+state.getPartialTick()-(m.ambush()>=m.returnTick()?m.returnTick():0);
                portal=sample(RIFT,m.gateTime(travel));

            }
            float cast=u>=Malakor.SWEEP && m.moveKind()==Malakor.SPELL?sample(CAST,elapsed):0;
            float strike=(float)lift+cast+(u>=Malakor.SWEEP?.98f*ascent:0);
            float punch=u>=Malakor.SWEEP && m.moveKind()==Malakor.PUNCH?sample(PUNCH,elapsed):0;
            float drive=sample(DRIVE,u);
            float nod=u>=Malakor.SWEEP && m.moveKind()!=Malakor.DROP ? sample(NOD,elapsed):0;
            double motionTime=(m.echo()?m.clock():m.elapsed())+state.getPartialTick();
            if(m.action()==CUTS) motionTime=cutPose(motionTime);
            boolean aligning=m.echo() && m.moveKind()<0;
            float flourish=m.action()==COLOSSAL_X?MalakorSweep.raise(motionTime):
                    m.action()==RAIN?sample(FAN,motionTime):m.action()==CUTS?sample(CUT_CAST,motionTime):
                    aligning?sample(CHORUS,motionTime):0;
            float sweep=m.action()==CUTS?sample(CUT_SWING,motionTime):0;
            strike+=flourish;
            if(m.action()==MalakorMoves.FURY) strike+=1.42f*sample(MalakorMotion.FURY,m.clock()+state.getPartialTick());
            if(m.action()==COPIES) strike+=.74f+.09f*sway+.68f*(1-(float)Malakor.ease(m.clock()/9.));
            if(m.action()==DESCENT) strike+=.74f*sample(DESCEND,m.clock()+state.getPartialTick());
            float tear=t<Malakor.INTRO?sample(TEAR,t):0;
            if(t>=72 && t<Malakor.INTRO){
                float f=(float)Malakor.ease((t-72)/18);
                arm.setRotX(Mth.rotLerp(f,arm.getRotX()*Mth.RAD_TO_DEG,1.48f*tear*Mth.RAD_TO_DEG)*Mth.DEG_TO_RAD);
                staff.setRotX(Mth.rotLerp(f,staff.getRotX()*Mth.RAD_TO_DEG,-.78f*tear*Mth.RAD_TO_DEG)*Mth.DEG_TO_RAD);
                torso.setRotX(Mth.lerp(f,torso.getRotX(),-.17f*tear));
                getBone("left_arm").orElseThrow().setRotX(.92f*tear);
                cloak.setRotX(-.26f*tear);
            }
            if(t>=Malakor.INTRO){
                torso.setRotX(-.14f*strike+.32f*portal+.045f*sway+.95f*lean-.2f*punch);
                torso.setRotZ(.06f*lag+.18f*portal);
                torso.setRotY(.35f*portal-.18f*cast+.26f*punch+.36f*drive);
                cloak.setRotX(-.13f*lag-.45f*portal-.9f*lean-.13f*ascent-.18f*sample(DRIVE,u-3));
                cloak.setRotZ(-.08f*sway+.13f*ascent*Mth.sin((float)t*.24f));
                arm.setRotX(.98f*strike+.12f*sway-.38f*portal);
                staff.setRotX(-.52f*strike+.11f*lag-.37f*nod);
                staff.setRotZ(.07f*sway+.25f*sample(DRIVE,u-2));
                var hood=getBone("hood").orElseThrow();
                hood.setRotX(hood.getRotX()+.13f*portal-.09f*strike+.33f*nod);
                hood.setRotY(hood.getRotY()-.22f*drive);
            }
            if(m.ambush()>0){
                torso.setRotX(torso.getRotX()+.28f*wind-.55f*hook-.62f*stagger);
                torso.setRotZ(torso.getRotZ()-.24f*stagger);
                arm.setRotX(arm.getRotX()+.56f*wind-.38f*stagger);
                staff.setRotZ(staff.getRotZ()-.43f*wind+.6f*stagger);
                cloak.setRotX(cloak.getRotX()+.25f*hook+.21f*stagger);
                var hood=getBone("hood").orElseThrow();
                hood.setRotX(hood.getRotX()+.17f*wind-.26f*stagger);
            }
            if(t>=Malakor.INTRO) {
                double flight=u-Malakor.SWEEP;
                Vec3 travel=Vec3.ZERO;
                double since=0;
                if(m.ambush()>0) {
                    boolean back=m.ambush()>=m.returnTick();
                    since=m.gateTime(m.ambush()+state.getPartialTick()-(back?m.returnTick():0));
                    travel=m.mark().subtract(m.entryPoint()).scale(back?-1:1);
                } else if(m.usesRift()) {
                    since=m.gateTime(m.clock()+state.getPartialTick());
                    travel=m.exitPoint().subtract(m.entryPoint());
                }
                float yaw=Mth.rotLerp(state.getPartialTick(),m.yBodyRotO,m.yBodyRot);
                var dir=travel.multiply(1,0,1).normalize().yRot(yaw*Mth.DEG_TO_RAD);
                float bank=sample(BANK,since), drift=sample(DRIFT,since);
                float roll=(float)dir.x*bank, pitch=(float)dir.z*bank;
                torso.setRotZ(torso.getRotZ()+.43f*roll+.095f*drive);
                torso.setRotX(torso.getRotX()-.36f*pitch);
                var hood=getBone("hood").orElseThrow();
                hood.setRotZ(hood.getRotZ()-.16f*roll);
                hood.setRotX(hood.getRotX()+.12f*pitch);
                cloak.setRotZ(cloak.getRotZ()+.32f*(float)dir.x*drift);
                cloak.setRotX(cloak.getRotX()-.31f*(float)dir.z*drift);
                for(int sign:new int[]{-1,1}) {
                    var leg=getBone(sign>0?"right_wisp":"left_wisp").orElseThrow();
                    float drag=sample(DRIFT,since-2-sign);
                    leg.setRotZ(.45f*(float)dir.x*drag+sign*.09f*sway);
                    leg.setRotX(-.43f*(float)dir.z*drag+.12f*lag+sign*.1f*ascent);
                }
            }
            if(flourish!=0 || sweep!=0){
                torso.setRotY(torso.getRotY()+.64f*sweep);
                torso.setRotZ(torso.getRotZ()-.19f*sweep);
                cloak.setRotX(cloak.getRotX()-.28f*flourish);
                cloak.setRotZ(cloak.getRotZ()+.25f*sweep);
                arm.setRotZ(arm.getRotZ()-.34f*flourish+.45f*sweep);
                staff.setRotZ(staff.getRotZ()+.26f*flourish-.42f*sweep);
                getBone("left_arm").orElseThrow().setRotX(.93f*flourish);
            }
            double frame=m.clock()+state.getPartialTick();
            float roar=m.action()==MalakorMoves.FURY?sample(ROAR,frame):0;
            float collapse=m.action()==DEFEAT?sample(COLLAPSE,frame):0;
            if(m.cinematic()){
                var hood=getBone("hood").orElseThrow();
                torso.setRotX(torso.getRotX()+.48f*roar-.65f*collapse);
                torso.setRotZ(torso.getRotZ()+.19f*collapse);
                hood.setRotX(hood.getRotX()+.56f*roar-.54f*collapse);
                arm.setRotX(arm.getRotX()+.81f*roar-.3f*collapse);
                arm.setRotZ(-.44f*roar+.32f*collapse);
                getBone("left_arm").orElseThrow().setRotZ(.96f*roar-.17f*collapse);
                staff.setRotZ(staff.getRotZ()-.28f*roar+.76f*collapse);
                cloak.setRotX(cloak.getRotX()-.33f*roar);
            }
            arms.computeIfAbsent(m,k->new ArmPose()).apply(breathTime,arm,staff);
            for(int s=-1;s<=1;s+=2) {
                String prefix=s>0?"right_":"left_";
                var bone=getBone(prefix+"titan").orElseThrow();
                Vec3 rest=new Vec3(s*1.68,3.78,.26);
                float size=m.action()==COLOSSAL_X?MalakorSweep.scale(motionTime):1;
                bone.updateScale(size,size,size);
                if(m.action()==COLOSSAL_X && motionTime>=0){
                    Vec3 anchor=boss.subtract(m.center()).yRot(m.heading()*Mth.DEG_TO_RAD).add(rest);
                    Vec3 delta=MalakorSweep.path(s,motionTime,anchor).subtract(anchor);
                    float f=MalakorSweep.extension(motionTime);
                    bone.updatePosition((float)delta.x*16,(float)delta.y*16,(float)-delta.z*16);
                    bone.setRotX(-1.57f*f);
                    bone.setRotY(MalakorSweep.yaw(s,motionTime));
                    bone.setRotZ(s*.32f*f);
                    for(int i=0;i<4;i++){
                        var finger=getBone(prefix+"finger"+i).orElseThrow();
                        finger.setRotX(Mth.lerp(f,finger.getRotX(),1.16f));
                    }
                    continue;
                }
                if(m.cinematic() || m.echo() && m.moveKind()==Malakor.PUNCH){
                    Vec3 offset;
                    float curl;
                    if(m.echo()){
                        double windup=frame-(s<0?12:0);
                        float f=sample(ECHO_STRIKE,windup);
                        float facing=Mth.rotLerp(state.getPartialTick(),m.yBodyRotO,m.yBodyRot);
                        Vec3 goal=m.mark().subtract(boss).yRot(facing*Mth.DEG_TO_RAD);
                        offset=echoOffset(goal,s,windup);
                        curl=(float)(Malakor.ease(windup/7)*(1-Malakor.ease((windup-14)/9)));
                        bone.setRotX(-1.69f*curl);
                        bone.setRotY((float)Math.atan2(goal.x,goal.z)*f);
                        bone.setRotZ(s*.4f*f);
                    } else {
                        float liftHands=m.action()==DEFEAT?0:sample(GUARD_LIFT,frame);
                        float fall=m.action()==DEFEAT?sample(FALL_HAND,frame-(s<0?4:0)):0;
                        offset=new Vec3(s*(.55*liftHands+.58*fall),1.26*liftHands+fall*(m.center().y+.59-boss.y-rest.y),.54*fall);
                        curl=liftHands;
                        bone.setRotX(-1.85f*liftHands+1.37f*fall);
                        bone.setRotY(-s*.49f*liftHands);
                        bone.setRotZ(s*(.63f*liftHands+.72f*fall));
                    }
                    bone.updatePosition((float)offset.x*16,(float)offset.y*16,(float)-offset.z*16);
                    for(int i=0;i<4;i++) getBone(prefix+"finger"+i).orElseThrow().setRotX(curl*1.11f);
                    continue;
                }
                if(m.ambush()>0){
                    // Pull both fists low and wide, then converge under the chin and follow through.
                    Vec3 goal=m.hookTarget().add(0,1.18,0).subtract(boss)
                            .yRot(Mth.rotLerp(state.getPartialTick(),m.yBodyRotO,m.yBodyRot)*Mth.DEG_TO_RAD);
                    Vec3 cocked=new Vec3(s*.65,-2.9,.55).scale(wind*(1-hook));
                    Vec3 delta=goal.add(s*.42,0,0).subtract(rest).scale(hook).add(cocked)
                            .add(0,6*Math.max(0,hook-1)-1.9*stagger,0);
                    float curl=Math.min(1,wind+hook);
                    bone.setPosX((float)(16*delta.x+s*portal*9));
                    bone.setPosY((float)(16*delta.y+s*lag*1.8*(1-curl)));
                    bone.setPosZ((float)(-16*delta.z+portal*5));
                    bone.setRotX(.32f*portal-2.28f*wind*(1-hook)-1.15f*hook+.4f*stagger);
                    bone.setRotY(s*(.24f*portal-.9f*hook));
                    bone.setRotZ(s*(.08f*lag+.82f*curl));
                    for(int i=0;i<4;i++) getBone(prefix+"finger"+i).orElseThrow().setRotX(curl*1.15f);
                    continue;
                }
                Vec3 off=m.hand(s,t,boss).subtract(boss).yRot(m.heading()*Mth.DEG_TO_RAD).subtract(rest);
                // GeckoLib negates local X before the renderer turns the model 180 degrees.
                if(t>=Malakor.INTRO && !m.immune() && !m.performingPattern()){
                    bone.setRotX(portal*.32f);
                    bone.setRotY(s*.24f*portal);
                    bone.setRotZ(.08f*s*lag);
                    float curl=0;
                    Vec3 delta=Vec3.ZERO;
                    if(s==1 && elapsed>=0 && (m.moveKind()==Malakor.PUNCH || m.moveKind()==Malakor.DROP)){
                        Vec3 goal=m.mark().subtract(boss).yRot(Mth.rotLerp(state.getPartialTick(),m.yBodyRotO,m.yBodyRot)*Mth.DEG_TO_RAD);
                        if(m.moveKind()==Malakor.DROP){
                            float up=sample(RISE,elapsed), down=sample(SLAM,elapsed-20);
                            double back=Malakor.ease((elapsed-25)/9);
                            delta=goal.add(0,8.2-7.35*down,0).subtract(rest).scale(up*(1-back));
                            curl=(float)(up*(1-back));
                            bone.setRotX(-3.1f*curl);
                        }else{
                            delta=goal.add(0,1,0).subtract(rest).scale(sample(PUNCH,elapsed));
                            curl=(float)(Malakor.ease(elapsed/6)*(1-Malakor.ease((elapsed-12)/11)));
                            bone.setRotY((float)Math.atan2(goal.x,goal.z)*curl);
                            bone.setRotX(-1.74f*curl);
                        }
                        for(int i=0;i<4;i++)getBone(prefix+"finger"+i).orElseThrow().setRotX(curl*1.15f);
                    }
                    if(m.action()==CUTS || m.action()==RAIN || aligning){
                        delta=m.action()==CUTS?new Vec3(s*.86*flourish+1.2*sweep,-1.88*flourish,1.12*flourish):
                                new Vec3(s*.68,1.05,.52).scale(flourish);
                        bone.setRotX(bone.getRotX()-1.83f*flourish);
                        bone.setRotY(bone.getRotY()+.66f*sweep);
                        bone.setRotZ(bone.getRotZ()+s*.4f*flourish);
                    }
                    bone.setPosX((float)(delta.x*16+s*portal*9));
                    bone.setPosY((float)(delta.y*16+s*lag*1.8*(1-curl)));
                    bone.setPosZ((float)(-delta.z*16+portal*5));
                    continue;
                }
                if(t>=72 && t<Malakor.INTRO){
                    bone.setRotX(-.95f*tear);
                    bone.setRotY(-s*.52f*tear);
                    off=off.add(s*.62*tear,.84*tear,.3*tear);
                    Entity player=m.level().getEntity(m.owner());
                    if(player!=null && t>=84){
                        double reach=Malakor.ease((t-84)/12), grip=Malakor.ease((t-92)/5);
                        Vec3 feet=carried(m,player.getPosition(state.getPartialTick()),t);
                        Vec3 local=feet.subtract(boss).yRot(m.heading()*Mth.DEG_TO_RAD);
                        Vec3 palm=local.add(s*(1.57-.82*grip),1.08,-.07);
                        off=off.lerp(palm.subtract(rest),reach);
                        bone.setRotX((float)Mth.lerp(reach,-.95*tear,-1.33));
                        bone.setRotY((float)Mth.lerp(reach,-s*.52*tear,-s*1.42));
                        bone.setRotZ((float)(s*.43*grip));
                    }
                }
                bone.setPosX((float)(off.x*16));
                bone.setPosY((float)(off.y*16));
                bone.setPosZ((float)(-off.z*16));
                if(t>=Malakor.INTRO){
                    // Rotate the fist around its palm, using a centered tangent through corners.
                    double turn=Malakor.ease((u+24)/22)*(1-Malakor.ease((u-107)/9));
                    double sample=Math.max(14,u);
                    double tangentTime=t-u+sample;
                    Vec3 dir=m.hand(s,tangentTime+3,boss).subtract(m.hand(s,tangentTime-3,boss))
                            .yRot(m.heading()*Mth.DEG_TO_RAD);
                    // The hand points straight backwards during the diagonal cross.
                    // Blend angles by shortest arc at the seam, not through a full revolution.
                    double yaw=Math.atan2(dir.x,dir.z);
                    if(sample>=45 && sample<66 && yaw*s>0) yaw-=s*Math.PI*2;
                    bone.setRotY((float)(turn*yaw));
                    bone.setRotX((float)(-turn*Math.atan2(dir.horizontalDistance(),dir.y)));
                    bone.setRotZ(0);
                }
                double fist=t<Malakor.INTRO?Malakor.ease((t-14)/8)*(1-Malakor.ease((t-32)/12))
                        :Malakor.ease((u+24)/24)*(1-Malakor.ease((u-101)/15));
                if(t<Malakor.INTRO) fist+=.85*Malakor.ease((t-92)/5);
                for(int i=0;i<4;i++){
                    var finger=getBone(prefix+"finger"+i).orElseThrow();
                    finger.setRotX(Mth.lerp((float)fist,finger.getRotX(),1.03f));
                }
            }
        }
    }
}
