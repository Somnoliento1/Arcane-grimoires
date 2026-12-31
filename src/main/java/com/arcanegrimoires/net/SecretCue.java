package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.secret.Secret;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * A ninth technique begins, or reaches one of its later parts. {@code from} is the caster's feet and {@code at} the
 * place where it happens; the client knows the rest of its times from {@link Secret}.
 */
public record SecretCue(Secret secret, int part, int caster, Vec3 from, Vec3 at) implements CustomPacketPayload {
    /** Something went wrong with the caster and what was left of it is not going to happen. */
    public static final int STOP = 255;
    private static final double RANGE = 160;
    public static final Type<SecretCue> ID = new Type<>(ArcaneGrimoires.id("secret_cue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SecretCue> CODEC = StreamCodec.of((buf, cue) -> {
        buf.writeByte(cue.secret.ordinal());
        buf.writeByte(cue.part);
        buf.writeVarInt(cue.caster);
        buf.writeVec3(cue.from);
        buf.writeVec3(cue.at);
    }, buf -> new SecretCue(Secret.at(buf.readUnsignedByte()), buf.readUnsignedByte(), buf.readVarInt(), buf.readVec3(), buf.readVec3()));

    public void send(ServerLevel level) {
        for (var viewer : PlayerLookup.around(level, at, RANGE)) {
            if (ServerPlayNetworking.canSend(viewer, ID)) { ServerPlayNetworking.send(viewer, this); }
        }
    }

    @Override public Type<SecretCue> type() { return ID; }
}
