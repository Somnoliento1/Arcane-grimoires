package com.arcanegrimoires;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Recorded sounds of the Ash Supernova, the End of Space and the ruined coliseum. Built by scripts/sounds.ps1. */
public final class ArcaneSounds {
    private static final List<SoundEvent> ALL = new ArrayList<>();

    public static final SoundEvent NOVA_CHARGE = event("supernova.charge");
    public static final SoundEvent NOVA_LAUNCH = event("supernova.launch");
    public static final SoundEvent NOVA_PRESSURE = event("supernova.pressure");
    public static final SoundEvent NOVA_BURST = event("supernova.burst");
    public static final SoundEvent NOVA_BLAST = event("supernova.blast");
    public static final SoundEvent BANG_RING = event("big_bang.ring");
    public static final SoundEvent BANG_SURGE = event("big_bang.surge");
    public static final SoundEvent BANG_OPEN = event("big_bang.open");
    public static final SoundEvent BANG_COLLAPSE = event("big_bang.collapse");
    public static final SoundEvent ARENA_ALTAR = event("coliseum.altar");
    public static final SoundEvent ARENA_HORN = event("coliseum.horn");
    public static final SoundEvent ARENA_GATE = event("coliseum.gate");
    public static final SoundEvent ARENA_CROWD = event("coliseum.crowd");
    public static final SoundEvent CHAMPION_ROAR = event("coliseum.champion_roar");
    public static final SoundEvent CHAMPION_SWEEP = event("coliseum.champion_sweep");
    public static final SoundEvent NET_THROW = event("coliseum.net_throw");
    public static final SoundEvent NET_CATCH = event("coliseum.net_catch");

    private ArcaneSounds() { }

    private static SoundEvent event(String name) {
        SoundEvent event = SoundEvent.createVariableRangeEvent(ArcaneGrimoires.id(name));
        ALL.add(event);
        return event;
    }

    static void register() {
        for (SoundEvent event : ALL) Registry.register(BuiltInRegistries.SOUND_EVENT, event.getLocation(), event);
    }

    /** Cuts a sound short for everyone in the level. */
    public static void silence(ServerLevel level, SoundEvent event, SoundSource source) {
        var packet = new ClientboundStopSoundPacket(event.getLocation(), source);
        level.players().forEach(player -> player.connection.send(packet));
    }
}
