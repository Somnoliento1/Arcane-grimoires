package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.magic.FireSpells;
import com.arcanegrimoires.magic.Chronostasis;
import com.arcanegrimoires.magic.EdenGarden;
import com.arcanegrimoires.magic.MagmaLash;
import com.arcanegrimoires.magic.LeviathanBite;
import com.arcanegrimoires.magic.LeviathanDeluge;
import com.arcanegrimoires.magic.AbyssalVortex;
import com.arcanegrimoires.magic.AtomicCollapse;
import com.arcanegrimoires.magic.BlackHole;
import com.arcanegrimoires.magic.PhoenixMantle;
import com.arcanegrimoires.magic.SolarPillar;
import com.arcanegrimoires.magic.StoneHammer;
import com.arcanegrimoires.magic.Supernova;
import com.arcanegrimoires.magic.TimeSpells;
import com.arcanegrimoires.magic.BubblePrison;
import java.util.HashMap;
import java.util.Map;

public record SpellVisual(int element, Shape shape, Motion motion, int duration, int accent, int charge) {
    enum Motion { STRIKE, DASH, GUARD, SWEEP, SALVO, AURA, HEAVY, ULTIMATE, STOMP, SPIN, SURF, SNAP, RISE, DIVE }
    enum Shape {
        FIRE_BOLTS, ROCKET, FIRE_WALL, MAGMA_WHIP, METEORS, PHOENIX, SUN_BEAM, SUPERNOVA,
        WIND_SLASH, REPULSION, SOMERSAULT, TORNADO, WIND_BLADES, PRESSURE_RINGS, DRILL, HURRICANE,
        STALAGMITES, ROCK_THROW, SEISMIC, GRANITE, STONE_PRISON, GOLEM, HAMMER, FISSURE,
        PRESSURE_JET, SURF_WAVE, WATER_SHIELD, WATER_PRISON, WATER_DRAGON, MIST, ABYSSAL_VORTEX, INVERTED_SEA,
        CHAIN_LIGHTNING, ELECTRIC_BLINK, ELECTRIC_CAGE, THUNDER_SPEARS, ELECTRIC_GRID, THUNDER_BODY, ORBITAL_BOLT, PLASMA,
        THORNS, VINE, PETALS, BARK_ROSES, SPORES, ROOTS, BRANCH_WOLF, WORLD_TREE,
        ICICLE, ICE_MIRROR, FREEZE_NOVA, BLIZZARD, ICE_BRIDGE, ICE_CROWN, ICE_PRISM, AURORA,
        DAGGER, SWORD_STEP, SHIELDS, GUILLOTINE, SWORD_RAIN, WEAPON_HALO, EXCALIBUR, SWORD_FOREST,
        DARK_SLASH, SHADOW_MERGE, TENTACLES, CHAINS, BLACK_HOLE, CLONE, DARK_RIFT, ECLIPSE,
        SPACE_ORB, PORTALS, DEFLECTION, COORDINATE_CUBE, BANISH, CONSTELLATION, SINGULARITY, BIG_BANG,
        AGE_RAY, REWIND, TIME_CLOCK, STASIS, TIME_HEAL, PRECOGNITION, TEMPORAL_LOOP, ASTRO_CLOCK,
        WEIGHT_PALM, GRAVITY_FLIGHT, ORBITAL_ROCKS, INVERSION, GRAVITY_DOME, ITEM_ORBIT, PLANET, LENS
    }

