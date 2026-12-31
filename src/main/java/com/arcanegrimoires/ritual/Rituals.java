package com.arcanegrimoires.ritual;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.net.ArcaneNetwork;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.phys.Vec3;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class Rituals {
    private static final Set<RelativeMovement> KEEP_VIEW = Set.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT);
    private static final Map<UUID, GrimoireRitualEntity> ACTIVE = new HashMap<>();
    private static final Map<UUID, Long> WELCOME_LOCK = new HashMap<>();

    private Rituals() {}

    public static void join(ServerPlayer player) {
        SpellEffects.releaseFlight(player);
        var data = GrimoireHolder.of(player);
        if (!data.assigned()) {
            WELCOME_LOCK.put(player.getUUID(), player.serverLevel().getGameTime() + 40);
            player.setDeltaMovement(Vec3.ZERO);
        }
        ArcaneNetwork.send(player);
    }

    public static void leave(ServerPlayer player) {
        WELCOME_LOCK.remove(player.getUUID());
        var ritual = ACTIVE.remove(player.getUUID());
        if (ritual != null) {
            ritual.discard();
        }
    }

    public static void accept(ServerPlayer player) {
        var data = GrimoireHolder.of(player);
        if (data.assigned()) {
            return;
        }
        GrimoireHolder.of(player).choose(Grimoires.select(player.getRandom()));
        start(player);
    }

    static boolean rebind(ServerPlayer player, Grimoires.Selection selection, boolean reroll) {
        if (!player.isAlive() || player.isSpectator() || player.isChangingDimension() || player.isPassenger()
                || GrimoireHolder.of(player).binding) {
            return false;
        }
        SpellEffects.releaseFlight(player);
        var data = GrimoireHolder.of(player);
        if (reroll) data.reroll(selection);
        else data.bind(selection);
        start(player);
        return true;
    }

    private static void start(ServerPlayer player) {
        WELCOME_LOCK.remove(player.getUUID());
        ArcaneNetwork.send(player);
        tick(player);
    }

    public static boolean locked(ServerPlayer player) {
        Long until = WELCOME_LOCK.get(player.getUUID());
        return (until != null && player.serverLevel().getGameTime() < until)
                || GrimoireHolder.of(player).binding;
    }

    public static void tick(ServerPlayer player) {
        var data = GrimoireHolder.of(player);
        if (!data.binding || !player.isAlive() || player.isChangingDimension() || player.isSpectator()) {
            return;
        }

        var ritual = ACTIVE.get(player.getUUID());
        if (ritual == null || ritual.isRemoved() || ritual.level() != player.level()) {
            if (ritual != null && !ritual.isRemoved()) {
                ritual.discard();
            }
            ritual = new GrimoireRitualEntity(ArcaneEntities.RITUAL, player.serverLevel());
            ritual.start(player, data.first, data.second);
            if (!player.serverLevel().addFreshEntity(ritual)) {
                return;
            }
            ACTIVE.put(player.getUUID(), ritual);
        }

        int age = (int) ritual.age(0);
        if (age >= ritual.duration()) {
            ACTIVE.remove(player.getUUID());
            data.binding = false;
            data.manifested = true;
            data.manifestFocus = 0;
            ArcaneNetwork.send(player);
            if (data.dual()) {
                var first = Grimoires.get(data.first);
                var second = Grimoires.get(data.second);
                ArcaneNetwork.tell(player, "message.arcane_grimoires.ritual.dual",
                        first.title(), Component.translatable("gui.arcane_grimoires.rarity." + first.rarity.name().toLowerCase(java.util.Locale.ROOT)),
                        second.title(), Component.translatable("gui.arcane_grimoires.rarity." + second.rarity.name().toLowerCase(java.util.Locale.ROOT)));
            } else {
                ArcaneNetwork.tell(player, "message.arcane_grimoires.ritual.single");
            }
            return;
        }

        float ease = RitualSequence.ease(age, 0, 48)
                * (1 - RitualSequence.ease(age, ritual.duration() - RitualSequence.RETURN, 18));
        Vec3 feet = ritual.position();
        Vec3 desired = feet.add(0, ease, 0);
        if (!player.serverLevel().noBlockCollision(player, player.getBoundingBox().move(desired.subtract(player.position())))) {
            desired = player.position();
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        if (player.position().distanceToSqr(desired) > 0.0001) {
            player.connection.teleport(desired.x, desired.y, desired.z, player.getYRot(), player.getXRot(), KEEP_VIEW);
        }
    }
}
