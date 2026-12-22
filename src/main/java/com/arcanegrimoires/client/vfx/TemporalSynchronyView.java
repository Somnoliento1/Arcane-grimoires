package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.net.ArcaneVisuals.ChronoSynchrony;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** A short, directed Roman ribbon and a faint personal seal for temporary time immunity. */
record TemporalSynchronyView(ChronoSynchrony cue,int start,int end) {
    static final int ARRIVAL_TICKS=12;
    private static final Vec3 UP=new Vec3(0,1,0), X=new Vec3(1,0,0), Z=new Vec3(0,0,1);
    private static final int GOLD=0xFAD084, AMBER=0xBC873A, SILVER=0xD9EDFF, WHITE=0xFFF8E8;
    private static final double TAU=Math.PI*2;

    boolean finished(int tick){return tick>=end;}

    void render(ArcaneMesh mesh,Entity target,Vec3 eye,int tick,float partial){
        if(target==null||!target.isAlive()||target.isSpectator()||target.distanceToSqr(eye)>80*80)return;
        float time=tick-start+partial, remaining=end-tick-partial;
        if(time<0||remaining<=0)return;
        Vec3 feet=target.getPosition(partial);
        float fade=Mth.clamp(remaining/8F,0,1);
        float open=ProceduralPlayerPose.outCubic(time/4F);
        // The ring follows the actual feet of the liberated ally, never the old retained snapshot.
        seal(mesh,feet.add(0,.045,0),time,fade*open,target.getBbWidth());
        if(time<ARRIVAL_TICKS){
            Vec3 chest=feet.add(0,target.getBbHeight()*.58,0);
            travel(mesh,cue.origin(),chest,eye,time);
            wrap(mesh,feet,target.getBbHeight(),target.getBbWidth(),eye,time);
        }
    }

    private static void seal(ArcaneMesh m,Vec3 p,float time,float alpha,float width){
        double r=Math.max(.64,width*.91),spin=time*.074;
        m.ring(p,X,Z,r,spin,48,.057,GOLD,alpha*.24F);
        m.ring(p,X,Z,r,spin,48,.019,WHITE,alpha*.73F);
        m.ring(p,X,Z,r*.79,-spin*.5,40,.016,SILVER,alpha*.57F);
        for(int i=0;i<12;i++){
            double a=TAU*i/12+spin;
            Vec3 radial=X.scale(Math.cos(a)).add(Z.scale(Math.sin(a)));
            Vec3 tangent=X.scale(-Math.sin(a)).add(Z.scale(Math.cos(a)));
            Vec3 at=p.add(radial.scale(r*.89));
            ClockDial.numeral(m,i,at,tangent,radial,UP,r*.88,GOLD,SILVER,alpha*.66F);
            m.line(p.add(radial.scale(r*.69)),p.add(radial.scale(r*.77)),UP,.017,AMBER,alpha*.68F);
        }
        m.glowDisc(p,X,Z,r*.72,GOLD,alpha*.095F);
    }

    private static void travel(ArcaneMesh m,Vec3 from,Vec3 to,Vec3 eye,float time){
        Vec3 direction=to.subtract(from),axis=direction.normalize();
        if(direction.lengthSqr()<.025)return;
        Vec3 u=axis.cross(UP).normalize();
        if(u.lengthSqr()<.01)u=axis.cross(X).normalize();
        Vec3 v=u.cross(axis).normalize();
        float head=ProceduralPlayerPose.inOutSine(time/8F);
        float tail=ProceduralPlayerPose.inOutSine((time-4F)/8F);
        int samples=Mth.clamp(Mth.ceil(direction.length()*5),20,96);
        Vec3 prev=null,inner=null,outer=null;
        for(int i=0;i<=samples;i++){
            double f=i/(double)samples;
            if(f<tail||f>head)continue;
            double a=TAU*1.4*f-time*.31, radius=.24*Math.sin(Math.PI*f);
            Vec3 radial=u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
            Vec3 point=from.lerp(to,f).add(radial.scale(radius)).add(0,.52*Math.sin(Math.PI*f),0);
            Vec3 across=radial.scale(.135);
            Vec3 left=point.subtract(across),right=point.add(across);
            float alpha=near(point,eye)*(.72F+.28F*(float)Math.sin(Math.PI*f));
            if(prev!=null){
                Vec3 tangent=point.subtract(prev).normalize(),normal=tangent.cross(radial).normalize();
                band(m,inner,outer,left,right,normal,alpha);
                if(i%5==0)ClockDial.numeral(m,(i/5)%12,point,tangent,radial,normal,1.65,WHITE,GOLD,alpha);
            }
            prev=point;inner=left;outer=right;
        }
    }

    private static void wrap(ArcaneMesh m,Vec3 feet,double height,double width,Vec3 eye,float time){
        if(time<5)return;
        float reveal=ProceduralPlayerPose.outCubic((time-5F)/4F);
        float fade=1-Mth.clamp((time-9F)/3F,0,1);
        double r=Math.max(.5,width*.80),theta=time*.39;
        Vec3 prev=null,inner=null,outer=null;
        for(int i=0;i<=45;i++){
            double f=i/45.0;
            if(f>reveal)break;
            double a=theta+TAU*1.65*f;
            Vec3 radial=X.scale(Math.cos(a)).add(Z.scale(Math.sin(a)));
            Vec3 point=feet.add(radial.scale(r*(1-.16*f))).add(0,height*(.17+.75*f),0);
            Vec3 left=point.subtract(UP.scale(.125)),right=point.add(UP.scale(.125));
            float alpha=fade*near(point,eye);
            if(prev!=null){
                Vec3 tangent=point.subtract(prev).normalize(),normal=tangent.cross(UP).normalize();
                band(m,inner,outer,left,right,normal,alpha);
                if(i%6==0)ClockDial.numeral(m,(i/6)%12,point,tangent,UP,normal,1.55,SILVER,WHITE,alpha*.95F);
            }
            prev=point;inner=left;outer=right;
        }
    }

    private static void band(ArcaneMesh m,Vec3 in0,Vec3 out0,Vec3 in1,Vec3 out1,Vec3 normal,float alpha){
        m.quad(in0,out0,out1,in1,GOLD,alpha*.19F);
        m.line(in0,in1,normal,.095,GOLD,alpha*.22F);
        m.line(out0,out1,normal,.095,SILVER,alpha*.22F);
        m.line(in0,in1,normal,.027,WHITE,alpha*.94F);
        m.line(out0,out1,normal,.033,SILVER,alpha*.88F);
    }

    private static float near(Vec3 p,Vec3 eye){return Mth.clamp((float)(p.distanceTo(eye)-.32)/.65F,0,1);}
}
