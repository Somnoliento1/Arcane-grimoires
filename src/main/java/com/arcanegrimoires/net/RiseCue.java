package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.RaisedGround.Rider;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * A piece of ground that goes up with its enemies in Inversión de Gravedad. Sent when it breaks loose, and again if it has to come
 * down before its time.
 *
 * @param age ticks since it was cast @param fall tick in which it starts to come down @param lift blocks that it goes up
 */
public record RiseCue(long id, int caster, int age, int fall, float lift, List<Rider> riders) implements CustomPacketPayload {
    public static final Type<RiseCue> ID = new Type<>(ArcaneGrimoires.id("rise_cue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RiseCue> CODEC = StreamCodec.of((buf, cue) -> {
        buf.writeVarLong(cue.id);
        buf.writeVarInt(cue.caster);
        buf.writeVarInt(cue.age);
        buf.writeVarInt(cue.fall);
        buf.writeFloat(cue.lift);
        buf.writeCollection(cue.riders, (out, rider) -> {
            out.writeVarInt(rider.entity());
            out.writeVec3(rider.spot());
            out.writeFloat(rider.above());
            out.writeFloat(rider.width());
        });
    }, buf -> new RiseCue(buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readFloat(),
            buf.readList(in -> new Rider(in.readVarInt(), in.readVec3(), in.readFloat(), in.readFloat()))));

    @Override public Type<RiseCue> type() { return ID; }
}
