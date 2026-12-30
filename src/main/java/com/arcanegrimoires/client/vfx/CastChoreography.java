package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.FireSpells;
import com.arcanegrimoires.magic.Chronostasis;
import com.arcanegrimoires.magic.EdenGarden;
import com.arcanegrimoires.magic.MagmaLash;
import com.arcanegrimoires.magic.LeviathanBite;
import com.arcanegrimoires.magic.LeviathanDeluge;
import com.arcanegrimoires.magic.BlackHole;
import com.arcanegrimoires.magic.MeteorShower;
import com.arcanegrimoires.magic.PhoenixMantle;
import com.arcanegrimoires.magic.SolarPillar;
import com.arcanegrimoires.magic.Supernova;
import com.arcanegrimoires.magic.TimeSpells;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

final class CastChoreography {
    private record Joint(float pitch, float yaw, float roll) {
        Joint blend(Joint to, float t) {
            return new Joint(Mth.lerp(t, pitch, to.pitch), Mth.lerp(t, yaw, to.yaw), Mth.lerp(t, roll, to.roll));
        }

        void apply(ModelPart part, float sign, float weight) {
            part.xRot += pitch * weight;
            part.yRot += yaw * sign * weight;
            part.zRot += roll * sign * weight;
        }

        void steer(ModelPart part, float sign, float weight) {
            part.xRot = Mth.lerp(weight, part.xRot, pitch);
            part.yRot = Mth.lerp(weight, part.yRot, yaw * sign);
            part.zRot = Mth.lerp(weight, part.zRot, roll * sign);
        }
    }

    private record Frame(Joint torso, Joint lead, Joint support, Joint leadLeg, Joint supportLeg, Joint head) {
        Frame blend(Frame to, float t) {
            return new Frame(torso.blend(to.torso, t), lead.blend(to.lead, t), support.blend(to.support, t),
                    leadLeg.blend(to.leadLeg, t), supportLeg.blend(to.supportLeg, t), head.blend(to.head, t));
        }
    }

    private enum Root { FIXED, PLANTED, HOP, FLIP, SPIN, ROLL, SURF, STAMP, HOVER, MELT, FLIGHT, STEP, LASH, SOLAR, NOVA, ATOMIC }
    record Routine(Frame charge, Frame release, Frame finish, Root root) {}

    private static final Joint STILL = j(0, 0, 0);
    private static final Frame NEUTRAL = new Frame(STILL, STILL, STILL, STILL, STILL, STILL);

