package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.Cast;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * One synchronized moment of a Relámpago Carmesí ability. The meaning of a, b and c depends on the kind:
 * <ul>
 * <li>CHARGE: target id, charges it carries now, ticks they last. The point is where they were spent.</li>
 * <li>CHAIN: from, to, target id, place in the chain, ticks until it jumps.</li>
 * <li>BLINK: from, to, 1 if it ended behind a charged enemy.</li>
 * <li>FIELD: remaining ticks, projectiles held.</li>
 * <li>CATCH: where a projectile stopped, the way it was going, its id.</li>
 * <li>RETURN: where a projectile leaves from, its new heading, its id.</li>
 * <li>SHOCK: from the field to whoever touched it.</li>
 * <li>SPEARS: spears still to be thrown, one bit each, ticks they wait.</li>
 * <li>THROW: start, velocity, spear, ticks it can fly.</li>
 * <li>ROD: tip, heading, spear, ticks it stands (0 removes it).</li>
 * <li>ROD_HIT: rod or its arc, whoever crossed it.</li>
 * <li>OVERLOAD: center, radius in centimetres.</li>
 * <li>CONVULSE: target id, ticks, 1 if it will burst at the end.</li>
 * <li>BURST: center of the explosion, radius in centimetres.</li>
 * <li>GOD: remaining ticks.</li>
 * <li>TRAIL: from, to, ticks it burns.</li>
 * <li>BOLT: ground, radius in centimetres, ticks until it falls, style.</li>
 * <li>STORM: feet, facing, age (negative cancels it), ticks of the whole storm.</li>
 * </ul>
 */
public record CrimsonCue(Kind kind, int player, long sequence, Vec3 point, Vec3 other, int a, int b, int c) implements CustomPacketPayload {
    public enum Kind { CHARGE, CHAIN, BLINK, FIELD, CATCH, RETURN, SHOCK, SPEARS, THROW, ROD, ROD_HIT, OVERLOAD, CONVULSE,
            BURST, GOD, TRAIL, BOLT, STORM }

    /** How a falling bolt looks: one of the storm, the great one of the judgment, one of its echoes, or a blow of the thunder god. */
    public static final int STORM_BOLT = 0, JUDGMENT_BOLT = 1, ECHO_BOLT = 2, BLOW_BOLT = 3;

    public static final Type<CrimsonCue> ID = new Type<>(ArcaneGrimoires.id("crimson_cue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CrimsonCue> CODEC = StreamCodec.of((buf, cue) -> {
        buf.writeEnum(cue.kind);
        buf.writeVarInt(cue.player);
        buf.writeVarLong(cue.sequence);
        buf.writeVec3(cue.point);
        buf.writeVec3(cue.other);
        buf.writeVarInt(cue.a);
        buf.writeVarInt(cue.b);
        buf.writeVarInt(cue.c);
    }, buf -> new CrimsonCue(buf.readEnum(Kind.class), buf.readVarInt(), buf.readVarLong(), buf.readVec3(), buf.readVec3(),
            buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

    @Override public Type<CrimsonCue> type() { return ID; }

    public static CrimsonCue of(Cast cast, Kind kind, Vec3 point, Vec3 other, int a, int b, int c) {
        return new CrimsonCue(kind, cast.player.getId(), cast.visualSequence, point, other, a, b, c);
    }

    public static void send(Cast cast, Kind kind, Vec3 point, Vec3 other, int a, int b, int c) {
        ArcaneVisuals.crimson(cast, point, of(cast, kind, point, other, a, b, c));
    }

    public static void aroundCaster(Cast cast, CrimsonCue cue) { ArcaneVisuals.crimson(cast, cast.player.position(), cue); }
}
