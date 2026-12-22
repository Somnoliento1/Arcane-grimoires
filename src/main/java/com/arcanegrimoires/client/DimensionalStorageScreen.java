package com.arcanegrimoires.client;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.client.vfx.ArcaneScene;
import com.arcanegrimoires.storage.DimensionalStorageMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** Standard 2x9 slots, with the elemental insignia painted into the header (not an inventory slot). */
public final class DimensionalStorageScreen extends AbstractContainerScreen<DimensionalStorageMenu> {
    private static final ResourceLocation TEXTURE=ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");

    public DimensionalStorageScreen(DimensionalStorageMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title);
        imageWidth=176;imageHeight=150;
        inventoryLabelY=imageHeight-94;
    }

    @Override public void render(GuiGraphics graphics,int mouseX,int mouseY,float partial){
        super.render(graphics,mouseX,mouseY,partial);
        renderTooltip(graphics,mouseX,mouseY);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mouseX,int mouseY){
        g.blit(TEXTURE,leftPos,topPos,0,0,imageWidth,53);
        g.blit(TEXTURE,leftPos,topPos+53,0,126,imageWidth,96);
        int icon=menu.bookIcon();
        if(icon>0&&icon<=Grimoires.ALL.size()&&minecraft!=null&&minecraft.player!=null){
            var book=Grimoires.ALL.get(icon-1);
            if(ArcaneScene.grimoireStored(minecraft.player,book)){
                int x=leftPos+imageWidth-17,y=topPos+5;
                // The tiny engraved crest is decorative; it has no slot or hit-test.
                g.fill(x-2,y-1,x+11,y+10,0xFF68546D);
                g.fill(x-1,y,x+10,y+9,0xFF342F40);
                GrimoireHudOverlay.drawIcon(g,book,x,y);
            }
        }
    }
}