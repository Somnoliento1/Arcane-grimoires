package com.arcanegrimoires.duel;

import com.arcanegrimoires.duel.DuelCue.Shape;
import com.arcanegrimoires.duel.ScribeMoves.Pose;
import com.arcanegrimoires.magic.ChannelTrial;
import com.arcanegrimoires.net.ChannelPacket;
import com.arcanegrimoires.net.UltimateChannel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/**
 * What happens once in each phase, when half of it is left: the rest of the fight stops until whoever fights her finds the
 * way out. What is at stake is the same in the three of them: to do it well hurts her, and to do it badly has a price.
 */
public abstract class ScribeTrial {
    /** In the order of the phases. */
    static final List<String> NAMES = List.of("sueltos", "sello", "espejos");

    final ScribeEntity self;
    int tick;
    private boolean over;

    ScribeTrial(ScribeEntity self) { this.self = self; }

    static ScribeTrial of(ScribeEntity self, int phase) {
        return switch (phase) { case 1 -> new Loose(self); case 2 -> new Sign(self); default -> new Images(self); };
    }

    abstract Pose pose();
    /** The key of what she says and of what whoever fights her has to know. */
    abstract String name();
    abstract void step(List<ServerPlayer> foes);
    /** One of her echoes has been struck down. */
    void touched(ScribeEchoEntity echo) {}
    /** Whether blows reach her. */
    boolean open() { return false; }
    /** She has been hurt, which only happens while she is open. */
    void wounded() {}
    /** It ends before its time: nobody is left, or she is. */
    void close() { over = true; }
    final boolean over() { return over; }

    final void advance(List<ServerPlayer> foes) { step(foes); tick++; }

    /** She has lost it. */
    void won() {
        close();
        self.say(name() + "_won");
        self.endTrial(true);
    }

    void lost() {
        close();
        self.say(name() + "_lost");
        self.endTrial(false);
    }

