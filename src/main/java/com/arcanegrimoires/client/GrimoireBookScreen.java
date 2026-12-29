package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Spell;
import com.arcanegrimoires.client.vfx.ArcaneBookArt;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.magic.ElementalCombos;
import com.arcanegrimoires.magic.RealityRift;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import java.util.function.BooleanSupplier;

final class GrimoireBookScreen extends Screen {
    private static final ResourceLocation PARCHMENT = ArcaneGrimoires.id("textures/gui/codex_parchment.png");
    private static final int INK = 0xFF392419;
    private static final int FADED_INK = 0xFF724F38;

    private final PaperButton[] keys = new PaperButton[8];
    private int left, top, panelWidth, panelHeight, half;
    private int capturing = -1;
    private String keyError = "";

    GrimoireBookScreen() {
        super(Component.literal("Códice arcano"));
    }

    @Override
    protected void init() {
        panelWidth = Math.min(420, width - 16);
        panelHeight = Math.min(215, height - 12);
        half = panelWidth / 2;
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;

        int columnWidth = (half - 21) / 2;
        int firstRow = top + panelHeight - 82;
        for (int slot = 0; slot < keys.length; slot++) {
            int index = slot;
            int x = left + 9 + (slot / 4) * columnWidth;
            int y = firstRow + slot % 4 * 16;
            int labelWidth = Math.min(30, columnWidth / 2);
            var tab = new PaperButton(x, y, labelWidth, 14, Component.literal("" + Spell.REQUIRED_LEVELS[slot]),
                    () -> ArcaneClient.selected = index, () -> ArcaneClient.selected == index);
            tab.setTooltip(Tooltip.create(Component.literal("Nivel " + Spell.REQUIRED_LEVELS[slot])));
            addRenderableWidget(tab);
            keys[slot] = new PaperButton(x + labelWidth + 2, y, columnWidth - labelWidth - 5, 14,
                    ArcaneClient.SPELL_KEYS[slot].getTranslatedKeyMessage(), () -> {
                        ArcaneClient.selected = index;
                        capturing = index;
                        keyError = "";
                    }, () -> capturing == index);
            keys[slot].setTooltip(Tooltip.create(Component.literal("Reasignar tecla")));
            addRenderableWidget(keys[slot]);
        }
        int bottom = top + panelHeight - 21;
        var controls = new PaperButton(left + panelWidth - 68, bottom, 58, 13, Component.literal("Controles"),
                () -> minecraft.setScreen(new KeyBindsScreen(this, minecraft.options)), () -> false);
        addRenderableWidget(controls);
        if (ArcaneClient.state != null && !ArcaneClient.state.second().isEmpty()) {
            var swap = new PaperButton(left + half + 11, bottom, Math.min(71, half - 82), 13, Component.literal("Alternar"),
                    () -> ArcaneClient.send(ArcaneNetwork.SWAP, 0), () -> false);
            if (swap.getWidth() >= 38) { addRenderableWidget(swap); }
        }
        refreshKeys();
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    @Override
    public void tick() {
        refreshKeys();
    }

    private void refreshKeys() {
        for (int slot = 0; slot < keys.length; slot++) {
            if (keys[slot] != null) {
                keys[slot].setMessage(slot == capturing ? Component.literal("…") : ArcaneClient.SPELL_KEYS[slot].getTranslatedKeyMessage());
            }
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (capturing >= 0) {
            if (key == GLFW.GLFW_KEY_ESCAPE) { cancelCapture(); }
            else if (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) { bind(InputConstants.UNKNOWN); }
            else { bind(InputConstants.getKey(key, scan)); }
            return true;
        }
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_8) {
            ArcaneClient.selected = key - GLFW.GLFW_KEY_1;
            return true;
        }
        if (ArcaneClient.codex.matches(key, scan)) {
            onClose();
            return true;
        }
        if (ArcaneClient.swap.matches(key, scan) && ArcaneClient.state != null && !ArcaneClient.state.second().isEmpty()) {
            ArcaneClient.send(ArcaneNetwork.SWAP, 0);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (capturing >= 0) {
            bind(InputConstants.Type.MOUSE.getOrCreate(button));
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    private void bind(InputConstants.Key key) {
        KeyMapping chosen = ArcaneClient.SPELL_KEYS[capturing];
        if (!key.equals(InputConstants.UNKNOWN)) {
            for (KeyMapping other : ArcaneClient.SPELL_KEYS) {
                if (other != chosen && key.equals(KeyBindingHelper.getBoundKeyOf(other))) {
                    keyError = "Esa tecla ya lanza otra técnica.";
                    return;
                }
            }
            for (KeyMapping control : new KeyMapping[]{ArcaneClient.codex, ArcaneClient.manifest, ArcaneClient.swap, ArcaneClient.shadowStep,
                    ArcaneClient.secret}) {
                if (key.equals(KeyBindingHelper.getBoundKeyOf(control))) {
                    keyError = "Esa tecla ya tiene una acción arcana.";
                    return;
                }
            }
        }
        minecraft.options.setKey(chosen, key);
        KeyMapping.resetMapping();
        minecraft.options.save();
        cancelCapture();
    }

    private void cancelCapture() {
        capturing = -1;
        keyError = "";
        refreshKeys();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0xA5171219);
        bookPages(g);
        var state = ArcaneClient.state;
        AbstractGrimoire book = ArcaneClient.activeBook();
        if (state != null && book != null) {
            leftPage(g, book, state, partial);
            rightPage(g, book, state);
        }
        super.render(g, mouseX, mouseY, partial);
    }

    private void bookPages(GuiGraphics g) {
        int right = left + panelWidth, bottom = top + panelHeight, seam = left + half;
        g.fill(left - 4, top - 3, right + 4, bottom + 4, 0xFF33211E);
        g.renderOutline(left - 4, top - 3, panelWidth + 8, panelHeight + 7, 0xFFAE8750);
        g.blit(PARCHMENT, left, top, half, panelHeight, 0, 0, 96, 96, 96, 96);
        g.blit(PARCHMENT, seam, top, panelWidth - half, panelHeight, 0, 0, 96, 96, 96, 96);
        g.renderOutline(left + 4, top + 4, half - 8, panelHeight - 8, 0x886B492B);
        g.renderOutline(seam + 4, top + 4, panelWidth - half - 8, panelHeight - 8, 0x886B492B);
        g.fill(seam - 2, top, seam + 3, bottom, 0x515B351F);
        g.fill(seam, top - 1, seam + 1, bottom + 1, 0xB2694931);
        for (int mark = 0; mark < 3; mark++) {
            int y = top + panelHeight * (mark + 1) / 4;
            g.fill(seam - 2, y, seam + 3, y + 1, 0xFFB49366);
        }
    }

    private void leftPage(GuiGraphics g, AbstractGrimoire book, ArcaneNetwork.State state, float partial) {
        int x = left + 11;
        GrimoireHudOverlay.drawIcon(g, book, x, top + 10);
        print(g, book.name, x + 13, top + 11, half - 33, INK);
        String status = state.level() >= 100 ? "Nivel 100" : "Nivel " + state.level() + "  ·  XP " + state.xp() + "/" + Progression.nextLevelXp(state.level());
        print(g, book.rarity.label + "  ·  " + status, x, top + 25, half - 21, FADED_INK);
        int space = panelHeight - 128;
        if (space >= 21) {
            float age = minecraft.level == null ? 0 : (minecraft.level.getGameTime() % 2000L) + partial;
            ArcaneBookArt.preview(g, book, left + half / 2, top + 35 + space / 2, Math.min(48, space * .64F), age);
        }
        print(g, "Nivel / tecla", x, top + panelHeight - 94, half - 22, FADED_INK);
    }

    private void rightPage(GuiGraphics g, AbstractGrimoire book, ArcaneNetwork.State state) {
        int x = left + half + 13, span = panelWidth - half - 26;
        int slot = ArcaneClient.selected;
        int level = Spell.REQUIRED_LEVELS[slot];
        var spell = book.spells.get(slot);
        print(g, state.level() >= level ? "Técnica de nivel " + level : "Bloqueada hasta nivel " + level, x, top + 14, span, FADED_INK);
        print(g, spell.name(), x, top + 30, span, INK);
        g.fill(x, top + 44, x + span, top + 45, 0x947C5132);
        int lineY = top + 53;
        if (com.arcanegrimoires.magic.WaterShell.isSpell(book, slot)
                || ("thornwood".equals(book.id) && slot == com.arcanegrimoires.magic.ThornBeast.SLOT)) {
            var description=GrimoireHudOverlay.description(book.id,slot);
            float scale=1;
            var lines=font.split(description,span);
            int available=Math.max(20,panelHeight-114);
            while(lines.size()*11*scale>available&&scale>.56F){
                scale-=.035F;lines=font.split(description,(int)(span/scale));
            }
            g.pose().pushPose();g.pose().translate(x,lineY,0);g.pose().scale(scale,scale,1);
            int row=0;for(var line:lines){g.drawString(font,line,0,row,INK,false);row+=11;}
            g.pose().popPose();
        }else{
            for (var line : font.split(GrimoireHudOverlay.description(book.id, slot), span)) {
                if (lineY >= top + panelHeight - 61) { break; }
                g.drawString(font, line, x, lineY, INK, false);
                lineY += 11;
            }
        }
        print(g, spell.mana() + " maná  ·  " + spell.cooldownSeconds() + " s de recarga",
                x, top + panelHeight - 56, span, FADED_INK);
        if (capturing >= 0) {
            String prompt = keyError.isEmpty() ? "Pulsá una tecla · Esc cancela" : keyError;
            print(g, prompt, x, top + panelHeight - 39, span, INK);
        } else if (ElementalCombos.Element.of(book) != null) {
            var element = ElementalCombos.Element.of(book);
            print(g, "Combo con " + Grimoires.get(element.partner().book()).name + ": " + element.combo().title.toLowerCase(java.util.Locale.ROOT),
                    x, top + panelHeight - 39, span, 0xFF1F5B66);
        } else if (ArcaneClient.knowsSecret()) {
            print(g, "Técnica secreta: " + RealityRift.NAME + "  ·  "
                    + ArcaneClient.secret.getTranslatedKeyMessage().getString(), x, top + panelHeight - 39, span, 0xFF5B2C86);
        }
    }

    private void print(GuiGraphics g, String value, int x, int y, int span, int color) {
        if (span <= 0) { return; }
        float scale = Math.min(1, span / (float) Math.max(1, font.width(value)));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, 1, 1);
        g.drawString(font, value, 0, 0, color, false);
        g.pose().popPose();
    }

    private final class PaperButton extends Button {
        private final BooleanSupplier selected;

        PaperButton(int x, int y, int width, int height, Component label, Runnable press, BooleanSupplier selected) {
            super(x, y, width, height, label, button -> press.run(), DEFAULT_NARRATION);
            this.selected = selected;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
            boolean highlighted = selected.getAsBoolean() || isHoveredOrFocused();
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            g.fillGradient(x, y, x + w, y + h, highlighted ? 0xFF70503A : 0xFFDDB881, highlighted ? 0xFF52382E : 0xFFC8A06A);
            g.renderOutline(x, y, w, h, 0xFF987040);
            String label = getMessage().getString();
            int textWidth = Math.min(w - 4, font.width(label));
            print(g, label, x + (w - textWidth) / 2, y + (h - 8) / 2, textWidth, highlighted ? 0xFFF8E3BB : INK);
        }
    }
}

