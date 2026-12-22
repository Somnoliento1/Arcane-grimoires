package com.arcanegrimoires.storage;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

/** Independent of the vanilla inventory, including its death drops. */
public final class DimensionalStorage extends SimpleContainer {
    public static final int SIZE = 18;
    public DimensionalStorage() { super(SIZE); }

    public CompoundTag save(HolderLookup.Provider registries) {
        var items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        for (int i=0;i<SIZE;i++) items.set(i,getItem(i));
        return ContainerHelper.saveAllItems(new CompoundTag(),items,registries);
    }

    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        var items = NonNullList.withSize(SIZE,ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag,items,registries);
        for (int i=0;i<SIZE;i++) setItem(i,items.get(i));
    }

    public void copyFrom(DimensionalStorage other) {
        for (int i=0;i<SIZE;i++) setItem(i,other.getItem(i).copy());
    }
}
