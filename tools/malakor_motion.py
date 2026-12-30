import bpy
from pathlib import Path
action=bpy.data.actions.new("Malakor")
obj=bpy.data.objects.new("Rig",None)
obj.animation_data_create().action=action
def bake(name,points):
    f=action.fcurve_ensure_for_datablock(obj,"location",index=0)
    f.keyframe_points.clear()
    for x,y in points:
        k=f.keyframe_points.insert(x,y)
        k.interpolation="BEZIER"
        k.handle_left_type=k.handle_right_type="AUTO_CLAMPED"
    f.update()
    values=[str(round(f.evaluate(i),5))+"f" for i in range(points[-1][0]+1)]
    return "    public static final float[] "+name+"={"+",".join(values)+"};\n"
out="""package com.arcanegrimoires.magic;

// Blender 5.3 Bezier F-curves sampled at 20 Hz. Interpolate between ticks for rendering.
public final class MalakorMotion {
    private MalakorMotion() {}
    public static float sample(float[] data,double t) {
        t=Math.clamp(t,0,data.length-1);
        int i=(int)t;
        return data[i]+(float)(t-i)*(data[Math.min(i+1,data.length-1)]-data[i]);
    }
"""
for n,k in dict(
    # Double uppercut: suspended anticipation, contact at frame 28, follow through.
    # Tilt into each portal, carry momentum on exit, then settle with a small overshoot.
    BANK=[(0,0),(2,-.24),(5,.86),(8,1),(12,.9),(15,.58),(19,-.15),(24,0)],
    DRIFT=[(0,0),(3,-.14),(8,.92),(13,1),(17,.55),(21,-.08),(25,0)],
    # Gather, open the shoulders on the roar, hold, and recover.
    ROAR=[(0,0),(9,-.28),(13,-.22),(21,1),(27,.87),(34,.94),(42,.51),(48,0)],
    GUARD_LIFT=[(0,0),(10,-.13),(16,.42),(23,1),(34,.92),(48,0)],
    ECHO_STRIKE=[(0,0),(4,-.1),(7,.09),(12,1),(14,.92),(23,0)],
    COLLAPSE=[(0,0),(5,-.16),(12,.5),(21,.76),(32,1),(46,.93),(50,1)],
    FALL_HAND=[(0,0),(6,.025),(14,.37),(21,1),(24,.91),(29,1)],
    DISSOLVE=[(0,0),(29,0),(36,.14),(43,.7),(47,1),(50,1)],
    FINAL_SHOT=[(0,0),(8,1),(43,1),(50,0)],
    FURY=[(0,0),(6,.02),(16,.62),(27,1),(37,.95),(48,1)],
    REVEAL=[(0,0),(8,1),(33,1),(48,0)],
    CUT_CAST=[(0,0),(4,-.13),(11,.62),(15,1),(19,.82),(25,.41),(29,0)],
    CUT_SWING=[(0,0),(8,-.42),(15,-.72),(21,.89),(25,.46),(29,0)],
    CHORUS=[(0,0),(5,-.21),(11,.82),(18,1),(24,.71),(32,0)],
    FAN=[(0,0),(5,-.13),(14,1),(20,.82),(32,.91),(51,.71),(73,.84),(84,.32),(93,0)],
    SUMMON=[(0,0),(6,-.12),(18,1),(30,.87),(73,.83),(92,0)],
    HAMMER=[(0,0),(3,.042),(8,.33),(12,.85),(14,1)],
    ALIGN=[(0,0),(4,.11),(9,.52),(14,.91),(18,1)],
    DESCEND=[(0,1),(6,.88),(15,.13),(21,0)],
    DRIVE=[(0,0),(9,-.3),(22,.72),(32,-.45),(44,.32),(59,-.52),(78,.54),(92,-.42),(105,.29),(116,0)],
    NOD=[(0,0),(5,-.16),(12,.36),(17,-.19),(26,.07),(33,0)],
    WINDUP=[(0,0),(6,.41),(18,.96),(22,1),(26,.86),(32,.19),(38,0)],
    HOOK=[(0,0),(14,.08),(21,.19),(24,.31),(27,.89),(28,1),(35,1.06),(39,.77),(42,.2),(44,0)],
    RECOIL=[(0,0),(4,1),(9,.68),(14,.83),(25,.53),(36,0)],
    ORBIT=[(0,0),(2,.48),(4,1),(32,1),(40,1),(45,0)],
    LAUNCH=[(0,.17),(4,.22),(6,.37),(8,.91)],
    SIDESTEP=[(0,0),(2,.09),(5,.51),(8,.95),(9,1)],
    ASCEND=[(0,0),(5,.08),(19,.95),(24,1),(34,.83),(47,.27),(63,0)],
    DIVE=[(0,0),(3,.04),(12,.91),(17,1),(20,.96),(25,.36),(31,.02),(34,0)],
    GATE=[(0,0),(3,.88),(5,1),(8,.98),(12,.45),(15,0)],
    ARM=[(0,0),(4,-.08),(18,1),(24,.94),(31,.24),(35,-.07),(44,0)],
    CLOSE=[(0,0),(28,0),(34,.7),(39,1),(52,1),(68,0)],PAN=[(0,0),(50,0),(58,.38),(69,1)],TEAR=[(0,0),(72,0),(80,-.12),(95,.78),(106,1),(115,.86),(125,.9)],FOLD=[(0,1),(2,1),(4,.55),(6,0),(11,0),(14,.78),(16,1)],BREATH=[(0,-1),(14,.18),(23,1),(36,.42),(52,-1)],CAST=[(0,0),(5,-.12),(13,.93),(15,1),(18,.44),(23,.26),(32,0)],RIFT=[(0,0),(2,-.12),(6,.76),(10,-.76),(15,.06),(16,0)],PUNCH=[(0,0),(3,-.12),(6,.16),(10,1),(12,.9),(19,.08),(25,0)],STUN=[(0,0),(5,.6),(10,1),(14,.72),(20,.86),(32,.65),(76,.52),(92,0)],RISE=[(0,0),(3,.05),(11,1),(20,1)],SLAM=[(0,0),(1,.09),(2,.32),(4,1)]).items():
    out+=bake(n,k)
Path("src/main/java/com/arcanegrimoires/magic/MalakorMotion.java").write_text(out+"}\n")
print("Malakor curves baked",bpy.app.version)
