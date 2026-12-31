package com.arcanegrimoires.advancement;

import com.mojang.serialization.Codec;
import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/** What happens in a moment and leaves no trace in the bearer's own progress. */
public enum Deed implements StringRepresentable {
    CHAMPION, COLOSSUS, YETI, HERALD, COMBO, TRADE, HATCH,
    SALAMANDER, ROC, TITAN, LEVIATHAN, BEHEMOTH, HYDRA, DRAGON, WOLF, SPHINX, SOVEREIGN;

    public static final Codec<Deed> CODEC = StringRepresentable.fromEnum(Deed::values);

    @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
}
