package com.arcanegrimoires.secret;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.duel.BeastEntity;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.SecretCue;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** From the boss to its page, and from the page to the recipe. */
public final class Secrets {
    private static final double SHARE = 64;
    private static final Map<Secret, Item> PAGES = new EnumMap<>(Secret.class), RELICS = new EnumMap<>(Secret.class);

    private Secrets() {}

    public static void register() {
        PayloadTypeRegistry.playS2C().register(SecretCue.ID, SecretCue.CODEC);
        for (Secret secret : Secret.values()) {
            PAGES.put(secret, Registry.register(BuiltInRegistries.ITEM, secret.pageId(), new ForbiddenPageItem(secret)));
            // The heart of the Rupture already taught the one of Stellar Void.
            RELICS.put(secret, secret == Secret.STELLAR_VOID ? BuiltInRegistries.ITEM.get(secret.relicId())
                    : Registry.register(BuiltInRegistries.ITEM, secret.relicId(), new SecretRelicItem(secret)));
        }
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(entries -> {
            PAGES.values().forEach(entries::accept);
            RELICS.forEach((secret, relic) -> { if (secret != Secret.STELLAR_VOID) { entries.accept(relic); } });
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((fallen, source) -> {
            Secret secret = guarded(fallen);
            if (secret != null && fallen.level() instanceof ServerLevel level) { leave(level, fallen, secret); }
        });
    }

    public static Item page(Secret secret) { return PAGES.get(secret); }
    public static Item relic(Secret secret) { return RELICS.get(secret); }

    /** The secret that this creature guards, if it is the boss of a grimoire. */
    static Secret guarded(Entity boss) {
        if (boss instanceof BeastEntity beast) { return Secret.of(beast.beast.style.book); }
        if (boss.getType() == ArcaneEntities.RUPTURE_HERALD) { return Secret.STELLAR_VOID; }
        return boss.getType() == ArcaneEntities.SABER ? Secret.PHANTOM_STEEL : null;
    }

    /** One page for each player around, which only that player can take. */
    private static void leave(ServerLevel level, LivingEntity boss, Secret secret) {
        List<ServerPlayer> winners = level.getPlayers(player -> !player.isSpectator() && player.distanceToSqr(boss) < SHARE * SHARE);
        if (winners.isEmpty()) { drop(level, boss, secret, null); }
        for (ServerPlayer winner : winners) { drop(level, boss, secret, winner); }
    }

    private static void drop(ServerLevel level, LivingEntity boss, Secret secret, ServerPlayer owner) {
        var page = new ItemEntity(level, boss.getX(), boss.getY() + .6, boss.getZ(), page(secret).getDefaultInstance());
        if (owner != null) { page.setTarget(owner.getUUID()); }
        page.setUnlimitedLifetime();
        page.setInvulnerable(true);
        page.setGlowingTag(true);
        page.setPickUpDelay(20);
        level.addFreshEntity(page);
    }

    /** Adds the recipe to the book of recipes, so that the crafting table can lay it out. */
    static void showRecipe(ServerPlayer player, Secret secret) {
        player.serverLevel().getRecipeManager().byKey(secret.relicId()).ifPresent(recipe -> player.awardRecipes(List.of(recipe)));
    }

    /** The secret that crafting this gives away, or null when anybody may craft it. */
    private static Secret sealed(ItemStack result) {
        if (result.isEmpty()) { return null; }
        for (var entry : RELICS.entrySet()) { if (result.is(entry.getValue())) { return entry.getKey(); } }
        return null;
    }

    /** Nobody crafts a relic without having read its page. */
    public static boolean craftable(Player player, ItemStack result) {
        Secret secret = sealed(result);
        if (secret == null || !(player instanceof ServerPlayer crafter) || GrimoireHolder.of(crafter).secrets.read(secret)) { return true; }
        ArcaneNetwork.tell(crafter, "message.arcane_grimoires.secret.sealed", page(secret).getDescription());
        return false;
    }

    /** A machine cannot read. */
    public static boolean automatic(ItemStack result) { return sealed(result) == null; }
}
