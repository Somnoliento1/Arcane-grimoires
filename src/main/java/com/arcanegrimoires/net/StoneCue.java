package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.Cast;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * One synchronized moment of a Roca Primordial ability. The meaning of a and b depends on the kind:
 * <ul>
 * <li>PILLAR: bottom center, nothing, height, remaining ticks.</li>
 * <li>SHATTER: bottom center, nothing, height, 0 when it wore out, 1 when something broke it and 2 when it was pulled out whole.</li>
 * <li>SPIKE: ground, heading, index in the line.</li>
 * <li>ROCK: from, to, step (-1 while it is being torn off), 1 if it struck something.</li>
 * <li>HAMMER: ground, (heading x, power, heading z), phase, ticks in that phase.</li>
 * <li>ECHO: ground, (radius, 0, 0).</li>
 * <li>WAVE: center of the ring of raised ground.</li>
 * <li>QUAKE: ground, (radius, 0, 0), remaining ticks. Repeated with every jolt.</li>
 * <li>SKIN: wearer, (how cracked, 0, 0), remaining ticks or 0 when it falls off, 1 after a blow.</li>
 * <li>CAGE: ground, (width, height, 1 when it was crushed), phase, ticks in that phase.</li>
 * <li>VEIN: foot of the pillar, the cage it feeds on, ticks it lasts.</li>
 * <li>RIFT: middle of one step of the crack, (heading x, half its width, heading z), ticks until it opens, ticks until it shuts.
 *     For the whole fault at once: -1 to close it, or -2 and the ticks since it began.</li>
 * <li>LANCE: from, to, step of a pillar in the air, 1 if it struck something.</li>
 * </ul>
 * The state is the local rock the piece is made of.
 */
public record StoneCue(Kind kind, int player, long id, Vec3 point, Vec3 other, BlockState stone, int a, int b)
        implements CustomPacketPayload {
    public enum Kind { PILLAR, SHATTER, SPIKE, ROCK, HAMMER, ECHO, WAVE, QUAKE, SKIN, CAGE, VEIN, LANCE, RIFT }

    public static final Type<StoneCue> ID = new Type<>(ArcaneGrimoires.id("stone_cue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StoneCue> CODEC = StreamCodec.of((buf, cue) -> {
        buf.writeEnum(cue.kind);
        buf.writeVarInt(cue.player);
        buf.writeVarLong(cue.id);
        buf.writeVec3(cue.point);
        buf.writeVec3(cue.other);
        buf.writeVarInt(Block.getId(cue.stone));
        buf.writeVarInt(cue.a);
        buf.writeVarInt(cue.b);
    }, buf -> new StoneCue(buf.readEnum(Kind.class), buf.readVarInt(), buf.readVarLong(), buf.readVec3(), buf.readVec3(),
            Block.stateById(buf.readVarInt()), buf.readVarInt(), buf.readVarInt()));

    @Override public Type<StoneCue> type() { return ID; }

    public static void send(Cast cast, Kind kind, long id, Vec3 point, Vec3 other, BlockState stone, int a, int b) {
        ArcaneVisuals.stone(cast, point, new StoneCue(kind, cast.player.getId(), id, point, other, stone, a, b));
    }
}