    // Joint order is torso, lead arm, support arm, lead leg, support leg and head.
    private static final Frame DUEL = new Frame(j(.16,-.30,.10), j(-.66,.35,-.20), j(-.88,-.45,.32),
            j(-.32,.13,.14), j(.36,-.12,-.13), j(-.08,.25,-.07));
    private static final Frame THRUST = new Frame(j(.38,.39,.09), j(-1.66,-.22,.04), j(.28,.43,.52),
            j(-.59,.15,.13), j(.48,-.13,-.15), j(-.21,-.25,-.06));
    private static final Frame RECOIL = new Frame(j(-.17,.09,-.08), j(-.72,.12,-.18), j(-.44,-.11,.26),
            j(.19,.10,.15), j(-.29,-.11,-.15), j(.13,-.08,.04));
    private static final Frame RUN = new Frame(j(.83,.12,.16), j(.72,.23,-.21), j(-1.36,-.18,.26),
            j(-1.06,.08,.15), j(.78,-.07,-.11), j(-.65,-.06,-.09));
    private static final Frame TUCK = new Frame(j(.64,-.08,.11), j(-1.27,-.20,-.42), j(-1.34,.22,.38),
            j(-1.28,.17,.22), j(-1.18,-.15,-.19), j(-.22,.08,-.08));
    private static final Frame LAND = new Frame(j(.59,.01,.03), j(.34,.13,-.51), j(.23,-.11,.52),
            j(-.62,.16,.18), j(.32,-.17,-.15), j(-.41,0,-.03));
    private static final Frame SURFER = new Frame(j(.25,.72,-.28), j(-.47,.23,-1.04), j(-.35,-.34,.98),
            j(-.49,.39,.37), j(-.16,-.28,-.38), j(-.10,-.53,.18));
    private static final Frame CROSS = new Frame(j(-.09,.09,-.10), j(-1.21,-.84,.38), j(-1.53,.84,-.40),
            j(-.34,.10,.18), j(.28,-.10,-.17), j(.08,-.06,.07));
    private static final Frame PALMS = new Frame(j(.17,-.04,.04), j(-1.74,-.08,-.49), j(-1.68,.11,.46),
            j(-.51,.14,.17), j(.39,-.12,-.15), j(-.18,.03,.03));
    private static final Frame RIFT_REACH = new Frame(j(0.12, -0.32, 0.02), j(-1.38, -0.5, -0.18), j(0.12, -0.18, -0.22), j(-0.12, 0.05, 0.06), j(0.14, -0.05, -0.06), j(0.06, -0.42, 0.0));
    private static final Frame RIFT_DRAW = new Frame(j(0.05, 0.12, 0.0), j(-0.55, 0.28, 0.1), j(0.05, -0.12, -0.28), j(-0.08, 0.04, 0.05), j(0.1, -0.04, -0.05), j(0.02, -0.15, 0.0));
    private static final Frame BLADE_RAISE = new Frame(j(-0.12, 0.0, 0.0), j(-3.05, 0.05, -0.12), j(-0.25, -0.1, -0.85), j(0.25, 0.05, 0.05), j(-0.35, -0.05, -0.05), j(-0.3, 0.0, 0.0));
    private static final Frame BLADE_SLASH = new Frame(j(0.35, 0.15, 0.0), j(-0.35, 0.25, 0.35), j(0.1, -0.1, -0.6), j(-0.2, 0.05, 0.05), j(0.15, -0.05, -0.05), j(0.22, 0.05, 0.0));
    private static final Frame BLADE_POINT = new Frame(j(0.05, 0.2, 0.0), j(-1.6, -0.05, 0.0), j(0.05, -0.2, -0.75), j(0.2, 0.05, 0.05), j(-0.25, -0.05, -0.05), j(-0.05, 0.1, 0.0));
    private static final Frame TEAR_READY = new Frame(j(-0.08, 0.28, 0.0), j(-2.55, 0.25, -0.32), j(-0.55, -0.15, -0.22), j(0.12, 0.05, 0.05), j(-0.18, -0.05, -0.05), j(-0.05, -0.15, 0.0));
    private static final Frame TEAR_CUT = new Frame(j(0.3, -0.36, 0.0), j(-0.72, -0.62, 0.0), j(0.42, 0.0, -0.38), j(-0.38, 0.05, 0.06), j(0.34, -0.05, -0.06), j(-0.12, 0.24, 0.0));
    private static final Frame GATE_JOIN = new Frame(j(0.1, 0.0, 0.0), j(-1.48, -0.36, 0.0), j(-1.48, 0.36, 0.0), j(-0.12, 0.05, 0.05), j(0.14, -0.05, -0.05), j(0.02, 0.0, 0.0));
    private static final Frame GATE_PART = new Frame(j(-0.1, 0.0, 0.0), j(-1.52, 0.88, 0.0), j(-1.52, -0.88, 0.0), j(-0.22, 0.08, 0.08), j(0.22, -0.08, -0.08), j(-0.06, 0.0, 0.0));
    private static final Frame LENS_RAISE = new Frame(j(0.12, 0.1, 0.0), j(-1.05, -0.45, 0.0), j(-0.95, 0.45, 0.0), j(-0.15, 0.05, 0.05), j(0.18, -0.05, -0.05), j(0.05, 0.0, 0.0));
    private static final Frame LENS_HOLD = new Frame(j(0.08, -0.16, 0.0), j(-1.62, -0.08, 0.0), j(-1.02, 0.62, 0.0), j(-0.36, 0.08, 0.06), j(0.32, -0.08, -0.06), j(-0.05, 0.1, 0.0));
    private static final Frame LIFT_LOW = new Frame(j(0.38, 0.0, 0.0), j(-0.42, 0.1, 0.16), j(-0.42, -0.1, -0.16), j(-0.3, 0.06, 0.08), j(0.1, -0.06, -0.08), j(-0.1, 0.0, 0.0));
    private static final Frame LIFT_HIGH = new Frame(j(-0.16, 0.0, 0.0), j(-2.45, 0.0, -0.42), j(-2.45, 0.0, 0.42), j(-0.08, 0.05, 0.08), j(0.12, -0.05, -0.08), j(-0.34, 0.0, 0.0));
    private static final Frame EXILE_POINT = new Frame(j(0.1, -0.26, 0.0), j(-1.6, -0.06, 0.0), j(0.3, 0.0, -0.3), j(-0.3, 0.05, 0.05), j(0.28, -0.05, -0.05), j(-0.05, 0.16, 0.0));
    private static final Frame EXILE_CLENCH = new Frame(j(-0.06, 0.26, 0.0), j(-1.02, -0.72, 0.0), j(-0.22, 0.0, -0.26), j(-0.1, 0.05, 0.05), j(0.14, -0.05, -0.05), j(0.1, -0.14, 0.0));
    private static final Frame ETHER_FOLD = new Frame(j(0.16, 0.0, 0.0), j(-0.98, -0.78, 0.0), j(-0.98, 0.78, 0.0), j(0.06, 0.03, 0.03), j(-0.06, -0.03, -0.03), j(0.34, 0.0, 0.0));
    private static final Frame ETHER_OPEN = new Frame(j(-0.18, 0.0, 0.0), j(-0.25, 0.0, 1.12), j(-0.25, 0.0, -1.12), j(0.16, 0.05, 0.06), j(0.3, -0.05, -0.06), j(-0.34, 0.0, 0.0));
    private static final Frame WHIRL = new Frame(j(.09,-.79,-.15), j(-.94,.44,-1.31), j(.16,-.39,1.23),
            j(-.39,.21,.38), j(.41,-.25,-.32), j(-.08,.44,.10));
    private static final Frame PRAYER = new Frame(j(-.24,.03,0), j(-1.39,-.76,.34), j(-1.39,.76,-.34),
            j(.20,.14,.12), j(.23,-.14,-.12), j(.39,0,0));
    private static final Frame SOW = new Frame(j(.57,-.11,.055), j(-.79,-.12,-.24), j(-.54,.25,.42),
            j(-.35,.13,.07), j(.29,-.13,-.10), j(.27,.07,-.01));
    private static final Frame SKY = new Frame(j(-.28,-.04,.03), j(-2.45,-.25,-.38), j(-2.65,.20,.49),
            j(-.30,.11,.19), j(.32,-.12,-.17), j(-.49,.03,.01));
    private static final Frame FLOAT = new Frame(j(-.17,.04,.02), j(-.53,.04,-1.41), j(-.62,-.03,1.38),
            j(-.17,.14,.16), j(.21,-.15,-.17), j(-.18,0,-.02));
    private static final Frame STAMP = new Frame(j(.52,.19,-.10), j(-.66,.13,-.59), j(.50,-.39,.41),
            j(-1.36,.18,.26), j(.21,-.11,-.19), j(-.14,-.14,.12));
    private static final Frame SLAM = new Frame(j(.73,-.06,.09), j(-1.34,.06,-.34), j(-1.18,-.12,.38),
            j(.32,.13,.20), j(-.41,-.18,-.24), j(-.36,.08,-.08));
    private static final Frame SNAP = new Frame(j(-.12,.43,-.14), j(-1.27,-.32,-.42), j(.32,-.49,.57),
            j(-.23,.15,.39), j(.24,-.09,-.23), j(-.12,-.32,.11));
    private static final float ANCHOR_DROP_TICKS = 2.1F;
    private static final Frame BITE_PREP = new Frame(j(.12,-.19,.025), j(-.83,.19,-.18), j(.35,-.22,.18),
            j(-.18,.05,.05), j(.17,-.06,-.04), j(-.08,.12,0));
    private static final Frame BITE_THRUST = new Frame(j(.48,.17,.035), j(-1.65,-.12,.04), j(.83,-.17,.36),
            j(-.47,.09,.04), j(.32,-.08,-.05), j(-.25,-.10,0));
    private static final Frame DELUGE_RISE = new Frame(j(-.16,.10,.07), j(-2.78,-.12,-.19), j(-.40,.19,.82),
            j(.15,.07,.05), j(.35,-.18,-.14), j(-.25,-.05,-.04));
    private static final Frame DELUGE_HOLD = new Frame(j(-.12,.08,.025), j(-2.98,-.09,-.12), j(-.23,.22,.53),
            j(.12,.08,.07), j(.29,-.18,-.11), j(-.20,-.05,-.02));
    private static final Frame DELUGE_RELEASE = new Frame(j(.22,-.07,-.04), j(-1.44,.12,-.39), j(-.36,-.15,.46),
            j(-.18,.05,.10), j(.22,-.10,-.13), j(-.08,.06,0));
    private static final Frame VORTEX_DRAW = new Frame(j(-.08,-.26,.06), j(-1.34,.52,-.25), j(-1.13,-.32,.45),
            j(-.16,.08,.06), j(.14,-.08,-.08), j(.12,.13,0));
    private static final Frame VORTEX_RELEASE = new Frame(j(.32,.20,.04), j(-1.85,-.05,-.12), j(-.63,.18,.64),
            j(-.33,.12,.10), j(.29,-.08,-.09), j(-.17,-.12,0));
    private static final Frame ANCHOR_READY = new Frame(j(-.06,.10,.02), j(-1.73,-.10,-.22),
            STILL, STILL, STILL, j(-.10,0,0));
    private static final Frame ANCHOR_DROP = new Frame(j(.26,-.09,-.025), j(.26,-.06,-.10),
            STILL, STILL, STILL, j(.10,.02,0));
    private static final Frame TAKEOFF = new Frame(j(.29,.04,-.03), j(-.22,.14,.58), j(.06,-.15,-.55),
            j(.14,.02,-.06), j(.22,-.02,.05), j(-.14,0,0));
    private static final Frame JET_FLIGHT = new Frame(j(.35,.02,-.015), j(.27,.09,.71), j(.38,-.10,-.65),
            j(.37,.02,-.05), j(.48,-.04,.09), j(-.23,0,.02));
    private static final Frame WALL_WINDUP = new Frame(j(.08,-.29,.06), j(-.48,.22,.45), j(-.56,-.21,-.55),
            j(.27,-.12,.12), j(-.04,.04,-.10), j(-.06,.20,-.02));
    private static final Frame WALL_LIFT = new Frame(j(-.13,.33,.19), j(.27,.11,.79), j(-.64,-.16,-.84),
            j(-1.87,-.12,.23), j(.12,.04,-.08), j(.13,-.26,-.08));
    private static final Frame WALL_PLANT = new Frame(j(.22,.12,.07), j(-1.53,.01,.22), j(.34,-.18,-.74),
            j(-.08,.01,.035), j(.15,-.04,-.10), j(-.05,-.07,-.03));
    private static final Frame LASH_WINDUP = new Frame(j(-.14,-.56,.17), j(-2.52,-.24,.50), j(-.48,.13,-.45),
            j(.21,-.18,.17), j(-.31,.16,-.13), j(.08,.40,-.06));
    private static final Frame LASH_CRACK = new Frame(j(.27,.41,-.10), j(-1.18,-.31,.07), j(.24,-.19,-.59),
            j(-.35,.18,.10), j(.42,-.15,-.12), j(-.12,-.31,.07));
    private static final Frame LASH_FOLLOW = new Frame(j(.32,.49,-.13), j(-.56,-.60,.16), j(.31,-.12,-.47),
            j(-.27,.14,.10), j(.29,-.13,-.08), j(-.08,-.33,.06));
    private static final float LASH_WINDUP_TICKS = 4;
    private static final Frame SOLAR_GATHER = new Frame(j(-.11,.04,.03), j(-2.26,-.17,.47),
            j(-2.18,.16,-.40), STILL, STILL, j(-.14,.01,0));
    private static final Frame SOLAR_BREATHE = new Frame(j(-.18,-.035,0), j(-2.47,-.09,.55),
            j(-2.39,.12,-.51), STILL, STILL, j(-.22,.04,.035));
    private static final Frame SOLAR_RELEASE = new Frame(j(.29,.01,0), j(-1.17,-.06,.23),
            j(-1.22,.08,-.22), j(-.21,0,.06), j(.19,0,-.07), j(-.085,0,0));
    private static final Frame NOVA_LIFT = new Frame(j(-.14,.07,-.08), j(-2.94,-.13,.35), j(-2.88,.14,-.40),
            j(-.26,.16,.21), j(.34,-.18,-.18), j(-.22,0,.07));
    private static final Frame NOVA_PEAK = new Frame(j(-.20,.045,-.03), j(-3.04,.07,.29), j(-2.98,-.08,-.30),
            j(-.35,.21,.21), j(.26,-.22,-.24), j(-.31,0,.025));
    private static final Frame NOVA_THROW = new Frame(j(.48,-.06,.10), j(-1.44,.20,.45), j(-1.37,-.32,-.45),
            j(-.42,.07,.26), j(.47,-.15,-.26), j(-.03,.075,-.05));

