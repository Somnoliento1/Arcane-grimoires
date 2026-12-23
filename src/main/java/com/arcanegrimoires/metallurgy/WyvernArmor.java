package com.arcanegrimoires.metallurgy;

import com.arcanegrimoires.ArcaneGrimoires;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import java.util.ArrayList;
import java.util.function.Consumer;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public final class WyvernArmor extends ArmorItem implements GeoItem {
    private static final TagKey<Item> SCALES = TagKey.create(Registries.ITEM, ArcaneGrimoires.id("wyvern_scales"));
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    public final String color;
    private static Supplier<LivingEntity> tooltipPlayer = () -> null;
    private static final String KEY = "tooltip.arcane_grimoires.wyvern_armor.";

    private WyvernArmor(Holder<ArmorMaterial> material, Type type, String color) {
        super(material, type, new Item.Properties().durability(type.getDurability(42)));
        this.color = color;
    }

    public static void register() {
        var id = ArcaneGrimoires.id("wyvern_scale");
        Holder<ArmorMaterial> material = Registry.registerForHolder(BuiltInRegistries.ARMOR_MATERIAL, id,
                new ArmorMaterial(Map.of(Type.HELMET, 4, Type.CHESTPLATE, 10, Type.LEGGINGS, 7, Type.BOOTS, 3),
                        15, SoundEvents.ARMOR_EQUIP_NETHERITE, () -> Ingredient.of(SCALES),
                        List.of(new ArmorMaterial.Layer(id)), 4.0F, .1F));
        List<Item> pieces = new ArrayList<>(), scales = new ArrayList<>();
        for (String color : List.of("brown", "red", "green", "blue")) {
            scales.add(Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id(color + "_wyvern_scale"),
                    new Item(new Item.Properties().rarity(Rarity.UNCOMMON))));
            // Keep existing worlds' equipment IDs for the brown set.
            String prefix = color.equals("brown") ? "wyvern_" : color + "_wyvern_";
            for (Type type : List.of(Type.HELMET, Type.CHESTPLATE, Type.LEGGINGS, Type.BOOTS)) {
                pieces.add(Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id(prefix + type.getName()),
                        new WyvernArmor(material, type, color)));
            }
        }
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS)
                .register(entries -> scales.forEach(item -> entries.accept(item)));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT)
                .register(entries -> pieces.forEach(item -> entries.accept(item)));
    }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
    @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}
    @Override public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new com.arcanegrimoires.client.WyvernArmorRenderer.Provider());
    }

    private static boolean wearing(LivingEntity wearer, EquipmentSlot slot) {
        return wearer.getItemBySlot(slot).getItem() instanceof WyvernArmor armor && armor.getEquipmentSlot() == slot;
    }

    public static boolean complete(LivingEntity wearer) {
        return wearer != null && wearing(wearer, EquipmentSlot.HEAD) && wearing(wearer, EquipmentSlot.CHEST)
                && wearing(wearer, EquipmentSlot.LEGS) && wearing(wearer, EquipmentSlot.FEET);
    }

    public static void setTooltipPlayer(Supplier<LivingEntity> player) { tooltipPlayer = player; }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        boolean active = complete(tooltipPlayer.get());
        var color = active ? ChatFormatting.GOLD : ChatFormatting.GRAY;
        if (active) lines.add(Component.translatable(KEY + "active").withStyle(ChatFormatting.GREEN));
        lines.add(Component.literal("+20% ").append(Component.translatable(KEY + "fire")).withStyle(color));
        lines.add(Component.literal("+20% ").append(Component.translatable(KEY + "projectile")).withStyle(color));
        lines.add(Component.literal("+16% ").append(Component.translatable(KEY + "magic")).withStyle(color));
    }
}
