package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.client.model.WaterBubbleModel;
import com.arcanegrimoires.magic.BubblePrison;
import com.arcanegrimoires.net.ArcaneVisuals.BubbleCue;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Six converging models, one body capsule, and two continuous satellite-to-head transfers. */
record BubblePrisonView(BubbleCue cue,int received) {
    private static final ResourceLocation TEXTURE=ResourceLocation.fromNamespaceAndPath("arcane_grimoires","textures/entity/water_bubble.png");
    private static final RenderType MATERIAL=RenderType.entityTranslucent(TEXTURE);
    private static final Vec3 UP=new Vec3(0,1,0),X=new Vec3(1,0,0);
    private static final int AQUA=0x55C9F1,FOAM=0xDDF7FF;
    private static WaterBubbleModel<Entity> model;
    private static EntityModelSet modelSet;
    static final int LAUNCH_COUNT=6;
    static final int TRANSFER=6;

    static void register(){EntityModelLayerRegistry.registerModelLayer(WaterBubbleModel.LAYER_LOCATION,WaterBubbleModel::createBodyLayer);}
    private static void bake(){
        var set=Minecraft.getInstance().getEntityModels();
        if(model!=null&&set==modelSet)return;
        modelSet=set;model=new WaterBubbleModel<>(set.bakeLayer(WaterBubbleModel.LAYER_LOCATION));
    }
    float age(int tick,float partial){return cue.age()+tick-received+partial;}
    boolean finished(int tick){return age(tick,0)>=BubblePrison.END+3;}
    boolean suspended(int tick){float a=age(tick,0);return a>=BubblePrison.LAUNCH&&a<BubblePrison.FIRST_HEAD;}
    static float bodyScale(float width,float height){return Math.max(width,height)*1.35F;}
    static float headScale(float width){return Math.max(.55F,Math.min(1.6F,width*.79F));}

    void render(PoseStack stack,MultiBufferSource buffers,ArcaneMesh mesh,Entity target,Vec3 eye,int tick,float partial){
        float t=age(tick,partial);
        if(t<0||t>=BubblePrison.END||target!=null&&!target.isAlive())return;
        Vec3 center=cue.center(),head=cue.head();
        float width=cue.width(),height=cue.height();
        if(target!=null){
            Vec3 feet=target.getPosition(partial);width=target.getBbWidth();height=target.getBbHeight();
            center=feet.add(0,height*.5,0);head=feet.add(0,target.getEyeHeight(),0);
        }
        if(center.distanceToSqr(eye)>80*80&&cue.origin().distanceToSqr(eye)>80*80)return;
        if(t<BubblePrison.LAUNCH){
            launch(stack,buffers,mesh,center,t,eye);
            return;
        }
        float body=bodyScale(width,height),sat=headScale(width);
        if(t<BubblePrison.FIRST_HEAD){
            float growth=.27F+.73F*ProceduralPlayerPose.outCubic((t-BubblePrison.LAUNCH)/5F);
            draw(stack,buffers,center,body*growth,t,1);
            for(int lane=0;lane<2;lane++)draw(stack,buffers,satellite(center,head,body,sat,t,lane),sat,t+lane*17,1);
        }else if(t<BubblePrison.SECOND_HEAD){
            Vec3 start=satellite(center,head,body,sat,BubblePrison.FIRST_HEAD,0);
            float f=ProceduralPlayerPose.inOutSine((t-BubblePrison.FIRST_HEAD)/TRANSFER);
            Vec3 first=start.lerp(head,f).add(0,.35*Math.sin(Math.PI*f),0);
            draw(stack,buffers,first,sat,t,1);
            draw(stack,buffers,satellite(center,head,body,sat,t,1),sat,t+17,1);
        }else{
            Vec3 start=satellite(center,head,body,sat,BubblePrison.SECOND_HEAD,1);
            float f=ProceduralPlayerPose.inOutSine((t-BubblePrison.SECOND_HEAD)/TRANSFER);
            draw(stack,buffers,start.lerp(head,f).add(0,.32*Math.sin(Math.PI*f),0),sat,t+17,1);
        }
    }

    private void launch(PoseStack stack,MultiBufferSource buffers,ArcaneMesh m,Vec3 target,float t,Vec3 eye){
        Vec3 direction=cue.facing().normalize(),side=direction.cross(UP).normalize();
        if(side.lengthSqr()<.01)side=X;
        Vec3 up=side.cross(direction).normalize();
        float open=ProceduralPlayerPose.outCubic(t/2F)*(1-ProceduralPlayerPose.inOutSine((t-5)/3F));
        RunicSeal.draw(m,Grimoires.get("abyssal_tides"),cue.origin(),side,up,.77*open,t*5,open*.9F);
        float p=ProceduralPlayerPose.inOutSine(t/BubblePrison.LAUNCH);
        for(int lane=0;lane<LAUNCH_COUNT;lane++){
            Vec3 point=launchPoint(cue.origin(),target,side,up,p,lane);
            draw(stack,buffers,point,.30F*(.55F+.45F*ProceduralPlayerPose.outCubic(t/2)),t+lane*7,1);
            Vec3 prev=launchPoint(cue.origin(),target,side,up,Math.max(0,p-.13F),lane);
            Vec3 normal=eye.subtract(point).normalize();
            m.line(prev,point,normal,.075,AQUA,.35F);
            m.line(prev,point,normal,.025,FOAM,.7F);
        }
    }

    static Vec3 launchPoint(Vec3 origin,Vec3 target,Vec3 side,Vec3 up,float p,int lane){
        double a=lane*Math.PI*2/LAUNCH_COUNT+p*2.3;
        double r=(.52+1.12*Math.sin(Math.PI*p))*(1-p);
        return origin.lerp(target,p).add(side.scale(Math.cos(a)*r)).add(up.scale(Math.sin(a)*r));
    }

    static Vec3 satellite(Vec3 center,Vec3 head,float body,float sat,float t,int lane){
        double a=(t-BubblePrison.LAUNCH)*.105+lane*Math.PI+.32;
        float small=ProceduralPlayerPose.inOutSine((t-BubblePrison.FIRST_HEAD)/10F);
        double radius=Mth.lerp(small,body*.72+.55,.89+sat*.50);
        Vec3 anchor=center.lerp(head,small*.56);
        double y=Mth.lerp(small,body*.24,.25)*Math.sin(a*.83+lane);
        return anchor.add(Math.cos(a)*radius,y,Math.sin(a)*radius);
    }

    private static void draw(PoseStack stack,MultiBufferSource buffers,Vec3 center,float scale,float age,float opacity){
        if(scale<=0||opacity<=0)return;
        bake();
        stack.pushPose();
        stack.translate(center.x,center.y,center.z);
        stack.scale(scale,-scale,scale);
        // Blockbench bubble pivot is 12 pixels down; translate it back BEFORE the model render.
        stack.translate(0,-12/16.0,0);
        model.animate(age);
        int argb=(Mth.clamp(Math.round(136*opacity),0,255)<<24)|0xFFFFFF;
        model.renderToBuffer(stack,buffers.getBuffer(MATERIAL),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,argb);
        stack.popPose();
    }
}