    // The lead arm starts across the body and opens the horizon with a single level cut.
    private static final Frame HORIZON_DRAW = new Frame(j(.10,.62,.04), j(-1.18,-1.12,.10), j(-.30,.30,-.38),
            j(-.30,.20,.10), j(.34,-.14,-.10), j(-.04,-.52,0));
    private static final Frame HORIZON_CUT = new Frame(j(.16,-.64,-.04), j(-1.42,.98,.12), j(.46,-.22,-.52),
            j(-.42,-.10,.12), j(.44,.10,-.12), j(-.08,.55,0));
    private static final Frame HORIZON_REST = new Frame(j(.10,-.48,-.03), j(-.72,1.04,.42), j(.32,-.16,-.40),
            j(-.28,-.08,.10), j(.30,.08,-.10), j(-.04,.40,0));
    private static final Frame CINDER_GATHER = new Frame(j(.13,-.34,.05), j(-.98,.30,.28), j(-1.16,.62,-.30),
            j(.24,-.06,.10), j(-.30,.08,-.10), j(.10,.28,-.02));
    private static final Frame CINDER_COCK = new Frame(j(-.02,-.42,.05), j(-1.02,.44,.44), j(-.78,.34,-.42),
            j(.20,-.05,.10), j(-.34,.08,-.10), j(.02,.36,-.03));
    private static final Frame CINDER_FLICK = new Frame(j(.24,.34,-.05), j(-1.64,-.16,.05), j(.24,-.10,-.52),
            j(.34,-.06,.09), j(-.46,.10,-.10), j(-.14,-.28,.03));
    private static final Frame SLAG_CALL = new Frame(j(-.20,.05,-.04), j(-2.72,-.18,.34), j(-2.58,.16,-.40),
            j(-.22,.05,.13), j(.24,-.05,-.13), j(-.30,0,.02));
    private static final Frame SLAG_RIGHT = new Frame(j(.24,.36,-.06), j(-1.18,-.30,.12), j(-2.36,.22,-.52),
            j(-.26,.05,.13), j(.30,-.05,-.13), j(-.12,-.26,.02));
    private static final Frame SLAG_LEFT = new Frame(j(.24,-.36,.06), j(-2.36,-.22,.52), j(-1.18,.30,-.12),
            j(.30,.05,.13), j(-.26,-.05,-.13), j(-.12,.26,-.02));
    private static final Frame PHOENIX_CRADLE = new Frame(j(.42,.02,0), j(-.86,-.62,.10), j(-.86,.62,-.10),
            j(-.34,.08,.12), j(.30,-.08,-.12), j(.34,0,0));
    private static final Frame PHOENIX_CALL = new Frame(j(-.26,.02,0), j(-2.62,-.10,.62), j(-2.62,.10,-.62),
            j(-.12,.08,.14), j(.16,-.08,-.14), j(-.56,0,0));
    private static final Frame PHOENIX_BRACE = new Frame(j(.36,0,0), j(.52,.16,.48), j(.52,-.16,-.48),
            j(-.44,.08,.15), j(.42,-.08,-.15), j(-.18,0,0));
    private static final Frame PHOENIX_UNFURL = new Frame(j(-.32,0,0), j(-.36,.10,1.62), j(-.36,-.10,-1.62),
            j(.20,.06,.16), j(-.12,-.06,-.16), j(-.24,0,0));
    private static final int PHOENIX_POSE_TICKS = PhoenixMantle.TRANSFORM_TICKS + 22;

    private CastChoreography() {}

    private static Joint j(double pitch, double yaw, double roll) {
        return new Joint((float) pitch, (float) yaw, (float) roll);
    }

