package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Spell;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.magic.Cast;
import com.arcanegrimoires.magic.ChannelTrial;
import com.arcanegrimoires.magic.SpellEffects;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Predicate;

import static com.arcanegrimoires.magic.ChannelTrial.SLOT;

/** Server-thread only. All delayed effects retain their own Cast, never a global player buff. */
public final class UltimateChannel {
    public static final int REQUEST = 33;
    public static final ResourceKey<DamageType> BACKLASH = ResourceKey.create(Registries.DAMAGE_TYPE,
            ArcaneGrimoires.id("channel_backlash"));
    private static final Map<ServerPlayer, UltimateChannel> ACTIVE = new IdentityHashMap<>();

    private final AbstractGrimoire book;
    private final int lane, session;
    private final long deadline;
    private final ChannelTrial trial;
    private final Predicate<Cast> launch;
    private MobEffectInstance resistance;

    static void register() {
        PayloadTypeRegistry.playC2S().register(ChannelPacket.ID, ChannelPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(ChannelPacket.ID, ChannelPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ChannelPacket.ID, (packet, ctx) -> {
            var p = ctx.player();
            if (com.arcanegrimoires.magic.MalakorDomain.answer(p, packet) || com.arcanegrimoires.duel.ScribeTrial.answer(p, packet)) return;
            var channel = ACTIVE.get(p);
            if (channel == null || channel.session != packet.session()) return;
            if (p.serverLevel().getGameTime() < channel.deadline)
                channel.trial.press(packet.index(), packet.value());
            tick(p);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> cancel(handler.player));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer p) cancel(p);
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((p, from, to) -> cancel(p));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> ACTIVE.clear());
    }

    /** Something stops the caster before the technique comes out: it costs nothing. */
    public static void interrupt(ServerPlayer p) { cancel(p); }

    public static boolean active(ServerPlayer p) { return ACTIVE.containsKey(p); }

    static void begin(ServerPlayer p, Predicate<Cast> launch) {
        if (!active(p) && ServerPlayNetworking.canSend(p, ChannelPacket.ID))
            ACTIVE.put(p, new UltimateChannel(p, launch));
    }

    private UltimateChannel(ServerPlayer p, Predicate<Cast> launch) {
        var data = GrimoireHolder.of(p);
        book = data.activeBook();
        lane = data.active;
        this.launch = launch;
        deadline = p.serverLevel().getGameTime() + ChannelTrial.TICKS;
        session = p.getRandom().nextInt();
        int pattern = p.getRandom().nextInt(256);
        trial = new ChannelTrial(pattern);
        protect(p);
        ServerPlayNetworking.send(p, new ChannelPacket(session, ChannelPacket.OPEN, pattern));
    }

    private void protect(ServerPlayer p) {
        var current = p.getEffect(MobEffects.DAMAGE_RESISTANCE);
        if (current != null && current.getAmplifier() >= 1) return;
        int remaining = (int)(deadline - p.serverLevel().getGameTime());
        // Let vanilla restore existing weaker effects from its hidden chain in at most 2 ticks.
        int duration = current == null ? remaining : Math.min(2, remaining);
        var next = new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, duration, 1, false, false, true);
        if (p.addEffect(next) && current == null) resistance = next;
    }


    private static void cancel(ServerPlayer p) {
        var channel = ACTIVE.remove(p);
        if (channel == null) return;
        var buff = p.getEffect(MobEffects.DAMAGE_RESISTANCE);
        if (buff != null && buff == channel.resistance && buff.getAmplifier() == 1
                && buff.getDuration() <= channel.deadline - p.serverLevel().getGameTime() + 1)
            p.removeEffect(MobEffects.DAMAGE_RESISTANCE);
        if (!p.hasDisconnected()) ServerPlayNetworking.send(p, new ChannelPacket(channel.session, ChannelPacket.CLOSE, 0));
    }

    static void tick(ServerPlayer p) {
        var channel = ACTIVE.get(p);
        if (channel == null) return;
        var data = GrimoireHolder.of(p);
        if (!p.isAlive() || p.isSpectator() || p.isChangingDimension() || p.hasDisconnected()
                || !data.assigned() || data.binding || data.active != channel.lane || data.activeBook() != channel.book
                || data.level < Spell.REQUIRED_LEVELS[SLOT]) {
            cancel(p);
            return;
        }
        if (!channel.trial.finished(channel.deadline - p.serverLevel().getGameTime())) {
            channel.protect(p);
            return;
        }
        cancel(p);
        channel.resolve(p);
    }

    private void resolve(ServerPlayer p) {
        var data = GrimoireHolder.of(p);
        int index = lane * 8 + SLOT;
        int cost = com.arcanegrimoires.mob.YetiMantle.manaCost(p, book, book.spells.get(SLOT));
        var level = p.serverLevel();
        var result = trial.result();
        if (result == ChannelTrial.Result.COLLAPSE) {
            data.mana = Math.max(0, data.mana - cost / 2);
            data.cooldowns[index] = data.cooldownBypass ? 0 : 18 * 20;
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY()+1, p.getZ(), 80, .85, .85, .85, .08);
            level.playSound(null, p.blockPosition(), SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.PLAYERS, 1, .6F);
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40));
            ArcaneNetwork.tell(p, "message.arcane_grimoires.nodes.collapse");
            backlash(p, 6);
        } else {
            if (data.mana < cost || data.cooldowns[index] != 0 || !SpellEffects.canAttack(p)
                    || p.containerMenu instanceof com.arcanegrimoires.storage.DimensionalStorageMenu) return;
            if (!launch.test(Cast.ultimate(p, book, result))) return;
            if (result == ChannelTrial.Result.PERFECT) {
                ArcaneNetwork.tell(p, "message.arcane_grimoires.nodes.perfect");
                ArcaneNetwork.flash(p, 6, 0xFFDA68);
                level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY()+1, p.getZ(), 30, .55, .75, .55, .16);
                level.playSound(null, p.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, .85F, 1.22F);
            } else {
                data.mana = Math.max(0, data.mana - 15);
                ArcaneNetwork.tell(p, "message.arcane_grimoires.nodes.unstable");
                backlash(p, 4);
            }
        }
        ArcaneNetwork.send(p);
    }

    private static void backlash(ServerPlayer p, float damage) {
        p.hurt(new DamageSource(p.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(BACKLASH)), damage);
    }
}
