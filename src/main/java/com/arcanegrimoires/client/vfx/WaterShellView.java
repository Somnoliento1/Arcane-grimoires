package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.WaterShell;
import com.arcanegrimoires.net.ArcaneVisuals.ShellCue;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import static com.arcanegrimoires.client.vfx.AbyssWater.*;

/** The protective bubble or the helmet of oxygen, for oneself or for an ally. */
record WaterShellView(ShellCue cue,int received){
    static final double HEAD_SIZE=.47;
    private static final int POP=8;
    private static final Look FILM=WATER.tint(0x1C8FBC,0xA6F4FF).dense(.16,.88).tile(4,2).flow(.010,-.016).lit(.62);
    float age(int tick,float partial){return cue.age()+tick-received+partial;}
    boolean expired(int tick){return cue.mode()==WaterShell.BODY&&age(tick,0)>=WaterShell.BODY_TICKS+POP||tick-received>62;}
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
    static Vec3 transfer(Vec3 origin,Vec3 center,float age){
        float t=ProceduralPlayerPose.outCubic(age/WaterShell.TRANSFER_TICKS);
        return origin.lerp(center,t).add(0,.4*Math.sin(Math.PI*t),0);
    }
    /** What is left of it once it ends, or null where nobody could see it. */
    BubblePopView burst(Entity target,Vec3 animatedHead,int tick){
        if(target==null||firstPerson(target)||transferring(tick,0))return null;
        if(head())return new BubblePopView(animatedHead!=null?animatedHead:target.getEyePosition(),HEAD_SIZE,HEAD_SIZE,cue.target(),tick);
        double tall=tall(target.getBbHeight());
        return new BubblePopView(target.position().add(0,tall-.10,0),wide(target.getBbWidth()),tall,cue.target(),tick);
    }
    private static double tall(double height){return height*.5+.36;}
    private static double wide(double width){return Math.max(.98,width*.5+.66);}

    /** @param animatedHead where the head of the model was drawn on this frame, or null */
    void render(AbyssWater water,Entity target,Vec3 animatedHead,int tick,float partial){
        float age=age(tick,partial);
        // Nothing closes around a first-person camera.
        if(target==null||!target.isAlive()||firstPerson(target)||age<0||expired(tick))return;
        Vec3 feet=target.getPosition(partial);
        if(feet.distanceToSqr(water.eye)>72*72)return;
        water.lightAt(feet.add(0,1,0));
        if(!head()){body(water,feet,target.getBbWidth(),target.getBbHeight(),age);return;}
        Vec3 center=animatedHead!=null?animatedHead:target.getEyePosition(partial);
        if(transferring(tick,partial)){
            Vec3 point=transfer(cue.origin(),center,age);
            water.blob(point,.30,.30,.16,7,9,FILM.dense(.35,.95),1);
            water.thread(t->transfer(cue.origin(),center,Math.max(0,age-4*(float)t)),12,t->.13*(1-t),3,-.15,t->1-t);
            for(int i=0;i<8;i++){
                Vec3 at=transfer(cue.origin(),center,Math.max(0,age-.6F*i)).add(.12*signed(i*3),.12*signed(i*3+1),.12*signed(i*3+2));
                water.sprite(at,.05,i%2==0?BUBBLE:DROP,FOAM,1-i/8.0);
            }
            return;
        }
        helmet(water,center,age);
    }

    private void body(AbyssWater water,Vec3 feet,double width,double height,float age){
        double tall=tall(height),wide=wide(width);
        Vec3 floor=feet.add(0,.04,0),center=feet.add(0,tall-.10,0);
        // The water climbs from the ground and closes over the head.
        double climb=out(age/9),warn=ease((age-WaterShell.BODY_TICKS+24)/24);
        double wobble=.045+.20*Math.exp(-age*.16)+.07*warn;
        Field risen=(u,v)->ease((climb*1.35-v+.05*Math.sin(u*TURN*3+age*.4))*7);
        water.blob(center,wide,tall,wobble,cue.target(),13,FILM,risen);
        Patch skin=(u,v)->{
            double a=u*TURN,b=(v-.5)*Math.PI;
            return center.add(Math.cos(a)*Math.cos(b)*wide*1.012,Math.sin(b)*tall*1.012,Math.sin(a)*Math.cos(b)*wide*1.012);
        };
        if(climb<.98)water.lace(26,(u,v)->skin.at(u,Mth.clamp(climb*1.28-.16*v+.04*Math.sin(u*TURN*3+age*.4),0,1)),6,.02,1-ease((climb-.8)*5));
        // Two currents turn around it, and foam stays where it touches the ground.
        for(int lane=0;lane<2;lane++){
            double phase=lane*.5+age*.011,tilt=lane==0?.11:-.13,at=lane==0?.60:.36;
            Field seen=(u,v)->climb*(.62+.3*warn)*Math.pow(.5+.5*Math.sin(u*TURN*2+phase*9),1.5);
            water.lace(28,(u,v)->skin.at(u+phase,at+tilt*Math.sin(u*TURN)+.075*v),5,.03,seen);
        }
        water.ripple(floor,UP,wide*(.80+.04*Math.sin(age*.2)),.42,.55*climb);
        water.seal(floor,EAST,SOUTH,1.25*out(age/6),age*.05,1-ease((age-10)/10));
        water.bubbles(feet.add(0,.15,0),wide*.62,tall*1.75,14,.012,.075,cue.target(),climb*.95);
        // The light that heals goes up in a double helix.
        for(int i=0;i<16;i++){
            double t=(age*.011+i/16.0)%1,a=age*.07+t*TURN*1.5+(i%2)*Math.PI;
            Vec3 p=around(feet.add(0,.1+t*(tall*2-.35),0),wide*.74*Math.sqrt(Math.max(.05,hill(.08+t*.88))),a);
            water.glow(p,.075+.05*hill(t),i%4==0?0xB8FFE9:LUMEN,climb*hill(t)*.9);
        }
        if(age<12)water.crown(floor,UP,1.2,.75,age,12,cue.target(),.85);
    }

    private void helmet(AbyssWater water,Vec3 center,float age){
        double grown=.45+.55*out(age/5),wobble=.02+.14*Math.exp(-age*.25);
        water.blob(center,HEAD_SIZE*grown,HEAD_SIZE*1.02*grown,wobble,cue.target(),11,FILM.dense(.12,.85),1);
        // A collar of foam closes it around the neck.
        double r=HEAD_SIZE*.74*grown;
        for(int k=0;k<2;k++){
            int turn=k==0?1:-1;
            water.lace(18,(u,v)->around(center.add(0,-HEAD_SIZE*.68*grown+turn*.085*v,0),r*(1+(turn>0?.10:-.12)*v),u*TURN+age*.03),4,.01,.9);
        }
        water.bubbles(center.add(0,-HEAD_SIZE*.45,0),HEAD_SIZE*.62,HEAD_SIZE*1.15,7,.022,.045,cue.target(),1);
        // The air of each breath leaves from the top.
        for(int i=0;i<5;i++){
            double t=Mth.frac(age*.02+i*.07);
            if(t<.6)water.sprite(center.add(.10*Math.sin(age*.12+i*2),HEAD_SIZE*.9+t*1.3,.10*Math.cos(age*.1+i*3)),.035+.05*noise(i),BUBBLE,0xFFFFFF,1.2*(1-t/.6));
        }
    }
}
