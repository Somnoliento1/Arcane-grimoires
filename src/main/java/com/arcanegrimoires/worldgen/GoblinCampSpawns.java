package com.arcanegrimoires.worldgen;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Consumes the eight persistent structure markers once, for new or previously generated camps. The one by the totem brings the shaman. */
public final class GoblinCampSpawns {
    private static final String TAG = "arcane_grimoires.goblin_spawn";
    private static final String CAMP = "arcane_grimoires.goblin_camp";
    static final String TOTEM = CAMP + ".totem";
    private static final Map<ServerLevel, Set<Marker>> PENDING = new IdentityHashMap<>();

    private GoblinCampSpawns() {}

    public static void register() {
        FabricDefaultAttributeRegistry.register(ArcaneEntities.GOBLIN, GoblinEntity.createAttributes());
        Item egg = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("goblin_spawn_egg"),
                new SpawnEggItem(ArcaneEntities.GOBLIN, 0x477526, 0xD0AB57, new Item.Properties()));
        FabricDefaultAttributeRegistry.register(ArcaneEntities.GOBLIN_SHAMAN, GoblinShamanEntity.createAttributes());
        Item shamanEgg = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("goblin_shaman_spawn_egg"),
                new SpawnEggItem(ArcaneEntities.GOBLIN_SHAMAN, 0x4C7A56, 0x61314F, new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> {
            entries.accept(egg);
            entries.accept(shamanEgg);
        });
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (level.dimension() == Level.OVERWORLD && entity instanceof Marker marker
                    && marker.getTags().contains(TAG) && marker.getTags().contains(CAMP)) {
                PENDING.computeIfAbsent(level, ignored -> new HashSet<>()).add(marker);
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof Marker marker) {
                var pending = PENDING.get(level);
                if (pending != null) pending.remove(marker);
            }
        });
        ServerTickEvents.END_WORLD_TICK.register(GoblinCampSpawns::spawnPending);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> PENDING.clear());
    }

    private static void spawnPending(ServerLevel level) {
        var pending = PENDING.get(level);
        if (pending == null) return;
        if (level.getGameTime() % 10 != 0 || level.getDifficulty() == Difficulty.PEACEFUL) return;
        // Entity load/unload callbacks can run while a marker is being consumed.
        for (Marker marker : List.copyOf(pending)) {
            if (marker.isRemoved() || spawn(level, marker)) pending.remove(marker);
        }
        if (pending.isEmpty()) PENDING.remove(level);
    }

    private static boolean spawn(ServerLevel level, Marker marker) {
        UUID id = UUID.nameUUIDFromBytes(("arcane_grimoires:goblin/" + marker.getUUID()).getBytes(StandardCharsets.UTF_8));
        if (level.getEntity(id) instanceof GoblinEntity) {
            marker.discard();
            return true;
        }
        GoblinEntity goblin = (marker.getTags().contains(TOTEM) ? ArcaneEntities.GOBLIN_SHAMAN : ArcaneEntities.GOBLIN).create(level);
        if (goblin == null) return false;
        goblin.setUUID(id);
        BlockPos home = marker.blockPosition();
        BlockPos feet = findFeet(level, goblin, home);
        if (feet == null) return false;
        Vec3 position = Vec3.atBottomCenterOf(feet);
        goblin.moveTo(position, level.random.nextFloat() * 360, 0);
        goblin.finalizeSpawn(level, level.getCurrentDifficultyAt(feet), MobSpawnType.STRUCTURE, null);
        goblin.guardCamp(home);
        if (!level.addFreshEntity(goblin)) return false;
        marker.discard();
        return true;
    }

    private static BlockPos findFeet(ServerLevel level, GoblinEntity goblin, BlockPos home) {
        // In particular, a camp marker may be above a dirt path or have been obstructed by a player.
        for (BlockPos candidate : BlockPos.withinManhattan(home, 2, 2, 2)) {
            if (!level.hasChunkAt(candidate) || !level.getBlockState(candidate.below()).blocksMotion()) continue;
            goblin.moveTo(Vec3.atBottomCenterOf(candidate));
            if (level.noCollision(goblin, goblin.getBoundingBox()) && !level.containsAnyLiquid(goblin.getBoundingBox())) {
                return candidate.immutable();
            }
        }
        return null;
    }
}
