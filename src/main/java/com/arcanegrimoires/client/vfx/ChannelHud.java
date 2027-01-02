package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.ChannelTrial;
import com.arcanegrimoires.net.ChannelPacket;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.loader.api.FabricLoader;
import com.arcanegrimoires.duel.ScribeEchoEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** An input overlay only. Mouse capture, movement bindings and the current screen remain vanilla. */
public final class ChannelHud {
    private static final Path OPTION = FabricLoader.getInstance().getConfigDir().resolve("arcane-grimoires-nodes.txt");
    private static final Vec3 X = new Vec3(1,0,0), Y = new Vec3(0,1,0), Z = new Vec3(0,0,1);
    private static final int GOLD = 0xFFE397, MINT = 0x69FFBE, ICE = 0x94DAFF, MISS = 0xFF7476;
    private static boolean enabled = true;
    private static ChannelHud current;
    private static int held;

    private final LocalPlayer owner;
    private final int session, start, count, duration;
    private final boolean dodge, laser, strikeOut, clash;
    /** Which clash with the corrupted scribe it belongs to. */
    private final int kind;
    public static boolean dodging() {
        return current != null && current.dodge && current.done < 0;
    }
    public static boolean laserWindow(){
        return current!=null && current.laser && current.owner==Minecraft.getInstance().player;
    }
    private final ChannelTrial trial;
    private static int lastShape = -1;
    private final ChannelLayout layout;
    private final boolean[] hits = new boolean[4];
    private int done = -1;

