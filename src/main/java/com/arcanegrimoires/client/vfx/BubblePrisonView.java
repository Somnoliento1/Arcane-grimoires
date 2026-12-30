package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.BubblePrison;
import com.arcanegrimoires.net.ArcaneVisuals.BubbleCue;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AbyssWater.*;

/** Six streams that close around the victim, the prison that squeezes it and the two drops that later cover its head. */
record BubblePrisonView(BubbleCue cue,int received) {
    static final int LAUNCH_COUNT=6;
    static final int TRANSFER=6;
    private static final int POP=8;
    private static final Look PRISON=WATER.tint(0x0C5C8E,0x7DE6F6).dense(.36,.94).tile(4,3).flow(.014,-.022).lit(.75);
    private static final Look DROP_SKIN=WATER.tint(0x0A5486,0x8FF0F8).dense(.42,.95).tile(3,2).flow(.02,-.02).lit(.7);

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
            return new BubblePopView(head.at,head.size,head.size,cue.target(),tick);
        }
        float width=target.getBbWidth(),height=target.getBbHeight();
        return new BubblePopView(target.getBoundingBox().getCenter(),wide(width,height)*fit,tall(width,height)*fit,cue.target(),tick);
    }

    static float bodyScale(float width,float height){return Math.max(width,height)*1.35F;}
    // The models that this replaces were a block wide, so half of their scale is a radius.
    static double wide(float width,float height){return Math.max(bodyScale(width,height)*.5,width*.5+.32);}
    static double tall(float width,float height){return Math.max(wide(width,height),height*.5+.35);}
    static float headScale(float width){return Math.max(.55F,Math.min(1.6F,width*.79F));}

    /** @param drawn where the head of the victim was drawn on this frame, or null; {@code fit} how much bigger than usual its body is */
    void render(AbyssWater water,Entity target,Head drawn,float fit,int tick,float partial){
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
        water.lightAt(center);
        if(t<BubblePrison.LAUNCH+5)launch(water,center,t);
        float body=bodyScale(width,height)*fit,sat=headScale(width);
        double wide=wide(width,height)*fit,tall=tall(width,height)*fit,small=sat*.52;
        if(t>=BubblePrison.LAUNCH&&t<BubblePrison.FIRST_HEAD){
            double since=t-BubblePrison.LAUNCH,grown=.15+.85*out(since/6);
            // Each pulse of damage squeezes it: it closes at once and gives way slowly.
            double beat=since%10,squeeze=since<8?0:Math.exp(-beat*.42)*.13,strain=ease((since-52)/18);
            double wobble=.05+.22*Math.exp(-since*.20)+squeeze*.6+.05*strain;
            water.blob(center,wide*grown*(1-squeeze),tall*grown*(1+squeeze*.45),wobble,cue.target(),14,PRISON,1);

            double r=wide*grown*(1-squeeze)*1.015,h=tall*grown*(1+squeeze*.45)*1.015;
            for(int lane=0;lane<3;lane++){
                double tilt=lane*Math.PI/3,turn=t*(.055+.05*squeeze)+lane;
                int band=lane;
                water.lace(30,(u,v)->{
                    double a=u*TURN,b=.75*Math.sin(a+tilt*2)*.8+(v-.5)*.24;
                    return center.add(Math.cos(a+turn)*Math.cos(b)*r,Math.sin(b)*h,Math.sin(a+turn)*Math.cos(b)*r);
                },6,.02,(u,v)->grown*(.38+squeeze*4)*(.4+.6*Math.pow(.5+.5*Math.sin(u*TURN*2+band*2+t*.1),2)));
            }
            water.bubbles(center.add(0,-tall*.8,0),wide*.72,tall*1.7,16,.02,.09*(1+wide*.25),cue.target(),grown);
            if(since>=8&&beat<5){
                water.ripple(center,UP,wide*(1.05+.12*beat),.30,.8*(1-beat/5));
                water.spray(center,UP,12,.13+.05*wide,3,beat,6,.055,(int)since/10*7+cue.target());
            }
            for(int lane=0;lane<2;lane++)orb(water,satellite(center,head,body,sat,t,lane),satellite(center,head,body,sat,t-4,lane),small*grown,t,lane);
        }else if(t>=BubblePrison.FIRST_HEAD&&t<BubblePrison.SECOND_HEAD){
            water.pop(center,wide,tall,t-BubblePrison.FIRST_HEAD,POP+2,cue.target(),PRISON);
            Vec3 start=satellite(center,head,body,sat,BubblePrison.FIRST_HEAD,0);
            double f=ease((t-BubblePrison.FIRST_HEAD)/TRANSFER);
            drown(water,start.lerp(head,f).add(0,.35*Math.sin(Math.PI*f),0),start,Mth.lerp(f,small,cap),t,f,0);
            orb(water,satellite(center,head,body,sat,t,1),satellite(center,head,body,sat,t-4,1),small,t,1);
        }else if(t>=BubblePrison.SECOND_HEAD&&t<BubblePrison.END){
            water.pop(head,cap,cap,t-BubblePrison.SECOND_HEAD,POP,cue.target()+1,DROP_SKIN);
            Vec3 start=satellite(center,head,body,sat,BubblePrison.SECOND_HEAD,1);
            double f=ease((t-BubblePrison.SECOND_HEAD)/TRANSFER);
            drown(water,start.lerp(head,f).add(0,.32*Math.sin(Math.PI*f),0),start,Mth.lerp(f,small,cap),t,f,1);
        }
    }

    /** One of the drops that wait around the prison, with its tail. */
    private static void orb(AbyssWater water,Vec3 at,Vec3 before,double size,float t,int lane){
        water.blob(at,size,size,.07,lane*5+2,9,DROP_SKIN,1);
        water.thread(f->at.lerp(before,f).add(0,-.10*f*f,0),8,f->size*.75*(1-f),2,-.1,f->.8*(1-f));
        water.glow(at,size*.8,LUMEN,.35+.12*Math.sin(t*.2+lane*2));
        for(int i=0;i<4;i++)water.sprite(at.lerp(before,.4+.3*i).add(.12*signed(i+lane*9),.10*signed(i+20),.12*signed(i+40)),size*.13,BUBBLE,0xFFFFFF,.9-.2*i);
    }

    /** The drop once it closes over the head. */
    private static void drown(AbyssWater water,Vec3 at,Vec3 from,double size,float t,double closed,int lane){
        double beat=t%10,squeeze=closed<1?0:Math.exp(-beat*.42)*.12;
        water.blob(at,size*(1-squeeze),size*(1+squeeze*.6),.05+squeeze*.6+.2*hill(closed),lane*5+2,11,DROP_SKIN.dense(.34,.95),1);
        if(closed<1)water.thread(f->from.lerp(at,f),8,f->size*.5*f,2,.1,f->(1-closed)*f);
        water.bubbles(at.add(0,-size*.5,0),size*.55,size*1.3,8,.035,size*.13,lane*9+4,closed);
        for(int i=0;i<6;i++){double f=Mth.frac(t*.04+i/6.0);water.sprite(at.add(.16*Math.sin(t*.2+i*2),size*.9+f*1.1,.16*Math.cos(t*.17+i*3)),.04+.04*noise(i),BUBBLE,0xFFFFFF,closed*(1-f));}
        if(closed>=1&&beat<4)water.spray(at,UP,7,.12,3,beat,5,.04,(int)t/10*5+lane);
    }

    private void launch(AbyssWater water,Vec3 target,float t){
        Vec3 direction=cue.facing().normalize(),side=direction.cross(UP).normalize();
        if(side.lengthSqr()<.01)side=EAST;
        Vec3 up=side.cross(direction).normalize(),x=side;
        double open=out(t/2.5)*(1-ease((t-7)/5));
        water.seal(cue.origin(),side,up,.85*open,t*.14,open);
        water.ripple(cue.origin(),direction,.75*open,.3,open*.8);
        // Every stream leaves its tail at the hand until the last drop arrives.
        double front=ease(t/BubblePrison.LAUNCH),tail=ease((t-4)/(BubblePrison.LAUNCH-2));
        if(tail>=.99)return;
        for(int lane=0;lane<LAUNCH_COUNT;lane++){
            int id=lane;
            water.stream(f->launchPoint(cue.origin(),target,x,up,(float)Mth.lerp(f,tail,front),id),18,7,f->(.03+.15*Math.pow(f,1.3)*Math.sqrt(Math.max(0,1-Math.pow(f,9))))*(1+.15*Math.sin(f*14-t)),
                    WATER.tile(1,5).flow(0,-.25).dense(.62,.98).lit(.8),f->Math.min(1,f*5+.2),false);
            Vec3 point=launchPoint(cue.origin(),target,x,up,(float)front,lane);
            if(t<BubblePrison.LAUNCH){water.sprite(point,.17,BUBBLE,0xFFFFFF,.9);water.glow(point,.32,SHALLOW,.6);}
            for(int i=0;i<4;i++){
                double f=noise(lane*9+i),p=Mth.lerp(f,tail,front);
                water.sprite(launchPoint(cue.origin(),target,x,up,(float)p,lane).add(.12*signed(lane*7+i),.12*signed(lane*5+i)-.05,.12*signed(lane*3+i)),.05,DROP,FOAM,.9);
            }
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
}
