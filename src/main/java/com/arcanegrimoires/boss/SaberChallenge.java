package com.arcanegrimoires.boss;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.magic.SpellEffects;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public final class SaberChallenge {
    private static final String STEEL_GRIMOIRE = "phantom_steel";
    private static final boolean REQUIRE_MAX_AFFINITY = false;
    private static final ResourceLocation GRAIL_ID = ArcaneGrimoires.id("holy_grail");
    /** Unbreakable: a spell must not take the duel away from a castle. */
    public static final HolyGrailBlock GRAIL = new HolyGrailBlock(BlockBehaviour.Properties.of().mapColor(MapColor.GOLD)
            .strength(-1, 3_600_000).noLootTable().sound(SoundType.STONE).noOcclusion().pushReaction(PushReaction.BLOCK)
            .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 12 : 3));
    private static ExcaliburItem excalibur;

    private SaberChallenge() {}

    public static void register() {
        FabricDefaultAttributeRegistry.register(ArcaneEntities.SABER, SaberBossEntity.createAttributes());
        Item egg = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("saber_spawn_egg"),
                new SpawnEggItem(ArcaneEntities.SABER, 0x243D92, 0xE7BD55, new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(egg));
        excalibur = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("excalibur"),
                new ExcaliburItem());
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> excalibur.syncCooldown(handler.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> excalibur.syncCooldown(newPlayer));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            if (ExcaliburItem.isCharging(player)) player.stopUsingItem();
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
                dispatcher.register(Commands.literal("arcane").then(Commands.literal("summon_saber")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> {
                            var source = context.getSource();
                            var player = source.getPlayerOrException();
                            if (!summon(player, null, false)) {
                                source.sendFailure(Component.translatable("message.arcane_grimoires.saber.no_space"));
                                return 0;
                            }
                            source.sendSuccess(() -> Component.translatable("message.arcane_grimoires.saber.summoned"), false);
                            return 1;
                        }))));

        Registry.register(BuiltInRegistries.BLOCK, GRAIL_ID, GRAIL);
        Item grail = Registry.register(BuiltInRegistries.ITEM, GRAIL_ID, new BlockItem(GRAIL, new Item.Properties().rarity(Rarity.EPIC)));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(entries -> entries.accept(grail));
    }

    static void rewardVictory(ServerLevel level, Vec3 position, UUID owner, ServerPlayer player) {
        var sword = excalibur.getDefaultInstance();
        if (player == null) {
            var drop = new ItemEntity(level, position.x, position.y + .25, position.z, sword);
            drop.setTarget(owner);
            level.addFreshEntity(drop);
            return;
        }
        if (!player.addItem(sword)) {
            var drop = player.drop(sword, false, false);
            if (drop != null) {
                drop.setTarget(player.getUUID());
                drop.setNoPickUpDelay();
            }
        }
        com.arcanegrimoires.duel.Duels.record(player, STEEL_GRIMOIRE);
        SaberBossEntity.announce(player, Component.empty(), Component.translatable("message.arcane_grimoires.saber.reward").withStyle(ChatFormatting.GOLD));
    }

    /** Somebody touched the Grail. Saber comes to the middle of the hall, or next to the player where there is no castle. */
    static boolean challenge(ServerPlayer player, Vec3 hall) {
        Progression data = GrimoireHolder.of(player);
        if (!player.isAlive() || player.isSpectator() || data.binding || !SpellEffects.canAttack(player)) return false;
        String refusal = refusal(player, data, hall);
        if (refusal == null && !summon(player, hall, true)) refusal = "no_space";
        hint(player, refusal == null ? "accepted" : refusal);
        return refusal == null;
    }

    private static String refusal(ServerPlayer player, Progression data, Vec3 hall) {
        var book = data.activeBook();
        if (book == null || !book.id.equals(STEEL_GRIMOIRE) || data.level < Progression.MAX_LEVEL
                || REQUIRE_MAX_AFFINITY && !data.phantomSteelMaxAffinity) return "not_ready";
        if (player.isCreative()) return "creative";
        if (!player.serverLevel().getEntitiesOfClass(SaberBossEntity.class, player.getBoundingBox().inflate(96),
                saber -> saber.isAlive() && saber.challenges(player.getUUID())).isEmpty()) return "already_active";
        return duelAt(player.serverLevel(), hall) ? "under_way" : null;
    }

    /** Whether Saber is fighting a duel in this hall. */
    static boolean duelAt(ServerLevel level, Vec3 hall) {
        return !level.getEntitiesOfClass(SaberBossEntity.class, AABB.ofSize(hall, 80, 40, 80),
                saber -> saber.isAlive() && saber.isDueling()).isEmpty();
    }

    private static void hint(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable("message.arcane_grimoires.saber." + key), true);
    }

    private static boolean summon(ServerPlayer player, Vec3 hall, boolean duel) {
        SaberBossEntity saber = ArcaneEntities.SABER.create(player.serverLevel());
        if (saber == null) return false;
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        boolean found = hall != null && stand(saber, hall);
        for (double distance : new double[]{3.5, 2.5, 4.5, 5.5}) found = found || stand(saber, player.position().add(forward.scale(distance)));
        if (!found) return false;
        Vec3 delta = player.position().subtract(saber.position());
        float facing = (float) Math.toDegrees(Mth.atan2(-delta.x, delta.z));
        saber.setYRot(facing);
        saber.setYBodyRot(facing);
        saber.setYHeadRot(facing);
        if (duel) saber.challenge(player);
        saber.arrive();
        return player.serverLevel().addFreshEntity(saber);
    }

    /** Puts her on firm ground at this spot, up to two blocks higher or lower. */
    private static boolean stand(SaberBossEntity saber, Vec3 spot) {
        var level = saber.level();
        for (int height : new int[]{0, 1, -1, 2, -2}) {
            BlockPos feet = BlockPos.containing(spot).offset(0, height, 0);
            if (!level.isInWorldBounds(feet) || !level.getWorldBorder().isWithinBounds(feet)
                    || !level.hasChunkAt(feet)
                    || !level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
                    || !level.getFluidState(feet).isEmpty()) continue;
            saber.moveTo(spot.x, feet.getY(), spot.z, 0, 0);
            if (level.noCollision(saber, saber.getBoundingBox())) return true;
        }
        return false;
    }
}
