package com.arcanegrimoires.storage;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;

/** A server-owned press/release state machine; a consumed hold can never toggle combat. */
public final class DimensionalAccess {
    public static final int HOLD_TICKS=10;
    private static final int OPEN_DELAY=5;
    private record Press(ServerLevel level,long start){}
    private record Opening(ServerLevel level,long until){}
    private static final Map<ServerPlayer,Press> PRESSES=new IdentityHashMap<>();
    private static final Map<ServerPlayer,Opening> OPENINGS=new IdentityHashMap<>();
    private DimensionalAccess(){}

    private static boolean valid(ServerPlayer p) {
        var d=GrimoireHolder.of(p);
        return p.isAlive()&&!p.isSpectator()&&!p.isChangingDimension()&&d.assigned()&&!d.binding
                &&SpellEffects.canAttack(p)&&p.containerMenu==p.inventoryMenu;
    }
    public static void press(ServerPlayer p) {
        if(valid(p)&&!OPENINGS.containsKey(p))PRESSES.putIfAbsent(p,new Press(p.serverLevel(),p.serverLevel().getGameTime()));
    }
    public static void release(ServerPlayer p) {
        var hold=PRESSES.remove(p);
        if(hold==null||!valid(p)||hold.level()!=p.serverLevel())return;
        if(p.serverLevel().getGameTime()-hold.start()>=HOLD_TICKS) openRift(p);
        else {
            var d=GrimoireHolder.of(p);d.toggleManifest();
            ArcaneNetwork.send(p);
        }
    }
    public static void cancel(ServerPlayer p) {
        PRESSES.remove(p);OPENINGS.remove(p);
    }
    public static void tick(ServerPlayer p) {
        var hold=PRESSES.get(p);
        if(hold!=null) {
            if(!valid(p)||hold.level()!=p.serverLevel())PRESSES.remove(p);
            else if(p.serverLevel().getGameTime()-hold.start()>=HOLD_TICKS){
                PRESSES.remove(p);openRift(p);
            }
        }
        var opening=OPENINGS.get(p);
        if(opening!=null){
            if(!valid(p)||opening.level()!=p.serverLevel())OPENINGS.remove(p);
            else if(p.serverLevel().getGameTime()>=opening.until()){
                OPENINGS.remove(p);
                // A personal rewind must never restore items already deposited in this independent container.
                SpellEffects.invalidateRewindInventory(p);
                p.openMenu(new SimpleMenuProvider((id,inventory,player)->new DimensionalStorageMenu(id,inventory,GrimoireHolder.storage(player),GrimoireHolder.charms(player)),
                        Component.translatable("container.arcane_grimoires.dimensional_storage")));
            }
        }
    }
    private static void openRift(ServerPlayer p){
        var book=GrimoireHolder.of(p).activeBook();
        if(book==null)return;
        OPENINGS.put(p,new Opening(p.serverLevel(),p.serverLevel().getGameTime()+OPEN_DELAY));
        ArcaneVisuals.storageRift(p,book.id);
        p.serverLevel().playSound(null,p.getX(),p.getY()+1,p.getZ(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,.75F,.72F);
    }
}
