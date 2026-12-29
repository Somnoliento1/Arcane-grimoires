package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.ElementalCombos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** An elemental combo: the centers of the electrocuted enemies in order, or the heart of the steam. */
public record ComboCue(ElementalCombos.Combo combo, List<Vec3> points) implements CustomPacketPayload {
    public static final Type<ComboCue> ID = new Type<>(ArcaneGrimoires.id("combo_cue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ComboCue> CODEC = StreamCodec.of((buf, cue) -> {
        buf.writeEnum(cue.combo);
        buf.writeCollection(cue.points, (out, point) -> out.writeVec3(point));
    }, buf -> new ComboCue(buf.readEnum(ElementalCombos.Combo.class), buf.readList(in -> in.readVec3())));

    @Override public Type<ComboCue> type() { return ID; }
}
