package com.arcanegrimoires.advancement;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** The advancements lead from one boss to the next. The tree itself is in data/arcane_grimoires/advancement. */
public final class Advancements {
    public static final BearerTrigger BEARER = new BearerTrigger();
    public static final DeedTrigger DEED = new DeedTrigger();
    /** A boss counts for everyone fighting this close to it, not only for whoever lands the last blow. */
    private static final double COMPANY = 48;

    private Advancements() {}

    public static void register() {
        Registry.register(BuiltInRegistries.TRIGGER_TYPES, ArcaneGrimoires.id("bearer"), BEARER);
        Registry.register(BuiltInRegistries.TRIGGER_TYPES, ArcaneGrimoires.id("deed"), DEED);
        Map<EntityType<?>, Deed> bosses = new HashMap<>(Map.of(ArcaneEntities.GLADIATOR_CHAMPION, Deed.CHAMPION, ArcaneEntities.COLOSSUS, Deed.COLOSSUS,
                ArcaneEntities.HORNED_YETI, Deed.YETI, ArcaneEntities.RUPTURE_HERALD, Deed.HERALD));
        ArcaneEntities.BEASTS.forEach((beast, type) -> bosses.put(type, Deed.valueOf(beast.name())));
        ServerLivingEntityEvents.AFTER_DEATH.register((fallen, source) -> {
            Deed deed = bosses.get(fallen.getType());
            if (deed != null && fallen.level() instanceof ServerLevel level) { shared(level, fallen, deed); }
        });
        // Looking at the progress itself also recognises what was earned before the advancements existed.
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 0) { return; }
            for (ServerPlayer player : server.getPlayerList().getPlayers()) { BEARER.trigger(player, GrimoireHolder.of(player)); }
        });
    }

    /** Only when a player brought it down. */
    private static void shared(ServerLevel level, LivingEntity fallen, Deed deed) {
        if (!(fallen.getKillCredit() instanceof ServerPlayer killer)) { return; }
        done(killer, deed);
        for (ServerPlayer player : level.getPlayers(ally -> ally != killer && ally.isAlive() && !ally.isSpectator()
                && ally.distanceToSqr(fallen) <= COMPANY * COMPANY)) { done(player, deed); }
    }

    public static void done(Player player, Deed deed) {
        if (player instanceof ServerPlayer bearer) { DEED.trigger(bearer, deed); }
    }
}