    static Routine routine(SpellVisual visual) {
        return switch (visual.shape()) {
            case SOMERSAULT, SEISMIC -> new Routine(LAND, TUCK, LAND, Root.FLIP);
            case ELECTRIC_BLINK, SWORD_STEP, REWIND -> new Routine(DUEL, RUN, TUCK, Root.HOP);
            case SURF_WAVE, ICE_BRIDGE -> new Routine(LAND, SURFER, FLOAT, Root.SURF);
            case GRAVITY_FLIGHT -> new Routine(LIFT_LOW, LIFT_HIGH, FLOAT, Root.FIXED);
            case FIRE_WALL -> new Routine(WALL_WINDUP, WALL_LIFT, WALL_PLANT, Root.STEP);
            case EXCALIBUR -> new Routine(HORIZON_DRAW, HORIZON_CUT, HORIZON_REST, Root.PLANTED);
            case MAGMA_WHIP -> new Routine(LASH_WINDUP, LASH_CRACK, LASH_FOLLOW, Root.LASH);
            case STALAGMITES, ROOTS -> new Routine(STAMP, SLAM, PALMS, Root.STAMP);
            case ICE_MIRROR -> new Routine(DUEL, CROSS, PALMS, Root.PLANTED);
            case ELECTRIC_CAGE -> new Routine(WHIRL, CROSS, FLOAT, Root.SPIN);
            case ORBITAL_ROCKS, INVERSION, PLUNGE, ITEM_ORBIT, PLANET, LENS -> new Routine(NEUTRAL, NEUTRAL, NEUTRAL, Root.FIXED); // OrbitView, RiseView, PlungeView, WellView, ImbueView and CollapseView have their own animations.
            case ORBITAL_BOLT -> new Routine(SKY, SLAM, THRUST, Root.STAMP);
            case SUN_BEAM -> new Routine(SOLAR_GATHER, SOLAR_RELEASE, NEUTRAL, Root.SOLAR);
            case SUPERNOVA -> new Routine(NOVA_LIFT, NOVA_THROW, NEUTRAL, Root.NOVA);
            case BIG_BANG -> new Routine(WHIRL, FLOAT, SKY, Root.HOVER);
            case ASTRO_CLOCK -> new Routine(PRAYER, FLOAT, NEUTRAL, Root.FIXED);
            case TIME_CLOCK -> new Routine(FLOAT, PRAYER, NEUTRAL, Root.FIXED);
            case TIME_HEAL -> new Routine(PRAYER, SKY, PALMS, Root.PLANTED);
            case PRECOGNITION -> new Routine(PRAYER, PALMS, NEUTRAL, Root.FIXED);
            case WATER_DRAGON -> new Routine(BITE_PREP, BITE_THRUST, NEUTRAL, Root.FIXED);
            case INVERTED_SEA -> new Routine(DELUGE_RISE, DELUGE_HOLD, DELUGE_RELEASE, Root.FIXED);
            case ABYSSAL_VORTEX -> new Routine(VORTEX_DRAW, VORTEX_RELEASE, NEUTRAL, Root.FIXED);
            case TEMPORAL_LOOP -> new Routine(ANCHOR_READY, ANCHOR_DROP, NEUTRAL, Root.FIXED);
            case SINGULARITY -> new Routine(BLADE_RAISE, BLADE_SLASH, BLADE_POINT, Root.ATOMIC);
            case SPACE_ORB -> new Routine(TEAR_READY, TEAR_CUT, NEUTRAL, Root.PLANTED);
            case PORTALS -> new Routine(GATE_JOIN, GATE_PART, NEUTRAL, Root.PLANTED);
            case DEFLECTION -> new Routine(LENS_RAISE, LENS_HOLD, LENS_HOLD, Root.PLANTED);
            case COORDINATE_CUBE -> new Routine(LIFT_LOW, LIFT_HIGH, LIFT_HIGH, Root.PLANTED);
            case BANISH -> new Routine(EXILE_POINT, EXILE_CLENCH, NEUTRAL, Root.PLANTED);
            case CONSTELLATION -> new Routine(ETHER_FOLD, ETHER_OPEN, NEUTRAL, Root.HOVER);
            case ROCKET -> new Routine(TAKEOFF, JET_FLIGHT, NEUTRAL, Root.FLIGHT);
            case FIRE_BOLTS -> new Routine(CINDER_GATHER, CINDER_FLICK, NEUTRAL, Root.PLANTED);
            case METEORS -> new Routine(SLAG_CALL, SLAG_RIGHT, NEUTRAL, Root.FIXED);
            case PHOENIX -> new Routine(PHOENIX_CRADLE, PHOENIX_CALL, NEUTRAL, Root.FIXED);
            case REPULSION, PLASMA -> new Routine(TUCK, WHIRL, THRUST, Root.SPIN);
            case DRILL -> new Routine(RUN, TUCK, THRUST, Root.ROLL);
            case SHADOW_MERGE -> new Routine(CROSS, TUCK, RUN, Root.MELT);
            default -> switch (visual.motion()) {
                case STRIKE -> new Routine(DUEL, THRUST, RECOIL, Root.PLANTED);
                case DASH -> new Routine(TUCK, RUN, LAND, Root.HOP);
                case GUARD -> new Routine(DUEL, PALMS, CROSS, Root.PLANTED);
                case SWEEP -> new Routine(WHIRL, THRUST, DUEL, Root.PLANTED);
                case SALVO -> new Routine(CROSS, PALMS, THRUST, Root.HOP);
                case AURA -> new Routine(PRAYER, CROSS, FLOAT, Root.HOVER);
                case HEAVY -> new Routine(SKY, SLAM, LAND, Root.STAMP);
                case ULTIMATE -> new Routine(PRAYER, SKY, WHIRL, Root.HOVER);
                case STOMP -> new Routine(STAMP, SLAM, LAND, Root.STAMP);
                case SPIN -> new Routine(RECOIL, WHIRL, SURFER, Root.SPIN);
                case SURF -> new Routine(LAND, SURFER, PALMS, Root.SURF);
                case SNAP -> new Routine(CROSS, SNAP, RECOIL, Root.PLANTED);
                case RISE -> new Routine(TUCK, SKY, FLOAT, Root.HOVER);
                case DIVE -> new Routine(LAND, RUN, TUCK, Root.ROLL);
            };
        };
    }

