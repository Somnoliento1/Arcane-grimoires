package com.arcanegrimoires.duel;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import java.util.List;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.phys.Vec3;

/** How the corrupted scribe is called while she has no place of her own in the world: her egg and the test command. */
public final class ScribeCall {
    private ScribeCall() {}

    static void register() {
        FabricDefaultAttributeRegistry.register(ArcaneEntities.CORRUPTED_SCRIBE, ScribeEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(ArcaneEntities.SCRIBE_ECHO, ScribeEchoEntity.createAttributes());
        Item egg = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("corrupted_scribe_spawn_egg"), new SpawnEggItem(ArcaneEntities.CORRUPTED_SCRIBE, 0x1F3467, 0x9938FF, new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(egg));
    }

    /** Null when she is there, or the reason why she is not. */
    public static String summon(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (level.getDifficulty() == Difficulty.PEACEFUL) { return "peaceful"; }
        ScribeEntity scribe = ArcaneEntities.CORRUPTED_SCRIBE.create(level);
        if (scribe == null) { return "no_space"; }
        scribe.moveTo(player.position());
        var magic = new DuelMagic(scribe, null, living -> false);
        Vec3 ahead = Vec3.directionFromRotation(0, player.getYRot());
        for (double distance : new double[]{8, 10, 6, 4}) {
            for (int turn : new int[]{0, 1, -1, 2, -2, 3, -3, 4}) {
                Vec3 at = magic.standing(scribe, player.position().add(ahead.yRot((float) (Math.PI / 4 * turn)).scale(distance)));
                if (at == null) { continue; }
                Vec3 face = player.position().subtract(at);
                scribe.moveTo(at.x, at.y, at.z, (float) Math.toDegrees(Mth.atan2(-face.x, face.z)), 0);
                scribe.setYBodyRot(scribe.getYRot());
                scribe.setYHeadRot(scribe.getYRot());
                return level.addFreshEntity(scribe) ? null : "no_space";
            }
        }
        return "no_space";
    }

    /** For testing: the closest one does this next. */
    public static boolean perform(ServerPlayer player, String move) {
        return player.serverLevel().getEntitiesOfClass(ScribeEntity.class, player.getBoundingBox().inflate(64)).stream().anyMatch(scribe -> scribe.perform(player, move));
    }

    public static List<String> moves() { return ScribeMoves.names(); }
}
