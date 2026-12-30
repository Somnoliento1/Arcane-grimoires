package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.SurfMagic;
import com.arcanegrimoires.magic.SurfSurface;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

final class SurfDashView {
    private final ClientLevel level;
    final long sequence;
    final int player;
    private int time, age;
    private float bank, previousBank, desiredBank;
    private WaveSound sound;
    private AbstractClientPlayer posed;
    SurfDashView(ClientLevel level, ArcaneVisuals.SurfState cue, int tick) {
        this.level=level; player=cue.player(); sequence=cue.sequence(); sync(cue,tick);
    }
    void sync(ArcaneVisuals.SurfState cue,int tick) {
        time=tick; age=cue.age(); desiredBank=cue.bank();
    }
    boolean update(int tick) {
        if (tick-time > 10 || age+tick-time>=SurfMagic.DURATION+2) return false;
        var entity=level.getEntity(player);
        if (!(entity instanceof LivingEntity p) || !p.isAlive()) return false;
        previousBank=bank;
        float desired=desiredBank;
        var mc=Minecraft.getInstance();
        if (mc.player==p) desired=Mth.clamp(desired+(mc.options.keyLeft.isDown()?-.12F:0)+(mc.options.keyRight.isDown()?.12F:0),-.32F,.32F);
        bank=Mth.lerp(.26F,bank,desired);
        if (sound==null) { sound=new WaveSound(p); mc.getSoundManager().play(sound); }
        if (posed==null && p instanceof AbstractClientPlayer rider) {
            posed=rider;
            SpellPose.TIDE_SURF.play(rider,age+tick-time,TideGestures.balance(rider,this::bank));
        }
        return true;
    }
    float bank(float partial) { return Mth.lerp(partial,previousBank,bank); }
    float pitch(int tick,float partial) { return .055F*Mth.sin((age+tick-time+partial)*.27F); }
    private double baseY(LivingEntity p,float partial) {
        Vec3 point=p.getPosition(partial);
        double surface=SurfSurface.waterline(level,point,p,6,3);
        return Double.isFinite(surface)?surface-.10:point.y;
    }
    double playerLift(Player p,float partial) {
        return baseY(p,partial)+SurfModels.DASH_RISE-p.getPosition(partial).y;
    }
    void render(AbyssWater water,int tick,float partial) {
        if (!(level.getEntity(player) instanceof LivingEntity p) || !p.isAlive()) return;
        Vec3 position=p.getPosition(partial);
        if (position.distanceToSqr(water.eye)>80*80) return;
        float yaw=Mth.rotLerp(partial,p.yRotO,p.getYRot()), b=bank(partial), now=age+tick-time+partial;
        Vec3 heading=Vec3.directionFromRotation(0,yaw);
        Vec3 base=new Vec3(position.x,baseY(p,partial),position.z);
        double grown=AbyssWater.out(now/9)*(1-AbyssWater.ease((now-SurfMagic.DURATION+8)/9));
        water.lightAt(base.add(0,1,0));
        SurfModels.wave(water,base,heading,b,now,grown,Math.min(1,grown*1.6));
        SurfModels.board(water,base.add(0,SurfModels.DASH_RISE-.09,0).add(heading.scale(.04)),heading,b,-pitch(tick,partial),SurfModels.BOARD_LENGTH,Math.min(1,grown*4));
        if (now<10) water.crown(base.add(0,.05,0),AbyssWater.UP,1.5,1.3,now,10,player,.9);
    }
    void close() {
        if(posed!=null) { SpellPose.TIDE_SURF.end(posed,6); posed=null; }
        if(sound!=null) { sound.finish(); Minecraft.getInstance().getSoundManager().stop(sound); sound=null; }
    }
    private static final class WaveSound extends AbstractTickableSoundInstance {
        private final LivingEntity player;
        WaveSound(LivingEntity player) {
            super(SoundEvents.PLAYER_SWIM,SoundSource.PLAYERS,RandomSource.create());
            this.player=player; looping=true; delay=0; volume=.60F; pitch=.75F; tick();
        }
        @Override public void tick() {
            if (!player.isAlive() || Minecraft.getInstance().level!=player.level()) { stop(); return; }
            x=player.getX(); y=player.getY(); z=player.getZ();
        }
        void finish() { stop(); }
    }
}


