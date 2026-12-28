package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** One server-owned sculpting window. TerrainLeases restores the original blocks. */
public final class FrostSculpture {
    public static final int ACTIVE_TICKS = 300;
    static final int COVER_TICKS = 300, CHARGES = 2, REACH = 20;
    private static final Map<ServerPlayer,FrostSculpture> ACTIVE = new HashMap<>();
    private static final AttributeModifier SKATE = new AttributeModifier(ArcaneGrimoires.id("frost_skate"),
            .30, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final AttributeModifier STEP = new AttributeModifier(ArcaneGrimoires.id("frost_step"),
            .70, AttributeModifier.Operation.ADD_VALUE);

    private final Cast cast;
    private final ServerPlayer player;
    private final long start;
    // Keep the planned floor under descending players until their feet catch up.
    private final Map<BlockPos,Integer> floor = new HashMap<>();
    private final Pillars pillars = new Pillars();

    static final class Pillars {
        private int remaining = CHARGES;
        private int last = -1;

        boolean use(int age, java.util.function.BooleanSupplier raise) {
            if (remaining==0 || age<=last || age>=ACTIVE_TICKS || !raise.getAsBoolean()) return false;
            last = age;
            remaining--;
            return true;
        }
    }
    private BlockPos lastRidge;
    private Direction lastFacing;
    private static final int[] DEPTH = {2,1,3,2,3,1,2,3,1};
    private static final int[] HEIGHT = {3,2,4,3,4,2,3,4,2};

    static int wallLifetime(int age) {
        return ACTIVE_TICKS - age + 500;
    }

    // A stable profile in world coordinates keeps overlapping sections from rerolling.
    static int ridgeHeight(int section, int depth) {
        int i = Math.floorMod(section,DEPTH.length);
        return depth>=DEPTH[i] ? 0 : Math.max(2,HEIGHT[i]-depth);
    }

    private void ridge(BlockPos anchor, Direction forward, int ttl) {
        if (anchor.equals(lastRidge) && forward==lastFacing) return;
        lastRidge = anchor;
        lastFacing = forward;
        Direction side = forward.getClockWise();
        for (int lane=-2;lane<=2;lane++) {
            BlockPos foot = anchor.relative(side,lane);
            int section = side.getAxis()==Direction.Axis.X ? foot.getX() : foot.getZ();
            for (int depth=0;depth<3;depth++) {
                int height = ridgeHeight(section,depth);
                BlockPos root = foot.relative(forward,depth);
                for (int h=1;h<=height;h++) {
                    BlockPos pos = root.above(h);
                    if (!vacant(pos) || occupied(pos)) break;
                    boolean cap = h==height && (depth>0 || (section&1)==0);
                    if (!place(pos,cap || Math.floorMod(section+depth+h,3)==0,ttl)) break;
                    if (cap) snow(pos.above(),1+Math.floorMod(section+depth,3),ttl);
                }
            }
        }
    }

    private FrostSculpture(Cast cast) {
        this.cast = cast;
        player = cast.player;
        start = cast.level.getGameTime();
    }

    static void start(Cast cast) {
        var sculpt = new FrostSculpture(cast);
        ACTIVE.put(cast.player,sculpt);
        sculpt.sync();
        sculpt.step();
        cast.schedule(ACTIVE_TICKS-1,age -> sculpt.step(),sculpt::finish,false);
    }

    private void sync() {
        ArcaneVisuals.sculpt(player,pillars.remaining,(int)(start+ACTIVE_TICKS-cast.level.getGameTime()));
        ArcaneNetwork.tell(player,"message.arcane_grimoires.frost.charges",pillars.remaining,CHARGES);
    }

    private void finish() {
        if (!ACTIVE.remove(player,this)) return;
        movement(false,false);
        if (cast.validCaster()) ArcaneVisuals.sculpt(player,0,0);
    }

    private void movement(boolean skate, boolean step) {
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        var height = player.getAttribute(Attributes.STEP_HEIGHT);
        if (skate != speed.hasModifier(SKATE.id())) {
            if (skate) speed.addTransientModifier(SKATE);
            else speed.removeModifier(SKATE.id());
        }
        if (step != height.hasModifier(STEP.id())) {
            if (step) height.addTransientModifier(STEP);
            else height.removeModifier(STEP.id());
        }
    }

    static int slope(float pitch) {
        return pitch < -18 ? 1 : pitch > 18 ? -1 : 0;
    }

    static int lifetime(int age) {
        return ACTIVE_TICKS - age + COVER_TICKS;
    }

    private boolean step() {
        if (ACTIVE.get(player)!=this || player.isSpectator()) return false;
        var level = cast.level;
        int age = (int)(level.getGameTime()-start);
        int ttl = lifetime(age);
        BlockPos feet = player.blockPosition().below();
        int planned = floor.getOrDefault(feet.atY(0),feet.getY());
        BlockPos base = Math.abs(feet.getY()-planned)<=1 ? feet.atY(planned) : feet;
        Direction forward = player.getDirection(), side = forward.getClockWise();
        int incline = slope(player.getXRot());
        boolean wall = player.isShiftKeyDown() && incline==0;
        if (player.mayBuild()) {
            row(base,side,ttl);
            if (wall) {
                BlockPos anchor = BlockPos.containing(player.position().add(
                        Vec3.directionFromRotation(0,player.getYRot()).scale(4))).atY(base.getY());
                ridge(anchor,forward,wallLifetime(age));
            } else {
                lastRidge = null;
                int axis = forward.getAxis()==Direction.Axis.X ? base.getX() : base.getZ();
                int rise = (axis & 1)==0 ? incline : 0;
                row(base.relative(forward).above(rise),side,ttl);
            }
        }
        var state = level.getBlockState(feet);
        boolean skating = player.onGround() && TerrainLeases.of(level).contains(feet,state)
                && (state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE));
        movement(skating,player.onGround() && (skating || incline>0));
        if (player.fallDistance>1.2) player.resetFallDistance();
        return true;
    }

