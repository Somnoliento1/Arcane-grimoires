package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.BubblePrison;
import com.arcanegrimoires.net.ArcaneVisuals.BubbleCue;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AbyssWater.*;
import static com.arcanegrimoires.client.vfx.TideBlocks.*;
import static com.arcanegrimoires.client.vfx.TideBlocks.WATER;
import static com.arcanegrimoires.client.vfx.TideBlocks.FOAM;
import static com.arcanegrimoires.client.vfx.TideBlocks.BUBBLE;

/** Six lines of blocks of water that close around the victim, the prison that squeezes it and the two blocks that later cover its head. */
record BubblePrisonView(BubbleCue cue,int received) {
    static final int LAUNCH_COUNT=6;
    static final int TRANSFER=6;
    private static final int POP=8;

    float age(int tick,float partial){return cue.age()+tick-received+partial;}
    boolean finished(int tick){return age(tick,0)>=BubblePrison.END+POP;}
    boolean suspended(int tick){float a=age(tick,0);return a>=BubblePrison.LAUNCH&&a<BubblePrison.FIRST_HEAD;}

    /** How long the victim has been under water. blender/drown.py has a movement for every kind of body. */
    float drowning(int tick,float partial){return age(tick,partial)-BubblePrison.LAUNCH;}

    /** Where the head of the victim is and how much water covers it. */
    record Head(Vec3 at,double size){}
    private static Head head(BubbleCue cue,Entity target,Head drawn,float partial){
        if(drawn!=null)return drawn;
        double size=.47+Math.max(0,headScale(cue.width())-.55)*.55;
        return new Head(target==null?cue.head():target.getEyePosition(partial),size);
    }

    /** What is left of it when it lets go, at any moment. */
    BubblePopView burst(Entity target,Head drawn,float fit,int tick){
        float t=age(tick,0);
        if(t<BubblePrison.LAUNCH||target==null)return null;
        if(t>=BubblePrison.FIRST_HEAD+TRANSFER){
            var head=head(cue,target,drawn,1);
            return new BubblePopView(head.at,head.size*1.2,head.size*1.2,head.size*.4,cue.target(),tick);
        }
        float width=target.getBbWidth(),height=target.getBbHeight();
        return new BubblePopView(target.getBoundingBox().getCenter(),wide(width,height)*fit,tall(width,height)*fit,cell(width,height),cue.target(),tick);
    }

    static float bodyScale(float width,float height){return Math.max(width,height)*1.35F;}
    /** Edge of the blocks of the prison: four pixels, or eight for whoever is huge. */
    private static double cell(float width,float height){return bodyScale(width,height)>5?.5:.25;}
    // The models that this replaces were a block wide, so half of their scale is a radius.
    static double wide(float width,float height){return Math.max(bodyScale(width,height)*.5,width*.5+.32);}
    static double tall(float width,float height){return Math.max(wide(width,height),height*.5+.35);}
    static float headScale(float width){return Math.max(.55F,Math.min(1.6F,width*.79F));}

    /** @param drawn where the head of the victim was drawn on this frame, or null; {@code fit} how much bigger than usual its body is */
    void render(TideBlocks water,Entity target,Head drawn,float fit,int tick,float partial){
        float t=age(tick,partial);
        if(t<0||t>=BubblePrison.END+POP||target!=null&&!target.isAlive())return;
        Vec3 anchor=cue.center(),eye=water.eye;
        var covered=head(cue,target,drawn,partial);
        Vec3 head=covered.at;
        double cap=covered.size;
        float width=cue.width(),height=cue.height();
        if(target!=null){
            Vec3 feet=target.getPosition(partial);width=target.getBbWidth();height=target.getBbHeight();
            anchor=feet.add(0,height*.5,0);
        }
        final Vec3 center=anchor;
        if(center.distanceToSqr(eye)>80*80&&cue.origin().distanceToSqr(eye)>80*80)return;
        double yaw=target==null?0:Math.toRadians(target instanceof net.minecraft.world.entity.LivingEntity living?living.yHeadRot:target.getYRot());
        water.lightAt(center);
        if(t<BubblePrison.LAUNCH+5)launch(water,center,t);
        float body=bodyScale(width,height)*fit,sat=headScale(width);
        double wide=wide(width,height)*fit,tall=tall(width,height)*fit,small=Math.min(.5,sat*.52);
        if(t>=BubblePrison.LAUNCH&&t<BubblePrison.FIRST_HEAD){
            double since=t-BubblePrison.LAUNCH,cell=cell(width,height);
            // Each pulse of damage squeezes it by one row of blocks, and it gives way again in steps.
            double beat=since%10,squeeze=since<8?0:beat<2?1:beat<4?.5:0,strain=ease((since-52)/18);
            int laid=Mth.floor(since*2.2)-Mth.ceil(tall/cell),step=beat(t,3),low=-Mth.ceil(tall/cell);
            water.ball(center,cell,wide+.10-squeeze*cell*.8,tall+.08+squeeze*cell*.4,(x,y,z)->{
                if(y>laid||strain>0&&noise(x,y,z+step)<strain*.18)return null;
                if(y==laid)return FOAM.hollow();
                // Two currents of foam that cross over it, and more of it when it closes.
                double turn=Math.atan2(z+.5,x+.5),band=1.9*Math.sin(turn+t*.10),other=-1.9*Math.sin(turn+1.2-t*.07);
                if(y==Mth.floor(band)&&noise(x,y,z)>.45||squeeze>0&&noise(x,y,z+step)>.93)return SPRAY.hollow();
                return y<low*.45?DARK.fade(.72).hollow():y==Mth.floor(other)?PALE.fade(.72).hollow():WATER.fade(.66).hollow();
            });
            water.bubbles(center.add(0,-tall*.8,0),wide*.72,tall*1.6,12,.022,.13*(1+wide*.15),cue.target(),1);
            if(since>=8&&beat<6){
                water.ring(center,EAST,SOUTH,wide*(1.1+.14*beat),.35,.25,.8-.12*beat,FOAM,cue.target());
                water.scatter(center,UP,14,.16+.05*wide,3,beat,6,.16,(int)since/10*7+cue.target());
            }
            for(int lane=0;lane<2;lane++)orb(water,satellite(center,head,body,sat,t,lane),satellite(center,head,body,sat,t-3,lane),small*ease(since/4),t,lane);
        }else if(t>=BubblePrison.FIRST_HEAD&&t<BubblePrison.SECOND_HEAD){
            water.burst(center,cell(width,height),wide,tall,t-BubblePrison.FIRST_HEAD,POP+3,cue.target(),WATER);
            Vec3 start=satellite(center,head,body,sat,BubblePrison.FIRST_HEAD,0);
            double f=in((t-BubblePrison.FIRST_HEAD)/TRANSFER);
            drown(water,start.lerp(head,f).add(0,.6*Math.sin(Math.PI*f),0),yaw,Mth.lerp(f,small,cap),t,f,0);
            orb(water,satellite(center,head,body,sat,t,1),satellite(center,head,body,sat,t-3,1),small,t,1);
        }else if(t>=BubblePrison.SECOND_HEAD&&t<BubblePrison.END){
            water.burst(head,cap*.4,cap*1.2,cap*1.2,t-BubblePrison.SECOND_HEAD,POP,cue.target()+1,WATER);
            Vec3 start=satellite(center,head,body,sat,BubblePrison.SECOND_HEAD,1);
            double f=in((t-BubblePrison.SECOND_HEAD)/TRANSFER);
            drown(water,start.lerp(head,f).add(0,.6*Math.sin(Math.PI*f),0),yaw,Mth.lerp(f,small,cap),t,f,1);
        }
    }

