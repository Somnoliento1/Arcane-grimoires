package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * One moment of a corrupted mage's spell that his own grimoire's cues do not cover. The meaning of the rest depends on the kind:
 * <ul>
 * <li>CINDER: where it leaves from, velocity, ticks it can fly.</li>
 * <li>CINDER_HIT: where it ended.</li>
 * <li>WHIP: the mage's feet, the way he faces, nothing.</li>
 * <li>METEOR: ground, (radius, height it falls from, 0), ticks until it lands.</li>
 * <li>AIM: nothing, the point aimed at, ticks until the discharge. Negative when he lost his aim.</li>
 * <li>DISCHARGE: from, to, nothing.</li>
 * <li>ANCHOR_AIM: his feet, the way it will go, ticks until he throws it.</li>
 * <li>ANCHOR: where it leaves from, velocity, ticks until he pulls.</li>
 * <li>ANCHOR_HIT: where it stopped, nothing, ticks until he pulls. The id is whom it caught, or -1.</li>
 * <li>TENTACLE: where it comes out, how far it reaches when it falls, ticks until it does.</li>
 * <li>WAVE: where it starts, velocity, ticks it lasts.</li>
 * <li>GEYSER: where he comes out.</li>
 * </ul>
 * The id tells apart the cinders and the tentacles of the same mage.
 */
public record MageCue(Kind kind, int mage, int id, Vec3 point, Vec3 other, int ticks) implements CustomPacketPayload {
    public enum Kind { CINDER, CINDER_HIT, WHIP, METEOR, AIM, DISCHARGE, ANCHOR_AIM, ANCHOR, ANCHOR_HIT, TENTACLE, WAVE, GEYSER }

    public static final Type<MageCue> ID = new Type<>(ArcaneGrimoires.id("mage_cue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MageCue> CODEC = StreamCodec.of((buf, cue) -> {
        buf.writeEnum(cue.kind);
        buf.writeVarInt(cue.mage);
        buf.writeVarInt(cue.id);
        buf.writeVec3(cue.point);
        buf.writeVec3(cue.other);
        buf.writeVarInt(cue.ticks);
    }, buf -> new MageCue(buf.readEnum(Kind.class), buf.readVarInt(), buf.readVarInt(), buf.readVec3(), buf.readVec3(), buf.readVarInt()));

    @Override public Type<MageCue> type() { return ID; }

    /** Tells whoever is close enough to see it. */
    public static void show(ServerLevel level, Vec3 at, CustomPacketPayload cue) {
        for (var viewer : PlayerLookup.around(level, at, 80)) {
            if (ServerPlayNetworking.canSend(viewer, cue.type())) { ServerPlayNetworking.send(viewer, cue); }
        }
    }

    public static void show(Entity mage, Kind kind, int id, Vec3 point, Vec3 other, int ticks) {
        show((ServerLevel) mage.level(), kind == Kind.AIM ? mage.position() : point, new MageCue(kind, mage.getId(), id, point, other, ticks));
    }
}
