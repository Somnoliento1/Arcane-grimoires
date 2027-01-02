package com.arcanegrimoires.duel;

import com.arcanegrimoires.ArcaneGrimoires;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * One stroke of a duel. The client draws the warning for {@code delay} ticks and then the blow, so what is seen on the
 * ground is exactly what is going to hit.
 */
public record DuelCue(Shape shape, int caster, int guardian, Vec3 at, Vec3 end, float radius, float inner, int delay, int life)
        implements CustomPacketPayload {
    public enum Shape {
        /** at, radius. */ CIRCLE,
        /** at to end, radius is half its width. Of steel: a gust, or a row of falling swords when inner is not 0. */ LINE,
        /** Safe within inner, struck as far as radius. */ DONUT,
        /** Grows from at to radius during its life. */ WAVE,
        /** Burns during its whole life. */ ZONE,
        /** end = (first angle, turn per tick, hands); radius is their length. */ HANDS,
        /** end is the way it faces. */ SWEEP,
        /** Drags towards its middle during its whole life. */ PULL,
        BLINK, SEED,
        /** Something broke: a shell, a reflection, a moon, a seed. */ SHATTER,
        /** Half of a disc of that radius; end looks towards the half that is struck. */ HALF,
        /** An oval door in the air; end is the way it faces. */ GATE,
        /** A crack that has to be closed by standing on it; end.x is its number. */ SEAM,
        /** The sky goes black over that radius; with inner over 0 it clears up again. */ NIGHT,
        /** A slice of a dial; end is the way it opens and inner half of its angle. */ WEDGE,
        /** The face of a clock whose hand waits for inner ticks and goes from the angle end.x to end.y during its delay; end.z over 0 when it runs backwards. */ DIAL,
        /** A star that bursts over the whole radius. Only what lies behind a rock is spared: end = (first angle, distance, how many), inner = half the width of a shadow. */ NOVA,
        /** Moons that leave the middle turning: end = (first angle, turn per tick, how many); from inner to radius during its life. */ ORBIT,
        /** A ring that follows somebody during its delay; end.x is who. */ TRACK
    }

    /** The colours of the Herald come after those of the guardians. */
    public static final int RUPTURE = Guardian.values().length;
    /** Phantom Steel has no guardian: what it looks like comes from Saber. */
    public static final int STEEL = RUPTURE + 1;

    /** How much longer the floor remembers the blows of the corrupted scribe. */
    public static final int LINGER = 18;

    private static final Shape[] SHAPES = Shape.values();
    public static final Type<DuelCue> ID = new Type<>(ArcaneGrimoires.id("duel_cue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DuelCue> CODEC = StreamCodec.of((buf, cue) -> {
        buf.writeByte(cue.shape.ordinal());
        buf.writeVarInt(cue.caster);
        buf.writeByte(cue.guardian);
        buf.writeVec3(cue.at);
        buf.writeVec3(cue.end);
        buf.writeFloat(cue.radius);
        buf.writeFloat(cue.inner);
        buf.writeVarInt(cue.delay);
        buf.writeVarInt(cue.life);
    }, buf -> new DuelCue(SHAPES[Math.floorMod(buf.readByte(), SHAPES.length)], buf.readVarInt(), buf.readUnsignedByte(), buf.readVec3(), buf.readVec3(),
            buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readVarInt()));

    void send(ServerLevel level) {
        for (var viewer : PlayerLookup.around(level, at, 72)) {
            if (ServerPlayNetworking.canSend(viewer, ID)) { ServerPlayNetworking.send(viewer, this); }
        }
    }

    @Override public Type<DuelCue> type() { return ID; }
}