    public static void register() {
        try {
            enabled = !Files.exists(OPTION) || !Files.readString(OPTION).trim().equals("off");
        } catch (IOException e) { log(e); }
        ClientPlayNetworking.registerGlobalReceiver(ChannelPacket.ID, (packet, context) -> {
            if (packet.index() == ChannelPacket.OPEN || packet.index() == ChannelPacket.DODGE || packet.index() == ChannelPacket.LASER || packet.index() == ChannelPacket.STRIKE_OUT || packet.index() == ChannelPacket.CLASH) current = new ChannelHud(context.player(), packet);
            else if (current != null && current.session == packet.session()) current.finish();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> { current = null; held = 0; });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!client.isWindowActive() || client.screen != null) held = 0;
            if (current == null) return;
            if (client.player != current.owner || !current.owner.isAlive()) { current = null; return; }
            int now = current.owner.tickCount;
            if (now - current.start >= current.duration) current.finish();
            if (current.done >= 0 && now - current.done >= 5) current = null;
        });
        HudRenderCallback.EVENT.register((graphics, timer) -> {
            Minecraft mc = Minecraft.getInstance();
            if (current != null && mc.player == current.owner && mc.screen == null)
                current.render(graphics, timer.getGameTimeDeltaPartialTick(true));
        });
    }

    private static void log(IOException e) {
        System.getLogger("arcane_grimoires").log(System.Logger.Level.WARNING, OPTION.toString(), e);
    }

    public static boolean enabled() { return enabled; }

    public static Component label() {
        return Component.translatable("gui.arcane_grimoires.nodes." + (enabled ? "on" : "off"));
    }

    public static void toggle() {
        enabled = !enabled;
        try { Files.writeString(OPTION, enabled ? "on" : "off"); }
        catch (IOException e) { log(e); }
    }

    private ChannelHud(LocalPlayer player, ChannelPacket packet) {
        owner = player;
        session = packet.session();
        laser = packet.index() == ChannelPacket.LASER;
        dodge = laser || packet.index() == ChannelPacket.DODGE;
        strikeOut = packet.index() == ChannelPacket.STRIKE_OUT;
        clash = packet.index() == ChannelPacket.CLASH;
        kind = clash ? ScribeClashView.kind() : -1;
        count = dodge ? 2 : strikeOut ? ChannelPacket.STROKES : ChannelTrial.COUNT;
        duration = dodge ? com.arcanegrimoires.magic.Malakor.DODGE_TICKS : strikeOut ? ChannelPacket.STROKE_TICKS : clash ? session & ChannelPacket.CLASH_TIME : ChannelTrial.TICKS;
        start = player.tickCount;
        trial = new ChannelTrial(packet.value());
        layout = new ChannelLayout(session, lastShape);
        lastShape = layout.shape();
    }

    private void finish() {
        if (done < 0) done = owner.tickCount;
    }

    public static boolean intercept(Minecraft client, int key, int action) {
        if (key < GLFW.GLFW_KEY_1 || key > GLFW.GLFW_KEY_4) return false;
        int digit = key - GLFW.GLFW_KEY_1 + 1, bit = 1 << digit;
        if (action == GLFW.GLFW_RELEASE) {
            boolean consumed = (held & bit) != 0;
            held &= ~bit;
            return consumed;
        }
        if (client.screen != null || client.getOverlay() != null) return false;
        if ((held & bit) != 0) return true;
        var hud = current;
        // Between one round and the next they do not change what they have in the hand.
        if (hud == null && ScribeClashView.held(client.player)) return true;
        if (hud == null || hud.done >= 0 || hud.owner != client.player || !hud.owner.isAlive()
                || hud.owner.tickCount - hud.start >= hud.duration) return ScribeClashView.held(client.player);
        if (action != GLFW.GLFW_PRESS) return true;
        held |= bit;
        int index = hud.trial.cursor();
        if (index >= hud.count) return true;
        hud.hits[index] = hud.trial.press(index, digit);
        ClientPlayNetworking.send(new ChannelPacket(hud.session, index, digit));
        hud.owner.playSound(hud.hits[index] ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.NOTE_BLOCK_BASS.value(),
                .85F, hud.hits[index] ? 1 + index * .22F : .75F);
        if (!hud.dodge && hud.trial.cursor() == hud.count) hud.finish();
        return true;
    }

    /** In her clashes the keys leave the middle of the picture free, and each one has them in its own way. */
    private Vec3 place(int i, double w, double h, double span, double age) {
        double x = w * .5 + span * layout.x(i), y = layout.y(i);
        return switch (kind) {
            case ScribeEchoEntity.BEAMS -> new Vec3(w * .5 + span * .15 * (i - 1.5), h * (.69 + (i % 2 == 0 ? -.022 : .022)) + Math.sin(age * 1.7 + i * 2) * h * .004, 170);
            case ScribeEchoEntity.BUBBLE -> new Vec3(x + Math.sin(age * .09 + i * 1.9) * span * .022, h * (.55 + (y - .2) * .42 + .018 * Math.sin(age * .13 + i * 1.3)), 170);
            case ScribeEchoEntity.INSTANT -> { double a = HOURS[i]; yield new Vec3(w * .5 + Math.sin(a) * span * .2, h * .62 - Math.cos(a) * h * .15, 170); }
            default -> new Vec3(x, h * (.56 + (y - .2) * .42), 170);
        };
    }

    /** Where each key is on the dial. */
    private static final double[] HOURS = {-2.0, -.62, .62, 2.0};

    /** The hand goes from one key to the next. */
    private void dial(ArcaneMesh mesh, double w, double h, double span, double age, float fade) {
        Vec3 middle = new Vec3(w * .5, h * .62, 168);
        Vec3 u = new Vec3(span * .2, 0, 0), v = new Vec3(0, h * .15, 0);
        for (int i = 0; i < 60; i++) {
            double a = Math.PI * 2 * i / 60, b = a + Math.PI * 2 / 60;
            mesh.line(ArcaneMesh.radial(middle, u, v, 1, a), ArcaneMesh.radial(middle, u, v, 1, b), Z, i % 5 == 0 ? 3 : 1.4, GOLD, .6F * fade);
        }
        int next = Math.min(trial.cursor(), count - 1);
        double angle = HOURS[next];
        Vec3 tip = middle.add(Math.sin(angle) * span * .2 * .7, -Math.cos(angle) * h * .15 * .7, 0);
        mesh.line(middle, tip, Z, 3.4, 0x121B30, .8F * fade);
        mesh.line(middle, tip, Z, 1.8, GOLD, fade);
        mesh.glowDisc(middle, X, Y, 7, GOLD, fade);
    }

    private void render(GuiGraphics g, float partial) {
        float age = owner.tickCount - start + partial;
        float fade = done < 0 ? 1 : Math.clamp(1 - (owner.tickCount - done + partial) / 5, 0F, 1F);
        double w = g.guiWidth(), h = g.guiHeight(), span = Math.min(w, h * 1.85);
        // Her seal explains itself above the hotbar, so its keys leave that line free.
        double row = h * (strikeOut ? .57 : .66);
        double radius = ChannelLayout.radius(span, h);
        Vec3[] nodes = new Vec3[4];
        double[] sizes = new double[4];
        int[] colors = new int[4];
        g.flush();
        var mesh = new ArcaneMesh(g.pose(), g.bufferSource().getBuffer(RenderType.gui())).twoSided();
        for (int i = 0; i < count; i++) {
            nodes[i] = strikeOut ? new Vec3(w*.5 + span*.15*(i-1), row, 170) : dodge ? new Vec3(w*.5 + span*(i==0 ? -.105 : .105), h*.66, 170) : clash ? place(i, w, h, span, age) : new Vec3(w * .5 + span * layout.x(i), h * layout.y(i), 170);
            boolean focus = i == trial.cursor() && done < 0;
            double pulse = Math.sin(age * .54 - i * .85);
            sizes[i] = radius * (focus ? 1.09 + .11 * pulse : 1 + .035 * pulse);
            colors[i] = i < trial.cursor() ? (hits[i] ? MINT : MISS) : focus ? GOLD : ICE;
            if (i > 0 && kind != ScribeEchoEntity.INSTANT) {
                Vec3 a = nodes[i-1], b = nodes[i];
                Vec3 dir = b.subtract(a).normalize();
                a = a.add(dir.scale(sizes[i-1]));
                b = b.subtract(dir.scale(sizes[i]));
                mesh.line(a, b, Z, 4, ICE, .19F * fade);
                mesh.line(a, b, Z, 1.15, colors[i-1], .92F * fade);
                mesh.glowDisc(a.lerp(b, (age * .08 + i * .3) % 1), X,Y, 5, 0xFFFFFF, fade);
            }
        }
        if (kind == ScribeEchoEntity.INSTANT) dial(mesh, w, h, span, age, fade);
        for (int i = 0; i < count; i++) {
            Vec3 at = nodes[i];
            int color = colors[i];
            double r = sizes[i];
            mesh.glowDisc(at,X,Y,r*1.64,color,.86F*fade);
            mesh.ring(at,X,Y,r*.5,0,48,r,0x10152A,.93F*fade);
            mesh.glowDisc(at,X,Y,r,color,.37F*fade);
            mesh.ring(at,X,Y,r,0,48,2.1,color,fade);
            mesh.ring(at,X,Y,r*.83,0,48,.8,hits[i] ? GOLD : color,.78F*fade);
            double turn = age*.045 + i;
            for (int j = 0; j < 4; j++) {
                double a = turn + j * Math.PI / 2;
                var jewel = ArcaneMesh.radial(at,X,Y,r*1.13,a);
                mesh.ring(jewel,X,Y,r*.082,a,4,1.4,hits[i] ? GOLD : color,fade);
            }
        }
        Vec3 left = new Vec3(w*.5-span*.23,h*.805,170), right = left.add(span*.46,0,0);
        mesh.line(left,right,Z,3,0x121B30,.85F*fade);
        mesh.line(left,left.lerp(right, Math.clamp(1-age/duration,0F,1F)),Z,1.8,GOLD,fade);
        g.flush();
        if (fade < .04F) return;
        // Over the glow of the keys, which would hide it.
        g.pose().pushPose();
        g.pose().translate(0, 0, 172);
        if (clash) g.drawCenteredString(Minecraft.getInstance().font, Component.translatable("scribe.arcane_grimoires.clash_" + switch (kind) {
                    case ScribeEchoEntity.BEAMS -> "beams"; case ScribeEchoEntity.BUBBLE -> "bubble"; case ScribeEchoEntity.INSTANT -> "instant"; default -> "guard"; }),
                (int)(w*.5), (int)(h*.805) + 5, (int)(255*fade)<<24 | GOLD);
        if (dodge || strikeOut) g.drawCenteredString(Minecraft.getInstance().font,
                Component.translatable(strikeOut ? "scribe.arcane_grimoires.strike_out" : laser ? "malakor.arcane_grimoires.laser" : "malakor.arcane_grimoires.dodge"), (int)(w*.5), (int)(row-radius*1.6-11),
                (int)(255*fade)<<24 | GOLD);
        g.pose().popPose();
        for (int i = 0; i < count; i++) {
            float scale = (float) sizes[i] * .122F;
            g.pose().pushPose();
            g.pose().translate(nodes[i].x,nodes[i].y,172);
            g.pose().scale(scale,scale,1);
            g.drawCenteredString(Minecraft.getInstance().font, Integer.toString(trial.digit(i)),0,-4,
                    (int)(255*fade)<<24 | (hits[i] ? GOLD : 0xFFFFFF));
            g.pose().popPose();
        }
    }
}
