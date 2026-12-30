package com.arcanegrimoires.client;

import com.arcanegrimoires.magic.Malakor;
import com.arcanegrimoires.net.MalakorCapture;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.world.phys.Vec3;
import java.util.WeakHashMap;

final class MalakorIntro {
    private static final WeakHashMap<Malakor,MalakorIntro> ACTIVE=new WeakHashMap<>();
    private MalakorCapture packet;
    private double frame,rate=1;
    private int tick;

    static void register(){
        ClientPlayNetworking.registerGlobalReceiver(MalakorCapture.ID,(packet,ctx)->{
            var world=ctx.client().level;
            if(world==null || !(world.getEntity(packet.boss()) instanceof Malakor boss)) return;
            if(packet.frame()<0){ACTIVE.remove(boss);return;}
            var sync=ACTIVE.computeIfAbsent(boss,m->new MalakorIntro());
            double current=sync.frame+(boss.tickCount-sync.tick)*sync.rate;
            double error=packet.frame()-current;
            sync.frame=sync.packet==null || Math.abs(error)>5?packet.frame():current;
            sync.rate=1+Math.clamp((packet.frame()-sync.frame)/8,-.12,.12);
            sync.tick=boss.tickCount;
            sync.packet=packet;
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc->ACTIVE.keySet().removeIf(m->m.level()!=mc.level || m.isRemoved()));
    }
    static double time(Malakor boss,float partial){
        var sync=ACTIVE.get(boss);
        if(sync==null || boss.age()>=Malakor.INTRO || sync.packet.victim()!=boss.owner()) return boss.renderTime(partial);
        return Math.min(Malakor.INTRO-.01,sync.frame+(boss.tickCount-sync.tick+partial)*sync.rate);
    }
    static Vec3 base(Malakor m,Vec3 fallback,double t){
        var sync=ACTIVE.get(m);
        return sync==null || sync.packet.victim()!=m.owner()?fallback:sync.packet.at(t);
    }
}
