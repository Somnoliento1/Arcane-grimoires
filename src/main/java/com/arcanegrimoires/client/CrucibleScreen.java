package com.arcanegrimoires.client;

import com.arcanegrimoires.metallurgy.CrucibleMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class CrucibleScreen extends AbstractContainerScreen<CrucibleMenu> {
    private static final ResourceLocation BG = ResourceLocation.withDefaultNamespace("textures/gui/container/blast_furnace.png");
    private static final ResourceLocation ARROW = ResourceLocation.withDefaultNamespace("container/blast_furnace/burn_progress");

    public CrucibleScreen(CrucibleMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.blit(BG, x, y, 0, 0, imageWidth, imageHeight);
        g.blit(BG, x + 25, y + 16, 55, 16, 18, 18);
        g.drawString(font, "+", x + 46, y + 21, 0x404040, false);
        int progress = menu.progress();
        String status = !menu.hot() ? "cold" : menu.boost() > 0 ? "boost" : "hot";
        g.drawCenteredString(font, Component.translatable("container.arcane_grimoires." + status,
                (menu.boost() + 19) / 20), x + 121, y + 59, !menu.hot() ? 0xff6868 : 0xf5bbff);
        if (progress > 0) g.blitSprite(ARROW, 24, 16, 0, 0, x + 79, y + 34, progress, 16);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
        if (hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.index < 3 && menu.getCarried().isEmpty()) {
            String key = switch (hoveredSlot.index) {
                case 0 -> "item.arcane_grimoires.high_magic_stone";
                case 1 -> "item.arcane_grimoires.steel_ingot";
                default -> "item.minecraft.dragon_breath";
            };
            g.renderTooltip(font, Component.translatable(key), mouseX, mouseY);
        }
    }
}
