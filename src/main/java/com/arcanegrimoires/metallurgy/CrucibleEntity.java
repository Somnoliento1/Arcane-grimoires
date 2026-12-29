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

public final class CrucibleEntity extends BaseContainerBlockEntity {
    static final int STONE = 0, STEEL = 1, BREATH = 2, OUTPUT = 3;
    static final int HEAT = 0, BOOST = 1, PROGRESS = 2, RESERVED = 3;
    private NonNullList<ItemStack> items = NonNullList.withSize(4, ItemStack.EMPTY);
    private final SimpleContainerData data = new SimpleContainerData(4);

    CrucibleEntity(BlockPos pos, BlockState state) { super(Draconic.ENTITY, pos, state); }

    @Override protected Component getDefaultName() { return Draconic.BLOCK.getName(); }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> items) { this.items = items; }
    @Override public int getContainerSize() { return items.size(); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inv) {
        return new CrucibleMenu(id, inv, this, data);
    }

    public static final int TIME = 240;
    static boolean accepts(int slot, ItemStack stack) {
        return switch (slot) {
            case STONE -> stack.is(Draconic.stone());
            case STEEL -> stack.is(Metallurgy.STEEL);
            case BREATH -> stack.is(Items.DRAGON_BREATH);
            default -> false;
        };
    }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return accepts(slot, stack); }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putIntArray("HeatAndProgress", new int[]{data.get(HEAT), data.get(BOOST), data.get(PROGRESS), data.get(RESERVED)});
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

    public void overheat() {
        data.set(BOOST, 1200);
        setChanged();
    }

    static void tick(Level world, BlockPos pos, BlockState state, CrucibleEntity c) {
        var below = world.getBlockState(pos.below());
        boolean hot = below.is(net.minecraft.world.level.block.Blocks.LAVA)
                || below.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)
                || below.is(net.minecraft.world.level.block.Blocks.SOUL_FIRE);
        var data = c.data;
        data.set(HEAT, hot ? 1 : 0);
        int boost = data.get(BOOST), progress = data.get(PROGRESS);
        if (boost > 0) data.set(BOOST, boost - 1);
        boolean ready = accepts(STONE, c.getItem(STONE)) && accepts(STEEL, c.getItem(STEEL))
                && accepts(BREATH, c.getItem(BREATH));
        boolean lit = hot && ready && c.canFit(Draconic.INGOT.getDefaultInstance());
        if (!ready) data.set(PROGRESS, 0);
        if (lit) {
            progress += boost > 0 ? 2 : 1;
            if (progress >= TIME) {
                for (int i = 0; i < OUTPUT; i++) c.getItem(i).shrink(1);
                if (c.getItem(OUTPUT).isEmpty()) c.setItem(OUTPUT, Draconic.INGOT.getDefaultInstance());
                else c.getItem(OUTPUT).grow(1);
                ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
                if (c.getItem(BREATH).isEmpty()) c.setItem(BREATH, bottle);
                else net.minecraft.world.level.block.Block.popResource(world, pos.above(), bottle);
                progress = 0;
            }
            data.set(PROGRESS, progress);
        }
        if (lit != state.getValue(BlockStateProperties.LIT))
            world.setBlock(pos, state.setValue(BlockStateProperties.LIT, lit), 3);
        if (lit || boost > 0 || !ready && progress > 0) c.setChanged();
    }
}