    private static Frame frame(ArcaneScene.CastView cast, float time) {
        Routine routine = cast.routine;
        if (cast.visual.shape() == SpellVisual.Shape.ABYSSAL_VORTEX) {
            if (time < 3) { return NEUTRAL.blend(routine.charge, ProceduralPlayerPose.outCubic(time / 3)); }
            if (time < 7) { return routine.charge.blend(routine.release, ProceduralPlayerPose.outCubic((time - 3) / 4)); }
            return routine.release.blend(NEUTRAL, ProceduralPlayerPose.inOutSine((time - 7) / 8));
        }
        if (cast.visual.shape() == SpellVisual.Shape.EXCALIBUR && time < 2) {
            return NEUTRAL.blend(routine.charge, ProceduralPlayerPose.outCubic(time / 2));
        }
        if (cast.deluge != null) {
            if (time < LeviathanDeluge.DESCENT_TICKS) {
                float breath = .6F + .4F * Mth.sin(time * .14F);
                return NEUTRAL.blend(routine.charge.blend(routine.release, breath), ProceduralPlayerPose.inOutSine(time / 13));
            }
            float elapsed = time - LeviathanDeluge.DESCENT_TICKS;
            if (elapsed < 4) { return routine.release.blend(routine.finish, ProceduralPlayerPose.outCubic(elapsed / 4)); }
            return routine.finish.blend(NEUTRAL, ProceduralPlayerPose.inOutSine((elapsed - 4) / 11));
        }
        if (cast.visual.shape() == SpellVisual.Shape.WATER_DRAGON) {
            if (time < 1.25F) { return NEUTRAL.blend(routine.charge, ProceduralPlayerPose.outCubic(time / 1.25F)); }
            if (time < LeviathanBite.WINDUP) {
                return routine.charge.blend(routine.release,
                        ProceduralPlayerPose.outCubic((time - 1.25F) / (LeviathanBite.WINDUP - 1.25F)));
            }
            return routine.release.blend(routine.finish,
                    ProceduralPlayerPose.inOutSine((time - 5) / (LeviathanBite.GESTURE_TICKS - 5)));
        }
        if (cast.visual.shape() == SpellVisual.Shape.SINGULARITY) { return atomicPose(time); }
        if (cast.visual.shape() == SpellVisual.Shape.BIG_BANG) {
            float release = BlackHole.IGNITE - 3;
            if (time < 9) { return NEUTRAL.blend(SKY, ProceduralPlayerPose.inOutSine(time / 9)); }
            if (time < release) { return SKY.blend(PRAYER, .08F + .08F * Mth.sin(time * .21F)); }
            if (time < release + 5) { return SKY.blend(PALMS, ProceduralPlayerPose.outCubic((time - release) / 5)); }
            if (time < release + 16) { return PALMS; }
            return PALMS.blend(NEUTRAL, ProceduralPlayerPose.inOutSine((time - release - 16) / 12));
        }
        if (cast.visual.shape() == SpellVisual.Shape.ASTRO_CLOCK) {
            if (time < 8) return NEUTRAL.blend(PRAYER,ProceduralPlayerPose.inOutSine(time/8));
            if(time<14)return PRAYER;
            if(time<22)return PRAYER.blend(FLOAT,ProceduralPlayerPose.outCubic((time-14)/8));
            if (time < Chronostasis.DEPLOY_TICKS)
                return FLOAT;
            return FLOAT.blend(NEUTRAL,ProceduralPlayerPose.inOutSine((time-Chronostasis.DEPLOY_TICKS)/8));
        }
        if (cast.visual.shape() == SpellVisual.Shape.WORLD_TREE) {
            float bend = ProceduralPlayerPose.inOutSine(time / 10)
                    * (1 - ProceduralPlayerPose.inOutSine((time - 12) / 15));
            float lift = ProceduralPlayerPose.inOutSine((time - 21) / 30);
            float weight = ProceduralPlayerPose.inOutSine(time / 6)
                    * (1 - ProceduralPlayerPose.inOutSine((time - EdenGarden.GROWTH_PLANE_END) / 21));
            return NEUTRAL.blend(PRAYER.blend(SOW, bend).blend(SKY, lift), weight);
        }
        if (cast.visual.shape() == SpellVisual.Shape.TEMPORAL_LOOP) {
            if (time < ANCHOR_DROP_TICKS) {
                float drop = Mth.clamp(time / ANCHOR_DROP_TICKS, 0, 1);
                return routine.charge.blend(routine.release, drop * drop);
            }
            return routine.release.blend(NEUTRAL,
                    ProceduralPlayerPose.inOutSine((time - ANCHOR_DROP_TICKS) / (cast.visual.duration() - ANCHOR_DROP_TICKS)));
        }
        if(cast.visual.shape()==SpellVisual.Shape.TIME_CLOCK){
            if(time<TimeSpells.ACCELERATION_LIFT_TICKS)
                return NEUTRAL.blend(FLOAT,ProceduralPlayerPose.inOutSine(time/TimeSpells.ACCELERATION_LIFT_TICKS));
            if(time<TimeSpells.ACCELERATION_ABSORB_TICK)
                return FLOAT.blend(PRAYER,ProceduralPlayerPose.inOutSine((time-TimeSpells.ACCELERATION_LIFT_TICKS)/
                        (TimeSpells.ACCELERATION_ABSORB_TICK-TimeSpells.ACCELERATION_LIFT_TICKS)));
            return PRAYER.blend(NEUTRAL,ProceduralPlayerPose.inOutSine((time-TimeSpells.ACCELERATION_ABSORB_TICK)/
                    (TimeSpells.ACCELERATION_ANIMATION_TICKS-TimeSpells.ACCELERATION_ABSORB_TICK)));
        }
        if (routine.root == Root.FLIGHT) {
            return routine.charge.blend(routine.release, ProceduralPlayerPose.outCubic(time / 4));
        }
        if (routine.root == Root.STEP) { return wallPose(time); }
        if (routine.root == Root.SOLAR) { return solarPose(time); }
        if (routine.root == Root.NOVA) { return novaPose(time); }
        if (routine.root == Root.LASH) {
            if (time < LASH_WINDUP_TICKS) {
                return NEUTRAL.blend(routine.charge, ProceduralPlayerPose.inOutSine(time / LASH_WINDUP_TICKS));
            }
            if (time < MagmaLash.CRACK_TICKS) {
                float whip = (time - LASH_WINDUP_TICKS) / (MagmaLash.CRACK_TICKS - LASH_WINDUP_TICKS);
                return routine.charge.blend(routine.release, whip * whip);
            }
            float elapsed = time - MagmaLash.CRACK_TICKS;
            if (elapsed < 3) { return routine.release.blend(routine.finish, ProceduralPlayerPose.outCubic(elapsed / 3)); }
            return routine.finish.blend(NEUTRAL, ProceduralPlayerPose.inOutSine((elapsed - 3) / 8));
        }
        if (cast.visual.shape() == SpellVisual.Shape.FIRE_BOLTS) { return sparkPose(time); }
        if (cast.visual.shape() == SpellVisual.Shape.METEORS) { return slagPose(cast, time); }
        if (cast.visual.shape() == SpellVisual.Shape.PHOENIX) { return phoenixPose(time); }
        float charge = cast.visual.charge();
        float released = time - (cast.visual.shape() == SpellVisual.Shape.EXCALIBUR ? 2 : charge);
        float finish = routine.root == Root.HOVER ? 15 : 10;
        if (released < 0) { return NEUTRAL.blend(routine.charge, ProceduralPlayerPose.inOutSine(time / charge)); }
        if (released < 5) { return routine.charge.blend(routine.release, ProceduralPlayerPose.outCubic(released / 5)); }
        if (released < finish) {
            return routine.release.blend(routine.finish, ProceduralPlayerPose.inOutSine((released - 5) / (finish - 5)));
        }
        return routine.finish.blend(NEUTRAL, ProceduralPlayerPose.inOutSine((released - finish) / (tail(cast) - finish)));
    }

