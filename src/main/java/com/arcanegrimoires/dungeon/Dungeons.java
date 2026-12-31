package com.arcanegrimoires.dungeon;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.dungeon.DungeonLedger.Gate;
import com.arcanegrimoires.dungeon.DungeonLedger.Home;
import com.mojang.datafixers.util.Pair;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;

/**
 * The dungeons, those of the bosses and the common ones. Each portal of the overworld leads to one of its own, in a dimension that holds nothing else, and everyone who
 * crosses the same portal meets inside. It stays until it is won, and later the same portal leads to a different one.
 */
public final class Dungeons {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, ArcaneGrimoires.id("dungeons"));
    /** Unbreakable: a spell must not cut the way home. */
    public static final BossPortalBlock PORTAL = Registry.register(BuiltInRegistries.BLOCK, ArcaneGrimoires.id("boss_portal"),
            new BossPortalBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).strength(-1, 3_600_000).noLootTable().noCollission()
                    .sound(SoundType.GLASS).pushReaction(PushReaction.BLOCK).lightLevel(state -> state.getValue(BossPortalBlock.OPEN) ? 11 : 3)));
    /** Marks everything that a dungeon calls, so nothing outlives the fight it was called for. */
    static final String TAG = "arcane_dungeon";
    static final int PLOT = 1024, ROW = 64;
    /** How long the way stays open after a victory, and how long the portal rests before leading somewhere new. */
    static final int FAREWELL_TICKS = 6_000;
    static final long REST_TICKS = 72_000;
    private static final int PORTAL_BLOCKS = 64;
    private static final int SEARCH_CHUNKS = 60;
    private static final List<Entity> strays = new ArrayList<>();
    /** Only the dungeon itself changes its walls. */
    static boolean writing;

    private Dungeons() {}

    public static void register() {
        DungeonGear.register();
        ServerTickEvents.END_SERVER_TICK.register(Dungeons::tick);
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (inside(level) && entity.getTags().contains(TAG)) {
                var run = runAt(level, entity.blockPosition());
                if (run == null || !run.counts(entity.getUUID())) strays.add(entity);
            }
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity.level() instanceof ServerLevel level) || !inside(level)) return;
            var run = runAt(level, entity.blockPosition());
            if (run != null && entity.getType() == run.kind.bossType()) run.win(level);
        });
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> !protectedBlock(level, pos));
    }

    public static boolean inside(Level level) { return level.dimension() == LEVEL; }

    static BlockPos origin(int slot) { return new BlockPos(slot % ROW * PLOT, 0, slot / ROW * PLOT); }

    static DungeonRun runAt(ServerLevel level, BlockPos pos) {
        int x = Math.floorDiv(pos.getX() + PLOT / 2, PLOT), z = Math.floorDiv(pos.getZ() + PLOT / 2, PLOT);
        return x < 0 || x >= ROW || z < 0 ? null : DungeonLedger.of(level.getServer()).runs.get(z * ROW + x);
    }

    /** Whether this block belongs to the walls of a dungeon that still stands. */
    public static boolean protectedBlock(Level level, BlockPos pos) {
        if (writing || level.dimension() != LEVEL || !(level instanceof ServerLevel server)) return false;
        var run = runAt(server, pos);
        return run != null && (run.protects(pos) || level.getBlockState(pos).is(PORTAL));
    }

    /** A lamp may go out and a chest may open, but neither may become something else. */
    public static boolean refuses(Level level, BlockPos pos, BlockState now, BlockState next) { return level.dimension() == LEVEL && !next.is(now.getBlock()) && protectedBlock(level, pos); }

    // ---------- the way in and out ----------

    /** Every block of the portal that this one belongs to, the lowest first. */
    private static List<BlockPos> surface(Level level, BlockPos from) {
        var state = level.getBlockState(from);
        if (!state.is(PORTAL)) return List.of();
        Set<BlockPos> seen = new HashSet<>();
        var queue = new ArrayDeque<BlockPos>();
        seen.add(from.immutable());
        queue.add(from.immutable());
        while (!queue.isEmpty() && seen.size() < PORTAL_BLOCKS) {
            var pos = queue.remove();
            for (var side : Direction.values()) {
                var next = pos.relative(side);
                var other = level.getBlockState(next);
                if (other.is(PORTAL) && other.getValue(BossPortalBlock.KIND) == state.getValue(BossPortalBlock.KIND) && seen.add(next)) queue.add(next);
            }
        }
        return seen.stream().sorted().toList();
    }

    private static void setOpen(ServerLevel level, BlockPos from, boolean open) {
        for (var pos : surface(level, from)) level.setBlock(pos, level.getBlockState(pos).setValue(BossPortalBlock.OPEN, open), Block.UPDATE_ALL);
        level.playSound(null, from, open ? SoundEvents.END_PORTAL_SPAWN : SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, open ? .7F : 1.5F, open ? 1.2F : .7F);
    }

    static void touch(ServerPlayer player, BlockPos pos, BlockState state) {
        if (player.isOnPortalCooldown()) { player.setPortalCooldown(); return; }
        var level = player.serverLevel();
        if (inside(level)) { sendHome(player); return; }
        if (player.isPassenger()) return;
        var server = level.getServer();
        var ledger = DungeonLedger.of(server);
        var surface = surface(level, pos);
        var gate = new Gate(level.dimension(), surface.getFirst());
        var kind = state.getValue(BossPortalBlock.KIND);
        if (!state.getValue(BossPortalBlock.OPEN)) {
            var until = ledger.resting.get(gate);
            if (until != null) hint(player, kind, "resting", Math.max(1, (until - level.getServer().overworld().getGameTime() + 1199) / 1200));
            else hint(player, kind, kind.dormant() ? "dormant" : "closed");
            return;
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL) { hint(player, kind, "peaceful"); return; }
        var target = server.getLevel(LEVEL);
        if (target == null) return;
        var run = ledger.run(gate);
        if (run == null) {
            run = ledger.begin(kind, level.getRandom().nextLong(), gate);
            level.playSound(null, pos, SoundEvents.PORTAL_TRIGGER, SoundSource.BLOCKS, .5F, 1.4F);
        }
        run.prepare(target);
        if (!run.ready()) { hint(player, kind, "waking", run.progress()); return; }
        // Whoever comes back finds the side of the portal from which they came.
        Vec3 middle = Vec3.ZERO;
        double low = Double.MAX_VALUE;
        for (var each : surface) {
            middle = middle.add(Vec3.atCenterOf(each).scale(1D / surface.size()));
            low = Math.min(low, each.getY());
        }
        var across = state.getValue(BossPortalBlock.AXIS) == Direction.Axis.X ? new Vec3(0, 0, 1) : new Vec3(1, 0, 0);
        double side = player.position().subtract(middle).dot(across);
        if (Math.abs(side) < .05) side = -player.getLookAngle().dot(across);
        Vec3 back = middle.add(across.scale(side < 0 ? -1.7 : 1.7));
        float yaw = (float) Math.toDegrees(Mth.atan2(-(back.x - middle.x), back.z - middle.z));
        ledger.homes.put(player.getUUID(), new Home(level.dimension(), back.x, low, back.z, yaw));
        ledger.setDirty();
        run.welcome(target, player);
    }

    static void move(ServerPlayer player, ServerLevel level, Vec3 to, float yaw) {
        player.stopRiding();
        player.teleportTo(level, to.x, to.y, to.z, yaw, 0);
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        player.resetFallDistance();
        player.setPortalCooldown();
        level.playSound(null, to.x, to.y, to.z, SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 1, 1);
    }

    static void sendHome(ServerPlayer player) {
        var server = player.serverLevel().getServer();
        var ledger = DungeonLedger.of(server);
        var home = ledger.homes.remove(player.getUUID());
        ledger.setDirty();
        var level = home == null ? null : server.getLevel(home.level());
        if (level != null) {
            Vec3 to = new Vec3(home.x(), home.y(), home.z());
            // Whatever was built in front of the portal meanwhile.
            for (int i = 0; i < 8 && !level.noCollision(player.getType().getDimensions().makeBoundingBox(to)); i++) to = to.add(0, 1, 0);
            move(player, level, to, home.yaw());
            return;
        }
        var spawn = server.overworld().getSharedSpawnPos();
        server.overworld().getChunkAt(spawn);
        int y = server.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
        move(player, server.overworld(), new Vec3(spawn.getX() + .5, y, spawn.getZ() + .5), 0);
    }

    /** Closes the dungeon for good. Its portal rests, or sleeps until something wakes it. */
    static void retire(MinecraftServer server, DungeonRun run) {
        var ledger = DungeonLedger.of(server);
        ledger.runs.remove(run.slot);
        if (!run.kind.dormant()) ledger.resting.put(run.door, server.overworld().getGameTime() + REST_TICKS);
        ledger.setDirty();
        var level = server.getLevel(run.door.level());
        if (level != null) {
            level.getChunkAt(run.door.pos());
            setOpen(level, run.door.pos(), false);
        }
    }

    // ---------- the horn of the herald ----------

    /** What the horn did: it opened a sleeping portal, or it only told where the closest sanctuary is. */
    public static boolean wake(ServerPlayer player) {
        var level = player.serverLevel();
        var kind = DungeonKind.HERALD;
        if (inside(level)) { hint(player, kind, "horn.inside"); return false; }
        for (var pos : BlockPos.withinManhattan(player.blockPosition(), 14, 8, 14)) {
            var state = level.getBlockState(pos);
            if (!state.is(PORTAL) || state.getValue(BossPortalBlock.KIND) != kind) continue;
            if (state.getValue(BossPortalBlock.OPEN)) { hint(player, kind, "horn.open"); return false; }
            setOpen(level, pos.immutable(), true);
            var lightning = net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(level);
            if (lightning != null) {
                lightning.moveTo(Vec3.atBottomCenterOf(pos));
                lightning.setVisualOnly(true);
                level.addFreshEntity(lightning);
            }
            title(player, text("horn.woken").withStyle(style -> style.withColor(kind.color)), text("horn.woken.sub"));
            return true;
        }
        var found = nearest(level, player.blockPosition(), "rupture_sanctuary");
        if (found == null) hint(player, kind, "horn.none");
        else {
            var way = found.getFirst().subtract(player.blockPosition());
            hint(player, kind, "horn.far", (int) Math.hypot(way.getX(), way.getZ()), text("way." + compass(way.getX(), way.getZ())), found.getFirst().getX(), found.getFirst().getZ());
        }
        return false;
    }

    private static Pair<BlockPos, ?> nearest(ServerLevel level, BlockPos from, String name) {
        var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolder(ArcaneGrimoires.id(name));
        if (structure.isEmpty()) return null;
        HolderSet<Structure> wanted = HolderSet.direct(structure.get());
        return level.getChunkSource().getGenerator().findNearestMapStructure(level, wanted, from, SEARCH_CHUNKS, false);
    }

    static String compass(double x, double z) {
        return new String[]{"e", "se", "s", "sw", "w", "nw", "n", "ne"}[Math.floorMod((int) Math.round(Math.atan2(z, x) / (Math.PI / 4)), 8)];
    }

    // ---------- every tick ----------

    private static void tick(MinecraftServer server) {
        for (var stray : strays) if (!stray.isRemoved()) stray.discard();
        strays.clear();
        var level = server.getLevel(LEVEL);
        if (level == null) return;
        var ledger = DungeonLedger.of(server);
        for (var run : List.copyOf(ledger.runs.values())) run.tick(level);
        if (server.getTickCount() % 20 != 0) return;
        for (var player : List.copyOf(level.players())) {
            if (!player.isAlive() || player.isSpectator()) continue;
            var run = runAt(level, player.blockPosition());
            if (run == null) sendHome(player);
            else if (run.ready() && !run.surrounds(player.blockPosition())) run.rescue(level, player);
        }
        long now = server.overworld().getGameTime();
        for (var entry : List.copyOf(ledger.resting.entrySet())) {
            var gate = entry.getKey();
            var place = server.getLevel(gate.level());
            if (now < entry.getValue() || place == null || !place.isLoaded(gate.pos())) continue;
            ledger.resting.remove(gate);
            ledger.setDirty();
            setOpen(place, gate.pos(), true);
        }
    }

    // ---------- words ----------

    static MutableComponent text(String key, Object... args) { return Component.translatable("message.arcane_grimoires.dungeon." + key, args); }

    static void hint(ServerPlayer player, DungeonKind kind, String key, Object... args) {
        player.displayClientMessage(text(key, args).withStyle(style -> style.withColor(kind.color)), true);
    }

    static void title(ServerPlayer player, Component title, Component subtitle) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(8, 50, 16));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
        player.connection.send(new ClientboundSetTitleTextPacket(title));
    }
}