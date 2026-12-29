package com.arcanegrimoires.duel;

import com.arcanegrimoires.magic.SpellEffects;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** The weapon of a guardian. Its right click repeats the stroke that made it known; it asks for no mana, only for time. */
public final class RelicItem extends SwordItem {
    public final Guardian guardian;

    RelicItem(Guardian guardian) {
        super(Tiers.NETHERITE, new Item.Properties().rarity(Rarity.EPIC).fireResistant()
                .attributes(SwordItem.createAttributes(Tiers.NETHERITE, guardian.relicDamage, guardian.relicSpeed)));
        this.guardian = guardian;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) { return InteractionResultHolder.pass(stack); }
        if (user.getCooldowns().isOnCooldown(this) || !SpellEffects.canAttack(user)) { return InteractionResultHolder.fail(stack); }
        if (!(user instanceof ServerPlayer player)) { return InteractionResultHolder.consume(stack); }
        var magic = new DuelMagic(player, guardian, living -> SpellEffects.validTarget(player, living) && !(living instanceof net.minecraft.world.entity.decoration.ArmorStand));
        if (!GuardianMoves.relic(magic, player)) {
            player.displayClientMessage(Component.translatable("message.arcane_grimoires.target_required"), true);
            return InteractionResultHolder.fail(stack);
        }
        magic.sound(magic.voice(), player.position(), 1.2F, .9F);
        if (!com.arcanegrimoires.data.GrimoireHolder.of(player).cooldownBypass) { player.getCooldowns().addCooldown(this, guardian.recharge * 20); }
        player.swing(hand, true);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Component.translatable("item.arcane_grimoires." + guardian.relic() + ".use").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.arcane_grimoires.relic.recharge", guardian.recharge).withStyle(ChatFormatting.DARK_GRAY));
    }
}
