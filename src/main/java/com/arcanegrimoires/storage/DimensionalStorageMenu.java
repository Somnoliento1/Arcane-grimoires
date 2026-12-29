package com.arcanegrimoires.storage;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.charm.CharmSlots;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class DimensionalStorageMenu extends AbstractContainerMenu {
    public static final MenuType<DimensionalStorageMenu> TYPE = new MenuType<>(DimensionalStorageMenu::new, FeatureFlags.VANILLA_SET);
    /** The charm panel hangs from the left of the storage. Its slots come after the ones of the player. */
    public static final int CHARMS_X=-29,CHARMS_Y=12,CHARMS_WIDTH=28,CHARMS_HEIGHT=68;
    private static final int CHARMS_START=DimensionalStorage.SIZE+36;
    private final Container storage;
    private final DataSlot book = DataSlot.standalone();
    private final DataSlot manifested = DataSlot.standalone();
    private final Player owner;

    public static void register() {
        Registry.register(BuiltInRegistries.MENU, ArcaneGrimoires.id("dimensional_storage"), TYPE);
    }

    public DimensionalStorageMenu(int id, Inventory inventory) {
        this(id,inventory,new SimpleContainer(DimensionalStorage.SIZE),new SimpleContainer(CharmSlots.SIZE));
    }

    public DimensionalStorageMenu(int id, Inventory inventory, Container storage, Container charms) {
        super(TYPE,id);
        this.owner=inventory.player;
        this.storage=storage;
        checkContainerSize(storage,DimensionalStorage.SIZE);
        storage.startOpen(owner);
        for(int row=0;row<2;row++) for(int col=0;col<9;col++)
            addSlot(new Slot(storage,col+row*9,8+col*18,18+row*18));
        for(int row=0;row<3;row++) for(int col=0;col<9;col++)
            addSlot(new Slot(inventory,col+row*9+9,8+col*18,67+row*18));
        for(int col=0;col<9;col++) addSlot(new Slot(inventory,col,8+col*18,125));
        for(int slot=0;slot<CharmSlots.SIZE;slot++) addSlot(new CharmSlot(charms,slot));
        addDataSlot(book);addDataSlot(manifested);
        updateHeader();
    }

    private final class CharmSlot extends Slot {
        CharmSlot(Container charms,int slot) {
            super(charms,slot,CHARMS_X+6,CHARMS_Y+6+slot*18+(slot==CharmSlots.AMULET?4:0));
        }
        @Override public Pair<ResourceLocation,ResourceLocation> getNoItemIcon(){
            return Pair.of(InventoryMenu.BLOCK_ATLAS,ArcaneGrimoires.id(getContainerSlot()==CharmSlots.AMULET?"item/empty_amulet":"item/empty_ring"));
        }
        @Override public boolean mayPlace(ItemStack stack){return CharmSlots.accepts(container,getContainerSlot(),stack);}
        @Override public int getMaxStackSize(){return 1;}
        @Override public void setChanged(){
            super.setChanged();
            if(owner instanceof ServerPlayer player)ArcaneNetwork.send(player);
        }
    }

    private void updateHeader() {
        if(owner instanceof ServerPlayer) {
            var data=GrimoireHolder.of(owner);
            book.set(Grimoires.ALL.indexOf(data.activeBook())+1);
            manifested.set(data.bookManifested(data.active)?1:0);
        }
    }

    @Override public void broadcastChanges(){updateHeader();super.broadcastChanges();}
    public int bookIcon(){return manifested.get()==0?book.get():0;}

    @Override public boolean stillValid(Player player) {
        if(player.level().isClientSide) return true;
        var data=GrimoireHolder.of(player);
        return player==owner && player.isAlive() && !player.isSpectator() && data.assigned() && !data.binding;
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if(index<0||index>=slots.size())return ItemStack.EMPTY;
        Slot slot=slots.get(index);
        if(!slot.hasItem())return ItemStack.EMPTY;
        ItemStack stack=slot.getItem(),original=stack.copy();
        if(index<DimensionalStorage.SIZE||index>=CHARMS_START) {
            if(!moveItemStackTo(stack,DimensionalStorage.SIZE,CHARMS_START,true))return ItemStack.EMPTY;
        } else if(!moveItemStackTo(stack,CHARMS_START,slots.size(),false)&&!moveItemStackTo(stack,0,DimensionalStorage.SIZE,false))return ItemStack.EMPTY;
        if(stack.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();
        if(stack.getCount()==original.getCount())return ItemStack.EMPTY;
        slot.onTake(player,stack);
        return original;
    }

    @Override public void removed(Player player) {
        super.removed(player);
        storage.stopOpen(player);
    }
}
