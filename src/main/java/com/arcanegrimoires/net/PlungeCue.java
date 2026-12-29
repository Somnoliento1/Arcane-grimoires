package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.Plunge.Body;
import com.arcanegrimoires.magic.Plunge.Slab;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Where everyone falls in Presión de 100G. Sent with every order, and again if they are let go before their time.
 *
 * @param turn how many times they have been sent somewhere else @param age ticks since this order @param end tick in which they are let go
 */
public record PlungeCue(long id, int caster, int turn, int age, int end, List<Body> bodies, List<Slab> slabs) implements CustomPacketPayload {
    public static final Type<PlungeCue> ID = new Type<>(ArcaneGrimoires.id("plunge_cue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PlungeCue> CODEC = StreamCodec.of((buf, cue) -> {
        buf.writeVarLong(cue.id);
        buf.writeVarInt(cue.caster);
        buf.writeVarInt(cue.turn);
        buf.writeVarInt(cue.age);
        buf.writeVarInt(cue.end);
        buf.writeCollection(cue.bodies, (out, body) -> {
            out.writeVarInt(body.entity());
            out.writeVec3(body.from());
            out.writeVec3(body.way());
            out.writeFloat(body.far());
            out.writeByte(body.wall() == null ? -1 : body.wall().get3DDataValue());
            out.writeVarInt(body.pile());
            out.writeVarInt(body.rise().length);
            for (float height : body.rise()) { out.writeFloat(height); }
            out.writeFloat(body.width());
            out.writeFloat(body.height());
        });
        buf.writeCollection(cue.slabs, (out, slab) -> {
            out.writeByte(slab.toward().get3DDataValue());
            out.writeVarInt(slab.plane());
            out.writeVarInt(slab.left());
            out.writeVarInt(slab.right());
            out.writeVarInt(slab.tall());
            out.writeDouble(slab.ground());
        });
    }, buf -> new PlungeCue(buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readList(in -> {
        int entity = in.readVarInt();
        var from = in.readVec3();
        var way = in.readVec3();
        float far = in.readFloat();
        int wall = in.readByte(), pile = in.readVarInt();
        var rise = new float[Math.min(in.readVarInt(), 256)];
        for (int i = 0; i < rise.length; i++) { rise[i] = in.readFloat(); }
        return new Body(entity, from, way, far, wall < 0 ? null : Direction.from3DDataValue(wall), pile, rise, in.readFloat(), in.readFloat());
    }), buf.readList(in -> new Slab(Direction.from3DDataValue(in.readByte()), in.readVarInt(), in.readVarInt(), in.readVarInt(), in.readVarInt(), in.readDouble()))));

    @Override public Type<PlungeCue> type() { return ID; }
}
