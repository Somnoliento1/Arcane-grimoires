package com.arcanegrimoires.coliseum;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneSounds;
import com.arcanegrimoires.mob.GladiatorChampionEntity;
import com.arcanegrimoires.mob.SkeletonGladiatorEntity;
import com.arcanegrimoires.worldgen.ColiseumShape;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Runs the trial: gladiators, then their champion with an escort, then the colossus. Only the rest after a victory is saved. A trial cut
 * short by a restart is simply over, and its fighters leave because no altar counts them any more.
 */
public final class ColiseumAltarEntity extends BlockEntity {
    static final int WAVES = 3;
    private static final int BREATH_TICKS = 80;
    /** Nobody around for this long and the trial is lost. */
    private static final int EMPTY_TICKS = 400;
    /** The last two fighters of a wave glow after this long, in case one got lost in the ruins. */
    private static final int HIDE_TICKS = 500;
    static final long REST_TICKS = 72_000;
    private static final int REACH = 34;
    static final double COLOSSUS_DISTANCE = 9.5;

    private enum Phase { READY, BREATH, FIGHT, RESTING }

    private final ServerBossEvent bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
    private final Set<UUID> fighters = new HashSet<>();
    private Phase phase = Phase.READY;
    /** From 1 to WAVES. */
    private int wave;
    private int waveSize;
    private int clock;
    private int empty;
    private long restUntil;
    private boolean slain;

    public ColiseumAltarEntity(BlockPos pos, BlockState state) { super(Coliseum.ALTAR_ENTITY, pos, state); }

    /** Four gladiators, then the champion and two more, and one more in either for each companion, up to 10. The colossus comes alone. */
    static int fighters(int wave, int players) { return wave >= WAVES ? 1 : Math.min(10, (wave == 1 ? 4 : 3) + Math.max(0, players - 1)); }

    public boolean counts(UUID fighter) { return fighters.contains(fighter); }

    void call(ServerPlayer challenger) {
        if (!(level instanceof ServerLevel arena) || challenger.isSpectator()) return;
        if (phase == Phase.RESTING) {
            long minutes = Math.max(1, (restUntil - arena.getGameTime() + 1199) / 1200);
            hint(challenger, "resting", minutes);
        } else if (phase != Phase.READY) {
            hint(challenger, "under_way");
        } else if (arena.getDifficulty() == Difficulty.PEACEFUL) {
            hint(challenger, "peaceful");
        } else {
            wave = 0;
            empty = 0;
            arena.playSound(null, worldPosition, ArcaneSounds.ARENA_ALTAR, SoundSource.BLOCKS, 2, .6F);
            nextWave(arena);
        }
    }

