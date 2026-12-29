package com.arcanegrimoires.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.DoorBlock;

public final class GnomeWorkshopChecks {
    private GnomeWorkshopChecks() {}

    public static void verify() {
        for (long seed = 0; seed < 20; seed++) {
            var shape = new GnomeWorkshopShape(seed);
            for (BlockPos pos : shape.blocks().keySet())
                check(pos.getX() >= GnomeWorkshopShape.WEST && pos.getX() <= GnomeWorkshopShape.EAST && pos.getZ() >= GnomeWorkshopShape.NORTH
                        && pos.getZ() <= GnomeWorkshopShape.SOUTH && pos.getY() >= 0 && pos.getY() <= GnomeWorkshopShape.TOP, "outside the box " + pos);
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                check(shape.at(x, 0, z).blocksMotion(), "floor");
                boolean roof = false;
                for (int y = 5; y <= GnomeWorkshopShape.RIDGE; y++) roof |= shape.at(x, y, z).blocksMotion();
                check(roof, "roof at " + x + " " + z);
            }
            check(shape.at(0, 1, -4).getBlock() instanceof DoorBlock && shape.at(0, 2, -4).getBlock() instanceof DoorBlock, "door");
            // A clear way from the path to the middle of the room, two blocks high.
            for (int z = GnomeWorkshopShape.NORTH; z <= 0; z++) for (int y = 1; y <= 2; y++)
                check(z == -4 || !shape.at(0, y, z).blocksMotion(), "way in at " + z);
            check(shape.at(-3, 1, -1).isAir() && shape.at(0, 2, 0).isAir(), "room for the chest and the gnome");
        }
        System.out.println("Verificado el taller del gnomo.");
    }

    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