    static Vec3 around(Vec3 middle, double radius, double angle) { return middle.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius); }

    static ServerPlayer closest(List<ServerPlayer> foes, Vec3 at) {
        return Collections.min(foes, java.util.Comparator.comparingDouble(foe -> foe.distanceToSqr(at)));
    }

    // ---------- the common ones ----------

    /** Her three grimoires leave her and fight on their own. While one of them is open nothing touches her. */
    static final class Loose extends ScribeTrial {
        private static final int LEAVE = 22, BEAT = 24, LONGEST = 22 * 20, ALL = 24;
        private final ScribeEchoEntity[] books = new ScribeEchoEntity[3];
        private double turn;
        private int lastly = -1;

        Loose(ScribeEntity self) { super(self); }

        @Override Pose pose() { return Pose.UNBOUND; }
        @Override String name() { return "loose"; }

        @Override
        void step(List<ServerPlayer> foes) {
            self.regard(closest(foes, self.position()).position());
            if (tick == 0) { turn = self.getRandom().nextDouble() * Math.TAU; }
            if (tick == LEAVE) {
                for (int i = 0; i < 3; i++) { books[i] = ScribeEchoEntity.make(self, this, i, self.position().add(0, 1.4, 0)); }
                self.sign(7, 0, 0);
                self.own().shatter(self.position().add(0, 1.4, 0), 2.2);
            }
            if (tick < LEAVE) { return; }
            if (lastly >= 0) { if (tick - lastly == 54) { lost(); } return; }
            for (int i = 0; i < 3; i++) {
                if (books[i] == null) { continue; }
                double out = Math.min(1, (tick - LEAVE) / 16.0), wide = 7.5 * out * (2 - out);
                Vec3 at = around(self.home(), wide, turn + Math.TAU * i / 3 + tick * .007).add(0, .9 + .15 * Math.sin(tick * .1 + i * 2), 0);
                books[i].setPos(at.x, at.y, at.z);
                ServerPlayer foe = closest(foes, at);
                books[i].look(foe.position());
                int beat = tick - LEAVE - 20 - i * BEAT;
                if (beat >= 0 && beat % (BEAT * 3) == 0) { cast(i, books[i], foe); }
            }
            if (tick >= LONGEST) { together(); }
        }

        private void cast(int book, ScribeEchoEntity echo, ServerPlayer foe) {
            echo.cast();
            DuelMagic magic = self.with(book);
            Vec3 from = magic.ground(echo.position()), to = foe.position(), way = to.subtract(from).multiply(1, 0, 1);
            magic.sound(magic.voice(), echo.position(), 1.4F, 1);
            switch (book) {
                case 0 -> magic.circle(to, 2.6, 22, 6);
                case 1 -> magic.line(from, from.add(way.lengthSqr() < .1 ? self.aim().scale(12) : way.normalize().scale(Math.max(12, way.length() + 4))), 1.2, 18, 6);
                default -> magic.donut(to, 2.1, 5.2, 22, 6);
            }
        }

        /** Nobody stopped them in time: the three of them come back and cast at once. */
        private void together() {
            lastly = tick;
            self.gesture(Pose.PILLARS);
            for (int i = 0; i < 3; i++) { if (books[i] != null) { books[i].discard(); books[i] = null; } }
            self.sign(0, 0, 0);
            self.own().shatter(self.position().add(0, 1.4, 0), 1.8);
            double first = self.getRandom().nextDouble() * Math.TAU;
            for (int i = 0; i < 6; i++) { self.with(0).line(around(self.position(), 1, first + Math.TAU * i / 6), around(self.position(), 17, first + Math.TAU * i / 6), 1.2, ALL, 9); }
            self.with(1).circle(self.position(), 3.4, ALL, 7);
            self.with(2).wave(self.position(), 18, ALL + 6, 8);
        }

        @Override
        void touched(ScribeEchoEntity echo) {
            int book = echo.kind();
            if (books[book] != echo) { return; }
            books[book] = null;
            self.with(book).shatter(echo.position().add(0, .5, 0), 1.5);
            self.own().sound(SoundEvents.ITEM_BREAK, echo.position(), 1.6F, .6F);
            int away = 0;
            for (int i = 0; i < 3; i++) { if (books[i] != null) { away |= 1 << i; } }
            self.sign(away, 7 & ~away, 0);
            if (away == 0) { won(); }
        }

        @Override
        void close() {
            super.close();
            for (var book : books) { if (book != null) { book.discard(); } }
            self.sign(0, 0, 0);
        }
    }

    // ---------- the rare ones ----------

    /** What somebody has to press before she finishes a part of the seal. */
    private record Prompt(int session, long until, ChannelTrial keys, int[] right) {}

    private static final Map<UUID, Prompt> PROMPTS = new HashMap<>();

    /** True when that key was for her seal. */
    public static boolean answer(ServerPlayer player, ChannelPacket packet) {
        Prompt prompt = PROMPTS.get(player.getUUID());
        if (prompt == null || prompt.session != packet.session()) { return false; }
        if (player.serverLevel().getGameTime() <= prompt.until && prompt.keys.cursor() < ChannelPacket.STROKES && prompt.keys.press(packet.index(), packet.value())) { prompt.right[0]++; }
        return true;
    }

    /** She writes a seal of three rings, one for each grimoire. Whoever crosses out a ring in time keeps its spell from falling on them. */
    static final class Sign extends ScribeTrial {
        /** When she begins the first ring, how long each one takes and when the strike falls. */
        private static final int FIRST = 26, RING = 54, CLOSES = ChannelPacket.STROKE_TICKS + 2;
        private final Set<UUID> asked = new HashSet<>();
        private int broken, kept, lastly = -1;

        Sign(ScribeEntity self) { super(self); }

        @Override Pose pose() { return Pose.SEAL; }
        @Override String name() { return "sign"; }

        @Override
        void step(List<ServerPlayer> foes) {
            self.regard(closest(foes, self.position()).position());
            if (lastly >= 0) { if (tick - lastly == 52) { lost(); } return; }
            if (tick < FIRST) { return; }
            int ring = (tick - FIRST) / RING, at = (tick - FIRST) % RING;
            if (ring == 3) {
                if (Integer.bitCount(broken) >= 2) { self.wound(36); won(); } else { complete(foes); }
                return;
            }
            if (at == 0) {
                self.sign(kept, broken, ring + 1);
                self.with(ring).sound(SoundEvents.BEACON_POWER_SELECT, self.position(), 1.6F, 1.3F + ring * .15F);
                for (ServerPlayer foe : foes) { ask(foe); }
            }
            if (at == CLOSES) {
                int answers = 0, crossed = 0;
                for (ServerPlayer foe : foes) {
                    Prompt prompt = PROMPTS.remove(foe.getUUID());
                    if (prompt == null) { continue; }
                    dismiss(foe, prompt);
                    answers++;
                    if (prompt.right[0] == ChannelPacket.STROKES) { crossed++; } else { strike(ring, foe); }
                }
                // Nobody could answer: she cannot demand it from them either.
                if (crossed * 2 >= answers) { broken |= 1 << ring; self.with(ring).shatter(self.sealAt(), 2.4 - ring * .45); } else { kept |= 1 << ring; }
                self.sign(kept, broken, 0);
            }
        }

        private void ask(ServerPlayer foe) {
            if (UltimateChannel.active(foe) || !ServerPlayNetworking.canSend(foe, ChannelPacket.ID)) { return; }
            int session = self.getRandom().nextInt(), pattern = self.getRandom().nextInt(64);
            asked.add(foe.getUUID());
            PROMPTS.put(foe.getUUID(), new Prompt(session, foe.serverLevel().getGameTime() + ChannelPacket.STROKE_TICKS + 2, new ChannelTrial(pattern), new int[1]));
            ServerPlayNetworking.send(foe, new ChannelPacket(session, ChannelPacket.STRIKE_OUT, pattern));
        }

        private static void dismiss(ServerPlayer foe, Prompt prompt) {
            if (!foe.hasDisconnected()) { ServerPlayNetworking.send(foe, new ChannelPacket(prompt.session, ChannelPacket.CLOSE, 0)); }
        }

        /** That ring is finished, and what it says falls on whoever let it. */
        private void strike(int ring, ServerPlayer foe) {
            DuelMagic magic = self.with(ring);
            Vec3 floor = magic.ground(foe.position());
            magic.cue(Shape.CIRCLE, floor, floor, 2, 0, 0, 16);
            magic.sound(magic.landing(), floor, 1.5F, .9F);
            magic.strike(foe, 9, self.position());
        }

        /** What is left of the seal, all at once: the rings that were crossed out stay silent. */
        private void complete(List<ServerPlayer> foes) {
            lastly = tick;
            self.gesture(Pose.TIDE);
            self.sign(7 & ~broken, broken, 0);
            self.own().sound(SoundEvents.END_PORTAL_SPAWN, self.position(), 1, 1.4F);
            double turn = self.getRandom().nextDouble() * Math.PI;
            for (ServerPlayer foe : foes) {
                if ((broken & 1) == 0) { self.with(0).circle(foe.position(), 3.2, 24, 9); }
                for (int i = 0; i < 3 && (broken & 2) == 0; i++) {
                    Vec3 way = around(Vec3.ZERO, 9, turn + Math.PI * i / 3);
                    self.with(1).line(foe.position().subtract(way), foe.position().add(way), .8, 24, 9);
                }
                for (int i = 0; i < 4 && (broken & 4) == 0; i++) {
                    Vec3 at = around(foe.position(), 6.2, turn + Math.PI / 6 + Math.TAU * i / 4);
                    self.with(2).zone(at, 1.9, 26, 90, 3);
                }
            }
        }

        @Override
        void close() {
            super.close();
            self.sign(0, 0, 0);
            // Also those who have left or died since they were asked.
            for (UUID id : asked) {
                Prompt prompt = PROMPTS.remove(id);
                if (prompt != null && self.getServer().getPlayerList().getPlayer(id) instanceof ServerPlayer player) { dismiss(player, prompt); }
            }
        }
    }

    // ---------- the epic ones ----------

    /** Under the black sun there are four of her. Only she has her three grimoires: the images lack one. */
    static final class Images extends ScribeTrial {
        private static final int COME = 24, BEAT = 30, LONGEST = 20 * 20, SHUFFLE = 10, SETTLED = 130;
        private static final double REACH = 7, NIGHT = 16;
        private final List<ScribeEchoEntity> images = new ArrayList<>();
        /** Which place of the ring each of them has; hers is the first. */
        private final List<Integer> places = new ArrayList<>(List.of(0, 1, 2, 3));
        private Vec3 middle;
        private double turn;
        private int turned, lastly = -1;
        private boolean found;

        Images(ScribeEntity self) { super(self); }

        @Override Pose pose() { return Pose.IMAGES; }
        @Override String name() { return "images"; }
        @Override boolean open() { return tick > COME + SHUFFLE && lastly < 0; }

        private Vec3 place(int who) { return around(middle, REACH, turn + Math.TAU * places.get(who) / 4 + Math.max(0, tick - COME) * .012); }

        /** They swap places inside their own shadows, so nobody can follow her with their eyes. */
        private void shuffle() {
            Collections.shuffle(places, new java.util.Random(self.getRandom().nextLong()));
            turned = tick;
            settle();
            for (int i = 0; i <= images.size(); i++) {
                Vec3 at = i == 0 ? self.position() : images.get(i - 1).position();
                self.with(2).cue(Shape.BLINK, at, at, 1, 0, 0, 14);
            }
            self.with(2).sound(SoundEvents.SOUL_ESCAPE.value(), middle, 2, .7F);
        }

        private void settle() {
            self.walk(place(0));
            for (int i = 0; i < images.size(); i++) {
                Vec3 at = self.with(2).ground(place(i + 1));
                images.get(i).teleportTo(at.x, at.y, at.z);
            }
        }

        @Override
        void step(List<ServerPlayer> foes) {
            if (tick == 0) {
                middle = self.inside(closest(foes, self.position()).position(), REACH + 2);
                turn = self.getRandom().nextDouble() * Math.TAU;
                self.own().cue(Shape.NIGHT, self.own().ground(middle), middle, NIGHT, 0, 20, LONGEST + 80);
            }
            if (tick < COME) { return; }
            if (tick == COME) {
                for (int i = 0; i < 3; i++) { images.add(ScribeEchoEntity.make(self, this, 3 + i, place(i + 1))); }
                shuffle();
            }
            if (found) { won(); return; }
            if (lastly >= 0) { if (tick - lastly == 46) { lost(); } return; }
            self.walk(place(0));
            self.regard(middle);
            for (int i = 0; i < images.size(); i++) {
                Vec3 at = self.with(2).ground(place(i + 1));
                images.get(i).setPos(at.x, at.y, at.z);
                images.get(i).look(middle);
            }
            if (tick >= LONGEST) { together(foes); return; }
            if (tick - turned >= SETTLED && tick < LONGEST - 40) { shuffle(); return; }
            int beat = tick - turned - SHUFFLE - 12;
            if (beat >= 0 && beat % BEAT == 0) {
                // The four take turns, and hers looks like any other.
                int who = self.getRandom().nextInt(images.size() + 1);
                throwAt(who, closest(foes, who == 0 ? self.position() : images.get(who - 1).position()), 20, 7);
            }
        }

        private void throwAt(int who, ServerPlayer foe, int delay, float damage) {
            Vec3 from = who == 0 ? self.position() : images.get(who - 1).position(), way = foe.position().subtract(from).multiply(1, 0, 1).normalize();
            self.with(self.getRandom().nextInt(2)).line(from.add(way), from.add(way.scale(16)), 1.1, delay, damage);
        }

        private void together(List<ServerPlayer> foes) {
            lastly = tick;
            self.gesture(Pose.TIDE);
            for (int i = 0; i <= images.size(); i++) { throwAt(i, closest(foes, middle), 24, 10); }
        }

        @Override
        void touched(ScribeEchoEntity echo) {
            if (!images.remove(echo)) { return; }
            // A false one is only ice with a shadow inside, and it breaks over whoever struck it.
            self.with(2).shatter(echo.position().add(0, 1.2, 0), 1.8);
            self.with(0).circle(echo.position(), 3.1, 16, 8);
            self.say("images_wrong");
            echo.discard();
            if (images.isEmpty()) { found = true; } else { shuffle(); }
        }

        @Override
        void wounded() { if (!found) { found = true; self.wound(24); } }

        @Override
        void close() {
            super.close();
            for (var image : images) { self.with(2).shatter(image.position().add(0, 1.2, 0), 1.6); image.discard(); }
            images.clear();
            if (middle != null) { self.own().cue(Shape.NIGHT, self.own().ground(middle), middle, NIGHT, 1, 0, 24); }
        }
    }
}
