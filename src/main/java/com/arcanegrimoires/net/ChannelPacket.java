package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server sends a challenge or closes it. Client sends one indexed keypress, never a score. */
public record ChannelPacket(int session, int index, int value) implements CustomPacketPayload {
    public static final int OPEN = -1, CLOSE = -2, DODGE = -3, LASER = -4, STRIKE_OUT = -5, CLASH = -6;
    /** The bits of the session of a clash where its length in ticks is. */
    public static final int CLASH_TIME = 63;
    /** The seal of the corrupted scribe: how many keys strike a ring out and how long they can take. */
    public static final int STROKES = 3, STROKE_TICKS = 40;
    public static final Type<ChannelPacket> ID = new Type<>(ArcaneGrimoires.id("ultimate_nodes"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ChannelPacket> CODEC = StreamCodec.of(
            (buf, p) -> buf.writeInt(p.session).writeByte(p.index).writeByte(p.value),
            buf -> new ChannelPacket(buf.readInt(), buf.readByte(), buf.readUnsignedByte()));

    @Override public Type<ChannelPacket> type() { return ID; }
}
