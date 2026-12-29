package com.arcanegrimoires.magic;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** One expanding front per cast. The persistent terrain ledger owns the original block states. */
final class GlacierField {
    private final Cast cast;
    private final ServerLevel level;
    private final TerrainLeases terrain;
    private final long end;
    private final Vec3 center;
    private final BlockPos origin;
    private final List<List<BlockPos>> rings = new ArrayList<>();
    private final List<BlockPos> changes = new ArrayList<>();
    private final Set<ChunkPos> chunks = new HashSet<>();
    private final List<Spire> spires = new ArrayList<>();
    private final Set<Long> bases = new HashSet<>();

    static final int SPIRES = 30, DEPTH = 5;

    static int spireHeight(int i) { return 8 + (i*7)%19; }
    static int spireWidth(int i) { return 4 + i%3; }

    static int layerWidth(int width, double t) {
        return t<.26 ? width : t<.49 ? width-1 : t<.68 ? Math.max(3,width-2) : t<.88 ? 2 : 1;
    }

    static int ring(double distance) {
        return Math.max(0,(int)Math.ceil(distance * IceAge.CHANNEL / IceAge.RADIUS)-1);
    }

    GlacierField(Cast cast, Vec3 center) {
        this.cast = cast;
        this.center = center;
        level = cast.level;
        terrain = TerrainLeases.of(level);
        end = level.getGameTime()+IceAge.DURATION;
        origin = BlockPos.containing(center);
        for (int i=0;i<IceAge.CHANNEL;i++) rings.add(new ArrayList<>());
        double radius = cast.radius(IceAge.RADIUS);
        int r = (int)Math.ceil(radius);
        for (int x=-r;x<=r;x++) for (int z=-r;z<=r;z++) {
            var p = origin.offset(x,0,z);
            double d = Math.hypot(p.getX()+.5-center.x,p.getZ()+.5-center.z);
            if (d<=radius) rings.get(ring(d / cast.radiusScale())).add(p);
        }
        // Golden-angle spacing leaves room for broad footings and a clear beam path.
        double turn = level.random.nextDouble()*Math.PI*2;
        double outer = r-10;
        Vec3 towardCaster = cast.player.position().subtract(center).multiply(1,0,1);
        for (int i=0;i<SPIRES;i++) {
            double a = turn + i*2.399963, distance = Math.sqrt(81+i*(outer*outer-81)/(SPIRES-1));
            var p = origin.offset((int)Math.round(Math.cos(a)*distance),0,(int)Math.round(Math.sin(a)*distance));
            Vec3 beam = center.add(towardCaster.normalize().scale(Math.min(distance,towardCaster.length())));
            if (p.distToCenterSqr(cast.player.position())<49 || p.distToCenterSqr(beam)<25) continue;
            int width = spireWidth(i);
            int start = 0;
            // Reserve the actual footprint, then grow only once its farthest cell has frozen.
            for (int x=-(width-1)/2;x<=width/2;x++) for (int z=-(width-1)/2;z<=width/2;z++) {
                var cell = p.offset(x,0,z);
                bases.add(cell.asLong());
                start = Math.max(start,ring(Math.hypot(cell.getX()+.5-center.x,cell.getZ()+.5-center.z) / cast.radiusScale()));
            }
            spires.add(new Spire(p,spireHeight(i),width,start,a));
        }
    }

