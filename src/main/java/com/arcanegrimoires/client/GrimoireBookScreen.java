package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Spell;
import com.arcanegrimoires.charm.Charm;
import com.arcanegrimoires.client.vfx.ArcaneBookArt;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.magic.ElementalCombos;
import com.arcanegrimoires.mob.YetiMantle;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.page.ForbiddenPage;
import com.arcanegrimoires.page.PageLedger;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;
import com.arcanegrimoires.client.vfx.ChannelHud;

import java.util.function.BooleanSupplier;

final class GrimoireBookScreen extends Screen {
    private static final ResourceLocation PARCHMENT = ArcaneGrimoires.id("textures/gui/codex_parchment.png");
    private static final int INK = 0xFF392419;
    private static final int FADED_INK = 0xFF724F38;

    private final PaperButton[] slots = new PaperButton[8];
    private final PaperButton[] levels = new PaperButton[8];
    private static final int CRIMSON = 0xFF7A1022;
    private PaperButton form;
    private int left, top, panelWidth, panelHeight, half;
    private PaperButton channelToggle, utility;
    private ArcaneNetwork.State lastState;
    private int lastSelection = -1;

    GrimoireBookScreen() {
        super(Component.translatable("gui.arcane_grimoires.book"));
    }

    @Override
    protected void init() {
        panelWidth = Math.min(420, width - 16);
        panelHeight = Math.min(215, height - 12);
        half = panelWidth / 2;
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;

        int start = left + 9, span = half - 19, row = top + panelHeight - 87;
        for (int i = 0; i < levels.length; i++) {
            int index = i;
            levels[i] = addRenderableWidget(new PaperButton(start + i * span / 8, row, span / 8 - 1, 15,
                    Component.literal(Integer.toString(Spell.REQUIRED_LEVELS[i])),
                    () -> ArcaneClient.selected = index, () -> ArcaneClient.selected == index));
        }
        int header = Math.min(43, span / 3);
        int cell = (span - header) / 4;
        for (int set = 0; set < 2; set++) {
            int group = set, y = row + 20 + set * 21;
            var tab = addRenderableWidget(new PaperButton(start, y, header - 2, 18,
                    Component.translatable("gui.arcane_grimoires.set", set + 1),
                    () -> {
                        if (ArcaneClient.state.sets().active() != group) ArcaneClient.send(ArcaneNetwork.TOGGLE_SET, 0);
                    }, () -> ArcaneClient.state.sets().active() == group));
            tab.setTooltip(Tooltip.create(Component.translatable("key.arcane_grimoires.toggle_set")));
            for (int i = 0; i < 4; i++) {
                int index = set * 4 + i;
                slots[index] = addRenderableWidget(new PaperButton(start + header + i * cell, y, cell - 2, 18,
                        Component.empty(), () -> assign(index),
                        () -> ArcaneClient.state.sets().at(index) == ArcaneClient.selected));
            }
        }
        utility = addRenderableWidget(new PaperButton(start + span - 68, row - 29, 68, 14, Component.empty(),
                () -> ArcaneClient.send(ArcaneNetwork.UTILITY_TOGGLE, ArcaneClient.state.active()),
                () -> ArcaneClient.state != null && ArcaneClient.state.utilityEnabled() && ArcaneClient.state.affinity()>=com.arcanegrimoires.data.SpiritBond.UTILITY));
        lastState = null;
        int bottom = top + panelHeight - 21;
        var nodes = new PaperButton(left + 9, bottom, half - 20, 13, ChannelHud.label(),
                ChannelHud::toggle, ChannelHud::enabled);
        nodes.setTooltip(Tooltip.create(Component.translatable("gui.arcane_grimoires.nodes.hint")));
        addRenderableWidget(nodes);
        channelToggle = nodes;
        var controls = new PaperButton(left + panelWidth - 68, bottom, 58, 13, Component.translatable("gui.arcane_grimoires.controls"),
                () -> minecraft.setScreen(new KeyBindsScreen(this, minecraft.options)), () -> false);
        addRenderableWidget(controls);
        if (ArcaneClient.state != null && !ArcaneClient.state.second().isEmpty()) {
            var swap = new PaperButton(left + half + 11, bottom, Math.min(71, half - 82), 13, Component.translatable("gui.arcane_grimoires.switch"),
                    () -> ArcaneClient.send(ArcaneNetwork.SWAP, 0), () -> false);
            if (swap.getWidth() >= 38) { addRenderableWidget(swap); }
        }
        form = new PaperButton(left + panelWidth - 13 - 76, top + 11, 76, 13, Component.empty(),
                () -> ArcaneClient.send(ArcaneNetwork.PAGE, 0), () -> stage() == PageLedger.Stage.FORBIDDEN);
        form.setTooltip(Tooltip.create(Component.translatable("gui.arcane_grimoires.page.toggle")));
        addRenderableWidget(form);
        refreshForm();
        refreshKeys();
    }

