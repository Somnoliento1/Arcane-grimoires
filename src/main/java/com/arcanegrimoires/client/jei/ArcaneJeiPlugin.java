package com.arcanegrimoires.client.jei;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.client.IndustrialFurnaceScreen;
import com.arcanegrimoires.experimental.WyvernVariant;
import com.arcanegrimoires.metallurgy.Metallurgy;
import com.arcanegrimoires.metallurgy.SteelBlastingRecipe;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

import java.util.Arrays;
import java.util.List;

import static mezz.jei.api.recipe.RecipeIngredientRole.*;

/** Loaded only by JEI. Vanilla crafting, blasting and stonecutting stay in JEI's native categories. */
@JeiPlugin
public final class ArcaneJeiPlugin implements IModPlugin {
    private static final RecipeType<SteelBlastingRecipe> STEEL = type("steel_blasting", SteelBlastingRecipe.class);
    private static final RecipeType<AbstractGrimoire> BINDING = type("binding", AbstractGrimoire.class);
    private static final RecipeType<ItemStack> DUEL = type("saber_duel", ItemStack.class);
    private static final RecipeType<WyvernVariant> BROOD = type("incubation", WyvernVariant.class);

    private static <T> RecipeType<T> type(String name, Class<T> cls) {
        return RecipeType.create(ArcaneGrimoires.ID, name, cls);
    }
    private static Item item(String id) { return BuiltInRegistries.ITEM.get(ArcaneGrimoires.id(id)); }
    private static Item egg(WyvernVariant variant) { return item("wyvern_egg_" + variant.id); }
    private static Component text(String key, Object... args) {
        return Component.translatable("jei.arcane_grimoires." + key, args);
    }
    @Override public ResourceLocation getPluginUid() { return ArcaneGrimoires.id("jei"); }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(
            new Page<>(STEEL, gui, Metallurgy.BLOCK, "steel", 67) {
                @Override public void setRecipe(IRecipeLayoutBuilder b, SteelBlastingRecipe r, IFocusGroup focus) {
                    b.addSlot(INPUT, 8, 6).setStandardSlotBackground().addIngredients(r.iron());
                    b.addSlot(INPUT, 37, 6).setStandardSlotBackground().addIngredients(r.coke());
                    b.addSlot(CATALYST, 22, 39).setStandardSlotBackground().addItemStacks(List.of(
                            new ItemStack(Metallurgy.COKE), new ItemStack(Items.COAL_BLOCK), new ItemStack(Items.LAVA_BUCKET)));
                    b.addSlot(OUTPUT, 119, 17).setOutputSlotBackground().addItemStack(r.result().copy());
                }
                @Override public void draw(SteelBlastingRecipe r, IRecipeSlotsView slots, GuiGraphics g, double x, double y) {
                    var font = Minecraft.getInstance().font;
                    g.drawString(font, "+", 28, 10, 0x404040, false);
                    g.blitSprite(ResourceLocation.withDefaultNamespace("container/blast_furnace/burn_progress"), 73, 15, 24, 16);
                    g.drawCenteredString(font, text("time", r.cookingTime() / 20F), 85, 34, 0xFFFCDA);
                    g.drawString(font, text("heat"), 46, 48, 0x583022, false);
                }
            },
            new Page<>(BINDING, gui, Items.ENCHANTED_BOOK, "binding", 92) {
                @Override public void setRecipe(IRecipeLayoutBuilder b, AbstractGrimoire r, IFocusGroup focus) {
                    // The old collectible books are search links, not ingredients or ritual rewards.
                    var legacy = item("grimoire_" + r.id);
                    if (legacy != Items.AIR) b.addInvisibleIngredients(CATALYST).addItemStack(new ItemStack(legacy));
                }
                @Override public void draw(AbstractGrimoire r, IRecipeSlotsView slots, GuiGraphics g, double x, double y) {
                    g.blit(r.texture, 2, 1, 0, 0, 30, 30, 30, 30);
                    paragraph(g, Component.literal(r.name), 36, 6, 113);
                    paragraph(g, text("binding_help"), 3, 35, 146);
                }
            },
            new Page<>(DUEL, gui, Items.SMITHING_TABLE, "duel", 89) {
                @Override public void setRecipe(IRecipeLayoutBuilder b, ItemStack sword, IFocusGroup focus) {
                    b.addSlot(OUTPUT, 123, 7).setOutputSlotBackground().addItemStack(sword);
                }
                @Override public void draw(ItemStack sword, IRecipeSlotsView slots, GuiGraphics g, double x, double y) {
                    g.blit(Grimoires.get("phantom_steel").texture, 4, 1, 0, 0, 28, 28, 28, 28);
                    paragraph(g, text("steel_book"), 38, 5, 78);
                    paragraph(g, text("duel_help"), 3, 34, 146);
                }
            },
            new Page<>(BROOD, gui, egg(WyvernVariant.ASH), "brood", 96) {
                @Override public void setRecipe(IRecipeLayoutBuilder b, WyvernVariant r, IFocusGroup focus) {
                    b.addSlot(INPUT, 5, 5).setStandardSlotBackground().addItemStack(new ItemStack(egg(r)));
                }
                @Override public void draw(WyvernVariant r, IRecipeSlotsView slots, GuiGraphics g, double x, double y) {
                    paragraph(g, Component.translatable("entity.arcane_grimoires.wyvern." + r.id), 29, 6, 119);
                    paragraph(g, text("brood_help"), 3, 30, 146);
                }
            });
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        var level = Minecraft.getInstance().level;
        if (level != null) registration.addRecipes(STEEL, level.getRecipeManager().getAllRecipesFor(SteelBlastingRecipe.TYPE)
                .stream().map(holder -> holder.value()).toList());
        registration.addRecipes(BINDING, Grimoires.ALL);
        registration.addRecipes(DUEL, List.of(new ItemStack(item("excalibur"))));
        registration.addRecipes(BROOD, Arrays.asList(WyvernVariant.values()));

