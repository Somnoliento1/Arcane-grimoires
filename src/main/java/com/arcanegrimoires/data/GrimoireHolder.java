package com.arcanegrimoires.data;

import net.minecraft.world.entity.player.Player;

public interface GrimoireHolder {
    Progression arcane$progression();
    com.arcanegrimoires.storage.DimensionalStorage arcane$storage();
    com.arcanegrimoires.charm.CharmSlots arcane$charms();

    static com.arcanegrimoires.charm.CharmSlots charms(Player player) {
        return ((GrimoireHolder) player).arcane$charms();
    }

    static com.arcanegrimoires.storage.DimensionalStorage storage(Player player) {
        return ((GrimoireHolder) player).arcane$storage();
    }

    static Progression of(Player player) {
        return ((GrimoireHolder) player).arcane$progression();
    }
}