    private static final Map<String, SpellVisual[]> CATALOG = new HashMap<>();
    private static final int[] ACCENTS = {0xFFCA57, 0xE5FFEB, 0xE9B762, 0xACFFFF, 0xFFF3F6, 0xF7CF79,
            0xF3FFFF, 0xFFDC91, 0xBC68FF, 0x83CFFF, 0xFFF3C3, 0xFDB1FF};
    private static final Motion[][] MOTIONS = {
            {Motion.STRIKE, Motion.DASH, Motion.STOMP, Motion.SWEEP, Motion.SALVO, Motion.RISE, Motion.HEAVY, Motion.ULTIMATE},
            {Motion.SWEEP, Motion.SPIN, Motion.DIVE, Motion.RISE, Motion.SALVO, Motion.GUARD, Motion.DIVE, Motion.ULTIMATE},
            {Motion.STOMP, Motion.HEAVY, Motion.DIVE, Motion.GUARD, Motion.STRIKE, Motion.RISE, Motion.HEAVY, Motion.STOMP},
            {Motion.STRIKE, Motion.SURF, Motion.GUARD, Motion.RISE, Motion.SWEEP, Motion.AURA, Motion.HEAVY, Motion.ULTIMATE},
            {Motion.SNAP, Motion.DASH, Motion.GUARD, Motion.SALVO, Motion.STOMP, Motion.RISE, Motion.SNAP, Motion.SPIN},
            {Motion.SALVO, Motion.STRIKE, Motion.GUARD, Motion.AURA, Motion.SWEEP, Motion.STOMP, Motion.HEAVY, Motion.RISE},
            {Motion.STRIKE, Motion.GUARD, Motion.STOMP, Motion.SPIN, Motion.SURF, Motion.RISE, Motion.HEAVY, Motion.ULTIMATE},
            {Motion.SNAP, Motion.DASH, Motion.GUARD, Motion.HEAVY, Motion.SALVO, Motion.AURA, Motion.SWEEP, Motion.STOMP},
            {Motion.SWEEP, Motion.DIVE, Motion.GUARD, Motion.STOMP, Motion.HEAVY, Motion.AURA, Motion.STRIKE, Motion.ULTIMATE},
            {Motion.STRIKE, Motion.SWEEP, Motion.GUARD, Motion.RISE, Motion.SNAP, Motion.DASH, Motion.HEAVY, Motion.ULTIMATE},
            {Motion.STRIKE, Motion.DASH, Motion.SPIN, Motion.SNAP, Motion.RISE, Motion.DIVE, Motion.SWEEP, Motion.ULTIMATE},
            {Motion.STOMP, Motion.SURF, Motion.GUARD, Motion.RISE, Motion.HEAVY, Motion.SPIN, Motion.SALVO, Motion.ULTIMATE}
    };
    private static final int[][] DURATIONS = {
            {IncendiarySpark.DURATION,ThermalBoost.DURATION,FireSpells.WALL_TICKS + FireSpells.WALL_START_TICKS + EmberWall.CRUMBLE_TICKS,MagmaLashView.DURATION,65,40,
                    SolarPillar.DURATION,Supernova.CHARGE + 16}, {19,26,28,83,38,100,32,com.arcanegrimoires.magic.VoidTempest.DURATION},
            {39,28,45,84,105,100,StoneHammer.FULL+StoneHammer.FALL+30,85}, {24,53,97,BubblePrison.END,LeviathanBite.GESTURE_TICKS,105,AbyssalVortex.DURATION,LeviathanDeluge.DURATION},
            {20,22,100,35,63,145,43,98}, {19,31,70,100,100,93,100,EdenGarden.INVOCATION + 8},
            {23,95,88,com.arcanegrimoires.magic.Blizzard.TICKS,com.arcanegrimoires.magic.FrostSculpture.ACTIVE_TICKS,com.arcanegrimoires.magic.IceCrown.TICKS,com.arcanegrimoires.magic.GlacialSarcophagus.IMPACT,com.arcanegrimoires.magic.IceAge.DURATION}, {20,25,60,44,40,60,40,60},
            {18,65,85,66,60,120,34,170}, {40,300,125,120,96,240,AtomicCollapse.DURATION,BlackHole.DURATION},
            {20,32,TimeSpells.ACCELERATION_ANIMATION_TICKS,117,54,240,10,Chronostasis.DEPLOY_TICKS+Chronostasis.DURATION}, {24,260,145,82,134,135,59,103}
    };

    static {
        Shape[] shapes = Shape.values();
        for (int element = 0; element < Grimoires.ALL.size(); element++) {
            SpellVisual[] techniques = new SpellVisual[8];
            for (int slot = 0; slot < techniques.length; slot++) {
                Shape shape = shapes[element * 8 + slot];
                int charge = switch (shape) {
                    case FIRE_BOLTS -> IncendiarySpark.CHARGE_TICKS;
                    case FIRE_WALL -> FireSpells.WALL_KICK_TICKS;
                    case MAGMA_WHIP -> MagmaLash.CRACK_TICKS;
                    case WATER_DRAGON -> LeviathanBite.WINDUP;
                    case WATER_PRISON -> BubblePrison.LAUNCH;
                    case BARK_ROSES -> 6;
                    case ROOTS -> 4;
                    case PRESSURE_JET, EXCALIBUR -> 0;
                    case INVERTED_SEA -> LeviathanDeluge.DESCENT_TICKS;
                    case ABYSSAL_VORTEX -> AbyssalVortex.OPEN_TICKS;
                    case PHOENIX -> PhoenixMantle.RISE_TICKS;
                    case SUN_BEAM -> SolarPillar.CHARGE_TICKS;
                    case SUPERNOVA -> Supernova.CHARGE;
                    case TEMPORAL_LOOP -> 0;
                    case TIME_CLOCK -> TimeSpells.ACCELERATION_LIFT_TICKS;
                    case ASTRO_CLOCK -> Chronostasis.DEPLOY_TICKS;
                    case BLIZZARD -> 6;
                    case ICE_BRIDGE -> 4;
                    case SPACE_ORB -> 2;
                    case SINGULARITY -> AtomicCollapse.BLAST;
                    case BIG_BANG -> BlackHole.IGNITE;
                    case WORLD_TREE -> EdenGarden.INVOCATION;
                    default -> slot == 7 ? 8 : slot >= 4 ? 6 : 4;
                };
                techniques[slot] = new SpellVisual(element, shape, MOTIONS[element][slot], DURATIONS[element][slot], ACCENTS[element], charge);
            }
            CATALOG.put(Grimoires.ALL.get(element).id, techniques);
        }
    }

    public static SpellVisual get(AbstractGrimoire book, int slot) { return CATALOG.get(book.id)[slot]; }
}
