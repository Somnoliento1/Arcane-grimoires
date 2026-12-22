package com.arcanegrimoires.data;

import net.minecraft.world.entity.player.Player;

public interface GrimoireHolder {
    Progression arcane$progression();
    com.arcanegrimoires.storage.DimensionalStorage arcane$storage();

    static com.arcanegrimoires.storage.DimensionalStorage storage(Player player) {
        return ((GrimoireHolder) player).arcane$storage();
    }

    static Progression of(Player player) {
        return ((GrimoireHolder) player).arcane$progression();
    }
}
