package com.arcanegrimoires.client.vfx;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;

/** The same cracks that the game draws on a block that is being mined, for a while. The blocks themselves are never touched. */
final class GroundCracks {
    private record Crack(int id, BlockPos pos, int until) {}

    private static final int FIRST = 0x5B000000;
    private static final List<Crack> CRACKS = new ArrayList<>();
    private static int next = FIRST;

    private GroundCracks() {}

    /** @param depth from 0 to 9, and nothing below that @param until the tick in which it heals */
    static void add(ClientLevel level, BlockPos pos, int depth, int until) {
        if (depth < 0 || level.getBlockState(pos).isAir()) { return; }
        if (++next > FIRST + 0xFFFFFF) { next = FIRST; }
        Minecraft.getInstance().levelRenderer.destroyBlockProgress(next, pos, Math.min(depth, 9));
        CRACKS.add(new Crack(next, pos, until));
    }

    static void tick(int tick) {
        CRACKS.removeIf(crack -> {
            if (tick < crack.until) { return false; }
            heal(crack);
            return true;
        });
    }

    static void clear() {
        CRACKS.forEach(GroundCracks::heal);
        CRACKS.clear();
    }

    private static void heal(Crack crack) { Minecraft.getInstance().levelRenderer.destroyBlockProgress(crack.id, crack.pos, -1); }
}
