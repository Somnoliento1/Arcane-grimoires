package com.arcanegrimoires.workshop;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.metallurgy.Metallurgy;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/** What the gnome sells. The offers are the same for every gnome, so only how often each was used is saved. */
public final class GnomeTrades {
    public static final int COUNT = 5;
    public static final int RESTOCK_TICKS = 24_000;
    private static final String[] SCALES = {"brown_wyvern_scale", "red_wyvern_scale", "green_wyvern_scale", "blue_wyvern_scale"};

    private GnomeTrades() {}

    private static Item item(String name) { return BuiltInRegistries.ITEM.get(ArcaneGrimoires.id(name)); }

    public static MerchantOffers offers(Player customer, int[] uses) {
        Item medium = item("medium_magic_stone"), high = item("high_magic_stone");
        var offers = new MerchantOffers();
        offers.add(offer(new ItemCost(Metallurgy.STEEL, 2), null, new ItemStack(Workshop.GRENADE, 4), 8));
        offers.add(offer(new ItemCost(Metallurgy.STEEL, 10), new ItemCost(medium), new ItemStack(Workshop.GRAPPLE), 1));
        offers.add(offer(new ItemCost(Metallurgy.STEEL, 12), new ItemCost(scale(customer), 6), new ItemStack(Workshop.TURRET), 1));
        offers.add(offer(new ItemCost(Metallurgy.STEEL, 8), new ItemCost(high), new ItemStack(Workshop.CONDENSER), 1));
        offers.add(offer(new ItemCost(medium, 3), null, new ItemStack(high), 2));
        for (int i = 0; i < offers.size(); i++) for (int n = 0; n < uses[i]; n++) offers.get(i).increaseUses();
        return offers;
    }

    private static MerchantOffer offer(ItemCost first, ItemCost second, ItemStack result, int stock) {
        return new MerchantOffer(first, Optional.ofNullable(second), result, stock, 0, 0);
    }

    /** An offer names a single item, so the gnome asks for the color of scale the customer has most of. */
    private static Item scale(Player customer) {
        Item best = item(SCALES[0]);
        int most = 0;
        for (String name : SCALES) {
            Item scale = item(name);
            int count = customer.getInventory().countItem(scale);
            if (count > most) {
                most = count;
                best = scale;
            }
        }
        return best;
    }
}
