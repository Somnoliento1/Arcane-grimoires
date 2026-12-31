package com.arcanegrimoires.mob;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Spell;
import com.arcanegrimoires.charm.Charm;
import com.arcanegrimoires.charm.Charms;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;

/** The yeti's pelt: never freezes, walks on powder snow, and spares mana to the Eternal Winter grimoire. */
public final class YetiMantle extends ArmorItem {
    private static final String TIP = "tooltip.arcane_grimoires.yeti_mantle.";

    YetiMantle(Holder<ArmorMaterial> material) {
        super(material, Type.CHESTPLATE, new Item.Properties().rarity(Rarity.RARE).durability(Type.CHESTPLATE.getDurability(38)));
    }

    public static boolean worn(LivingEntity wearer) {
        return wearer.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof YetiMantle;
    }

    public static int baseCost(LivingEntity caster, AbstractGrimoire book, Spell spell) {
        return worn(caster) && "eternal_winter".equals(book.id) ? spell.mana() - spell.mana() / 4 : spell.mana();
    }

    /** What a technique really costs, with the mantle, rings and amulet of the caster. */
    public static int manaCost(LivingEntity caster, AbstractGrimoire book, Spell spell) {
        int cost = Charm.cost(Charms.worn(caster), baseCost(caster, book, spell));
        if (caster instanceof net.minecraft.server.level.ServerPlayer p &&
                com.arcanegrimoires.data.GrimoireHolder.of(p).fullBond(book.id))
            return com.arcanegrimoires.data.SpiritBond.discount(100, cost);
        return cost;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        for (String tip : List.of("frost", "snow", "winter")) lines.add(Component.translatable(TIP + tip).withStyle(ChatFormatting.AQUA));
        com.arcanegrimoires.dungeon.DungeonGear.tooltip(lines, com.arcanegrimoires.dungeon.DungeonKind.YETI);
    }
}
