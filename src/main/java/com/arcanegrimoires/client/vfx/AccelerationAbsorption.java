package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.TimeSpells;
import com.arcanegrimoires.net.ArcaneVisuals.Acceleration;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Twenty-tick invocation: three real dials rise, then are consumed by the caster or allies. */
record AccelerationAbsorption(Acceleration cue,int start) {
    private static final Vec3 UP=new Vec3(0,1,0), X=new Vec3(1,0,0), Z=new Vec3(0,0,1);
    private static final int GOLD=0xFFD48B, AMBER=0xC18B39, SILVER=0xD9EDFF, WHITE=0xFFF8E8;
    private static final double TAU=2*Math.PI;

    boolean finished(int tick){return tick-start>=TimeSpells.ACCELERATION_ANIMATION_TICKS;}
    boolean self(){return cue.target()==cue.caster();}
    int risingClocks(){return self()?3:0;}
    int flyingClocks(){return self()?(cue.tactical()?1:3):2;}
    int firstFlyingClock(){return self()?0:1;}
    float strength(){return self()&&cue.tactical()?.5F:1F;}
    float age(int tick,float partial){return tick-start+partial;}

    private Vec3 seal(int lane){
        return switch(lane){case 0->cue.first();case 1->cue.second();default->cue.third();};
    }

    private Vec3 risingPoint(int lane,float t){
        double height=.07+1.43*ProceduralPlayerPose.outCubic(t/TimeSpells.ACCELERATION_LIFT_TICKS);
        return seal(lane).add(0,height,0);
    }

    static Vec3 flightPoint(Vec3 from,Vec3 chest,float progress,boolean ally,int lane){
        double t=ProceduralPlayerPose.inOutSine(progress);
        Vec3 side=chest.subtract(from).multiply(1,0,1).cross(UP).normalize();
        double curve=Math.sin(Math.PI*t);
        return from.lerp(chest,t).add(side.scale((lane==1?-.34:lane==2?.34:0)*curve))
                .add(0,ally?(1.12+Math.min(1.0,from.distanceTo(chest)*.11))*curve:0,0);
    }

    void render(ArcaneMesh mesh,Entity recipient,Vec3 eye,Vec3 right,Vec3 up,float partial,int tick){
        float t=age(tick,partial);
        if(t<0||t>=TimeSpells.ACCELERATION_ANIMATION_TICKS||recipient!=null&&(!recipient.isAlive()||recipient.isSpectator()))return;
        Vec3 chest=recipient==null?cue.fallbackChest():recipient.getPosition(partial).add(0,recipient.getBbHeight()*.57,0);
        if(chest.distanceToSqr(eye)>72*72&&cue.first().distanceToSqr(eye)>72*72)return;
        // Always draw exactly three seals and three rising dials, only from the caster packet.
        if(self()){
            float opening=ProceduralPlayerPose.outCubic(t/3.2F);
            float sealFade=1-ProceduralPlayerPose.inOutSine((t-8)/5F);
            for(int i=0;i<3;i++)if(sealFade>.005F)drawSeal(mesh,seal(i),i,t,opening,sealFade);
        }
        Vec3 dialUp=UP.scale(.8).add(up.scale(.2)).normalize();
        Vec3 dialX=right.subtract(dialUp.scale(right.dot(dialUp))).normalize();
        if(dialX.lengthSqr()<.01)dialX=X;
        if(t<TimeSpells.ACCELERATION_LIFT_TICKS){
            for(int i=0;i<risingClocks();i++){
                float reveal=ProceduralPlayerPose.outCubic(t/3.8F);
                Vec3 center=risingPoint(i,t);
                drawClock(mesh,center,dialX,dialUp,.49*(.22+.78*reveal),t,i,eye,reveal);
                Vec3 base=seal(i);
                mesh.line(base,center,dialX.cross(dialUp),.09,GOLD,reveal*.18F);
                mesh.glowDisc(base,X,Z,.31,GOLD,reveal*.29F);
            }
        }else if(t<TimeSpells.ACCELERATION_ABSORB_TICK){
            float f=(t-TimeSpells.ACCELERATION_LIFT_TICKS)/(TimeSpells.ACCELERATION_ABSORB_TICK-TimeSpells.ACCELERATION_LIFT_TICKS);
            for(int j=0;j<flyingClocks();j++){
                int lane=firstFlyingClock()+j;
                Vec3 from=risingPoint(lane,TimeSpells.ACCELERATION_LIFT_TICKS);
                Vec3 point=flightPoint(from,chest,f,!self(),lane);
                float contract=ProceduralPlayerPose.inOutSine((f-.64F)/.36F);
                float alpha=1-.38F*contract;
                double radius=.49*(1-.96*contract);
                trail(mesh,from,chest,f,!self(),lane,dialX.cross(dialUp),eye);
                drawClock(mesh,point,dialX,dialUp,radius,t,lane,eye,alpha);
            }
        }else{
            flash(mesh,chest,recipient,eye,dialX,dialUp,t,strength());
        }
    }

