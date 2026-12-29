package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * One synchronized moment of Singularidad Personal.
 *
 * @param age ticks since it was cast @param radius how far the zone reaches, in blocks @param point where a projectile came in, only for CATCH @param way how it is brought down, per tick
 */
public record WellCue(Kind kind, int player, long sequence, int age, float radius, Vec3 point, Vec3 way) implements CustomPacketPayload {
    public enum Kind { STATE, END, CATCH }

    public static final Type<WellCue> ID = new Type<>(ArcaneGrimoires.id("well_cue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WellCue> CODEC = StreamCodec.of((buf, cue) -> {
        buf.writeEnum(cue.kind);
        buf.writeVarInt(cue.player);
        buf.writeVarLong(cue.sequence);
        buf.writeVarInt(cue.age);
        buf.writeFloat(cue.radius);
        buf.writeVec3(cue.point);
        buf.writeVec3(cue.way);
    }, buf -> new WellCue(buf.readEnum(Kind.class), buf.readVarInt(), buf.readVarLong(), buf.readVarInt(), buf.readFloat(), buf.readVec3(), buf.readVec3()));

    @Override public Type<WellCue> type() { return ID; }
}
