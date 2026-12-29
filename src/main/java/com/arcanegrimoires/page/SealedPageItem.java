package com.arcanegrimoires.page;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.net.ArcaneNetwork;
import java.util.List;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Read by a level 100 bearer, it becomes the forbidden page of the active grimoire and opens its trial. */
public final class SealedPageItem extends Item {
    public static final String NAME = "sealed_page";

    private SealedPageItem() { super(new Properties().stacksTo(16).rarity(Rarity.EPIC).fireResistant()); }

    public static void register() {
        Item page = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id(NAME), new SealedPageItem());
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(entries -> entries.accept(page));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!(user instanceof ServerPlayer player)) { return InteractionResultHolder.consume(stack); }
        var data = GrimoireHolder.of(player);
        if (!data.assigned() || data.binding) { return refuse(player, stack, "unbound"); }
        if (data.level < Progression.MAX_LEVEL) { return refuse(player, stack, "level", Progression.MAX_LEVEL); }
        var book = data.activeBook();
        ForbiddenPage page = ForbiddenPage.of(book);
        if (data.pages.mastered(page)) { return refuse(player, stack, "known", page.title()); }
        stack.consume(1, player);
        if (data.pages.stage(page) == PageLedger.Stage.TRIAL) {
            ForbiddenPages.advance(player, page, ForbiddenPage.SPARE_PAGE_FEATS);
        } else {
            data.pages.open(page);
            player.sendSystemMessage(Component.translatable("message.arcane_grimoires.page.opened", page.title(),
                    page.feats, book.technique(page.slot)).withStyle(ChatFormatting.RED));
        }
        level.playSound(null, player, SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.2F, .6F);
        level.playSound(null, player, SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1.4F, .7F);
        ForbiddenPages.flare(player, book.color);
        ArcaneNetwork.send(player);
        return InteractionResultHolder.consume(stack);
    }

    private static InteractionResultHolder<ItemStack> refuse(ServerPlayer player, ItemStack stack, String reason, Object... args) {
        ArcaneNetwork.tell(player, "message.arcane_grimoires.page." + reason, args);
        return InteractionResultHolder.fail(stack);
    }

    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.arcane_grimoires.sealed_page.lore").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
        lines.add(Component.translatable("item.arcane_grimoires.sealed_page.use", Progression.MAX_LEVEL).withStyle(ChatFormatting.GRAY));
    }
}