    private static void drawSeal(ArcaneMesh mesh,Vec3 p,int lane,float t,float opening,float fade){
        double radius=.63*opening,spin=(lane%2==0?1:-1)*t*.22;
        if(radius<.015)return;
        int glow=lane==1?SILVER:GOLD;
        mesh.glowDisc(p,X,Z,radius*.86,glow,fade*.24F*opening);
        mesh.ring(p,X,Z,radius,spin,40,.09,glow,fade*.33F);
        mesh.ring(p,X,Z,radius,spin,40,.025,WHITE,fade*.94F);
        mesh.ring(p,X,Z,radius*.76,-spin,36,.022,glow,fade*.83F);
        mesh.ring(p,X,Z,radius*.42,spin,24,.020,SILVER,fade*.66F);
        for(int i=0;i<12;i++){
            double a=TAU*i/12-spin;
            Vec3 radial=X.scale(Math.cos(a)).add(Z.scale(Math.sin(a)));
            Vec3 tangent=X.scale(-Math.sin(a)).add(Z.scale(Math.cos(a)));
            ClockDial.numeral(mesh,i,p.add(radial.scale(radius*.87)),tangent,radial,UP,radius*.95,WHITE,glow,fade);
            if(i%3==0)mesh.line(p.add(radial.scale(radius*.42)),p.add(radial.scale(radius*.74)),UP,.033,glow,fade*.82F);
        }
        ClockDial.gear(mesh,p,X,Z,UP,radius*.35,spin*2.8,GOLD,fade*.82F);
    }

    private static void drawClock(ArcaneMesh mesh,Vec3 p,Vec3 x,Vec3 y,double radius,float t,int lane,Vec3 eye,float alpha){
        if(radius<.014||alpha<.015)return;
        alpha*=near(p,eye);
        if(alpha<.015)return;
        int bright=lane==1?SILVER:GOLD;
        int shade=lane==1?0x89A7CE:AMBER;
        Vec3 normal=x.cross(y);
        double stroke=Math.max(.008,radius*.035);
        mesh.glowDisc(p,x,y,radius*1.26,bright,alpha*.26F);
        mesh.ring(p,x,y,radius,0,40,stroke*4,shade,alpha*.48F);
        mesh.ring(p,x,y,radius,0,40,stroke*1.2,WHITE,alpha*.98F);
        mesh.ring(p,x,y,radius*.87,0,36,stroke*1.02,bright,alpha*.97F);
        mesh.ring(p,x,y,radius*.66,0,32,stroke*.68,shade,alpha*.83F);
        for(int i=0;i<12;i++){
            double a=TAU*i/12;
            Vec3 radial=y.scale(Math.cos(a)).add(x.scale(Math.sin(a)));
            Vec3 tangent=x.scale(Math.cos(a)).subtract(y.scale(Math.sin(a)));
            ClockDial.numeral(mesh,i,p.add(radial.scale(radius*.77)),tangent,radial,normal,radius*1.12,WHITE,bright,alpha);
        }
        ClockDial.gear(mesh,p,x,y,normal,radius*.37,t*.92+lane,bright,alpha*.67F);
        ClockDial.hand(mesh,p,x,y,normal,radius*.60,t*1.47+lane*2.1,stroke*1.18,WHITE,bright,alpha);
        ClockDial.hand(mesh,p,x,y,normal,radius*.40,-t*.87+lane,stroke*1.45,bright,WHITE,alpha);
        mesh.glowDisc(p,x,y,radius*.19,WHITE,alpha*.77F);
    }

    private static void trail(ArcaneMesh mesh,Vec3 from,Vec3 chest,float f,boolean ally,int lane,Vec3 normal,Vec3 eye){
        float tail=Math.max(0,f-.33F);
        Vec3 prev=flightPoint(from,chest,tail,ally,lane);
        for(int i=1;i<=9;i++){
            float p=Mth.lerp(i/9F,tail,f);
            Vec3 point=flightPoint(from,chest,p,ally,lane);
            float a=near(point,eye)*i/9F;
            mesh.line(prev,point,normal,.13,GOLD,a*.22F);
            mesh.line(prev,point,normal,.045,lane==1?SILVER:WHITE,a*.83F);
            prev=point;
        }
    }

    private static void flash(ArcaneMesh mesh,Vec3 chest,Entity target,Vec3 eye,Vec3 x,Vec3 y,float t,float strength){
        float f=Mth.clamp((t-TimeSpells.ACCELERATION_ABSORB_TICK)/
                (TimeSpells.ACCELERATION_ANIMATION_TICKS-TimeSpells.ACCELERATION_ABSORB_TICK),0,1);
        float fade=(float)Math.pow(1-f,1.45)*strength;
        Vec3 normal=eye.subtract(chest).normalize();
        double offset=target==null?.38:target.getBbWidth()*.57;
        Vec3 surface=chest.add(normal.scale(offset));
        float alpha=fade*near(surface,eye);
        double r=(.27+.66*ProceduralPlayerPose.outCubic(f))*(.68+.32*strength);
        mesh.glowDisc(surface,x,y,r*1.18,GOLD,alpha*.71F);
        mesh.glowDisc(surface,x,y,r*.47,WHITE,alpha*.82F);
        mesh.ring(surface,x,y,r,0,40,.042,SILVER,alpha*.82F);
        for(int i=0;i<8;i++){
            double a=TAU*i/8+t*.12;
            Vec3 radial=x.scale(Math.cos(a)).add(y.scale(Math.sin(a)));
            mesh.line(surface.add(radial.scale(r*.31)),surface.add(radial.scale(r*(.7+(i%2)*.4))),
                    normal,.029,i%2==0?WHITE:GOLD,alpha*.78F);
        }
        // Short low ring remains legible even if the caster's own chest is outside the first-person view.
        Vec3 feet=target==null?chest.add(0,-1,0):chest.add(0,-target.getBbHeight()*.57,0);
        mesh.ring(feet.add(0,.12,0),X,Z,.55+.83*f,0,40,.037,GOLD,fade*.80F);
    }

    private static float near(Vec3 p,Vec3 eye){return Mth.clamp((float)(p.distanceTo(eye)-.23)/.63F,0,1);}
}
