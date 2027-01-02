package com.arcanegrimoires.duel;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.magic.ChannelTrial;
import com.arcanegrimoires.net.ChannelPacket;
import com.arcanegrimoires.net.UltimateChannel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * A trial where she confronts somebody face to face. Meanwhile they can neither move nor be hurt by anything else: what decides
 * it are the same four keys as in the techniques of level 100. An echo next to each of them says to the client how it is going.
 */
public abstract class ScribeClash extends ScribeTrial {
    /** What the state of the echo says once it is decided. Over zero it is for each kind to say. */
    public static final int WON = -1, LOST = -2, SLIPPED = -3, COUNTERED = -4;
    private static final int ALL = ChannelTrial.COUNT;
    private static final Map<UUID, ScribeEchoEntity> HELD = new HashMap<>();
    /** Each of those who are in it, with their echo. */
    final Map<ServerPlayer, ScribeEchoEntity> grips = new LinkedHashMap<>();
    private final Map<ServerPlayer, Prompt> asked = new HashMap<>();

    ScribeClash(ScribeEntity self) { super(self); }

    /** Whether one of her clashes is holding them. */
    public static boolean holds(Entity entity) {
        if (HELD.isEmpty() || entity == null) { return false; }
        var echo = HELD.get(entity.getUUID());
        return echo != null && !echo.isRemoved() && echo.level() == entity.level();
    }

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !holds(entity) || source.getEntity() instanceof ScribeEntity || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY));
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> holds(player) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> holds(player) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseItemCallback.EVENT.register((player, level, hand) -> holds(player) ? InteractionResultHolder.fail(player.getItemInHand(hand)) : InteractionResultHolder.pass(player.getItemInHand(hand)));
    }

    /** Her bar says what has to be done and how much of it is done already. */
    final void count(Object... values) { self.banner(Component.translatable("scribe.arcane_grimoires." + name() + "_count", values).withStyle(ChatFormatting.GOLD)); }

    /** Nobody moves from there until they are released. */
    final ScribeEchoEntity seize(ServerPlayer foe, int kind, Vec3 feet) {
        foe.stopRiding();
        foe.closeContainer();
        UltimateChannel.interrupt(foe);
        var echo = ScribeEchoEntity.make(self, this, kind, feet);
        var book = GrimoireHolder.of(foe).activeBook();
        var guardian = book == null ? null : Guardian.of(book);
        echo.bind(foe, book == null ? DuelCue.RUPTURE : guardian == null ? DuelCue.STEEL : guardian.ordinal());
        grips.put(foe, echo);
        HELD.put(foe.getUUID(), echo);
        return echo;
    }

    final void release(ServerPlayer foe) {
        var echo = grips.remove(foe);
        withdraw(foe);
        if (echo == null) { return; }
        HELD.remove(foe.getUUID(), echo);
        if (!foe.hasDisconnected() && foe.level() == echo.level() && foe.isAlive()) {
            foe.resetFallDistance();
            foe.connection.teleport(echo.getX(), echo.getY(), echo.getZ(), foe.getYRot(), foe.getXRot());
        }
        echo.discard();
    }

    @Override
    final void hold(List<ServerPlayer> foes) {
        for (var foe : new ArrayList<>(grips.keySet())) {
            var echo = grips.get(foe);
            if (!foes.contains(foe) || echo.isRemoved()) { release(foe); gone(foe); continue; }
            foe.setPos(echo.position());
            foe.setDeltaMovement(Vec3.ZERO);
            foe.resetFallDistance();
        }
    }

    /** One of them has died or left in the middle of it. */
    void gone(ServerPlayer foe) {}

    // ---------- the keys ----------

    /** They have that many ticks for four keys. */
    final void ask(ServerPlayer foe, int ticks) {
        withdraw(foe);
        int pattern = self.getRandom().nextInt(256);
        // The client reads how long there is in the session itself.
        int session = self.getRandom().nextInt() & ~ChannelPacket.CLASH_TIME | ticks;
        var prompt = new Prompt(session, foe.serverLevel().getGameTime() + ticks + 4, new ChannelTrial(pattern), new int[1], ALL, this);
        asked.put(foe, prompt);
        // Nobody can demand it from a client that does not know what it is.
        if (!ServerPlayNetworking.canSend(foe, ChannelPacket.ID)) { for (int i = 0; i < ALL; i++) { prompt.keys().press(i, prompt.keys().digit(i)); } prompt.right()[0] = ALL; return; }
        put(foe, prompt);
        ServerPlayNetworking.send(foe, new ChannelPacket(session, ChannelPacket.CLASH, pattern));
    }

    /** What they have answered once they have finished or their time is over; until then, null. */
    final Prompt answer(ServerPlayer foe) {
        var prompt = asked.get(foe);
        if (prompt == null || prompt.keys().cursor() < ALL && foe.serverLevel().getGameTime() <= prompt.until()) { return null; }
        withdraw(foe);
        return prompt;
    }

    final boolean waiting(ServerPlayer foe) { return asked.containsKey(foe); }

    final void withdraw(ServerPlayer foe) {
        var prompt = asked.remove(foe);
        if (prompt != null) { dismiss(foe, prompt); }
    }

    @Override
    void pressed(ServerPlayer foe, boolean right) {
        var at = foe.position().add(0, 1.2, 0);
        if (right) { self.own().sound(SoundEvents.AMETHYST_BLOCK_RESONATE, at, 1.2F, 1.3F); } else { self.own().sound(SoundEvents.SHIELD_BLOCK, at, .8F, .6F); }
    }

    @Override
    void close() {
        super.close();
        self.banner(null);
        for (var foe : new ArrayList<>(grips.keySet())) { release(foe); }
        for (var foe : new ArrayList<>(asked.keySet())) { withdraw(foe); }
    }
}
