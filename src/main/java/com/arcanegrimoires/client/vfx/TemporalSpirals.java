package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.Chronostasis;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Roman-numeral rails wound through space like time unwinding from a clock dial. */
final class TemporalSpirals {
    static final int COUNT=5;
    private static final Vec3 UP=new Vec3(0,1,0);
    private static final int GOLD=0xFAD084, AMBER=0xBC873A, SILVER=0xD9EDFF, WHITE=0xFFF8E8;
    private static final double TAU=Math.PI*2, DOMAIN_SCALE=Chronostasis.RADIUS/30.0;
    private TemporalSpirals(){}

    private record Track(Vec3 center,Vec3 axis,Vec3 u,Vec3 v,double length,double radius,double turns,double spin,int lane,float time) {
        Vec3 radial(double f){
            double a=spin+TAU*turns*f;
            return u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
        }
        Vec3 point(double f){
            double growth=.58+.42*f;
            double curve=lane%2==0?0:1.8*DOMAIN_SCALE*Math.sin(f*TAU+lane+time*.032)*Math.sin(Math.PI*f);
            double rise=lane%2==0?0:.9*DOMAIN_SCALE*Math.sin(f*TAU*1.4+time*.035);
            return center.add(axis.scale(length*(f-.5))).add(u.scale(curve)).add(v.scale(rise))
                    .add(radial(f).scale(radius*growth));
        }
    }

    /** Only the Roman ribbons retain motion: 3.5% speed during the true freeze. */
    static float motionTick(float t,float freezeAge){return t+Math.max(0,freezeAge)*.035F;}
    static void render(ArcaneMesh mesh,Vec3 center,Vec3 eye,float base,float t,float freezeAge){
        float moving=motionTick(t,freezeAge);
        float slow=Math.max(0,freezeAge);
        for(int lane=0;lane<COUNT;lane++){
            float reveal=ProceduralPlayerPose.inOutSine((t-(18+lane*4))/(66F-(18+lane*4)));
            if(reveal<.004F)continue;
            double bearing=base+lane*TAU/COUNT+.24;
            Vec3 direction=new Vec3(Math.cos(bearing),lane==3?.42:lane==1?-.21:.06,Math.sin(bearing)).normalize();
            Vec3 u=direction.cross(UP).normalize(),v=u.cross(direction).normalize();
            double slide=(Math.sin(slow*.008+lane)-Math.sin(lane))*.95;
            Vec3 anchor=center.add(u.scale((lane%2==0?1:-1)*(5+lane*.85)*DOMAIN_SCALE)).add(0,(6.4+lane*2.7)*DOMAIN_SCALE,0).add(direction.scale(slide));
            // All paths remain independent; two are straight axis helices, the others gently curve.
            double spin=(lane%2==0?1:-1)*moving*.115+lane*.72;
            var track=new Track(anchor,direction,u,v,(30-lane*1.4)*DOMAIN_SCALE,(2.7+.43*lane)*DOMAIN_SCALE,2.1+lane*.16,spin,lane,moving);
            float pulse=freezeAge>=0?.88F+.12F*Mth.sin(freezeAge*.12F+lane*1.4F):1F;
            draw(mesh,track,center,eye,reveal,pulse,lane%2==0?GOLD:SILVER);
        }
    }

    private static void draw(ArcaneMesh mesh,Track track,Vec3 domain,Vec3 eye,float reveal,float pulse,int color){
        double width=.94;
        int segments=144;
        Vec3 last=null,lastIn=null,lastOut=null;
        for(int j=0;j<=segments;j++){
            double f=j/(double)segments;
            if(f>reveal)break;
            Vec3 p=track.point(f),r=track.radial(f);
            Vec3 in=p.subtract(r.scale(width*.5)),out=p.add(r.scale(width*.5));
            float distance=(float)p.distanceTo(eye);
            float near=Mth.clamp((distance-2.8F)/2.8F,0,1);
            float ends=(float)Math.sin(Math.PI*Mth.clamp((float)f,0,1));
            float alpha=(.5F+.5F*ends)*reveal*pulse*near;
            if(last!=null&&p.distanceToSqr(domain)<Chronostasis.RADIUS*Chronostasis.RADIUS&&alpha>.01F){
                Vec3 tangent=p.subtract(last).normalize(),normal=tangent.cross(r).normalize();
                mesh.quad(lastIn,lastOut,out,in,color,alpha*.12F);
                mesh.line(lastIn,in,normal,.13,color,alpha*.19F);
                mesh.line(lastOut,out,normal,.13,color,alpha*.19F);
                mesh.line(lastIn,in,normal,.048,WHITE,alpha*.90F);
                mesh.line(lastOut,out,normal,.054,color,alpha*.86F);
                if(j%4==0)mesh.line(in,out,normal,.022,color,alpha*.55F);
                if(j%8==0&&near>.25F){
                    int hour=(j/8+track.lane*3)%12;
                    ClockDial.numeral(mesh,hour,p,tangent,r,normal,5.1,WHITE,color,alpha*.96F);
                }
                if(j%24==0){
                    Vec3 dial=p;
                    mesh.ring(dial,tangent,r,.38,0,22,.025,AMBER,alpha*.74F);
                    ClockDial.hand(mesh,dial,tangent,r,normal,.26,track.spin,.021,SILVER,color,alpha*.78F);
                }
            }
            last=p;lastIn=in;lastOut=out;
        }
    }
}