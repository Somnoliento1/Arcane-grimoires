package com.arcanegrimoires.worldgen;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.net.ArcaneNetwork;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/** Physical rewards from the first exploration structure. Progression still uses the existing grimoire data. */
public final class CampLootItems {
    private CampLootItems() {}

    public static void register() {
        List<Item> items = new ArrayList<>();
        items.add(register("mana_essence", new Essence(Reward.MANA, 25)));
        items.add(register("affinity_essence", new Essence(Reward.EXPERIENCE, 40)));
        items.add(register("arcane_page", new Essence(Reward.EXPERIENCE, 15)));
        // Retain old registry IDs so existing inventories remain readable.
        register("knowledge_scroll", new Essence(Reward.EXPERIENCE, 100));
        for (var book : Grimoires.ALL) {
            if (book.rarity == com.arcanegrimoires.book.Rarity.COMMON || book.rarity == com.arcanegrimoires.book.Rarity.RARE) {
                register("grimoire_" + book.id, new Item(new Item.Properties().stacksTo(1)
                        .rarity(book.rarity == com.arcanegrimoires.book.Rarity.RARE ? Rarity.RARE : Rarity.COMMON)));
            }
        }
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(entries -> items.forEach(entries::accept));
    }

    private static Item register(String id, Item item) {
        return Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id(id), item);
    }

    private enum Reward { MANA, EXPERIENCE }

    private static final class Essence extends Item {
        private final Reward reward;
        private final int amount;

        Essence(Reward reward, int amount) {
            super(new Properties().rarity(Rarity.UNCOMMON).component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true));
            this.reward = reward;
            this.amount = amount;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (player instanceof ServerPlayer server) {
                var data = GrimoireHolder.of(server);
                if (!data.assigned() || data.binding) return InteractionResultHolder.fail(stack);
                if (reward == Reward.MANA) {
                    if (data.mana >= Progression.MAX_MANA) return InteractionResultHolder.fail(stack);
                    data.restoreMana(amount);
                } else {
                    if (data.level >= Progression.MAX_LEVEL) return InteractionResultHolder.fail(stack);
                    data.award(amount);
                }
                stack.consume(1, player);
                player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, .8F, 1.25F);
                ArcaneNetwork.send(server);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable(reward == Reward.MANA ? "item.arcane_grimoires.reward.mana" : "item.arcane_grimoires.reward.xp", amount));
        }
    }

}
