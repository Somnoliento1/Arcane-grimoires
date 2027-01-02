package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.book.Spell;
import com.arcanegrimoires.client.vfx.SpellVisual;
import com.arcanegrimoires.net.ArcaneNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import java.util.LinkedHashMap;

final class GrimoireHudOverlay {
    private static final ResourceLocation MARKS = ArcaneGrimoires.id("textures/gui/elemental_marks.png");
    private static final int WIDTH = 81;
    private static final int HEIGHT = 11;
    private static final int ROW_SPACING = 10;
    private static final int RIGHT_OF_CENTER = 91;
    private static final int FOOD_ROW_FROM_BOTTOM = 39;
    private static final int LABEL_COLOR = 0xFFF2E4CC;
    private static final int COOLDOWN_MARGIN = 7;
    private static final int COOLDOWN_SPACING = 11;
    private static final int SLOTS = Spell.REQUIRED_LEVELS.length;
    /** After the slots of the techniques and the two bubbles of Abyssal Tides. */
    private static final int SECRET_SLOT = SLOTS + 2;
    private static final LinkedHashMap<CooldownKey, CooldownLine> COOLDOWNS = new LinkedHashMap<>();

    private record CooldownKey(AbstractGrimoire book, int slot) {}
    private record CooldownLine(String text, int color) {}

    private GrimoireHudOverlay() {}

    static void render(GuiGraphics g, Minecraft client) {
        if (com.arcanegrimoires.client.vfx.ScribeClashView.filming()) { return; }
        var book = ArcaneClient.activeBook();
        var state = ArcaneClient.state;
        var player = client.player;
        if (book == null || state == null || state.binding() || player == null || player.isSpectator()) { return; }

        int right = Math.min(g.guiWidth() - 2, g.guiWidth() / 2 + RIGHT_OF_CENTER);
        int x = right - WIDTH;
        int y = g.guiHeight() - FOOD_ROW_FROM_BOTTOM - ROW_SPACING * rowsAboveFood(client) - HEIGHT - 3;
        int mana = Mth.clamp(state.mana(), 0, state.manaMax());
        drawBar(g, book, x, y, mana / (float) Math.max(1, state.manaMax()));

        var font = client.font;
        int titleWidth = 12 + font.width(book.title().getString());
        float titleScale = Math.min(.8F, (WIDTH - 2F) / titleWidth);
        g.pose().pushPose();
        g.pose().translate(x + (WIDTH - titleWidth * titleScale) / 2, y - 10, 0);
        g.pose().scale(titleScale, titleScale, 1);
        drawIcon(g, book, 0, 0);
        g.drawString(font, book.title().getString(), 12, 1, LABEL_COLOR, true);
        g.pose().popPose();

        String value = mana + " / " + state.manaMax() + " MP";
        g.drawString(font, value, x + (WIDTH - font.width(value)) / 2, y + 2, 0xFFF9F1DF, true);
        drawSet(g, client, state, x + WIDTH / 2, y - 23, book.color);
        drawCooldowns(g, client, right, y - 23);
    }

    private static void drawSet(GuiGraphics g, Minecraft client, ArcaneNetwork.State state, int center, int y, int color) {
        var layout = state.sets();
        var font = client.font;
        int left = Math.min(center - 68, g.guiWidth() - 139);
        for (int i = -1; i < 4; i++) {
            int x = left + (i + 1) * 28;
            int spell = i < 0 ? 0 : layout.technique(i);
            int level = spell < 0 ? -1 : Spell.REQUIRED_LEVELS[spell];
            var text = i < 0 ? Component.translatable("gui.arcane_grimoires.set", layout.active() + 1)
                    : Component.translatable("gui.arcane_grimoires.slot_label", ArcaneClient.SPELL_KEYS[i].getTranslatedKeyMessage(), spell < 0 ? "-" : level);
            int ink = i < 0 ? LABEL_COLOR : spell < 0 || state.level() < level ? 0xFF98949B
                    : COOLDOWNS.containsKey(new CooldownKey(ArcaneClient.activeBook(), spell)) ? 0xFFFFAD83 : 0xFFFFFFFF;
            g.fill(x, y, x + 27, y + 11, 0xB014101B);
            g.fill(x, y + 10, x + 27, y + 11, i < 0 ? 0xFFFFD37A : 0xFF000000 | color);
            float scale = Math.min(.8F, 25F / Math.max(1, font.width(text)));
            g.pose().pushPose();
            g.pose().translate(x + 13.5F, y + 5 - 4 * scale, 0);
            g.pose().scale(scale, scale, 1);
            g.drawCenteredString(font, text, 0, 0, ink);
            g.pose().popPose();
        }
    }

    static void clearCooldowns() {
        COOLDOWNS.clear();
    }

