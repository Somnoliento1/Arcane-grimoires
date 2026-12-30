package com.arcanegrimoires.client;

import java.util.*;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;

/** The player's local translation drives the rhythm, including player death chat. */
public final class MalakorVoice {
    private static final String PREFIX="malakor.arcane_grimoires.";
    private static final Pattern WORD=Pattern.compile("[\\p{L}]+|[.!?…]+");
    private static final Pattern ES=Pattern.compile("[iuü]?[aeoáéó][iuü]?|[iuü]{1,2}|[íú]");
    private static final Pattern EN=Pattern.compile("[aeiouy]+");
    private static final Set<String> TAUNTS=Set.of("slow","weak","footnote","dust","ink","borrowed","triumph");
    private record Beat(int at,String sound,float pitch,float volume){}
    private static final ArrayDeque<Beat> queue=new ArrayDeque<>();
    private static final List<SoundInstance> playing=new ArrayList<>();
    private static int time,tail;
    static boolean speaking(){return !queue.isEmpty() || time<tail;}
    private static Object world;

    static void register(){
        ClientReceiveMessageEvents.GAME.register((text,overlay)->{
            if(text.getContents() instanceof TranslatableContents c && c.getKey().equals(PREFIX+"triumph")) say(text);
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(mc.level!=world){clear(mc);world=mc.level;}
            if(!mc.isPaused() && speaking()) tick(mc);
        });
    }

    public static void say(Component message){
        if(message==null || !(message.getContents() instanceof TranslatableContents c)
                || !c.getKey().startsWith(PREFIX)) return;
        var mc=Minecraft.getInstance();
        if(mc.level==null) return;
        clear(mc);
        world=mc.level;
        String key=c.getKey().substring(PREFIX.length());
        String text=message.getString().toLowerCase(Locale.ROOT);
        if(key.equals("triumph")) text=text.substring(text.indexOf(':')+1);
        boolean taunt=TAUNTS.contains(key);
        // The fury subtitle arrives on the same tick as the three echoes.
        if(key.equals("fury")) play(mc,new Beat(0,"malakor_clones",1f,.92f));
        if(taunt) play(mc,new Beat(0,"malakor_laugh",1.04f,.91f));
        if(key.equals("defeated")) play(mc,new Beat(0,"malakor_grunt",.94f,.66f));
        queue.addAll(score(text,mc.options.languageCode.startsWith("es"),key));
        tail=queue.isEmpty()?8:queue.getLast().at+7;
        tick(mc);
    }

    static List<Beat> score(String text,boolean spanish,String key){
        var beats=new ArrayList<Beat>();
        var words=WORD.matcher(text);
        boolean angry=Set.of("insect","seals","page","trick","silence","patience","defeated").contains(key);
        boolean taunt=TAUNTS.contains(key);
        int at=taunt?10:key.equals("fury")?7:0;
        while(words.find()){
            String word=words.group();
            if(!Character.isLetter(word.charAt(0))){at+=word.contains("…")?5:3; continue;}
            boolean laugh=word.matches("(?:ja|ha)+");
            if(laugh && taunt) continue; // The full recording already supplies these beats.
            String spoken=spanish?word.replaceAll("qu(?=[eiéí])","q"):word;
            if(!spanish && word.length()>2 && !word.endsWith("ee") && !word.equals("the"))
                spoken=word.replaceFirst("(?<=[^aeiouy])e$","");
            var groups=(spanish?ES:EN).matcher(spoken);
            int n=0;
            while(groups.find()){
                String nucleus=groups.group();
                int vowel=switch(nucleus.charAt(nucleus.length()-1)){
                    case 'e','é' -> 1;
                    case 'i','í','y' -> 2;
                    case 'o','ó' -> 3;
                    case 'u','ú','ü' -> 4;
                    default -> 0;
                };
                boolean stress=nucleus.matches(".*[áéíóú].*") || n==0;
                int sample=taunt && n==0 ? 5+Math.floorMod(word.hashCode(),3) : vowel;
                float pitch=.91f+.017f*Math.floorMod(word.hashCode()+groups.start(),6);
                if(taunt) pitch+=.09f*(float)Math.sin(.95*beats.size())+.055f;
                if(angry) pitch+=stress?.06f:-.08f;
                if(stress) pitch+=.045f;
                if(key.equals("defeated")) pitch-=.016f*beats.size();
                beats.add(new Beat(at,"voice_"+sample,pitch,stress?1f:.82f));
                at+=stress?4:3;
                n++;
            }
            at++;
        }
        // Fit long localized lines into the subtitle window, preserving punctuation.
        if(!beats.isEmpty()){
            int limit=key.equals("triumph")?72:34;
            int start=beats.getFirst().at;
            double scale=Math.min(1,(limit-start)/(double)Math.max(1,beats.getLast().at-start));
            for(int i=0;i<beats.size();i++){
                Beat b=beats.get(i);
                float pitch=b.pitch;
                if(i==beats.size()-1) pitch+=text.endsWith("?")?.09f:-.08f;
                beats.set(i,new Beat(start+(int)Math.round((b.at-start)*scale),b.sound,
                        Math.clamp(pitch,.77f,1.21f),b.volume));
            }
        }
        return beats;
    }
    private static void play(Minecraft mc,Beat b){
        var id=com.arcanegrimoires.ArcaneGrimoires.id("entity.malakor."+b.sound);
        var sound=new SimpleSoundInstance(id,SoundSource.HOSTILE,b.volume,b.pitch,
                RandomSource.create(),false,0,SoundInstance.Attenuation.NONE,0,0,0,true);
        mc.getSoundManager().play(sound);
        playing.add(sound);
    }
    private static void tick(Minecraft mc){
        // Each clip has a faded tail and baked echo. Allow neighbouring syllables to overlap.
        while(!queue.isEmpty() && queue.peek().at<=time) play(mc,queue.remove());
        time++;
    }
    private static void clear(Minecraft mc){
        for(var sound:playing) mc.getSoundManager().stop(sound);
        playing.clear();
        queue.clear();
        time=tail=0;
    }
}
