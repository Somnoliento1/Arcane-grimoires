package com.arcanegrimoires.page;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.ForbiddenCue;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;

/** What the pages do to their bearer: the trial, the price and the choice between both forms. */
public final class ForbiddenPages {
    private ForbiddenPages() {}

    /** The page that rewrites this cast, or null when the technique keeps its original form. */
    public static ForbiddenPage wielded(ServerPlayer player, AbstractGrimoire book, int slot) {
        ForbiddenPage page = ForbiddenPage.of(book, slot);
        return GrimoireHolder.of(player).pages.stage(page) == PageLedger.Stage.FORBIDDEN ? page : null;
    }

    public static boolean affordable(ServerPlayer player, ForbiddenPage page) {
        return player.getAbilities().invulnerable || page.affordable(player.getHealth());
    }

    /** Taken straight from the health, so that neither armor nor absorption softens it. */
    public static void pay(ServerPlayer player, ForbiddenPage page, int color) {
        if (!player.getAbilities().invulnerable) { player.setHealth(Math.max(1, player.getHealth() - page.life)); }
        player.serverLevel().playSound(null, player, SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.3F, .75F);
        player.serverLevel().playSound(null, player, SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1, .55F);
        flare(player, color);
    }

    static void flare(ServerPlayer player, int color) {
        ArcaneVisuals.forbidden(player.serverLevel(), ForbiddenCue.cast(player, color));
    }

    /** Called with the technique whose blow has just felled an enemy, in either of its forms. */
    public static void felled(ServerPlayer player, AbstractGrimoire book, int slot, LivingEntity fallen) {
        ForbiddenPage page = ForbiddenPage.of(book, slot);
        if (page != null && fallen instanceof Enemy) { advance(player, page, ForbiddenPage.worth(fallen.getMaxHealth())); }
    }

    static void advance(ServerPlayer player, ForbiddenPage page, int amount) {
        var pages = GrimoireHolder.of(player).pages;
        if (pages.stage(page) != PageLedger.Stage.TRIAL) { return; }
        if (!pages.advance(page, amount)) {
            ArcaneNetwork.tell(player, "message.arcane_grimoires.page.progress", page.title(), pages.feats(page), page.feats);
        } else {
            player.sendSystemMessage(Component.translatable("message.arcane_grimoires.page.mastered", page.title()).withStyle(ChatFormatting.RED));
            ArcaneNetwork.tell(player, "message.arcane_grimoires.page.mastered.short", page.title());
            ArcaneNetwork.flash(player, 24, 0x7A0A1C);
            player.serverLevel().playSound(null, player, SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, .45F, 1.5F);
            player.serverLevel().playSound(null, player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, .8F, .8F);
            flare(player, 0xD0203A);
        }
        ArcaneNetwork.send(player);
    }

    public static void toggle(ServerPlayer player) {
        var data = GrimoireHolder.of(player);
        ForbiddenPage page = ForbiddenPage.of(data.activeBook());
        if (!data.pages.toggle(page)) { return; }
        player.serverLevel().playSound(null, player, SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, .8F, .7F);
        ArcaneNetwork.send(player);
    }
}