    private static Frame wallPose(float time) {
        if (time < 1.25F) { return NEUTRAL.blend(WALL_WINDUP, ProceduralPlayerPose.inOutSine(time / 1.25F)); }
        if (time < 3.75F) {
            return WALL_WINDUP.blend(WALL_LIFT, ProceduralPlayerPose.outCubic((time - 1.25F) / 2.5F));
        }
        if (time < FireSpells.WALL_KICK_TICKS) {
            float falling = (time - 3.75F) / (FireSpells.WALL_KICK_TICKS - 3.75F);
            return WALL_LIFT.blend(WALL_PLANT, falling * falling);
        }
        return WALL_PLANT.blend(NEUTRAL, ProceduralPlayerPose.inOutSine((time - 10) / 11));
    }

    private static Frame atomicPose(float time) {
        if (time < 7.0F) {
            return NEUTRAL.blend(RIFT_REACH, ProceduralPlayerPose.inOutSine(time / 7.0F));
        } else if (time < 12.0F) {
            return RIFT_REACH;
        } else if (time < 18.0F) {
            return RIFT_REACH.blend(RIFT_DRAW, ProceduralPlayerPose.outCubic((time - 12.0F) / 6.0F));
        } else if (time < 26.0F) {
            return RIFT_DRAW;
        } else if (time < 36.0F) {
            return RIFT_DRAW.blend(BLADE_RAISE, ProceduralPlayerPose.inOutSine((time - 26.0F) / 10.0F));
        } else if (time < 62.0F) {
            return BLADE_RAISE.blend(FLOAT, 0.06F + 0.06F * Mth.sin(time * 0.18F));
        } else if (time < 67.0F) {
            return BLADE_RAISE.blend(BLADE_SLASH, ProceduralPlayerPose.outCubic((time - 62.0F) / 5.0F));
        } else if (time < 74.0F) {
            return BLADE_SLASH;
        } else if (time < 82.0F) {
            return BLADE_SLASH.blend(BLADE_POINT, ProceduralPlayerPose.inOutSine((time - 74.0F) / 8.0F));
        } else {
            return time < 120.0F ? BLADE_POINT : BLADE_POINT.blend(NEUTRAL, ProceduralPlayerPose.inOutSine((time - 114.0F - 6.0F) / 20.0F));
        }
    }

    /** One flick of the wrist for each cinder. */
    private static Frame sparkPose(float time) {
        float shots = time - IncendiarySpark.CHARGE_TICKS + 1;
        if (shots < 0) {
            Frame gathered = CINDER_GATHER.blend(CINDER_COCK, ProceduralPlayerPose.inOutSine((time - 2) / 2));
            return NEUTRAL.blend(gathered, ProceduralPlayerPose.outCubic(time / 2.5F));
        }
        int last = 2 * FireSpells.SPARK_INTERVAL;
        if (shots < last) {
            float beat = shots % FireSpells.SPARK_INTERVAL;
            float flick = beat < 1 ? beat * beat : 1 - .62F * ProceduralPlayerPose.inOutSine((beat - 1) / (FireSpells.SPARK_INTERVAL - 1));
            float from = shots < FireSpells.SPARK_INTERVAL ? 0 : .38F;
            return CINDER_COCK.blend(CINDER_FLICK, beat < 1 ? Mth.lerp(flick, from, 1) : flick);
        }
        float end = shots - last;
        if (end < 1) { return CINDER_COCK.blend(CINDER_FLICK, Mth.lerp(end * end, .38F, 1)); }
        return CINDER_FLICK.blend(NEUTRAL, ProceduralPlayerPose.inOutSine((end - 4) / 12));
    }

    /** The caster conducts the rain: arms alternate, one swing per piece of slag. */
    private static Frame slagPose(ArcaneScene.CastView cast, float time) {
        float beat = time / MeteorShower.INTERVAL;
        int shot = (int) beat;
        Frame target = shot == 0 ? SLAG_CALL : shot % 2 == 1 ? SLAG_RIGHT : SLAG_LEFT;
        Frame before = shot < 2 ? SLAG_CALL : shot % 2 == 1 ? SLAG_LEFT : SLAG_RIGHT;
        Frame swing = before.blend(target, ProceduralPlayerPose.outCubic((beat - shot) * 1.9F));
        float release = ArcaneScene.meteorRelease(cast, time - (float) Math.floor(time));
        float hold = ProceduralPlayerPose.outCubic(time / 5) * (release < 0 ? 1 : 1 - ProceduralPlayerPose.inOutSine(release / 10));
        return NEUTRAL.blend(swing, hold);
    }

    /** Cradle the ash, lift the bird, brace for its dive and open out with the wings. */
    private static Frame phoenixPose(float time) {
        float rise = PhoenixMantle.RISE_TICKS, contact = PhoenixMantle.TRANSFORM_TICKS;
        if (time < 5) { return NEUTRAL.blend(PHOENIX_CRADLE, ProceduralPlayerPose.outCubic(time / 5)); }
        if (time < rise) { return PHOENIX_CRADLE.blend(PHOENIX_CALL, ProceduralPlayerPose.inOutSine((time - 5) / (rise - 7))); }
        if (time < contact) { return PHOENIX_CALL.blend(PHOENIX_BRACE, ProceduralPlayerPose.inOutSine((time - rise - 3) / 8)); }
        if (time < contact + 7) { return PHOENIX_BRACE.blend(PHOENIX_UNFURL, ProceduralPlayerPose.outCubic((time - contact) / 5)); }
        return PHOENIX_UNFURL.blend(NEUTRAL, ProceduralPlayerPose.inOutSine((time - contact - 8) / 14));
    }

    static float wallLegPitch(float time) { return wallPose(time).leadLeg.pitch; }
    static float lashArmPitch(ArcaneScene.CastView cast, float time) { return frame(cast, time).lead.pitch; }

    private static Frame solarPose(float time) {
        float charge = SolarPillar.CHARGE_TICKS;
        if (time < charge) {
            float breathing = .5F + .5F * Mth.sin(time * .082F);
            Frame raised = SOLAR_GATHER.blend(SOLAR_BREATHE, breathing);
            return NEUTRAL.blend(raised, ProceduralPlayerPose.inOutSine(time / 12));
        }
        float release = time - charge;
        if (release < 4) {
            var raised = SOLAR_GATHER.blend(SOLAR_BREATHE, .5F + .5F * Mth.sin(charge * .082F));
            return raised.blend(SOLAR_RELEASE, ProceduralPlayerPose.outCubic(release / 4));
        }
        return SOLAR_RELEASE.blend(NEUTRAL, ProceduralPlayerPose.inOutSine((release - 4) / 13));
    }

