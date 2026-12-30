package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.AbyssWater.Frame;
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
import static com.arcanegrimoires.client.vfx.TideBlocks.*;
import static com.arcanegrimoires.client.vfx.TideBlocks.WATER;
import static com.arcanegrimoires.client.vfx.TideBlocks.FOAM;
import static com.arcanegrimoires.client.vfx.TideBlocks.BUBBLE;

/** The protective bubble or the helmet of oxygen, for oneself or for an ally. */
record WaterShellView(ShellCue cue,int received){
    /** Half of the edge of the helmet, which is a block of water with the head in it. */
    static final double HEAD_SIZE=.375;
    private static final int POP=8;
    private static final double CELL=.25;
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
    /** Where the head of the model is and how it is turned. */
    static Frame headFrame(PoseStack stack,ModelPart head,Vec3 camera){
        stack.pushPose();centerHead(stack,head);
        var pose=stack.last().pose();
        var center=pose.transformPosition(new Vector3f());
        Vec3 x=new Vec3(pose.transformDirection(new Vector3f(1,0,0))).normalize(),y=new Vec3(pose.transformDirection(new Vector3f(0,-1,0))).normalize();
        stack.popPose();
        return new Frame(camera.add(center.x,center.y,center.z),x,y,x.cross(y),1);
    }
    static Vec3 transfer(Vec3 origin,Vec3 center,float age){
        float t=ProceduralPlayerPose.outCubic(age/WaterShell.TRANSFER_TICKS);
        return origin.lerp(center,t).add(0,.4*Math.sin(Math.PI*t),0);
    }
    /** What is left of it once it ends, or null where nobody could see it. */
    BubblePopView burst(Entity target,Frame animatedHead,int tick){
        if(target==null||firstPerson(target)||transferring(tick,0))return null;
        if(head())return new BubblePopView(animatedHead!=null?animatedHead.at():target.getEyePosition(),HEAD_SIZE*1.2,HEAD_SIZE*1.2,.1875,cue.target(),tick);
        double tall=tall(target.getBbHeight());
        return new BubblePopView(target.position().add(0,tall-.10,0),wide(target.getBbWidth()),tall,CELL,cue.target(),tick);
    }
    private static double tall(double height){return height*.5+.36;}
    private static double wide(double width){return Math.max(.98,width*.5+.66);}

    /** @param animatedHead where the head of the model was drawn on this frame, or null */
    void render(TideBlocks water,Entity target,Frame animatedHead,int tick,float partial){
        float age=age(tick,partial);
        // Nothing closes around a first-person camera.
        if(target==null||!target.isAlive()||firstPerson(target)||age<0||expired(tick))return;
        Vec3 feet=target.getPosition(partial);
        if(feet.distanceToSqr(water.eye)>72*72)return;
        water.lightAt(feet.add(0,1,0));
        if(!head()){body(water,feet,target.getBbWidth(),target.getBbHeight(),age);return;}
        var head=animatedHead!=null?animatedHead:upright(target.getEyePosition(partial),Math.toRadians(target.getYHeadRot()),1);
        if(transferring(tick,partial)){
            // A block of water that flies tumbling, with smaller ones after it.
            for(int i=0;i<5;i++){
                Vec3 at=transfer(cue.origin(),head.at(),Math.max(0,age-.7F*i));
                double turn=age*.5-i*.4;
                water.cube(upright(at,turn,(.5-.1*i)).nod(0,0,turn),i==0?WATER.hollow():i%2==0?PALE:FOAM);
            }
            return;
        }
        helmet(water,head,age);
    }

    private void body(TideBlocks water,Vec3 feet,double width,double height,float age){
        double tall=tall(height),wide=wide(width);
        Vec3 floor=feet.add(0,.02,0),center=feet.add(0,tall-.10,0);
        // Its blocks are laid one row over the other, and before it ends it loses some of them.
        int rows=Mth.ceil(tall/CELL),laid=Mth.floor(age*1.2)-rows,step=beat(age,4);
        double warn=ease((age-WaterShell.BODY_TICKS+24)/24);
        // It breathes: a pixel more, a pixel less.
        double breath=age<14?.18*Math.exp(-age*.2)*Math.cos(age*.9):.0625*Math.round(Math.sin(age*.13));
        water.ball(center,CELL,wide+.06+breath,tall+.04-breath,(x,y,z)->{
            if(y>laid||warn>0&&noise(x,y,z+step)<warn*.35)return null;
            if(y==laid)return SPRAY.hollow();
            return y==-rows?PALE.fade(.6):FILM;
        });
        // The window of light that every bubble has, in whole pixels.
        Vec3 view=water.eye.subtract(center).normalize(),right=side(view).scale(-1),up=view.cross(right);
        if(laid>=rows)for(int i=0;i<3;i++)water.cube(new Frame(center.add(right.scale(-wide*(.62-.13*(i==2?1:0)))).add(up.scale(tall*(.52-.11*(i==1?1:0)))).add(view.scale(wide*.62)),right,up,view,.10),LIGHT.tint(WHITE));
        water.ring(floor,EAST,SOUTH,wide*.95,.32,.125,.5,FOAM,cue.target());
        if(age<16)water.seal(floor.add(0,.02,0),EAST,SOUTH,1.3*out(age/5),age*.08,1);
        water.bubbles(feet.add(0,.15,0),wide*.62,tall*1.6,9,.014,.12,cue.target(),1);
        // The light that heals goes up around whoever is inside.
        for(int i=0;i<10;i++){
            double t=(age*.013+i/10.0)%1,a=i*TURN*.3+age*.05;
            water.particle(around(feet.add(0,.1+snap(t*(tall*2-.35),.0625),0),wide*.66,a),.13*(t<.15||t>.85?.6:1),SPARK,MINT,1);
        }
        if(age<12)water.crown(floor,1.25,.7,age,12,.25,cue.target());
    }

    private void helmet(TideBlocks water,Frame head,float age){
        // It closes with a bounce, like a slime that lands.
        double bounce=1+.35*Math.exp(-age*.35)*Math.cos(age*1.1),half=HEAD_SIZE*bounce,low=HEAD_SIZE/bounce;
        water.box(head,-half,-low,-half,half,low,half,FILM.tint(0x8FC8FF));
        water.box(head,-half-.03,-low-.03,-half-.03,half+.03,-low+.0625,half+.03,SPRAY.hollow());
        // A highlight on the glass and the air that leaves from the top.
        for(int side=-1;side<2;side+=2)water.box(head,side*half-.012,low*.35,side*-half*.2,side*half+.012,low*.7,side*-half*.2+.125,LIGHT.tint(WHITE).fade(.8));
        water.bubbles(head.at().add(0,-low*.6,0),HEAD_SIZE*.7,HEAD_SIZE*1.3,4,.022,.06,cue.target(),1);
        for(int i=0;i<4;i++){
            double t=Mth.frac(age*.02+i*.08);
            if(t<.6)water.particle(head.at().add(.0625*Math.round(1.6*Math.sin(age*.12+i*2)),low+.05+t*1.3,.0625*Math.round(1.6*Math.cos(age*.1+i*3))),i%2==0?.10:.14,t>.52?POP+1:i%2==0?SMALL_BUBBLE:BUBBLE,WHITE,1);
        }
    }
}
