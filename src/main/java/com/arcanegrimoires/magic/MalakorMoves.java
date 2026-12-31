package com.arcanegrimoires.magic;

import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import static com.arcanegrimoires.magic.Malakor.*;

/** Timelines and coordinates shared by the server hit tests and the client telegraphs. */
public final class MalakorMoves {
    private MalakorMoves(){}
    public static final int PATTERN=3, SURPRISE=4, RAIN=5, CUTS=6, FURY=7, COPIES=8, DESCENT=9, ECHO=10, DEFEAT=11;
    public static final int COLOSSAL_X=12;
    public static final int HEALTH=1100, DEATH_TICKS=50;
    static boolean sealRoll(int roll){return roll<100;}
    static boolean gauntletRoll(int roll){return roll<45;}
    static float scale(int players){return 1f+.10f*Math.max(0,players-1);}
    static float rescale(float health,float oldMax,float newMax){return health/oldMax*newMax;}
    public static float damage(float base,boolean frenzy){return base*1.35f*(frenzy?1.25f:1f);}
    public static int seriesTicks(int count){return ALIGNMENT+count*LASER_STEP;}

    // One bit per station, consumed on launch. Fallen echoes never transfer a turn.
    static final class Volley {
        private int pending;
        int shooter=-1;
        void begin(int living){ pending=living; shooter=-1; }
        void prune(int living){ pending&=living; }
        int left(){ return Integer.bitCount(pending); }
        int launch(){
            if(pending==0) return shooter=-1;
            shooter=Integer.numberOfTrailingZeros(pending);
            pending&=pending-1;
            return shooter;
        }
    }

    public static Vec3 echoOffset(Vec3 goal,int side,double time){
        float f=MalakorMotion.sample(MalakorMotion.ECHO_STRIKE,time);
        Vec3 rest=new Vec3(side*1.68,3.78,.26);
        return goal.add(0,1,0).subtract(rest).scale(f).add(side*1.5*f*(1-f),2*f*(1-f),0);
    }
    public static final int FISTS=10, INTERVAL=6, FALL=14, GUIDE=DODGE_TICKS, SLASH=9;
    // Stretch only the windup of the original 16-tick animation.
    public static double cutPose(double t){return t<GUIDE?t*16/GUIDE:16+t-GUIDE;}
    public static final int ALIGNMENT=18, LASER_STEP=DODGE_TICKS+9, SERIES=ALIGNMENT+3*LASER_STEP;

    static int choose(RandomSource rng,boolean frenzy,boolean nodes,int previous,int repeats) {
        int chosen;
        do chosen=rng.nextInt(frenzy?7:6);
        while((chosen==previous && repeats>=3) || (chosen==SURPRISE && !nodes));
        return chosen;
    }
    public static final int GIANT_WARNING=19;
    public static final double GIANT_RADIUS=3.05;
    public static int rainCount(boolean giant){return giant?24:FISTS;}
    public static int rainImpact(boolean giant,int i){return giant?30+26*(i/8):impact(i);}
    // Two rows flanking a continuous 3.1-block lane. Shift it between volleys.
    static Vec3 giantOffset(int seed,int i){
        double lane=(i/8-1)*1.8;
        return new Vec3((i%4-1.5)*5.3,.055,lane+((i&4)==0?-4.6:4.6)).yRot(seed*.001f);
    }
    public static Vec3 rainTarget(Malakor m,int i){
        return m.frenzy()?m.center().add(giantOffset(m.seed(),i)):landing(m.center(),m.mark(),m.seed(),i);
    }
    public static Vec3 rainHand(Malakor m,Vec3 boss,Vec3 target,int i,double tick){
        if(!m.frenzy()) return fist(boss,target,m.heading(),i,tick);
        double age=tick-rainImpact(true,i);
        double f=MalakorMotion.sample(MalakorMotion.HAMMER,age+FALL);
        return target.add(0,.68+(1-f)*(10.3+.45*(i%3)),0);
    }
    public static int impact(int i){return 32+i*INTERVAL;}
    public static Vec3 landing(Vec3 center, Vec3 target, int seed, int i){
        if(i==0) return target;
        double angle=seed*.001+i*2.399963;
        double radius=i%3==0?4.7:(i%3==1?10:7.8);
        return center.add(radius*Math.cos(angle),.055,radius*Math.sin(angle));
    }
    public static Vec3 fist(Vec3 boss,Vec3 target,float heading,int i,double tick) {
        double arc=(i-4.5)*.285;
        Vec3 from=boss.add(new Vec3(6.5*Math.sin(arc),4.6+3.9*Math.cos(arc),-1.7)
                .yRot(-heading*net.minecraft.util.Mth.DEG_TO_RAD));
        double f=MalakorMotion.sample(MalakorMotion.HAMMER,tick-impact(i)+FALL);
        return from.lerp(target.add(0,.48,0),f).add(0,Math.sin(f*Math.PI)*2,0);
    }
    public static Vec3 station(Vec3 center,int index) {
        double angle=index*Math.TAU/3;
        return center.add(Math.cos(angle)*8,.35,Math.sin(angle)*8);
    }
    public static Vec3 direction(int seed,int i) {
        double a=seed*.001+Math.PI*i/3;
        return new Vec3(Math.cos(a),0,Math.sin(a));
    }
    public static Vec3 cutCenter(Vec3 center,int seed,int i,double t){
        Vec3 axis=direction(seed,i);
        return center.add(new Vec3(-axis.z,0,axis.x).scale(6*Malakor.ease((t-GUIDE)/SLASH)-3));
    }
    public static boolean crosses(Vec3 relative,Vec3 axis){
        return Math.abs(relative.x*axis.z-relative.z*axis.x)<.84 && Math.abs(relative.dot(axis))<=12.7;
    }
}
