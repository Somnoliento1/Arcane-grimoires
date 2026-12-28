package com.arcanegrimoires.magic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class MechanicsChecks {
    private MechanicsChecks() {}

    public static void verify() {
        verifySteel();
        check(HallucinogenicSpores.DURATION == 120 && HallucinogenicSpores.MOB_INTERVAL == 10
                        && HallucinogenicSpores.PLAYER_TICKS == 80,
                "Spore field duration, mob refresh interval and player exposure");
        check(HallucinogenicSpores.inside(Vec3.ZERO, new Vec3(8,0,0))
                        && !HallucinogenicSpores.inside(Vec3.ZERO, new Vec3(8,.1,0))
                        && !HallucinogenicSpores.inside(Vec3.ZERO, new Vec3(0,0,8.01)),
                "Eight-block spore radius includes the boundary but excludes box corners");
        int[] rootPulses = java.util.stream.IntStream.rangeClosed(0, 120)
                .filter(StranglingRoots::drainPulse).toArray();
        check(java.util.Arrays.equals(rootPulses, new int[]{15,30,45,60,75,90,105})
                        && StranglingRoots.DURATION == 105 && StranglingRoots.WEAKNESS_TICKS == 60,
                "Seven root pulses, then three seconds of weakness");
        check(StranglingRoots.RANGE == 9 && StranglingRoots.arrival(9) + 6 < rootPulses[0]
                        && StranglingRoots.DAMAGE == 3 && StranglingRoots.healing(3) == 2.25F
                        && StranglingRoots.healing(1) == .75F && StranglingRoots.healing(0) == 0,
                "Roots finish wrapping before damage and only heal for health actually drained");
        check(BubblePrison.REACH==23&&BubblePrison.LAUNCH==8&&BubblePrison.FIRST_HEAD==78
                        &&BubblePrison.SECOND_HEAD==118&&BubblePrison.END==158,
                "Bubble prison launch and three exact stage durations");
        int main=0,headOne=0,headTwo=0;
        for(int tick=1;tick<=BubblePrison.END;tick++)if(BubblePrison.drainPulse(tick)){
            if(tick<=BubblePrison.FIRST_HEAD)main++;else if(tick<=BubblePrison.SECOND_HEAD)headOne++;else headTwo++;
        }
        check(main*BubblePrison.DPS/2==10.5F&&headOne*BubblePrison.DPS/2==6&&headTwo*BubblePrison.DPS/2==6,
                "Exact magic drain of 10.5, 6 and 6 across the three capsules");
        check(BubblePrison.rise(8)==0&&BubblePrison.rise(24)==2.2&&BubblePrison.phase(77)==1
                        &&BubblePrison.phase(78)==2&&BubblePrison.phase(118)==3&&BubblePrison.phase(158)==4,
                "Lift is 2.2 blocks; movement resumes at first head phase");
        check(Chronostasis.SYNCHRONY_TICKS == 90 && TimeSpells.SYNCHRONY_RANGE == 18
                        && TimeSpells.SYNCHRONY_COOLDOWN_TICKS == 500 && TimeSpells.REWIND_SLOT == 1,
                "Tactical rewind has an independent 25-second timer, eighteen-block aim and ninety-tick exemption");
        check(Chronostasis.synchronyEnd(0) == 90 && Chronostasis.synchronyEnd(50) == 140
                        && Chronostasis.synchronyEnd(110) == 200 && Chronostasis.synchronyEnd(199) == 200,
                "Synchronization ends at 90 ticks or when the owning domain breaks, whichever occurs first");
        var full = TimeSpells.AccelerationMode.FULL;
        var tactical = TimeSpells.AccelerationMode.SUPPORT_CASTER;
        check(TimeSpells.ACCELERATION_RADIUS == 8 && full.ticks == 200 && tactical.ticks == 100,
                "Tactical support reaches eight blocks; full and reduced haste last ten and five seconds");
        check(TimeSpells.casterAcceleration(false, false) == full
                        && TimeSpells.casterAcceleration(false, true) == full
                        && TimeSpells.casterAcceleration(true, false) == full
                        && TimeSpells.casterAcceleration(true, true) == tactical,
                "Only sneaking with at least one valid ally reduces the caster's buff");
        int[] pending = {0, 1, 2, 3, 4, 5, 20, 21, 40, 41, 80, 81, 100, 101, 200, 201};
        int[] allyPending = pending.clone(), casterPending = pending.clone();
        full.reducePending(allyPending);
        tactical.reducePending(casterPending);
        for (int i = 0; i < pending.length; i++) {
            check(allyPending[i] == (pending[i] + 1) / 2, "Full mode halves both grimoires' pending cooldowns");
            check(casterPending[i] == (pending[i] * 3 + 3) / 4, "Tactical caster reduces both grimoires' pending cooldowns by 25 percent");
        }
        check(TemporalLoop.DURATION == 160 && TemporalLoop.MAX_TARGETS == 5
                        && TemporalLoop.CAST_RADIUS == 10 && TemporalLoop.SAFE_RADIUS == 1.5,
                "Five nearest targets, eight seconds, spherical ten-block cast and safe circle");
        check(TimeSpells.ACCELERATION_ANIMATION_TICKS == 20 && TimeSpells.ACCELERATION_LIFT_TICKS == 8
                        && TimeSpells.ACCELERATION_ABSORB_TICK == 16,
                "Only the visual changes: three clocks rise, travel, and flash in twenty ticks");
        check(TemporalLoop.damagePerSecond(0) == 0
                        && TemporalLoop.damagePerSecond(1.49 * 1.49) == 0
                        && TemporalLoop.damagePerSecond(1.5 * 1.5) == 0
                        && TemporalLoop.tension(1.5 * 1.5) == 0
                        && TemporalLoop.damagePerSecond(1.501 * 1.501) > 1
                        && TemporalLoop.damagePerSecond(8.25 * 8.25) == 2.25F
                        && TemporalLoop.damagePerSecond(225) == 3.5F
                        && TemporalLoop.damagePerSecond(20 * 20) > 3.5F
                        && TemporalLoop.damagePerSecond(28.5 * 28.5) == 6F
                        && TemporalLoop.damagePerSecond(1000000) == 6F
                        && TemporalLoop.HEAL_FRACTION == .35F,
                "No heat or damage inside inclusive safe radius; continuous 1 to 6 DPS without distance cutoff, 35 percent lifesteal");
        int last = 0, pulses = 0;
        float accrued = 0, applied = 0;
        for (int age = 1; age <= TemporalLoop.DURATION; age++) {
            accrued += TemporalLoop.damagePerSecond(40*40) / 20F;
            if (TemporalLoop.drainPulse(age)) {
                check(age-last >= 10, "Leave vanilla damage cooldown between pulses");
                last = age;
                pulses++;
                applied += accrued;
                accrued = 0;
            }
        }
        check(last == 160 && pulses == 16 && Math.abs(applied-48F)<.001F && accrued==0,
                "All 160 ticks are delivered in sixteen half-second pulses");
        check(TemporalLoop.distanceToSegmentSquared(new Vec3(500,3,0),Vec3.ZERO,new Vec3(1000,0,0))==9,
                "Viewers along a very long chain are eligible even far from either endpoint");
        check(!Supernova.colossal(89) && Supernova.colossal(90) && Supernova.CHARGE == 120
                        && Supernova.PRESSURE == 30 && Supernova.FALL_IMMUNITY == 200,
                "Supernova must enter Cataclysm at 4.5 seconds and protect against falls for ten seconds");
        var medium = Supernova.MEDIUM_CRATER;
        var colossal = Supernova.COLOSSAL_CRATER;
        check(medium.contains(-9, 0, 0) && medium.contains(8, 0, 0) && !medium.contains(9, 0, 0)
                        && medium.contains(0, 7, 0) && !medium.contains(0, 8, 0),
                "The medium crater must be eighteen blocks wide and eight deep");
        check(colossal.contains(-19, 0, 0) && colossal.contains(18, 0, 0) && !colossal.contains(19, 0, 0)
                        && colossal.contains(0, 17, 0) && !colossal.contains(0, 18, 0),
                "The colossal crater must be thirty-eight blocks wide and eighteen deep");
        check(MeteorShower.shotAt(0) == -1 && MeteorShower.shotAt(5) == -1 && MeteorShower.shotAt(6) == 0
                        && MeteorShower.shotAt(89) == -1 && MeteorShower.shotAt(90) == 14 && MeteorShower.shotAt(91) == -1,
                "The shower must fire once per six ticks and stop at fifteen meteors");
        for (int pitch : new int[]{-90, -40, 0, 35, 90}) {
            var frame = MeteorShower.frame(new Vec3(3, 7, -5), pitch, 126);
            check(frame.center().equals(new Vec3(3, 11, -5)) && Math.abs(frame.normal().dot(frame.up())) < 1e-5
                            && Math.abs(frame.normal().dot(frame.right())) < 1e-5
                            && Math.abs(frame.right().cross(frame.up()).length() - 1) < 1e-5,
                    "The gate must stay four blocks above the caster and perpendicular to aim, including vertical aim");
        }

        check(SolarPillar.FIRST_SEAL + (SolarPillar.RINGS - 1) * SolarPillar.SEAL_INTERVAL < SolarPillar.CHARGE_TICKS,
                "All six seals must open before the beam begins");
        check(SolarPillar.CHARGE_TICKS == 300 && SolarPillar.COLLAPSE_TICK == 370 && SolarPillar.DURATION == 380,
                "The solar sequence must take 15 seconds to charge, 3.5 to fire and 0.5 to collapse");
        check(SolarPillar.cavity(7, 0, 0) && SolarPillar.cavity(-7, 0, 0)
                        && !SolarPillar.cavity(8, 0, 0) && !SolarPillar.cavity(7, 0, 7),
                "The crater must be circular and fifteen blocks wide");
        check(SolarPillar.cavity(0, 7, 0) && !SolarPillar.cavity(0, 8, 0)
                        && !SolarPillar.cavity(7, 7, 0) && !SolarPillar.cavity(0, -1, 0),
                "The crater must taper to eight layers and must not excavate above the impact");

        Vec3 normal = new Vec3(0, 0, 1);
        check(SpatialPortals.crossing(new Vec3(0, 0, -2), new Vec3(0, 0, 3), Vec3.ZERO, normal) == 0.4,
                "A projectile must cross a portal along the swept segment");
        check(Double.isInfinite(SpatialPortals.crossing(new Vec3(2, 0, -2), new Vec3(2, 0, 3), Vec3.ZERO, normal)),
                "A projectile outside the disk must keep flying");
        check(Double.isInfinite(SpatialPortals.crossing(new Vec3(0, 0, -3), new Vec3(0, 0, -2), Vec3.ZERO, normal)),
                "A portal behind a solid hit cannot intercept");

        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var pos = new BlockPos(15, -32, -24);
        var state = Blocks.PACKED_ICE.defaultBlockState();
        CompoundTag entry = new CompoundTag();
        entry.putLong("pos", pos.asLong());
        entry.putLong("end", 625);
        entry.put("original", NbtUtils.writeBlockState(Blocks.WATER.defaultBlockState()));
        entry.put("spell", NbtUtils.writeBlockState(state));
        ListTag list = new ListTag();
        list.add(entry);
        CompoundTag saved = new CompoundTag();
        saved.put("leases", list);
        TerrainLeases restored = TerrainLeases.load(saved, registries);
        check(restored.contains(pos, state), "Reloading must remember the conjured block");
        check(restored.save(new CompoundTag(), registries).equals(saved), "Reloading must preserve the prior block and expiry");
    }

    private static void check(boolean valid, String message) {
        if (!valid) { throw new AssertionError(message); }
    }

    private static void verifySteel() {
        int shots = 0;
        for (int tick = 0; tick <= BladeStorm.CHANNEL_TICKS + 20; tick++) { if (BladeStorm.shotAt(tick) >= 0) { shots++; } }
        check(shots == 40 && BladeStorm.shotAt(5) == 0 && BladeStorm.shotAt(200) == 39 && BladeStorm.shotAt(4) < 0,
                "One guided sword every five ticks, forty in ten seconds");
        check(BladeStorm.latches(0) && BladeStorm.latches(5) && !BladeStorm.latches(6), "Only a short tap keeps firing after release");
        check(BladeStorm.isSpell(com.arcanegrimoires.book.Grimoires.get("phantom_steel"), 4)
                        && !BladeStorm.isSpell(com.arcanegrimoires.book.Grimoires.get("ash_flame"), 4),
                "Held keys are told apart by grimoire, not only by slot");
        Vec3 velocity = new Vec3(0, 0, 1.9);
        Vec3 turned = BladeStorm.steer(velocity, new Vec3(5, 0, 0), BladeStorm.TURN_DEGREES);
        check(Math.abs(turned.length() - 1.9) < 1.0E-6 && Math.abs(Math.toDegrees(Math.acos(turned.z / 1.9)) - 12) < 1.0E-4 && turned.x > 0,
                "A guided sword turns at most twelve degrees per tick and keeps its speed");
        check(BladeStorm.steer(velocity, new Vec3(0, .1, 5), 12).normalize().distanceTo(new Vec3(0, .1, 5).normalize()) < 1.0E-6,
                "Small corrections reach the crosshair exactly");
        check(BladeStorm.steer(velocity, new Vec3(0, 0, -3), 12).equals(velocity), "An aim right behind the sword has no side to turn to");
        var fan = new java.util.HashSet<Integer>();
        for (int shot = 0; shot < BladeStorm.FAN; shot++) { fan.add(BladeStorm.fanSlot(shot)); }
        var crown = new java.util.HashSet<Integer>();
        for (int thrown = 0; thrown < RoyalArsenal.CROWN; thrown++) { crown.add(RoyalArsenal.crownSlot(thrown)); }
        check(fan.size() == BladeStorm.FAN && crown.size() == RoyalArsenal.CROWN, "Every place of the fan and the crown takes its turn");
        check(RoyalArsenal.crownPoint(Vec3.ZERO, 0, 5).z < 0 && RoyalArsenal.crownPoint(Vec3.ZERO, 180, 5).z > 0,
                "The crown stays behind the current heading");
        int pulses = 0;
        for (int age = 0; age <= InfiniteForge.VERDICT; age++) { if (InfiniteForge.marksAt(age)) { pulses++; } }
        check(pulses == InfiniteForge.PULSES && InfiniteForge.marksAt(40) && InfiniteForge.marksAt(180) && !InfiniteForge.marksAt(20),
                "Eight pulses after a harmless opening");
        check(InfiniteForge.PULSES * InfiniteForge.MARK_DAMAGE + InfiniteForge.HEART_DAMAGE == 88, "Eighty-eight damage at most per domain");
        check(InfiniteForge.PULSES * InfiniteForge.MARK_DAMAGE + InfiniteForge.HEART_DAMAGE + 2 * TwinBlades.FINALE_DAMAGE == 208
                        && InfiniteForge.DOMAIN_DAMAGE == 22, "The finale adds sixty damage per sword and the sentence keeps its own");
        check(InfiniteForge.SLOW_AMPLIFIER == 1 && InfiniteForge.SLOW_TICKS > InfiniteForge.SLOW_PERIOD && InfiniteForge.SLOW_TICKS <= 10
                        && InfiniteForge.reach(0) == 0 && InfiniteForge.reach(40) == 20 && InfiniteForge.reach(200) == 20,
                "Slowness II follows the ring, never lapses inside and ends within half a second of leaving");
        check(TwinBlades.otherBlade(0) == 1 && TwinBlades.otherBlade(1) == 0 && TwinBlades.SWING_HIT < TwinBlades.SWING_INTERVAL,
                "The swords take turns and each sweep lands before the next one may start");
        check(Math.abs(TwinBlades.charged(8, 0, 1) * TwinBlades.SWING_SCALE - 10.8F) < 1.0E-4 && Math.abs(TwinBlades.charged(8, 2, 0) - 1.6F) < 1.0E-4
                        && TwinBlades.EXTRA_SCALE == .75F && TwinBlades.ARMOR_KEPT == .75F, "A full netherite sweep is worth 10.8 and a hurried one loses damage");
        check(TwinBlades.inArc(0, new Vec3(0, 0, 5)) && TwinBlades.inArc(0, new Vec3(3.9, 1, 3)) && !TwinBlades.inArc(0, new Vec3(4.5, 0, 3))
                        && !TwinBlades.inArc(0, new Vec3(0, 0, -3)), "The sweep covers 110 degrees in front");
        check(TwinBlades.absorbed(15, 4, 4) && !TwinBlades.absorbed(15, 6, 4) && !TwinBlades.absorbed(10, 4, 4)
                        && TwinBlades.GUARD_COOLDOWN == 40 && TwinBlades.GUARD_CHANCE == .35F, "Only hits that would hurt try the interception");
        check(TwinBlades.State.ORBIT.ticks == 300 && TwinBlades.State.LAUNCH.ticks * TwinBlades.FINALE_SPEED == 30
                        && Math.abs(Math.toDegrees(Math.asin(-TwinBlades.limitDown(new Vec3(1, -5, 0)).y)) - 35) < 1.0E-6
                        && TwinBlades.limitDown(new Vec3(0, 3, 0)).y == 1, "Fifteen seconds in orbit, thirty blocks of flight and never steeper than 35 degrees down");
        int tunnel = 0, widest = 0;
        for (int step = 0; step < 30; step++) {
            int slice = 0;
            for (int x = -4; x <= 4; x++) {
                for (int y = -4; y <= 4; y++) {
                    for (int z = -4; z <= 40; z++) {
                        Vec3 block = new Vec3(x, y, z);
                        if (FinaleTunnel.inside(new Vec3(0, 0, step), new Vec3(0, 0, step + 1), block)
                                && (step == 0 || !FinaleTunnel.inside(new Vec3(0, 0, 0), new Vec3(0, 0, step), block))) { slice++; }
                    }
                }
            }
            tunnel += slice;
            if (step > 0) { widest = Math.max(widest, slice); }
        }
        check(tunnel <= FinaleTunnel.DEFAULT_MAX && widest <= FinaleTunnel.MAX_PER_TICK, "A straight tunnel fits the block limits: " + tunnel + ", " + widest);
        check(FinaleTunnel.yields(1.5F) && FinaleTunnel.yields(0) && !FinaleTunnel.yields(50) && !FinaleTunnel.yields(-1), "Obsidian, portals and bedrock resist");
        check(SteelSpells.horizonReach(0) == 0 && SteelSpells.horizonReach(17) == 25 && SteelSpells.horizonReach(40) == 25
                        && SteelSpells.HORIZON_DAMAGE == 30, "The cut covers twenty-five blocks in eighteen ticks");
        check(SwordDance.DURATION == 240 && SwordDance.CHARGES == 4 && SwordDance.CONTACT_INTERVAL == 20, "Four swords for twelve seconds");
    }
}