    void expand(int age) {
        for (var p : rings.get(age)) {
            var ground = ground(p);
            if (ground==null) continue;
            BlockState surface = level.getBlockState(ground);
            if (!natural(surface) && !surface.is(Blocks.BLUE_ICE) && !surface.is(Blocks.PACKED_ICE)
                    && !surface.is(Blocks.POWDER_SNOW)) continue;
            var top = ground.above();
            var above = level.getBlockState(top);
            boolean base = bases.contains(p.asLong());
            long noise = net.minecraft.util.Mth.getSeed(p.getX()>>1,0,p.getZ()>>1);
            boolean powder = !base && above.isAir() && surface.getFluidState().isEmpty()
                    && Math.floorMod(noise,13)==0 && ground.distToCenterSqr(cast.player.position())>9;
            boolean snow = !powder && !base && level.random.nextInt(4)==0;
            var block = powder ? Blocks.POWDER_SNOW : snow || level.random.nextInt(4)==0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE;
            if (natural(surface) && !place(ground,block.defaultBlockState())) continue;
            // Keep each vertical slice in its own wave tick. Stop at caves, builds or protected cells.
            for (int depth=1;depth<=DEPTH && ground.getY()-depth>=level.getMinBuildHeight();depth++) {
                BlockPos below = ground.below(depth);
                BlockState old = level.getBlockState(below);
                if (old.is(Blocks.BLUE_ICE) || old.is(Blocks.PACKED_ICE)) continue;
                if (!natural(old)) break;
                var ice = level.random.nextInt(4)==0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE;
                if (!place(below,ice.defaultBlockState())) break;
            }
            if (snow && above.isAir()) {
                var layer = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,1+level.random.nextInt(3));
                if (layer.canSurvive(level,top)) place(top,layer);
            }
        }
        for (var spike : spires) if (age>=spike.start) spike.grow(age);
    }

    private BlockPos ground(BlockPos column) {
        if (!level.hasChunkAt(column)) return null;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,column.getX(),column.getZ())-1;
        if (y<level.getMinBuildHeight()) return null;
        BlockPos pos = column.atY(y);
        var cover = level.getBlockState(pos);
        return cover.is(Blocks.SNOW) || cover.is(Blocks.LILY_PAD) ? pos.below() : pos;
    }

    Vec3 guardSite(double x,double z) {
        BlockPos column = BlockPos.containing(center.add(x,0,z));
        if (bases.contains(column.asLong())) return null;
        var floor = ground(column);
        if (floor==null || !level.getWorldBorder().isWithinBounds(floor)
                || !level.getBlockState(floor).isFaceSturdy(level,floor,net.minecraft.core.Direction.UP)
                || level.getBlockState(floor).is(Blocks.POWDER_SNOW)) return null;
        var top = floor.above();
        double lift = level.getBlockState(top).is(Blocks.SNOW)
                ? level.getBlockState(top).getValue(SnowLayerBlock.LAYERS)/8.0 : 0;
        return Vec3.atBottomCenterOf(top).add(0,lift,0);
    }

    Vec3 surface(double x,double z) {
        var p = ground(BlockPos.containing(center.add(x,0,z)));
        return p==null ? center : Vec3.atBottomCenterOf(p.above());
    }

    static boolean natural(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND)
                || s.is(Blocks.GRAVEL) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.ICE)
                || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE)
                || s.is(Blocks.WATER) || s.is(Blocks.BUBBLE_COLUMN) || s.is(Blocks.KELP)
                || s.is(Blocks.KELP_PLANT) || s.is(Blocks.SEAGRASS) || s.is(Blocks.TALL_SEAGRASS);
    }

    private static boolean open(BlockState s) {
        return s.isAir() || s.is(Blocks.SHORT_GRASS) || s.is(Blocks.SNOW) || s.is(Blocks.FERN);
    }

    private boolean place(BlockPos pos, BlockState state) {
        if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.mayInteract(cast.player,pos)) return false;
        var old = level.getBlockState(pos);
        if (old.hasBlockEntity() || old.getDestroySpeed(level,pos)<0
                || !PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level,cast.player,pos,old,null)
                || level.getBlockState(pos)!=old || !terrain.glacier(level,pos,state,end)) return false;
        changes.add(pos);
        var chunk = new ChunkPos(pos);
        if (chunks.add(chunk)) terrain.holdIceChunk(level,chunk);
        return true;
    }

    void restore() {
        // Normal expiry is handled before scheduled jobs. Also thaw early on disconnect/death.
        if (level.getGameTime()<end) for (var pos : changes) terrain.thawGlacier(level,pos,end);
    }

    private final class Spire {
        final BlockPos column;
        final int height, width, start;
        final double angle;
        BlockPos foot;
        int built;

        Spire(BlockPos column,int height,int width,int start,double angle) {
            this.column=column;
            this.height=height;
            this.width=width;
            this.start=start;
            this.angle=angle;
        }

        void grow(int age) {
            if (age==start) {
                var base = ground(column);
                if (base==null || !(level.getBlockState(base).is(Blocks.BLUE_ICE)
                        || level.getBlockState(base).is(Blocks.PACKED_ICE))) return;
                foot=base.above();
            }
            if (foot==null || built>=height) return;
            int ticks = Math.min(12,IceAge.CHANNEL-start);
            int goal = Math.min(height, (height*(age-start+1)+ticks-1)/ticks);
            while (built<goal) {
                double t = built/(double)(height-1);
                int w = layerWidth(width,t);
                // Keep the spine supported. Chip only the outer corners of the broad steps.
                double lean = Math.min(1,t/.48);
                int dx = (int)Math.round(Math.cos(angle)*lean), dz = (int)Math.round(Math.sin(angle)*lean);
                BlockPos mid = foot.offset(dx,built,dz);
                boolean attached = false;
                int lo = -(w-1)/2, hi = w/2;
                for (int x=lo;x<=hi;x++) for (int z=lo;z<=hi;z++) {
                    if (w>=4 && (x==lo || x==hi) && (z==lo || z==hi)
                            && (Math.abs(x+dx)>1 || Math.abs(z+dz)>1) && level.random.nextInt(3)==0) continue;
                    var p = mid.offset(x,0,z);
                    if (!level.hasChunkAt(p) || !open(level.getBlockState(p))) continue;
                    var support = level.getBlockState(p.below());
                    if (!(support.is(Blocks.BLUE_ICE) || support.is(Blocks.PACKED_ICE) || built==0 && natural(support))) continue;
                    if (!level.getEntitiesOfClass(LivingEntity.class,new AABB(p).inflate(.12)).isEmpty()) continue;
                    var ice = t>.8 || level.random.nextInt(3)==0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE;
                    attached |= place(p,ice.defaultBlockState());
                }
                if (!attached) { foot=null; return; }
                built++;
            }
        }
    }
}
