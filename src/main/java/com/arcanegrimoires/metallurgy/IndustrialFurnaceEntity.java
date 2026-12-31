package com.arcanegrimoires.metallurgy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class IndustrialFurnaceEntity extends BaseContainerBlockEntity {
    static final int IRON = 0, COKE = 1, FUEL = 2, OUTPUT = 3;
    static final int BURN = 0, CAPACITY = 1, PROGRESS = 2, DURATION = 3;
    private NonNullList<ItemStack> items = NonNullList.withSize(4, ItemStack.EMPTY);
    private final SimpleContainerData data = new SimpleContainerData(4);

    IndustrialFurnaceEntity(BlockPos pos, BlockState state) { super(Metallurgy.ENTITY, pos, state); }

    @Override protected Component getDefaultName() { return Metallurgy.BLOCK.getName(); }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> items) { this.items = items; }
    @Override public int getContainerSize() { return items.size(); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inv) {
        return new IndustrialFurnaceMenu(id, inv, this, data);
    }

    static int heat(ItemStack stack) {
        if (stack.is(Metallurgy.COKE)) return 3200;
        if (stack.is(Items.COAL_BLOCK)) return 16000;
        if (stack.is(Items.LAVA_BUCKET)) return 20000;
        return 0;
    }

    static boolean accepts(int slot, ItemStack stack) {
        return switch (slot) {
            case IRON -> stack.is(Items.IRON_INGOT);
            case COKE -> stack.is(Metallurgy.COKE);
            case FUEL -> heat(stack) > 0;
            default -> false;
        };
    }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return accepts(slot, stack); }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putIntArray("HeatAndProgress", new int[]{data.get(BURN), data.get(CAPACITY), data.get(PROGRESS), data.get(DURATION)});
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(4, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        int[] saved = tag.getIntArray("HeatAndProgress");
        if (saved.length == 4) for (int i = 0; i < 4; i++) data.set(i, saved[i]);
    }

    private boolean canFit(ItemStack result) {
        ItemStack out = getItem(OUTPUT);
        return out.isEmpty() || ItemStack.isSameItemSameComponents(out, result)
                && out.getCount() + result.getCount() <= out.getMaxStackSize();
    }

    private void ignite() {
        ItemStack fuel = getItem(FUEL);
        int ticks = heat(fuel);
        if (ticks == 0) return;
        data.set(BURN, ticks);
        data.set(CAPACITY, ticks);
        if (fuel.is(Items.LAVA_BUCKET)) setItem(FUEL, new ItemStack(Items.BUCKET));
        else fuel.shrink(1);
    }

    public static void tick(Level world, BlockPos pos, BlockState state, IndustrialFurnaceEntity furnace) {
        var data = furnace.data;
        int burn = data.get(BURN), progress = data.get(PROGRESS);
        if (burn > 0) data.set(BURN, burn - 1);
        var iron = furnace.getItem(IRON);
        var coke = furnace.getItem(COKE);
        boolean cooking = false;
        if (!iron.isEmpty() && !coke.isEmpty() && (data.get(BURN) > 0 || heat(furnace.getItem(FUEL)) > 0)) {
            var input = new SteelBlastingRecipe.Input(iron, coke);
            var match = world.getRecipeManager().getRecipeFor(SteelBlastingRecipe.TYPE, input, world);
            if (match.isPresent()) {
                var recipe = match.get().value();
                if (furnace.canFit(recipe.getResultItem(world.registryAccess()))) {
                    if (data.get(BURN) == 0) furnace.ignite();
                    cooking = true;
                    data.set(DURATION, recipe.cookingTime());
                    data.set(PROGRESS, progress + 1);
                    if (progress + 1 >= recipe.cookingTime()) {
                        var result = recipe.assemble(input, world.registryAccess());
                        iron.shrink(1);
                        coke.shrink(1);
                        if (furnace.getItem(OUTPUT).isEmpty()) furnace.setItem(OUTPUT, result);
                        else furnace.getItem(OUTPUT).grow(result.getCount());
                        data.set(PROGRESS, 0);
                    }
                }
            }
        }
        if (!cooking) data.set(PROGRESS, 0);
        boolean lit = data.get(BURN) > 0;
        if (lit != state.getValue(BlockStateProperties.LIT))
            world.setBlock(pos, state.setValue(BlockStateProperties.LIT, lit), 3);
        if (burn > 0 || cooking || progress > 0) furnace.setChanged();
    }
}
