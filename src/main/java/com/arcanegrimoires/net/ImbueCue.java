package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * One synchronized moment of Lanzamiento Planetario. What the rest means depends on the kind:
 * <ul>
 * <li>STATE: the caster has a fist full of gravity since `age` ticks ago.</li>
 * <li>END: not any more. `value` is 1 when it went into another technique.</li>
 * <li>BLOW: the scene of the blow started `age` ticks ago, on `target`, who will be on the ground at `point`.</li>
 * <li>NAIL: `target` was driven into the ground at `point` `age` ticks ago.</li>
 * <li>WAVE: a technique with more gravity than usual, that reaches `value` blocks around `point`.</li>
 * </ul>
 */
public record ImbueCue(Kind kind, int player, int age, int target, Vec3 point, float value) implements CustomPacketPayload {
    public enum Kind { STATE, END, BLOW, NAIL, WAVE }

    public static final Type<ImbueCue> ID = new Type<>(ArcaneGrimoires.id("imbue_cue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ImbueCue> CODEC = StreamCodec.of((buf, cue) -> {
        buf.writeEnum(cue.kind);
        buf.writeVarInt(cue.player);
        buf.writeVarInt(cue.age);
        buf.writeVarInt(cue.target);
        buf.writeVec3(cue.point);
        buf.writeFloat(cue.value);
    }, buf -> new ImbueCue(buf.readEnum(Kind.class), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVec3(), buf.readFloat()));

    @Override public Type<ImbueCue> type() { return ID; }
}
