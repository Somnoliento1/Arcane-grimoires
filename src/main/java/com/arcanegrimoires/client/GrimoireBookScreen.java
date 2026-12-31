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
    private PaperButton channelToggle, utility, ninth;
    private boolean spiritPage, showSecret, optionsOpen;
    private PaperButton menu, controls, swap;
    private com.arcanegrimoires.magic.BoundSpirit portrait;

    private void tab(boolean spirit) {
        if (spiritPage == spirit) return;
        spiritPage = spirit;
        rebuildWidgets();
    }

    private static Component label(String name, Object... args) {
        return Component.translatable("care.arcane_grimoires." + name, args);
    }
    private ArcaneNetwork.State lastState;
    private int lastSelection = -1;

    GrimoireBookScreen() {
        super(Component.translatable("gui.arcane_grimoires.book"));
    }

    @Override
    protected void init() {
        panelWidth = Math.min(420, width - 16);
        panelHeight = Math.min(215, height - 38);
        half = panelWidth / 2;
        left = (width - panelWidth) / 2;
        top = (height - panelHeight + 18) / 2;
        addRenderableWidget(new PaperButton(left + 4, top - 18, half - 6, 16, label("book"),
                () -> tab(false), () -> !spiritPage));
        addRenderableWidget(new PaperButton(left + half + 2, top - 18, half - 6, 16, label("spirit"),
                () -> tab(true), () -> spiritPage));
        lastState = null;
        if (spiritPage) {
            utility = addRenderableWidget(new PaperButton(left + half + 12, top + panelHeight - 27, panelWidth - half - 24, 16, Component.empty(),
                    () -> ArcaneClient.send(ArcaneNetwork.UTILITY_TOGGLE, ArcaneClient.state.active()),
                    () -> ArcaneClient.state != null && ArcaneClient.state.utilityEnabled() && ArcaneClient.state.affinity()>=com.arcanegrimoires.data.SpiritBond.UTILITY));
            refreshKeys();
            return;
        }

        int start = left + 9, span = half - 19, row = top + panelHeight - 87;
        for (int i = 0; i < levels.length; i++) {
            int index = i;
            levels[i] = addRenderableWidget(new PaperButton(start + i * span / 8, row, span / 8 - 1, 15,
                    Component.literal(Integer.toString(Spell.REQUIRED_LEVELS[i])),
                    () -> { showSecret = false; ArcaneClient.selected = index; }, () -> !showSecret && ArcaneClient.selected == index));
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
        ninth = addRenderableWidget(new PaperButton(start, row - 30, span, 14, Component.empty(),
                () -> showSecret = !showSecret, () -> showSecret));
        lastState = null;
        int bottom = top + panelHeight - 21;
        var nodes = new PaperButton(left + 9, bottom, half - 20, 13, ChannelHud.label(),
                ChannelHud::toggle, ChannelHud::enabled);
        nodes.setTooltip(Tooltip.create(Component.translatable("gui.arcane_grimoires.nodes.hint")));
        addRenderableWidget(nodes);
        channelToggle = nodes;
        // Keep secondary controls behind the book title, leaving the technique page clear.
        menu = addRenderableWidget(new PaperButton(left+10,top+9,half-21,13,Component.empty(),
                () -> optionsOpen = !optionsOpen, () -> optionsOpen));
        int optionsWidth = half-21;
        boolean dual = ArcaneClient.state != null && !ArcaneClient.state.second().isEmpty();
        int controlsWidth = dual ? optionsWidth/2-1 : optionsWidth;
        controls = addRenderableWidget(new PaperButton(left+10,top+41,controlsWidth,15,
                Component.translatable("gui.arcane_grimoires.controls"),
                () -> minecraft.setScreen(new KeyBindsScreen(this,minecraft.options)), () -> false));
        controls.visible = optionsOpen;
        swap = dual ? addRenderableWidget(new PaperButton(left+11+optionsWidth/2,top+41,controlsWidth,15,
                Component.translatable("gui.arcane_grimoires.switch"),
                () -> ArcaneClient.send(ArcaneNetwork.SWAP,0), () -> false)) : null;
        if (swap!=null) swap.visible=optionsOpen;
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
        form.visible = !showSecret && (stage() == PageLedger.Stage.ORIGINAL || stage() == PageLedger.Stage.FORBIDDEN);
        form.setMessage(Component.translatable("gui.arcane_grimoires.page." + (stage() == PageLedger.Stage.FORBIDDEN ? "forbidden" : "original")));
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    @Override
    public void tick() {
        refreshKeys();
    }

    private void refreshKeys() {
        if (!spiritPage) channelToggle.setMessage(ChannelHud.label());
        var state = ArcaneClient.state;
        var book = ArcaneClient.activeBook();
        int selected = ArcaneClient.selected;
        if (state == null || book == null || (state == lastState && selected == lastSelection)) return;
        lastState = state;
        if (spiritPage) {
            utility.setMessage(Component.translatable("utility.arcane_grimoires."+(state.utilityEnabled()?"on":"off")));
            var hintText = Component.translatable("utility.arcane_grimoires."+book.id+".desc");
            utility.setTooltip(Tooltip.create(hintText.append("\n").append(Component.translatable(
                    state.affinity()<com.arcanegrimoires.data.SpiritBond.UTILITY ? "utility.arcane_grimoires.paused" : "utility.arcane_grimoires.threshold"))));
            lastSelection = selected;
            return;
        }
        var secret = com.arcanegrimoires.secret.Secret.of(book);
        menu.setMessage(label("title", book.title()));
        var options = label("options").copy();
        if (state.level() == Progression.MAX_LEVEL)
            options.append("\n").append(goal(book,state)).append("\n").append(duel(book,state));
        menu.setTooltip(Tooltip.create(options));
        ninth.setMessage(label("ninth", ArcaneClient.knowsSecret() ? secret.title() : "???"));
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
        if (!spiritPage && key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_8) {
            showSecret = false;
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
        refreshKeys();
        var state = ArcaneClient.state;
        AbstractGrimoire book = ArcaneClient.activeBook();
        if (spiritPage) {
            if (state != null && book != null) spirit(g, book, state, partial);
        } else if (state != null && book != null) {
            refreshForm();
            for (var slot : slots) slot.active = !showSecret;
            leftPage(g, book, state, partial);
            rightPage(g, book, state);
        }
        super.render(g, mouseX, mouseY, partial);
        if (state == null || book == null) return;
        if (spiritPage && mouseX >= left+10 && mouseX < left+half-10
                && mouseY >= top+9 && mouseY <= top+26)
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
        if (spiritPage) {
            int careTop = top + (half-24<180 ? 54 : 47);
            if (mouseX >= left+half+8 && mouseX < left+panelWidth-8 && mouseY >= careTop && mouseY < careTop+51)
                bondTooltip(g,mouseX,mouseY,java.util.List.of(label(mouseY < careTop+25 ? "food_help" : "fun_help")));
            return;
        }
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
        controls.visible = optionsOpen;
        if (swap != null) swap.visible = optionsOpen;
        var status = Component.translatable("gui.arcane_grimoires.level",state.level());
        if (state.level() < Progression.MAX_LEVEL)
            status.append("  ·  ").append(Component.translatable("gui.arcane_grimoires.xp",
                    state.xp(),Progression.nextLevelXp(state.level())));
        print(g,status.getString(),x,top+25,half-21,FADED_INK);
        int width = half - 22;
        g.fill(x, top+34, x+width, top+37, 0xFF493527);
        g.fill(x+1, top+35, x+1+(int)((width-2)*ExtractorView.ratio(state)), top+36, 0xFF48C9C1);
        int start = top + (optionsOpen ? 59 : 39);
        int space = top + panelHeight - 119 - start;
        if (space > 16) {
            float age = minecraft.level == null ? 0 : (minecraft.level.getGameTime() % 2000L) + partial;
            ArcaneBookArt.preview(g, book, left + half / 2, start + space / 2, space * .55F, age);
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
        if (showSecret) {
            var secret = com.arcanegrimoires.secret.Secret.of(book);
            print(g, label("ninth", ArcaneClient.knowsSecret() ? secret.title() : "???").getString(), x, top+16, span, 0xFF5B2C86);
            g.fill(x, top+30, x+span, top+31, 0x947C5132);
            Component info = ArcaneClient.knowsSecret() ? Component.translatable("gui.arcane_grimoires.secret",
                    secret.title(), ArcaneClient.secret.getTranslatedKeyMessage())
                    : state.secretPage() ? Component.translatable("gui.arcane_grimoires.secret.craft",
                    com.arcanegrimoires.secret.Secrets.relic(secret).getDescription()) : label("hidden", secret.boss());
            paragraph(g, info, x, top+42, span, panelHeight-98);
            if (ArcaneClient.knowsSecret()) {
                int mana = secret == com.arcanegrimoires.secret.Secret.STELLAR_VOID
                        ? com.arcanegrimoires.magic.RealityRift.MANA : com.arcanegrimoires.secret.Secret.MANA;
                int ticks = Charm.cooldown(state.charms(), secret.cooldown());
                if (book.id.equals("eternal_clock")) ticks = com.arcanegrimoires.data.SpiritBond.discount(state.affinity(),ticks);
                print(g, Component.translatable("gui.arcane_grimoires.cost",
                        com.arcanegrimoires.data.SpiritBond.discount(state.affinity(), Charm.cost(state.charms(),mana)),
                        ticks/20F).getString(), x, top+panelHeight-32, span, FADED_INK);
            }
            return;
        }
        int slot = ArcaneClient.selected;
        int level = Spell.REQUIRED_LEVELS[slot];
        var spell = book.spells.get(slot);
        print(g, net.minecraft.client.resources.language.I18n.get(state.level() >= level ? "gui.arcane_grimoires.technique" : "gui.arcane_grimoires.locked",level), x, top + 14, form.visible ? span - 80 : span, FADED_INK);
        ForbiddenPage page = page();
        boolean forbidden = stage() == PageLedger.Stage.FORBIDDEN;
        print(g, (forbidden ? page.title() : book.technique(slot)).getString(), x, top + 30, span, forbidden ? CRIMSON : INK);
        g.fill(x, top + 44, x + span, top + 45, 0x947C5132);
        int lineY = top + 53;
        // Reserve a second line for the technique’s trial or elemental combo.
        int costY = top + panelHeight - 32;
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

    private void paragraph(GuiGraphics g, Component text, int x, int y, int width, int height) {
        if (height < 1) return;
        float scale = 1;
        var lines = font.split(text, width);
        while (lines.size()*11*scale > height && scale > .5F) {
            scale -= .05F;
            lines = font.split(text, (int)(width/scale));
        }
        scale = Math.min(scale, height / (11F*Math.max(1,lines.size())));
        g.pose().pushPose();
        g.pose().translate(x,y,0);
        g.pose().scale(scale,scale,1);
        int row = 0;
        for (var line : lines) {
            g.drawString(font,line,0,row,INK,false);
            row += 11;
        }
        g.pose().popPose();
    }

    private void spirit(GuiGraphics g, AbstractGrimoire book, ArcaneNetwork.State state, float partial) {
        int x = left + 12, w = half - 24;
        var name = Component.translatable("spirit.arcane_grimoires."+book.id);
        print(g, name.getString(), x, top+12, w, INK);
        g.fill(x, top+23, x+w, top+24, 0x947C5132);
        int frame = panelHeight - 84;
        if (minecraft.level != null && frame > 0) {
            if (portrait == null || portrait.level()!=minecraft.level || !portrait.bookId().equals(book.id)
                    || portrait.nature()!=state.nature())
                portrait = com.arcanegrimoires.magic.BoundSpirit.portrait(minecraft.level, book.id, state.nature());
            portrait.tickCount = minecraft.player.tickCount;
            float t = portrait.tickCount + partial;
            float scale = Math.min(w*.79F, frame*.88F);
            float y = top+26+frame*.5F;
            g.enableScissor(x,top+25,x+w,top+26+frame);
            g.flush();
            var pose = g.pose();
            pose.pushPose();
            try {
                pose.translate(x+w*.5F,y+scale*.34F+2*Math.sin(t*.09),150);
                pose.scale(scale,scale,scale);
                pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(180));
                pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(22*(float)Math.sin(t*.043)));
                minecraft.getEntityRenderDispatcher().getRenderer(portrait).render(portrait,0,partial,pose,
                        g.bufferSource(),net.minecraft.client.renderer.LightTexture.FULL_BRIGHT);
                g.flush();
            } finally {
                pose.popPose();
                g.disableScissor();
            }
        }
        int foot = top + panelHeight;
        paragraph(g, Component.translatable("spirit.arcane_grimoires.lore"),x,foot-54,w,30);
        print(g,Component.translatable("spirit.arcane_grimoires.bond", name,
                ArcaneClient.spirit.getTranslatedKeyMessage()).getString(),x,foot-19,w,FADED_INK);

        x += half;
        print(g,ExtractorView.bond(state).getString(),x,top+11,w,INK);
        g.fill(x,top+24,x+w,top+31,0xFF493527);
        g.fill(x+1,top+25,x+1+(w-2)*state.affinityHundredths()/10000,top+30,
                state.affinity()>=90 ? 0xFFFFCE46 : state.affinity()>=40 ? 0xFF39C294 : 0xFFF18042);
        for (int mark : new int[]{15,30,40,90}) {
            int px = x+1+(w-2)*mark/100;
            g.fill(px,top+22,px+1,top+32,0xFFFFEBC1);
            String text = mark+"%";
            boolean lower = w<180 && mark==30;
            print(g,text,px-8,top+(lower?42:33),17,FADED_INK);
        }
        int careY = top + (w<180 ? 54 : 47);
        meter(g,x,careY,w,state.fullness(),true);
        meter(g,x,careY+26,w,state.mood(),false);
        int card = careY+53;
        g.fill(x-3,card,x+w+3,foot-31,0x21503017);
        g.renderOutline(x-3,card,w+6,foot-31-card,0x887C5132);
        String key = "utility.arcane_grimoires."+book.id;
        print(g,Component.translatable(key).getString(),x+2,card+4,w-4,INK);
        boolean paused = state.affinity()<com.arcanegrimoires.data.SpiritBond.UTILITY;
        int available = foot-48-card-(paused ? 11 : 0);
        paragraph(g,Component.translatable(key+(available<27 ? ".short" : ".desc")),x+2,card+16,w-4,available);
        if (paused) print(g,Component.translatable("utility.arcane_grimoires.paused").getString(),x+2,foot-43,w-4,CRIMSON);
    }

    private void meter(GuiGraphics g, int x, int y, int w, int value, boolean food) {
        int count = food ? 10 : 5;
        int stage = value<=15 ? 0 : value<=35 ? 1 : value<=55 ? 2 : value<=80 ? 3 : 4;
        String key = food ? "food" : "fun";
        print(g,label(key, value, label(key+"."+stage)).getString(),x,y,w,stage==0 ? CRIMSON : INK);
        for (int i=0;i<count;i++) {
            int px=x+(w-10)*i/(count-1), py=y+11;
            int ink=0xFF523424;
            if (food) {
                int fill=value>10*i ? 0xFFC35B2D : 0xFFB59972;
                g.fill(px,py+6,px+4,py+10,ink);
                g.fill(px+1,py+7,px+3,py+9,0xFFFFEACA);
                g.fill(px+2,py+2,px+10,py+7,ink);
                g.fill(px+4,py,px+9,py+8,ink);
                g.fill(px+3,py+3,px+9,py+6,fill);
                g.fill(px+5,py+1,px+8,py+7,fill);
                if (value>10*i) g.fill(px+5,py+2,px+8,py+3,0xFFFFBD68);
            } else {
                int fill = i==stage ? (i<2 ? 0xFFFF9662 : 0xFF85DB93) : 0xFFCDB38D;
                g.fill(px,py+1,px+10,py+9,ink);
                g.fill(px+1,py,px+9,py+10,ink);
                g.fill(px+1,py+1,px+9,py+9,fill);
                for (int dx : new int[]{2,7}) g.fill(px+dx,py+3,px+dx+1,py+5,ink);
                int mouth = i<2 ? 5 : i==2 ? 6 : 7;
                g.fill(px+3,py+mouth,px+7,py+mouth+1,ink);
                for (int dx : new int[]{2,7}) g.fill(px+dx,py+6,px+dx+1,py+7,ink);
                if (i==0 || i==4) g.fill(px+4,py+6,px+6,py+7,ink);
                if (stage==i) g.renderOutline(px-2,py-2,14,14,0xFF845219);
            }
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

