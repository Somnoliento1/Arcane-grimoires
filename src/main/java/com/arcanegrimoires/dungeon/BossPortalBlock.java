package com.arcanegrimoires.dungeon;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The surface that joins the overworld and a dungeon. The axis is the one along which it spreads. */
public final class BossPortalBlock extends Block {
    public static final EnumProperty<DungeonKind> KIND = EnumProperty.create("kind", DungeonKind.class);
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    private static final MapCodec<BossPortalBlock> CODEC = simpleCodec(BossPortalBlock::new);
    private static final VoxelShape ALONG_X = box(0, 0, 6, 16, 16, 10), ALONG_Z = box(6, 0, 0, 10, 16, 16);

    BossPortalBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(KIND, DungeonKind.YETI).setValue(AXIS, Direction.Axis.X).setValue(OPEN, true));
    }

    @Override protected MapCodec<BossPortalBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(KIND, AXIS, OPEN); }

    public static BlockState of(DungeonKind kind, Direction.Axis along, boolean open) {
        return Dungeons.PORTAL.defaultBlockState().setValue(KIND, kind).setValue(AXIS, along).setValue(OPEN, open);
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(AXIS) == Direction.Axis.X ? ALONG_X : ALONG_Z;
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        boolean turns = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        return turns ? state.setValue(AXIS, state.getValue(AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X) : state;
    }

    @Override protected boolean skipRendering(BlockState state, BlockState next, Direction side) { return next.is(this) || super.skipRendering(state, next, side); }

    @Override public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) { return ItemStack.EMPTY; }

    @Override protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (entity instanceof ServerPlayer player && player.isAlive() && !player.isSpectator()) Dungeons.touch(player, pos, state);
    }

    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(OPEN)) return;
        var kind = state.getValue(KIND);
        if (random.nextInt(90) == 0) level.playLocalSound(pos, SoundEvents.PORTAL_AMBIENT, SoundSource.BLOCKS, .4F, kind == DungeonKind.HERALD ? .5F : 1.1F, false);
        boolean along = state.getValue(AXIS) == Direction.Axis.X;
        for (int i = 0; i < 2; i++) {
            double way = random.nextBoolean() ? 1 : -1, out = .35 + random.nextDouble() * .5;
            double x = pos.getX() + (along ? random.nextDouble() : .5 + way * out), z = pos.getZ() + (along ? .5 + way * out : random.nextDouble());
            level.addParticle(kind.breath(), x, pos.getY() + random.nextDouble(), z, along ? 0 : way * .02, .01, along ? way * .02 : 0);
        }
    }
}