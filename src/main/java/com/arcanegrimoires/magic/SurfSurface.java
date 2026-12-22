package com.arcanegrimoires.magic;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Shared surface sampling for wave buoyancy and its visual waterline. */
public final class SurfSurface {
    public static final double CREST = .94;
    private SurfSurface() {}

    public static double waterline(Level level, Vec3 at, Entity rider, int up, int down) {
        BlockPos column = BlockPos.containing(at);
        if (!level.hasChunkAt(column)) return Double.NaN;
        int top = Math.min(level.getMaxBuildHeight()-1,column.getY()+up);
        int bottom = Math.max(level.getMinBuildHeight(),column.getY()-down);
        for (int y=top;y>=bottom;y--) {
            BlockPos p = new BlockPos(column.getX(), y, column.getZ());
            var fluid = level.getFluidState(p);
            if (!fluid.is(FluidTags.WATER)) continue;
            if (level.getFluidState(p.above()).is(FluidTags.WATER)) continue;
            double surface = y + fluid.getHeight(level,p);
            if (Math.abs(surface-at.y)>.12) {
                // A pond underneath a solid bridge is not the rider's waterline.
                var ray=level.clip(new ClipContext(at.add(0,.06,0),new Vec3(at.x,surface+.02,at.z),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,rider));
                if(ray.getType()==HitResult.Type.BLOCK) continue;
            }
            return surface;
        }
        return Double.NaN;
    }

    public static double dashRise(Entity rider, double waterline) {
        if (!Double.isFinite(waterline)) return Mth.clamp(rider.getDeltaMovement().y,-.15,.12);
        double dy = waterline + CREST - rider.getY();
        double rise=Mth.clamp(dy*.68,-.32,.76);
        if (rise>0 && !rider.level().noBlockCollision(rider,rider.getBoundingBox().move(0,rise,0))) return 0;
        return rise;
    }
}
