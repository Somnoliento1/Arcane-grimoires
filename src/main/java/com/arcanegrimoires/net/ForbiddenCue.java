package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * The mark of a forbidden page: the black seal under its caster, a burst of ink where the technique lands,
 * or the wound that stays open from one point to another.
 */
public record ForbiddenCue(int caster, Vec3 at, Vec3 end, float radius, int color) implements CustomPacketPayload {
    public static final int NOBODY = -1;
    public static final Type<ForbiddenCue> ID = new Type<>(ArcaneGrimoires.id("forbidden_cue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ForbiddenCue> CODEC = StreamCodec.of((buf, cue) -> {
        buf.writeInt(cue.caster);
        buf.writeVec3(cue.at);
        buf.writeVec3(cue.end);
        buf.writeFloat(cue.radius);
        buf.writeInt(cue.color);
    }, buf -> new ForbiddenCue(buf.readInt(), buf.readVec3(), buf.readVec3(), buf.readFloat(), buf.readInt()));

    public static ForbiddenCue cast(LivingEntity caster, int color) { return new ForbiddenCue(caster.getId(), caster.position(), caster.position(), 1.5F, color); }
    public static ForbiddenCue burst(Vec3 at, double radius, int color) { return new ForbiddenCue(NOBODY, at, at, (float) radius, color); }
    public static ForbiddenCue wound(Vec3 from, Vec3 to, double width, int color) { return new ForbiddenCue(NOBODY, from, to, (float) width, color); }

    @Override public Type<ForbiddenCue> type() { return ID; }
}
