package com.arcanegrimoires.boss;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.magic.SpellEffects;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public final class SaberChallenge {
    private static final String STEEL_GRIMOIRE = "phantom_steel";
    private static final boolean REQUIRE_MAX_AFFINITY = false;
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
                            if (!summon(player, false)) {
                                source.sendFailure(Component.translatable("message.arcane_grimoires.saber.no_space"));
                                return 0;
                            }
                            source.sendSuccess(() -> Component.translatable("message.arcane_grimoires.saber.summoned"), false);
                            return 1;
                        }))));

        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(player instanceof ServerPlayer serverPlayer) || hand != InteractionHand.MAIN_HAND
                    || !player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()
                    || !level.getBlockState(hit.getBlockPos()).is(Blocks.SMITHING_TABLE)) return InteractionResult.PASS;
            return challenge(serverPlayer);
        });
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
        hint(player, "reward");
    }

    private static InteractionResult challenge(ServerPlayer player) {
        Progression data = GrimoireHolder.of(player);
        var book = data.activeBook();
        if (book == null || !book.id.equals(STEEL_GRIMOIRE)) return InteractionResult.PASS;
        if (!player.isAlive() || player.isSpectator() || player.isCreative() || data.binding
                || !SpellEffects.canAttack(player)) return InteractionResult.PASS;
        if (data.level < Progression.MAX_LEVEL || REQUIRE_MAX_AFFINITY && !data.phantomSteelMaxAffinity) {
            hint(player, "not_ready");
            return InteractionResult.FAIL;
        }
        boolean existing = !player.serverLevel().getEntitiesOfClass(SaberBossEntity.class,
                player.getBoundingBox().inflate(96), saber -> saber.isAlive() && saber.challenges(player.getUUID())).isEmpty();
        if (existing) {
            hint(player, "already_active");
            return InteractionResult.FAIL;
        }
        if (!summon(player, true)) {
            hint(player, "no_space");
            return InteractionResult.FAIL;
        }
        hint(player, "accepted");
        return InteractionResult.CONSUME;
    }

    private static void hint(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable("message.arcane_grimoires.saber." + key), true);
    }

    private static boolean summon(ServerPlayer player, boolean duel) {
        ServerLevel level = player.serverLevel();
        SaberBossEntity saber = ArcaneEntities.SABER.create(level);
        if (saber == null) return false;
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        for (double distance : new double[]{3.5, 2.5, 4.5, 5.5}) {
            Vec3 ahead = player.position().add(forward.scale(distance));
            for (int height : new int[]{0, 1, -1, 2, -2}) {
                BlockPos feet = BlockPos.containing(ahead).offset(0, height, 0);
                Vec3 location = new Vec3(ahead.x, feet.getY(), ahead.z);
                if (!level.isInWorldBounds(feet) || !level.getWorldBorder().isWithinBounds(feet)
                        || !level.hasChunkAt(feet)
                        || !level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
                        || !level.getFluidState(feet).isEmpty()) continue;
                float facing = Mth.wrapDegrees(player.getYRot() + 180);
                saber.moveTo(location.x, location.y, location.z, facing, 0);
                if (!level.noCollision(saber, saber.getBoundingBox())) continue;
                saber.setYBodyRot(facing);
                saber.setYHeadRot(facing);
                if (duel) saber.challenge(player);
                return level.addFreshEntity(saber);
            }
        }
        return false;
    }
}
