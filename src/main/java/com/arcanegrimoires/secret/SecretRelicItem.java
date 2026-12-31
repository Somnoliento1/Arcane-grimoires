package com.arcanegrimoires.secret;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.net.ArcaneNetwork;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Teaches the ninth technique to a level 100 bearer of its grimoire, and is spent doing it. */
public final class SecretRelicItem extends Item {
    public final Secret secret;

    SecretRelicItem(Secret secret) {
        super(new Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
        this.secret = secret;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!(user instanceof ServerPlayer player)) { return InteractionResultHolder.consume(stack); }
        var data = GrimoireHolder.of(player);
        if (!data.assigned() || data.binding || data.activeBook() != secret.grimoire()) { return refuse(player, stack, "bearer", secret.grimoire().title()); }
        if (data.level < Progression.MAX_LEVEL) { return refuse(player, stack, "level", Progression.MAX_LEVEL); }
        if (data.knows(secret)) { return refuse(player, stack, "known", secret.title()); }
        data.secrets.learn(secret);
        stack.consume(1, player);
        player.sendSystemMessage(Component.translatable("message.arcane_grimoires.secret.learned", secret.title(),
                Component.keybind("key.arcane_grimoires.secret")).withStyle(Style.EMPTY.withColor(secret.grimoire().color)));
        level.playSound(null, player, SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, .7F, 1.4F);
        level.playSound(null, player, SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.6F, .6F);
        player.serverLevel().sendParticles(secret.grimoire().particle, player.getX(), player.getY() + 1.1, player.getZ(), 90, .4, .7, .4, .12);
        ArcaneNetwork.flash(player, 24, secret.grimoire().color);
        ArcaneNetwork.send(player);
        return InteractionResultHolder.consume(stack);
    }

    private static InteractionResultHolder<ItemStack> refuse(ServerPlayer player, ItemStack stack, String reason, Object... args) {
        ArcaneNetwork.tell(player, "message.arcane_grimoires.secret." + reason, args);
        return InteractionResultHolder.fail(stack);
    }

    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.arcane_grimoires." + secret.relic + ".lore").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        lines.add(Component.translatable("item.arcane_grimoires.secret_relic.use", secret.grimoire().title(), Progression.MAX_LEVEL).withStyle(ChatFormatting.GRAY));
    }
}
