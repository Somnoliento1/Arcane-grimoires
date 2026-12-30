package com.arcanegrimoires.magic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.level.block.Block;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class MechanicsChecks {
    private MechanicsChecks() {}

    private static void verifyIceAge() {
        // The standalone bootstrap has blocks, but doesn't load their vanilla data-pack tags.
        var blocks = BuiltInRegistries.BLOCK;
        var previous = new HashMap<TagKey<Block>,List<Holder<Block>>>();
        blocks.getTags().forEach(t -> previous.put(t.getFirst(),t.getSecond().stream().toList()));
        try (var data = new MultiPackResourceManager(PackType.SERVER_DATA,List.of(ServerPacksSource.createVanillaPackSource()))) {
            var tags = new HashMap<TagKey<Block>,List<Holder<Block>>>();
            new TagLoader<Holder<Block>>(blocks::getHolder,"tags/block").loadAndBuild(data)
                    .forEach((id,values) -> tags.put(TagKey.create(Registries.BLOCK,id),List.copyOf(values)));
            blocks.bindTags(tags);
            checkIceAge();
        } finally {
            blocks.resetTags();
            blocks.getTagNames().forEach(tag -> previous.putIfAbsent(tag,List.of()));
            blocks.bindTags(previous);
        }
    }

    private static void checkIceAge() {
        check(IceAge.CHANNEL==80 && IceAge.DURATION-IceAge.CHANNEL==360, "Ice Age timing");
        check(IceAge.radius(0)==0 && IceAge.radius(80)==82 && IceAge.radius(440)==82, "Ice Age extent");
        for (int x=-82;x<=82;x++) for (int z=-82;z<=82;z++) {
            double distance = Math.hypot(x,z);
            if (distance>82) continue;
            int tick = GlacierField.ring(distance);
            check(tick>=0 && tick<IceAge.CHANNEL && IceAge.radius(tick+1)+1e-8>=distance
                    && (tick==0 || IceAge.radius(tick)<distance), "Ice Age wavefront");
        }
        check(GlacierField.ring(82)==79, "Outermost ring must freeze before control returns");
        int min = Integer.MAX_VALUE, max = 0, widths = 0;
        for (int i=0;i<GlacierField.SPIRES;i++) {
            int h = GlacierField.spireHeight(i), w = GlacierField.spireWidth(i);
            min = Math.min(min,h);
            max = Math.max(max,h);
            check(w>=4 && w<=6 && GlacierField.layerWidth(w,0)==w, "Glacial footing");
            widths |= 1<<w;
            int last = w;
            for (int y=1;y<h;y++) {
                int layer = GlacierField.layerWidth(w,y/(double)(h-1));
                check(layer>0 && layer<=last, "Glacial taper");
                last = layer;
            }
            check(last==1, "Sharp glacial tip");
        }
        check(min==8 && max==26 && widths==((1<<4)|(1<<5)|(1<<6)), "Glacial spire range");
        check(GlacierField.DEPTH==5 && GlacierGuard.COUNT==6, "Ice Age depth and guard count");
        for (var block : new Block[]{Blocks.WATER,Blocks.STONE,Blocks.SAND,
                Blocks.DIRT,Blocks.TERRACOTTA,Blocks.RED_TERRACOTTA,Blocks.SEAGRASS,Blocks.BUBBLE_COLUMN}) {
            check(GlacierField.natural(block.defaultBlockState()),"Glacial terrain "+block);
        }
        check(GlacierField.natural(Blocks.WATER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,4)), "Flowing water freezes");
        check(!GlacierField.natural(Blocks.BEDROCK.defaultBlockState())
                && !GlacierField.natural(Blocks.CHEST.defaultBlockState()),"Protected terrain");
        check(IceAge.DROPS==14, "Glacier count");
        int previous = IceAge.CHANNEL-1;
        for (int i=0;i<IceAge.DROPS;i++) {
            int launch = IceAge.launch(i);
            check(launch>previous && launch+IceAge.FLIGHT<IceAge.DURATION, "Glacier impact before thaw");
            previous = launch;
        }
    }

    private static void verifyTempest() {
        Vec3 heading = new Vec3(1,0,0);
        check(VoidTempest.CENTERED==60 && VoidTempest.ORBIT==100
                && VoidTempest.orbitOffset(heading,60).lengthSqr()==0, "Eye centered for three seconds");
        for (int i=70;i<=160;i++) {
            check(Math.abs(VoidTempest.orbitOffset(heading,i).length()-10)<1e-6, "Orbit radius");
        }
        check(VoidTempest.orbitOffset(heading,85).distanceTo(new Vec3(0,0,10))<1e-6
                && VoidTempest.orbitOffset(heading,110).distanceTo(new Vec3(-10,0,0))<1e-6
                && VoidTempest.orbitOffset(heading,135).distanceTo(new Vec3(0,0,-10))<1e-6
                && VoidTempest.orbitOffset(heading,160).distanceTo(new Vec3(10,0,0))<1e-6, "Full tempest sweep");
        check(VoidTempest.DURATION == 160 && VoidTempest.RADIUS == 16 && VoidTempest.LIMIT == 30, "Tempest bounds");
        Vec3 drift = Vec3.ZERO;
        for (int i=0;i<40;i++) drift = VoidTempest.steer(drift,new Vec3(1,0,0));
        check(drift.x > .169 && drift.x <= .17 && drift.y == 0, "Tempest speed cap");
        for (int i=0;i<30;i++) drift = VoidTempest.steer(drift,new Vec3(0,.6,-.8));
        check(drift.x < .001 && drift.z < -.13 && drift.y == 0, "Eye follows heading over terrain");
        var box = new net.minecraft.world.phys.AABB(-.8,0,-.8,.8,2,.8);
        check(VoidTempest.crossing(box,new Vec3(-1,1,0),new Vec3(1,1,0))
                && !VoidTempest.crossing(box,new Vec3(-1,3,0),new Vec3(1,3,0)), "Swept debris contact");
        var contacts = new java.util.HashSet<Integer>();
        Vec3 outside = new Vec3(2,1,0), inside = new Vec3(0,1,0);
        check(VoidTempest.impact(contacts,1,box,outside,inside)
                && !VoidTempest.impact(contacts,1,box,inside,inside)
                && VoidTempest.impact(contacts,2,box,outside,inside)
                && !VoidTempest.impact(contacts,1,box,inside,outside)
                && VoidTempest.impact(contacts,1,box,outside,inside), "Only distinct debris impacts deal damage");
        for (var block : java.util.List.of(Blocks.BEDROCK,Blocks.OBSIDIAN,Blocks.CRYING_OBSIDIAN,Blocks.END_PORTAL_FRAME,
                Blocks.END_PORTAL,Blocks.NETHER_PORTAL,Blocks.END_GATEWAY,Blocks.CHEST,Blocks.BARREL,Blocks.FURNACE,Blocks.WATER))
            check(VoidTempest.protectedBlock(block.defaultBlockState()), "Protected from tempest: "+block);
        check(!VoidTempest.protectedBlock(Blocks.GRASS_BLOCK.defaultBlockState()), "Grass can orbit");
    }

    private static void verifyLightning() {
        check(StaticCharge.next(0, 1) == 1 && StaticCharge.next(StaticCharge.MAX, 1) == StaticCharge.MAX
                && StaticCharge.next(1, -5) == 0 && StaticCharge.MAX == 3, "Charges stay between 0 and 3");
        Vec3 heart = new Vec3(0, 1, 0);
        Vec3 in = MagneticField.entry(new Vec3(-10, 1, 0), new Vec3(10, 1, 0), heart, MagneticField.RADIUS);
        check(in != null && Math.abs(in.x + MagneticField.RADIUS) < 1.0E-9, "A fast arrow stops at the edge of the field instead of jumping it");
        check(MagneticField.entry(new Vec3(-10, 5, 0), new Vec3(10, 5, 0), heart, MagneticField.RADIUS) == null
                && MagneticField.entry(new Vec3(-3, 1, 0), new Vec3(-9, 1, 0), heart, MagneticField.RADIUS) == null
                && MagneticField.entry(new Vec3(-10, 1, 0), new Vec3(-5, 1, 0), heart, MagneticField.RADIUS) == null,
                "Arrows that miss, leave or have not arrived yet are left alone");
        for (Vec3 to : List.of(new Vec3(1, 0, 0), new Vec3(-1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, -1))) {
            Vec3 from = new Vec3(1, 0, 0), last = from;
            check(MagneticField.turn(from, to, 0).distanceTo(from) < 1.0E-6 && MagneticField.turn(from, to, 1).distanceTo(to) < 1.0E-6, "A held arrow turns to its target");
            for (int i = 0; i <= 20; i++) {
                Vec3 now = MagneticField.turn(from, to, i / 20.0);
                check(Math.abs(now.length() - 1) < 1.0E-6 && now.distanceTo(last) < .4, "And it turns without a jump");
                last = now;
            }
        }
        for (double far : new double[]{4, 18, 40}) {
            // The same steps as an arrow in the air: it moves, loses speed and then feels its weight.
            double x = 0, drop = 0, speed = MagneticField.RETURN_SPEED, fall = 0;
            while (x < far) {
                double step = Math.min(1, (far - x) / speed);
                x += speed * step;
                drop += fall * step;
                speed *= .99;
                fall = fall * .99 + .05;
            }
            check(Math.abs(MagneticField.arch(far, MagneticField.RETURN_SPEED) - drop) < .5, "Returned arrows make up for their fall: " + far);
        }
        int waiting = (1 << ThunderSpears.COUNT) - 1;
        var order = new java.util.HashSet<Integer>();
        for (int i = 0; i < ThunderSpears.COUNT; i++) {
            int spear = ThunderSpears.next(waiting);
            check(spear >= 0 && order.add(spear), "Every spear is thrown once");
            waiting &= ~(1 << spear);
        }
        check(ThunderSpears.next(waiting) == -1, "Then none is left");
        for (int i = 0; i < ThunderSpears.COUNT; i++) {
            Vec3 a = ThunderSpears.place(Vec3.ZERO, 0, i), b = ThunderSpears.place(Vec3.ZERO, 0, ThunderSpears.COUNT - 1 - i);
            check(a.z < 0 && Math.abs(a.x + b.x) < 1.0E-6 && Math.abs(a.y - b.y) < 1.0E-6, "The fan is even and stays behind the caster");
        }
        check(ThunderSpears.linked(Vec3.ZERO, new Vec3(ThunderSpears.LINK, 0, 0)) && !ThunderSpears.linked(Vec3.ZERO, new Vec3(ThunderSpears.LINK + .1, 0, 0)), "Rods link within reach");
        Vec3 from = Vec3.ZERO, to = new Vec3(4, 0, 0);
        check(ThunderGod.near(new Vec3(2, 0, .5), from, to, ThunderGod.TRAIL_REACH) && !ThunderGod.near(new Vec3(2, 0, 1.5), from, to, ThunderGod.TRAIL_REACH)
                && !ThunderGod.near(new Vec3(2, 1.1, 0), from, to, ThunderGod.TRAIL_REACH) && !ThunderGod.near(new Vec3(6, 0, 0), from, to, ThunderGod.TRAIL_REACH),
                "The trail hurts whoever stands on it, not whoever jumps over");
        check(ThunderSpears.ARC_INTERVAL > 10 && ThunderGod.TRAIL_INTERVAL > 10 && PlasmaStorm.REST > 10, "Repeated currents outlast the invulnerability window");
        check(PlasmaStorm.CHANGE < PlasmaStorm.INTRO && PlasmaStorm.STORM == 120 && PlasmaStorm.WARNING > 0, "The storm starts after the change");
    }

    private static void verifyStone() {
        check(StoneHammer.power(0) == 0 && StoneHammer.power(StoneHammer.MIN) == 0 && StoneHammer.power(StoneHammer.FULL) == 1
                && StoneHammer.damage(0) == 18 && StoneHammer.damage(1) == 32
                && StoneHammer.radius(0) == 4 && StoneHammer.radius(1) == 6, "Hammer charge");
        check(StoneHammer.ECHO_TICKS > 10, "Echoes must outlast the invulnerability window");
        var flat = new double[SeismicLeap.SECTORS][SeismicLeap.STEPS + 1];
        for (var sector : flat) { java.util.Arrays.fill(sector, 64); }
        flat[0][4] = flat[0][5] = Double.NaN;
        Vec3 origin = new Vec3(0, 64, 0);
        check(SeismicLeap.REACH == 9 && SeismicLeap.PULSE > 10, "The wave reaches 9 blocks and its quakes outlast invulnerability");
        check(SeismicLeap.swept(flat, origin, new Vec3(0, 64, 8), 2) && !SeismicLeap.swept(flat, origin, new Vec3(0, 68, 8), 2)
                && !SeismicLeap.swept(flat, origin, new Vec3(4 * SeismicLeap.STRIDE, 64, 0), 2), "The wave spares the airborne and stops at walls");
        check(GraniteSkin.wear(16) == 0 && GraniteSkin.wear(8) == 1 && GraniteSkin.wear(0) == 2, "Granite plates crack as they absorb");
        check(TectonicPrison.BITE > 10 && TectonicPrison.DRAINING / 20 >= 3 && TectonicPrison.DRAINING / 20 <= 5
                && TectonicPrison.reach(1, .6F) == 1 && TectonicPrison.reach(3, .6F) == 2 && TectonicPrison.reach(1, 1.4F) == 2
                && TectonicPrison.room(1, 1.95F) == 2 && TectonicPrison.room(2, .9F) == 3 && TectonicPrison.room(1, 2.9F) == 3, "Prison sizes and bites");
        check(Pillars.LIMIT == 3 && Pillars.LIFE == 240, "Pillar limits");
        for (Vec3 way : new Vec3[]{new Vec3(3, 0, 0), new Vec3(14, -2.5, 6), new Vec3(-20, 5, 19)}) {
            int flight = TerracottaColossus.flight(way.length());
            Vec3 at = Vec3.ZERO, speed = TerracottaColossus.launch(way, flight);
            for (int i = 0; i < flight; i++) {
                at = at.add(speed);
                speed = speed.add(0, -TerracottaColossus.FALL, 0);
            }
            check(at.distanceTo(way) < 1.0E-6 && flight < 50, "A thrown pillar lands where it was aimed: " + way);
        }
        check(TerracottaColossus.PUNCH > 15 && TerracottaColossus.LANCE > TerracottaColossus.PUNCH && TerracottaColossus.BLAST < TerracottaColossus.LANCE
                && TerracottaColossus.Move.UPROOT.key < TerracottaColossus.Move.UPROOT.ticks
                && TerracottaColossus.Move.THROW.key < TerracottaColossus.Move.THROW.ticks, "The colossus outhits the iron golem");
        // Flat ground whose surface is at 64, with a wall of the given height across the way from z = 12 on.
        java.util.function.IntFunction<net.minecraft.world.level.BlockGetter> ground = wall -> new net.minecraft.world.level.BlockGetter() {
            @Override public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos pos) { return null; }
            @Override public BlockState getBlockState(BlockPos pos) {
                return (pos.getY() < 64 || pos.getZ() >= 12 && pos.getY() < 64 + wall ? Blocks.STONE : Blocks.AIR).defaultBlockState();
            }
            @Override public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
            @Override public int getHeight() { return 384; }
            @Override public int getMinBuildHeight() { return -64; }
        };
        Vec3 ahead = new Vec3(0, 0, 1), from = new Vec3(.5, 64, 2.2);
        var open = ContinentalFault.trace(ground.apply(0), from, ahead, ContinentalFault.LENGTH, 5);
        check(open.size() == ContinentalFault.LENGTH && open.getFirst().distanceTo(from) < 1.0E-6
                && open.stream().allMatch(step -> step.y == 64 && Math.abs(step.x - .5) < 2.3), "The fault runs its whole length over flat ground");
        check(ContinentalFault.trace(ground.apply(20), from, ahead, ContinentalFault.LENGTH, 5).size() == 10
                && ContinentalFault.trace(ground.apply(1), from, ahead, ContinentalFault.LENGTH, 5).getLast().y == 65, "It climbs a step and ends at a wall");
        check(ContinentalFault.half(0, 30, 1.5) < ContinentalFault.half(15, 30, 1.5) && ContinentalFault.half(15, 30, 1.5) == 1.5
                && ContinentalFault.half(29, 30, 1.5) == ContinentalFault.half(0, 30, 1.5), "It is narrow at both ends");
        check(ContinentalFault.LONGEST == 37 && ContinentalFault.LONGEST < ContinentalFault.HOLD + ContinentalFault.LENGTH, "A perfect channel opens a longer crack before it shuts");
        check(ContinentalFault.natural(Blocks.GRAVEL.defaultBlockState()) && !ContinentalFault.natural(Blocks.CHEST.defaultBlockState())
                && !ContinentalFault.natural(Blocks.OAK_PLANKS.defaultBlockState()) && !ContinentalFault.natural(Blocks.BEDROCK.defaultBlockState()),
                "It never opens under a build");
        check(ContinentalFault.HOLD > 20 && ContinentalFault.STRIKE < ContinentalFault.LEAD && ContinentalFault.CRUSH_DAMAGE > ContinentalFault.EDGE_DAMAGE + ContinentalFault.OPEN_DAMAGE, "Falling in is what hurts");
        check(Pillars.rockOf(Blocks.GRANITE.defaultBlockState()).is(Blocks.GRANITE)
                && Pillars.rockOf(Blocks.RED_SAND.defaultBlockState()).is(Blocks.RED_SANDSTONE)
                && Pillars.rockOf(Blocks.DIAMOND_BLOCK.defaultBlockState()) == null
                && Pillars.rockOf(Blocks.DIAMOND_ORE.defaultBlockState()) == null, "Pillars never copy valuable blocks");
        check(Pillars.copyOf(Blocks.GRASS_BLOCK.defaultBlockState(), false).is(Blocks.GRASS_BLOCK)
                && Pillars.copyOf(Blocks.GRASS_BLOCK.defaultBlockState(), true).is(Blocks.DIRT)
                && Pillars.copyOf(Blocks.GRAVEL.defaultBlockState(), true).is(Blocks.GRAVEL)
                && !Pillars.firm(Blocks.GRAVEL.defaultBlockState()).is(Blocks.GRAVEL)
                && Pillars.copyOf(Blocks.DIAMOND_BLOCK.defaultBlockState(), false) == null
                && Pillars.copyOf(Blocks.CHEST.defaultBlockState(), false) == null, "Pillars repeat plain ground only");
        double reach = 1.8 + (EarthSpells.SPIKES - 1) * EarthSpells.SPIKE_STRIDE;
        check(reach > 11 && reach < 11.5, "Spike line reach");
    }

    public static void verify() {
        verifyStone();
        verifyLightning();
        ChannelTrialChecks.verify();
        verifySteel();
        for (var element : ElementalCombos.Element.values()) {
            check(element.partner() != element && element.partner().partner() == element && element.partner().combo() == element.combo()
                            && com.arcanegrimoires.book.Grimoires.get(element.book()) != null,
                    "Each element belongs to a grimoire and has one partner, whichever of the two lands first");
        }
        verifyBarrage();
        verifyTempest();
        verifyIceAge();
        check(GlacialSarcophagus.RANGE==25 && GlacialSarcophagus.RADIUS==6.5
                && GlacialSarcophagus.BLAST==5.5 && GlacialSarcophagus.DAMAGE==18
                && GlacialSarcophagus.SLOW==70,"Glacial Sarcophagus balance");
        check(GlacialSarcophagus.closure(0)==0 && GlacialSarcophagus.closure(24)==1
                && GlacialSarcophagus.elevation(24,7)==0 && GlacialSarcophagus.elevation(64,7)==7
                && GlacialSarcophagus.elevation(70,7)==0,"Claw closure, peak and ground impact");
        Vec3 capture = new Vec3(.7,0,-.4);
        for (double bodyHeight : new double[]{.52,1.8,2.8}) {
            check(GlacialSarcophagus.anchor(capture,Vec3.ZERO,bodyHeight,24,7).equals(capture)
                    && GlacialSarcophagus.anchor(capture,Vec3.ZERO,bodyHeight,70,7).equals(capture),
                    "Sarcophagus grips and releases at ground height");
            for (int age=29;age<=68;age++) {
                Vec3 feet = GlacialSarcophagus.anchor(capture,Vec3.ZERO,bodyHeight,age,7);
                double coreY = GlacialSarcophagus.elevation(age,7)+1.55;
                check(feet.add(0,bodyHeight*.5,0).distanceToSqr(new Vec3(0,coreY,0))<1e-9,
                        "Sarcophagus keeps small and tall targets centered");
            }
        }
        for (int t=1;t<=70;t++) {
            double height=GlacialSarcophagus.elevation(t,3.5);
            double previous=GlacialSarcophagus.elevation(t-1,3.5);
            check(height>=0 && height<=3.5 && (t<=64 ? height>=previous : height<previous),
                    "Glacial lift under a ceiling");
        }
        check(IceCrown.TICKS==360 && IceCrown.zone(0)==2 && IceCrown.zone(42.25)==2
                && IceCrown.zone(42.26)==1 && IceCrown.zone(110.25)==1 && IceCrown.zone(110.26)==0,
                "Ice Crown radii and duration");
        for (int age=0;age<IceCrown.TICKS;age++)
            check(IceCrown.coldPulse(age)==((age+1)%16==0),"Cold magic every 0.8 seconds");
        for (int x=-30;x<=30;x+=3) for (int z=-30;z<=30;z+=3) {
            int patches=0;
            for (int i=0;i<9;i++) if (IceCrown.snowPatch(x+i%3,z+i/3)) patches++;
            check(patches==2,"Stable 2/9 snow cover across positive and negative coordinates");
        }
        Vec3 outside = new Vec3(10,0,0);
        check(IceCrown.entry(outside,outside.scale(-1),Vec3.ZERO)==.25
                && IceCrown.entry(Vec3.ZERO,outside,Vec3.ZERO)==0
                && IceCrown.entry(outside,outside.add(1,0,0),Vec3.ZERO)==Double.POSITIVE_INFINITY
                && IceCrown.entry(outside,outside.scale(-1),new Vec3(0,5.01,0))==Double.POSITIVE_INFINITY,
                "Swept crown entry, start inside, outgoing shot and near miss");
        check(FrostSculpture.ACTIVE_TICKS==300 && FrostSculpture.COVER_TICKS==300
                && FrostSculpture.CHARGES==2 && FrostSculpture.REACH==20,"Frost sculpture limits");
        for (int age=0;age<FrostSculpture.ACTIVE_TICKS;age++) {
            check(age+FrostSculpture.lifetime(age)==600,"Bridge lasts another 15 seconds");
            check(age+FrostSculpture.wallLifetime(age)==800,"Ridge lasts another 25 seconds");
        }
        int depths=0, heights=0;
        for (int section=-20;section<=20;section++) {
            int peak=FrostSculpture.ridgeHeight(section,0);
            int width=0;
            for (int d=0;d<=3;d++) {
                int h=FrostSculpture.ridgeHeight(section,d);
                if (h==0) break;
                check(h>=2 && h<=peak && peak<=4,"Stepped ice ridge");
                width++;
            }
            depths |= 1<<width;
            heights |= 1<<peak;
        }
        check(depths==0b1110 && heights==0b11100,"Ridge thickness and peak variation");
        check(FrostSculpture.slope(-35)==1 && FrostSculpture.slope(0)==0
                && FrostSculpture.slope(35)==-1,"Frost ramp follows pitch");
        var pillars = new FrostSculpture.Pillars();
        check(!pillars.use(0,()->false) && pillars.use(1,()->true) && !pillars.use(1,()->true)
                && pillars.use(5,()->true) && !pillars.use(6,()->true),"Two independent hits, no charge spent on misses");
        var latePillars = new FrostSculpture.Pillars();
        check(latePillars.use(299,()->true) && !latePillars.use(300,()->true),"No pillar after sculpture expires");
        check(IceSpells.FREEZE_TICKS==80 && IceSpells.THAW_TICKS==100, "Separate nova timers");
        check(IceSpells.waveTick(0)==0 && IceSpells.waveTick(9)==IceSpells.WAVE_TICKS-1
                && IceSpells.waveTick(9.01)==-1, "Absolute Zero wave bounds");
        for(int i=1;i<=90;i++) check(IceSpells.waveTick(i*.1)>=IceSpells.waveTick((i-1)*.1),
                "Ice spreads from the center outward");
        Vec3 facing = new Vec3(0,0,1);
        check(HurricaneLance.FLIGHT == 70 && HurricaneLance.COMPRESSION == 6, "Lance phase timing");
        check(HurricaneLance.inFront(facing.scale(3.5), facing)
                && !HurricaneLance.inFront(facing.scale(3.51), facing)
                && !HurricaneLance.inFront(facing.scale(-1), facing)
                && HurricaneLance.inFront(new Vec3(0,3,0), new Vec3(0,1,0)), "Lance frontal radius and steering");
        Vec3 left = HurricaneLance.fan(facing,0,3), right = HurricaneLance.fan(facing,2,3);
        check(left.x * right.x < 0 && left.z > 0 && right.z > 0
                && HurricaneLance.fan(facing,0,1).equals(HurricaneLance.fan(facing,1,3)), "Lance spread and single foe");
        Vec3 dash = WindSpells.jumpVelocity(90);
        check(dash.x < -.85 && Math.abs(dash.z) < .001 && dash.y == .53, "Horizontal wind dash");
        Vec3 sprint = new Vec3(0, -.12, 0);
        for (int i=0; i<40; i++) sprint = WindSpells.accelerate(sprint,0,1,1);
        check(sprint.x > 0 && sprint.z > 0 && sprint.y == -.12 && sprint.horizontalDistance() <= .931,
                "Aerial sprint steers horizontally with a speed cap");
        var steps = new WindSpells.Steps(100);
        check(steps.spend(100) && !steps.spend(100) && steps.spend(105) && steps.spend(110)
                && !steps.spend(119) && steps.spend(120) && !steps.spend(121), "Wind jump recharge");
        check(steps.spend(200) && steps.spend(201) && steps.spend(202) && !steps.spend(203)
                && steps.spend(339) && !steps.spend(340), "Wind jump cap and expiry");
        for (int age=0; age<80; age++) {
            check(!WindSpells.collision(age,1) && WindSpells.collision(age,2)==(age%20==19)
                    && WindSpells.collision(age,6)==WindSpells.collision(age,2), "Cyclone collision cadence");
        }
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
        entry.putBoolean("glacier",true);
        entry.put("original", NbtUtils.writeBlockState(Blocks.GRASS_BLOCK.defaultBlockState()));
        entry.put("spell", NbtUtils.writeBlockState(Blocks.POWDER_SNOW.defaultBlockState()));
        TerrainLeases frozen = TerrainLeases.load(saved,registries);
        check(frozen.contains(pos,Blocks.POWDER_SNOW.defaultBlockState())
                && frozen.save(new CompoundTag(),registries).equals(saved), "Ice Age snapshot survives world reload");

        list.clear();
        var originals = new HashMap<Long,CompoundTag>();
        for (int y : new int[]{-57, 63, 310}) {
            for (int depth=0;depth<=GlacierField.DEPTH;depth++) {
                long key = new BlockPos(82,y-depth,0).asLong();
                CompoundTag layer = entry.copy();
                layer.putLong("pos",key);
                layer.put("original",NbtUtils.writeBlockState((y==63 ? Blocks.WATER : Blocks.TERRACOTTA).defaultBlockState()));
                layer.put("spell",NbtUtils.writeBlockState(state));
                list.add(layer);
                originals.put(key,layer);
            }
        }
        var snapshot = TerrainLeases.load(saved,registries).save(new CompoundTag(),registries);
        for (var row : snapshot.getList("leases",net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            check(row.equals(originals.remove(((CompoundTag)row).getLong("pos"))),"Unchanged Ice Age column state");
        }
        check(originals.isEmpty(),"Ice Age snapshots must keep all five underground layers and the surface");
    }

    private static void check(boolean valid, String message) {
        if (!valid) { throw new AssertionError(message); }
    }

    private static void verifyBarrage() {
        for (int mask=0;mask<16;mask++) {
            var charges = new WindBarrage.Charges();
            int fired = 0;
            for (int i=0;i<4;i++) {
                if ((mask & (1<<i)) != 0) check(charges.plant(), "Available charge plants one seal");
                else {
                    fired += charges.planted;
                    check(charges.fire(), "Free charge adds a direct fan");
                    fired++;
                }
                check(fired + charges.free + charges.planted == 4, "Charge conservation");
            }
            check(!charges.plant(), "No fifth seal");
            if (!charges.done()) {
                fired += charges.planted;
                check(!charges.fire(), "No direct fan after four charges");
            }
            check(charges.done() && fired*WindBarrage.BLADES == 20, "Twenty blades in every sequence");
        }
        Vec3 axis = new Vec3(0,0,1);
        Vec3 diagonal = new Vec3(1,1,1).normalize();
        Vec3 result = WindBarrage.steer(axis,diagonal);
        check(Math.abs(Math.toDegrees(Math.acos(result.dot(axis)))-4.5)<1e-6
                && Math.abs(result.length()-1)<1e-6, "Limited wind blade turn");
        Vec3 near = new Vec3(.01,0,1).normalize();
        check(WindBarrage.steer(axis,near).equals(near)
                && WindBarrage.steer(axis,axis.scale(-1)).equals(axis), "No overshoot or U-turn");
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
