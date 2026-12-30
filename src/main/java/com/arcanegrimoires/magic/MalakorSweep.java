package com.arcanegrimoires.magic;

import net.minecraft.world.phys.Vec3;
import static com.arcanegrimoires.magic.MalakorMotion.sample;

/** Barrido Colosal en X. Local arena coordinates, shared by the rig and swept collision. */
public final class MalakorSweep {
    private MalakorSweep() {}
    public static final int CHARGE=20, EDGE=CHARGE+18, BACK=EDGE+4, RETURN=BACK+18, END=RETURN+12;
    static final int COOLDOWN=14*20;

    static boolean eligible(boolean frenzy,int now,int readyAt,int roll){
        return frenzy && now>=readyAt && roll<18;
    }

    public static float scale(double t){
        return 1+3*extension(t);
    }

    public static float extension(double t){
        return sample(GROW,t)*(1-sample(REST,t-RETURN));
    }

    public static float raise(double t){ return sample(RAISE,t); }

    public static float yaw(int side,double t){
        return (float)(side*Math.PI*(sample(TURN,t-EDGE+3)-.25)*extension(t));
    }

    public static Vec3 path(int side,double t,Vec3 rest){
        Vec3 corner=new Vec3(side*7.65,2.05,-7.65);
        if(t<CHARGE) {
            double f=sample(SPREAD,t);
            return rest.lerp(corner,f).add(0,1.35*Math.sin(Math.PI*f),0);
        }
        if(t>=RETURN) return corner.lerp(rest,sample(REST,t-RETURN));
        double f=t<BACK?sample(CROSS,t-CHARGE):1-sample(CROSS,t-BACK);
        return corner.lerp(new Vec3(-corner.x,corner.y,-corner.z),f);
    }

    // Blender 5.3 Bezier curves sampled at 20 Hz, interpolated at render time.
    private static final float[] GROW={0.0f,0.00064f,0.00512f,0.01728f,0.04096f,0.08f,0.13808f,0.21344f,0.30176f,0.39872f,0.5f,0.60128f,0.69824f,0.78656f,0.86192f,0.92f,0.95904f,0.98272f,0.99488f,0.99936f,1.0f};
    private static final float[] SPREAD={0.0f,0.011468f,0.043594f,0.092963f,0.156159f,0.229767f,0.31037f,0.394554f,0.478903f,0.56f,0.634986f,0.703223f,0.764628f,0.819118f,0.866612f,0.907025f,0.940275f,0.966281f,0.984959f,0.996226f,1.0f};
    private static final float[] CROSS={0.0f,0.009396f,0.035891f,0.076939f,0.13f,0.192637f,0.26285f,0.338744f,0.418425f,0.5f,0.581575f,0.661256f,0.73715f,0.807363f,0.87f,0.923061f,0.964109f,0.990604f,1.0f};
    private static final float[] TURN={0.0f,0.028f,0.104f,0.216f,0.352f,0.5f,0.648f,0.784f,0.896f,0.972f,1.0f};
    private static final float[] REST={0.0f,0.019676f,0.074074f,0.15625f,0.259259f,0.376157f,0.5f,0.623843f,0.740741f,0.84375f,0.925926f,0.980324f,1.0f};
    private static final float[] RAISE={0.0f,-0.01875f,-0.06f,-0.10125f,-0.12f,-0.095244f,-0.026327f,0.078721f,0.211871f,0.365093f,0.53036f,0.699641f,0.864907f,1.018129f,1.151279f,1.256327f,1.325243f,1.35f,1.347037f,1.326296f,1.27f,1.13664f,0.93432f,0.71968f,0.54936f,0.48f,0.481677f,0.486906f,0.495985f,0.509211f,0.526882f,0.549294f,0.576746f,0.609534f,0.647956f,0.692309f,0.742892f,0.8f,0.862621f,0.924499f,0.978066f,1.015755f,1.03f,0.986296f,0.877037f,0.735f,0.592963f,0.483704f,0.44f,0.441968f,0.447407f,0.455625f,0.465926f,0.477616f,0.49f,0.502384f,0.514074f,0.524375f,0.532593f,0.538032f,0.54f,0.529375f,0.5f,0.455625f,0.4f,0.336875f,0.27f,0.203125f,0.14f,0.084375f,0.04f,0.010625f,0.0f};
}