    /** Where the bearer stands with the page of the technique on display. */
    private static PageLedger.Stage stage() {
        return page() == null ? PageLedger.Stage.NONE : ArcaneClient.state.page();
    }

    private static ForbiddenPage page() {
        return ArcaneClient.state == null ? null : ForbiddenPage.of(ArcaneClient.activeBook(), ArcaneClient.selected);
    }

    private void refreshForm() {
        form.visible = stage() == PageLedger.Stage.ORIGINAL || stage() == PageLedger.Stage.FORBIDDEN;
        form.setMessage(Component.translatable("gui.arcane_grimoires.page." + (stage() == PageLedger.Stage.FORBIDDEN ? "forbidden" : "original")));
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    @Override
    public void tick() {
        refreshKeys();
    }

    private void refreshKeys() {
        channelToggle.setMessage(ChannelHud.label());
        var state = ArcaneClient.state;
        var book = ArcaneClient.activeBook();
        int selected = ArcaneClient.selected;
        if (state == null || book == null || (state == lastState && selected == lastSelection)) return;
        lastState = state;
        utility.setMessage(Component.translatable("utility.arcane_grimoires."+(state.utilityEnabled()?"on":"off")));
        var hintText = Component.translatable("utility.arcane_grimoires."+book.id+".desc");
        utility.setTooltip(Tooltip.create(hintText.append("\n").append(Component.translatable(
                state.affinity()<com.arcanegrimoires.data.SpiritBond.UTILITY ? "utility.arcane_grimoires.paused" : "utility.arcane_grimoires.threshold"))));
        lastSelection = selected;
        for (int i = 0; i < slots.length; i++) {
            int spell = state.sets().at(i);
            var key = ArcaneClient.SPELL_KEYS[i % 4].getTranslatedKeyMessage();
            levels[i].setTooltip(Tooltip.create(book.technique(i)));
            slots[i].setMessage(Component.translatable("gui.arcane_grimoires.slot_label", key, spell < 0 ? "-" : Spell.REQUIRED_LEVELS[spell]));
            var hint = Component.translatable("gui.arcane_grimoires.slot_current", i % 4 + 1, spell < 0 ? "-" : book.technique(spell));
            hint.append("\n").append(state.level() >= Spell.REQUIRED_LEVELS[selected]
                    ? Component.translatable("gui.arcane_grimoires.slot_assign", book.technique(selected))
                    : Component.translatable("gui.arcane_grimoires.locked", Spell.REQUIRED_LEVELS[selected]));
            slots[i].setTooltip(Tooltip.create(hint));
        }
    }

    private void assign(int index) {
        var state = ArcaneClient.state;
        int selected = ArcaneClient.selected;
        if (state != null && state.level() >= Spell.REQUIRED_LEVELS[selected])
            ArcaneClient.send(ArcaneNetwork.ASSIGN_SLOT, (state.active() << 6) | (index << 3) | selected);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (ArcaneClient.toggleSet.matches(key, scan)) {
            ArcaneClient.send(ArcaneNetwork.TOGGLE_SET, 0);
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
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0xA5171219);
        bookPages(g);
        var state = ArcaneClient.state;
        AbstractGrimoire book = ArcaneClient.activeBook();
        refreshForm();
        if (state != null && book != null) {
            leftPage(g, book, state, partial);
            rightPage(g, book, state);
        }
        super.render(g, mouseX, mouseY, partial);
        if (book != null && state != null && mouseX >= left+10 && mouseX < left+half-10
                && mouseY >= top+9 && mouseY <= top+49)
            bondTooltip(g, mouseX, mouseY, java.util.List.of(ExtractorView.progress(state),
                    ExtractorView.bond(state),
                    Component.translatable("bond.arcane_grimoires.hint."+state.nature().key()),
                    Component.translatable("bond.arcane_grimoires.effect."+com.arcanegrimoires.data.SpiritBond.stage(state.affinity())),
                    Component.translatable("bond.arcane_grimoires.passive."+book.id).withColor(state.affinity()>=com.arcanegrimoires.data.SpiritBond.FULL?0x75FFBF:0xAAAAAA),
                    Component.translatable("spirit.arcane_grimoires.bond",
                            Component.translatable("spirit.arcane_grimoires." + book.id), ArcaneClient.spirit.getTranslatedKeyMessage()).withColor(book.color),
                    Component.translatable("spirit.arcane_grimoires.lore"),
                    Component.translatable("spirit.arcane_grimoires.care"),
                    Component.translatable("spirit.arcane_grimoires.pet")));
        ForbiddenPage page = ForbiddenPage.of(book);
        if (page != null && state.page() != PageLedger.Stage.NONE) {
            // A drop of blood on the tab of the technique that the page rewrites.
            int x = levels[page.slot].getX() + levels[page.slot].getWidth() / 2 - 1, y = levels[page.slot].getY() + 15;
            g.fill(x + 1, y, x + 2, y + 5, 0xFFC3122E);
            g.fill(x, y + 2, x + 3, y + 4, 0xFFC3122E);
        }
    }

    private void bondTooltip(GuiGraphics g, int x, int y, java.util.List<Component> lines) {
        var wrapped = new java.util.ArrayList<net.minecraft.util.FormattedCharSequence>();
        for (var line : lines) wrapped.addAll(font.split(line, Math.min(290, width-32)));
        g.renderTooltip(font, wrapped, x, y);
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
        print(g, book.title().getString(), x + 13, top + 11, half - 33, INK);
        String status = state.level() >= 100 ? net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.level",100) + "  ·  " + goal(book, state) : net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.level", state.level()) + "  ·  " + net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.xp",state.xp(),Progression.nextLevelXp(state.level()));
        print(g, net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.rarity." + book.rarity.name().toLowerCase(java.util.Locale.ROOT)) + "  ·  " + status, x, top + 25, half - 21, FADED_INK);
        int width = half - 22;
        g.fill(x, top+34, x+width, top+37, 0xFF493527);
        g.fill(x+1, top+35, x+1+(int)((width-2)*ExtractorView.ratio(state)), top+36, 0xFF48C9C1);
        print(g, ExtractorView.bond(state).getString(), x, top+39, width,
                state.affinity()>=com.arcanegrimoires.data.SpiritBond.FULL ? 0xFF13603F : state.affinity()<40 ? 0xFF9B2119 : INK);
        int utilityY=top+panelHeight-116;
        print(g, Component.translatable("utility.arcane_grimoires."+book.id).getString(), x, utilityY+1,
                half-94, state.affinity()<com.arcanegrimoires.data.SpiritBond.UTILITY ? FADED_INK : INK);
        if (panelHeight>=178) print(g, Component.translatable(state.affinity()<com.arcanegrimoires.data.SpiritBond.UTILITY ? "utility.arcane_grimoires.paused"
                : "utility.arcane_grimoires."+book.id+".short").getString(), x, utilityY-10, width, FADED_INK);
        int space = panelHeight - 163, used = 12;
        if (state.level() >= Progression.MAX_LEVEL && space >= 26) {
            print(g, duel(book, state), x, top + 49, half - 22, state.duelWon() ? 0xFF8A5A12 : INK);
            used += 10;
        }
        space -= used;
        if (space >= 21) {
            float age = minecraft.level == null ? 0 : (minecraft.level.getGameTime() % 2000L) + partial;
            ArcaneBookArt.preview(g, book, left + half / 2, top + 35 + used + space / 2, Math.min(64, space * .58F), age);
        }
        print(g, net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.set_help"), x, top + panelHeight - 99, half - 22, FADED_INK);
    }

    /** Once there is no more experience to earn, the page is what is left to hunt. */
    private static String goal(AbstractGrimoire book, ArcaneNetwork.State state) {
        return switch (state.page()) {
            case NONE -> net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.page.missing");
            case TRIAL -> net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.page.trial", state.feats(), ForbiddenPage.of(book).feats);
            default -> net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.page.done");
        };
    }

    /** Where its guardian waits, or that it was already defeated. Phantom Steel has Saber. */
    private static String duel(AbstractGrimoire book, ArcaneNetwork.State state) {
        var guardian = com.arcanegrimoires.duel.Guardian.of(book);
        if (guardian == null && !state.duelWon()) return net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.duel.grail");
        return state.duelWon() ? net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.duel.won",
                (guardian == null ? com.arcanegrimoires.ArcaneEntities.SABER.getDescription() : guardian.shortName()).getString())
                : net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.duel.call", guardian.altar.getName().getString());
    }

    private void rightPage(GuiGraphics g, AbstractGrimoire book, ArcaneNetwork.State state) {
        int x = left + half + 13, span = panelWidth - half - 26;
        int slot = ArcaneClient.selected;
        int level = Spell.REQUIRED_LEVELS[slot];
        var spell = book.spells.get(slot);
        print(g, net.minecraft.client.resources.language.I18n.get(state.level() >= level ? "gui.arcane_grimoires.technique" : "gui.arcane_grimoires.locked",level), x, top + 14, form.visible ? span - 80 : span, FADED_INK);
        ForbiddenPage page = page();
        boolean forbidden = stage() == PageLedger.Stage.FORBIDDEN;
        print(g, (forbidden ? page.title() : book.technique(slot)).getString(), x, top + 30, span, forbidden ? CRIMSON : INK);
        g.fill(x, top + 44, x + span, top + 45, 0x947C5132);
        int lineY = top + 53;
        // One line more at the foot of the page, clear of the controls button.
        boolean hidden = ArcaneClient.knowsSecret() || state.secretPage();
        int costY = top + panelHeight - (hidden ? 52 : 42);
        int available = costY - lineY - 4;
        if (available > 0 && span > 0) {
            var description = forbidden ? page.description() : GrimoireHudOverlay.description(book.id, slot);
            var lines = font.split(description, span);
            float scale = 1F;
            if (lines.size() > 9 || lines.size() * 11 > available) {
                scale = .85F;
                lines = font.split(description, (int) (span / scale));
                while (lines.size() * 11 * scale > available && scale > .55F) {
                    scale -= .025F;
                    lines = font.split(description, (int) (span / scale));
                }
                scale = Math.min(scale, available / (11F * Math.max(1, lines.size())));
            }
            g.pose().pushPose();
            g.pose().translate(x, lineY, 0);
            g.pose().scale(scale, scale, 1);
            int row = 0;
            for (var line : lines) {
                g.drawString(font, line, 0, row, INK, false);
                row += 11;
            }
            g.pose().popPose();
        }
        print(g, net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.cost",cost(book, spell),recharge(spell))
                        + (forbidden ? net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.page.price", page.life / 2) : ""),
                x, costY, span, FADED_INK);
        if (stage() == PageLedger.Stage.TRIAL) {
            print(g, net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.page.feats", state.feats(), page.feats),
                    x, costY + 10, span, CRIMSON);
        } else if (ElementalCombos.Element.of(book) != null) {
            var element = ElementalCombos.Element.of(book);
            print(g, net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.combo", Grimoires.get(element.partner().book()).title().getString(),
                    element.combo().title().getString()),
                    x, costY + 10, span, 0xFF1F5B66);
        }
        // The ninth technique stays unmentioned until its page has been read.
        var secret = com.arcanegrimoires.secret.Secret.of(book);
        if (ArcaneClient.knowsSecret()) {
            print(g, net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.secret", secret.title().getString(),
                    ArcaneClient.secret.getTranslatedKeyMessage().getString()), x, costY + 20, span, 0xFF5B2C86);
        } else if (state.secretPage()) {
            print(g, net.minecraft.client.resources.language.I18n.get("gui.arcane_grimoires.secret.craft",
                    com.arcanegrimoires.secret.Secrets.relic(secret).getDescription().getString()), x, costY + 20, span, 0xFF5B2C86);
        }
    }

    /** What the bearer really pays and waits, with the rings and amulet worn. */
    private int cost(AbstractGrimoire book, Spell spell) {
        return com.arcanegrimoires.data.SpiritBond.discount(ArcaneClient.state.affinity(),
                Charm.cost(ArcaneClient.state.charms(), YetiMantle.baseCost(minecraft.player, book, spell)));
    }

    private static String recharge(Spell spell) {
        int ticks = Charm.cooldown(ArcaneClient.state.charms(), spell.cooldownSeconds() * 20);
        if ("eternal_clock".equals(ArcaneClient.activeBook().id))
            ticks = com.arcanegrimoires.data.SpiritBond.discount(ArcaneClient.state.affinity(),ticks);
        return ticks % 20 == 0 ? String.valueOf(ticks / 20) : String.format(java.util.Locale.ROOT, "%.1f", ticks / 20F);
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

