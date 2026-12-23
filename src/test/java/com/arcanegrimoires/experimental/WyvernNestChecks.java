package com.arcanegrimoires.experimental;

import java.io.IOException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public final class WyvernNestChecks {
    private WyvernNestChecks() {}

    public static void verify() throws IOException {
        verifyBrood();
        check(WyvernNestStructure.chooseFloor(119, 320, (x, z) -> 119) == -1, "lowland");
        check(WyvernNestStructure.chooseFloor(120, 320, (x, z) -> 120) == 120, "threshold");
        check(WyvernNestStructure.chooseFloor(450, 640, (x, z) -> 450 + x / 4) == 450, "tall world");
        check(WyvernNestStructure.chooseFloor(160, 320, (x, z) -> x > 17 ? 80 : 160) == -1, "cliff");
        check(WyvernNestStructure.chooseFloor(160, 320, (x, z) -> x == 0 && z == 11 ? 180 : 160) == -1, "spire");
        check(WyvernNestStructure.chooseFloor(310, 320, (x, z) -> 310) == -1, "ceiling");
        try (var in = WyvernNestChecks.class.getResourceAsStream("/data/arcane_grimoires/structure/wyvern_nest.nbt")) {
            check(in != null, "template");
            var tag = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            var entities = tag.getList("entities", Tag.TAG_COMPOUND);
            check(entities.size() == 1 && entities.getCompound(0).getCompound("nbt").getList("Tags", Tag.TAG_STRING)
                    .getString(0).equals("arcane_grimoires.wyvern_nest"), "single flock marker");
            var template = new StructureTemplate();
            template.load(BuiltInRegistries.BLOCK.asLookup(), tag);
            var pivot = new BlockPos(29, 0, 29);
            for (Rotation rotation : Rotation.values()) {
                var settings = new StructurePlaceSettings().setRotationPivot(pivot).setRotation(rotation);
                check(template.filterBlocks(BlockPos.ZERO, settings, Blocks.CAMPFIRE).size() == 38, "campfires");
                var air = new java.util.HashSet<BlockPos>();
                for (var info : template.filterBlocks(BlockPos.ZERO, settings, Blocks.AIR)) air.add(info.pos());
                for (int x : new int[]{-3, 3}) for (int z : new int[]{-3, 3}) {
                    for (var pos : BlockPos.betweenClosed(pivot.offset(x-2, 3, z-2), pivot.offset(x+2, 7, z+2)))
                        check(air.contains(pos), "obstructed roost " + pos);
                }
            }
        }
        System.out.println("Verificado el nido en cuatro orientaciones, pendientes, acantilados y montañas de altura ampliada.");
    }

    private static void verifyBrood() {
        for (int adults = 2; adults <= 4; adults++) {
            int occupied = 0, doubles = 0;
            for (int roll = 0; roll < 100; roll++) {
                int eggs = WyvernBrood.eggs(adults, roll);
                if (eggs > 0) occupied++;
                if (eggs == 2) doubles++;
            }
            check(occupied == 20 && doubles == (adults == 4 ? 5 : 0), "clutch odds");
        }
        var child = new WyvernBrood();
        var tag = new net.minecraft.nbt.CompoundTag();
        child.load(tag);
        check(child.age == WyvernBrood.ADULT && child.build == 1, "legacy adults");
        long now = 1_800_000_000_000L;
        check(WyvernBrood.hatchTime(tag, now) == now + 1_200_000L, "20 real minutes");
        tag.putInt("Incubated", 3000);
        check(WyvernBrood.hatchTime(tag, now) == now + 600_000L, "legacy egg half incubated");
        tag.putLong("WyvernHatchAt", now + 5000);
        check(WyvernBrood.hatchTime(tag, now + 6000) == now + 5000, "deadline survives reload");
        tag.putInt("WyvernAge", 18000);
        child.load(tag);
        check(child.age == 78000, "adult remains adult");
        tag.putInt("WyvernAge", 12600);
        child.load(tag);
        check(child.age == 60000, "legacy juvenile halfway");
        tag.putInt("WyvernAge", 3600);
        child.load(tag);
        check(child.age == 21000, "legacy baby halfway");

        child.age = 0;
        for (int i = 0; i < WyvernBrood.GRACE + 99; i++) check(!child.tick(), "early starvation");
        check(child.tick() && child.age == 0, "hungry baby");
        check(child.feed() && child.feed() && !child.feed(), "food capacity");
        child.save(tag);
        child = new WyvernBrood();
        child.load(tag);
        for (int i = 0; i < 42000; i++) {
            check(WyvernBrood.stage(child.age) == WyvernBrood.CHILD, "early juvenile");
            if (child.food == 0) check(child.feed(), "baby feeding");
            check(!child.tick(), "fed baby");
        }
        check(WyvernBrood.stage(child.age) == WyvernBrood.TEEN && child.food == 1200, "35 min");
        child.save(tag);
        child.load(tag);
        check(child.age == 42000 && child.food == 1200, "saved juvenile");
        for (int i = 0; i < 1200; i++) child.tick();
        for (int i = 0; i < 72000; i++) check(!child.tick(), "no juvenile starvation");
        check(child.age == 43200 && child.food == 0, "hungry juvenile pauses");
        for (int i = 1200; i < 36000; i++) {
            check(WyvernBrood.stage(child.age) == WyvernBrood.TEEN, "early adult");
            if (child.food == 0) check(child.feed() && child.hungry == 0, "juvenile feeding");
            check(!child.tick(), "fed juvenile");
        }
        check(child.age == 78000 && child.food == 0 && !child.feed(), "30 min to adult");
        for (int i = 0; i < 3600; i++) check(!child.tick() && child.hungry == 0, "independent adult");
        System.out.println("Verificados incubación real, crecimiento 35 + 30 min, hambre por etapa y guardados anteriores.");
    }

    private static void check(boolean valid, String message) {
        if (!valid) throw new AssertionError("Wyvern nest: " + message);
    }
}