    private void row(BlockPos center, Direction side, int ttl) {
        for (int lane=-1;lane<=1;lane++) {
            BlockPos pos = center.relative(side,lane);
            Integer previous = floor.get(pos.atY(0));
            if (previous!=null && Math.abs(pos.getY()-previous)<=1) continue;
            if (tile(pos,lane,ttl)) floor.put(pos.atY(0),pos.getY());
        }
    }

    private boolean vacant(BlockPos pos) {
        var level = cast.level;
        if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.mayInteract(player,pos) || pos.equals(BlockPos.containing(player.getEyePosition()))
                || new AABB(pos).intersects(player.getBoundingBox())) return false;
        var state = level.getBlockState(pos);
        return state.isAir() || state.is(Blocks.WATER) && state.getFluidState().isSource()
                || (state.is(Blocks.SHORT_GRASS) || state.is(Blocks.SNOW))
                && !TerrainLeases.of(level).contains(pos,state);
    }

    private boolean occupied(BlockPos pos) {
        return !cast.level.getEntitiesOfClass(LivingEntity.class,new AABB(pos),e -> !e.isSpectator()).isEmpty();
    }

    private boolean tile(BlockPos pos, int lane, int ttl) {
        if (!vacant(pos) || occupied(pos)) return false;
        int pattern = Math.floorMod(pos.getX()+2*pos.getZ()+lane,3);
        boolean bank = lane!=0 && pattern!=0;
        if (!place(pos,bank,ttl)) return false;
        // Packed ice cannot support a snow layer. Use blue ice under snowy edges.
        if (bank) snow(pos.above(),pattern+1,ttl);
        return true;
    }

    private void snow(BlockPos top, int layers, int ttl) {
        if (!vacant(top) || !cast.level.getBlockState(top).isAir() || occupied(top)) return;
        var snow = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,layers);
        if (snow.canSurvive(cast.level,top))
            TerrainLeases.of(cast.level).replace(cast.level,top,snow,ttl,false);
    }

    private boolean place(BlockPos pos, boolean blue, int ttl) {
        var ice = blue ? Blocks.BLUE_ICE : Blocks.PACKED_ICE;
        TerrainLeases.of(cast.level).replace(cast.level,pos,ice.defaultBlockState(),ttl,true);
        if (!cast.level.getBlockState(pos).is(ice)) return false;
        Vec3 surface = Vec3.atBottomCenterOf(pos.above());
        cast.particles(ParticleTypes.SNOWFLAKE,surface,8,.52,.08);
        ArcaneVisuals.ice(player,ArcaneVisuals.IceEffect.BRIDGE,surface,new Vec3(0,ttl,0));
        return true;
    }

    public static void pillar(ServerPlayer player) {
        var sculpt = ACTIVE.get(player);
        if (sculpt==null || !sculpt.cast.validCaster() || !player.mayBuild()) return;
        long now = sculpt.cast.level.getGameTime();
        if (sculpt.pillars.use((int)(now-sculpt.start),() -> {
            boolean raised = sculpt.raise(now);
            if (!raised) ArcaneNetwork.tell(player,"message.arcane_grimoires.frost.aim");
            return raised;
        })) sculpt.sync();
    }

    private boolean foe(LivingEntity e) {
        return cast.enemy(e) && !cast.allied(e) && !(e instanceof ServerPlayer other && other.isCreative());
    }

    private boolean raise(long now) {
        var level = cast.level;
        Vec3 eye = player.getEyePosition(), end = eye.add(player.getLookAngle().scale(REACH));
        var block = level.clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
        var contact = cast.projectileContacts(eye,block.getLocation(),0).stream()
                .filter(hit -> foe(hit.entity())).findFirst().orElse(null);
        if (contact==null && block.getType()==HitResult.Type.MISS) return false;
        BlockPos base = contact!=null ? contact.entity().blockPosition()
                : block.getBlockPos().relative(block.getDirection());
        // Keep the bridge's existing snow bank intact if the target is standing on it.
        var ground = level.getBlockState(base);
        if (ground.is(Blocks.SNOW) && TerrainLeases.of(level).contains(base,ground)) base = base.above();
        return erupt(base,now);
    }

    private void spikeLayer(BlockPos center, int layer, int height, int ttl) {
        if (!place(center,layer==height-1 || layer%2==0,ttl)) return;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos arm = center.relative(dir);
            int shoulder = height-2-(dir.getAxis()==Direction.Axis.X ? 1 : 0);
            if (layer>=shoulder || !vacant(arm) || occupied(arm)) continue;
            if (layer>0 && !TerrainLeases.of(cast.level).contains(arm.below(),cast.level.getBlockState(arm.below()))) continue;
            place(arm,layer==shoulder-1,ttl);
        }
        if (layer==0) {
            for (int x=-1;x<=1;x+=2) for (int z=-1;z<=1;z+=2)
                snow(center.offset(x,0,z),x==z ? 2 : 3,ttl);
        }
    }

    private boolean erupt(BlockPos base, long now) {
        var level = cast.level;
        int height = 0;
        while (height<5 && vacant(base.above(height))) height++;
        if (height<4) return false;
        var column = new AABB(base).expandTowards(0,height-1,0);
        if (!level.getEntitiesOfClass(LivingEntity.class,column,e -> !e.isSpectator() && !foe(e)).isEmpty())
            return false;
        var victims = level.getEntitiesOfClass(LivingEntity.class,new AABB(base).inflate(.65,.5,.65),this::foe);
        for (var enemy : victims) {
            cast.magicDamage(enemy,10);
            IceSpells.chill(cast,enemy,12,false);
            cast.move(enemy,new Vec3(0,1.32,0));
        }
        cast.sound(SoundEvents.GLASS_BREAK,Vec3.atCenterOf(base),1,.65F);
        // Rise behind the launched targets, then freeze at the apex so the freeze cannot cancel launch.
        final int blocks = height;
        MagicRuntime.scheduleWorld(level,10,age -> {
            if (age<blocks && (age==0 || TerrainLeases.of(level).contains(base.above(age-1),
                    level.getBlockState(base.above(age-1))))) {
                BlockPos here = base.above(age);
                if (vacant(here)) {
                    for (var enemy : victims) {
                        if (!enemy.isAlive() || enemy.level()!=level || !enemy.getBoundingBox().intersects(new AABB(here))) continue;
                        enemy.move(MoverType.SELF,new Vec3(0,here.getY()+1-enemy.getY(),0));
                        if (enemy instanceof ServerPlayer target)
                            target.connection.teleport(target.getX(),target.getY(),target.getZ(),target.getYRot(),target.getXRot());
                    }
                    if (!occupied(here)) spikeLayer(here,age,blocks,(int)(now+COVER_TICKS-level.getGameTime()));
                }
            }
            if (age==9 && cast.validCaster()) {
                for (var enemy : victims) if (foe(enemy)) {
                    IceSpells.chill(cast,enemy,40,true);
                    ArcaneVisuals.iceShell(cast,enemy.getId(),40);
                }
            }
            return true;
        });
        return true;
    }
}
