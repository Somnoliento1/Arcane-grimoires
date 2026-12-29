package com.arcanegrimoires.charm;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.net.ArcaneNetwork;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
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

/** Worn in the dimensional storage. The right click puts it on, and hands back whatever it replaces. */
public final class CharmItem extends Item {
    public final Charm charm;

    CharmItem(Charm charm) {
        super(new Properties().stacksTo(1).fireResistant().rarity(charm.amulet ? Rarity.EPIC : Rarity.RARE));
        this.charm = charm;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer bearer)) return InteractionResultHolder.success(stack);
        var data = GrimoireHolder.of(bearer);
        if (!data.assigned() || data.binding) {
            ArcaneNetwork.tell(bearer, "message.arcane_grimoires.charm.unbound");
            return InteractionResultHolder.fail(stack);
        }
        var slots = GrimoireHolder.charms(bearer);
        int slot = CharmSlots.target(slots, this);
        ItemStack previous = slots.getItem(slot);
        if (previous.is(this)) {
            ArcaneNetwork.tell(bearer, "message.arcane_grimoires.charm.worn", stack.getHoverName());
            return InteractionResultHolder.fail(stack);
        }
        // A personal rewind restores the inventory as it was, and would give back a charm that is already worn.
        SpellEffects.invalidateRewindInventory(bearer);
        slots.setItem(slot, stack.copyWithCount(1));
        ArcaneNetwork.send(bearer);
        level.playSound(null, bearer, SoundEvents.ARMOR_EQUIP_GOLD.value(), SoundSource.PLAYERS, .9F, 1.25F);
        level.playSound(null, bearer, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, .8F, 1.1F);
        ArcaneNetwork.tell(bearer, "message.arcane_grimoires.charm.equipped", stack.getHoverName());
        return InteractionResultHolder.consume(previous.copy());
    }

    /** The numbers shown to the player come from {@link Charm}. */
    private Object[] numbers() {
        return switch (charm) {
            case SPRING -> new Object[] {percent(Charm.SPRING_REGEN)};
            case HASTE -> new Object[] {percent(Charm.HASTE_CUT)};
            case THRIFT -> new Object[] {percent(Charm.THRIFT_CUT)};
            case REAPER -> new Object[] {Charm.REAPER_MANA};
            case RESONANCE -> new Object[] {percent(Charm.RESONANCE_POWER), Charm.RESONANCE_TICKS / 20};
            case RESERVE -> new Object[] {Charm.RESERVE_MANA};
            case IMPETUS -> new Object[] {percent(Charm.IMPETUS_POWER), percent(Charm.IMPETUS_COST)};
            case AEGIS -> new Object[] {percent(Charm.AEGIS_SHARE), (int) Charm.AEGIS_MANA_PER_DAMAGE};
        };
    }

    private static int percent(float share) { return Math.round(share * 100); }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.arcane_grimoires." + charm.id + ".effect", numbers()).withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.arcane_grimoires.charm." + (charm.amulet ? "amulet" : "ring")).withStyle(ChatFormatting.GRAY));
    }
}
