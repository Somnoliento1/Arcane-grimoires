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
 * <li>HIT: where a shot ended, any of them.</li>
 * <li>WHIP: the mage's feet, the way he faces, nothing.</li>
 * <li>METEOR: ground, (radius, height it falls from, 0), ticks until it lands.</li>
 * <li>AIM: nothing, the point aimed at, ticks until the discharge. Negative when he lost his aim.</li>
 * <li>DISCHARGE: from, to, nothing.</li>
 * <li>TENTACLE: where it comes out, how far it reaches when it falls, ticks until it does.</li>
 * <li>WAVE: where it starts, velocity, ticks it lasts.</li>
 * <li>GEYSER: where he comes out.</li>
 * <li>GUST, ICICLE, DARK_CUT: as CINDER.</li>
 * <li>CYCLONE: where it starts, how much it advances each tick, ticks it lasts.</li>
 * <li>REPULSE: center.</li>
 * <li>FEATHERS: hand, aim, ticks until they are back.</li>
 * <li>ROOTS: from, to, ticks they take.</li>
 * <li>SEED: hand, ground, ticks in the air.</li>
 * <li>BRAMBLE: center, nothing, ticks it lasts.</li>
 * <li>NOVA: center.</li>
 * <li>ICEFALL: ground, (0, height it falls from, 0), ticks until it lands.</li>
 * <li>SWEEP: the mage's feet, the way he faces.</li>
 * <li>SNARE: ground, nothing, ticks until the chains come out.</li>
 * <li>CHAINS: ground, nothing, ticks they hold. The id is the one of who they caught.</li>
 * <li>HOLE: center, nothing, ticks until it collapses.</li>
 * <li>CRAWL: from, to, ticks.</li>
 * <li>CLAWS, CAGE: ground, nothing, ticks until they close.</li>
 * <li>THRUST: from, to.</li>
 * </ul>
 * Otherwise the id tells apart the shots and the tentacles of the same mage.
 */
public record MageCue(Kind kind, int mage, int id, Vec3 point, Vec3 other, int ticks) implements CustomPacketPayload {
    public enum Kind { CINDER, HIT, WHIP, METEOR, AIM, DISCHARGE, TENTACLE, WAVE, GEYSER,
        GUST, CYCLONE, REPULSE, FEATHERS, ROOTS, SEED, BRAMBLE, ICICLE, NOVA, ICEFALL, SWEEP, DARK_CUT, SNARE, CHAINS, HOLE, CRAWL, CLAWS, CAGE, THRUST }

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
