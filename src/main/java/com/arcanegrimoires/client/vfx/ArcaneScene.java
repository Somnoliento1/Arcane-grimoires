package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.magic.AdvancedSpells;
import com.arcanegrimoires.magic.AbyssalVortex;
import com.arcanegrimoires.magic.AtomicCollapse;
import com.arcanegrimoires.magic.BlackHole;
import com.arcanegrimoires.magic.RealityRift;
import com.arcanegrimoires.magic.BubblePrison;
import com.arcanegrimoires.magic.FireSpells;
import com.arcanegrimoires.magic.Foresight;
import com.arcanegrimoires.magic.MagmaLash;
import com.arcanegrimoires.magic.LeviathanBite;
import com.arcanegrimoires.magic.LeviathanDeluge;
import com.arcanegrimoires.magic.MeteorShower;
import com.arcanegrimoires.magic.PhoenixMantle;
import com.arcanegrimoires.magic.SolarPillar;
import com.arcanegrimoires.magic.Supernova;
import com.arcanegrimoires.magic.SurfBoardEntity;
import com.arcanegrimoires.magic.TimeSpells;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class ArcaneScene {
    private static final Map<Integer, Avatar> AVATARS = new HashMap<>();
    private record StorageOpening(AbstractGrimoire book,int start){}
    private static final Map<Integer,StorageOpening> STORAGE_RIFTS=new HashMap<>();
    private static final List<CastView> EFFECTS = new ArrayList<>();
    private static final PressureBurstView PRESSURE_BURSTS=new PressureBurstView();
    private static final List<SaberCombatView> SABER_EFFECTS = new ArrayList<>();
    private static final Map<Integer, ThornBeastView.Leap> THORN_LEAPS = new HashMap<>();
    private static final Map<Integer, ThornBeastView> THORN_LASHES = new HashMap<>();
    private static final List<FallingMagic> DROPS = new ArrayList<>();
    private static final List<WallFlash> WALL_FLASHES = new ArrayList<>();
    private static final Map<Integer, Integer> MAGMA_STUNS = new HashMap<>();
    private static final Map<Integer, Integer> AGED_TARGETS = new HashMap<>();
    private static final LinkedHashMap<Integer, StasisView> STASIS_TARGETS = new LinkedHashMap<>();
    private static final LinkedHashMap<Long, TemporalLoopView> TEMPORAL_LOOPS = new LinkedHashMap<>();
    private static final LinkedHashMap<Long,BubblePrisonView> BUBBLE_PRISONS=new LinkedHashMap<>();
    private static final LinkedHashMap<Long,WaterShellView> WATER_SHELLS=new LinkedHashMap<>();
    private static final Map<Integer,AbyssWater.Frame> WATER_SHELL_HEADS=new HashMap<>();
    private record AccelerationKey(int caster,long sequence,int target){}
    private static final LinkedHashMap<AccelerationKey, AccelerationAbsorption> ACCELERATED = new LinkedHashMap<>();
    private static final LinkedHashMap<Integer, Integer> HEALING_PARADOXES = new LinkedHashMap<>();
    private static final LinkedHashMap<Integer, ForesightView> FORESIGHTS = new LinkedHashMap<>();
    private static final List<ForesightSpark> FORESIGHT_SPARKS = new ArrayList<>();
    private static final Map<SolarCast, SolarPillarView> SOLAR_PILLARS = new HashMap<>();
    private static final LinkedHashMap<MeteorCast, MeteorShowerView.Gate> METEOR_GATES = new LinkedHashMap<>();
    private static final LinkedHashMap<MeteorShot, MeteorShowerView.Flight> METEORS = new LinkedHashMap<>();
    private static final LinkedHashMap<NovaCast, SupernovaView> NOVAS = new LinkedHashMap<>();
    private static final LinkedHashMap<LeviathanCast, LeviathanBiteView> LEVIATHANS = new LinkedHashMap<>();
    private static final Map<LeviathanCast, LeviathanDelugeView> DELUGES = new HashMap<>();
    private static final Map<VortexCast, AbyssalVortexView> VORTICES = new HashMap<>();
    private static final Map<VortexCast, BlackHoleView> BLACK_HOLES = new HashMap<>();
    private static final Map<VortexCast, AtomicView> ATOMICS = new HashMap<>();
    private static final Map<VortexCast, RealityRiftView> REALITY_RIFTS = new HashMap<>();
    /** Which stretch of a cinematic counts: until the camera starts back, or until it has arrived. */
    private static final int AT_RETURN = 0, AT_END = 1;
    private static final Map<Integer,SurfDashView> SURFS = new HashMap<>();
    private static final List<WaterRemnant> REMNANTS = new ArrayList<>();
    /** Boards that are in view. They wait until the water of the world has been drawn. */
    private static final Map<Integer,SurfBoardEntity> BOARDS = new LinkedHashMap<>();
    private static final Map<Integer,BubblePrisonView.Head> VICTIM_HEADS = new HashMap<>();
    /** How much bigger than usual the prison has to be for its victim to fit in it. */
    private static final Map<Integer,Float> VICTIM_FITS = new HashMap<>();
    /** Who has just been let go by the water, and how long they had been in it. */
    private record Breath(float drowned, int start) {
        boolean whole() { return drowned > BubblePrison.END - BubblePrison.LAUNCH - 3; }
    }
    private static final int GASP = 8;
    private static final Map<Integer,Breath> BREATHS = new HashMap<>();
    static SurfDashView surfDash(Player player) { return SURFS.get(player.getId()); }
    public static boolean surfing(Player player) { return surfDash(player)!=null; }
    private record VortexCast(int caster, long sequence) {}
    private record LeviathanCast(int caster, long sequence) {}
    private record SolarCast(int caster, long sequence) {}
    private record NovaCast(int caster, long sequence) {}
    private record MeteorCast(int caster, long sequence) {}
    private record MeteorShot(int caster, long sequence, int index) {}
    private record WallFlash(Vec3 point, Vec3 facing, int start) {}
    private record ForesightSpark(int player, Vec3 point, int start) {}
    private static Entity noticeViewer;
    private static int noticeStart;
    private static ClientLevel world;
    private static int tick;
    private static RitualCinema ritual;
    private static int worldFrame;
    private static Vec3 bootCamera;
    private static float worldScaleX, worldScaleY;
    private static MultiBufferSource.BufferSource effectBuffers;

    private ArcaneScene() {}

    static final class Avatar {
        AbstractGrimoire first, second;
        int active;
        boolean open;
        int focus;
        int movement;
        com.arcanegrimoires.magic.BoundSpirit spirit;
        int seen = tick;
        Vec3 oldSurface = Vec3.ZERO, surface = Vec3.ZERO;
        float oldVisibility, visibility;
        /** 1 while standing with the book, 0 while a spell moves the arms. */
        float oldCalm = 1, calm = 1;
        /** Stance being left behind after swapping books. */
        AbstractGrimoire priorBook;
        int swapped = -100;
        final GrimoireCarry[] carry={new GrimoireCarry(),new GrimoireCarry()};
        CastView cast;
        CastView thermalCast;
        PhoenixMantleView phoenix;
        LiftView lift;
        int liftedAt = Integer.MIN_VALUE;

        AbstractGrimoire book() { return active == 1 && second != null ? second : first; }
    }

    static final class CastView {
        final ArcaneVisuals.SpellCue cue;
        final AbstractGrimoire book;
        final SpellVisual visual;
        final CastChoreography.Routine routine;
        final CocoonView cocoon;
        final IncendiarySpark spark;
        final ThermalBoost boost;
        final EmberWall wall;
        final WallInvocation wallInvocation;
        final MagmaLashView lash;
        final SolarCast solar;
        final NovaCast nova;
        final LeviathanCast deluge;
        final int start = tick;
        int contact;
        boolean lateContact;
        boolean impact;
        Vec3 hitPoint;
        float hitAge;

        CastView(ArcaneVisuals.SpellCue cue, AbstractGrimoire book) {
            this.cue = cue;
            this.book = book;
            visual = SpellVisual.get(book, cue.slot());
            routine = CastChoreography.routine(visual);
            cocoon = visual.shape() == SpellVisual.Shape.PETALS ? new CocoonView() : null;
            spark = visual.shape() == SpellVisual.Shape.FIRE_BOLTS && !cue.impact() ? new IncendiarySpark(cue) : null;
            boost = visual.shape() == SpellVisual.Shape.ROCKET && !cue.impact() ? new ThermalBoost(cue) : null;
            wall = visual.shape() == SpellVisual.Shape.FIRE_WALL && !cue.impact() ? new EmberWall(cue) : null;
            wallInvocation = wall == null ? null : new WallInvocation(cue);
            lash = visual.shape() == SpellVisual.Shape.MAGMA_WHIP && !cue.impact() ? new MagmaLashView(cue.facing()) : null;
            solar = visual.shape() == SpellVisual.Shape.SUN_BEAM ? new SolarCast(cue.player(), cue.sequence()) : null;
            nova = visual.shape() == SpellVisual.Shape.SUPERNOVA ? new NovaCast(cue.player(), cue.sequence()) : null;
            deluge = visual.shape() == SpellVisual.Shape.INVERTED_SEA ? new LeviathanCast(cue.player(), cue.sequence()) : null;
            contact = cue.heavy() ? start + visual.charge() + 4 : -1;
        }

        float age(float partial) {
            if (solar != null) {
                var pillar = SOLAR_PILLARS.get(solar);
                return pillar == null ? SolarPillar.DURATION : pillar.age(tick + partial);
            }
            if (nova != null) {
                var view = NOVAS.get(nova);
                return view == null ? Supernova.CHARGE + 20 : view.poseAge(tick + partial);
            }
            if (deluge != null) {
                var view = DELUGES.get(deluge);
                return view == null ? LeviathanDeluge.DURATION : view.age(tick + partial);
            }
            return tick - start + partial;
        }
        float poseAge(float partial) {
            float age = age(partial);
            if (visual.shape() == SpellVisual.Shape.HAMMER) { return StoneView.hammerPose(cue, age, tick + partial); }
            if (contact < 0) { return age; }
            int contactAge = contact - start;
            int pause = cue.slot() >= 5 ? 3 : 2;
            float elapsed = age - contactAge;
            if (lateContact && elapsed >= 0 && elapsed < pause + 17) {
                return visual.charge() + 5 + Math.max(0, elapsed - pause);
            }
            return age - Mth.clamp(elapsed, 0, pause);
        }

        void recordHeavyHit() {
            if (contact >= 0) { return; }
            contact = Math.max(tick, start + visual.charge() + 4);
            lateContact = contact > start + visual.charge() + 11;
        }
    }

    public static void register() {
        MistCurtainClient.register();
        AbyssModel.register();
        ComboView.register();
        ForbiddenView.register();
        DuelView.register();
        SecretView.register();
        PlayerFootLayer.register();
        ThornBeastLayer.register();
        IronwoodLayer.register();
        GraniteLayer.register();
        GaleLayer.register();
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.GaleVolley.ID, (cue, context) -> {
            selectWorld(context.client().level);
            if (world != null) GaleView.volley(cue,tick);
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.WindCue.ID, (cue, context) -> {
            selectWorld(context.client().level);
            if (world != null) GaleView.receive(cue, tick);
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.IceCue.ID, (cue, context) -> {
            selectWorld(context.client().level);
            if (world != null) WinterView.receive(cue, tick);
        });
        ArcaneBookArt.register();
        SteelScene.register();
        OrbitView.register();
        WellView.register();
        ImbueView.register();
        CollapseView.register();
        ForceView.register();
        RiseView.register();
        PlungeView.register();
        StoneView.register();
        CrimsonScene.register();
        GrimoireCarryLayer.register();
        VoidSwordLayer.register();
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.StorageRift.ID,(packet,context)->{
            selectWorld(context.client().level);
            var book=Grimoires.get(packet.book());
            if(world!=null&&book!=null)STORAGE_RIFTS.put(packet.player(),new StorageOpening(book,tick));
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.SurfState.ID,(packet,context)->{
            selectWorld(context.client().level);
            if (world==null) return;
            var old=SURFS.get(packet.player());
            if (packet.age()<0) {
                if(old!=null && old.sequence==packet.sequence()) { old.close(); SURFS.remove(packet.player()); }
            } else if(old!=null && old.sequence==packet.sequence()) old.sync(packet,tick);
            else {
                if(old!=null) old.close();
                SURFS.put(packet.player(),new SurfDashView(world,packet,tick));
            }
        });
        ChronostasisClient.register();
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.ChronoZone.ID, (packet, context) -> {
            selectWorld(context.client().level);
            ChronostasisClient.zone(context.client(), packet, tick);
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.ChronoPose.ID, (packet, context) -> {
            selectWorld(context.client().level);
            ChronostasisClient.pose(world, packet, tick);
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.ChronoSynchrony.ID, (packet, context) -> {
            selectWorld(context.client().level);
            ChronostasisClient.synchrony(world, packet, tick);
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.LoopAnchor.ID, (packet, context) -> {
            selectWorld(context.client().level);
            var previous=TEMPORAL_LOOPS.get(packet.id());
            Vec3 endpoint=previous!=null&&previous.cue().stage()==ArcaneVisuals.LoopStage.ANCHOR
                    &&packet.stage()==ArcaneVisuals.LoopStage.ANCHOR?previous.fallbackEndpoint(tick,0):packet.endpoint();
            TEMPORAL_LOOPS.put(packet.id(), new TemporalLoopView(packet,tick,endpoint));
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.BubbleCue.ID,(packet,context)->{
            selectWorld(context.client().level);
            if(world==null)return;
            if(packet.age()<0){release(BUBBLE_PRISONS.remove(packet.id()));return;}
            if(packet.age()>=BubblePrison.END)return;
            BUBBLE_PRISONS.put(packet.id(),new BubblePrisonView(packet,tick));
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.ShellCue.ID,(packet,context)->{
            selectWorld(context.client().level);
            if(world==null)return;
            if(packet.age()<0){
                var shell=WATER_SHELLS.remove(packet.id());
                var pop=shell==null?null:shell.burst(world.getEntity(packet.target()),WATER_SHELL_HEADS.get(packet.target()),tick);
                if(pop!=null)REMNANTS.add(pop);
                return;
            }
            if(packet.mode()<0||packet.mode()>com.arcanegrimoires.magic.WaterShell.ALLY)return;
            WATER_SHELLS.put(packet.id(),new WaterShellView(packet,tick));
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.LeviathanCue.ID, (packet, context) -> {
            selectWorld(context.client().level);
            if (packet.flight() < 8 || packet.flight() > LeviathanBite.MAX_FLIGHT
                    || !Float.isFinite(packet.progress()) || packet.progress() < 0 || packet.progress() > 1) { return; }
            if(world==null)return;
            var key = new LeviathanCast(packet.player(), packet.sequence());
            var previous = LEVIATHANS.put(key, new LeviathanBiteView(packet, tick));
            if(previous == null || previous.cue().stage() != packet.stage())
                LeviathanBiteView.impactParticles(world, packet);
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.DelugeState.ID, (packet, context) -> {
            selectWorld(context.client().level);
            var key = new LeviathanCast(packet.player(), packet.sequence());
            if (packet.age() < 0 || packet.age() >= LeviathanDeluge.DURATION) { DELUGES.remove(key); updateDelugeCamera(context.client()); return; }
            DELUGES.computeIfAbsent(key, ignored -> new LeviathanDelugeView(packet, tick)).sync(packet.age(), tick);
            updateDelugeCamera(context.client());
            if (packet.age() == LeviathanDeluge.DESCENT_TICKS && world != null && world.dimension() == Level.OVERWORLD
                    && world.hasChunkAt(BlockPos.containing(packet.center()))) {
                var lightning = EntityType.LIGHTNING_BOLT.create(world);
                if (lightning != null) {
                    // A local vanilla bolt supplies the flash and thunder without powering rods or cleaning copper.
                    int id = -1;
                    while (world.getEntity(id) != null) { id--; }
                    lightning.setId(id);
                    lightning.setVisualOnly(true);
                    lightning.moveTo(packet.center());
                    world.addEntity(lightning);
                }
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.VortexState.ID, (packet, context) -> {
            selectWorld(context.client().level);
            var key = new VortexCast(packet.player(), packet.sequence());
            if (packet.age() < 0 || packet.age() >= AbyssalVortex.DURATION) {
                var removed = VORTICES.remove(key);
                if (removed != null) { removed.close(); }
                return;
            }
            VORTICES.computeIfAbsent(key, ignored -> new AbyssalVortexView(packet, tick)).sync(packet.age(), tick);
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.BlackHoleState.ID, (packet, context) -> {
            selectWorld(context.client().level);
            var key = new VortexCast(packet.player(), packet.sequence());
            if (world == null || packet.age() < 0 || packet.age() >= BlackHole.DURATION) {
                var removed = BLACK_HOLES.remove(key);
                if (removed != null) { removed.close(removed.age(tick) < BlackHole.BANG); }
                return;
            }
            BLACK_HOLES.computeIfAbsent(key, ignored -> new BlackHoleView(packet, tick, world)).sync(packet.age(), tick);
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.AtomicState.ID, (packet, context) -> {
            selectWorld(context.client().level);
            var key = new VortexCast(packet.player(), packet.sequence());
            if (world == null || packet.age() < 0 || packet.age() >= AtomicCollapse.DURATION) {
                var removed = ATOMICS.remove(key);
                if (removed != null && removed.age(tick) < AtomicCollapse.BLAST) { removed.close(); }
                return;
            }
            ATOMICS.computeIfAbsent(key, ignored -> new AtomicView(packet, tick, world)).sync(packet.age(), tick);
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.RealityRiftState.ID, (packet, context) -> {
            selectWorld(context.client().level);
            var key = new VortexCast(packet.player(), packet.sequence());
            if (world == null || packet.age() < 0 || packet.age() >= RealityRift.DURATION) {
                var removed = REALITY_RIFTS.remove(key);
                if (removed != null) { removed.close(removed.age(tick) < RealityRift.CLOSE); }
                return;
            }
            REALITY_RIFTS.computeIfAbsent(key, ignored -> new RealityRiftView(packet, tick, world)).sync(packet.age(), tick);
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.Appearance.ID, (packet, context) -> {
            selectWorld(context.client().level);
            Avatar avatar = AVATARS.computeIfAbsent(packet.player(), id -> new Avatar());
            var shown = avatar.book();
            avatar.first = Grimoires.get(packet.first());
            avatar.second = Grimoires.get(packet.second());
            avatar.active = packet.active();
            if (shown != null && shown != avatar.book()) {
                avatar.priorBook = shown;
                avatar.swapped = tick;
            }
            avatar.open = packet.open();
            avatar.focus = net.minecraft.util.Mth.clamp(packet.focus(),0,2);
            avatar.movement = packet.movement();
            avatar.seen = tick;
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.SpellCue.ID, (packet, context) -> {
            selectWorld(context.client().level);
            AbstractGrimoire book = Grimoires.get(packet.book());
            if (book == null || packet.slot() < 0 || packet.slot() >= 8) { return; }
            var shape = SpellVisual.get(book, packet.slot()).shape();
            if (shape == SpellVisual.Shape.ICICLE || shape == SpellVisual.Shape.ICE_BRIDGE
                    || shape == SpellVisual.Shape.ICE_MIRROR || shape == SpellVisual.Shape.FREEZE_NOVA
                    || shape == SpellVisual.Shape.BLIZZARD || shape == SpellVisual.Shape.ICE_CROWN
                    || shape == SpellVisual.Shape.ICE_PRISM || shape == SpellVisual.Shape.AURORA) return;
            if (shape == SpellVisual.Shape.DRILL || shape == SpellVisual.Shape.HURRICANE) return; // WindCue controls the variable flight duration.
            if (packet.impact() && CrimsonScene.draws(shape)) { return; }
            if (packet.impact() && (shape == SpellVisual.Shape.FIRE_BOLTS || shape == SpellVisual.Shape.SUN_BEAM || shape == SpellVisual.Shape.STASIS
                    || shape == SpellVisual.Shape.METEORS || shape == SpellVisual.Shape.SUPERNOVA
                    || shape == SpellVisual.Shape.WATER_DRAGON || shape == SpellVisual.Shape.INVERTED_SEA
                    || shape == SpellVisual.Shape.ABYSSAL_VORTEX || shape == SpellVisual.Shape.SURF_WAVE
                    || shape == SpellVisual.Shape.BIG_BANG || shape == SpellVisual.Shape.SINGULARITY
                    || shape == SpellVisual.Shape.WATER_PRISON || shape == SpellVisual.Shape.WATER_SHIELD || shape == SpellVisual.Shape.PRESSURE_JET)) { return; }
            if (packet.impact() && !packet.contact() && shape == SpellVisual.Shape.FIRE_WALL) {
                WALL_FLASHES.add(new WallFlash(packet.target(), packet.facing(), tick));
                if (WALL_FLASHES.size() > 128) { WALL_FLASHES.removeFirst(); }
                return;
            }
            Avatar avatar = AVATARS.computeIfAbsent(packet.player(), id -> new Avatar());
            CastView view = new CastView(packet, book);
            if (packet.impact()) {
                if (avatar.cast == null || avatar.cast.cue.sequence() != packet.sequence()) { return; }
                if (packet.heavy()) { avatar.cast.recordHeavyHit(); }
                if (avatar.cast.hitPoint == null) {
                    avatar.cast.hitPoint = packet.target();
                    avatar.cast.hitAge = avatar.cast.age(0);
                }
                view.impact = true;
            } else {
                avatar.cast = view;
                TideGestures.cast(world, packet.player(), shape, tick);
                SecretView.drop(packet.player(), null, 3);
                if (CrimsonScene.draws(shape)) {
                    CrimsonScene.gesture(packet.player(), shape);
                    return;
                }
                if (shape == SpellVisual.Shape.GRAVITY_FLIGHT) { avatar.liftedAt = tick; }
                if (shape == SpellVisual.Shape.TORNADO || shape == SpellVisual.Shape.WIND_BLADES) return;
                if (shape == SpellVisual.Shape.SOMERSAULT || shape == SpellVisual.Shape.PRESSURE_RINGS
                        || shape == SpellVisual.Shape.WIND_SLASH || shape == SpellVisual.Shape.REPULSION) {
                    GaleLayer.cast(packet.player(), shape, tick);
                    return;
                }
                if (view.solar != null || view.nova != null || view.deluge != null || shape == SpellVisual.Shape.METEORS
                        || shape == SpellVisual.Shape.TEMPORAL_LOOP || shape == SpellVisual.Shape.TIME_CLOCK || shape == SpellVisual.Shape.WATER_DRAGON
                        || shape == SpellVisual.Shape.ABYSSAL_VORTEX || shape == SpellVisual.Shape.SURF_WAVE
                    || shape == SpellVisual.Shape.BIG_BANG || shape == SpellVisual.Shape.SINGULARITY
                        || shape == SpellVisual.Shape.WATER_PRISON || shape == SpellVisual.Shape.WATER_SHIELD || shape == SpellVisual.Shape.MIST
                        || shape == SpellVisual.Shape.PRESSURE_JET || shape == SpellVisual.Shape.WORLD_TREE) { return; }
                if (view.boost != null) { avatar.thermalCast = view; }
                if (shape == SpellVisual.Shape.PHOENIX) {
                    if (avatar.phoenix == null) { avatar.phoenix = new PhoenixMantleView(); }
                    avatar.phoenix.transform(packet, tick);
                    return;
                }
            }
            EFFECTS.add(view);
            if (EFFECTS.size() > 100) { EFFECTS.removeFirst(); }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.SaberCue.ID, (packet, context) -> {
            selectWorld(context.client().level);
            if (world == null || !Float.isFinite(packet.length()) || packet.length() < 0 || packet.length() > 32
                    || !Double.isFinite(packet.axis().lengthSqr()) || packet.axis().lengthSqr() < .5) return;
            SABER_EFFECTS.add(SaberCombatView.of(packet, tick, world));
            if (packet.effect() == ArcaneVisuals.SaberEffect.PLAYER_BEAM) ExcaliburWielder.release(packet, tick, world);
            if (SABER_EFFECTS.size() > 64) SABER_EFFECTS.removeFirst();
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.PillarFallCue.ID, (packet, context) -> {
            selectWorld(context.client().level);
            if (world != null) PillarFallView.add(packet, tick);
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.ThornLeap.ID, (packet, context) -> {
            selectWorld(context.client().level);
            if (world == null) return;
            int id = packet.player();
            switch (packet.phase()) {
                case RISE -> THORN_LEAPS.put(id, new ThornBeastView.Leap(tick, -1));
                case SLAM -> {
                    var flight = THORN_LEAPS.get(id);
                    THORN_LEAPS.put(id, new ThornBeastView.Leap(flight == null ? tick - 6 : flight.start(), tick));
                }
                case CANCEL -> THORN_LEAPS.remove(id);
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.ThornLash.ID, (packet, context) -> {
            selectWorld(context.client().level);
            if (world == null || !Double.isFinite(packet.forward().lengthSqr())) return;
            THORN_LASHES.put(packet.player(), new ThornBeastView(packet, tick));
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.PressureTrace.ID,(packet,context)->{
            selectWorld(context.client().level);
            if(world!=null)PRESSURE_BURSTS.accept(packet,tick);
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.SparkTrace.ID, (packet, context) -> {
            selectWorld(context.client().level);
            for (CastView effect : EFFECTS.reversed()) {
                if (effect.spark != null && effect.cue.player() == packet.player() && effect.cue.sequence() == packet.sequence()) {
                    effect.spark.accept(packet);
                    break;
                }
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.WallStamp.ID, (packet, context) -> {
            selectWorld(context.client().level);
            for (CastView effect : EFFECTS.reversed()) {
                if (effect.wallInvocation != null && effect.cue.player() == packet.player()
                        && effect.cue.sequence() == packet.sequence()) {
                    effect.wallInvocation.stamp(packet.point());
                    break;
                }
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.PhoenixState.ID, (packet, context) -> {
            selectWorld(context.client().level);
            if (packet.ticks() < 0 || packet.ticks() > PhoenixMantle.DURATION) { return; }
            Avatar avatar = AVATARS.computeIfAbsent(packet.player(), id -> new Avatar());
            if (avatar.phoenix == null && packet.ticks() > 0) { avatar.phoenix = new PhoenixMantleView(); }
            if (avatar.phoenix != null) { avatar.phoenix.sync(packet.ticks(), tick); }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.MagmaStun.ID, (packet, context) -> {
            selectWorld(context.client().level);
            if (packet.ticks() > 0 && packet.ticks() <= MagmaLash.STUN_TICKS) {
                MAGMA_STUNS.put(packet.entity(), tick + packet.ticks());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.AgingRay.ID, (packet, context) -> {
            selectWorld(context.client().level);
            if (world != null && packet.ticks() > 0 && packet.ticks() <= AdvancedSpells.AGE_RAY_TICKS) {
                AGED_TARGETS.put(packet.entity(), tick + packet.ticks());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.Stasis.ID, (packet, context) -> {
            selectWorld(context.client().level);
            if (world == null || packet.age() > TimeSpells.STASIS_TICKS
                    || !Float.isFinite(packet.size()) || packet.size() < .66F || packet.size() > 2.65F) { return; }
            if (packet.stage() == ArcaneVisuals.StasisStage.CANCEL) {
                STASIS_TARGETS.remove(packet.target());
                return;
            }
            var view = STASIS_TARGETS.get(packet.target());
            if (view == null || packet.stage() == ArcaneVisuals.StasisStage.START) {
                view = new StasisView(packet, tick);
                STASIS_TARGETS.put(packet.target(), view);
                if (STASIS_TARGETS.size() > 96) { STASIS_TARGETS.pollFirstEntry(); }
            }
            view.accept(packet, tick);
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.Acceleration.ID, (packet, context) -> {
            selectWorld(context.client().level);
            if (world == null || packet.caster()!=packet.target()&&!packet.tactical()) { return; }
            var key=new AccelerationKey(packet.caster(),packet.sequence(),packet.target());
            ACCELERATED.put(key,new AccelerationAbsorption(packet,tick));
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.Paradox.ID, (packet, context) -> {
            selectWorld(context.client().level);
            if (world != null) {
                HEALING_PARADOXES.put(packet.player(), tick);
                if (HEALING_PARADOXES.size() > 96) { HEALING_PARADOXES.pollFirstEntry(); }
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.ForesightOrbit.ID, (packet, context) -> {
            selectWorld(context.client().level);
            if (world == null || packet.ticks() > Foresight.DURATION || packet.charges() > Foresight.CHARGES) { return; }
            if (packet.ticks() > 0 && packet.charges() > 0) {
                FORESIGHTS.put(packet.player(), new ForesightView(tick + packet.ticks(), packet.charges()));
                if (FORESIGHTS.size() > 96) { FORESIGHTS.pollFirstEntry(); }
            } else {
                FORESIGHTS.remove(packet.player());
            }
            if (packet.spent() != null) {
                FORESIGHT_SPARKS.add(new ForesightSpark(packet.player(), packet.spent(), tick));
                if (FORESIGHT_SPARKS.size() > 96) { FORESIGHT_SPARKS.removeFirst(); }
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.ForesightNotice.ID, (packet, context) -> {
            selectWorld(context.client().level);
            var player = context.client().player;
            if (player != null && player.isAlive()) {
                noticeViewer = player;
                noticeStart = tick;
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.SolarState.ID, (packet, context) -> {
            selectWorld(context.client().level);
            if (world == null || packet.age() < -1 || packet.age() > SolarPillar.DURATION) { return; }
            var key = new SolarCast(packet.player(), packet.sequence());
            if (packet.age() == -1) {
                SOLAR_PILLARS.remove(key);
                return;
            }
            if (packet.age() == SolarPillar.DURATION) {
                var spent = SOLAR_PILLARS.get(key);
                if (spent != null) { spent.expire(tick); }
                return;
            }
            SOLAR_PILLARS.computeIfAbsent(key, ignored -> new SolarPillarView(packet.point())).sync(packet.age(), tick);
            if (packet.age() < SolarPillar.CHARGE_TICKS && world.getEntity(packet.player()) instanceof AbstractClientPlayer player) {
                Avatar avatar = AVATARS.computeIfAbsent(packet.player(), ignored -> new Avatar());
                if (avatar.cast == null || avatar.cast.cue.sequence() < packet.sequence()) {
                    var cue = new ArcaneVisuals.SpellCue(packet.player(), "ash_flame", 6, packet.sequence(), false, false,
                            false, player.getEyePosition(), player.getLookAngle(), packet.point(), List.of());
                    avatar.cast = new CastView(cue, Grimoires.get(cue.book()));
                }
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.MeteorGate.ID, (packet, context) -> {
            selectWorld(context.client().level);
            if (world == null || packet.age() > MeteorShower.CHANNEL_TICKS) { return; }
            var key = new MeteorCast(packet.player(), packet.sequence());
            var gate = METEOR_GATES.computeIfAbsent(key, ignored -> new MeteorShowerView.Gate(packet, tick));
            if (!packet.open()) { gate.close(tick, MeteorShower.frame(packet.feet(), packet.pitch(), packet.yaw())); }
            if (METEOR_GATES.size() > 96) { METEOR_GATES.pollFirstEntry(); }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.MeteorFlight.ID, (packet, context) -> {
            selectWorld(context.client().level);
            if (world == null || packet.index() >= MeteorShower.SHOTS) { return; }
            var shot = new MeteorShot(packet.player(), packet.sequence(), packet.index());
            var flown = METEORS.get(shot);
            METEORS.put(shot, new MeteorShowerView.Flight(packet, tick, flown == null ? null : flown.cue().point()));
            if (METEORS.size() > 192) { METEORS.pollFirstEntry(); }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.NovaCue.ID, (packet, context) -> {
            selectWorld(context.client().level);
            if (world == null || packet.charge() > Supernova.CHARGE || packet.duration() > Supernova.CHARGE) { return; }
            var key = new NovaCast(packet.player(), packet.sequence());
            if (packet.stage() == ArcaneVisuals.NovaStage.CANCEL) {
                NOVAS.remove(key);
                return;
            }
            NOVAS.put(key, new SupernovaView(packet, tick));
            if (packet.stage() == ArcaneVisuals.NovaStage.CHARGE) { NovaFlipbook.preload(); }
            if (NOVAS.size() > 80) { NOVAS.pollFirstEntry(); }
            if (packet.stage() == ArcaneVisuals.NovaStage.CHARGE
                    && world.getEntity(packet.player()) instanceof AbstractClientPlayer player) {
                Avatar avatar = AVATARS.computeIfAbsent(packet.player(), ignored -> new Avatar());
                if (avatar.cast == null || avatar.cast.cue.sequence() < packet.sequence()) {
                    var cue = new ArcaneVisuals.SpellCue(packet.player(), "ash_flame", Supernova.SLOT, packet.sequence(),
                            false, false, false, player.getEyePosition(), player.getLookAngle(), packet.target(), List.of());
                    avatar.cast = new CastView(cue, Grimoires.get(cue.book()));
                }
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ArcaneVisuals.AirDrop.ID, (packet, context) -> {
            selectWorld(context.client().level);
            AbstractGrimoire book = Grimoires.get(packet.book());
            if (book == null || packet.flight() < 1 || packet.flight() > 100 || packet.delay() < 0 || packet.delay() > 200) { return; }
            DROPS.add(new FallingMagic(packet, book, tick));
            if (DROPS.size() > 160) { DROPS.removeFirst(); }
        });
        ClientTickEvents.END_CLIENT_TICK.register(ArcaneScene::update);
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (!(entity instanceof SurfBoardEntity board) || level != world) { return; }
            Vec3 viewer = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            // Farther away it may only have left the range of the viewer.
            if (board.position().distanceToSqr(viewer) < 48 * 48) { REMNANTS.add(new BoardMeltView(board.position(), board.getYRot(), board.getId(), tick)); }
        });
        EdenScene.register();
        StranglingRootsView.register();
        GrappleView.register();
        ThornDartView.register();
        SporeFieldView.register();
        WorldRenderEvents.BEFORE_ENTITIES.register(context -> {
            worldFrame++;
            RiftShaders.settle(worldFrame);
            BangShaders.settle(context);
            WATER_SHELL_HEADS.clear();
            VICTIM_HEADS.clear();
            bootCamera = context.world() == world ? context.camera().getPosition() : null;
        });
        // The blast goes over the clouds of the sky, so it waits until the world is finished.
        WorldRenderEvents.LAST.register(context -> {
            if (world != null && context.world() == world && !NOVAS.isEmpty()) {
                NovaFlipbook.render(context, NOVAS.values(), tick);
            }
            if (world != null && context.world() == world) { BangFlipbook.render(context, tick); }
        });
        WorldRenderEvents.AFTER_ENTITIES.register(context -> {
            bootCamera = null;
            if (world == null || context.world() != world || context.matrixStack() == null || context.consumers() == null) { return; }
            var stack = context.matrixStack();
            var buffers = context.consumers();
            var eye = context.camera().getPosition();
            worldScaleX = context.projectionMatrix().m00();
            worldScaleY = context.projectionMatrix().m11();
            float partial = context.tickCounter().getGameTimeDeltaPartialTick(true);
            stack.pushPose();
            stack.translate(-eye.x, -eye.y, -eye.z);
            boolean phoenix = AVATARS.values().stream().anyMatch(avatar -> avatar.phoenix != null);
            boolean lifted = AVATARS.values().stream().anyMatch(avatar -> avatar.lift != null);
            if (ExcaliburWielder.visible() || PillarFallView.visible() || !THORN_LASHES.isEmpty() || !EFFECTS.isEmpty() || !SABER_EFFECTS.isEmpty() || SaberView.visible() || PRESSURE_BURSTS.active() || !DROPS.isEmpty() || !WALL_FLASHES.isEmpty() || !MAGMA_STUNS.isEmpty()
                    || !AGED_TARGETS.isEmpty() || !STASIS_TARGETS.isEmpty() || !ACCELERATED.isEmpty() || !HEALING_PARADOXES.isEmpty()
                    || !FORESIGHTS.isEmpty() || !FORESIGHT_SPARKS.isEmpty()
                    || !SOLAR_PILLARS.isEmpty()
                    || !METEOR_GATES.isEmpty() || !METEORS.isEmpty()
                    || !NOVAS.isEmpty() || !TEMPORAL_LOOPS.isEmpty() || !BUBBLE_PRISONS.isEmpty() || !WATER_SHELLS.isEmpty() || !LEVIATHANS.isEmpty() || !DELUGES.isEmpty()
                    || !VORTICES.isEmpty() || !BLACK_HOLES.isEmpty() || !ATOMICS.isEmpty() || !REALITY_RIFTS.isEmpty() || !SURFS.isEmpty() || !STORAGE_RIFTS.isEmpty()
                    || SteelScene.visible() || CrimsonScene.visible() || ChronostasisClient.hasZones() || EdenScene.visible() || StranglingRootsView.visible() || GrappleView.visible() || ThornDartView.visible() || WinterView.visible() || GaleView.visible() || StoneView.visible() || WeightView.visible() || OrbitView.visible() || WellView.visible() || ImbueView.visible() || CollapseView.visible() || RiseView.visible() || PlungeView.visible() || lifted || phoenix) {
                if (effectBuffers == null) {
                    var materials = new LinkedHashMap<RenderType, ByteBufferBuilder>();
                    materials.put(RenderType.debugQuads(), new ByteBufferBuilder(4096));
                    materials.put(RiftShaders.SPACE, new ByteBufferBuilder(4096));
                    materials.put(AshFire.PIGMENT, new ByteBufferBuilder(65536));
                    materials.put(RenderType.lightning(), new ByteBufferBuilder(65536));
                    materials.put(AshFire.LIGHT, new ByteBufferBuilder(65536));
                    materials.put(RiftShaders.ORB, new ByteBufferBuilder(1536));
                    materials.put(RiftShaders.GLOW, new ByteBufferBuilder(4096));
                    effectBuffers = MultiBufferSource.immediateWithBuffers(materials, new ByteBufferBuilder(256));
                }
                var mesh = new ArcaneMesh(stack, effectBuffers.getBuffer(RenderType.lightning()));
                var dark = new ArcaneMesh(stack, effectBuffers.getBuffer(RenderType.debugQuads()));
                for (var effect : SABER_EFFECTS) effect.rubble(stack, buffers, tick + partial);
                PillarFallView.render(stack, buffers, eye, world, tick + partial);
                if ((PillarFallView.visible() || ExcaliburWielder.visible() || !SABER_EFFECTS.isEmpty()) && buffers instanceof MultiBufferSource.BufferSource pending) {
                    // The sword in the hand has to be there before its light, or it would go over it.
                    pending.endBatch(net.minecraft.client.renderer.Sheets.translucentCullBlockSheet());
                    pending.endBatch(net.minecraft.client.renderer.Sheets.translucentItemSheet());
                    pending.endBatch(net.minecraft.client.renderer.Sheets.cutoutBlockSheet());
                    if (PillarFallView.visible()) for (var layer : RenderType.chunkBufferLayers()) pending.endBatch(layer);
                }
                var ash = new AshFire(stack, effectBuffers, eye);
                var saberMesh = mesh.twoSided();
                ThornDartView.render(dark, saberMesh, eye, partial);
                EdenScene.render(stack, buffers, context.projectionMatrix(), saberMesh, dark, eye, partial);
                THORN_LASHES.forEach((id, lash) -> {
                    if (world.getEntity(id) instanceof AbstractClientPlayer player && !player.isInvisible()
                            && player.distanceToSqr(eye) < 64 * 64 && com.arcanegrimoires.magic.ThornBeast.active(player)) {
                        lash.renderSpin(saberMesh, player.getPosition(partial), tick + partial);
                        if (player != Minecraft.getInstance().player || context.camera().isDetached()) {
                            lash.renderTrail(saberMesh, eye, tick + partial, false);
                        }
                    }
                });
                // Without depth, so that the lights that cross do not cut each other.
                var saberLight = new SaberView.Brush(ash.light, ash.pigment, eye);
                SaberView.render(saberLight, partial);
                ExcaliburWielder.render(saberLight, partial);
                for (var effect : SABER_EFFECTS) {
                    if (effect.cue().origin().distanceToSqr(eye) <= 88 * 88) effect.render(saberLight, tick + partial);
                }
                ChronostasisClient.render(stack,effectBuffers,mesh.twoSided(),dark.twoSided(),eye,tick,partial);
                STORAGE_RIFTS.forEach((id,opening)->{
                    var entity=world.getEntity(id);
                    if(!(entity instanceof AbstractClientPlayer p)||!p.isAlive()||p.isInvisible())return;
                    float age=tick-opening.start()+partial;
                    float amount=GrimoireCarry.ease(age/3F)*(1-GrimoireCarry.ease((age-8)/6F));
                    Vec3 look=p.getViewVector(partial);
                    Vec3 pos=p.getEyePosition(partial).add(look.scale(1.12)).add(0,-.14,0);
                    stack.pushPose();stack.translate(pos.x,pos.y,pos.z);
                    stack.mulPose(new org.joml.Quaternionf().rotationY((float)Math.atan2(look.x,look.z)));
                    stack.scale(.60F,.60F,.60F);
                    DimensionalRift.draw(stack,effectBuffers,opening.book().color,amount,age);
                    stack.popPose();
                });
                if (!BLACK_HOLES.isEmpty() || !ATOMICS.isEmpty()) {
                    var glow = mesh.twoSided();
                    var shadow = dark.twoSided();
                    for (var hole : BLACK_HOLES.values()) {
                        hole.render(stack, effectBuffers, ash.light, shadow, eye, world.getEntity(hole.caster()), tick, partial);
                    }
                    for (var strike : ATOMICS.values()) {
                        strike.render(stack, effectBuffers, glow, shadow, eye, world.getEntity(strike.caster()), tick, partial);
                    }
                }
                for (var rift : REALITY_RIFTS.values()) {
                    rift.render(stack, effectBuffers, mesh.twoSided(), dark, eye, world.getEntity(rift.caster()), tick, partial, worldFrame);
                }
                if (!TEMPORAL_LOOPS.isEmpty()) {
                    var anchors = mesh.twoSided();
                    for (var loop : TEMPORAL_LOOPS.values()) {
                        loop.render(anchors, dark.twoSided(), world.getEntity(loop.cue().target()),
                                world.getEntity(loop.cue().caster()), eye, tick, partial);
                    }
                }
                for (CastView effect : EFFECTS) {
                    var caster = world.getEntity(effect.cue.player());
                    if (effect.cue.origin().distanceToSqr(eye) < 80 * 80
                            || caster != null && caster.distanceToSqr(eye) < 48 * 48) {
                        if (effect.cocoon != null) {
                            if (caster != null && caster.isAlive())
                                effect.cocoon.render(stack, effectBuffers, caster, effect.age(partial), partial);
                        } else if (effect.spark != null) {
                            effect.spark.render(ash, effect.age(partial));
                        } else if (effect.boost != null) {
                            var player = caster instanceof AbstractClientPlayer clientPlayer ? clientPlayer : null;
                            effect.boost.render(ash, player, effect.age(partial), partial, worldFrame);
                        } else if (effect.wall != null) {
                            float age = effect.age(partial);
                            effect.wallInvocation.render(ash, age, caster, world, partial, worldFrame);
                            if (age >= FireSpells.WALL_START_TICKS) {
                                effect.wall.render(ash, age - FireSpells.WALL_START_TICKS);
                            }
                        } else if (effect.lash != null) {
                            effect.lash.render(ash, effect, caster, world, partial, worldFrame);
                        } else if (!effect.impact && StellarVoidView.handles(effect.visual.shape())) {
                            StellarVoidView.render(stack, effectBuffers, mesh.twoSided(), dark.twoSided(), effect, eye, caster, world, partial);
                        } else {
                            SpellEffectsRenderer.render(mesh, dark, effect, partial, caster == null ? null : caster.getEyePosition(partial));
                        }
                    }
                }
                for (FallingMagic drop : DROPS) {
                    if (drop.cue().impact().distanceToSqr(eye) < 80 * 80) {
                        drop.render(mesh, dark, tick - drop.start() + partial);
                    }
                }
                for (WallFlash flash : WALL_FLASHES) {
                    if (flash.point.distanceToSqr(eye) < 64 * 64) {
                        EmberWall.flash(ash, flash.point, flash.facing, tick - flash.start + partial);
                    }
                }
                for (SolarPillarView pillar : SOLAR_PILLARS.values()) {
                    pillar.render(ash, tick + partial);
                }
                METEOR_GATES.forEach((key, gate) -> gate.render(ash, world.getEntity(key.caster()), tick, partial));
                for (var meteor : METEORS.values()) {
                    meteor.render(ash, tick - meteor.start() + partial);
                }
                SteelScene.render(mesh.twoSided(), dark, eye, partial);
                CrimsonScene.render(ash.light, ash.pigment, dark, eye, partial);
                NOVAS.forEach((key, nova) -> nova.render(ash, mesh, dark, eye, world.getEntity(key.caster()), tick, partial));
                MAGMA_STUNS.forEach((id, end) -> {
                    var target = world.getEntity(id);
                    float remaining = end - tick - partial;
                    if (remaining > 0 && target != null && target.isAlive() && !target.isInvisible()
                            && target.distanceToSqr(eye) < 48 * 48) {
                        MagmaLashView.stunRing(ash, target, partial, remaining);
                    }
                });
                if (!AGED_TARGETS.isEmpty() || !STASIS_TARGETS.isEmpty() || !ACCELERATED.isEmpty() || !HEALING_PARADOXES.isEmpty()
                        || !FORESIGHTS.isEmpty() || !FORESIGHT_SPARKS.isEmpty()) {
                    var rotation = context.camera().rotation();
                    var x = rotation.transform(new Vector3f(1, 0, 0));
                    var y = rotation.transform(new Vector3f(0, 1, 0));
                    Vec3 right = new Vec3(x.x, x.y, x.z), up = new Vec3(y.x, y.y, y.z);
                    AGED_TARGETS.forEach((id, end) -> {
                        var target = world.getEntity(id);
                        float remaining = end - tick - partial;
                        if (remaining > 0 && target != null && target.isAlive() && target.distanceToSqr(eye) < 56 * 56) {
                            Vec3 head = target.getPosition(partial).add(0, target.getBbHeight(), 0);
                            AgingHourglass.render(dark, head, right, up, remaining);
                        }
                    });
                    STASIS_TARGETS.forEach((id, view) -> view.render(mesh, dark, world.getEntity(id), eye, right, up, tick, partial));
                    ACCELERATED.forEach((key, view) -> {
                        view.render(mesh.twoSided(),world.getEntity(key.target()),eye,right,up,partial,tick);
                    });
                    HEALING_PARADOXES.forEach((id, start) -> {
                        if (world.getEntity(id) instanceof AbstractClientPlayer player) {
                            ParadoxView.render(mesh, player, eye, right, up, tick - start + partial, partial);
                        }
                    });
                    FORESIGHTS.forEach((id, orbit) -> {
                        if (world.getEntity(id) instanceof AbstractClientPlayer player) {
                            orbit.render(mesh, player, eye, right, up, tick, partial);
                        }
                    });
                    for (var spark : FORESIGHT_SPARKS) {
                        if (spark.point.distanceToSqr(eye) < 48 * 48) {
                            ForesightView.spark(mesh, spark.point, right, up, tick - spark.start + partial);
                        }
                    }
                }
                if (phoenix) {
                    for (var player : world.players()) {
                        Avatar avatar = avatar(player);
                        if (avatar != null && avatar.phoenix != null && player.isAlive() && !player.isSpectator()
                                && player.distanceToSqr(eye) < 80 * 80) {
                            avatar.phoenix.render(ash, player, tick, partial, worldFrame);
                        }
                    }
                }

                IceAgeView.render(dark,saberMesh,world,eye,tick,partial);
                WinterView.render(stack,effectBuffers,saberMesh,world,eye,tick,partial);
                GaleView.render(stack, effectBuffers, saberMesh, eye, tick, partial);
                StoneView.render(stack, effectBuffers, saberMesh, eye, tick, partial);
                GrappleView.render(stack, effectBuffers, saberMesh, eye, partial);
                StranglingRootsView.render(stack, effectBuffers, saberMesh, eye, partial);
                if (lifted) {
                    for (var entry : AVATARS.entrySet()) {
                        var avatar = entry.getValue();
                        if (avatar.lift != null && world.getEntity(entry.getKey()) instanceof AbstractClientPlayer player) {
                            avatar.lift.render(stack, effectBuffers, dark.twoSided(), player, avatar.oldSurface.lerp(avatar.surface, partial), eye, tick, partial);
                        }
                    }
                }
                OrbitView.render(stack, effectBuffers, dark.twoSided(), world, eye, tick, partial);
                WellView.render(stack, effectBuffers, saberMesh, dark, world, eye, tick, partial);
                ImbueView.render(stack, effectBuffers, dark.twoSided(), world, eye, tick, partial);
                CollapseView.render(stack, effectBuffers, dark.twoSided(), world, eye, tick, partial);
                RiseView.render(stack, effectBuffers, dark.twoSided(), world, eye, tick, partial);
                PlungeView.render(stack, effectBuffers, dark.twoSided(), world, eye, tick, partial);
                WeightView.render(saberMesh, dark.twoSided(), world, context.camera().isDetached() ? null : context.camera().getEntity(), eye, partial);
                effectBuffers.endBatch();
            }
            stack.popPose();
        });
        // The sea and the rivers are drawn after the entities, and would wash out anything of ours in front of them.
        WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> {
            if (world != null && context.world() == world && context.matrixStack() != null) {
                water(context.matrixStack(), context.camera().getPosition(), context.tickCounter().getGameTimeDeltaPartialTick(true));
            }
            BOARDS.clear();
        });
    }

    /** Everything of Mareas Abisales, in one go. */
    private static void water(PoseStack stack, Vec3 eye, float partial) {
        if (!PRESSURE_BURSTS.active() && SURFS.isEmpty() && BOARDS.isEmpty() && REMNANTS.isEmpty() && WATER_SHELLS.isEmpty() && BUBBLE_PRISONS.isEmpty()
                && LEVIATHANS.isEmpty() && VORTICES.isEmpty() && DELUGES.isEmpty()) { return; }
        stack.pushPose();
        stack.translate(-eye.x, -eye.y, -eye.z);
        var water = new TideBlocks(stack, eye, tick + partial);
        DELUGES.forEach((key, view) -> view.render(water, world.getEntity(key.caster()), tick, partial));
        VORTICES.values().forEach(view -> view.render(water, tick, partial));
        LEVIATHANS.values().forEach(view -> view.render(water, tick, partial));
        SURFS.values().forEach(view -> view.render(water, tick, partial));
        BOARDS.values().forEach(board -> SurfBoardRenderer.draw(water, board, partial));
        REMNANTS.forEach(view -> view.render(water, tick, partial));
        WATER_SHELLS.values().forEach(view -> view.render(water, world.getEntity(view.cue().target()), WATER_SHELL_HEADS.get(view.cue().target()), tick, partial));
        BUBBLE_PRISONS.values().forEach(view -> view.render(water, world.getEntity(view.cue().target()), VICTIM_HEADS.get(view.cue().target()), fit(view), tick, partial));
        water.finish();
        if (PRESSURE_BURSTS.active()) {
            var jets = new AbyssWater(stack, eye, tick + partial);
            PRESSURE_BURSTS.render(jets, tick, partial);
            jets.finish();
        }
        stack.popPose();
    }

    static void show(SurfBoardEntity board) { BOARDS.put(board.getId(), board); }

    /** The light of Excalibur on the eyes of whoever is in its way. */
    public static float saberGlare(float partial) {
        if (SABER_EFFECTS.isEmpty()) return 0;
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        float glare = 0;
        for (var effect : SABER_EFFECTS) glare = Math.max(glare, effect.glare(eye, tick + partial));
        return glare;
    }

    static void selectWorld(ClientLevel level) {
        if (world != level) {
            clear();
            world = level;
        }
    }

    private static void update(Minecraft client) {
        selectWorld(client.level);
        if (world == null || client.isPaused()) { return; }
        tick++;
        GaleLayer.update(tick, world);
        GaleLayer.sprint(client);
        WinterView.update(world,tick);
        GaleView.update(world, tick);
        StoneView.update(world, tick);
        PRESSURE_BURSTS.update(tick);
        SteelScene.update(world);
        CrimsonScene.update(world);
        SABER_EFFECTS.removeIf(effect -> effect.finished(tick));
        for (var effect : SABER_EFFECTS) effect.tick(world, tick);
        ExcaliburWielder.tick(world, tick);
        PillarFallView.update(world, tick);
        SaberView.update(world);
        THORN_LEAPS.entrySet().removeIf(entry -> entry.getValue().expired(tick)
                || !(world.getEntity(entry.getKey()) instanceof Player player) || !player.isAlive());
        THORN_LASHES.values().removeIf(lash -> lash.expired(tick));
        STORAGE_RIFTS.entrySet().removeIf(e->tick-e.getValue().start()>=14);
        ChronostasisClient.tick(client, world, tick);
        EFFECTS.removeIf(effect -> effect.age(0) > (effect.impact ? 14 : effect.visual.duration()));
        for (CastView effect : EFFECTS) {
            if (effect.boost != null) {
                var entity = world.getEntity(effect.cue.player());
                effect.boost.tick(entity instanceof AbstractClientPlayer player ? player : null, effect.age(0), worldFrame);
            }
        }
        DROPS.removeIf(drop -> drop.finished(tick));
        WALL_FLASHES.removeIf(flash -> tick - flash.start >= EmberWall.FLASH_TICKS);
        MAGMA_STUNS.values().removeIf(end -> end <= tick);
        AGED_TARGETS.values().removeIf(end -> end <= tick);
        STASIS_TARGETS.values().removeIf(view -> view.finished(tick));
        TEMPORAL_LOOPS.values().removeIf(view -> view.finished(tick));
        BUBBLE_PRISONS.values().removeIf(view->{
            var target=world.getEntity(view.cue().target());
            if(target!=null&&!target.isAlive()){release(view);return true;}
            return view.finished(tick);
        });
        WATER_SHELLS.values().removeIf(view->{var target=world.getEntity(view.cue().target());return view.expired(tick)||target!=null&&!target.isAlive();});
        ACCELERATED.entrySet().removeIf(entry -> {
            var target = world.getEntity(entry.getKey().target());
            return entry.getValue().finished(tick) || target != null && !target.isAlive();
        });
        HEALING_PARADOXES.values().removeIf(start -> tick - start >= ParadoxView.DURATION);
        FORESIGHTS.entrySet().removeIf(entry -> {
            var player = world.getEntity(entry.getKey());
            return tick >= entry.getValue().end() || player != null && !player.isAlive();
        });
        FORESIGHT_SPARKS.removeIf(spark -> tick - spark.start >= ForesightView.SPARK_TICKS);
        if (noticeViewer != null && (noticeViewer != client.player || !noticeViewer.isAlive()
                || tick - noticeStart >= Foresight.NOTICE_TICKS)) { noticeViewer = null; }
        SOLAR_PILLARS.values().removeIf(pillar -> pillar.stale(tick));
        METEOR_GATES.values().removeIf(gate -> gate.finished(tick));
        METEORS.values().removeIf(meteor -> meteor.finished(tick));
        NOVAS.values().removeIf(nova -> nova.finished(tick));
        LEVIATHANS.values().removeIf(bite -> bite.finished(tick));
        DELUGES.values().removeIf(deluge -> deluge.finished(tick));
        DELUGES.forEach((key, deluge) -> TideGestures.deluge(world, key.caster(), deluge.age(tick)));
        TideGestures.tick(world, tick);
        updateDelugeCamera(client);
        SURFS.values().removeIf(surf->{ if(surf.update(tick)) return false; surf.close(); return true; });
        REMNANTS.removeIf(remnant -> remnant.finished(tick));
        BREATHS.values().removeIf(breath -> tick - breath.start >= GASP);
        VORTICES.values().removeIf(vortex -> {
            if (!vortex.finished(tick)) { return false; }
            vortex.close();
            return true;
        });
        BLACK_HOLES.values().removeIf(hole -> {
            hole.update(world, tick);
            if (!hole.finished(tick)) { return false; }
            hole.close(false);
            return true;
        });
        ATOMICS.values().removeIf(strike -> {
            strike.update(tick);
            return strike.finished(tick);
        });
        REALITY_RIFTS.values().removeIf(rift -> {
            rift.update(world, tick);
            return rift.finished(tick);
        });
        ritual = RitualCinema.update(ritual, client, tick);
        ImbueView.tick(world, tick);
        CollapseView.tick(world, tick);
        GroundCracks.tick(tick);
        updateSpellCamera(client);
        CasterGesture.tick(tick);
        OrbitView.tick(world, tick);
        WellView.tick(world, tick);
        RiseView.tick(world, tick);
        PlungeView.tick(world, tick);
        for (var iterator = AVATARS.entrySet().iterator(); iterator.hasNext();) {
            var entry = iterator.next();
            Entity entity = world.getEntity(entry.getKey());
            Avatar avatar = entry.getValue();
            if (entity instanceof AbstractClientPlayer player) {
                avatar.seen = tick;
                if (avatar.thermalCast != null && avatar.thermalCast.age(0) > avatar.thermalCast.visual.duration()) {
                    avatar.thermalCast = null;
                }
                if (avatar.phoenix != null) {
                    if (!player.isAlive() || avatar.phoenix.finished(tick)) { avatar.phoenix = null; }
                }
                GrimoireCarryLayer.tick(avatar,player);
                boolean casting = avatar.cast != null && CastChoreography.active(avatar.cast, avatar.cast.poseAge(0), 0);
                avatar.oldCalm = avatar.calm;
                avatar.calm = net.minecraft.util.Mth.lerp(.3F, avatar.calm, casting ? 0 : 1);
                avatar.oldSurface = avatar.surface;
                avatar.surface = avatar.surface.lerp(ProceduralPlayerPose.surface(player, avatar.movement), .28);
                avatar.lift = LiftView.update(avatar.lift, player, avatar.movement, avatar.liftedAt == tick - 1, world, tick);
            } else if (tick - avatar.seen > 30) {
                iterator.remove();
            }
        }
    }

    public static void clear() {
        world = null;
        tick = 0;
        ritual = null;
        worldFrame = 0;
        bootCamera = null;
        worldScaleX = worldScaleY = 0;
        AVATARS.clear();
        STORAGE_RIFTS.clear();
        EFFECTS.clear();
        GaleLayer.clear();
        WinterView.clear();
        GaleView.clear();
        StoneView.clear();
        PRESSURE_BURSTS.clear();
        SABER_EFFECTS.clear();
        PillarFallView.clear();
        THORN_LASHES.clear();
        THORN_LEAPS.clear();
        SaberView.clear();
        ExcaliburWielder.clear();
        DROPS.clear();
        WALL_FLASHES.clear();
        MAGMA_STUNS.clear();
        AGED_TARGETS.clear();
        STASIS_TARGETS.clear();
        TEMPORAL_LOOPS.clear();
        BUBBLE_PRISONS.clear();
        WATER_SHELLS.clear();
        WATER_SHELL_HEADS.clear();
        ACCELERATED.clear();
        HEALING_PARADOXES.clear();
        FORESIGHTS.clear();
        FORESIGHT_SPARKS.clear();
        noticeViewer = null;
        SOLAR_PILLARS.clear();
        METEOR_GATES.clear();
        METEORS.clear();
        NOVAS.clear();
        LEVIATHANS.clear();
        DELUGES.clear();
        LeviathanCinema.restore(Minecraft.getInstance());
        VORTICES.values().forEach(AbyssalVortexView::close);
        SURFS.values().forEach(SurfDashView::close);
        SURFS.clear();
        REMNANTS.clear();
        VICTIM_FITS.clear();
        BOARDS.clear();
        BREATHS.clear();
        TideGestures.clear();
        VORTICES.clear();
        BLACK_HOLES.values().forEach(BlackHoleView::close);
        BLACK_HOLES.clear();
        ATOMICS.values().forEach(AtomicView::close);
        ATOMICS.clear();
        REALITY_RIFTS.values().forEach(rift -> rift.close(true));
        REALITY_RIFTS.clear();
        RiftShaders.release();
        BangShaders.release();
        BangFlipbook.clear();
        SpellCinema.restore(Minecraft.getInstance());
        ChronostasisClient.clear();
        SteelScene.clear();
        CrimsonScene.clear();
        CasterGesture.clear();
        OrbitView.clear();
        WellView.clear();
        ImbueView.clear();
        CollapseView.clear();
        GroundCracks.clear();
        RiseView.clear();
        PlungeView.clear();
    }

    public static void clearPlayerScreenEffects(int player) {
        var local = Minecraft.getInstance().player;
        if (local == null || local.getId() == player) {
            ChronostasisClient.stopSound();
            DELUGES.entrySet().removeIf(entry->entry.getKey().caster()==player&&entry.getValue().age(tick)<LeviathanDeluge.DESCENT_TICKS);
            LeviathanCinema.restore(Minecraft.getInstance());
        }
        var avatar = AVATARS.get(player);
        if (avatar != null) {
            avatar.cast = null;
            avatar.thermalCast = null;
        }
        CrimsonScene.forget(player);
        var surf=SURFS.remove(player); if(surf!=null) surf.close();
        MAGMA_STUNS.remove(player);
        AGED_TARGETS.remove(player);
        BUBBLE_PRISONS.values().removeIf(view->view.cue().target()==player||view.cue().caster()==player);
        WATER_SHELLS.values().removeIf(view->view.cue().target()==player);
        STASIS_TARGETS.remove(player);
        ACCELERATED.keySet().removeIf(key->key.caster()==player||key.target()==player);
        HEALING_PARADOXES.remove(player);
        FORESIGHTS.remove(player);
        FORESIGHT_SPARKS.removeIf(spark -> spark.player == player);
        if (noticeViewer != null && noticeViewer.getId() == player) { noticeViewer = null; }
    }

    private static LeviathanDelugeView ownDeluge(Minecraft client,float partial,int end){
        if(client.player==null||!client.player.isAlive()||client.level!=world)return null;
        LeviathanDelugeView result=null;long newest=Long.MIN_VALUE;
        for(var entry:DELUGES.entrySet()){
            float age=entry.getValue().age(tick+partial);
            if(entry.getKey().caster()==client.player.getId()&&age>=0&&age<end&&entry.getKey().sequence()>newest){
                newest=entry.getKey().sequence();result=entry.getValue();
            }
        }
        return result;
    }
    private static CinemaScript ownCinema(Minecraft client, float partial, int phase) {
        if (client.player != null && client.getCameraEntity() == client.player) {
            CinemaScript found = ritual == null ? null : pick(null, ritual, client.player.getId(), partial, phase);

            for (CinemaScript script : IceAgeView.scenes()) {
                found = pick(found, script, client.player.getId(), partial, phase);
            }

            for (CinemaScript script : StoneView.faults()) {
                found = pick(found, script, client.player.getId(), partial, phase);
            }

            for (CinemaScript script : CrimsonScene.scenes()) {
                found = pick(found, script, client.player.getId(), partial, phase);
            }

            for (CinemaScript script : BLACK_HOLES.values()) {
                found = pick(found, script, client.player.getId(), partial, phase);
            }

            for (CinemaScript script : ATOMICS.values()) {
                found = pick(found, script, client.player.getId(), partial, phase);
            }

            for (CinemaScript script : ImbueView.scenes()) {
                found = pick(found, script, client.player.getId(), partial, phase);
            }

            for (CinemaScript script : ExcaliburWielder.scenes()) {
                found = pick(found, script, client.player.getId(), partial, phase);
            }

            for (CinemaScript script : CollapseView.scenes()) {
                found = pick(found, script, client.player.getId(), partial, phase);
            }

            for (CinemaScript script : REALITY_RIFTS.values()) {
                found = pick(found, script, client.player.getId(), partial, phase);
            }

            return found;
        } else {
            return null;
        }
    }

    private static CinemaScript pick(CinemaScript found, CinemaScript script, int player, float partial, int phase) {
        if (found == null && script.caster() == player) {
            float age = script.age(tick + partial);
            return age >= 0.0F && age < (phase == AT_RETURN ? script.cameraReturn() : script.cameraEnd()) ? script : null;
        } else {
            return found;
        }
    }

    private static void updateSpellCamera(Minecraft client) {
        CinemaScript script = !ChronostasisClient.cinematicActive() && !delugeCameraActive() ? ownCinema(client, 0.0F, AT_END) : null;
        SpellCinema.update(client, script, script == null ? 0.0F : script.age(tick));
    }

    public static boolean spellCameraActive() {
        return SpellCinema.running() && ownCinema(Minecraft.getInstance(), 0.0F, AT_END) != null;
    }

    /** Whether somebody stands so close to the lens of a scene that they would hide it. */
    public static boolean coversLens(Entity body, double x, double y, double z) { return FaultCinema.covers(body, x, y, z); }

    public static boolean spellInvocation() {
        return ownCinema(Minecraft.getInstance(), 0.0F, AT_RETURN) != null;
    }

    public static ChronostasisCamera.Shot spellCameraShot(net.minecraft.world.level.BlockGetter level, Entity entity, float partial) {
        Minecraft client = Minecraft.getInstance();
        if (SpellCinema.running() && entity == client.player) {
            CinemaScript script = ownCinema(client, partial, AT_END);
            return script == null ? null : SpellCinema.compose(script, client.player, level, partial, script.age(tick + partial));
        } else {
            return null;
        }
    }

    public static net.minecraft.client.CameraType spellReturnCameraType(float partial) {
        CinemaScript script = SpellCinema.running() ? ownCinema(Minecraft.getInstance(), partial, AT_END) : null;
        return script != null && SpellCinema.returning(script, script.age(tick + partial)) ? SpellCinema.previousType() : null;
    }

    public static float spellCameraReturnWeight(float partial) {
        CinemaScript script = ownCinema(Minecraft.getInstance(), partial, AT_END);
        return script == null ? 0.0F : SpellCinema.weight(script, script.age(tick + partial));
    }

    public static double spellCameraFov(float partial) {
        Minecraft client = Minecraft.getInstance();
        if (client.level != null && client.player != null) {
            ChronostasisCamera.Shot shot = spellCameraShot(client.level, client.player, partial);
            return shot == null ? -1.0 : shot.fov();
        } else {
            return -1.0;
        }
    }

    public static void cinemaScreen(GuiGraphics graphics, float partial) {
        Minecraft client = Minecraft.getInstance();
        if (spellCameraActive() && client.player != null) {
            spellScreens(graphics, client.player.getEyePosition(partial), partial);
            CinemaScript script = ownCinema(client, partial, AT_END);
            if (script != null) {
                if (script instanceof ExcaliburCinema sword) sword.flash(graphics, sword.age(tick + partial));
                SpellCinema.bars(graphics, script, script.age(tick + partial));
                if (script instanceof ExcaliburCinema sword) sword.hint(graphics, sword.age(tick + partial));
                if (script instanceof RitualCinema choice) choice.overlay(graphics, choice.age(tick + partial));
            }
        }
    }

    private static void spellScreens(GuiGraphics graphics, Vec3 eye, float partial) {
        for (BlackHoleView hole : BLACK_HOLES.values()) {
            hole.screen(graphics, eye, tick + partial);
        }

        for (AtomicView strike : ATOMICS.values()) {
            strike.screen(graphics, eye, tick + partial);
        }

        LocalPlayer viewer = Minecraft.getInstance().player;
        if (viewer != null) { CrimsonScene.screen(graphics, viewer, partial); }
        for (RealityRiftView rift : REALITY_RIFTS.values()) {
            if (viewer != null) { rift.screen(graphics, viewer, tick + partial); }
        }
    }

    /** While the caster watches the cinematic, every other entity stays out of the picture. */
    public static boolean outOfRiftCinema(Entity entity) {
        return !REALITY_RIFTS.isEmpty() && SpellCinema.running() && entity != Minecraft.getInstance().player
                && ownCinema(Minecraft.getInstance(), 0, AT_END) instanceof RealityRiftView;
    }

    static float[] voidSword(Entity player, float partial) {
        for (AtomicView strike : ATOMICS.values()) {
            if (strike.caster() == player.getId()) {
                return strike.sword(strike.age(tick + partial));
            }
        }

        return null;
    }

    private static void updateDelugeCamera(Minecraft client){
        LeviathanCinema.update(client,ChronostasisClient.cinematicActive()?null:ownDeluge(client,0,LeviathanDeluge.CAMERA_END));
    }
    public static boolean delugeInvocation(){
        return ownDeluge(Minecraft.getInstance(),0,LeviathanDeluge.CINEMATIC_TICKS)!=null;
    }
    /** Only the local elevated cinematic avoids opaque vanilla cloud slabs.
     * Natural rain/thunder, world blocks and the real cloud setting are unchanged. */
    public static boolean hideDelugeCinemaClouds(){
        var client=Minecraft.getInstance();
        var view=ownDeluge(client,0,LeviathanDeluge.CAMERA_END);
        return view!=null&&client.getCameraEntity()==client.player&&view.age(tick)>=LeviathanDeluge.HEAD_START;
    }
    public static boolean delugeCameraActive(){
        var client=Minecraft.getInstance();
        return client.player!=null&&client.getCameraEntity()==client.player&&ownDeluge(client,0,LeviathanDeluge.CAMERA_END)!=null;
    }
    public static ChronostasisCamera.Shot delugeCameraShot(net.minecraft.world.level.BlockGetter level,Entity entity,float partial){
        var client=Minecraft.getInstance();
        var view=ownDeluge(client,partial,LeviathanDeluge.CAMERA_END);
        if(view==null||entity!=client.player)return null;
        return LeviathanCinema.compose(view,client.player,level,partial,view.age(tick+partial));
    }
    public static net.minecraft.client.CameraType delugeReturnCameraType(float partial){
        var view=ownDeluge(Minecraft.getInstance(),partial,LeviathanDeluge.CAMERA_END);
        return view!=null&&LeviathanCinema.returning(view.age(tick+partial))?LeviathanCinema.previousType():null;
    }
    public static float delugeCameraReturnWeight(float partial){
        var view=ownDeluge(Minecraft.getInstance(),partial,LeviathanDeluge.CAMERA_END);
        return view==null?0:LeviathanCinema.weight(view.age(tick+partial));
    }
    public static double delugeCameraFov(float partial){
        var client=Minecraft.getInstance();
        if(client.level==null||client.player==null)return -1;
        var shot=delugeCameraShot(client.level,client.player,partial);
        return shot==null?-1:shot.fov();
    }

    public static boolean supernovaCharging(Entity caster) {
        if (caster == null || caster.level() != world) { return false; }
        var avatar = avatar(caster);
        if (avatar == null || avatar.cast == null || avatar.cast.nova == null) { return false; }
        var nova = NOVAS.get(avatar.cast.nova);
        return nova != null && nova.charging();
    }

    public static void releaseMeteorGate(Entity caster) {
        if (caster.level() != world) { return; }
        var frame = MeteorShower.frame(caster.position(), caster.getXRot(), caster.getYRot());
        METEOR_GATES.forEach((key, gate) -> {
            if (key.caster() == caster.getId()) { gate.close(tick, frame); }
        });
    }

    public static boolean magmaStunned(Entity entity) {
        return entity != null && entity.level() == world && MAGMA_STUNS.getOrDefault(entity.getId(), 0) > tick;
    }

    public static boolean stasisSuspended(Entity entity) {
        if (entity == null || entity.level() != world) { return false; }
        var view = STASIS_TARGETS.get(entity.getId());
        return view != null && view.suspended(tick);
    }

    public static boolean oxygenVision(Entity entity){
        var client=Minecraft.getInstance();
        return entity!=null&&entity==client.player&&entity.level()==world&&entity.isAlive()
                &&entity.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)&&WATER_SHELLS.values().stream()
                .anyMatch(view->view.head()&&view.cue().target()==entity.getId()&&!view.expired(tick));
    }
    public static boolean bubbleSuspended(Entity entity){
        return entity!=null&&entity.level()==world&&BUBBLE_PRISONS.values().stream()
                .anyMatch(view->view.cue().target()==entity.getId()&&view.suspended(tick));
    }

    private static BubblePrisonView bubble(Entity entity) {
        if (BUBBLE_PRISONS.isEmpty() || entity.level() != world) { return null; }
        for (var view : BUBBLE_PRISONS.values()) { if (view.cue().target() == entity.getId() && !view.finished(tick)) { return view; } }
        return null;
    }
    /** The prison bursts and its victim breathes again. */
    private static void release(BubblePrisonView view) {
        if (view == null) { return; }
        var target = world.getEntity(view.cue().target());
        var pop = view.burst(target, VICTIM_HEADS.get(view.cue().target()), fit(view), tick);
        VICTIM_FITS.remove(view.cue().target());
        if (pop != null) { REMNANTS.add(pop); }
        float drowned = view.drowning(tick, 0);
        if (target != null && target.isAlive() && drowned >= 0) { BREATHS.put(target.getId(), new Breath(drowned, tick)); }
    }

    /** Whether someone is in the water of a prison, or has just got out of it. */
    static boolean drowning(Entity entity) {
        var prison = bubble(entity);
        return prison != null && prison.drowning(tick, 1) >= 0 || entity.level() == world && BREATHS.containsKey(entity.getId());
    }
    /** For how many ticks. */
    static float drowned(Entity entity, float partial) {
        var prison = bubble(entity);
        if (prison != null) { return Math.max(0, prison.drowning(tick, partial)); }
        var breath = BREATHS.get(entity.getId());
        return breath.drowned + tick - breath.start + partial;
    }
    /** How far the water has taken over what they do, from 0 to 1. */
    static float drowns(Entity entity, float partial) {
        float drowned = drowned(entity, partial);
        var breath = BREATHS.get(entity.getId());
        if (bubble(entity) != null || breath == null) { return ShockPose.smooth(drowned / 4); }
        float left = GASP - (tick - breath.start + partial);
        return ShockPose.smooth(left / (breath.whole() ? 4 : GASP));
    }
    /** The prison hurts so often that its victim would be red all the time: between one squeeze and the next it goes back to its own colour. */
    public static boolean recovers(LivingEntity entity) {
        return entity.hurtTime > 0 && entity.hurtTime < 6 && entity.deathTime == 0 && drowning(entity);
    }

    private static float fit(BubblePrisonView view) { return VICTIM_FITS.getOrDefault(view.cue().target(), 1F); }

    /** Measures whoever is in the prison, as posed on this frame. @param body gives every corner of it, from the camera or in the world */
    static void victimBody(Entity entity, float partial, boolean fromCamera, Consumer<Consumer<Vector3f>> body) {
        var prison = bubble(entity);
        if (bootCamera == null || prison == null || !prison.suspended(tick)) { return; }
        var middle = entity.getPosition(partial).add(0, entity.getBbHeight() * .5, 0).subtract(fromCamera ? bootCamera : Vec3.ZERO).toVector3f();
        float wide = (float) BubblePrisonView.wide(entity.getBbWidth(), entity.getBbHeight()), tall = (float) BubblePrisonView.tall(entity.getBbWidth(), entity.getBbHeight());
        float[] far = {0};
        body.accept(at -> far[0] = Math.max(far[0], Mth.square((at.x - middle.x) / wide) + Mth.square((at.y - middle.y) / tall) + Mth.square((at.z - middle.z) / wide)));
        // It gives way as they move, and never closes again.
        VICTIM_FITS.merge(entity.getId(), Mth.clamp(Mth.sqrt(far[0]) * 1.07F, 1, 3), (before, now) -> Math.max(before, Mth.lerp(.15F, before, now)));
    }

    /** @param at the middle of the head, where the model was drawn, from the camera or in the world */
    static void victimHead(Entity entity, Vector3f at, float size, boolean fromCamera) {
        if (bootCamera == null) { return; }
        var middle = new Vec3(at);
        VICTIM_HEADS.put(entity.getId(), new BubblePrisonView.Head(fromCamera ? middle.add(bootCamera) : middle, Mth.clamp(size * 1.06F, .3F, Math.max(.6F, entity.getBbHeight()))));
    }

    /** Ticks since the slag gate of this cast closed, or -1 while the caster is still channelling. */
    static float meteorRelease(CastView cast, float partial) {
        var gate = METEOR_GATES.get(new MeteorCast(cast.cue.player(), cast.cue.sequence()));
        if (gate == null) { return cast.age(partial) < 4 ? -1 : 99; }
        return gate.open() ? -1 : tick - gate.closedAt() + partial;
    }

    static Vec3 chainPoint(ArcaneVisuals.ChainLink hop, float partial) {
        Entity target = world == null ? null : world.getEntity(hop.entity());
        if (target == null || target.isRemoved() || target.position().distanceToSqr(hop.point()) > 18 * 18) {
            return hop.point();
        }
        return target.getPosition(partial).add(0, target.getBbHeight() * .53, 0);
    }
    static int now() { return tick; }
    static Avatar avatar(Entity player) { return AVATARS.get(player.getId()); }
    public static boolean grimoireStored(Entity player,AbstractGrimoire book){
        var avatar=avatar(player);
        if(avatar==null)return true;
        int lane=book==avatar.first?0:book==avatar.second?1:-1;
        if(lane<0)return true;
        if(avatar.open&&(avatar.focus==0||avatar.focus==lane+1))return false;
        var c=avatar.carry[lane];
        return c.phase==GrimoireCarry.Phase.HIDDEN&&c.prior.presence()<.005F&&c.prior.rift()<.005F;
    }

    static boolean carryCasting(Entity player,Avatar avatar) {
        var cast=avatar.cast;
        if(cast==null||!player.isAlive()||cast.book==null)return false;
        if(tick-cast.start<14)return true; // a quick spell still gets a full rift entrance
        if(cast.visual.shape()==SpellVisual.Shape.METEORS){
            var gate=METEOR_GATES.get(new MeteorCast(player.getId(),cast.cue.sequence()));
            return gate!=null&&gate.open()&&!gate.finished(tick);
        }
        if(cast.visual.shape()==SpellVisual.Shape.SURF_WAVE)return SURFS.containsKey(player.getId());
        return CastChoreography.active(cast,cast.poseAge(0),0);
    }

    public static void leviathanArmFoam(AbstractClientPlayer player, PoseStack stack, ModelPart arm,
                                        MultiBufferSource buffers, boolean right, float partial) {
        Avatar avatar = avatar(player);
        if (avatar == null || avatar.cast == null || avatar.cast.visual.shape() != SpellVisual.Shape.WATER_DRAGON) { return; }
        LeviathanBiteView.armFoam(stack, buffers, arm, right, avatar.cast.poseAge(partial), player.getEyePosition(partial));
    }

    static void capturePlayerPose(AbstractClientPlayer player, PoseStack stack, PlayerModel<?> model, float partial) {
        if (bootCamera == null) { return; }
        for (RealityRiftView rift : REALITY_RIFTS.values()) {
            if (rift.caster() == player.getId()) {
                boolean left = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
                rift.capturePalm(PlayerFootLayer.rightPalm(stack, left ? model.leftArm : model.rightArm, bootCamera), worldFrame);
            }
        }
        Avatar avatar = avatar(player);
        if (avatar == null) { return; }
        if (avatar.thermalCast != null) {
            avatar.thermalCast.boost.capture(stack, model.leftLeg, model.rightLeg, bootCamera, player.getPosition(partial), worldFrame);
        }
        if (avatar.phoenix != null) { avatar.phoenix.capture(PlayerFootLayer.back(stack, model.body, bootCamera), worldFrame); }
        var cast = avatar.cast;
        if (cast != null && cast.wallInvocation != null && cast.age(partial) <= FireSpells.WALL_KICK_TICKS + 1) {
            cast.wallInvocation.capture(PlayerFootLayer.sole(stack, model.rightLeg, bootCamera), worldFrame);
        }
        if (cast != null && cast.lash != null && cast.age(partial) < cast.visual.duration()) {
            cast.lash.capture(PlayerFootLayer.rightPalm(stack, model.rightArm, bootCamera), worldFrame);
        }
    }

    public static void positionThornPilot(AbstractClientPlayer player, PlayerModel<?> parent, PoseStack stack, float partial) {
        ThornBeastLayer.positionPilot(player, parent, stack, partial);
    }

    static ThornBeastView thornLash(net.minecraft.world.entity.player.Player player) {
        return player.isAlive() && com.arcanegrimoires.magic.ThornBeast.active(player)
                ? THORN_LASHES.get(player.getId()) : null;
    }

    static ThornBeastView.Leap thornLeap(Player player) {
        return player.isAlive() && com.arcanegrimoires.magic.ThornBeast.active(player)
                ? THORN_LEAPS.get(player.getId()) : null;
    }

    static float ironwoodAge(int player, float partial) {
        for (int i = EFFECTS.size() - 1; i >= 0; i--) {
            var effect = EFFECTS.get(i);
            if (effect.cue.player() == player && !effect.impact
                    && effect.visual.shape() == SpellVisual.Shape.BARK_ROSES) return effect.age(partial);
        }
        // Players already wearing the spell when they enter tracking range.
        return Float.POSITIVE_INFINITY;
    }

    static float thornTime(float partial) {
        return tick + partial;
    }

    public record ThornCamera(float roll, float yawOffset) {}

    public static ThornCamera thornCamera(LocalPlayer player, float partial) {
        var lash = thornLash(player);
        return lash == null ? null : lash.cameraMotion(thornTime(partial));
    }

    static void captureThornTip(ThornBeastView lash, Vec3 tip, float time) {
        if (bootCamera != null && !ChronostasisGrade.capturing()) lash.sampleTip(bootCamera.add(tip), time, false);
    }

    public static boolean renderThornHands(AbstractClientPlayer player, PoseStack stack, MultiBufferSource buffers,
                                            int light, float partial) {
        var lash = thornLash(player);
        var leap = thornLeap(player);
        return (lash != null || leap != null)
                && ThornBeastLayer.renderHands(lash, leap, player, stack, buffers, light, thornTime(partial), partial);
    }

    static void captureWaterShellHead(AbstractClientPlayer player,PoseStack stack,ModelPart head,float partial){
        if(bootCamera==null||ChronostasisGrade.capturing()||WATER_SHELLS.isEmpty()||!player.isAlive()||player.isSpectator()||WaterShellView.firstPerson(player))return;
        for(var shell:WATER_SHELLS.values()){
            if(!shell.head()||shell.cue().target()!=player.getId()||!shell.visible(tick,partial))continue;
            WATER_SHELL_HEADS.put(player.getId(),WaterShellView.headFrame(stack,head,bootCamera));
        }
    }

    public static void captureFirstPersonLash(AbstractClientPlayer player, PoseStack stack, ModelPart arm) {
        Avatar avatar = avatar(player);
        if (avatar == null || avatar.cast == null || avatar.cast.lash == null || worldScaleX == 0 || worldScaleY == 0
                || avatar.cast.age(0) >= avatar.cast.visual.duration()) { return; }
        Vec3 relative = PlayerFootLayer.rightPalm(stack, arm, Vec3.ZERO);
        var view = RenderSystem.getModelViewMatrix();
        var palm = view.transformPosition(new Vector3f((float) relative.x, (float) relative.y, (float) relative.z));
        var handProjection = RenderSystem.getProjectionMatrix();
        // The hand and the world use different fields of view.
        palm.x *= handProjection.m00() / worldScaleX;
        palm.y *= handProjection.m11() / worldScaleY;
        new Matrix4f(view).invert().transformPosition(palm);
        avatar.cast.lash.captureFirstPerson(new Vec3(palm.x, palm.y, palm.z), worldFrame);
    }

    /** How far the stance of the current book has replaced the one of the previous book. */
    static float swapBlend(Avatar avatar, float partial) {
        return avatar.priorBook == null ? 1 : ProceduralPlayerPose.inOutSine((tick - avatar.swapped + partial) / 8);
    }

    public static boolean manifested(Entity player) {
        Avatar avatar = avatar(player);
        return avatar != null && avatar.open;
    }

    public static float fov(Entity viewer, float partial) {
        if (viewer == null || !viewer.isAlive() || Minecraft.getInstance().options.screenEffectScale().get() == 0) { return 0; }
        Avatar avatar = avatar(viewer);
        if (avatar == null || avatar.cast == null) { return 0; }
        var cast = avatar.cast;
        if (cast.wall != null || cast.solar != null || cast.nova != null) { return 0; }
        float age = cast.age(partial), windup = cast.visual.charge();
        if (cast.boost != null) {
            float kick = 3.8F * cast.boost.power(partial) * ProceduralPlayerPose.outCubic(age / 2)
                    * (1 - ProceduralPlayerPose.inOutSine((age - 6) / 13));
            return (float) (kick * Minecraft.getInstance().options.fovEffectScale().get());
        }
        float kick = (float) (age < windup ? -2.1 * Math.sin(age / windup * Math.PI)
                : 3.8 * Math.exp(-(age - windup) * .36) * Math.sin((age - windup) * .71));
        return (float) (kick * (.52 + cast.cue.slot() * .10) * Minecraft.getInstance().options.fovEffectScale().get());
    }

    public static Vec3 shake(Entity viewer, float partial) {
        if (viewer == null || !viewer.isAlive()) { return Vec3.ZERO; }
        Vec3 solar = Vec3.ZERO;
        Vec3 position = viewer.getPosition(partial);
        for (SolarPillarView pillar : SOLAR_PILLARS.values()) {
            solar = solar.add(pillar.shake(position, pillar.age(tick + partial)));
        }
        double intensity = Minecraft.getInstance().options.screenEffectScale().get();
        if (solar.lengthSqr() > 9) { solar = solar.normalize().scale(3); }
        Vec3 novaShake = Vec3.ZERO;
        for (SupernovaView nova : NOVAS.values()) { novaShake = novaShake.add(nova.shake(position, tick + partial)); }
        for (LeviathanDelugeView deluge : DELUGES.values()) { novaShake = novaShake.add(deluge.shake(position, tick + partial)); }
        for (BlackHoleView hole : BLACK_HOLES.values()) { novaShake = novaShake.add(hole.shake(position, tick + partial)); }
        for (AtomicView strike : ATOMICS.values()) { novaShake = novaShake.add(strike.shake(position, tick + partial)); }
        for (RealityRiftView rift : REALITY_RIFTS.values()) { novaShake = novaShake.add(rift.shake(position, tick + partial)); }
        for (SaberCombatView saber : SABER_EFFECTS) { novaShake = novaShake.add(saber.shake(position, tick + partial)); }
        novaShake = novaShake.add(SaberView.shake(position, partial));
        novaShake = novaShake.add(WellView.shake(position, tick + partial));
        novaShake = novaShake.add(ImbueView.shake(position, tick + partial));
        novaShake = novaShake.add(CollapseView.shake(position, tick + partial));
        novaShake = novaShake.add(RiseView.shake(position, tick + partial));
        novaShake = novaShake.add(PlungeView.shake(position, tick + partial));
        novaShake = novaShake.add(SecretView.shake(position, partial));
        novaShake = novaShake.add(SteelScene.finaleShake(position, partial)).add(StoneView.shake(position, tick + partial));
        novaShake = novaShake.add(CrimsonScene.shake(position, partial)).add(PillarFallView.shake(position, tick + partial));
        if (novaShake.lengthSqr() > 64) { novaShake = novaShake.normalize().scale(8); }
        return solar.add(novaShake).scale(intensity).add(castShake(viewer, partial));
    }

    static float excaliburReleaseAge(int playerId, float partial) {
        for (int i = SABER_EFFECTS.size() - 1; i >= 0; i--) {
            var effect = SABER_EFFECTS.get(i);
            if (effect.cue().boss() == playerId && effect.cue().effect() == ArcaneVisuals.SaberEffect.PLAYER_BEAM) {
                return tick + partial - effect.start();
            }
        }
        return -1;
    }

    private static Vec3 castShake(Entity viewer, float partial) {
        Avatar avatar = avatar(viewer);
        if (avatar == null || avatar.cast == null) { return Vec3.ZERO; }
        var cast = avatar.cast;
        if (cast.boost != null || cast.solar != null || cast.nova != null || cast.deluge != null) { return Vec3.ZERO; }
        float age = cast.age(partial);
        if (cast.wall != null) {
            float impact = age - FireSpells.WALL_KICK_TICKS;
            if (impact < 0 || impact >= 4) { return Vec3.ZERO; }
            double tilt = .86 * Math.sin(impact * 2.55) * Math.exp(-impact * .78);
            return new Vec3(0, tilt * Minecraft.getInstance().options.screenEffectScale().get(), 0);
        }
        float release = age - cast.visual.charge();
        double strength = release < 0 ? .06 * Math.sin(age * 1.5) : .34 * Math.exp(-release * .36) * Math.sin(release * 1.9);
        double afterHit = cast.contact < 0 ? -1 : tick + partial - cast.contact;
        if (afterHit >= 0 && afterHit < 7) { strength += .60 * Math.exp(-afterHit * .45) * Math.cos(afterHit * 1.72); }
        strength *= (.52 + cast.cue.slot() * .09) * Minecraft.getInstance().options.screenEffectScale().get();
        Vec3 aim = cast.cue.facing();
        return new Vec3(strength * (aim.x * .85 + .25), strength * (aim.y * .35 - .68), 0);
    }

    public static void firstPersonHand(net.minecraft.world.entity.player.Player player, PoseStack stack, float partial, boolean right) {
        Avatar avatar = avatar(player);
        if (avatar == null || avatar.cast == null || GrimoireCarryLayer.hasShield(player,right)) { return; }
        var cast = avatar.cast;
        boolean mainRight = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
        if (mainRight == right && SteelScene.firing(player)) { SteelScene.aimHand(stack, right); return; }
        if(!CastChoreography.active(cast,cast.poseAge(partial),partial)||TideGestures.draws(cast.visual.shape()))return;
        CastChoreography.firstPerson(stack, cast, cast.poseAge(partial), mainRight == right, right, partial);
    }

    public static boolean twoHandedCast(Entity player, float partial) {
        Avatar avatar = avatar(player);
        return !player.isInvisible() && avatar != null && avatar.cast != null && (avatar.cast.solar != null || avatar.cast.nova != null)
                && CastChoreography.active(avatar.cast, avatar.cast.poseAge(partial), partial);
    }

    public static void screen(GuiGraphics graphics, Entity player, float partial) {
        if (!player.isAlive()) { return; }
        spellScreens(graphics, player.getEyePosition(partial), partial);
        if(WaterShellView.firstPerson(player)){
            float strength=0;
            for(var shell:WATER_SHELLS.values()){
                if(shell.cue().target()!=player.getId()||!shell.visible(tick,partial)||shell.transferring(tick,partial))continue;
                strength=Math.max(strength,ProceduralPlayerPose.outCubic(shell.age(tick,partial)/4));
            }
            if(strength>0)WaterShellVignette.render(graphics,tick+partial,strength);
        }
        double intensity = Minecraft.getInstance().options.screenEffectScale().get();
        if (noticeViewer == player) { ForesightView.notice(graphics, tick - noticeStart + partial, intensity); }
    }
}
