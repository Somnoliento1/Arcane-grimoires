package com.arcanegrimoires;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.magic.MagicRuntime;
import com.arcanegrimoires.magic.Chronostasis;
import com.arcanegrimoires.magic.PhoenixMantle;
import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.magic.ThornBeast;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.ritual.GrimoireCommands;
import com.arcanegrimoires.ritual.Rituals;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;

public final class ArcaneGrimoires implements ModInitializer {
    public static final String ID = "arcane_grimoires";

    public static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath(ID, name); }

    public static final SoundEvent CHRONOSTASIS_TICK = SoundEvent.createVariableRangeEvent(id("chronostasis_tick"));

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.SOUND_EVENT, CHRONOSTASIS_TICK.getLocation(), CHRONOSTASIS_TICK);
        com.arcanegrimoires.magic.Weight.register();
        ArcaneSounds.register();
        com.arcanegrimoires.magic.SealedReliquary.register();
        ArcaneEntities.register();
        com.arcanegrimoires.worldgen.GoblinCampWorldgen.register();
        com.arcanegrimoires.worldgen.GoblinCampSpawns.register();
        com.arcanegrimoires.worldgen.YetiCaveStructure.register();
        com.arcanegrimoires.worldgen.ColiseumStructure.register();
        com.arcanegrimoires.worldgen.CastleStructure.register();
        com.arcanegrimoires.worldgen.GnomeWorkshopStructure.register();
        com.arcanegrimoires.worldgen.BossGateStructure.register();
        com.arcanegrimoires.magic.CorruptedMageRegistration.register();
        com.arcanegrimoires.magic.ElementalMages.register();
        com.arcanegrimoires.experimental.WyvernContent.register();
        com.arcanegrimoires.metallurgy.Metallurgy.register();
        com.arcanegrimoires.worldgen.CampLootItems.register();
        com.arcanegrimoires.worldgen.EssenceExtractor.register();
        com.arcanegrimoires.boss.SaberChallenge.register();
        com.arcanegrimoires.duel.Duels.register();
        com.arcanegrimoires.mob.ArcaneMobs.register();
        com.arcanegrimoires.coliseum.Coliseum.register();
        com.arcanegrimoires.dungeon.Dungeons.register();
        com.arcanegrimoires.workshop.Workshop.register();
        com.arcanegrimoires.charm.Charms.register();
        com.arcanegrimoires.magic.RiftHeartItem.register();
        com.arcanegrimoires.secret.Secrets.register();
        com.arcanegrimoires.page.SealedPageItem.register();
        com.arcanegrimoires.storage.DimensionalStorageMenu.register();
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(ArcaneEntities.SHADOW,
                net.minecraft.world.entity.monster.Zombie.createAttributes());
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(ArcaneEntities.TERRACOTTA_COLOSSUS,
                com.arcanegrimoires.magic.TerracottaColossus.createAttributes());
        com.arcanegrimoires.magic.FinaleTunnel.registerRules();
        com.arcanegrimoires.advancement.Advancements.register();
        ArcaneNetwork.registerServer();
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            Rituals.join(handler.player);
            ArcaneVisuals.sendPhoenix(handler.player, handler.player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            com.arcanegrimoires.magic.GlacialSarcophagus.disconnect(handler.player);
            Rituals.leave(handler.player);
            com.arcanegrimoires.magic.WaterShell.clear(handler.player);
            com.arcanegrimoires.storage.DimensionalAccess.cancel(handler.player);
            com.arcanegrimoires.magic.SurfMagic.cancel(handler.player);
            com.arcanegrimoires.magic.LeviathanDeluge.cancelInvocation(handler.player);
            com.arcanegrimoires.magic.EdenGarden.cancel(handler.player);
            com.arcanegrimoires.magic.RealityRift.clear(handler.player);
            ThornBeast.clear(handler.player);
            com.arcanegrimoires.magic.SteelSpells.stop(handler.player);
            com.arcanegrimoires.magic.StoneOrbit.stop(handler.player);
            com.arcanegrimoires.magic.GravityWell.stop(handler.player);
            com.arcanegrimoires.magic.Imbue.stop(handler.player);
            com.arcanegrimoires.magic.GravityCollapse.stop(handler.player);
            SpellEffects.releaseFlight(handler.player);
            SpellEffects.clear(handler.player);
        });
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            var data = GrimoireHolder.of(newPlayer);
            GrimoireHolder.charms(newPlayer).copyFrom(GrimoireHolder.charms(oldPlayer));
            data.load(GrimoireHolder.of(oldPlayer).save());
            GrimoireHolder.storage(newPlayer).copyFrom(GrimoireHolder.storage(oldPlayer));
            com.arcanegrimoires.storage.DimensionalAccess.cancel(oldPlayer);
            if (!alive) { data.phoenixTicks = 0; }
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            MagicRuntime.clearPlayerEffects(oldPlayer);
            ArcaneNetwork.resetScreenEffects(newPlayer);
            SpellEffects.releaseFlight(newPlayer);
            Rituals.join(newPlayer);
            ArcaneVisuals.sendPhoenix(newPlayer, newPlayer);
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            com.arcanegrimoires.magic.WaterShell.clear(player);
            com.arcanegrimoires.storage.DimensionalAccess.cancel(player);
            com.arcanegrimoires.magic.SurfMagic.cancel(player);
            com.arcanegrimoires.magic.LeviathanDeluge.cancelInvocation(player);
            com.arcanegrimoires.magic.EdenGarden.cancel(player);
            com.arcanegrimoires.magic.RealityRift.clear(player);
            ThornBeast.clear(player);
            com.arcanegrimoires.magic.SteelSpells.stop(player);
            com.arcanegrimoires.magic.LightningSpells.stop(player);
            com.arcanegrimoires.magic.StoneOrbit.stop(player);
            com.arcanegrimoires.magic.GravityWell.stop(player);
            com.arcanegrimoires.magic.Imbue.stop(player);
            com.arcanegrimoires.magic.GravityCollapse.stop(player);
            ArcaneVisuals.sendPhoenix(player, player);
        });
        ServerTickEvents.END_WORLD_TICK.register(MagicRuntime::tickWorld);
        ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(ArcaneNetwork::tick));
        ServerLifecycleEvents.SERVER_STOPPING.register(MagicRuntime::stop);
        com.arcanegrimoires.magic.SpiritAffinity.register();
        com.arcanegrimoires.magic.BookUtility.register();
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(MagicRuntime::allowDamage);
        ServerLivingEntityEvents.AFTER_DAMAGE.register(SpellEffects::afterDamage);
        ServerLivingEntityEvents.AFTER_DAMAGE.register(ThornBeast::afterDamage);
        ServerLivingEntityEvents.AFTER_DAMAGE.register(com.arcanegrimoires.magic.MagneticField::afterDamage);
        ServerLivingEntityEvents.AFTER_DAMAGE.register(com.arcanegrimoires.magic.WaterShell::afterDamage);
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (entity instanceof com.arcanegrimoires.experimental.WyvernEntity && player.getVehicle() == entity)
                return net.minecraft.world.InteractionResult.FAIL;
            if (!SpellEffects.canAttack(player)) return net.minecraft.world.InteractionResult.FAIL;
            if (player instanceof ServerPlayer serverPlayer && ThornBeast.active(serverPlayer)) {
                ThornBeast.lash(serverPlayer);
                return net.minecraft.world.InteractionResult.FAIL;
            }
            if (player instanceof ServerPlayer serverPlayer && com.arcanegrimoires.magic.Imbue.attack(serverPlayer, entity)) {
                return net.minecraft.world.InteractionResult.FAIL;
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register(MagicRuntime::afterDeath);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) {
                com.arcanegrimoires.storage.DimensionalAccess.cancel(player);
                MagicRuntime.clearPlayerEffects(player);
                ArcaneNetwork.resetScreenEffects(player);
            }
        });
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) ->
                !(world instanceof net.minecraft.server.level.ServerLevel level) || Chronostasis.remaining(player) == 0 && MagicRuntime.allowBlockBreak(level, pos, state));
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) ->
                Chronostasis.remaining(player) > 0 ? net.minecraft.world.InteractionResult.FAIL : net.minecraft.world.InteractionResult.PASS);
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                Chronostasis.remaining(player) > 0 ? net.minecraft.world.InteractionResult.FAIL : net.minecraft.world.InteractionResult.PASS);
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, level, hand) ->
                SpellEffects.canAttack(player) ? net.minecraft.world.InteractionResultHolder.pass(player.getItemInHand(hand))
                        : net.minecraft.world.InteractionResultHolder.fail(player.getItemInHand(hand)));
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isDevelopmentEnvironment()) {
            com.arcanegrimoires.ritual.DevRitualCommands.register();
        }
        GrimoireCommands.register();
    }
}


