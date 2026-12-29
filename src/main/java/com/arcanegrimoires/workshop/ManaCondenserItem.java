package com.arcanegrimoires.workshop;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.net.ArcaneNetwork;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Keeps up to a full reserve of mana for later. It makes none of its own. */
public final class ManaCondenserItem extends Item {
    static final int COOLDOWN_TICKS = 600;

    ManaCondenserItem() { super(new Properties().stacksTo(1).rarity(Rarity.RARE).component(Workshop.STORED_MANA, 0)); }

    static int stored(ItemStack stack) { return stack.getOrDefault(Workshop.STORED_MANA, 0); }

    /** How much moves: out of the bearer when storing, into the bearer otherwise. */
    static int transfer(boolean storing, int stored, int mana, int maxMana) {
        return storing ? Math.min(mana, Progression.MAX_MANA - stored) : Math.min(stored, maxMana - mana);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer bearer)) return InteractionResultHolder.success(stack);
        var data = GrimoireHolder.of(bearer);
        boolean storing = player.isSecondaryUseActive();
        int amount = !data.assigned() || data.binding ? 0 : transfer(storing, stored(stack), data.mana, data.maxMana());
        if (amount <= 0) {
            bearer.displayClientMessage(Component.translatable("message.arcane_grimoires.mana_condenser." + (!data.assigned() || data.binding ? "unbound"
                    : storing ? "full" : stored(stack) == 0 ? "empty" : "rested")), true);
            return InteractionResultHolder.fail(stack);
        }
        stack.set(Workshop.STORED_MANA, stored(stack) + (storing ? amount : -amount));
        data.mana += storing ? -amount : amount;
        ArcaneNetwork.send(bearer);
        level.playSound(null, player, storing ? SoundEvents.BEACON_DEACTIVATE : SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, .7F, 1.7F);
        level.playSound(null, player, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1, storing ? .7F : 1.3F);
        bearer.displayClientMessage(Component.translatable("message.arcane_grimoires.mana_condenser." + (storing ? "stored" : "taken"), amount, stored(stack)), true);
        // Only taking mana out has to wait.
        player.getCooldowns().addCooldown(this, storing ? 10 : COOLDOWN_TICKS);
        return InteractionResultHolder.consume(stack);
    }

    @Override public boolean isBarVisible(ItemStack stack) { return stored(stack) > 0; }
    @Override public int getBarWidth(ItemStack stack) { return Mth.ceil(13F * stored(stack) / Progression.MAX_MANA); }
    @Override public int getBarColor(ItemStack stack) { return 0x54B4FF; }
    @Override public boolean isFoil(ItemStack stack) { return stored(stack) == Progression.MAX_MANA; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.arcane_grimoires.mana_condenser.stored", stored(stack), Progression.MAX_MANA).withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.arcane_grimoires.mana_condenser.store").withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("item.arcane_grimoires.mana_condenser.take", COOLDOWN_TICKS / 20).withStyle(ChatFormatting.GOLD));
    }
}
