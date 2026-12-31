package com.arcanegrimoires.client.jei;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.worldgen.EssenceExtractor;
import com.arcanegrimoires.worldgen.CampLootItems;
import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.client.DimensionalStorageScreen;
import com.arcanegrimoires.client.IndustrialFurnaceScreen;
import com.arcanegrimoires.duel.Duels;
import com.arcanegrimoires.duel.Guardian;
import com.arcanegrimoires.duel.RelicItem;
import com.arcanegrimoires.experimental.WyvernVariant;
import com.arcanegrimoires.metallurgy.Metallurgy;
import com.arcanegrimoires.metallurgy.Draconic;
import com.arcanegrimoires.metallurgy.InfusionRecipe;
import com.arcanegrimoires.metallurgy.WyvernArmor;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import com.arcanegrimoires.metallurgy.SteelBlastingRecipe;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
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
    private static final RecipeType<ItemStack> FUSION = type("draconic_crucible", ItemStack.class);
    private static final RecipeType<InfusionRecipe> INFUSION = type("dragon_infusion", InfusionRecipe.class);
    private static final RecipeType<EssenceExtractor.Batch> DISTILL = type("distillation", EssenceExtractor.Batch.class);
    private static final RecipeType<SteelBlastingRecipe> STEEL = type("steel_blasting", SteelBlastingRecipe.class);
    private static final RecipeType<AbstractGrimoire> BINDING = type("binding", AbstractGrimoire.class);
    private static final RecipeType<ItemStack> DUEL = type("saber_duel", ItemStack.class);
    private static final RecipeType<WyvernVariant> BROOD = type("incubation", WyvernVariant.class);

    private static <T> RecipeType<T> type(String name, Class<T> cls) {
        return RecipeType.create(ArcaneGrimoires.ID, name, cls);
    }
    private static Item item(String id) { return BuiltInRegistries.ITEM.get(ArcaneGrimoires.id(id)); }
    private static Item egg(WyvernVariant variant) { return item("wyvern_egg_" + variant.id); }
    /** A cauldron with water has no item of its own. */
    private static ItemStack altar(Guardian guardian) { return new ItemStack(guardian == Guardian.NEREA ? Items.CAULDRON : guardian.altar); }
    private static Component text(String key, Object... args) {
        return Component.translatable("jei.arcane_grimoires." + key, args);
    }
    @Override public ResourceLocation getPluginUid() { return ArcaneGrimoires.id("jei"); }

    @Override public void registerItemSubtypes(ISubtypeRegistration registration) {
        var subtype = new ISubtypeInterpreter<ItemStack>() {
            @Override public Object getSubtypeData(ItemStack stack, UidContext context) {
                return WyvernArmor.infused(stack) ? "dragon_infused" : null;
            }
            @Override public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) {
                return WyvernArmor.infused(stack) ? "dragon_infused" : "";
            }
        };
        WyvernArmor.pieces().forEach(item -> registration.registerSubtypeInterpreter(item, subtype));
    }

    @Override public void onRuntimeAvailable(mezz.jei.api.runtime.IJeiRuntime runtime) {
        // Creative tabs normally supply these stacks. Fill gaps only if JEI missed a variant.
        var manager = runtime.getIngredientManager();
        var visible = manager.getAllItemStacks().stream().filter(s -> s.getItem() instanceof WyvernArmor && WyvernArmor.infused(s))
                .map(ItemStack::getItem).collect(java.util.stream.Collectors.toSet());
        var missing = WyvernArmor.pieces().stream().filter(piece -> !visible.contains(piece))
                .map(WyvernArmor::temperedStack).toList();
        if (!missing.isEmpty()) manager.addIngredientsAtRuntime(mezz.jei.api.constants.VanillaTypes.ITEM_STACK, missing);
    }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(
            new Page<>(FUSION, gui, Draconic.BLOCK, "fusion", 124) {
                @Override public void setRecipe(IRecipeLayoutBuilder b, ItemStack result, IFocusGroup focus) {
                    b.addSlot(INPUT, 4, 7).setStandardSlotBackground().addItemStack(Draconic.stone().getDefaultInstance());
                    b.addSlot(INPUT, 25, 7).setStandardSlotBackground().addItemStack(Metallurgy.STEEL.getDefaultInstance());
                    b.addSlot(INPUT, 46, 7).setStandardSlotBackground().addItemStack(Items.DRAGON_BREATH.getDefaultInstance());
                    b.addSlot(OUTPUT, 100, 7).setOutputSlotBackground().addItemStack(result);
                    b.addSlot(OUTPUT, 128, 7).setStandardSlotBackground().addItemStack(Items.GLASS_BOTTLE.getDefaultInstance());
                }
                @Override public void draw(ItemStack result, IRecipeSlotsView slots, GuiGraphics g, double x, double y) {
                    g.drawString(Minecraft.getInstance().font, "→", 74, 11, 0x632A82, false);
                    paragraph(g, text("fusion_help"), 3, 32, 146);
                }
            },
            new Page<>(INFUSION, gui, Draconic.INGOT, "infusion", 114) {
                @Override public void setRecipe(IRecipeLayoutBuilder b, InfusionRecipe recipe, IFocusGroup focus) {
                    var inputs = recipe.getIngredients();
                    for (int i = 0; i < inputs.size(); i++) if (!inputs.get(i).isEmpty())
                        b.addSlot(INPUT, 6 + i%3*18, 5 + i/3*18).setStandardSlotBackground().addIngredients(inputs.get(i));
                    b.addSlot(OUTPUT, 109, 23).setOutputSlotBackground()
                            .addItemStack(recipe.getResultItem(Minecraft.getInstance().level.registryAccess()).copy());
                }
                @Override public void draw(InfusionRecipe r, IRecipeSlotsView slots, GuiGraphics g, double x, double y) {
                    g.drawString(Minecraft.getInstance().font, "→", 76, 27, 0x632A82, false);
                    paragraph(g, text("infusion_help"), 3, 63, 146);
                }
            },
            new Page<>(DISTILL, gui, EssenceExtractor.BLOCK, "distillation", 74) {
                @Override public void setRecipe(IRecipeLayoutBuilder b, EssenceExtractor.Batch r, IFocusGroup focus) {
                    b.addSlot(INPUT, 9, 4).setStandardSlotBackground().addItemStack(new ItemStack(r.stone()));
                    b.addSlot(INPUT, 37, 4).setStandardSlotBackground().addItemStack(new ItemStack(Items.GLASS_BOTTLE));
                    b.addSlot(OUTPUT, 115, 4).setOutputSlotBackground().addItemStack(new ItemStack(CampLootItems.ARCANE,r.amount()));
                }
                @Override public void draw(EssenceExtractor.Batch r, IRecipeSlotsView slots, GuiGraphics g,double x,double y) {
                    g.drawString(Minecraft.getInstance().font, "→", 78, 8, 0x164268, false);
                    paragraph(g, text("distill_help"), 3, 28, 146);
                }
            },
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
            new Page<>(BINDING, gui, Items.ENCHANTED_BOOK, "binding", 121) {
                @Override public void setRecipe(IRecipeLayoutBuilder b, AbstractGrimoire r, IFocusGroup focus) {
                    // The old collectible books are search links, not ingredients or ritual rewards.
                    var legacy = item("grimoire_" + r.id);
                    if (legacy != Items.AIR) b.addInvisibleIngredients(CATALYST).addItemStack(new ItemStack(legacy));
                }
                @Override public void draw(AbstractGrimoire r, IRecipeSlotsView slots, GuiGraphics g, double x, double y) {
                    g.blit(r.texture, 2, 1, 0, 0, 30, 30, 30, 30);
                    paragraph(g, r.title(), 36, 6, 113);
                    paragraph(g, text("binding_help"), 3, 35, 146);
                    if ("thornwood".equals(r.id)) {
                        var font = Minecraft.getInstance().font;
                        for (int slot : new int[]{3, 5}) {
                            var line = Component.translatable("gui.arcane_grimoires.level",
                                    com.arcanegrimoires.book.Spell.REQUIRED_LEVELS[slot])
                                    .append(" · ").append(r.technique(slot));
                            float scale = Math.min(1F, 145F / font.width(line));
                            g.pose().pushPose();
                            g.pose().translate(3, slot == 3 ? 94 : 107, 0);
                            g.pose().scale(scale, scale, 1);
                            g.drawString(font, line, 0, 0, 0x244B22, false);
                            g.pose().popPose();
                        }
                    }
                }
            },
            new Page<>(DUEL, gui, item("holy_grail"), "duel", 98) {
                @Override public void setRecipe(IRecipeLayoutBuilder b, ItemStack sword, IFocusGroup focus) {
                    b.addSlot(OUTPUT, 123, 7).setOutputSlotBackground().addItemStack(sword);
                    if (sword.getItem() instanceof RelicItem relic) b.addInvisibleIngredients(CATALYST).addItemStack(altar(relic.guardian));
                }
                @Override public void draw(ItemStack sword, IRecipeSlotsView slots, GuiGraphics g, double x, double y) {
                    if (sword.getItem() instanceof RelicItem relic) {
                        var guardian = relic.guardian;
                        g.blit(guardian.grimoire().texture, 4, 1, 0, 0, 28, 28, 28, 28);
                        paragraph(g, text("duel_level", guardian.grimoire().title()), 38, 5, 78);
                        paragraph(g, text("guardian_help", guardian.altar.getName(), guardian.title()), 3, 34, 146);
                        return;
                    }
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
        registration.addRecipes(DISTILL, EssenceExtractor.BATCHES);
        var level = Minecraft.getInstance().level;
        if (level != null) registration.addRecipes(STEEL, level.getRecipeManager().getAllRecipesFor(SteelBlastingRecipe.TYPE)
                .stream().map(holder -> holder.value()).toList());
        registration.addRecipes(FUSION, List.of(Draconic.INGOT.getDefaultInstance()));
        if (level != null) registration.addRecipes(INFUSION, level.getRecipeManager()
                .getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING).stream()
                .map(holder -> holder.value()).filter(InfusionRecipe.class::isInstance).map(InfusionRecipe.class::cast).toList());
        registration.addRecipes(BINDING, Grimoires.ALL);
        registration.addRecipes(DUEL, java.util.stream.Stream.concat(java.util.stream.Stream.of(new ItemStack(item("excalibur"))),
                Arrays.stream(Guardian.values()).map(guardian -> new ItemStack(Duels.relic(guardian)))).toList());
        for (var guardian : Guardian.values()) registration.addItemStackInfo(new ItemStack(Duels.relic(guardian)),
                text("relic_help", guardian.title(), guardian.grimoire().title()));
        registration.addRecipes(BROOD, Arrays.asList(WyvernVariant.values()));

        for (var armor : WyvernArmor.pieces()) registration.addItemStackInfo(armor.temperedStack(), text("infusion_help"));
        // Include legacy items that are absent from the creative tabs as well.
        for (var id : BuiltInRegistries.ITEM.keySet()) {
            if (!id.getNamespace().equals(ArcaneGrimoires.ID)) continue;
            String path = id.getPath();
            String info = item(path) instanceof com.arcanegrimoires.metallurgy.WyvernArmor ? "wyvern_set"
                    : path.startsWith("grimoire_") || path.equals("knowledge_scroll") ? "legacy"
                    : path.startsWith("wyvern_egg_") ? "egg"
                    : item(path) instanceof com.arcanegrimoires.dungeon.DungeonGear.Piece piece ? "dungeon_" + piece.kind.getSerializedName()
                    : path.startsWith("forbidden_page_") ? "forbidden_page"
                    : item(path) instanceof com.arcanegrimoires.secret.SecretRelicItem ? "secret_relic"
                    : path.equals("champion_gladius") ? "dungeon_gladiator"
                    : path.startsWith("fang_") ? "dungeon_" + path.substring(5)
                    : path.endsWith("_spawn_egg") ? "spawn"
                    : switch (path) {
                        case "low_magic_stone" -> "low_stone";
                        case "wyvern_scale" -> "legacy";
                        case "brown_wyvern_scale", "red_wyvern_scale", "green_wyvern_scale", "blue_wyvern_scale" -> "scale";
                        case "medium_magic_stone", "high_magic_stone" -> "stone";
                        case "mana_essence", "affinity_essence" -> "essence";
                        case "yeti_hide", "runic_horn" -> "yeti";
                        case "gladiator_net" -> "net";
                        case "gear_grenade", "steam_grapple", "pocket_turret", "mana_condenser" -> path;
                        case "coliseum_altar" -> "altar";
                        case "spring_ring", "haste_ring", "thrift_ring" -> "ring";
                        case "reaper_ring", "resonance_ring", "reserve_amulet" -> path;
                        case "impetus_amulet", "aegis_amulet" -> "amulet";
                        case "arcane_page" -> "page";
                        case "sealed_page", "rupture_horn", "relic_heraldo", "rift_heart" -> path;
                        case "excalibur", "holy_grail" -> "duel_help";
                        case "coal_coke", "industrial_blast_furnace" -> "furnace";
                        default -> null;
                    };
            if (info != null) registration.addItemStackInfo(new ItemStack(item(path)), text(info));
        }
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(FUSION, Draconic.BLOCK);
        registration.addRecipeCatalysts(INFUSION, Items.CRAFTING_TABLE);
        registration.addRecipeCatalysts(DISTILL, EssenceExtractor.BLOCK);
        registration.addRecipeCatalysts(STEEL, Metallurgy.BLOCK);
        registration.addRecipeCatalysts(DUEL, java.util.stream.Stream.concat(java.util.stream.Stream.of(item("holy_grail")),
                Arrays.stream(Guardian.values()).map(guardian -> altar(guardian).getItem())).toArray(ItemLike[]::new));
    }

    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(DimensionalStorageScreen.class, new IGuiContainerHandler<DimensionalStorageScreen>() {
            @Override public List<Rect2i> getGuiExtraAreas(DimensionalStorageScreen screen) { return List.of(screen.charmPanel()); }
        });
        registration.addRecipeClickArea(com.arcanegrimoires.client.CrucibleScreen.class, 79, 34, 24, 16, FUSION);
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
