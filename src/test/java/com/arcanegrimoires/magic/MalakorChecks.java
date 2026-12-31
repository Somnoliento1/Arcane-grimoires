package com.arcanegrimoires.magic;

import net.minecraft.world.phys.Vec3;
import static com.arcanegrimoires.magic.MalakorMoves.*;
import com.arcanegrimoires.net.ChannelPacket;

public final class MalakorChecks {
    private static void near(Vec3 a, Vec3 b) {
        if (!(a.distanceTo(b)<1e-5)) throw new AssertionError(a+" != "+b);
    }

    private static void checkColossalSweep(){
        int successes=0;
        for(int roll=0;roll<100;roll++){
            if(MalakorSweep.eligible(false,280,280,roll) || MalakorSweep.eligible(true,279,280,roll))
                throw new AssertionError("Premature sweep");
            if(MalakorSweep.eligible(true,280,280,roll)) successes++;
        }
        if(successes!=18 || MalakorSweep.COOLDOWN!=280) throw new AssertionError("Sweep frequency");
        for(int side:new int[]{-1,1}){
            Vec3 rest=new Vec3(1.68*side,4.13,-6.74);
            java.util.function.DoubleFunction<Vec3> at=t->MalakorSweep.path(side,t,rest);
            near(at.apply(0),rest);
            near(at.apply(20),new Vec3(side*7.65,2.05,-7.65));
            near(at.apply(29),new Vec3(0,2.05,0));
            near(at.apply(38),new Vec3(-side*7.65,2.05,7.65));
            near(at.apply(42),at.apply(38));
            near(at.apply(51),at.apply(29));
            near(at.apply(60),at.apply(20));
            near(at.apply(72),rest);
            for(double t=0;t<=72;t+=.25){
                float scale=MalakorSweep.scale(t);
                if(scale<1 || scale>4 || t>=20 && t<=60 && scale!=4 ||
                        (t==0 || t==72) && scale!=1 || at.apply(t).distanceTo(at.apply(t-.25))>.5)
                    throw new AssertionError("Sweep discontinuity at "+t);
            }
        }
        System.out.println("Malakor: frenzy sweep, 18% roll, cooldown, both crossings and scale verified.");
    }