    /** One of the blocks that wait around the prison: they turn as items on the ground do, a smaller one inside of the other, like a slime. */
    private static void orb(TideBlocks water,Vec3 at,Vec3 before,double size,float t,int lane){
        double turn=t*.12+lane*2;
        water.cube(at,turn,size*1.5,PALE.fade(.8).hollow());
        water.cube(at,turn,size*.75,LIGHT);
        for(int i=1;i<4;i++)water.cube(at.lerp(before,i*.45).add(0,-.05*i,0),turn-i*.5,size*(.6-.14*i),i%2==0?FOAM:WATER);
    }

    /** The block once it jumps on the head and closes around it. */
    private static void drown(TideBlocks water,Vec3 at,double yaw,double size,float t,double closed,int lane){
        double beat=t%10,squash=closed<1?.18*Math.sin(closed*Math.PI):beat<2?.14:beat<4?.06:0,half=size*(1-squash),tall=size*(1+squash);
        var f=upright(at,yaw+(1-closed)*t*.4,1);
        water.box(f,-half,-tall,-half,half,tall,half,WATER.fade(.68).hollow());
        water.box(f,-half-.03,tall-.12,-half-.03,half+.03,tall+.03,half+.03,SPRAY.hollow());
        for(int side=-1;side<2;side+=2)water.box(f,-half*.75,tall*.35,side*half-.01,-half*.75+.12,tall*.7,side*half+.01,LIGHT.tint(WHITE).fade(.8));
        if(closed<1)return;
        water.bubbles(at.add(0,-tall*.7,0),size*.7,size*1.5,5,.035,.09,lane*9+4,1);
        for(int i=0;i<4;i++){double p=Mth.frac(t*.04+i/4.0);water.particle(at.add(.0625*Math.round(2.4*Math.sin(t*.2+i*2)),tall+.05+p*1.1,.0625*Math.round(2.4*Math.cos(t*.17+i*3))),.12,p>.9?POP:BUBBLE,WHITE,1);}
        if(beat<5)water.scatter(at,UP,8,.15,3,beat,5,.12,(int)t/10*5+lane);
    }

    private void launch(TideBlocks water,Vec3 target,float t){
        Vec3 direction=cue.facing().normalize(),side=direction.cross(UP).normalize();
        if(side.lengthSqr()<.01)side=EAST;
        Vec3 up=side.cross(direction).normalize(),x=side;
        double open=out(t/2.5)*(1-ease((t-7)/5));
        // The hands of the viewer are next to the eyes.
        double wide=through(cue.caster())?.45:.85;
        water.seal(cue.origin(),side,up,wide*open,t*.2,wide<.5?.6:1);
        water.ring(cue.origin(),side,up,wide*.94*open,wide*.35,.125,.7,FOAM,cue.target());
        // Every line of blocks leaves its tail at the hand until the last one arrives.
        for(int lane=0;lane<LAUNCH_COUNT;lane++){
            for(int i=0;i<8;i++){
                float p=(t-i*.55F)/BubblePrison.LAUNCH;
                if(p<=0||p>=1)continue;
                double edge=(i==0?.42:.36-.035*i)*Math.min(1,p*4+.3);
                water.cube(upright(launchPoint(cue.origin(),target,x,up,p,lane),t*.5+i*.6+lane,edge).nod(0,0,t*.4+i),i==0?FOAM:i%3==1?PALE:WATER);
            }
        }
        if(t>BubblePrison.LAUNCH-2)water.crown(target.add(0,-cue.height()*.5,0),cue.width()*.6+.6,1.2,t-BubblePrison.LAUNCH+2,7,.25,cue.target());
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
}