    private static Frame novaPose(float time) {
        if (time < Supernova.CHARGE) {
            float breathe = .54F + .31F * Mth.sin(time * .093F) + .15F * Mth.sin(time * .171F);
            return NEUTRAL.blend(NOVA_LIFT.blend(NOVA_PEAK, breathe), ProceduralPlayerPose.inOutSine(time / 13));
        }
        float release = time - Supernova.CHARGE;
        if (release < 4) { return NOVA_PEAK.blend(NOVA_THROW, ProceduralPlayerPose.outCubic(release / 4)); }
        return NOVA_THROW.blend(NEUTRAL, ProceduralPlayerPose.inOutSine((release - 4) / 12));
    }

    private static int tail(ArcaneScene.CastView cast) { return cast.routine.root == Root.HOVER ? 31 : 23; }

    static boolean active(ArcaneScene.CastView cast, float time, float partial) {
        if (cast.visual.shape() == SpellVisual.Shape.SURF_WAVE || cast.visual.shape() == SpellVisual.Shape.ORBITAL_ROCKS
                || cast.visual.shape() == SpellVisual.Shape.INVERSION || cast.visual.shape() == SpellVisual.Shape.PLUNGE
                || cast.visual.shape() == SpellVisual.Shape.ITEM_ORBIT || cast.visual.shape() == SpellVisual.Shape.PLANET) { return false; }
        if (cast.visual.shape() == SpellVisual.Shape.ASTRO_CLOCK) { return time < Chronostasis.DEPLOY_TICKS+8; }
        if (cast.visual.shape() == SpellVisual.Shape.SINGULARITY) { return time < 142; }
        if (cast.visual.shape() == SpellVisual.Shape.ABYSSAL_VORTEX) { return time < 15; }
        if (cast.deluge != null) { return time < LeviathanDeluge.DESCENT_TICKS + 15; }
        if (cast.visual.shape() == SpellVisual.Shape.WATER_DRAGON) { return time < LeviathanBite.GESTURE_TICKS; }
        if (cast.visual.shape() == SpellVisual.Shape.TEMPORAL_LOOP) { return time < cast.visual.duration(); }
        if (cast.visual.shape() == SpellVisual.Shape.TIME_CLOCK) { return time < TimeSpells.ACCELERATION_ANIMATION_TICKS; }
        if (cast.visual.shape() == SpellVisual.Shape.HAMMER) { return time < cast.visual.charge() + 23; }
        if (cast.lash != null) { return time < cast.visual.duration(); }
        if (cast.visual.shape() == SpellVisual.Shape.PHOENIX) { return time < PHOENIX_POSE_TICKS; }
        if (cast.visual.shape() == SpellVisual.Shape.METEORS) {
            return time < MeteorShower.CHANNEL_TICKS + 10 && ArcaneScene.meteorRelease(cast, partial) < 10;
        }
        if (cast.solar != null) { return time < SolarPillar.CHARGE_TICKS + 17; }
        if (cast.nova != null) { return time < Supernova.CHARGE + 16; }
        return cast.boost == null ? time < cast.visual.charge() + tail(cast)
                : time < cast.visual.duration() && flightBlend(cast, time, partial) > .02F;
    }

    private static float flightBlend(ArcaneScene.CastView cast, float time, float partial) {
        return cast.boost.power(partial) * ProceduralPlayerPose.outCubic((time + .28F) / 1.8F);
    }

    static void paint(HumanoidModel<?> model, ArcaneScene.CastView cast, float time, boolean leftHanded,
                      float walking, boolean airborne, float partial) {
        Frame f = frame(cast, time);
        float direction = leftHanded ? -1 : 1;
        if(cast.visual.shape()==SpellVisual.Shape.ASTRO_CLOCK){
            float blend=ProceduralPlayerPose.inOutSine(time/5)*(1-ProceduralPlayerPose.inOutSine((time-Chronostasis.DEPLOY_TICKS)/8));
            f.torso.steer(model.body,direction,blend);f.head.steer(model.head,direction,blend);
            f.lead.steer(leftHanded?model.leftArm:model.rightArm,direction,blend);
            f.support.steer(leftHanded?model.rightArm:model.leftArm,direction,blend);
            f.leadLeg.steer(leftHanded?model.leftLeg:model.rightLeg,direction,blend);
            f.supportLeg.steer(leftHanded?model.rightLeg:model.leftLeg,direction,blend);
            return;
        }
        if (cast.deluge != null) {
            float blend = ProceduralPlayerPose.outCubic(time / 8) * (1 - ProceduralPlayerPose.inOutSine((time - LeviathanDeluge.DESCENT_TICKS - 4) / 11));
            f.torso.apply(model.body, direction, blend);
            f.head.apply(model.head, direction, blend);
            f.lead.steer(leftHanded ? model.leftArm : model.rightArm, direction, blend);
            f.support.steer(leftHanded ? model.rightArm : model.leftArm, direction, blend);
            f.leadLeg.steer(leftHanded ? model.leftLeg : model.rightLeg, direction, blend);
            f.supportLeg.steer(leftHanded ? model.rightLeg : model.leftLeg, direction, blend);
            return;
        }
        if (cast.boost != null) {
            float blend = Math.min(1, flightBlend(cast, time, partial) * 1.24F);
            f.torso.steer(model.body, direction, blend);
            f.head.apply(model.head, direction, blend);
            f.lead.steer(leftHanded ? model.leftArm : model.rightArm, direction, blend);
            f.support.steer(leftHanded ? model.rightArm : model.leftArm, direction, blend);
            f.leadLeg.steer(leftHanded ? model.leftLeg : model.rightLeg, direction, blend);
            f.supportLeg.steer(leftHanded ? model.rightLeg : model.leftLeg, direction, blend);
            return;
        }
        if (cast.wall != null) {
            float lock = ProceduralPlayerPose.outCubic(time / 1.1F)
                    * (1 - ProceduralPlayerPose.inOutSine((time - 12) / 9));
            f.torso.steer(model.body, 1, lock);
            f.head.apply(model.head, 1, lock);
            f.lead.steer(model.rightArm, 1, lock);
            f.support.steer(model.leftArm, 1, lock);
            f.leadLeg.steer(model.rightLeg, 1, lock);
            f.supportLeg.steer(model.leftLeg, 1, lock);
            return;
        }
        if (cast.lash != null) {
            float lock = ProceduralPlayerPose.outCubic(time / 1.5F)
                    * (1 - ProceduralPlayerPose.inOutSine((time - 10) / 8));
            f.torso.apply(model.body, 1, lock);
            f.head.apply(model.head, 1, lock);
            f.lead.steer(model.rightArm, 1, lock);
            f.support.steer(model.leftArm, 1, lock * .7F);
            f.leadLeg.apply(model.rightLeg, 1, lock * (1 - walking * .8F));
            f.supportLeg.apply(model.leftLeg, 1, lock * (1 - walking * .8F));
            return;
        }
        if (cast.solar != null || cast.nova != null) {
            float blend = ProceduralPlayerPose.outCubic(time / 5)
                    * (1 - ProceduralPlayerPose.inOutSine((time - cast.visual.charge() - 10) / 7));
            f.torso.apply(model.body, direction, blend * (1 - walking * .45F));
            f.head.apply(model.head, direction, blend);
            f.lead.steer(leftHanded ? model.leftArm : model.rightArm, direction, blend);
            f.support.steer(leftHanded ? model.rightArm : model.leftArm, direction, blend);
            f.leadLeg.apply(leftHanded ? model.leftLeg : model.rightLeg, direction, blend * (1 - walking));
            f.supportLeg.apply(leftHanded ? model.rightLeg : model.leftLeg, direction, blend * (1 - walking));
            return;
        }
        float weight = .83F + cast.cue.slot() * .025F;
        float legs = weight * (1 - walking * (cast.routine.root == Root.PLANTED ? .78F : .54F)) * (airborne ? .84F : 1);
        f.torso.apply(model.body, direction, weight * (1 - walking * .22F));
        f.head.apply(model.head, direction, weight);
        f.lead.apply(leftHanded ? model.leftArm : model.rightArm, direction, weight);
        f.support.apply(leftHanded ? model.rightArm : model.leftArm, direction, weight);
        f.leadLeg.apply(leftHanded ? model.leftLeg : model.rightLeg, direction, legs);
        f.supportLeg.apply(leftHanded ? model.rightLeg : model.leftLeg, direction, legs);
    }