    static void updateCooldowns(ArcaneNetwork.State state, int[] ticks,int oxygenPersonal,int oxygenAlly,int secretFirst,int secretSecond) {
        if (state == null || state.binding()) {
            clearCooldowns();
            return;
        }
        var first = Grimoires.get(state.first());
        var second = Grimoires.get(state.second());
        COOLDOWNS.keySet().removeIf(key -> key.book != first && key.book != second);
        updateBook(first, ticks, 0);
        updateBook(second, ticks, SLOTS);
        var water=Grimoires.get("abyssal_tides");
        if(first==water||second==water){
            updateExtra(water,SLOTS,net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.self"),oxygenPersonal);
            updateExtra(water,SLOTS+1,net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.ally"),oxygenAlly);
        }
        updateSecret(first, secretFirst);
        updateSecret(second, secretSecond);
    }

    private static void updateSecret(AbstractGrimoire book, int remaining) {
        if (book != null) { updateExtra(book, SECRET_SLOT, com.arcanegrimoires.secret.Secret.of(book).title().getString(), remaining); }
    }

    private static void updateExtra(AbstractGrimoire book,int slot,String name,int remaining){
        var key=new CooldownKey(book,slot);
        if(remaining<=0){COOLDOWNS.remove(key);return;}
        int tenths=(remaining+1)/2;
        int color=FastColor.ARGB32.lerp(.66F,0xFF000000|book.color,0xFFFFEBCB);
        COOLDOWNS.put(key,new CooldownLine(name+" — "+(tenths/10)+"."+(tenths%10)+"s",color));
    }

    private static void updateBook(AbstractGrimoire book, int[] ticks, int start) {
        if (book == null) { return; }
        int color = FastColor.ARGB32.lerp(.66F, 0xFF000000 | book.color, 0xFFFFEBCB);
        for (int slot = 0; slot < SLOTS; slot++) {
            int remaining = ticks[start + slot];
            var key = new CooldownKey(book, slot);
            if (remaining <= 0) {
                COOLDOWNS.remove(key);
                continue;
            }
            int tenths = (remaining + 1) / 2;
            String time = (tenths / 10) + "." + (tenths % 10) + "s";
            COOLDOWNS.put(key, new CooldownLine(book.technique(slot).getString() + " — " + time, color));
        }
    }

    private static void drawCooldowns(GuiGraphics g, Minecraft client, int hotbarRight, int manaTop) {
        if (COOLDOWNS.isEmpty()) { return; }
        var font = client.font;
        int widest = 1;
        for (var line : COOLDOWNS.values()) { widest = Math.max(widest, font.width(line.text)); }

        int right = g.guiWidth() - COOLDOWN_MARGIN;
        int bottom = g.guiHeight() - COOLDOWN_MARGIN;
        float scale = Math.min(.85F, (right - COOLDOWN_MARGIN) / (float) widest);
        float besideHotbar = (right - hotbarRight - 4) / (float) widest;
        if (besideHotbar >= .72F) {
            scale = Math.min(scale, besideHotbar);
        } else {
            // At narrow GUI sizes keep complete names above the hotbar and mana display.
            bottom = manaTop - 4;
        }
        int height = font.lineHeight + (COOLDOWNS.size() - 1) * COOLDOWN_SPACING;
        scale = Math.min(scale, (bottom - COOLDOWN_MARGIN) / (float) height);
        if (scale <= 0) { return; }

        g.pose().pushPose();
        g.pose().translate(right, bottom, 0);
        g.pose().scale(scale, scale, 1);
        int row = -font.lineHeight;
        for (var line : COOLDOWNS.sequencedValues().reversed()) {
            g.drawString(font, line.text, -font.width(line.text), row, line.color, true);
            row -= COOLDOWN_SPACING;
        }
        g.pose().popPose();
    }

    private static int rowsAboveFood(Minecraft client) {
        var player = client.player;
        int mountRows = 0;
        if (player.getVehicle() instanceof LivingEntity mount && mount.showVehicleHealth()) {
            int hearts = Math.min(30, (int) (mount.getMaxHealth() + .5F) / 2);
            mountRows = (hearts + 9) / 10;
        }
        boolean bubbles = client.gameMode != null && client.gameMode.canHurtPlayer()
                && (player.isEyeInFluid(FluidTags.WATER) || player.getAirSupply() < player.getMaxAirSupply());
        return Math.max(0, mountRows - 1) + (bubbles ? 1 : 0);
    }

    private static void drawBar(GuiGraphics g, AbstractGrimoire book, int x, int y, float share) {
        g.fill(x, y + 1, x + WIDTH + 1, y + HEIGHT + 1, 0xA21A1314);
        g.fillGradient(x, y, x + WIDTH, y + HEIGHT, 0xFF221C21, 0xFF141014);
        int filled = Math.round((WIDTH - 2) * share);
        if (filled > 0) {
            int color = 0xFF000000 | book.color;
            int shade = 0xFF000000 | ((book.color & 0xFEFEFE) >>> 1);
            g.fillGradient(x + 1, y + 1, x + 1 + filled, y + HEIGHT - 1, color, shade);
            g.fill(x + 1, y + 1, x + 1 + filled, y + 2, 0x49FFE5AA);
        }
        g.renderOutline(x, y, WIDTH, HEIGHT, 0xFF9D7C49);
        g.fill(x + 2, y, x + WIDTH - 2, y + 1, 0xFFBE9C68);
    }

    static void drawIcon(GuiGraphics g, AbstractGrimoire book, int x, int y) {
        int element = SpellVisual.get(book, 0).element();
        g.blit(MARKS, x, y, element * 9F, 0F, 9, 9, 108, 9);
    }

    static Component description(String book, int slot) {
        return Component.translatable("spell.arcane_grimoires." + book + "." + slot);
    }
}
