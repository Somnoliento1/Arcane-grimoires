package com.arcanegrimoires.client;

import com.arcanegrimoires.net.ArcaneNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class GrimoireSelectionScreen extends Screen {
    private static final Component MESSAGE = Component.translatable("gui.arcane_grimoires.selection");
    private static final String[] RUNES = {"◇", "✦", "◊", "§", "△", "✧"};
    private int ticks;

    public GrimoireSelectionScreen() {
        super(MESSAGE);
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.translatable("gui.arcane_grimoires.accept"), button -> {
            button.active = false;
            ArcaneClient.send(ArcaneNetwork.ACCEPT, 0);
        }).bounds(width / 2 - 76, height / 2 + 20, 152, 22).build());
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public void tick() { ticks++; }
    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xE80D0C18, 0xF9171026);
        int panelWidth = Math.min(390, width - 24);
        int left = (width - panelWidth) / 2, top = height / 2 - 65;
        graphics.fillGradient(left, top, left + panelWidth, top + 128, 0xD8251C32, 0xED151020);
        graphics.renderOutline(left, top, panelWidth, 128, 0xABD8AD62);
        graphics.renderOutline(left + 4, top + 4, panelWidth - 8, 120, 0x4CEFCB86);
        float clock = ticks + partialTick;
        for (int i = 0; i < 24; i++) {
            double a = i * 2.399963 + clock * (i % 2 == 0 ? 0.006 : -0.008);
            int x = width / 2 + (int) (Math.cos(a) * (panelWidth / 2.4 + i % 4 * 7));
            int y = height / 2 + (int) (Math.sin(a) * (43 + i % 5 * 7));
            graphics.drawCenteredString(font, RUNES[i % RUNES.length], x, y, 0xFF806A88);
        }
        graphics.drawCenteredString(font, "✦", width / 2, top + 23, 0xFFF2CB7D);
        if (font.width(MESSAGE) <= panelWidth - 18) {
            graphics.drawCenteredString(font, MESSAGE, width / 2, height / 2 - 11, 0xFFFAE8CB);
        } else {
            graphics.drawCenteredString(font, net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.choose"), width / 2, height / 2 - 15, 0xFFFAE8CB);
            graphics.drawCenteredString(font, net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.random"), width / 2, height / 2 - 3, 0xFFFAE8CB);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }
}
