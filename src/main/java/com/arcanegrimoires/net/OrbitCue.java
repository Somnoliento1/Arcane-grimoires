package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * One synchronized moment of Órbita Defensiva. `left` has one bit for every stone that still goes around. The rest depends on the kind:
 * <ul>
 * <li>STATE: age of the orbit. When it ends, the stones that were left drop.</li>
 * <li>GUARD: stone that stopped a hit, and where, from the feet of the caster.</li>
 * <li>DRAW: stone that is about to be thrown.</li>
 * <li>THROW: stone that flies, from where, and how far it goes per tick. Sent again when a portal moves it.</li>
 * <li>HIT: stone that broke, and where.</li>
 * </ul>
 */
public record OrbitCue(Kind kind, int player, long sequence, int left, int value, Vec3 point, Vec3 way) implements CustomPacketPayload {
    /** Added to `left` when the stones carry the gravity of Lanzamiento Planetario. */
    public static final int HEAVY = 1 << 7;
    public enum Kind { STATE, END, GUARD, DRAW, THROW, HIT }

    public static final Type<OrbitCue> ID = new Type<>(ArcaneGrimoires.id("orbit_cue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OrbitCue> CODEC = StreamCodec.of((buf, cue) -> {
        buf.writeEnum(cue.kind);
        buf.writeVarInt(cue.player);
        buf.writeVarLong(cue.sequence);
        buf.writeByte(cue.left);
        buf.writeVarInt(cue.value);
        buf.writeVec3(cue.point);
        buf.writeVec3(cue.way);
    }, buf -> new OrbitCue(buf.readEnum(Kind.class), buf.readVarInt(), buf.readVarLong(), buf.readUnsignedByte(), buf.readVarInt(),
            buf.readVec3(), buf.readVec3()));

    public int stones() { return left & ~HEAVY; }
    public boolean heavy() { return (left & HEAVY) != 0; }
    @Override public Type<OrbitCue> type() { return ID; }
}
