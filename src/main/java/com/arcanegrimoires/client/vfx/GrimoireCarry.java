package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.AbstractGrimoire;
import net.minecraft.util.Mth;

/** Compact, reversible dimensional travel, with no visible object at rest. */
final class GrimoireCarry {
    enum Phase { HIDDEN, EMERGE, HOVER, RETURN }
    static final float OPEN_SCALE=.72F;
    record Frame(float travel,float opening,float presence,float rift) {
        static final Frame HIDDEN=new Frame(0,0,0,0);
        static final Frame HOVER=new Frame(1,1,1,0);
        float scale(){return Mth.lerp(presence,.47F,OPEN_SCALE);}
        static Frame lerp(Frame a,Frame b,float t){
            return new Frame(Mth.lerp(t,a.travel,b.travel),Mth.lerp(t,a.opening,b.opening),
                    Mth.lerp(t,a.presence,b.presence),Mth.lerp(t,a.rift,b.rift));
        }
    }
    AbstractGrimoire book;
    Phase phase=Phase.HIDDEN;
    Frame prior=Frame.HIDDEN,current=Frame.HIDDEN,start=Frame.HIDDEN;
    int age;
    boolean sound,summonSound;
    /** How much this book is casting, from 0 to 1. */
    float energy,priorEnergy;
    net.minecraft.world.phys.Vec3 renderedWorld;
    int renderedAt=-100;
    void assign(AbstractGrimoire next){
        if(book==next)return;
        book=next;renderedWorld=null;phase=Phase.HIDDEN;prior=current=start=Frame.HIDDEN;age=0;sound=summonSound=false;energy=priorEnergy=0;
    }
    /**
     * G initially opens both lanes in phase. A successful cast focuses one book;
     * the other lane starts its own return on the very same tick. Selecting a
     * different HUD tab by itself does not affect these independent animations.
     */
    static void tickLinked(GrimoireCarry[] pair,AbstractGrimoire first,AbstractGrimoire second,
                           boolean alive,boolean manifested,int focus,AbstractGrimoire castingBook){
        pair[0].assign(first);
        pair[1].assign(second);
        for(int lane=0;lane<pair.length;lane++){
            var carry=pair[lane];
            boolean wanted=alive&&carry.book!=null&&(manifested
                    ? second==null||focus==0||focus==lane+1
                    : castingBook==carry.book);
            carry.tick(wanted);
            carry.priorEnergy=carry.energy;
            carry.energy=Mth.lerp(.3F,carry.energy,castingBook!=null&&castingBook==carry.book?1:0);
        }
    }

    private void begin(Phase next){phase=next;start=current;age=0;}
    static float ease(float v){return (1-Mth.cos(Mth.PI*Mth.clamp(v,0,1)))*.5F;}
    void tick(boolean wanted){
        prior=current;sound=summonSound=false;
        if(book==null){current=Frame.HIDDEN;phase=Phase.HIDDEN;return;}
        if(wanted&&(phase==Phase.HIDDEN||phase==Phase.RETURN)){
            summonSound=true;begin(Phase.EMERGE);
        }
        if(!wanted&&(phase==Phase.HOVER||phase==Phase.EMERGE))begin(Phase.RETURN);
        switch(phase){
            case HIDDEN -> current=Frame.HIDDEN;
            case HOVER -> current=Frame.HOVER;
            case EMERGE -> {
                age++;
                float travel=ease((age-1)/6F),open=ease((age-2)/6F);
                float rift=Mth.lerp(ease(age/2F),start.rift,1)*(1-ease((age-5)/3F));
                current=new Frame(Mth.lerp(travel,start.travel,1),Mth.lerp(open,start.opening,1),
                        Mth.lerp(ease((age-1)/5F),start.presence,1),rift);
                if(age>=8){phase=Phase.HOVER;current=Frame.HOVER;}
            }
            case RETURN -> {
                age++;
                float shut=ease(age/5F),slide=ease((age-3)/6F);
                float rift=Mth.lerp(ease(age/3F),start.rift,1)*(1-ease((age-7)/3F));
                current=new Frame(Mth.lerp(slide,start.travel,0),Mth.lerp(shut,start.opening,0),
                        Mth.lerp(ease((age-5)/4F),start.presence,0),rift);
                if(age==5&&start.presence>.1F)sound=true;
                if(age>=10){phase=Phase.HIDDEN;current=Frame.HIDDEN;}
            }
        }
    }
    /** The gem wakes up as the book opens and the ring turns into place; both undo it when it leaves. */
    ArcaneBookArt.Lights lights(float partial){
        var frame=frame(partial);
        return new ArcaneBookArt.Lights(ease(frame.opening*1.5F-.5F),-1,Mth.lerp(partial,priorEnergy,energy),(1-frame.travel)*-2.6F);
    }
    Frame frame(float partial){return Frame.lerp(prior,current,Mth.clamp(partial,0,1));}
}