package com.arcanegrimoires.boss;

import com.arcanegrimoires.ArcaneSounds;
import com.arcanegrimoires.worldgen.CastleShape;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

/** The Holy Grail. Touching it calls Saber to the hall it faces. It is full of light, except while she fights. */
public final class HolyGrailBlock extends HorizontalDirectionalBlock {
    private static final MapCodec<HolyGrailBlock> CODEC = simpleCodec(HolyGrailBlock::new);
    private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 15, 13);
    private static final int WATCH_TICKS = 40;
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1, .8F, .3F), .7F);

    HolyGrailBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, net.minecraft.core.Direction.SOUTH).setValue(BlockStateProperties.LIT, true));
    }

    @Override protected MapCodec<HolyGrailBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, BlockStateProperties.LIT);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }

    /** The middle of the hall, on its floor, three blocks under the Grail. */
    private static Vec3 hall(BlockState state, BlockPos pos) {
        return Vec3.atBottomCenterOf(pos.relative(state.getValue(FACING), CastleShape.GRAIL_TO_CENTER).below(3));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server && player instanceof ServerPlayer challenger && SaberChallenge.challenge(challenger, hall(state, pos))) {
            server.setBlockAndUpdate(pos, state.setValue(BlockStateProperties.LIT, false));
            server.scheduleTick(pos, this, WATCH_TICKS);
            answer(server, pos, hall(state, pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** The light leaves the cup and runs along the nave to where she appears. */
    private static void answer(ServerLevel level, BlockPos pos, Vec3 hall) {
        Vec3 cup = new Vec3(pos.getX() + .5, pos.getY() + .8, pos.getZ() + .5);
        level.playSound(null, pos, ArcaneSounds.ARENA_ALTAR, SoundSource.BLOCKS, 2, 1.3F);
        level.playSound(null, hall.x, hall.y, hall.z, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 2.5F, 1.2F);
        level.sendParticles(ParticleTypes.END_ROD, cup.x, cup.y, cup.z, 40, .15, .3, .15, .12);
        for (int i = 0; i <= 40; i++) {
            Vec3 at = cup.lerp(hall.add(0, 1, 0), i / 40.0).add(0, Math.sin(i / 40.0 * Math.PI) * 2, 0);
            level.sendParticles(GOLD, at.x, at.y, at.z, 4, .08, .08, .08, 0);
        }
        for (int i = 0; i < 48; i++) {
            double angle = i * Math.PI / 24;
            level.sendParticles(GOLD, hall.x + Math.cos(angle) * 3.4, hall.y + .1, hall.z + Math.sin(angle) * 3.4, 2, .05, .1, .05, 0);
        }
        level.sendParticles(ParticleTypes.END_ROD, hall.x, hall.y + 2.5, hall.z, 90, .25, 2.5, .25, .03);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(BlockStateProperties.LIT)) return;
        if (SaberChallenge.duelAt(level, hall(state, pos))) level.scheduleTick(pos, this, WATCH_TICKS);
        else level.setBlockAndUpdate(pos, state.setValue(BlockStateProperties.LIT, true));
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(BlockStateProperties.LIT)) return;
        double angle = random.nextDouble() * Math.PI * 2, reach = random.nextDouble() * .3;
        level.addParticle(random.nextInt(3) == 0 ? ParticleTypes.END_ROD : GOLD, pos.getX() + .5 + Math.cos(angle) * reach, pos.getY() + .92,
                pos.getZ() + .5 + Math.sin(angle) * reach, 0, .02, 0);
    }
}
