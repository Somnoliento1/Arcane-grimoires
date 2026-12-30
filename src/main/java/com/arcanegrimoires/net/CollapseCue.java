package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.GravityCollapse.Body;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The scene of Colapso Gravitacional Supremo. Sent once, and again if it ends before its time.
 *
 * @param age ticks since it began @param end tick in which the enemies are let go
 * @param from where the caster is @param floor where they hit the ground @param core where they are crushed
 * @param solid whether there is any ground there @param power how much bigger everything is thanks to the trial
 */
public record CollapseCue(long id, int caster, int age, int end, Vec3 from, Vec3 floor, Vec3 core, boolean solid, float power, List<Body> bodies) implements CustomPacketPayload {
    public static final Type<CollapseCue> ID = new Type<>(ArcaneGrimoires.id("collapse_cue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CollapseCue> CODEC = StreamCodec.of((buf, cue) -> {
        buf.writeVarLong(cue.id);
        buf.writeVarInt(cue.caster);
        buf.writeVarInt(cue.age);
        buf.writeVarInt(cue.end);
        buf.writeVec3(cue.from);
        buf.writeVec3(cue.floor);
        buf.writeVec3(cue.core);
        buf.writeBoolean(cue.solid);
        buf.writeFloat(cue.power);
        buf.writeCollection(cue.bodies, (out, body) -> {
            out.writeVarInt(body.entity());
            out.writeVec3(body.from());
            out.writeVec3(body.slot());
            out.writeVec3(body.land());
            out.writeFloat(body.over());
            out.writeFloat(body.width());
            out.writeFloat(body.height());
        });
    }, buf -> new CollapseCue(buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVec3(), buf.readVec3(), buf.readVec3(), buf.readBoolean(), buf.readFloat(),
            buf.readList(in -> new Body(in.readVarInt(), in.readVec3(), in.readVec3(), in.readVec3(), in.readFloat(), in.readFloat(), in.readFloat()))));

    @Override public Type<CollapseCue> type() { return ID; }
}
