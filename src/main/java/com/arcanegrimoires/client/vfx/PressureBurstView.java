package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.PressureBurst;
import com.arcanegrimoires.net.ArcaneVisuals.PressureTrace;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Additive needles, threaded foam and an independent pressure ring for every server contact. */
final class PressureBurstView {
    private static final Vec3 UP=new Vec3(0,1,0),EAST=new Vec3(1,0,0);
    private static final int TURQUOISE=0x089BCD,CYAN=0x36DDEB,FOAM=0xF0FFFF;
    static final double NEEDLE_LENGTH=2.05,STREAM_LENGTH=2.65;
    static final int RING_TICKS=5;
    private static final double[] AXIAL={0,.18,.48,.80,1};
    private static final double[] RADII={.012,.095,.148,.086,0};
    private final Map<Key,Flight> flights=new LinkedHashMap<>();
    private final List<Ripple> ripples=new ArrayList<>();
    private record Key(int player,long sequence,int shot){}
    private record Ripple(Vec3 point,Vec3 direction,int received,float delay){}

    static final class Flight {
        PressureTrace segment;
        int received;
        double contiguous;
        Flight(PressureTrace segment,int tick){this.segment=segment;received=tick;}
        boolean sync(PressureTrace next,int tick){
            if(next.step()<=segment.step())return false;
            // A portal jump or missing segment starts a new local trail, never a long bridge across space.
            contiguous=next.step()==segment.step()+1&&segment.to().distanceToSqr(next.from())<1e-6
                    ?Math.min(STREAM_LENGTH,contiguous+segment.from().distanceTo(segment.to())):0;
            segment=next;received=tick;return true;
        }
        Vec3 head(float age){return segment.from().lerp(segment.to(),Mth.clamp(age,0,1));}
        double length(float age){return Math.min(STREAM_LENGTH,contiguous+segment.from().distanceTo(head(age)));}
    }

    void accept(PressureTrace trace,int tick){
        if(trace.shot()<0||trace.shot()>=PressureBurst.FORBIDDEN_SHOTS||trace.step()<0||trace.step()>=PressureBurst.FLIGHT_STEPS
                ||!finite(trace.from())||!finite(trace.to())||!finite(trace.direction())||trace.direction().lengthSqr()<.95
                ||trace.direction().lengthSqr()>1.05||trace.from().distanceTo(trace.to())>PressureBurst.SPEED+.01)return;
        Key key=new Key(trace.player(),trace.sequence(),trace.shot());
        var flight=flights.get(key);
        if(flight==null){flights.put(key,new Flight(trace,tick));}
        else if(!flight.sync(trace,tick))return;
        double distance=trace.from().distanceTo(trace.to());
        for(var point:trace.impacts())if(finite(point)){
            float delay=distance<1e-5?0:(float)Mth.clamp(trace.from().distanceTo(point)/distance,0,1);
            ripples.add(new Ripple(point,trace.direction(),tick,delay));
        }
        // Bounded lifetimes and a generous visual budget for simultaneous casts in multiplayer.
        while(flights.size()>192)flights.remove(flights.keySet().iterator().next());
        if(ripples.size()>768)ripples.subList(0,ripples.size()-768).clear();
    }
    private static boolean finite(Vec3 v){return Double.isFinite(v.x)&&Double.isFinite(v.y)&&Double.isFinite(v.z);}

    boolean active(){return !flights.isEmpty()||!ripples.isEmpty();}
    int flightCount(){return flights.size();}
    int ringCount(){return ripples.size();}
    void update(int tick){
        flights.values().removeIf(f->tick-f.received>=(f.segment.end()?3:4));
        ripples.removeIf(r->tick-r.received>=RING_TICKS+2);
    }
    void clear(){flights.clear();ripples.clear();}

