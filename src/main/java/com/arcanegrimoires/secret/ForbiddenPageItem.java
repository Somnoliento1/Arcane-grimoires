package com.arcanegrimoires.secret;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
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

/** What the boss of a grimoire was guarding. Reading it teaches how to craft the relic of the ninth technique. */
public final class ForbiddenPageItem extends Item {
    public final Secret secret;

    ForbiddenPageItem(Secret secret) {
        super(new Properties().stacksTo(16).rarity(Rarity.EPIC).fireResistant());
        this.secret = secret;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!(user instanceof ServerPlayer player)) { return InteractionResultHolder.consume(stack); }
        Component relic = Secrets.relic(secret).getDescription();
        if (!GrimoireHolder.of(player).secrets.open(secret)) {
            ArcaneNetwork.tell(player, "message.arcane_grimoires.secret.read", relic);
            return InteractionResultHolder.fail(stack);
        }
        stack.consume(1, player);
        Secrets.showRecipe(player, secret);
        player.sendSystemMessage(Component.translatable("message.arcane_grimoires.secret.recipe", relic,
                secret.grimoire().title()).withStyle(Style.EMPTY.withColor(secret.grimoire().color)));
        level.playSound(null, player, SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.2F, .6F);
        level.playSound(null, player, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.2F, .7F);
        player.serverLevel().sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.4, player.getZ(), 70, .5, .6, .5, .6);
        ArcaneNetwork.flash(player, 14, secret.grimoire().color);
        ArcaneNetwork.send(player);
        return InteractionResultHolder.consume(stack);
    }

    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(secret.grimoire().title().copy().withStyle(Style.EMPTY.withColor(secret.grimoire().color)));
        lines.add(Component.translatable("item.arcane_grimoires.forbidden_page.lore", secret.boss()).withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
        lines.add(Component.translatable("item.arcane_grimoires.forbidden_page.use", Secrets.relic(secret).getDescription()).withStyle(ChatFormatting.GRAY));
    }
}
