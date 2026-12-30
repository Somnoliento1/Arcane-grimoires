package com.arcanegrimoires.net;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.magic.Cast;
import com.arcanegrimoires.magic.Chronostasis;
import com.arcanegrimoires.magic.EdenGarden;
import com.arcanegrimoires.magic.EdenFlora;
import com.arcanegrimoires.magic.Foresight;
import com.arcanegrimoires.magic.LightningSpells;
import com.arcanegrimoires.magic.MeteorShower;
import com.arcanegrimoires.magic.Supernova;
import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.magic.StaticCharge;
import com.arcanegrimoires.magic.SteelSpells;
import com.arcanegrimoires.magic.TimeSpells;
import com.arcanegrimoires.magic.ThornBeast;
import com.arcanegrimoires.magic.ThornWoodSpecies;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public final class ArcaneVisuals {
    private ArcaneVisuals() {}

    public record Appearance(int player, String first, String second, int active, boolean open, int focus, int movement) implements CustomPacketPayload {
        public static final Type<Appearance> ID = new Type<>(ArcaneGrimoires.id("orbit_appearance"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Appearance> CODEC = StreamCodec.of((buf, data) -> {
            buf.writeVarInt(data.player);
            buf.writeUtf(data.first, 40);
            buf.writeUtf(data.second, 40);
            buf.writeByte(data.active);
            buf.writeBoolean(data.open);
            // Preserve the existing packet length: movement uses the low six bits.
            buf.writeByte((data.movement & 0x3F) | ((data.focus & 3) << 6));
        }, buf -> {
            int player=buf.readVarInt();
            String first=buf.readUtf(40),second=buf.readUtf(40);
            int active=buf.readUnsignedByte();
            boolean open=buf.readBoolean();
            int flags=buf.readUnsignedByte();
            return new Appearance(player,first,second,active,open,flags>>>6,flags&0x3F);
        });
        @Override public Type<Appearance> type() { return ID; }
    }

    public record StorageRift(int player,String book) implements CustomPacketPayload {
        public static final Type<StorageRift> ID=new Type<>(ArcaneGrimoires.id("storage_rift"));
        public static final StreamCodec<RegistryFriendlyByteBuf,StorageRift> CODEC=StreamCodec.of((buf,p)->{
            buf.writeVarInt(p.player);buf.writeUtf(p.book,40);
        },buf->new StorageRift(buf.readVarInt(),buf.readUtf(40)));
        @Override public Type<StorageRift> type(){return ID;}
    }

    public static void storageRift(ServerPlayer player,String book){broadcast(player,new StorageRift(player.getId(),book));}

    public record ChainLink(int entity, Vec3 point) {}

    // A seal stores its fixed center and normal. A flying blade stores one swept segment and roll.
    public record GaleStroke(Vec3 from, Vec3 to, float roll) {}
    public record GaleVolley(int owner, long sequence, boolean seals, List<GaleStroke> strokes)
            implements CustomPacketPayload {
        public static final Type<GaleVolley> ID = new Type<>(ArcaneGrimoires.id("gale_volley"));
        public static final StreamCodec<RegistryFriendlyByteBuf,GaleVolley> CODEC = StreamCodec.of((buf,v) -> {
            buf.writeVarInt(v.owner);
            buf.writeVarLong(v.sequence);
            buf.writeBoolean(v.seals);
            buf.writeByte(v.strokes.size());
            for (var s : v.strokes) {
                writeVec(buf,s.from);
                writeVec(buf,s.to);
                buf.writeFloat(s.roll);
            }
        }, buf -> {
            int owner = buf.readVarInt();
            long sequence = buf.readVarLong();
            boolean seals = buf.readBoolean();
            int size = buf.readUnsignedByte();
            if (size > (seals ? 4 : 20)) throw new IllegalArgumentException("Invalid gale volley size");
            var strokes = new ArrayList<GaleStroke>(size);
            for (int i=0;i<size;i++) strokes.add(new GaleStroke(readVec(buf),readVec(buf),buf.readFloat()));
            return new GaleVolley(owner,sequence,seals,strokes);
        });
        @Override public Type<GaleVolley> type() { return ID; }
    }

    public static void galeVolley(Cast cast, boolean seals, List<GaleStroke> strokes) {
        var packet = new GaleVolley(cast.player.getId(),cast.visualSequence,seals,List.copyOf(strokes));
        sendNear(cast,cast.eye,96,packet);
    }

    public static void iceAge(Cast cast, Vec3 center, int age) {
        Vec3 direction = new Vec3(cast.forward.x, age, cast.forward.z);
        var cue = new IceCue(cast.player.getId(), IceEffect.ICE_AGE, center, direction);
        // The domain follows the heightmap, so a mountaintop viewer can be far above the impact.
        for (ServerPlayer viewer : cast.level.players()) {
            double dx = viewer.getX()-center.x, dz = viewer.getZ()-center.z;
            if (dx*dx+dz*dz<=112*112 || viewer==cast.player) send(viewer,cue);
        }
    }

    public enum IceEffect { ICICLE, BRIDGE, MIRROR, FLASH, NOVA, FROZEN, BLIZZARD, RIME, ICE_SPARK, SCULPT, CROWN, FROST_SHOT, SARCOPHAGUS, SARCOPHAGUS_ANCHOR, ICE_AGE }

    public record IceCue(int player, IceEffect effect, Vec3 from, Vec3 to) implements CustomPacketPayload {
        public static final Type<IceCue> ID = new Type<>(ArcaneGrimoires.id("ice_cue"));
        public static final StreamCodec<RegistryFriendlyByteBuf, IceCue> CODEC = StreamCodec.of((buf, cue) -> {
            buf.writeVarInt(cue.player);
            buf.writeEnum(cue.effect);
            writeVec(buf, cue.from);
            writeVec(buf, cue.to);
        }, buf -> new IceCue(buf.readVarInt(), buf.readEnum(IceEffect.class), readVec(buf), readVec(buf)));
        @Override public Type<IceCue> type() { return ID; }
    }

    public static void rime(ServerPlayer victim) {
        send(victim,new IceCue(victim.getId(),IceEffect.RIME,Vec3.ZERO,Vec3.ZERO));
    }

    public static void iceProjectile(net.minecraft.world.entity.projectile.Projectile shot, Vec3 point, int ticks) {
        var cue = new IceCue(shot.getId(),IceEffect.FROST_SHOT,point,new Vec3(0,ticks,0));
        for (ServerPlayer viewer : PlayerLookup.tracking(shot)) send(viewer,cue);
    }

    public static void sarcophagus(Cast cast, Vec3 center, Vec3 pose) {
        sendNear(cast,center,80,new IceCue(cast.player.getId(),IceEffect.SARCOPHAGUS,center,pose));
    }

    public static void sarcophagusAnchor(Cast cast,int target,Vec3 base,double height) {
        sendNear(cast,base,80,new IceCue(target,IceEffect.SARCOPHAGUS_ANCHOR,base,
                new Vec3(cast.player.getId(),height,0)));
    }

    public static void iceShell(Cast cast, int targetId, int ticks) {
        sendNear(cast,cast.caster.position(),64,new IceCue(targetId,IceEffect.FROZEN,Vec3.ZERO,new Vec3(0,ticks,0)));
    }

    public static void sculpt(ServerPlayer player, int charges, int ticks) {
        send(player, new IceCue(player.getId(), IceEffect.SCULPT, Vec3.ZERO, new Vec3(charges,ticks,0)));
    }

    public static void ice(ServerPlayer player, IceEffect effect, Vec3 from, Vec3 to) {
        broadcast(player, new IceCue(player.getId(), effect, from, to));
    }

    public enum WindEffect { BLADE, JUMP, REPULSE, DEFLECT, CYCLONE, LANCE, COMPRESS, LANCE_BURST, LANCE_END,
        TEMPEST, TEMPEST_COLLAPSE, TEMPEST_RELEASE, TEMPEST_END }

    public record WindCue(int player, WindEffect effect, Vec3 from, Vec3 to) implements CustomPacketPayload {
        public static final Type<WindCue> ID = new Type<>(ArcaneGrimoires.id("wind_cue"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WindCue> CODEC = StreamCodec.of((buf, cue) -> {
            buf.writeVarInt(cue.player);
            buf.writeEnum(cue.effect);
            writeVec(buf, cue.from);
            writeVec(buf, cue.to);
        }, buf -> new WindCue(buf.readVarInt(), buf.readEnum(WindEffect.class), readVec(buf), readVec(buf)));
        @Override public Type<WindCue> type() { return ID; }
    }

    public static void wind(ServerPlayer player, WindEffect effect, Vec3 from, Vec3 to) {
        broadcast(player, new WindCue(player.getId(), effect, from, to));
    }

    public record Dart(int caster, long sequence, int shot, Vec3 from, Vec3 to, boolean impact)
            implements CustomPacketPayload {
        public static final Type<Dart> ID = new Type<>(ArcaneGrimoires.id("thorn_dart"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Dart> CODEC = StreamCodec.of((buf,d) -> {
            buf.writeVarInt(d.caster);
            buf.writeLong(d.sequence);
            buf.writeByte(d.shot);
            writeVec(buf,d.from);
            writeVec(buf,d.to);
            buf.writeBoolean(d.impact);
        }, buf -> new Dart(buf.readVarInt(),buf.readLong(),buf.readByte(),readVec(buf),readVec(buf),buf.readBoolean()));
        @Override public Type<Dart> type() { return ID; }
    }

    public static void dart(Cast c, int shot, Vec3 from, Vec3 to, boolean impact) {
        sendNear(c,to,48,new Dart(c.caster.getId(),c.visualSequence,shot,from,to,impact));
    }

    public record Vine(int player, int target, Vec3 point, int age, ThornWoodSpecies wood) implements CustomPacketPayload {
        public static final Type<Vine> ID = new Type<>(ArcaneGrimoires.id("vine"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Vine> CODEC = StreamCodec.of((buf,v)->{
            buf.writeVarInt(v.player);
            buf.writeVarInt(v.target);
            writeVec(buf,v.point);
            buf.writeVarInt(v.age);
            buf.writeEnum(v.wood);
        },buf->new Vine(buf.readVarInt(),buf.readVarInt(),readVec(buf),buf.readVarInt(),buf.readEnum(ThornWoodSpecies.class)));
        @Override public Type<Vine> type(){return ID;}
    }

    public static void vine(Cast c, Vine vine) { sendNear(c,vine.point(),64,vine); }

    public record RootGrip(int caster, int target, long sequence, Vec3 origin, ThornWoodSpecies wood,
                           int age, boolean drained) implements CustomPacketPayload {
        public static final Type<RootGrip> ID = new Type<>(ArcaneGrimoires.id("root_grip"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RootGrip> CODEC = StreamCodec.of((buf, cue) -> {
            buf.writeVarInt(cue.caster);
            buf.writeVarInt(cue.target);
            buf.writeLong(cue.sequence);
            writeVec(buf, cue.origin);
            buf.writeEnum(cue.wood);
            buf.writeVarInt(cue.age);
            buf.writeBoolean(cue.drained);
        }, buf -> new RootGrip(buf.readVarInt(), buf.readVarInt(), buf.readLong(), readVec(buf),
                buf.readEnum(ThornWoodSpecies.class), buf.readVarInt(), buf.readBoolean()));
        @Override public Type<RootGrip> type() { return ID; }
    }

    public static void rootGrip(Cast cast, int target, Vec3 origin, ThornWoodSpecies wood, int age, boolean drained) {
        sendNear(cast, origin, 64, new RootGrip(cast.caster.getId(), target, cast.visualSequence, origin, wood, age, drained));
    }

    public record EdenState(int player, long sequence, Vec3 seedOrigin, Vec3 center, Vec3 facing, int age,
                            ThornWoodSpecies.Blend palette, List<EdenFlora.Site> sites,
                            List<EdenFlora.Roots> roots, EdenFlora.Bounty bounty) implements CustomPacketPayload {
        public static final Type<EdenState> ID = new Type<>(ArcaneGrimoires.id("eden_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, EdenState> CODEC = StreamCodec.of((buf, cue) -> {
            buf.writeVarInt(cue.player);
            buf.writeLong(cue.sequence);
            writeVec(buf, cue.seedOrigin);
            writeVec(buf, cue.center);
            writeVec(buf, cue.facing);
            buf.writeVarInt(cue.age);
            writeWoodPalette(buf, cue.palette.primary());
            buf.writeBoolean(cue.palette.mixed());
            if (cue.palette.mixed()) writeWoodPalette(buf, cue.palette.secondary());
            buf.writeVarInt(cue.sites.size());
            for (EdenFlora.Site site : cue.sites) {
                buf.writeEnum(site.kind());
                writeVec(buf, site.position());
                buf.writeVarInt(site.variant());
                buf.writeVarInt(site.birth());
            }
            buf.writeVarInt(cue.roots.size());
            for (EdenFlora.Roots root : cue.roots) {
                writeVec(buf, root.origin());
                writeVec(buf, root.target());
                buf.writeVarInt(root.targetId());
                buf.writeVarInt(root.start());
            }
            var bounty = cue.bounty;
            buf.writeFloat(bounty.radius());
            buf.writeVarInt(bounty.wither());
            buf.writeCollection(bounty.fruits(), (out, birth) -> out.writeVarInt(birth));
            buf.writeBoolean(bounty.harvest() != null);
            if (bounty.harvest() != null) {
                buf.writeVarInt(bounty.harvest().start());
                buf.writeVarInt(bounty.harvest().grips().size());
                for (var grip : bounty.harvest().grips()) {
                    buf.writeVarInt(grip.entity());
                    writeVec(buf, grip.from());
                    writeVec(buf, grip.slot());
                }
                buf.writeVarInt(bounty.harvest().drops().size());
                for (Vec3 drop : bounty.harvest().drops()) writeVec(buf, drop);
            }
        }, buf -> {
            int player = buf.readVarInt();
            long sequence = buf.readLong();
            Vec3 origin = readVec(buf), center = readVec(buf), facing = readVec(buf);
            int age = buf.readVarInt();
            var primary = readWoodPalette(buf);
            var palette = new ThornWoodSpecies.Blend(primary, buf.readBoolean() ? readWoodPalette(buf) : primary);
            int count = buf.readVarInt();
            if (count < 0 || count > 20) throw new IllegalArgumentException("Invalid garden flora count");
            List<EdenFlora.Site> sites = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                EdenFlora.Kind kind = buf.readEnum(EdenFlora.Kind.class);
                Vec3 position = readVec(buf);
                int variant = buf.readVarInt(), birth = buf.readVarInt();
                if (variant < 0 || variant >= kind.variants()) throw new IllegalArgumentException("Invalid garden flora variant");
                sites.add(new EdenFlora.Site(kind, position, variant, birth));
            }
            int snareCount = buf.readVarInt();
            if (snareCount < 0 || snareCount > 12) throw new IllegalArgumentException("Invalid garden snare count");
            List<EdenFlora.Roots> roots = new ArrayList<>(snareCount);
            for (int i = 0; i < snareCount; i++) {
                roots.add(new EdenFlora.Roots(readVec(buf), readVec(buf), buf.readVarInt(), buf.readVarInt()));
            }
            float radius = buf.readFloat();
            int wither = buf.readVarInt(), ripe = buf.readVarInt();
            if (ripe < 0 || ripe > EdenGarden.FRUITS) throw new IllegalArgumentException("Invalid garden fruit count");
            List<Integer> fruits = new ArrayList<>(ripe);
            for (int i = 0; i < ripe; i++) fruits.add(buf.readVarInt());
            com.arcanegrimoires.magic.EdenHarvest.Plan harvest = null;
            if (buf.readBoolean()) {
                int start = buf.readVarInt(), gripCount = buf.readVarInt();
                if (gripCount < 0 || gripCount > 64) throw new IllegalArgumentException("Invalid harvest count");
                List<com.arcanegrimoires.magic.EdenHarvest.Grip> grips = new ArrayList<>(gripCount);
                for (int i = 0; i < gripCount; i++) grips.add(new com.arcanegrimoires.magic.EdenHarvest.Grip(buf.readVarInt(), readVec(buf), readVec(buf)));
                int dropCount = buf.readVarInt();
                if (dropCount < 1 || dropCount > EdenGarden.FRUITS) throw new IllegalArgumentException("Invalid harvest drops");
                List<Vec3> drops = new ArrayList<>(dropCount);
                for (int i = 0; i < dropCount; i++) drops.add(readVec(buf));
                harvest = new com.arcanegrimoires.magic.EdenHarvest.Plan(start, List.copyOf(grips), List.copyOf(drops));
            }
            return new EdenState(player, sequence, origin, center, facing, age, palette, List.copyOf(sites), List.copyOf(roots),
                    new EdenFlora.Bounty(radius, List.copyOf(fruits), harvest, wither));
        });

        @Override public Type<EdenState> type() { return ID; }
    }

    private static void writeWoodPalette(RegistryFriendlyByteBuf buf, ThornWoodSpecies.Palette palette) {
        buf.writeEnum(palette.species());
        buf.writeInt(palette.foliageTint());
        buf.writeResourceLocation(palette.biome());
    }

    private static ThornWoodSpecies.Palette readWoodPalette(RegistryFriendlyByteBuf buf) {
        return new ThornWoodSpecies.Palette(buf.readEnum(ThornWoodSpecies.class), buf.readInt() & 0xFFFFFF,
                buf.readResourceLocation());
    }

    /** What happens away from her body. The rest is drawn from the animation she is playing. */
    public enum SaberEffect { GUST, BEAM, DEFLECT, PLAYER_BEAM }

    public record ThornLeap(int player, Phase phase) implements CustomPacketPayload {
        public enum Phase { RISE, SLAM, CANCEL }
        public static final Type<ThornLeap> ID = new Type<>(ArcaneGrimoires.id("thorn_leap"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ThornLeap> CODEC = StreamCodec.of((buf, cue) -> {
            buf.writeVarInt(cue.player);
            buf.writeEnum(cue.phase);
        }, buf -> new ThornLeap(buf.readVarInt(), buf.readEnum(Phase.class)));

        @Override public Type<ThornLeap> type() { return ID; }
    }

    public static void thornLeap(ServerPlayer player, ThornLeap.Phase phase) {
        broadcast(player, new ThornLeap(player.getId(), phase));
    }

    public record ThornLash(int player, ThornBeast.Strike strike, Vec3 origin, Vec3 forward) implements CustomPacketPayload {
        public static final Type<ThornLash> ID = new Type<>(ArcaneGrimoires.id("thorn_lash"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ThornLash> CODEC = StreamCodec.of((buf, cue) -> {
            buf.writeVarInt(cue.player);
            buf.writeByte(cue.strike.ordinal());
            writeVec(buf, cue.origin);
            writeVec(buf, cue.forward);
        }, buf -> new ThornLash(buf.readVarInt(), ThornBeast.Strike.fromPacket(buf.readUnsignedByte()), readVec(buf), readVec(buf)));

        @Override public Type<ThornLash> type() { return ID; }
    }

    public static void thornLash(ServerPlayer player, ThornBeast.Strike strike, Vec3 forward) {
        var cue = new ThornLash(player.getId(), strike, player.position(), forward);
        for (ServerPlayer viewer : PlayerLookup.around(player.serverLevel(), cue.origin(), 64)) send(viewer, cue);
    }

    public record SaberCue(int boss, SaberEffect effect, Vec3 origin, Vec3 axis, float length) implements CustomPacketPayload {
        public static final Type<SaberCue> ID = new Type<>(ArcaneGrimoires.id("saber_effect"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SaberCue> CODEC = StreamCodec.of((buf, cue) -> {
            buf.writeVarInt(cue.boss);
            buf.writeEnum(cue.effect);
            writeVec(buf, cue.origin);
            writeVec(buf, cue.axis);
            buf.writeFloat(cue.length);
        }, buf -> new SaberCue(buf.readVarInt(), buf.readEnum(SaberEffect.class), readVec(buf), readVec(buf), buf.readFloat()));

        @Override public Type<SaberCue> type() { return ID; }
    }

    public static void saber(net.minecraft.world.entity.LivingEntity caster, SaberEffect effect, Vec3 origin, Vec3 axis, double length) {
        if (!(caster.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        SaberCue cue = new SaberCue(caster.getId(), effect, origin, axis, (float) length);
        for (ServerPlayer viewer : PlayerLookup.around(level, origin, 88)) send(viewer, cue);
    }

    /** A block that falls, and those that fall one over the other. */
    public record Piece(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {}
    public record Stack(List<Piece> pieces) {}

    /** Pillars that come down, dragged by something that goes this way. */
    public record PillarFallCue(net.minecraft.core.Direction way, List<Stack> stacks) implements CustomPacketPayload {
        private static final int MOST = 1024;
        public static final Type<PillarFallCue> ID = new Type<>(ArcaneGrimoires.id("pillar_fall"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Piece> PIECE = StreamCodec.composite(net.minecraft.core.BlockPos.STREAM_CODEC, Piece::pos,
                net.minecraft.network.codec.ByteBufCodecs.idMapper(net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY), Piece::state, Piece::new);
        private static final StreamCodec<RegistryFriendlyByteBuf, Stack> STACK = PIECE.apply(net.minecraft.network.codec.ByteBufCodecs.list(MOST)).map(Stack::new, Stack::pieces);
        public static final StreamCodec<RegistryFriendlyByteBuf, PillarFallCue> CODEC = StreamCodec.composite(net.minecraft.core.Direction.STREAM_CODEC, PillarFallCue::way,
                STACK.apply(net.minecraft.network.codec.ByteBufCodecs.list(MOST)), PillarFallCue::stacks, PillarFallCue::new);

        @Override public Type<PillarFallCue> type() { return ID; }
    }

    public static void pillarFall(net.minecraft.server.level.ServerLevel level, Vec3 at, PillarFallCue cue) {
        for (ServerPlayer viewer : PlayerLookup.around(level, at, 88)) send(viewer, cue);
    }

    public record SpellCue(int player, String book, int slot, long sequence, boolean impact, boolean contact, boolean heavy,
                           Vec3 origin, Vec3 facing, Vec3 target, List<ChainLink> links) implements CustomPacketPayload {
        public static final Type<SpellCue> ID = new Type<>(ArcaneGrimoires.id("runic_cast"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SpellCue> CODEC = StreamCodec.of((buf, data) -> {
            buf.writeVarInt(data.player);
            buf.writeUtf(data.book, 40);
            buf.writeByte(data.slot);
            buf.writeVarLong(data.sequence);
            buf.writeBoolean(data.impact);
            buf.writeBoolean(data.contact);
            buf.writeBoolean(data.heavy);
            writeVec(buf, data.origin);
            writeVec(buf, data.facing);
            writeVec(buf, data.target);
            buf.writeByte(data.links.size());
            for (ChainLink hop : data.links) {
                buf.writeVarInt(hop.entity);
                writeVec(buf, hop.point);
            }
        }, buf -> new SpellCue(buf.readVarInt(), buf.readUtf(40), buf.readUnsignedByte(), buf.readVarLong(),
                buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), readVec(buf), readVec(buf), readVec(buf), readChain(buf)));
        @Override public Type<SpellCue> type() { return ID; }
    }

    private static List<ChainLink> readChain(RegistryFriendlyByteBuf buf) {
        int count = buf.readUnsignedByte();
        if (count > 4) { throw new IllegalArgumentException("A lightning chain can contain at most four hops"); }
        var links = new ArrayList<ChainLink>(count);
        for (int i = 0; i < count; i++) { links.add(new ChainLink(buf.readVarInt(), readVec(buf))); }
        return List.copyOf(links);
    }

    public enum DropForm { METEOR, GLACIER, SKY_BOLT }

    public record AirDrop(String book, DropForm form, Vec3 impact, Vec3 launchOffset, int delay, int flight) implements CustomPacketPayload {
        public static final Type<AirDrop> ID = new Type<>(ArcaneGrimoires.id("sky_drop"));
        public static final StreamCodec<RegistryFriendlyByteBuf, AirDrop> CODEC = StreamCodec.of((buf, data) -> {
            buf.writeUtf(data.book, 40);
            buf.writeEnum(data.form);
            writeVec(buf, data.impact);
            writeVec(buf, data.launchOffset);
            buf.writeVarInt(data.delay);
            buf.writeVarInt(data.flight);
        }, buf -> new AirDrop(buf.readUtf(40), buf.readEnum(DropForm.class), readVec(buf), readVec(buf), buf.readVarInt(), buf.readVarInt()));
        @Override public Type<AirDrop> type() { return ID; }
    }

    public record SparkTrace(int player, long sequence, int bolt, int step, Vec3 from, Vec3 to, boolean impact)
            implements CustomPacketPayload {
        public static final Type<SparkTrace> ID = new Type<>(ArcaneGrimoires.id("incendiary_spark"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SparkTrace> CODEC = StreamCodec.of((buf, data) -> {
            buf.writeVarInt(data.player);
            buf.writeVarLong(data.sequence);
            buf.writeByte(data.bolt);
            buf.writeByte(data.step);
            writeVec(buf, data.from);
            writeVec(buf, data.to);
            buf.writeBoolean(data.impact);
        }, buf -> new SparkTrace(buf.readVarInt(), buf.readVarLong(), buf.readUnsignedByte(), buf.readUnsignedByte(),
                readVec(buf), readVec(buf), buf.readBoolean()));

        @Override public Type<SparkTrace> type() { return ID; }
    }

    public record PressureTrace(int player,long sequence,int shot,int step,Vec3 from,Vec3 to,Vec3 direction,
                                boolean end,List<Vec3> impacts) implements CustomPacketPayload {
        public PressureTrace{impacts=List.copyOf(impacts);}
        public static final Type<PressureTrace> ID=new Type<>(ArcaneGrimoires.id("abyssal_pressure_trace"));
        public static final StreamCodec<RegistryFriendlyByteBuf,PressureTrace> CODEC=StreamCodec.of((buf,p)->{
            buf.writeVarInt(p.player);buf.writeVarLong(p.sequence);buf.writeByte(p.shot);buf.writeByte(p.step);
            writeVec(buf,p.from);writeVec(buf,p.to);writeVec(buf,p.direction);buf.writeBoolean(p.end);
            buf.writeVarInt(p.impacts.size());for(var point:p.impacts)writeVec(buf,point);
        },buf->{
            int player=buf.readVarInt();long sequence=buf.readVarLong();int shot=buf.readUnsignedByte(),step=buf.readUnsignedByte();
            Vec3 from=readVec(buf),to=readVec(buf),direction=readVec(buf);boolean end=buf.readBoolean();
            int count=buf.readVarInt();if(count<0||count>4096)throw new IllegalArgumentException("Invalid pressure contact list");
            var impacts=new ArrayList<Vec3>(count);for(int i=0;i<count;i++)impacts.add(readVec(buf));
            return new PressureTrace(player,sequence,shot,step,from,to,direction,end,impacts);
        });
        @Override public Type<PressureTrace> type(){return ID;}
    }

    public record WallStamp(int player, long sequence, Vec3 point) implements CustomPacketPayload {
        public static final Type<WallStamp> ID = new Type<>(ArcaneGrimoires.id("wall_stamp"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WallStamp> CODEC = StreamCodec.of((buf, data) -> {
            buf.writeVarInt(data.player);
            buf.writeVarLong(data.sequence);
            writeVec(buf, data.point);
        }, buf -> new WallStamp(buf.readVarInt(), buf.readVarLong(), readVec(buf)));

        @Override public Type<WallStamp> type() { return ID; }
    }

    public record PhoenixState(int player, int ticks) implements CustomPacketPayload {
        public static final Type<PhoenixState> ID = new Type<>(ArcaneGrimoires.id("phoenix_mantle"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PhoenixState> CODEC = StreamCodec.of((buf, data) -> {
            buf.writeVarInt(data.player);
            buf.writeVarInt(data.ticks);
        }, buf -> new PhoenixState(buf.readVarInt(), buf.readVarInt()));

        @Override public Type<PhoenixState> type() { return ID; }
    }

    public record MagmaStun(int entity, int ticks) implements CustomPacketPayload {
        public static final Type<MagmaStun> ID = new Type<>(ArcaneGrimoires.id("magma_stun"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MagmaStun> CODEC = StreamCodec.of((buf, data) -> {
            buf.writeVarInt(data.entity);
            buf.writeVarInt(data.ticks);
        }, buf -> new MagmaStun(buf.readVarInt(), buf.readVarInt()));

        @Override public Type<MagmaStun> type() { return ID; }
    }

    public record AgingRay(int entity, int ticks) implements CustomPacketPayload {
        public static final Type<AgingRay> ID = new Type<>(ArcaneGrimoires.id("aging_hourglass"));
        public static final StreamCodec<RegistryFriendlyByteBuf, AgingRay> CODEC = StreamCodec.of((buf, mark) -> {
            buf.writeVarInt(mark.entity);
            buf.writeByte(mark.ticks);
        }, buf -> new AgingRay(buf.readVarInt(), buf.readUnsignedByte()));
        @Override public Type<AgingRay> type() { return ID; }
    }

    public enum StasisStage { START, HIT, RELEASE, CANCEL }

    public enum LoopStage { ANCHOR, RETURN, BREAK }

    public enum LeviathanStage { START, IMPACT, CANCEL }

    public record BubbleCue(long id,int caster,int target,int age,Vec3 origin,Vec3 facing,
                            Vec3 center,Vec3 head,float width,float height) implements CustomPacketPayload {
        public static final Type<BubbleCue> ID=new Type<>(ArcaneGrimoires.id("water_bubble_prison"));
        public static final StreamCodec<RegistryFriendlyByteBuf,BubbleCue> CODEC=StreamCodec.of((buf,cue)->{
            buf.writeVarLong(cue.id);buf.writeVarInt(cue.caster);buf.writeVarInt(cue.target);buf.writeVarInt(cue.age);
            writeVec(buf,cue.origin);writeVec(buf,cue.facing);writeVec(buf,cue.center);writeVec(buf,cue.head);
            buf.writeFloat(cue.width);buf.writeFloat(cue.height);
        },buf->new BubbleCue(buf.readVarLong(),buf.readVarInt(),buf.readVarInt(),buf.readVarInt(),
                readVec(buf),readVec(buf),readVec(buf),readVec(buf),buf.readFloat(),buf.readFloat()));
        @Override public Type<BubbleCue> type(){return ID;}
    }

    public record ShellCue(long id,int caster,int target,int mode,int age,Vec3 origin,Vec3 center) implements CustomPacketPayload {
        public static final Type<ShellCue> ID=new Type<>(ArcaneGrimoires.id("water_shell"));
        public static final StreamCodec<RegistryFriendlyByteBuf,ShellCue> CODEC=StreamCodec.of((buf,cue)->{
            buf.writeVarLong(cue.id);buf.writeVarInt(cue.caster);buf.writeVarInt(cue.target);
            buf.writeByte(cue.mode);buf.writeVarInt(cue.age);writeVec(buf,cue.origin);writeVec(buf,cue.center);
        },buf->new ShellCue(buf.readVarLong(),buf.readVarInt(),buf.readVarInt(),buf.readUnsignedByte(),buf.readVarInt(),readVec(buf),readVec(buf)));
        @Override public Type<ShellCue> type(){return ID;}
    }

    public record SporeField(int caster, long sequence, Vec3 center, List<Vec3> sites, int age)
            implements CustomPacketPayload {
        public static final Type<SporeField> ID = new Type<>(ArcaneGrimoires.id("spore_field"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SporeField> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeVarInt(p.caster);
            buf.writeLong(p.sequence);
            writeVec(buf, p.center);
            buf.writeVarInt(p.sites.size());
            p.sites.forEach(site -> writeVec(buf, site));
            buf.writeVarInt(p.age);
        }, buf -> {
            int caster = buf.readVarInt();
            long sequence = buf.readLong();
            Vec3 center = readVec(buf);
            int count = buf.readVarInt();
            if (count < 0 || count > 8) throw new IllegalArgumentException("Invalid mushroom count");
            var sites = new ArrayList<Vec3>(count);
            for (int i = 0; i < count; i++) sites.add(readVec(buf));
            return new SporeField(caster, sequence, center, List.copyOf(sites), buf.readVarInt());
        });
        @Override public Type<SporeField> type() { return ID; }
    }

    public record Hallucination(int player) implements CustomPacketPayload {
        public static final Type<Hallucination> ID = new Type<>(ArcaneGrimoires.id("hallucination"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Hallucination> CODEC =
                StreamCodec.of((buf,p) -> buf.writeVarInt(p.player), buf -> new Hallucination(buf.readVarInt()));
        @Override public Type<Hallucination> type() { return ID; }
    }

    public static void spores(Cast cast, Vec3 center, List<Vec3> sites, int age) {
        sendNear(cast, center, 64, new SporeField(cast.caster.getId(), cast.visualSequence, center, sites, age));
    }

    public static void hallucinate(ServerPlayer victim) {
        send(victim, new Hallucination(victim.getId()));
    }

    public record MistZone(long id,Vec3 center,int age,boolean rival,boolean owner) implements CustomPacketPayload {
        public static final Type<MistZone> ID=new Type<>(ArcaneGrimoires.id("mist_zone"));
        public static final StreamCodec<RegistryFriendlyByteBuf,MistZone> CODEC=StreamCodec.of((buf,p)->{
            buf.writeVarLong(p.id);writeVec(buf,p.center);buf.writeVarInt(p.age);buf.writeBoolean(p.rival);buf.writeBoolean(p.owner);
        },buf->new MistZone(buf.readVarLong(),readVec(buf),buf.readVarInt(),buf.readBoolean(),buf.readBoolean()));
        @Override public Type<MistZone> type(){return ID;}
    }

    public record LeviathanCue(int player, long sequence, LeviathanStage stage, Vec3 origin, Vec3 target,
                                Vec3 facing, int flight, float progress, Vec3 point) implements CustomPacketPayload {
        public static final Type<LeviathanCue> ID = new Type<>(ArcaneGrimoires.id("leviathan_bite"));
        public static final StreamCodec<RegistryFriendlyByteBuf, LeviathanCue> CODEC = StreamCodec.of((buf, cue) -> {
            buf.writeVarInt(cue.player);
            buf.writeVarLong(cue.sequence);
            buf.writeEnum(cue.stage);
            writeVec(buf, cue.origin);
            writeVec(buf, cue.target);
            writeVec(buf, cue.facing);
            buf.writeByte(cue.flight);
            buf.writeFloat(cue.progress);
            writeVec(buf, cue.point);
        }, buf -> new LeviathanCue(buf.readVarInt(), buf.readVarLong(), buf.readEnum(LeviathanStage.class),
                readVec(buf), readVec(buf), readVec(buf), buf.readUnsignedByte(), buf.readFloat(), readVec(buf)));

        @Override public Type<LeviathanCue> type() { return ID; }
    }

    public record DelugeState(int player, long sequence, Vec3 origin, Vec3 center, int age) implements CustomPacketPayload {
        public static final Type<DelugeState> ID = new Type<>(ArcaneGrimoires.id("leviathan_deluge"));
        public static final StreamCodec<RegistryFriendlyByteBuf, DelugeState> CODEC = StreamCodec.of((buf, state) -> {
            buf.writeVarInt(state.player);
            buf.writeVarLong(state.sequence);
            writeVec(buf, state.origin);
            writeVec(buf, state.center);
            buf.writeVarInt(state.age);
        }, buf -> new DelugeState(buf.readVarInt(), buf.readVarLong(), readVec(buf), readVec(buf), buf.readVarInt()));

        @Override public Type<DelugeState> type() { return ID; }
    }

    public record SurfState(int player,long sequence,int age,float bank) implements CustomPacketPayload {
        public static final Type<SurfState> ID = new Type<>(ArcaneGrimoires.id("surf_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf,SurfState> CODEC = StreamCodec.of((buf,state)->{
            buf.writeVarInt(state.player); buf.writeVarLong(state.sequence); buf.writeVarInt(state.age); buf.writeFloat(state.bank);
        },buf->new SurfState(buf.readVarInt(),buf.readVarLong(),buf.readVarInt(),buf.readFloat()));
        @Override public Type<SurfState> type() { return ID; }
    }

    public record VortexState(int player, long sequence, Vec3 center, int age) implements CustomPacketPayload {
        public static final Type<VortexState> ID = new Type<>(ArcaneGrimoires.id("abyssal_vortex"));
        public static final StreamCodec<RegistryFriendlyByteBuf, VortexState> CODEC = StreamCodec.of((buf, state) -> {
            buf.writeVarInt(state.player);
            buf.writeVarLong(state.sequence);
            writeVec(buf, state.center);
            buf.writeVarInt(state.age);
        }, buf -> new VortexState(buf.readVarInt(), buf.readVarLong(), readVec(buf), buf.readVarInt()));
        @Override public Type<VortexState> type() { return ID; }
    }

    public record AtomicState(int player, long sequence, Vec3 target, int age) implements CustomPacketPayload {
        public static final Type<AtomicState> ID = new Type<>(ArcaneGrimoires.id("stellar_atomic"));
        public static final StreamCodec<RegistryFriendlyByteBuf, AtomicState> CODEC = StreamCodec.of((buf, state) -> {
            buf.writeVarInt(state.player);
            buf.writeVarLong(state.sequence);
            writeVec(buf, state.target);
            buf.writeVarInt(state.age);
        }, buf -> new AtomicState(buf.readVarInt(), buf.readVarLong(), readVec(buf), buf.readVarInt()));
        @Override public Type<AtomicState> type() { return ID; }
    }

    public record BlackHoleState(int player, long sequence, Vec3 center, int age) implements CustomPacketPayload {
        public static final Type<BlackHoleState> ID = new Type<>(ArcaneGrimoires.id("stellar_black_hole"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BlackHoleState> CODEC = StreamCodec.of((buf, state) -> {
            buf.writeVarInt(state.player);
            buf.writeVarLong(state.sequence);
            writeVec(buf, state.center);
            buf.writeVarInt(state.age);
        }, buf -> new BlackHoleState(buf.readVarInt(), buf.readVarLong(), readVec(buf), buf.readVarInt()));
        @Override public Type<BlackHoleState> type() { return ID; }
    }

    public record RealityRiftState(int player, long sequence, Vec3 origin, float yaw, int age) implements CustomPacketPayload {
        public static final Type<RealityRiftState> ID = new Type<>(ArcaneGrimoires.id("stellar_reality_rift"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RealityRiftState> CODEC = StreamCodec.of((buf, state) -> {
            buf.writeVarInt(state.player);
            buf.writeVarLong(state.sequence);
            writeVec(buf, state.origin);
            buf.writeFloat(state.yaw);
            buf.writeVarInt(state.age);
        }, buf -> new RealityRiftState(buf.readVarInt(), buf.readVarLong(), readVec(buf), buf.readFloat(), buf.readVarInt()));
        @Override public Type<RealityRiftState> type() { return ID; }
    }

    public record LoopAnchor(long id, int target, int caster, LoopStage stage, int age, Vec3 anchor, Vec3 endpoint)
            implements CustomPacketPayload {
        public static final Type<LoopAnchor> ID = new Type<>(ArcaneGrimoires.id("temporal_loop"));
        public static final StreamCodec<RegistryFriendlyByteBuf, LoopAnchor> CODEC = StreamCodec.of((buf, cue) -> {
            buf.writeVarLong(cue.id);
            buf.writeVarInt(cue.target);
            buf.writeVarInt(cue.caster);
            buf.writeEnum(cue.stage);
            buf.writeByte(cue.age);
            writeVec(buf, cue.anchor);
            writeVec(buf, cue.endpoint);
        }, buf -> new LoopAnchor(buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), buf.readEnum(LoopStage.class), buf.readUnsignedByte(),
                readVec(buf), readVec(buf)));

        @Override public Type<LoopAnchor> type() { return ID; }
    }

    public record Stasis(int target, StasisStage stage, int age, Vec3 center, float size) implements CustomPacketPayload {
        public static final Type<Stasis> ID = new Type<>(ArcaneGrimoires.id("localized_stasis"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Stasis> CODEC = StreamCodec.of((buf, state) -> {
            buf.writeVarInt(state.target);
            buf.writeEnum(state.stage);
            buf.writeByte(state.age);
            writeVec(buf, state.center);
            buf.writeFloat(state.size);
        }, buf -> new Stasis(buf.readVarInt(), buf.readEnum(StasisStage.class), buf.readUnsignedByte(), readVec(buf), buf.readFloat()));
        @Override public Type<Stasis> type() { return ID; }
    }

    /** One recipient of a cast; each tactical ally receives its own pair of traveling clocks. */
    public record Acceleration(int caster, long sequence, int target, boolean tactical, Vec3 first, Vec3 second,
                               Vec3 third, Vec3 fallbackChest) implements CustomPacketPayload {
        public static final Type<Acceleration> ID = new Type<>(ArcaneGrimoires.id("clock_absorption"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Acceleration> CODEC = StreamCodec.of((buf, cue) -> {
            buf.writeVarInt(cue.caster);
            buf.writeVarLong(cue.sequence);
            buf.writeVarInt(cue.target);
            buf.writeBoolean(cue.tactical);
            writeVec(buf,cue.first);
            writeVec(buf,cue.second);
            writeVec(buf,cue.third);
            writeVec(buf,cue.fallbackChest);
        }, buf -> new Acceleration(buf.readVarInt(),buf.readVarLong(),buf.readVarInt(),buf.readBoolean(),
                readVec(buf),readVec(buf),readVec(buf),readVec(buf)));
        @Override public Type<Acceleration> type() { return ID; }
    }

    public record Paradox(int player) implements CustomPacketPayload {
        public static final Type<Paradox> ID = new Type<>(ArcaneGrimoires.id("healing_paradox"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Paradox> CODEC = StreamCodec.of(
                (buf, light) -> buf.writeVarInt(light.player), buf -> new Paradox(buf.readVarInt()));
        @Override public Type<Paradox> type() { return ID; }
    }

    public record ForesightOrbit(int player, int ticks, int charges, Vec3 spent) implements CustomPacketPayload {
        public static final Type<ForesightOrbit> ID = new Type<>(ArcaneGrimoires.id("foresight_orbit"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ForesightOrbit> CODEC = StreamCodec.of((buf, orbit) -> {
            buf.writeVarInt(orbit.player);
            buf.writeByte(orbit.ticks);
            buf.writeByte(orbit.charges);
            buf.writeBoolean(orbit.spent != null);
            if (orbit.spent != null) { writeVec(buf, orbit.spent); }
        }, buf -> new ForesightOrbit(buf.readVarInt(), buf.readUnsignedByte(), buf.readUnsignedByte(),
                buf.readBoolean() ? readVec(buf) : null));
        @Override public Type<ForesightOrbit> type() { return ID; }
    }

    public record ForesightNotice() implements CustomPacketPayload {
        public static final Type<ForesightNotice> ID = new Type<>(ArcaneGrimoires.id("foresight_notice"));
        private static final ForesightNotice INSTANCE = new ForesightNotice();
        public static final StreamCodec<RegistryFriendlyByteBuf, ForesightNotice> CODEC = StreamCodec.unit(INSTANCE);
        @Override public Type<ForesightNotice> type() { return ID; }
    }

    public record ChronoZone(long id, int age, Vec3 center, Vec3 facing, int caster, Vec3 origin) implements CustomPacketPayload {
        public static final Type<ChronoZone> ID = new Type<>(ArcaneGrimoires.id("chronostasis_zone"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ChronoZone> CODEC = StreamCodec.of((buf, zone) -> {
            buf.writeVarLong(zone.id);
            buf.writeVarInt(zone.age + Chronostasis.DEPLOY_TICKS);
            writeVec(buf, zone.center);
            writeVec(buf, zone.facing);
            buf.writeVarInt(zone.caster);
            writeVec(buf,zone.origin);
        }, buf -> new ChronoZone(buf.readVarLong(), buf.readVarInt() - Chronostasis.DEPLOY_TICKS, readVec(buf), readVec(buf), buf.readVarInt(), readVec(buf)));
        @Override public Type<ChronoZone> type() { return ID; }
    }

    public record ChronoPose(int entity, long field, boolean frozen, Vec3 feet, Vec3 velocity,
                             float yaw, float pitch, float head) implements CustomPacketPayload {
        public static final Type<ChronoPose> ID = new Type<>(ArcaneGrimoires.id("chronostasis_pose"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ChronoPose> CODEC = StreamCodec.of((buf, pose) -> {
            buf.writeVarInt(pose.entity);
            buf.writeVarLong(pose.field);
            buf.writeBoolean(pose.frozen);
            writeVec(buf, pose.feet);
            writeVec(buf, pose.velocity);
            buf.writeFloat(pose.yaw);
            buf.writeFloat(pose.pitch);
            buf.writeFloat(pose.head);
        }, buf -> new ChronoPose(buf.readVarInt(), buf.readVarLong(), buf.readBoolean(), readVec(buf), readVec(buf),
                buf.readFloat(), buf.readFloat(), buf.readFloat()));
        @Override public Type<ChronoPose> type() { return ID; }
    }

    /** Remaining zero is an immediate cancellation/re-freeze or domain break. */
    public record ChronoSynchrony(long field, int caster, int target, int age, int remaining, Vec3 origin)
            implements CustomPacketPayload {
        public static final Type<ChronoSynchrony> ID = new Type<>(ArcaneGrimoires.id("chrono_synchrony"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ChronoSynchrony> CODEC = StreamCodec.of((buf, cue) -> {
            buf.writeVarLong(cue.field);
            buf.writeVarInt(cue.caster);
            buf.writeVarInt(cue.target);
            buf.writeVarInt(cue.age);
            buf.writeVarInt(cue.remaining);
            writeVec(buf, cue.origin);
        }, buf -> new ChronoSynchrony(buf.readVarLong(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), readVec(buf)));
        @Override public Type<ChronoSynchrony> type() { return ID; }
    }

    public record MeteorGate(int player, long sequence, Vec3 feet, float pitch, float yaw, int age, boolean open)
            implements CustomPacketPayload {
        public static final Type<MeteorGate> ID = new Type<>(ArcaneGrimoires.id("meteor_gate"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MeteorGate> CODEC = StreamCodec.of((buf, gate) -> {
            buf.writeVarInt(gate.player);
            buf.writeVarLong(gate.sequence);
            writeVec(buf, gate.feet);
            buf.writeFloat(gate.pitch);
            buf.writeFloat(gate.yaw);
            buf.writeByte(gate.age);
            buf.writeBoolean(gate.open);
        }, buf -> new MeteorGate(buf.readVarInt(), buf.readVarLong(), readVec(buf), buf.readFloat(), buf.readFloat(),
                buf.readUnsignedByte(), buf.readBoolean()));
        @Override public Type<MeteorGate> type() { return ID; }
    }

    public record MeteorFlight(int player, long sequence, int index, Vec3 point, Vec3 direction, boolean impact)
            implements CustomPacketPayload {
        public static final Type<MeteorFlight> ID = new Type<>(ArcaneGrimoires.id("meteor_flight"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MeteorFlight> CODEC = StreamCodec.of((buf, shot) -> {
            buf.writeVarInt(shot.player);
            buf.writeVarLong(shot.sequence);
            buf.writeByte(shot.index);
            writeVec(buf, shot.point);
            writeVec(buf, shot.direction);
            buf.writeBoolean(shot.impact);
        }, buf -> new MeteorFlight(buf.readVarInt(), buf.readVarLong(), buf.readUnsignedByte(), readVec(buf), readVec(buf),
                buf.readBoolean()));
        @Override public Type<MeteorFlight> type() { return ID; }
    }

    public enum NovaStage { CHARGE, CANCEL, FLIGHT, PRESSURE, BLAST }

    public record NovaCue(int player, long sequence, NovaStage stage, Vec3 origin, Vec3 target, int charge, int duration,
                          boolean colossal, List<Vec3> vents) implements CustomPacketPayload {
        public static final Type<NovaCue> ID = new Type<>(ArcaneGrimoires.id("ash_supernova"));
        public static final StreamCodec<RegistryFriendlyByteBuf, NovaCue> CODEC = StreamCodec.of((buf, cue) -> {
            buf.writeVarInt(cue.player);
            buf.writeVarLong(cue.sequence);
            buf.writeEnum(cue.stage);
            writeVec(buf, cue.origin);
            writeVec(buf, cue.target);
            buf.writeByte(cue.charge);
            buf.writeByte(cue.duration);
            buf.writeBoolean(cue.colossal);
            buf.writeByte(cue.vents.size());
            cue.vents.forEach(vent -> writeVec(buf, vent));
        }, NovaCue::read);

        private static NovaCue read(RegistryFriendlyByteBuf buf) {
            int player = buf.readVarInt();
            long sequence = buf.readVarLong();
            NovaStage stage = buf.readEnum(NovaStage.class);
            Vec3 start = readVec(buf), target = readVec(buf);
            int charge = buf.readUnsignedByte(), duration = buf.readUnsignedByte();
            boolean colossal = buf.readBoolean();
            int count = buf.readUnsignedByte();
            if (count > 8) { throw new IllegalArgumentException("A Supernova has at most eight vents"); }
            var vents = new ArrayList<Vec3>(count);
            for (int i = 0; i < count; i++) { vents.add(readVec(buf)); }
            return new NovaCue(player, sequence, stage, start, target, charge, duration, colossal, List.copyOf(vents));
        }

        @Override public Type<NovaCue> type() { return ID; }
    }

    public record SolarState(int player, long sequence, Vec3 point, int age) implements CustomPacketPayload {
        public static final Type<SolarState> ID = new Type<>(ArcaneGrimoires.id("solar_pillar"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SolarState> CODEC = StreamCodec.of((buf, data) -> {
            buf.writeVarInt(data.player);
            buf.writeVarLong(data.sequence);
            writeVec(buf, data.point);
            buf.writeVarInt(data.age);
        }, buf -> new SolarState(buf.readVarInt(), buf.readVarLong(), readVec(buf), buf.readVarInt()));

        @Override public Type<SolarState> type() { return ID; }
    }

    private static void writeVec(RegistryFriendlyByteBuf buf, Vec3 v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    private static Vec3 readVec(RegistryFriendlyByteBuf buf) {
        return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Appearance.ID, Appearance.CODEC);
        PayloadTypeRegistry.playS2C().register(StorageRift.ID,StorageRift.CODEC);
        PayloadTypeRegistry.playS2C().register(SpellCue.ID, SpellCue.CODEC);
        PayloadTypeRegistry.playS2C().register(SaberCue.ID, SaberCue.CODEC);
        PayloadTypeRegistry.playS2C().register(PillarFallCue.ID, PillarFallCue.CODEC);
        PayloadTypeRegistry.playS2C().register(ThornLeap.ID, ThornLeap.CODEC);
        PayloadTypeRegistry.playS2C().register(ThornLash.ID, ThornLash.CODEC);
        PayloadTypeRegistry.playS2C().register(AirDrop.ID, AirDrop.CODEC);
        PayloadTypeRegistry.playS2C().register(SparkTrace.ID, SparkTrace.CODEC);
        PayloadTypeRegistry.playS2C().register(PressureTrace.ID,PressureTrace.CODEC);
        PayloadTypeRegistry.playS2C().register(WallStamp.ID, WallStamp.CODEC);
        PayloadTypeRegistry.playS2C().register(PhoenixState.ID, PhoenixState.CODEC);
        PayloadTypeRegistry.playS2C().register(MagmaStun.ID, MagmaStun.CODEC);
        PayloadTypeRegistry.playS2C().register(AgingRay.ID, AgingRay.CODEC);
        PayloadTypeRegistry.playS2C().register(Stasis.ID, Stasis.CODEC);
        PayloadTypeRegistry.playS2C().register(LoopAnchor.ID, LoopAnchor.CODEC);
        PayloadTypeRegistry.playS2C().register(BubbleCue.ID,BubbleCue.CODEC);
        PayloadTypeRegistry.playS2C().register(ShellCue.ID,ShellCue.CODEC);
        PayloadTypeRegistry.playS2C().register(MistZone.ID,MistZone.CODEC);
        PayloadTypeRegistry.playS2C().register(LeviathanCue.ID, LeviathanCue.CODEC);
        PayloadTypeRegistry.playS2C().register(DelugeState.ID, DelugeState.CODEC);
        PayloadTypeRegistry.playS2C().register(SporeField.ID, SporeField.CODEC);
        PayloadTypeRegistry.playS2C().register(Hallucination.ID, Hallucination.CODEC);
        PayloadTypeRegistry.playS2C().register(GaleVolley.ID,GaleVolley.CODEC);
        PayloadTypeRegistry.playS2C().register(IceCue.ID, IceCue.CODEC);
        PayloadTypeRegistry.playS2C().register(WindCue.ID, WindCue.CODEC);
        PayloadTypeRegistry.playS2C().register(Dart.ID,Dart.CODEC);
        PayloadTypeRegistry.playS2C().register(Vine.ID,Vine.CODEC);
        PayloadTypeRegistry.playS2C().register(RootGrip.ID, RootGrip.CODEC);
        PayloadTypeRegistry.playS2C().register(EdenState.ID, EdenState.CODEC);
        PayloadTypeRegistry.playS2C().register(SurfState.ID,SurfState.CODEC);
        PayloadTypeRegistry.playS2C().register(VortexState.ID, VortexState.CODEC);
        PayloadTypeRegistry.playS2C().register(BlackHoleState.ID, BlackHoleState.CODEC);
        PayloadTypeRegistry.playS2C().register(AtomicState.ID, AtomicState.CODEC);
        PayloadTypeRegistry.playS2C().register(RealityRiftState.ID, RealityRiftState.CODEC);
        PayloadTypeRegistry.playS2C().register(Acceleration.ID, Acceleration.CODEC);
        PayloadTypeRegistry.playS2C().register(Paradox.ID, Paradox.CODEC);
        PayloadTypeRegistry.playS2C().register(ForesightOrbit.ID, ForesightOrbit.CODEC);
        PayloadTypeRegistry.playS2C().register(ForesightNotice.ID, ForesightNotice.CODEC);
        PayloadTypeRegistry.playS2C().register(ChronoZone.ID, ChronoZone.CODEC);
        PayloadTypeRegistry.playS2C().register(ChronoPose.ID, ChronoPose.CODEC);
        PayloadTypeRegistry.playS2C().register(ChronoSynchrony.ID, ChronoSynchrony.CODEC);
        PayloadTypeRegistry.playS2C().register(MeteorGate.ID, MeteorGate.CODEC);
        PayloadTypeRegistry.playS2C().register(MeteorFlight.ID, MeteorFlight.CODEC);
        PayloadTypeRegistry.playS2C().register(NovaCue.ID, NovaCue.CODEC);
        PayloadTypeRegistry.playS2C().register(SolarState.ID, SolarState.CODEC);
        PayloadTypeRegistry.playS2C().register(SteelCue.ID, SteelCue.CODEC);
        PayloadTypeRegistry.playS2C().register(OrbitCue.ID, OrbitCue.CODEC);
        PayloadTypeRegistry.playS2C().register(WellCue.ID, WellCue.CODEC);
        PayloadTypeRegistry.playS2C().register(ImbueCue.ID, ImbueCue.CODEC);
        PayloadTypeRegistry.playS2C().register(RiseCue.ID, RiseCue.CODEC);
        PayloadTypeRegistry.playS2C().register(PlungeCue.ID, PlungeCue.CODEC);
        PayloadTypeRegistry.playS2C().register(CollapseCue.ID, CollapseCue.CODEC);
        PayloadTypeRegistry.playS2C().register(StoneCue.ID, StoneCue.CODEC);
        PayloadTypeRegistry.playS2C().register(CrimsonCue.ID, CrimsonCue.CODEC);
        PayloadTypeRegistry.playS2C().register(ComboCue.ID, ComboCue.CODEC);
        PayloadTypeRegistry.playS2C().register(ForbiddenCue.ID, ForbiddenCue.CODEC);
        PayloadTypeRegistry.playS2C().register(SteelCue.Flock.ID, SteelCue.Flock.CODEC);
        EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
            Chronostasis.tracking(entity, viewer);
            if (entity instanceof ServerPlayer player) {
                send(viewer, appearance(player));
                if (ThornBeast.leaping(player)) send(viewer, new ThornLeap(player.getId(), ThornLeap.Phase.RISE));
                int foresight = SpellEffects.foresightCharges(player);
                if (foresight > 0) { send(viewer, foresightCue(player, foresight, null)); }
                sendPhoenix(player, viewer);
                com.arcanegrimoires.magic.WaterShell.tracking(player,viewer);
                MeteorGate meteor = MeteorShower.snapshot(player);
                if (meteor != null) { send(viewer, meteor); }
                NovaCue nova = Supernova.snapshot(player);
                if (nova != null) { send(viewer, nova); }
                for (SteelCue steel : SteelSpells.snapshots(player)) { send(viewer, steel); }
                for (CrimsonCue crimson : LightningSpells.snapshots(player)) { send(viewer, crimson); }
                OrbitCue orbit = com.arcanegrimoires.magic.StoneOrbit.snapshot(player);
                if (orbit != null) { send(viewer, orbit); }
                WellCue well = com.arcanegrimoires.magic.GravityWell.snapshot(player);
                if (well != null) { send(viewer, well); }
                ImbueCue imbue = com.arcanegrimoires.magic.Imbue.snapshot(player);
                if (imbue != null) { send(viewer, imbue); }
            }
            CrimsonCue charged = StaticCharge.snapshot(entity);
            if (charged != null) { send(viewer, charged); }
            RiseCue rise = com.arcanegrimoires.magic.RaisedGround.snapshot(entity);
            if (rise != null) { send(viewer, rise); }
            PlungeCue plunge = com.arcanegrimoires.magic.Plunge.snapshot(entity);
            if (plunge != null) { send(viewer, plunge); }
            CollapseCue collapse = com.arcanegrimoires.magic.GravityCollapse.snapshot(entity);
            if (collapse != null) { send(viewer, collapse); }
            int stun = SpellEffects.remaining(entity, SpellEffects.Mark.MAGMA_STUN);
            if (stun > 0) { send(viewer, new MagmaStun(entity.getId(), stun)); }
            int aging = SpellEffects.remaining(entity, SpellEffects.Mark.AGING_RAY);
            if (aging > 0) { send(viewer, new AgingRay(entity.getId(), aging)); }
            if (entity instanceof LivingEntity target) {
                int held = SpellEffects.remainingWard(target, SpellEffects.Ward.STASIS);
                if (held > 0) { send(viewer, stasisCue(target, StasisStage.START, TimeSpells.STASIS_TICKS - held)); }
            }
        });
    }

    public static void meteorGate(Cast cast, MeteorGate gate) {
        sendNear(cast, gate.feet().add(0, MeteorShower.HEIGHT, 0), 72, gate);
    }

    public static void meteorFlight(Cast cast, int index, Vec3 point, Vec3 direction, boolean impact) {
        sendNear(cast, point, 90, new MeteorFlight(cast.player.getId(), cast.visualSequence, index, point, direction, impact));
    }

    public static void nova(Cast cast, NovaCue cue) {
        sendNear(cast, cue.target(), 112, cue);
    }

    public static void solarState(Cast cast, Vec3 point, int age) {
        sendNear(cast, point, 96, new SolarState(cast.player.getId(), cast.visualSequence, point, age));
    }

    public static void orbit(Cast cast, OrbitCue cue) { sendNear(cast, cast.player.position(), 90, cue); }
    public static void well(Cast cast, WellCue cue) { sendNear(cast, cast.player.position(), 90, cue); }
    public static void imbue(Cast cast, Vec3 point, ImbueCue cue) { sendNear(cast, point, 90, cue); }
    public static void rise(Cast cast, Vec3 point, RiseCue cue) { sendNear(cast, point, 96, cue); }
    public static void plunge(Cast cast, Vec3 point, PlungeCue cue) { sendNear(cast, point, 96, cue); }
    public static void collapse(Cast cast, Vec3 point, CollapseCue cue) { sendNear(cast, point, 96, cue); }
    public static void combo(Cast cast, ComboCue cue) { sendNear(cast, cue.points().getFirst(), 80, cue); }
    public static void forbidden(net.minecraft.server.level.ServerLevel level, ForbiddenCue cue) {
        for (ServerPlayer viewer : PlayerLookup.around(level, cue.at(), 80)) { send(viewer, cue); }
    }
    static void steel(Cast cast, Vec3 point, SteelCue cue) { sendNear(cast, point, 90, cue); }
    static void stone(Cast cast, Vec3 point, StoneCue cue) { sendNear(cast, point, 80, cue); }
    static void crimson(Cast cast, Vec3 point, CrimsonCue cue) { sendNear(cast, point, 90, cue); }
    public static void crimson(net.minecraft.server.level.ServerLevel level, Vec3 point, CrimsonCue cue) {
        for (ServerPlayer viewer : PlayerLookup.around(level, point, 90)) { send(viewer, cue); }
    }
    public static void steelFlock(Cast cast, List<SteelCue.Blade> blades) {
        sendNear(cast, blades.getFirst().point(), 90, new SteelCue.Flock(cast.player.getId(), cast.visualSequence, blades));
    }

    private static void sendNear(Cast cast, Vec3 point, double radius, CustomPacketPayload cue) {
        var viewers = new HashSet<>(PlayerLookup.around(cast.level, point, radius));
        if (cast.player != null && cast.player.level() == cast.level && !cast.player.hasDisconnected()) {
            viewers.add(cast.player);
            viewers.addAll(PlayerLookup.tracking(cast.player));
        } else if (cast.player == null && cast.caster.level() == cast.level && !cast.caster.isRemoved()) {
            viewers.addAll(PlayerLookup.tracking(cast.caster));
        }
        for (ServerPlayer viewer : viewers) { send(viewer, cue); }
    }

    public static void magmaStun(net.minecraft.world.entity.LivingEntity target) {
        var cue = new MagmaStun(target.getId(), SpellEffects.remaining(target, SpellEffects.Mark.MAGMA_STUN));
        if (target instanceof ServerPlayer player) { broadcast(player, cue); }
        else { for (ServerPlayer viewer : PlayerLookup.tracking(target)) { send(viewer, cue); } }
    }

    public static void agingRay(net.minecraft.world.entity.LivingEntity target) {
        var cue = new AgingRay(target.getId(), SpellEffects.remaining(target, SpellEffects.Mark.AGING_RAY));
        if (target instanceof ServerPlayer player) { broadcast(player, cue); }
        else { for (ServerPlayer viewer : PlayerLookup.tracking(target)) { send(viewer, cue); } }
    }

    public static void stasis(LivingEntity target, StasisStage stage) {
        int age = TimeSpells.STASIS_TICKS - SpellEffects.remainingWard(target, SpellEffects.Ward.STASIS);
        var cue = stasisCue(target, stage, age);
        if (target instanceof ServerPlayer player) { broadcast(player, cue); }
        else { for (ServerPlayer viewer : PlayerLookup.tracking(target)) { send(viewer, cue); } }
    }

    public static void temporalLoop(ServerPlayer viewer, LoopAnchor cue) { send(viewer, cue); }
    public static void bubble(ServerPlayer viewer,BubbleCue cue){send(viewer,cue);}
    public static void shell(ServerPlayer viewer,ShellCue cue){send(viewer,cue);}
    public static void mist(ServerPlayer viewer,MistZone cue){send(viewer,cue);}

    public static void leviathan(Cast cast, LeviathanCue cue) { sendNear(cast, cue.point(), 72, cue); }

    public static void delugeState(Cast cast, Vec3 origin, Vec3 center, int age) {
        sendNear(cast, center, 112, new DelugeState(cast.caster.getId(), cast.visualSequence, origin, center, age));
    }

    public static void eden(Cast cast, Vec3 center, int age, ThornWoodSpecies.Blend palette,
                            List<EdenFlora.Site> sites, List<EdenFlora.Roots> roots, EdenFlora.Bounty bounty) {
        sendNear(cast, center, EdenGarden.VISUAL_RANGE,
                new EdenState(cast.player.getId(), cast.visualSequence,
                        cast.eye.add(cast.forward.scale(.55)).add(cast.right.scale(.23)).add(0, -.39, 0),
                        center, cast.forward, age, palette, List.copyOf(sites), List.copyOf(roots), bounty));
    }

    public static void surf(Cast cast,int age,float bank) {
        sendNear(cast,cast.caster.position(),80,new SurfState(cast.caster.getId(),cast.visualSequence,age,bank));
    }
    public static void atomic(Cast cast, Vec3 target, int age) {
        sendNear(cast, target, com.arcanegrimoires.magic.AtomicCollapse.VISUAL_RANGE,
                new AtomicState(cast.player.getId(), cast.visualSequence, target, age));
    }

    public static void blackHole(Cast cast, Vec3 center, int age) {
        sendNear(cast, center, com.arcanegrimoires.magic.BlackHole.VISUAL_RANGE,
                new BlackHoleState(cast.player.getId(), cast.visualSequence, center, age));
    }

    public static void realityRift(Cast cast, Vec3 origin, float yaw, int age) {
        sendNear(cast, origin, com.arcanegrimoires.magic.RealityRift.VISUAL_RANGE,
                new RealityRiftState(cast.player.getId(), cast.visualSequence, origin, yaw, age));
    }

    public static void vortexState(Cast cast, Vec3 center, int age) {
        sendNear(cast, center, 80, new VortexState(cast.caster.getId(), cast.visualSequence, center, age));
    }

    private static Stasis stasisCue(LivingEntity target, StasisStage stage, int age) {
        float size = Math.clamp(Math.max(target.getBbWidth(), target.getBbHeight()) * .80F, .66F, 2.65F);
        return new Stasis(target.getId(), stage, age, target.getBoundingBox().getCenter(), size);
    }

    public static void acceleration(Cast cast,List<ServerPlayer> allies) {
        Vec3[] seals=new Vec3[3];
        for(int i=0;i<3;i++){
            double a=Math.PI*2*i/3+Math.PI;
            Vec3 at=cast.player.position().add(cast.forward.scale(Math.cos(a)*1.42))
                    .add(cast.right.scale(Math.sin(a)*1.42));
            var hit=cast.level.clip(new net.minecraft.world.level.ClipContext(at.add(0,.35,0),at.add(0,-4.5,0),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,cast.player));
            seals[i]=(hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS?at:hit.getLocation()).add(0,.055,0);
        }
        boolean tactical=!allies.isEmpty();
        sendAcceleration(cast,cast.player,tactical,seals);
        for(var ally:allies)sendAcceleration(cast,ally,true,seals);
    }

    private static void sendAcceleration(Cast cast,ServerPlayer recipient,boolean tactical,Vec3[] seals){
        sendNear(cast,cast.player.position(),64,new Acceleration(cast.player.getId(),cast.visualSequence,recipient.getId(),
                tactical,seals[0],seals[1],seals[2],recipient.position().add(0,recipient.getBbHeight()*.57,0)));
    }

    public static void paradox(ServerPlayer player) {
        broadcast(player, new Paradox(player.getId()));
    }

    public static void foresight(ServerPlayer player, int charges, Vec3 spent) {
        broadcast(player, foresightCue(player, charges, spent));
    }

    private static ForesightOrbit foresightCue(ServerPlayer player, int charges, Vec3 spent) {
        return new ForesightOrbit(player.getId(), SpellEffects.remainingWard(player, SpellEffects.Ward.FORESIGHT), charges, spent);
    }

    public static void foresightNotice(ServerPlayer attacker) {
        send(attacker, ForesightNotice.INSTANCE);
    }

    public static void chronoZone(ServerPlayer viewer, long id, int age, Vec3 center, Vec3 facing, int caster, Vec3 origin) {
        send(viewer, new ChronoZone(id, age, center, facing, caster, origin));
    }

    public static ChronoPose chronoPose(Entity entity, long field, boolean frozen) {
        return new ChronoPose(entity.getId(), field, frozen, entity.position(), entity.getDeltaMovement(),
                entity.getYRot(), entity.getXRot(), entity.getYHeadRot());
    }

    public static void chronoPose(ServerPlayer viewer, ChronoPose pose) { send(viewer, pose); }
    public static void chronoSynchrony(ServerPlayer viewer, ChronoSynchrony cue) { send(viewer, cue); }

    public static void chronoFreeze(Entity entity, long field, boolean frozen) {
        var pose = chronoPose(entity, field, frozen);
        if (entity instanceof ServerPlayer player) { broadcast(player, pose); }
        else { for (var viewer : PlayerLookup.tracking(entity)) { send(viewer, pose); } }
    }

    public static void phoenix(ServerPlayer player) {
        broadcast(player, new PhoenixState(player.getId(), GrimoireHolder.of(player).phoenixTicks));
    }

    public static void sendPhoenix(ServerPlayer player, ServerPlayer viewer) {
        int remaining = GrimoireHolder.of(player).phoenixTicks;
        if (remaining > 0) { send(viewer, new PhoenixState(player.getId(), remaining)); }
    }

    private static Appearance appearance(ServerPlayer player) {
        var data = GrimoireHolder.of(player);
        return new Appearance(player.getId(), data.binding ? "" : data.first, data.binding ? "" : data.second, data.active,
                data.manifested && !data.binding, data.manifested && data.dual() && !data.binding ? data.manifestFocus : 0, SpellEffects.movementFlags(player));
    }

    public static void sync(ServerPlayer player) {
        var data = GrimoireHolder.of(player);
        Appearance cue = appearance(player);
        String signature = cue.first + "/" + cue.second + "/" + cue.active + "/" + cue.open + "/" + cue.focus;
        if (signature.equals(data.lastAppearance) && cue.movement == data.lastVisualFlags
                && player.tickCount % 100 != 0) { return; }
        data.lastAppearance = signature;
        data.lastVisualFlags = cue.movement;
        broadcast(player, cue);
    }

    public static void cast(Cast cast, int slot) {
        Vec3 hit = cast.visualImpact();
        Vec3 focus = cast.visualFocus();
        if (focus == null && cast.eye.distanceToSqr(cast.player.getEyePosition()) > 4) {
            focus = cast.player.getEyePosition();
        }
        Vec3 target = hit != null ? hit : focus != null ? focus : cast.aimPoint(slot >= 6 ? 18 : 12);
        broadcast(cast.player, cue(cast, slot, target, false, hit != null, cast.visualHeavyImpact()));
    }

    public static void impact(Cast cast, int slot, Vec3 point, boolean heavy) {
        broadcast(cast.player, cue(cast, slot, point, true, true, heavy));
    }

    public static void wallIntercept(Cast cast, int slot, Vec3 point) {
        // An impact without entity contact is a projectile intercepted at the wall.
        broadcast(cast.player, cue(cast, slot, point, true, false, false));
    }

    public static void wallStamp(Cast cast, Vec3 point) {
        broadcast(cast.player, new WallStamp(cast.player.getId(), cast.visualSequence, point));
    }

    public static void skyDrop(Cast cast, DropForm form, Vec3 point, Vec3 launchOffset, int delay, int flight) {
        var drop = new AirDrop(cast.book.id, form, point, launchOffset, delay, flight);
        if (form == DropForm.GLACIER) sendNear(cast, point, 100, drop);
        else broadcast(cast.player, drop);
    }

    public static void sparkTrace(Cast cast, int bolt, int step, Vec3 from, Vec3 to, boolean impact) {
        broadcast(cast.player, new SparkTrace(cast.player.getId(), cast.visualSequence, bolt, step, from, to, impact));
    }

    public static void pressureTrace(Cast cast,int shot,int step,Vec3 from,Vec3 to,Vec3 direction,boolean end,List<Vec3> impacts){
        sendNear(cast,from.lerp(to,.5),72,new PressureTrace(cast.caster.getId(),cast.visualSequence,shot,step,from,to,direction,end,impacts));
    }

    private static SpellCue cue(Cast cast, int slot, Vec3 target, boolean impact, boolean contact, boolean heavy) {
        return new SpellCue(cast.player.getId(), cast.book.id, slot, cast.visualSequence, impact, contact, heavy,
                cast.eye, cast.visualFacing(), target, impact ? List.of() : cast.visualChain());
    }

    private static void broadcast(ServerPlayer player, CustomPacketPayload payload) {
        send(player, payload);
        for (ServerPlayer viewer : PlayerLookup.tracking(player)) { send(viewer, payload); }
    }

    private static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (ServerPlayNetworking.canSend(player, payload.type())) { ServerPlayNetworking.send(player, payload); }
    }
}



