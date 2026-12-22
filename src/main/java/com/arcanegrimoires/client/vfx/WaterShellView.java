package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.model.WaterBubbleModel;
import com.arcanegrimoires.magic.WaterShell;
import com.arcanegrimoires.net.ArcaneVisuals.ShellCue;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Independent visual lease for the complete protective bubble or personal/ally helmet. */
record WaterShellView(ShellCue cue,int received){
    static final float BODY_WIDTH=1.45F,BODY_HEIGHT=1.6F,HEAD_SCALE=.62F;
    static final int BODY_COLOR=0x587DD3FC,HEAD_COLOR=0x45A5F3FC;
    private static final ResourceLocation TEXTURE=ResourceLocation.fromNamespaceAndPath("arcane_grimoires","textures/entity/water_bubble.png");
    private static final RenderType MATERIAL=RenderType.entityTranslucent(TEXTURE);
    private static WaterBubbleModel<Entity> model;
    private static EntityModelSet models;
    private static void prepare(){
        var current=Minecraft.getInstance().getEntityModels();
        if(model!=null&&current==models)return;
        models=current;model=new WaterBubbleModel<>(current.bakeLayer(WaterBubbleModel.LAYER_LOCATION));
    }
    float age(int tick,float partial){return cue.age()+tick-received+partial;}
    boolean expired(int tick){return cue.mode()==WaterShell.BODY&&age(tick,0)>=WaterShell.BODY_TICKS+2||tick-received>62;}
    boolean head(){return cue.mode()!=WaterShell.BODY;}
    boolean visible(int tick,float partial){
        float age=age(tick,partial);
        return age>=0&&!expired(tick)&&(head()||age<WaterShell.BODY_TICKS);
    }
    boolean transferring(int tick,float partial){return cue.mode()==WaterShell.ALLY&&age(tick,partial)<WaterShell.TRANSFER_TICKS;}
    static boolean firstPerson(Entity target){
        var mc=Minecraft.getInstance();
        return mc.getCameraEntity()==target&&mc.options.getCameraType().isFirstPerson();
    }
    static void centerHead(PoseStack stack,ModelPart head){
        head.translateAndRotate(stack);
        // The vanilla head extends from -8 to 0 model pixels relative to its neck pivot.
        stack.translate(0,-4/16.0,0);
    }
    static Vec3 headCenter(PoseStack stack,ModelPart head,Vec3 camera){
        stack.pushPose();centerHead(stack,head);
        var center=stack.last().pose().transformPosition(new Vector3f());
        stack.popPose();
        return camera.add(center.x,center.y,center.z);
    }
    private static float opening(float age){return .72F+.28F*ProceduralPlayerPose.outCubic(age/4);}
    static Vec3 transfer(Vec3 origin,Vec3 center,float age){
        float t=ProceduralPlayerPose.outCubic(age/WaterShell.TRANSFER_TICKS);
        return origin.lerp(center,t).add(0,.4*Math.sin(Math.PI*t),0);
    }
    void render(PoseStack stack,MultiBufferSource buffers,ArcaneMesh mesh,Entity target,Vec3 eye,Vec3 animatedHead,int tick,float partial){
        // Do not submit ANY translucent enclosure surrounding the first-person camera.
        if(target==null||!target.isAlive()||firstPerson(target)||!visible(tick,partial))return;
        float age=age(tick,partial);
        boolean flying=transferring(tick,partial);
        // Once attached, the player render layer draws the helmet using the actual head bone.
        if(head()&&!flying)return;
        Vec3 center=head()?(animatedHead!=null?animatedHead:target.getEyePosition(partial)):target.getPosition(partial).add(0,target.getBbHeight()*.51,0);
        if(center.distanceToSqr(eye)>72*72)return;
        float opening=opening(age);
        if(flying){
            var point=transfer(cue.origin(),center,age);
            draw(stack,buffers,point,HEAD_SCALE*opening,HEAD_SCALE*opening,age,HEAD_COLOR);
            Vec3 tail=transfer(cue.origin(),center,Math.max(0,age-1.5F));
            mesh.line(tail,point,eye.subtract(point).normalize(),.055,0xA5F3FC,.55F);
            return;
        }
        draw(stack,buffers,center,BODY_WIDTH*opening,BODY_HEIGHT*opening,age,BODY_COLOR);
        healingMotes(mesh,center,eye,age);
    }
    void renderHead(PoseStack stack,MultiBufferSource buffers,AbstractClientPlayer target,ModelPart head,int tick,float partial){
        if(!head()||!target.isAlive()||target.isSpectator()||firstPerson(target)||!visible(tick,partial)||transferring(tick,partial))return;
        float age=age(tick,partial),scale=HEAD_SCALE*opening(age);
        stack.pushPose();centerHead(stack,head);
        // PlayerRenderer already supplies the model-space Y inversion and swimming/root pose.
        stack.scale(scale,scale,scale);
        drawCentered(stack,buffers,age,HEAD_COLOR);
        stack.popPose();
    }
    private static void draw(PoseStack stack,MultiBufferSource buffers,Vec3 at,float width,float height,float age,int color){
        stack.pushPose();stack.translate(at.x,at.y,at.z);
        stack.scale(width,-height,width);
        drawCentered(stack,buffers,age,color);
        stack.popPose();
    }
    private static void drawCentered(PoseStack stack,MultiBufferSource buffers,float age,int color){
        prepare();
        stack.translate(0,-12/16.0,0); // cancel WaterBubbleModel's exported pivot
        model.animate(age);
        model.renderToBuffer(stack,buffers.getBuffer(MATERIAL),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,color);
    }
    private static void healingMotes(ArcaneMesh mesh,Vec3 center,Vec3 eye,float age){
        for(int i=0;i<9;i++){
            double t=(age*.023+i/9.0)%1,a=age*.14+i*2.399963;
            Vec3 p=center.add(Math.cos(a)*(.89+.10*Math.sin(Math.PI*t)),(t-.5)*2.02,Math.sin(a)*(.89+.10*Math.sin(Math.PI*t)));
            Vec3 normal=eye.subtract(p).normalize(),side=LeviathanBiteView.side(normal),up=normal.cross(side).normalize();
            float alpha=(float)Math.sin(Math.PI*t)*.52F;
            mesh.glowDisc(p,side,up,.055,0x7DD3FC,alpha*.5F);
            mesh.glowDisc(p,side,up,.018,0xE0F2FE,alpha);
        }
    }
}
