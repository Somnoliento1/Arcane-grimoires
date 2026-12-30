package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.Malakor;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

// A single clock and the two collision-tested endpoints drive both the victim and the fists.
public record MalakorCapture(int boss,int victim,int frame,Vec3 from,Vec3 wall) implements CustomPacketPayload {
    public static final Type<MalakorCapture> ID=new Type<>(ArcaneGrimoires.id("malakor_capture"));
    public static final StreamCodec<RegistryFriendlyByteBuf,MalakorCapture> CODEC=StreamCodec.of(
        (b,p)->b.writeInt(p.boss).writeInt(p.victim).writeInt(p.frame)
                .writeDouble(p.from.x).writeDouble(p.from.y).writeDouble(p.from.z)
                .writeDouble(p.wall.x).writeDouble(p.wall.y).writeDouble(p.wall.z),
        b->new MalakorCapture(b.readInt(),b.readInt(),b.readInt(),
                new Vec3(b.readDouble(),b.readDouble(),b.readDouble()),
                new Vec3(b.readDouble(),b.readDouble(),b.readDouble())));
    public Type<MalakorCapture> type(){return ID;}
    public void send(Malakor m){
        for(var viewer:PlayerLookup.tracking(m))
            if(ServerPlayNetworking.canSend(viewer,ID)) ServerPlayNetworking.send(viewer,this);
    }
    public Vec3 at(double t){
        double f=1-Math.pow(1-Math.clamp((t-30)/4,0.,1.),2);
        return from.lerp(wall,f);
    }
}