    private static void checkParty(){
        float current=440, max=1100;
        for(int players:new int[]{1,2,3,6,3,2,1}){
            float next=HEALTH*scale(players);
            current=rescale(current,max,next);
            max=next;
            if(Math.abs(current/max-.4f)>1e-5 || Math.abs(max-(1100+110*(players-1)))>.001)
                throw new AssertionError("Invalid party scaling");
        }
        int seals=0,gloves=0,both=0;
        for(int a=0;a<100;a++) for(int b=0;b<100;b++){
            if(sealRoll(a)) seals++;
            if(gauntletRoll(b)) gloves++;
            if(sealRoll(a) && gauntletRoll(b)) both++;
        }
        if(seals!=10000 || gloves!=4500 || both!=4500) throw new AssertionError("Personal loot odds");
        var msg=new com.arcanegrimoires.net.MalakorCapture(4,8,32,new Vec3(1,2,3),new Vec3(1,2,13));
        var buf=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),net.minecraft.core.RegistryAccess.EMPTY);
        try {
            var codec=com.arcanegrimoires.net.MalakorCapture.CODEC;
            codec.encode(buf,msg);
            if(!msg.equals(codec.decode(buf))) throw new AssertionError("Intro packet");
        } finally {buf.release();}
        near(msg.at(29),msg.from());
        near(msg.at(32),new Vec3(1,2,10.5));
        near(msg.at(34),msg.wall());
        System.out.println("Malakor: party scaling, personal loot, observer packet and impact interpolation verified.");
    }

    private static void checkFinalPhases() {
        if(HEALTH!=1100 || DEATH_TICKS!=50 || Math.abs(damage(10,false)-13.5f)>1e-5
                || Math.abs(damage(10,true)-16.875f)>1e-5) throw new AssertionError("Boss balance");
        Volley volley=new Volley();
        for(int mask=1;mask<8;mask++){
            volley.begin(mask);
            int count=Integer.bitCount(mask);
            if(volley.left()!=count || seriesTicks(count)!=ALIGNMENT+count*LASER_STEP)
                throw new AssertionError("Laser duration");
            int used=0;
            for(int n=0;n<count;n++){
                int caster=volley.launch();
                if(caster<0 || (used&(1<<caster))!=0) throw new AssertionError("Duplicate laser");
                used|=1<<caster;
            }
            if(used!=mask || volley.launch()!=-1) throw new AssertionError("Missing laser");
        }
        volley.begin(7);
        volley.launch();
        volley.prune(4);
        if(volley.left()!=1 || volley.launch()!=2 || volley.left()!=0)
            throw new AssertionError("Eliminated clone took a turn");
        for(int side:new int[]{-1,1}){
            Vec3 goal=new Vec3(side*2,0,10);
            near(echoOffset(goal,side,0),Vec3.ZERO);
            near(echoOffset(goal,side,12).add(side*1.68,3.78,.26),goal.add(0,1,0));
            near(echoOffset(goal,side,23),Vec3.ZERO);
        }
        if(MalakorMotion.sample(MalakorMotion.DISSOLVE,DEATH_TICKS)!=1
                || MalakorMotion.sample(MalakorMotion.FALL_HAND,DEATH_TICKS-4)!=1)
            throw new AssertionError("Incomplete defeat");
        System.out.println("Malakor: all seven clone combinations, volley pruning, fists and defeat verified.");
    }

    public static void verify() throws java.io.IOException {
        try (var stream=MalakorChecks.class.getResourceAsStream("/data/arcane_grimoires/dimension/malakor_void.json")) {
            if(stream==null) throw new AssertionError("Missing Malakor dimension");
            var json=com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(stream,java.nio.charset.StandardCharsets.UTF_8));
            var ops=net.minecraft.data.registries.VanillaRegistries.createLookup().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
            var stem=net.minecraft.world.level.dimension.LevelStem.CODEC.parse(ops,json).getOrThrow();
            if(!(stem.generator() instanceof net.minecraft.world.level.levelgen.FlatLevelSource flat)
                    || flat.settings().getLayers().stream().anyMatch(state->!state.isAir()))
                throw new AssertionError("Arena must generate in a void");
        }
        for (int side:new int[]{-1,1}) for (int x:new int[]{-8,0,8}) {
            Vec3 aim=new Vec3(x,0,9), rest=new Vec3(side*1.68,4.13,-6.74);
            java.util.function.DoubleFunction<Vec3> at=t -> Malakor.path(side,Malakor.INTRO+Malakor.PREP+t,rest,aim);
            for(int tick=-Malakor.PREP;tick<=0;tick++) near(at.apply(tick),rest);
            near(at.apply(11),new Vec3(x+side*.92,1,-8));
            near(at.apply(31),new Vec3(x+side*.92,1,9));
            near(at.apply(45),new Vec3(side*9,1,9));
            near(at.apply(55.5),new Vec3(0,1,0));
            near(at.apply(66),new Vec3(-side*9,1,-9));
            near(at.apply(101),new Vec3(side*6,1,9));
            near(at.apply(Malakor.HANDS),rest);
            int crosses=0;
            double last=-side;
            for(int i=1;i<=(Malakor.CYCLE-Malakor.PREP)*10;i++){
                double t=i*.1;
                Vec3 p=at.apply(t);
                if(!(p.distanceTo(at.apply(t-.1))<.42 && Math.abs(p.x)<=9.01 && Math.abs(p.z)<=9.01))
                    throw new AssertionError("Path discontinuity at "+t);
                if(t>=66 && t<=101 && p.x*last<0){ crosses++; last=-last; }
                if(t>=Malakor.HANDS) near(p,rest);
            }
            if(crosses!=3) throw new AssertionError("Serpentine crossing count");
        }
        checkFinalPhases();
        checkParty();
        checkColossalSweep();
        checkPhases();
        checkArena();
        for(int seed=0;seed<6283;seed+=31){
            for(int i=0;i<rainCount(true);i++){
                int wave=i/8;
                Vec3 offset=giantOffset(seed,i);
                if(offset.horizontalDistance()>11.85 || rainImpact(true,i)-GIANT_WARNING!=11+26*wave)
                    throw new AssertionError("Invalid giant rain schedule or landing");
                for(int x=-10;x<=10;x++){
                    Vec3 lane=new Vec3(x,0,(wave-1)*1.8).yRot(seed*.001f);
                    if(offset.subtract(lane).horizontalDistance()<GIANT_RADIUS+1.5)
                        throw new AssertionError("Blocked rain corridor");
                }
            }
        }
        System.out.println("Malakor: 24 fists, warning timings and safe lanes verified.");
        for(int x=-12;x<=12;x++) for(int z=-12;z<=12;z++) for(int i=0;i<8;i++){
            Vec3 from=new Vec3(x,.35,z);
            Vec3 exit=Malakor.riftExit(from,Malakor.route(i%3),i);
            if(exit.subtract(from).horizontalDistanceSqr()<64 || exit.horizontalDistance()>11.85)
                throw new AssertionError("Invalid rift "+from+" -> "+exit);
            Vec3 surprise=Malakor.rear(Vec3.ZERO,i*45,from);
            if(surprise!=null && !Malakor.distant(from,surprise)) throw new AssertionError("Short ambush");
        }
        checkAmbush();
        near(Malakor.route(0),Malakor.route(3));
        if(Malakor.STEP!=50 || Malakor.HOLD<34 || Malakor.CYCLE-Malakor.HANDS!=3*Malakor.STEP)
            throw new AssertionError("Rift timing");
        for(int i=0;i<Malakor.STEP;i++){
            double scale=Malakor.visibility(i);
            if(scale<0 || scale>1 || i>=Malakor.TRAVEL && scale!=1 || i>=6 && i<=11 && scale!=0)
                throw new AssertionError("Rift visibility at "+i);
        }
        for(int t=0;t<Malakor.CYCLE;t++){
            double height=.35+3.45*Malakor.altitude(t,0);
            if(height<.349 || height>4.5 || Math.abs(Malakor.altitude(t,0)-Malakor.altitude((t+1)%Malakor.CYCLE,0))>.24)
                throw new AssertionError("Flight discontinuity "+t);
        }
        if(Malakor.altitude(24,0)<.9 || Malakor.altitude(Malakor.CYCLE-17,0)<.9)
            throw new AssertionError("Missing windup altitude");
        System.out.println("Malakor: verified parallel strike, split, X, weave and return.");
    }

    private static void checkPhases() {
        var rng=net.minecraft.util.RandomSource.create(314159);
        for(boolean rage:new boolean[]{false,true}) {
            int previous=-1,run=0,triples=0;
            for(int n=0;n<60000;n++) {
                int next=choose(rng,rage,true,previous,run);
                run=next==previous?run+1:1;
                previous=next;
                if(run>3 || !rage && next==CUTS) throw new AssertionError("Invalid attack selection");
                if(run==3) triples|=1<<next;
                if(choose(rng,rage,false,previous,run)==SURPRISE) throw new AssertionError("Overlapping QTE");
            }
            if(triples!=(rage?127:63)) throw new AssertionError("Not all moves can repeat three times");
        }
        var targets=new java.util.HashSet<Vec3>();
        for(int i=0;i<FISTS;i++){
            var target=landing(Vec3.ZERO,new Vec3(0,.055,0),175,i);
            targets.add(target);
            if(target.horizontalDistance()>12 || i>0 && impact(i)<=impact(i-1))
                throw new AssertionError("Rain bounds");
            near(fist(Vec3.ZERO,target,0,i,impact(i)),target.add(0,.48,0));
        }
        if(targets.size()!=10 || GUIDE!=Malakor.DODGE_TICKS || cutPose(GUIDE)!=16 || cutPose(GUIDE+SLASH)!=16+SLASH)
            throw new AssertionError("Rain count or laser timing");
        var first=new Malakor.DodgeWindow(11,0);
        var second=new Malakor.DodgeWindow(12,0);
        first.accept(Malakor.WARNING,new ChannelPacket(11,0,1));
        first.accept(Malakor.WARNING+GUIDE-1,new ChannelPacket(11,1,1));
        second.accept(Malakor.WARNING,new ChannelPacket(12,0,1));
        second.accept(Malakor.WARNING+1,new ChannelPacket(11,1,1));
        second.accept(Malakor.WARNING+GUIDE,new ChannelPacket(12,1,1));
        if(!first.success() || second.success()) throw new AssertionError("Cut QTE deadline or player isolation");
        int resolved=0;
        Malakor.DodgeWindow trial=null;
        for(int tick=ALIGNMENT;tick<SERIES;tick++) {
            int frame=(tick-ALIGNMENT)%LASER_STEP;
            if(frame==0){
                trial=new Malakor.DodgeWindow(resolved,0);
                trial.accept(Malakor.WARNING,new ChannelPacket(resolved-1,0,3));
                trial.accept(Malakor.WARNING,new ChannelPacket(resolved,0,resolved==0?2:1));
                trial.accept(Malakor.WARNING+1,new ChannelPacket(resolved,1,1));
            }
            if(frame==Malakor.DODGE_TICKS && trial.success()!=(resolved++>0)) throw new AssertionError("Laser sequence");
        }
        if(resolved!=3) throw new AssertionError("Missing laser");
        for(int i=0;i<3;i++){
            Vec3 axis=direction(43,i);
            for(int t=GUIDE;t<=GUIDE+SLASH;t++){
                Vec3 at=cutCenter(Vec3.ZERO,43,i,t);
                if(!crosses(at.add(axis.scale(10)).subtract(at),axis)
                        || crosses(new Vec3(-axis.z,0,axis.x),axis)) throw new AssertionError("Laser hitbox");
            }
        }
        System.out.println("Malakor: random repeats, ten fists, miss-dodge-dodge sequence and sweeping cuts verified.");
    }

    private static void checkArena() {
        int columns=0;
        for(int x=-15;x<=15;x++) for(int z=-15;z<=15;z++){
            int r=x*x+z*z;
            if(r<169) {
                var floor=MalakorArena.block(x,-1,z);
                if(floor==null || floor==net.minecraft.world.level.block.Blocks.BARRIER)
                    throw new AssertionError("Missing stone floor");
                for(int y=0;y<14;y++) if(MalakorArena.block(x,y,z)!=null)
                    throw new AssertionError("Obstructed fight");
                if(MalakorArena.block(x,14,z)!=net.minecraft.world.level.block.Blocks.BARRIER)
                    throw new AssertionError("Visible ceiling");
            }
            if(r>=169 && r<=210) for(int y=0;y<=14;y++) if(MalakorArena.block(x,y,z)==null)
                throw new AssertionError("Hole in arena boundary");
            for(int y=10;y<=14;y++) if(MalakorArena.block(x,y,z)==net.minecraft.world.level.block.Blocks.EMERALD_BLOCK)
                columns++;
        }
        if(columns!=12) throw new AssertionError("Pillar count "+columns);
        for(float[] curve:new float[][]{MalakorMotion.BANK,MalakorMotion.DRIFT})
            if(curve[0]!=0 || curve[curve.length-1]!=0) throw new AssertionError("Banking does not settle");
        System.out.println("Malakor: circular arena, 12 pillars, flight curves and clear combat volume verified.");
    }

    private static void checkAmbush() {
        if(Malakor.IMPACT-Malakor.WARNING!=28 || Malakor.STAGGER!=36
                || MalakorMotion.sample(MalakorMotion.HOOK,28)!=1
                || MalakorMotion.sample(MalakorMotion.RECOIL,36)!=0)
            throw new AssertionError("Ambush timing");
        for(int pattern=0;pattern<16;pattern++) {
            int a=1+(pattern&3), b=1+(pattern>>2);
            for(int x=1;x<=4;x++) for(int y=1;y<=4;y++) {
                var trial=new Malakor.DodgeWindow(42,pattern);
                trial.accept(Malakor.WARNING-1,new ChannelPacket(42,0,a%4+1));
                trial.accept(Malakor.WARNING,new ChannelPacket(43,0,a%4+1));
                trial.accept(Malakor.WARNING,new ChannelPacket(42,1,b));
                trial.accept(Malakor.WARNING,new ChannelPacket(42,0,x));
                trial.accept(Malakor.WARNING+1,new ChannelPacket(42,0,a));
                if(trial.success()) throw new AssertionError("Replay");
                trial.accept(Malakor.IMPACT-1,new ChannelPacket(42,1,y));
                trial.accept(Malakor.IMPACT-1,new ChannelPacket(42,2,1));
                if(trial.success()!=(x==a && y==b)) throw new AssertionError("Dodge input");
            }
            var late=new Malakor.DodgeWindow(42,pattern);
            late.accept(Malakor.WARNING,new ChannelPacket(42,0,a));
            late.accept(Malakor.IMPACT,new ChannelPacket(42,1,b));
            if(late.success()) throw new AssertionError("Late answer");
        }
        near(Malakor.rear(Vec3.ZERO,0),new Vec3(0,.35,-2.65));
        near(Malakor.rear(Vec3.ZERO,90),new Vec3(2.65,.35,0));
        for(int x=-13;x<=13;x+=2) for(int z=-13;z<=13;z+=2) for(int yaw=0;yaw<360;yaw+=5) {
            if(x*x+z*z>169) continue;
            Vec3 exit=Malakor.rear(new Vec3(x,0,z),yaw);
            if(exit==null || exit.horizontalDistanceSqr()>11.85*11.85)
                throw new AssertionError("Out of bounds "+exit);
        }
        System.out.println("Malakor: 16 dodge patterns, wrong keys, deadlines, replays and rift bounds verified.");
    }
}
