package com.arcanegrimoires.client;

import com.arcanegrimoires.metallurgy.IndustrialFurnaceMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class IndustrialFurnaceScreen extends AbstractContainerScreen<IndustrialFurnaceMenu> {
    private static final ResourceLocation BG = ResourceLocation.withDefaultNamespace("textures/gui/container/blast_furnace.png");
    private static final ResourceLocation FIRE = ResourceLocation.withDefaultNamespace("container/blast_furnace/lit_progress");
    private static final ResourceLocation ARROW = ResourceLocation.withDefaultNamespace("container/blast_furnace/burn_progress");

    public IndustrialFurnaceScreen(IndustrialFurnaceMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.blit(BG, x, y, 0, 0, imageWidth, imageHeight);
        g.blit(BG, x + 25, y + 16, 55, 16, 18, 18);
        g.drawString(font, "+", x + 46, y + 21, 0x404040, false);
        int flame = menu.flame(), progress = menu.progress();
        if (flame > 0) g.blitSprite(FIRE, 14, 14, 0, 14 - flame, x + 56, y + 50 - flame, 14, flame);
        if (progress > 0) g.blitSprite(ARROW, 24, 16, 0, 0, x + 79, y + 34, progress, 16);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
        if (hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.index < 3 && menu.getCarried().isEmpty()) {
            String key = switch (hoveredSlot.index) {
                case 0 -> "item.minecraft.iron_ingot";
                case 1 -> "item.arcane_grimoires.coal_coke";
                default -> "container.arcane_grimoires.high_heat";
            };
            g.renderTooltip(font, Component.translatable(key), mouseX, mouseY);
        }
    }
}
