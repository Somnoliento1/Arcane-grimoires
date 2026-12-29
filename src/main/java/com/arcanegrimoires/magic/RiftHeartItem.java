package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import java.util.List;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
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

/**
 * The relic that teaches Realidad Partida to a bearer of Stellar Void, and is spent doing it. Nothing drops it yet:
 * the boss that will guard it only has to name {@code arcane_grimoires:rift_heart} in its loot table.
 */
public final class RiftHeartItem extends Item {
    public static final String NAME = "rift_heart";

    private RiftHeartItem() { super(new Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()); }

    public static void register() {
        Item heart = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id(NAME), new RiftHeartItem());
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(entries -> entries.accept(heart));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!(user instanceof ServerPlayer player)) { return InteractionResultHolder.consume(stack); }
        var data = GrimoireHolder.of(player);
        boolean bearer = data.assigned() && !data.binding
                && (RealityRift.BOOK.equals(data.first) || RealityRift.BOOK.equals(data.second));
        if (!bearer) {
            ArcaneNetwork.tell(player, "message.arcane_grimoires.rift_heart.bearer");
            return InteractionResultHolder.fail(stack);
        }
        if (data.realityRift) {
            ArcaneNetwork.tell(player, "message.arcane_grimoires.rift_heart.known", RealityRift.NAME);
            return InteractionResultHolder.fail(stack);
        }
        data.realityRift = true;
        stack.consume(1, player);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, .8F, 1.4F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.6F, .6F);
        player.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1.1, player.getZ(),
                90, .3, .6, .3, .12);
        ArcaneNetwork.tell(player, "message.arcane_grimoires.rift_heart.learned", RealityRift.NAME);
        ArcaneNetwork.send(player);
        return InteractionResultHolder.consume(stack);
    }

    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.arcane_grimoires.rift_heart.lore").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        lines.add(Component.translatable("item.arcane_grimoires.rift_heart.use").withStyle(ChatFormatting.GRAY));
    }
}