        // Include legacy items that are absent from the creative tabs as well.
        for (var id : BuiltInRegistries.ITEM.keySet()) {
            if (!id.getNamespace().equals(ArcaneGrimoires.ID)) continue;
            String path = id.getPath();
            String info = item(path) instanceof com.arcanegrimoires.metallurgy.WyvernArmor ? "wyvern_set"
                    : path.startsWith("grimoire_") || path.equals("knowledge_scroll") ? "legacy"
                    : path.startsWith("wyvern_egg_") ? "egg"
                    : path.endsWith("_spawn_egg") ? "spawn"
                    : switch (path) {
                        case "wyvern_scale" -> "legacy";
                        case "brown_wyvern_scale", "red_wyvern_scale", "green_wyvern_scale", "blue_wyvern_scale" -> "scale";
                        case "medium_magic_stone", "high_magic_stone" -> "stone";
                        case "mana_essence", "affinity_essence" -> "essence";
                        case "yeti_hide", "runic_horn" -> "yeti";
                        case "gladiator_net" -> "net";
                        case "gear_grenade", "steam_grapple", "pocket_turret", "mana_condenser" -> path;
                        case "coliseum_altar" -> "altar";
                        case "arcane_page" -> "page";
                        case "excalibur" -> "duel_help";
                        case "coal_coke", "industrial_blast_furnace" -> "furnace";
                        default -> null;
                    };
            if (info != null) registration.addItemStackInfo(new ItemStack(item(path)), text(info));
        }
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(STEEL, Metallurgy.BLOCK);
        registration.addRecipeCatalysts(DUEL, Items.SMITHING_TABLE);
    }

    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addRecipeClickArea(IndustrialFurnaceScreen.class, 79, 34, 24, 16, STEEL);
    }

    private abstract static class Page<T> implements IRecipeCategory<T> {
        private final RecipeType<T> type;
        private final IDrawable icon;
        private final Component title;
        private final int height;

        Page(RecipeType<T> type, IGuiHelper gui, ItemLike item, String key, int height) {
            this.type = type;
            this.icon = gui.createDrawableItemLike(item);
            this.title = text(key);
            this.height = height;
        }
        @Override public RecipeType<T> getRecipeType() { return type; }
        @Override public Component getTitle() { return title; }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 152; }
        @Override public int getHeight() { return height; }
        protected void paragraph(GuiGraphics g, Component line, int x, int y, int width) {
            g.drawWordWrap(Minecraft.getInstance().font, line, x, y, width, 0x302721);
        }
    }
}