    void render(ArcaneMesh mesh,Vec3 eye,int tick,float partial){
        for(var flight:flights.values()){
            float age=tick-flight.received+partial;
            Vec3 head=flight.head(age),direction=flight.segment.direction();
            if(head.distanceToSqr(eye)>72*72||head.distanceToSqr(eye)<.36)continue;
            float fade=age<1?1:Math.max(0,1-(age-1)/(flight.segment.end()?1.2F:2F));
            if(fade<=.01)continue;
            double available=flight.length(age),length=Math.min(NEEDLE_LENGTH,available);
            if(length<.06)continue;
            drawNeedle(mesh,head,direction,length,available,tick+partial,flight.segment.shot(),eye,fade);
        }
        for(var ripple:ripples){
            float age=tick-ripple.received+partial-ripple.delay;
            if(age>=0&&age<RING_TICKS&&ripple.point.distanceToSqr(eye)<64*64)drawRipple(mesh.twoSided(),ripple,age);
        }
    }

    private static Vec3 side(Vec3 axis){return axis.cross(Math.abs(axis.y)<.94?UP:EAST).normalize();}
    private static void drawNeedle(ArcaneMesh mesh,Vec3 tip,Vec3 dir,double length,double available,float time,int shot,Vec3 eye,float fade){
        Vec3 u=side(dir),v=dir.cross(u).normalize(),tail=tip.subtract(dir.scale(length));
        // Three concentric 3D water shells: soft cyan halo, compressed turquoise body and white-hot water core.
        cone(mesh,tail,dir,u,v,length,1.62,TURQUOISE,CYAN,fade*.16F);
        cone(mesh,tail,dir,u,v,length,1,TURQUOISE,CYAN,fade*.42F);
        cone(mesh,tail,dir,u,v,length,.24,CYAN,FOAM,fade*.49F);
        // A single continuous white foam helix wraps the needle, animated along the flight axis.
        var foam=mesh.twoSided();Vec3 previous=null;
        for(int i=0;i<=28;i++){
            double f=i/28.0,angle=f*Math.PI*4.7-time*.75+shot*2.1;
            double radius=.035+.16*Math.pow(Math.sin(Math.PI*f),.72);
            Vec3 point=ArcaneMesh.radial(tail.add(dir.scale(f*length)),u,v,radius,angle);
            if(previous!=null){
                Vec3 normal=eye.subtract(point).normalize();
                foam.line(previous,point,normal,.050,CYAN,fade*.22F);
                foam.line(previous,point,normal,.029,FOAM,fade*.77F);
            }
            previous=point;
        }
        if(available>length+.04){
            Vec3 wake=tip.subtract(dir.scale(available));
            mesh.cross(wake,tail,.08,TURQUOISE,fade*.24F);
            mesh.cross(wake.lerp(tail,.3),tail,.027,FOAM,fade*.45F);
        }
    }

    private static void cone(ArcaneMesh mesh,Vec3 base,Vec3 dir,Vec3 u,Vec3 v,double length,double scale,int color,int light,float alpha){
        for(int ring=0;ring<AXIAL.length-1;ring++){
            Vec3 a=base.add(dir.scale(length*AXIAL[ring])),b=base.add(dir.scale(length*AXIAL[ring+1]));
            double ra=RADII[ring]*scale,rb=RADII[ring+1]*scale;
            float aAlpha=alpha*(ring==0?.32F:1),bAlpha=alpha*(ring==AXIAL.length-2?.63F:1);
            for(int i=0;i<10;i++){
                double p=i*Math.PI*2/10,q=(i+1)*Math.PI*2/10;
                mesh.gradient(ArcaneMesh.radial(a,u,v,ra,p),ArcaneMesh.radial(a,u,v,ra,q),
                        ArcaneMesh.radial(b,u,v,rb,q),ArcaneMesh.radial(b,u,v,rb,p),color,aAlpha,light,bAlpha);
            }
        }
    }

    private static void drawRipple(ArcaneMesh mesh,Ripple ripple,float age){
        float t=age/RING_TICKS,fade=1-t;
        Vec3 axis=ripple.direction,u=side(axis),v=axis.cross(u).normalize();
        Vec3 center=ripple.point.add(axis.scale(age*.024));
        double radius=.13+.36*ProceduralPlayerPose.outCubic(t);
        mesh.ring(center,u,v,radius,age*.3,24,.054*fade+.011,TURQUOISE,fade*.30F);
        mesh.ring(center,u,v,radius,age*.3,24,.020*fade+.006,FOAM,fade*.70F);
        if(age<1.4F)mesh.glowDisc(center,u,v,.12*(1-age/1.4F),FOAM,.34F*(1-age/1.4F));
    }
}
