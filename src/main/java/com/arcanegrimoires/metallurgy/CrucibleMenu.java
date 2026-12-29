package com.arcanegrimoires.metallurgy;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import static com.arcanegrimoires.metallurgy.CrucibleEntity.*;

public final class CrucibleMenu extends AbstractContainerMenu {
    private final Container furnace;
    private final ContainerData data;

    public CrucibleMenu(int id, Inventory inv) {
        this(id, inv, new SimpleContainer(4), new SimpleContainerData(4));
    }

    CrucibleMenu(int id, Inventory inv, Container furnace, ContainerData data) {
        super(Draconic.MENU, id);
        this.furnace = furnace;
        this.data = data;
        addInput(STONE, 26, 17);
        addInput(STEEL, 56, 17);
        addInput(BREATH, 56, 53);
        addSlot(new Slot(furnace, OUTPUT, 116, 35) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        });
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
            addSlot(new Slot(inv, 9 + row * 9 + col, 8 + col * 18, 84 + row * 18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inv, col, 8 + col * 18, 142));
        addDataSlots(data);
    }

    private void addInput(int input, int x, int y) {
        addSlot(new Slot(furnace, input, x, y) {
            @Override public boolean mayPlace(ItemStack stack) { return accepts(input, stack); }
        });
    }

    @Override public boolean stillValid(Player player) { return furnace.stillValid(player); }
    public boolean hot() { return data.get(HEAT) != 0; }
    public int boost() { return data.get(BOOST); }
    public int progress() { return 24 * data.get(PROGRESS) / TIME; }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), original = stack.copy();
        if (index < 4) {
            if (!moveItemStackTo(stack, 4, 40, true)) return ItemStack.EMPTY;
        } else {
            int dest = accepts(STONE, stack) ? STONE : accepts(STEEL, stack) ? STEEL : BREATH;
            if (!accepts(dest, stack) || !moveItemStackTo(stack, dest, dest + 1, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }
}
