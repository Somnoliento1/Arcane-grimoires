package com.arcanegrimoires.client;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.Malakor;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

final class MalakorMusic extends AbstractSoundInstance implements net.minecraft.client.resources.sounds.TickableSoundInstance {
    @Override public boolean isStopped(){return track!=this;}
    @Override public void tick(){
        float target=MalakorVoice.speaking()?.32f:1f;
        volume+=(target-volume)*(target<volume?.55f:.09f);
    }
    private static MalakorMusic track;

    private MalakorMusic() {
        super(SoundEvent.createVariableRangeEvent(ArcaneGrimoires.id("music.malakor_boss")),
                SoundSource.MUSIC, RandomSource.create());
        looping=true;
        relative=true;
        attenuation=Attenuation.NONE;
    }

    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(MalakorMusic::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->stop(client));
    }

    private static void tick(Minecraft client) {
        var p=client.player;
        if(p==null || !p.isAlive() || !MalakorRenderer.inVoid()) {
            stop(client);
            return;
        }
        client.getMusicManager().stopPlaying();
        if(p.level().getEntitiesOfClass(Malakor.class,p.getBoundingBox().inflate(34),
                boss->!boss.echo() && boss.isAlive()).isEmpty()) {
            stop(client);
            return;
        }
        var sounds=client.getSoundManager();
        if(track==null || !sounds.isActive(track)) {
            track=new MalakorMusic();
            sounds.play(track);
        }
    }

    private static void stop(Minecraft client) {
        if(track!=null) client.getSoundManager().stop(track);
        track=null;
    }
}