    static void root(PoseStack stack, ArcaneScene.CastView cast, float time, float yaw, float partial) {
        float released = time - cast.visual.charge();
        float turn = ProceduralPlayerPose.inOutSine(released / 16);
        float lift = Mth.sin(Mth.PI * Mth.clamp((released + 2) / 23, 0, 1));
        float intake = ProceduralPlayerPose.inOutSine(time / Math.max(1, cast.visual.charge()));
        switch (cast.routine.root) {
            case FIXED -> { }
            case ATOMIC -> stack.translate(0, AtomicView.lift(time), 0);
            case FLIP -> {
                stack.translate(0, .85 + .43 * lift, 0);
                stack.mulPose(Axis.XP.rotationDegrees(360 * turn));
                stack.translate(0, -.85, 0);
            }
            case SPIN -> stack.mulPose(Axis.YP.rotationDegrees(360 * turn));
            case ROLL -> {
                stack.translate(0, .74 + .20 * lift, 0);
                stack.mulPose(Axis.ZP.rotationDegrees(360 * turn));
                stack.translate(0, -.74, 0);
            }
            case HOVER -> {
                float hold = intake * (1 - ProceduralPlayerPose.inOutSine((released - 12) / 19));
                stack.translate(0, hold * (.36 + .048 * Mth.sin(time * .25F)), 0);
                stack.mulPose(Axis.ZP.rotationDegrees(hold * Mth.sin(time * .17F) * 3.4F));
            }
            case HOP -> stack.translate(0, .24 * lift, .11 * lift);
            case SURF -> stack.mulPose(Axis.ZP.rotationDegrees(-11 * lift));
            case FLIGHT -> {
                var flight = cast.boost.direction(partial);
                float blend = flightBlend(cast, time, partial);
                if (flight.horizontalDistanceSqr() > .015) {
                    float bearing = (float) Math.toDegrees(Math.atan2(-flight.x, flight.z));
                    stack.mulPose(Axis.YP.rotationDegrees(Mth.wrapDegrees(yaw - bearing) * blend));
                }
                stack.translate(0, .79, 0);
                stack.mulPose(Axis.XP.rotationDegrees(-blend * (float) Mth.clamp(23 - flight.y * 18, 5, 38)));
                stack.translate(0, -.79, 0);
            }
            case STAMP -> {
                float down = ProceduralPlayerPose.outCubic((released - 1) / 4);
                float settle = 1 - ProceduralPlayerPose.inOutSine((released - 5) / 15);
                stack.translate(0, (.21 * intake * (1 - down) - .095 * down) * settle, 0);
                stack.mulPose(Axis.XP.rotationDegrees(8 * down * settle));
            }
            case STEP -> {
                float weight = ProceduralPlayerPose.outCubic(time / 1.5F)
                        * (1 - ProceduralPlayerPose.inOutSine((time - 10) / 11));
                var facing = cast.cue.facing();
                if (facing.horizontalDistanceSqr() > .015) {
                    float bearing = (float) Math.toDegrees(Math.atan2(-facing.x, facing.z));
                    stack.mulPose(Axis.YP.rotationDegrees(Mth.wrapDegrees(yaw - bearing) * weight));
                }
                float liftStep = .054F * Mth.sin(Mth.PI * Mth.clamp(time / FireSpells.WALL_KICK_TICKS, 0, 1));
                float plant = ProceduralPlayerPose.outCubic((time - 4.6F) / 2.4F) * weight;
                stack.translate(0, liftStep - .020F * plant, -.059F * plant);
            }
            case MELT -> stack.scale(1 + .04F * lift, 1 - .88F * lift, 1 + .04F * lift);
            case PLANTED, LASH -> {
                float recoil = Mth.sin(Mth.PI * Mth.clamp((released - 2) / 11, 0, 1));
                stack.mulPose(Axis.XP.rotationDegrees(-3.5F * recoil));
            }
        }
    }

    static void firstPerson(PoseStack stack, ArcaneScene.CastView cast, float time, boolean leading, boolean right, float partial) {
        if (cast.visual.shape() == SpellVisual.Shape.TEMPORAL_LOOP && !leading) { return; }
        Frame pose = frame(cast, time);
        Joint arm = (cast.wall == null && cast.lash == null ? leading : right) ? pose.lead : pose.support;
        if (cast.solar != null || cast.nova != null) {
            float lift = -arm.pitch / (cast.nova == null ? 2.45F : 2.85F);
            int side = right ? 1 : -1;
            stack.translate(-side * .20F * lift, (cast.nova == null ? .56F : .71F) * lift, -.47F * lift);
            stack.mulPose(Axis.XP.rotation(-.23F * lift));
            stack.mulPose(Axis.ZP.rotation(side * .28F * lift));
            return;
        }
        float mix = cast.boost == null ? 1 : flightBlend(cast, time, partial);
        float sign = (right ? 1 : -1) * mix;
        if (cast.lash != null && right) {
            float reach = ProceduralPlayerPose.outCubic(time / 3)
                    * (1 - ProceduralPlayerPose.inOutSine((time - 9) / 8));
            stack.translate(-.20F * reach, .15F * reach, 0);
        }
        stack.translate(sign * arm.yaw * .16F, -arm.pitch * .10F * mix, arm.pitch * .18F * mix);
        stack.mulPose(Axis.XP.rotation(arm.pitch * .34F * mix));
        stack.mulPose(Axis.YP.rotation(sign * arm.yaw * .54F));
        stack.mulPose(Axis.ZP.rotation(sign * arm.roll * .42F));
    }
}