    private static void hint(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("message.arcane_grimoires.coliseum." + key, args), true);
    }

    static void tick(Level level, BlockPos pos, BlockState state, ColiseumAltarEntity altar) {
        if (level instanceof ServerLevel arena) altar.step(arena);
    }

    private void step(ServerLevel arena) {
        if (phase == Phase.READY) return;
        if (phase == Phase.RESTING) {
            if (arena.getGameTime() >= restUntil) enter(Phase.READY);
            return;
        }
        clock++;
        if (clock % 5 != 0) return;
        List<ServerPlayer> players = players(arena);
        empty = players.isEmpty() ? empty + 5 : 0;
        if (empty >= EMPTY_TICKS || arena.getDifficulty() == Difficulty.PEACEFUL) {
            abandon();
            return;
        }
        if (phase == Phase.BREATH) {
            bar.setProgress(Mth.clamp(clock / (float) BREATH_TICKS, 0, 1));
            if (clock >= BREATH_TICKS) release(arena, players);
        } else {
            fight(arena);
        }
        showBar(players);
    }

    private void fight(ServerLevel arena) {
        boolean last = wave == WAVES, fell = false;
        for (UUID id : List.copyOf(fighters)) {
            var fighter = arena.getEntity(id);
            if (fighter instanceof ColossusEntity colossus && !colossus.isRemoved()) {
                slain = colossus.isDeadOrDying();
                continue;
            }
            if (fighter instanceof SkeletonGladiatorEntity gladiator && gladiator.isAlive()) {
                Vec3 off = gladiator.position().subtract(Vec3.atCenterOf(worldPosition));
                if (off.horizontalDistance() > REACH || off.y < -6) {
                    Vec3 back = gate(arena, gladiator.getType(), arena.random.nextInt(4), 1);
                    gladiator.teleportTo(back.x, back.y, back.z);
                    gladiator.resetFallDistance();
                }
                if (fighters.size() <= 2 && clock > HIDE_TICKS)
                    gladiator.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, false, false));
                continue;
            }
            // The colossus takes its time to sink, and by then it is gone.
            fell |= fighter != null || last && slain;
            fighters.remove(id);
        }
        bar.setProgress(Mth.clamp(fighters.size() / (float) Math.max(1, waveSize), 0, 1));
        if (!fighters.isEmpty()) return;
        if (!last) nextWave(arena);
        else if (fell) win(arena);
        // The colossus left without dying: removed by a command or another mod.
        else abandon();
    }

    /** Announces what comes next and gives everyone a breath before the gates open. */
    private void nextWave(ServerLevel arena) {
        wave++;
        enter(Phase.BREATH);
        boolean last = wave == WAVES;
        Component title = text("wave", wave, WAVES);
        bar.setName(title);
        bar.setColor(last ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.RED);
        for (ServerPlayer player : players(arena))
            title(player, title.copy().withStyle(last ? ChatFormatting.GOLD : ChatFormatting.RED),
                    text(wave == 1 ? "start.sub" : last ? "colossus.sub" : "champion.sub"));
        arena.playSound(null, worldPosition, ArcaneSounds.ARENA_HORN, SoundSource.HOSTILE, 24, last ? .6F : 1);
    }

    private void release(ServerLevel arena, List<ServerPlayer> players) {
        enter(Phase.FIGHT);
        slain = false;
        waveSize = fighters(wave, players.size());
        if (wave == WAVES) {
            raise(arena, players);
            return;
        }
        int first = arena.random.nextInt(4);
        for (int i = 0; i < waveSize; i++) {
            boolean champion = wave == 2 && i == 0;
            // The champion only fits through the two great gates.
            int gate = champion ? arena.random.nextInt(2) : (first + i) % 4;
            spawn(arena, champion ? ArcaneEntities.GLADIATOR_CHAMPION : ArcaneEntities.SKELETON_GLADIATOR, gate, i / 4, players);
        }
    }

    /** The colossus breaks the floor at the far end of the arena from the players, facing the altar. */
    private void raise(ServerLevel arena, List<ServerPlayer> players) {
        var colossus = ArcaneEntities.COLOSSUS.create(arena);
        if (colossus == null) return;
        boolean along = getBlockState().getValue(BlockStateProperties.HORIZONTAL_AXIS) == Direction.Axis.X;
        Vec3 altar = Vec3.atBottomCenterOf(worldPosition), axis = along ? new Vec3(1, 0, 0) : new Vec3(0, 0, 1);
        double side = players.stream().mapToDouble(player -> player.position().subtract(altar).dot(axis)).sum();
        Vec3 out = axis.scale(side > 0 ? -1 : 1);
        Vec3 spot = altar.add(out.scale(COLOSSUS_DISTANCE));
        colossus.moveTo(spot.x, spot.y, spot.z, (float) Math.toDegrees(Mth.atan2(out.x, -out.z)), 0);
        colossus.fightFor(worldPosition, players.size());
        fighters.add(colossus.getUUID());
        if (!arena.addFreshEntity(colossus)) fighters.remove(colossus.getUUID());
    }

    private void spawn(ServerLevel arena, EntityType<? extends SkeletonGladiatorEntity> type, int gate, int row, List<ServerPlayer> players) {
        var fighter = type.create(arena);
        if (fighter == null) return;
        Vec3 spot = gate(arena, type, gate, row);
        Vec3 middle = Vec3.atBottomCenterOf(worldPosition).subtract(spot);
        float yaw = (float) Math.toDegrees(Mth.atan2(-middle.x, middle.z));
        fighter.moveTo(spot.x, spot.y, spot.z, yaw, 0);
        fighter.setYBodyRot(yaw);
        fighter.setYHeadRot(yaw);
        fighter.finalizeSpawn(arena, arena.getCurrentDifficultyAt(BlockPos.containing(spot)), MobSpawnType.TRIAL_SPAWNER, null);
        fighter.fightFor(worldPosition);
        fighter.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(48);
        if (fighter instanceof GladiatorChampionEntity champion) {
            var health = champion.getAttribute(Attributes.MAX_HEALTH);
            health.setBaseValue(health.getBaseValue() + 50 * Math.min(4, Math.max(0, players.size() - 1)));
            champion.setHealth(champion.getMaxHealth());
        }
        fighters.add(fighter.getUUID());
        if (!arena.addFreshEntity(fighter)) {
            fighters.remove(fighter.getUUID());
            return;
        }
        if (fighter instanceof GladiatorChampionEntity champion) champion.announce();
        players.stream().filter(player -> !player.isCreative()).min(java.util.Comparator.comparingDouble(fighter::distanceToSqr)).ifPresent(fighter::setTarget);
        arena.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()), spot.x, spot.y + .3, spot.z, 40, .5, .4, .5, .1);
        arena.sendParticles(ParticleTypes.LARGE_SMOKE, spot.x, spot.y + 1, spot.z, 12, .3, .7, .3, .02);
        if (row == 0) arena.playSound(null, spot.x, spot.y, spot.z, ArcaneSounds.ARENA_GATE, SoundSource.HOSTILE, 2, .9F);
    }

    /** A free spot in the mouth of a gate, or anywhere around the altar if that gate is blocked or there is no coliseum. */
    private Vec3 gate(ServerLevel arena, EntityType<?> type, int gate, int row) {
        boolean along = getBlockState().getValue(BlockStateProperties.HORIZONTAL_AXIS) == Direction.Axis.X;
        double depth = (gate < 2 ? ColiseumShape.LONG : ColiseumShape.SHORT) + 1 + row * 2;
        double side = gate % 2 == 0 ? depth : -depth;
        Vec3 altar = Vec3.atBottomCenterOf(worldPosition);
        Vec3 mouth = along == gate < 2 ? altar.add(side, 0, 0) : altar.add(0, 0, side);
        Vec3 spot = stand(arena, type, mouth);
        RandomSource random = arena.random;
        for (int i = 0; spot == null && i < 40; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI, distance = 4 + random.nextDouble() * 8;
            spot = stand(arena, type, altar.add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance));
        }
        return spot != null ? spot : altar.add(0, 1, 0);
    }

    private static Vec3 stand(ServerLevel arena, EntityType<?> type, Vec3 at) {
        for (int dy : new int[]{0, 1, -1, 2, -2}) {
            BlockPos feet = BlockPos.containing(at.x, at.y + dy, at.z);
            Vec3 spot = new Vec3(at.x, feet.getY(), at.z);
            if (arena.isLoaded(feet) && arena.getBlockState(feet.below()).isFaceSturdy(arena, feet.below(), Direction.UP)
                    && arena.noCollision(type.getSpawnAABB(spot.x, spot.y, spot.z))) return spot;
        }
        return null;
    }

    private void win(ServerLevel arena) {
        restUntil = arena.getGameTime() + REST_TICKS;
        for (ServerPlayer player : players(arena))
            title(player, text("victory").withStyle(ChatFormatting.GOLD), text("victory.sub"));
        sound(arena, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE);
        sound(arena, ArcaneSounds.ARENA_CROWD);
        arena.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, worldPosition.getX() + .5, worldPosition.getY() + 1.5, worldPosition.getZ() + .5, 120, .6, 1, .6, .5);
        enter(Phase.RESTING);
    }

    /** Ends the trial without a winner. The altar can be called again at once. */
    void abandon() {
        if (!(level instanceof ServerLevel arena)) return;
        for (UUID id : List.copyOf(fighters)) {
            fighters.remove(id);
            if (arena.getEntity(id) instanceof ArenaFighter fighter) fighter.vanish();
        }
        if (phase == Phase.BREATH || phase == Phase.FIGHT) {
            players(arena).forEach(player -> hint(player, "over"));
            phase = Phase.READY;
        }
        bar.removeAllPlayers();
    }

    private void sound(ServerLevel arena, SoundEvent event) { arena.playSound(null, worldPosition, event, SoundSource.HOSTILE, 3, 1); }

    private void enter(Phase next) {
        phase = next;
        clock = 0;
        if (next == Phase.READY || next == Phase.RESTING) bar.removeAllPlayers();
        boolean lit = next != Phase.RESTING;
        if (level != null && getBlockState().getValue(BlockStateProperties.LIT) != lit)
            level.setBlockAndUpdate(worldPosition, getBlockState().setValue(BlockStateProperties.LIT, lit));
        setChanged();
    }

    /** Everyone inside the building, seats included. */
    private List<ServerPlayer> players(ServerLevel arena) {
        AABB inside = new AABB(worldPosition).inflate(REACH, 0, REACH).expandTowards(0, 40, 0).expandTowards(0, -8, 0);
        return arena.getPlayers(player -> player.isAlive() && !player.isSpectator() && inside.contains(player.position()));
    }

    /** The colossus carries its own bar. */
    private void showBar(List<ServerPlayer> players) {
        boolean shown = phase == Phase.BREATH || phase == Phase.FIGHT && wave < WAVES;
        for (ServerPlayer player : List.copyOf(bar.getPlayers())) if (!shown || !players.contains(player)) bar.removePlayer(player);
        if (shown) players.forEach(bar::addPlayer);
    }

    private static net.minecraft.network.chat.MutableComponent text(String key, Object... args) {
        return Component.translatable("message.arcane_grimoires.coliseum." + key, args);
    }

    private static void title(ServerPlayer player, Component title, Component subtitle) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(8, 45, 14));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
        player.connection.send(new ClientboundSetTitleTextPacket(title));
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        bar.removeAllPlayers();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (phase == Phase.RESTING) tag.putLong("RestUntil", restUntil);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (!tag.contains("RestUntil")) return;
        restUntil = tag.getLong("RestUntil");
        phase = Phase.RESTING;
    }
}
