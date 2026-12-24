package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.Cast;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * One synchronized moment of an Acero Fantasmal ability. The meaning of a, b and c depends on the kind:
 * <ul>
 * <li>DAGGER: from, to, step, 1 if it struck something.</li>
 * <li>STEP: planted tip, thrower's eyes, flight ticks.</li>
 * <li>SWORDS: direction of the blocked hit or zero, charges, remaining ticks.</li>
 * <li>GUILLOTINE: ground, facing, delay, flight.</li>
 * <li>STORM: age, 1 while firing.</li>
 * <li>ARSENAL: remaining ticks.</li>
 * <li>THROW: crown slot, flight ticks, target id; from the crown to the target.</li>
 * <li>SLASH: eyes, end of the cut, travel ticks.</li>
 * <li>FORGE: center, caster's heading, age, stage, tick at which the final sword began to fall.</li>
 * <li>FORGE_MARK: marked ground, ticks until it erupts.</li>
 * <li>TWIN_STATE: center or tip, heading, state, ticks in that state, sword whose turn it is.</li>
 * <li>TWIN_SWING: wielder, nothing, sword that sweeps, sword that goes next.</li>
 * <li>TWIN_GUARD: wielder, side of the stopped hit, sword that stopped it.</li>
 * <li>TWIN_FINALE: tip and heading of the drill, ticks in flight.</li>
 * </ul>
 */
public record SteelCue(Kind kind, int player, long sequence, Vec3 point, Vec3 other, int a, int b, int c) implements CustomPacketPayload {
    public enum Kind { DAGGER, STEP, SWORDS, GUILLOTINE, STORM, ARSENAL, THROW, SLASH, FORGE, FORGE_MARK,
            TWIN_STATE, TWIN_SWING, TWIN_GUARD, TWIN_FINALE }

    public static final Type<SteelCue> ID = new Type<>(ArcaneGrimoires.id("steel_cue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SteelCue> CODEC = StreamCodec.of((buf, cue) -> {
        buf.writeEnum(cue.kind);
        buf.writeVarInt(cue.player);
        buf.writeVarLong(cue.sequence);
        buf.writeVec3(cue.point);
        buf.writeVec3(cue.other);
        buf.writeVarInt(cue.a);
        buf.writeVarInt(cue.b);
        buf.writeVarInt(cue.c);
    }, buf -> new SteelCue(buf.readEnum(Kind.class), buf.readVarInt(), buf.readVarLong(), buf.readVec3(), buf.readVec3(),
            buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

    @Override public Type<SteelCue> type() { return ID; }

    /** Position and velocity of one guided blade. A struck blade reports its impact point and disappears. */
    public record Blade(int index, Vec3 point, Vec3 velocity, boolean struck) {}

    /** Every blade of a storm that is in the air, sent together to keep the packet count low. */
    public record Flock(int player, long sequence, List<Blade> blades) implements CustomPacketPayload {
        public static final int MAX_BLADES = 48;
        public static final Type<Flock> ID = new Type<>(ArcaneGrimoires.id("steel_flock"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Flock> CODEC = StreamCodec.of((buf, flock) -> {
            buf.writeVarInt(flock.player);
            buf.writeVarLong(flock.sequence);
            buf.writeByte(flock.blades.size());
            for (Blade blade : flock.blades) {
                buf.writeByte(blade.index);
                buf.writeVec3(blade.point);
                buf.writeFloat((float) blade.velocity.x);
                buf.writeFloat((float) blade.velocity.y);
                buf.writeFloat((float) blade.velocity.z);
                buf.writeBoolean(blade.struck);
            }
        }, buf -> {
            int player = buf.readVarInt();
            long sequence = buf.readVarLong();
            int size = Math.min(MAX_BLADES, buf.readUnsignedByte());
            var blades = new ArrayList<Blade>(size);
            for (int i = 0; i < size; i++) {
                blades.add(new Blade(buf.readUnsignedByte(), buf.readVec3(),
                        new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat()), buf.readBoolean()));
            }
            return new Flock(player, sequence, blades);
        });
        @Override public Type<Flock> type() { return ID; }
    }

    public static SteelCue of(Cast cast, Kind kind, Vec3 point, Vec3 other, int a, int b, int c) {
        return new SteelCue(kind, cast.player.getId(), cast.visualSequence, point, other, a, b, c);
    }

    public static void send(Cast cast, Kind kind, Vec3 point, Vec3 other, int a, int b, int c) {
        ArcaneVisuals.steel(cast, point, of(cast, kind, point, other, a, b, c));
    }

    public static void sendAroundCaster(Cast cast, SteelCue cue) { ArcaneVisuals.steel(cast, cast.player.position(), cue); }
}
