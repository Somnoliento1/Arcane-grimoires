package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.PressureBurst;
import com.arcanegrimoires.net.ArcaneVisuals.PressureTrace;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Lances of compressed water that leave the hand with a clap and burst into a crown on every contact. */
final class PressureBurstView {
    static final double NEEDLE_LENGTH=2.05,STREAM_LENGTH=2.65;
    /** The jet is born at the eyes, but the water is only seen from the hands on. */
    private static final double HANDS=STREAM_LENGTH-NEEDLE_LENGTH;
    static final int RING_TICKS=9;
    private final Map<Key,Flight> flights=new LinkedHashMap<>();
    private final List<Ripple> ripples=new ArrayList<>();
    private record Key(int player,long sequence,int shot){}
    private final List<Muzzle> muzzles=new ArrayList<>();
    private record Muzzle(int player,Vec3 point,Vec3 direction,int shot,int received){}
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
        if(flight==null){
            flights.put(key,new Flight(trace,tick));
            if(trace.step()==0)muzzles.add(new Muzzle(trace.player(),trace.from(),trace.direction(),trace.shot(),tick));
        }
        else if(!flight.sync(trace,tick))return;
        double distance=trace.from().distanceTo(trace.to());
        for(var point:trace.impacts())if(finite(point)){
            float delay=distance<1e-5?0:(float)Mth.clamp(trace.from().distanceTo(point)/distance,0,1);
            ripples.add(new Ripple(point,trace.direction(),tick,delay));
        }
        // Bounded lifetimes and a generous visual budget for simultaneous casts in multiplayer.
        if(muzzles.size()>96)muzzles.removeFirst();
        while(flights.size()>192)flights.remove(flights.keySet().iterator().next());
        if(ripples.size()>768)ripples.subList(0,ripples.size()-768).clear();
    }
    private static boolean finite(Vec3 v){return Double.isFinite(v.x)&&Double.isFinite(v.y)&&Double.isFinite(v.z);}

    boolean active(){return !flights.isEmpty()||!ripples.isEmpty()||!muzzles.isEmpty();}
    int flightCount(){return flights.size();}
    int ringCount(){return ripples.size();}
    void update(int tick){
        flights.values().removeIf(f->tick-f.received>=(f.segment.end()?3:4));
        ripples.removeIf(r->tick-r.received>=RING_TICKS+1);
        muzzles.removeIf(m->tick-m.received>=8);
    }
    void clear(){muzzles.clear();flights.clear();ripples.clear();}

    void render(AbyssWater water,int tick,float partial){
        Vec3 eye=water.eye;
        for(var flight:flights.values()){
            float age=tick-flight.received+partial;
            Vec3 head=flight.head(age),direction=flight.segment.direction();
            if(head.distanceToSqr(eye)>72*72||head.distanceToSqr(eye)<.36)continue;
            double fade=age<1?1:Math.max(0,1-(age-1)/(flight.segment.end()?1.2:2));
            double available=flight.length(age)-HANDS;
            if(fade<=.01||available<.06)continue;
            lance(water.lightAt(head),head,direction,Math.min(NEEDLE_LENGTH,available),available,flight.segment.shot(),flight.segment.step(),fade);
        }
        for(var muzzle:muzzles){
            double t=(tick-muzzle.received+partial)/8;
            if(muzzle.point.distanceToSqr(eye)<64*64)clap(water.lightAt(muzzle.point),muzzle,t);
        }
        for(var ripple:ripples){
            double age=tick-ripple.received+partial-ripple.delay;
            if(age<0||age>=RING_TICKS||ripple.point.distanceToSqr(eye)>64*64)continue;
            Vec3 back=ripple.direction.scale(-1);
            int seed=(int)(ripple.point.x*31+ripple.point.z*17);
            water.lightAt(ripple.point).crown(ripple.point,back,.62,.62,age,RING_TICKS,seed,.95);
            water.ripple(ripple.point,back,.15+.85*AbyssWater.out(age/RING_TICKS),.28,1-age/RING_TICKS);
            water.glow(ripple.point,.55*(1-age/RING_TICKS),AbyssWater.BURST,AbyssWater.FOAM,1-age/4);
        }
    }

    private static void lance(AbyssWater water,Vec3 tip,Vec3 direction,double length,double available,int shot,int step,double fade){
        Vec3 x=AbyssWater.side(direction),y=direction.cross(x),tail=tip.subtract(direction.scale(length));
        // Heavy at the front and drawn out at the back, like a drop shot from a hose.
        water.stream(t->tail.add(direction.scale(length*t)),14,10,t->.012+.165*Math.pow(t,.8)*Math.sqrt(Math.max(0,1-Math.pow(t,7)))*(1+.10*Math.sin(t*16-water.time*2)),
                AbyssWater.WATER.tile(2,length*1.6).flow(0,-.35).dense(.72,1).lit(.9),t->fade*Math.min(1,t*4),false);
        water.stream(t->tail.add(direction.scale(length*(.25+.70*t))),8,6,t->.045*Math.sin(Math.PI*t)+.004,
                new AbyssWater.Look(AbyssWater.FOAM,AbyssWater.FOAM,.95,1,1,2,0,-.4,1),t->fade,false);
        for(int lane=0;lane<3;lane++){
            double phase=lane*AbyssWater.TURN/3-water.time*.85+shot*2.1;
            water.thread(t->{
                double r=(.05+.20*Math.sin(Math.PI*Math.min(1,t*1.1)))*(1.35-.45*t),a=phase+t*7.5;
                return tail.add(direction.scale(length*(t*1.02-.04))).add(x.scale(Math.cos(a)*r)).add(y.scale(Math.sin(a)*r));
            },20,t->.075*Math.sin(Math.PI*Math.min(1,.15+t*.85)),3,-.2,t->fade);
        }
        water.glow(tip.subtract(direction.scale(.12)),.34,AbyssWater.SHALLOW,fade*.8);
        // The trail comes apart in drops and bubbles.
        for(int i=0;i<12;i++){
            int id=shot*131+step*17+i*7;
            double back=Math.min(available,length*.55+(available-length*.2)*AbyssWater.noise(id)),loose=.05+.13*back;
            Vec3 at=tip.subtract(direction.scale(back)).add(x.scale(AbyssWater.signed(id+1)*loose)).add(y.scale(AbyssWater.signed(id+2)*loose));
            water.sprite(at,.035+.05*AbyssWater.noise(id+3),i%3==0?AbyssWater.BUBBLE:AbyssWater.DROP,i%2==0?AbyssWater.FOAM:AbyssWater.SHALLOW,fade*.95);
        }
    }

    /** The water opens in a ring as it leaves the hand. The seals of the three jets stand in a row, like the barrel of a gun. */
    private static void clap(AbyssWater water,Muzzle muzzle,double t){
        if(t<0||t>=1)return;
        boolean own=AbyssWater.through(muzzle.player);
        int turn=muzzle.shot%3;
        double ahead=(own?1.45:.70)+turn*.30,fade=(1-t)*(own?.62:.95);
        Vec3 way=muzzle.direction,x=AbyssWater.side(way),y=way.cross(x),mouth=muzzle.point.add(way.scale(ahead)),at=mouth.add(way.scale(.35*AbyssWater.out(t)));
        water.seal(mouth,x,y,(.50-turn*.11)*AbyssWater.out(t*3),muzzle.shot+water.time*(turn%2==0?.12:-.12),fade);
        water.ripple(at,way,.12+.55*AbyssWater.out(t),.22,own?.6*(1-t):1-t);
        water.spray(at,way,9,.16,.9,t*8,8,.045,muzzle.shot*7+3);
    }
}
