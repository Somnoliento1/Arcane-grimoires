package com.arcanegrimoires.dungeon;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.coliseum.Coliseum;
import com.arcanegrimoires.duel.BeastCall;
import com.arcanegrimoires.duel.HeraldCall;
import com.arcanegrimoires.dungeon.Blueprint.Door;
import com.arcanegrimoires.dungeon.Blueprint.Role;
import com.arcanegrimoires.dungeon.Blueprint.Room;
import com.arcanegrimoires.dungeon.DungeonLedger.Gate;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One dungeon: it builds itself behind the portal, runs the fights of its rooms, and closes some time after its boss falls. */
final class DungeonRun {
    /** What building may take from each tick. */
    private static final long BUDGET = 22_000_000;
    /** Raised when the same seed starts to give another dungeon, so nobody meets walls that are not where the plan says. */
    private static final int PLAN = 2;
    private static final int WAVES = 2, HORDE = 3, BREATH = 30, LEFT_ALONE = 60, BOSS_LEFT_ALONE = 200, HIDE = 900;
    private static final int TRAP_DELAY = 14, TRAP_REST = 70;
    private static final float FALL = 4, TRAP = 5;

    final int slot;
    final DungeonKind kind;
    final long seed;
    final Gate door;
    private final BlockPos origin;
    /** One bit for each room that has been won, by number. */
    private int cleared;
    private boolean built, won;
    private long closeAt;

    private CompletableFuture<Blueprint> drawing;
    private Blueprint plan;
    private List<ChunkPos> chunks;
    private int progress;
    private final Map<Integer, Fight> fights = new HashMap<>();
    private final Set<UUID> counted = new HashSet<>();
    private final LongOpenHashSet barred = new LongOpenHashSet();
    private int[] traps;
    private UUID boss;
    /** Whether the boss has noticed anyone, so the gate is closed. */
    private boolean awake;
    private int bossAlone;

    private static final class Fight {
        final Set<UUID> mobs = new HashSet<>();
        int wave, clock, alone, quiet;
    }

    DungeonRun(int slot, DungeonKind kind, long seed, Gate door) {
        this.slot = slot;
        this.kind = kind;
        this.seed = seed;
        this.door = door;
        origin = Dungeons.origin(slot);
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        door.save(tag);
        tag.putInt("Slot", slot);
        tag.putString("Kind", kind.getSerializedName());
        tag.putLong("Seed", seed);
        tag.putInt("Plan", PLAN);
        tag.putInt("Cleared", cleared);
        tag.putBoolean("Built", built);
        tag.putBoolean("Won", won);
        tag.putLong("CloseAt", closeAt);
        return tag;
    }

    /** The first drawings of the beasts are no longer made; those of the three first bosses have not changed. */
    static boolean stale(CompoundTag tag) {
        return tag.getInt("Plan") < PLAN && Arrays.stream(DungeonKind.values()).anyMatch(each -> each.beast != null && each.getSerializedName().equals(tag.getString("Kind")));
    }

    static DungeonRun load(CompoundTag tag) {
        var kind = Arrays.stream(DungeonKind.values()).filter(each -> each.getSerializedName().equals(tag.getString("Kind"))).findFirst().orElse(DungeonKind.YETI);
        var run = new DungeonRun(tag.getInt("Slot"), kind, tag.getLong("Seed"), Gate.load(tag));
        run.cleared = tag.getInt("Cleared");
        run.built = tag.getBoolean("Built");
        run.won = tag.getBoolean("Won");
        run.closeAt = tag.getLong("CloseAt");
        return run;
    }

    private static void changed(ServerLevel level) { DungeonLedger.of(level.getServer()).setDirty(); }

    // ---------- building ----------

    boolean ready() { return built && plan != null; }

    int progress() { return progress; }

    private void draw(ServerLevel level) {
        if (drawing != null) return;
        HolderGetter<Block> blocks = level.registryAccess().lookupOrThrow(Registries.BLOCK);
        drawing = CompletableFuture.supplyAsync(() -> Architect.draw(kind, seed, blocks), Util.backgroundExecutor());
    }

    private void build(ServerLevel level) {
        draw(level);
        if (plan == null) {
            if (!drawing.isDone()) return;
            plan = drawing.join();
            traps = new int[plan.traps.size()];
            if (built) settle(level);
        }
        if (built) return;
        if (chunks == null) chunks = plan.sections().keySet().longStream().mapToObj(key -> new ChunkPos(SectionPos.x(key), SectionPos.z(key))).distinct()
                .sorted(Comparator.comparingInt((ChunkPos pos) -> pos.x).thenComparingInt(pos -> pos.z)).toList();
        var biome = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(ResourceKey.create(Registries.BIOME, ArcaneGrimoires.id("dungeon_" + kind.getSerializedName())));
        long until = System.nanoTime() + BUDGET;
        int done = progress * chunks.size() / 100;
        if (building < done) building = done;
        while (building < chunks.size() && System.nanoTime() < until) raise(level, chunks.get(building++), biome);
        progress = building * 100 / chunks.size();
        if (building < chunks.size()) return;
        finish(level);
        built = true;
        changed(level);
    }

    private int building;

    private void raise(ServerLevel level, ChunkPos at, Holder<Biome> biome) {
        var chunk = level.getChunk(at.x + (origin.getX() >> 4), at.z + (origin.getZ() >> 4));
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> biome, Climate.empty());
        var pos = new BlockPos.MutableBlockPos();
        Dungeons.writing = true;
        try {
            for (int sy = plan.low().getY() >> 4; sy <= plan.high().getY() >> 4; sy++) {
                var section = plan.sections().get(SectionPos.asLong(at.x, sy, at.z));
                if (section == null) continue;
                for (int i = 0; i < 4096; i++) {
                    var state = section[i];
                    if (state == null || state.isAir()) continue;
                    chunk.setBlockState(pos.set(chunk.getPos().getMinBlockX() + (i & 15), (sy << 4) + (i >> 8), chunk.getPos().getMinBlockZ() + (i >> 4 & 15)), state, false);
                }
            }
        } finally {
            Dungeons.writing = false;
        }
        chunk.setUnsaved(true);
    }

    /** After a restart no fight is going on: every door is open but the gate that still lacks a seal. */
    private void settle(ServerLevel level) {
        for (var room : plan.rooms) for (var door : room.doors()) bar(level, door, false);
        bar(level, plan.gate, Integer.bitCount(seals()) < plan.lamps.size());
    }

    /** Remembers its shape again, if the server forgot it. */
    void prepare(ServerLevel level) { if (plan == null) build(level); }

    /** What needs its neighbours or keeps something inside. */
    private void finish(ServerLevel level) {
        for (var local : plan.joints) {
            var pos = at(local);
            var state = level.getBlockState(pos);
            if (!state.isAir()) write(level, pos, Block.updateFromNeighbourShapes(state, level, pos));
        }
        for (var chest : plan.chests) chest(level, at(chest.pos()), chest.facing(), chest.rich());
        if (kind == DungeonKind.GLADIATOR) write(level, at(plan.boss), Coliseum.ALTAR.defaultBlockState());
        portal(level, plan.wayOut, 4);
        bar(level, plan.gate, true);
    }

    private void portal(ServerLevel level, BlockPos foot, int height) {
        for (int z = -1; z <= 1; z++) for (int y = 0; y < height; y++) write(level, at(foot.offset(0, y, z)), BossPortalBlock.of(kind, Direction.Axis.Z, true));
    }

    private void chest(ServerLevel level, BlockPos pos, Direction facing, boolean rich) {
        write(level, pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing));
        RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), pos,
                ResourceKey.create(Registries.LOOT_TABLE, ArcaneGrimoires.id("chests/dungeon_" + kind.getSerializedName() + (rich ? "_rich" : ""))));
    }

    private static void write(ServerLevel level, BlockPos pos, BlockState state) {
        Dungeons.writing = true;
        try { level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); }
        finally { Dungeons.writing = false; }
    }

    private BlockPos at(BlockPos local) { return local.offset(origin); }
    private Vec3 feet(BlockPos local) { return Vec3.atBottomCenterOf(at(local)); }

    boolean protects(BlockPos pos) { return plan != null && (barred.contains(pos.asLong()) || plan.solid(pos.subtract(origin))); }

    boolean surrounds(BlockPos pos) { return plan.contains(pos.subtract(origin)); }

    boolean counts(UUID id) { return counted.contains(id); }

    // ---------- who comes and goes ----------

    void welcome(ServerLevel level, ServerPlayer player) {
        Dungeons.move(player, level, feet(plan.arrival), -90);
        Dungeons.title(player, Dungeons.text(kind.getSerializedName()).withStyle(style -> style.withColor(kind.color)), Dungeons.text(kind.getSerializedName() + ".sub"));
        player.sendSystemMessage((won ? Dungeons.text(word("closing"), minutes(level)) : Dungeons.text(word("goal"), Integer.bitCount(seals()), plan.lamps.size())).withStyle(style -> style.withColor(kind.color)));
    }

    /** A common dungeon has no boss to talk about. */
    private String word(String key) { return kind.common() ? key + ".common" : key; }

    private long minutes(ServerLevel level) { return Math.max(1, (closeAt - now(level) + 1199) / 1200); }
    private static long now(ServerLevel level) { return level.getServer().overworld().getGameTime(); }

    void rescue(ServerLevel level, ServerPlayer player) { Dungeons.move(player, level, feet(plan.arrival), -90); }

    private void punish(ServerLevel level, ServerPlayer player, BlockPos back) {
        Dungeons.move(player, level, feet(back), player.getYRot());
        player.hurt(level.damageSources().fall(), FALL);
    }

    // ---------- every tick ----------

    void tick(ServerLevel level) {
        if (!built) { build(level); return; }
        var players = level.getPlayers(player -> player.isAlive() && !player.isSpectator() && Dungeons.runAt(level, player.blockPosition()) == this);
        if (won && now(level) >= closeAt) {
            for (var player : players) {
                Dungeons.sendHome(player);
                Dungeons.hint(player, kind, "closed");
            }
            calmAll(level);
            Dungeons.retire(level.getServer(), this);
            return;
        }
        if (players.isEmpty()) { if (!counted.isEmpty() || !fights.isEmpty() || awake) calmAll(level); return; }
        prepare(level);
        if (plan == null) return;
        if (won) {
            long left = closeAt - now(level);
            if (left == 1200 || left == 200) for (var player : players) Dungeons.hint(player, kind, "closing_soon", left / 20);
        }
        for (var player : players) falls(level, player);
        traps(level, players);
        for (var room : plan.rooms) if (room.sealed() && (cleared & 1 << room.id()) == 0) fight(level, room, players);
        else if (room.role() == Role.TREASURE && (cleared & 1 << room.id()) == 0) mimics(level, room, players);
        if (won) return;
        if (!kind.common()) boss(level, players);
        else if (Integer.bitCount(seals()) == plan.lamps.size()) fight(level, plan.room(Role.BOSS), players);
    }

    /** The last room has no doors of its own but the gate. */
    private List<Door> doors(Room room) { return room.role() == Role.BOSS ? List.of(plan.gate) : room.doors(); }

    private void falls(ServerLevel level, ServerPlayer player) {
        double x = player.getX() - origin.getX(), y = player.getY(), z = player.getZ() - origin.getZ();
        for (var room : plan.rooms) {
            if (!room.inside(x, y, z, 0)) continue;
            if (room.role() == Role.GAP && y < room.floor() - 5) punish(level, player, room.doors().getFirst().within(1));
            if (room.role() == Role.BOSS && kind == DungeonKind.YETI && y < plan.hallEntry.getY() - 9) punish(level, player, plan.hallEntry);
        }
        // The moat is deeper than any room.
        if (kind == DungeonKind.YETI && x > plan.hallEntry.getX() - 12 && y < plan.hallEntry.getY() - 9) punish(level, player, plan.hallEntry);
    }

    private void traps(ServerLevel level, List<ServerPlayer> players) {
        for (int i = 0; i < traps.length; i++) {
            var trap = plan.traps.get(i);
            Vec3 middle = feet(trap.pos());
            boolean alongX = trap.along() == Direction.Axis.X;
            if (traps[i] > 0 && --traps[i] != TRAP_REST) continue;
            if (traps[i] == TRAP_REST) { spring(level, middle, alongX, players); continue; }
            for (var player : players) {
                Vec3 off = player.position().subtract(middle);
                if (Math.abs(alongX ? off.x : off.z) > .7 || Math.abs(alongX ? off.z : off.x) > 2.8 || off.y < -.2 || off.y > .6) continue;
                traps[i] = TRAP_REST + TRAP_DELAY;
                level.playSound(null, middle.x, middle.y, middle.z, SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.BLOCKS, 1.4F, .6F);
                break;
            }
        }
    }

    /** Jets out of the floor, over the plates and a step to each side. */
    private void spring(ServerLevel level, Vec3 middle, boolean alongX, List<ServerPlayer> players) {
        level.sendParticles(kind == DungeonKind.GLADIATOR ? ParticleTypes.FLAME : kind == DungeonKind.YETI ? ParticleTypes.SNOWFLAKE : kind.theme != null ? kind.theme.breath() : ParticleTypes.DRAGON_BREATH,
                middle.x, middle.y + 1.2, middle.z, 260, alongX ? .5 : 1.3, .9, alongX ? 1.3 : .5, .05);
        level.playSound(null, middle.x, middle.y, middle.z, kind == DungeonKind.GLADIATOR ? SoundEvents.BLAZE_SHOOT : kind == DungeonKind.YETI ? SoundEvents.PLAYER_HURT_FREEZE : SoundEvents.EVOKER_FANGS_ATTACK,
                SoundSource.BLOCKS, 1.5F, .8F);
        for (var player : players) {
            Vec3 off = player.position().subtract(middle);
            if (Math.abs(alongX ? off.x : off.z) > 1.7 || Math.abs(alongX ? off.z : off.x) > 3 || off.y < -.5 || off.y > 2.2) continue;
            var sources = level.damageSources();
            player.hurt(kind == DungeonKind.GLADIATOR ? sources.inFire() : kind == DungeonKind.YETI ? sources.freeze() : sources.magic(), TRAP);
            switch (kind) {
                case GLADIATOR -> player.igniteForSeconds(3);
                case YETI -> player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
                case HERALD, WOLF, SOVEREIGN -> player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80));
                case SALAMANDER -> player.igniteForSeconds(3);
                case HYDRA -> player.addEffect(new MobEffectInstance(MobEffects.POISON, 80));
                case ROC -> { player.push(0, .7, 0); player.hurtMarked = true; }
                case BEHEMOTH -> player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100));
                default -> player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
            }
        }
    }

    // ---------- the fights of the rooms ----------

    private boolean within(Room room, LivingEntity who, double margin) { return room.inside(who.getX() - origin.getX(), who.getY(), who.getZ() - origin.getZ(), margin); }

    private void fight(ServerLevel level, Room room, List<ServerPlayer> players) {
        var inside = players.stream().filter(player -> within(room, player, 1.5)).toList();
        var fight = fights.get(room.id());
        if (fight == null) {
            if (inside.isEmpty() || level.getDifficulty() == Difficulty.PEACEFUL) return;
            fight = new Fight();
            fights.put(room.id(), fight);
            for (var door : doors(room)) bar(level, door, true);
            sound(level, room.middle(), SoundEvents.IRON_DOOR_CLOSE, 1.6F, .6F);
            for (var player : inside) Dungeons.hint(player, kind, room.role() == Role.ELITE ? "elite" : room.role() == Role.BOSS ? "horde" : "sealed");
        }
        fight.clock++;
        // Pressed against a wall is still inside.
        fight.alone = players.stream().noneMatch(player -> within(room, player, -.4)) ? fight.alone + 1 : 0;
        if (fight.alone > LEFT_ALONE || level.getDifficulty() == Difficulty.PEACEFUL) { calm(level, room, fight); return; }
        // Companions who come late are let in, not left outside.
        for (var door : doors(room)) admit(level, players.stream().filter(player -> !within(room, player, -.4)).toList(), door, room.role() == Role.BOSS ? plan.hallEntry : door.within(3));
        int alive = 0;
        for (var id : fight.mobs) {
            if (!(level.getEntity(id) instanceof Mob mob) || !mob.isAlive()) continue;
            alive++;
            if (!within(room, mob, -1) || mob.getY() < origin.getY() + room.floor() - 3) mob.teleportTo(feet(room.middle()).x, feet(room.middle()).y, feet(room.middle()).z);
            if (fight.clock > HIDE && fight.clock % 40 == 0) mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, false, false));
        }
        fight.quiet = alive > 0 ? 0 : fight.quiet + 1;
        if (fight.quiet < BREATH) return;
        int waves = room.role() == Role.ELITE ? 1 : room.role() == Role.BOSS ? HORDE : WAVES;
        if (fight.wave >= waves) { win(level, room, players); return; }
        fight.mobs.forEach(counted::remove);
        fight.mobs.clear();
        fight.wave++;
        fight.clock = fight.quiet = 0;
        int companions = Math.max(0, inside.size() - 1);
        // The dungeons of the rarest grimoires are also more crowded.
        int extra = kind.beast == null ? 0 : kind.beast.tier.ordinal() / 2;
        if (room.role() == Role.ELITE) {
            call(level, room, fight, kind.elite(), inside, true, companions);
            for (int i = 0; i < 2 + extra + companions; i++) call(level, room, fight, kind.fighter(i, level.getRandom()), inside, false, companions);
        } else {
            boolean last = room.role() == Role.BOSS;
            // A captain leads the end of the horde.
            if (last && fight.wave == waves) call(level, room, fight, kind.captain(level.getRandom()), inside, true, companions);
            for (int i = 0; i < Math.min(12, (last ? 3 : 2) + extra + fight.wave + companions * 2); i++) call(level, room, fight, kind.fighter(i, level.getRandom()), inside, false, companions);
        }
        // Whatever failed to appear does not leave the room closed: an empty wave is simply over.
        sound(level, room.middle(), SoundEvents.EVOKER_PREPARE_SUMMON, 1, 1.2F);
    }

    private void call(ServerLevel level, Room room, Fight fight, EntityType<?> type, List<ServerPlayer> players, boolean elite, int companions) {
        if (!(type.create(level) instanceof Mob mob)) return;
        var random = level.getRandom();
        Vec3 spot = feet(room.middle());
        for (int i = 0; i < 40; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI, far = elite ? 0 : 2.5 + random.nextDouble() * (room.half() - 4);
            Vec3 at = feet(room.middle()).add(Math.cos(angle) * far, 0, Math.sin(angle) * far);
            if (!level.noCollision(type.getSpawnAABB(at.x, at.y, at.z)) || level.noCollision(new AABB(at, at).inflate(.2, .1, .2))) { if (elite) break; continue; }
            if (i < 25 && players.stream().anyMatch(player -> player.distanceToSqr(at) < 12)) continue;
            spot = at;
            break;
        }
        mob.moveTo(spot.x, spot.y, spot.z, random.nextFloat() * 360, 0);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.TRIAL_SPAWNER, null);
        if (elite) {
            toughen(mob, Attributes.MAX_HEALTH, 2.2 + .5 * companions);
            toughen(mob, Attributes.ATTACK_DAMAGE, 1.25);
            mob.setCustomName(Dungeons.text(kind.getSerializedName() + ".elite").withStyle(style -> style.withColor(kind.color)));
            mob.setCustomNameVisible(true);
        }
        join(level, mob, fight.mobs);
        players.stream().filter(player -> !player.isCreative()).min(Comparator.comparingDouble(mob::distanceToSqr)).ifPresent(mob::setTarget);
        level.sendParticles(kind.breath(), spot.x, spot.y + 1, spot.z, 40, .4, .8, .4, .05);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, spot.x, spot.y + .6, spot.z, 10, .3, .5, .3, .02);
    }

    private static void toughen(Mob mob, Holder<Attribute> attribute, double times) {
        var value = mob.getAttribute(attribute);
        if (value == null) return;
        value.setBaseValue(value.getBaseValue() * times);
        if (attribute == Attributes.MAX_HEALTH) mob.setHealth(mob.getMaxHealth());
    }

    /** Lets it into the world as part of this dungeon. */
    private boolean join(ServerLevel level, Mob mob, Set<UUID> group) {
        mob.addTag(Dungeons.TAG);
        mob.setPersistenceRequired();
        if (mob.getAttribute(Attributes.FOLLOW_RANGE) != null && mob.getAttributeBaseValue(Attributes.FOLLOW_RANGE) < 40) mob.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(40);
        counted.add(mob.getUUID());
        group.add(mob.getUUID());
        if (level.addFreshEntity(mob)) return true;
        counted.remove(mob.getUUID());
        group.remove(mob.getUUID());
        return false;
    }

    private void mimics(ServerLevel level, Room room, List<ServerPlayer> players) {
        if (level.getDifficulty() == Difficulty.PEACEFUL || players.stream().noneMatch(player -> within(room, player, -4))) return;
        cleared |= 1 << room.id();
        changed(level);
        // Not counted by any fight: it waits for as long as the dungeon stands.
        for (var local : plan.mimics) {
            if (!room.inside(local.getX() + .5, local.getY(), local.getZ() + .5, 0)) continue;
            var mimic = ArcaneEntities.GRIMOIRE_MIMIC.create(level);
            if (mimic == null) continue;
            mimic.moveTo(feet(local).x, feet(local).y, feet(local).z, 0, 0);
            mimic.finalizeSpawn(level, level.getCurrentDifficultyAt(at(local)), MobSpawnType.STRUCTURE, null);
            mimic.setPersistenceRequired();
            level.addFreshEntity(mimic);
        }
    }

    private int seals() {
        int seals = 0;
        if (plan != null) for (var room : plan.rooms) if (room.sealed() && (cleared & 1 << room.id()) != 0) seals |= 1 << room.id();
        return seals;
    }

    private void win(ServerLevel level, Room room, List<ServerPlayer> players) {
        fights.remove(room.id()).mobs.forEach(counted::remove);
        for (var door : doors(room)) bar(level, door, false);
        if (room.role() == Role.BOSS) {
            cleared |= 1 << room.id();
            // One for each of those who made it, up to four.
            var ways = new Direction[]{Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH};
            long here = players.stream().filter(player -> within(room, player, -.4)).count();
            for (int i = 0; i < Math.clamp(here, 1, 4); i++) chest(level, at(plan.boss.relative(ways[i], 2)), ways[i], true);
            win(level);
            return;
        }
        int before = Integer.bitCount(seals());
        cleared |= 1 << room.id();
        changed(level);
        int seals = before + 1;
        write(level, at(plan.lamps.get(before)), kind.lamp().setValue(BlockStateProperties.LIT, true));
        sound(level, room.middle(), SoundEvents.TRIAL_SPAWNER_OPEN_SHUTTER, 2, .8F);
        sound(level, room.middle(), SoundEvents.NOTE_BLOCK_CHIME.value(), 2, .7F + .3F * seals);
        if (room.role() == Role.ELITE) chest(level, at(room.middle()), room.doors().getFirst().out(), true);
        for (var player : players) Dungeons.hint(player, kind, "seal", seals, plan.lamps.size());
        if (seals < plan.lamps.size()) return;
        bar(level, plan.gate, false);
        for (var player : players) {
            Dungeons.title(player, Dungeons.text("gate").withStyle(style -> style.withColor(kind.color)), Dungeons.text(word("gate.sub")));
            player.playNotifySound(SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, .5F, .8F);
        }
    }

    private void calm(ServerLevel level, Room room, Fight fight) {
        dismiss(level, fight.mobs);
        fights.remove(room.id());
        for (var door : doors(room)) bar(level, door, false);
    }

    private void dismiss(ServerLevel level, Set<UUID> group) {
        for (var id : group) {
            counted.remove(id);
            var entity = level.getEntity(id);
            if (entity != null) entity.discard();
        }
    }

    /** Nobody is left: every fight goes back to its beginning. */
    private void calmAll(ServerLevel level) {
        if (plan != null) {
            for (var room : plan.rooms) if (fights.get(room.id()) != null) calm(level, room, fights.get(room.id()));
            restBoss(level);
        }
        dismiss(level, new HashSet<>(counted));
        counted.clear();
    }

    /** Closes or opens a doorway. What a player built in it stays. */
    private void bar(ServerLevel level, Door door, boolean closed) {
        for (var local : door.cells()) {
            var planned = plan.at(local);
            boolean plug = plan.plugs.contains(local.asLong());
            if (planned == null || planned.blocksMotion() && !plug) continue;
            var pos = at(local);
            if (closed) {
                var now = level.getBlockState(pos);
                if (now.blocksMotion() && !now.is(kind.bars().getBlock())) continue;
                barred.add(pos.asLong());
                write(level, pos, kind.bars());
            } else if (barred.remove(pos.asLong()) | level.getBlockState(pos).is(kind.bars().getBlock())) write(level, pos, plug ? Blueprint.AIR : planned);
        }

    }

    private void admit(ServerLevel level, List<ServerPlayer> outside, Door door, BlockPos to) {
        Vec3 threshold = feet(door.pos());
        for (var player : outside) {
            Vec3 off = player.position().subtract(threshold);
            if (off.horizontalDistance() < 2.1 && off.y > -1.5 && off.y < 3) Dungeons.move(player, level, feet(to), player.getYRot());
        }
    }

    // ---------- the boss ----------

    private void boss(ServerLevel level, List<ServerPlayer> players) {
        if (Integer.bitCount(seals()) < plan.lamps.size() || level.getDifficulty() == Difficulty.PEACEFUL) return;

        // The altar of the coliseum runs its own trial.
        if (kind == DungeonKind.GLADIATOR) return;
        var inside = players.stream().filter(player -> player.getX() - origin.getX() > plan.hallEntry.getX() - 4).toList();
        if (inside.isEmpty()) {
            if (boss != null && ++bossAlone > BOSS_LEFT_ALONE) restBoss(level);
            return;
        }
        bossAlone = 0;
        Vec3 home = feet(plan.boss);
        boolean close = inside.stream().anyMatch(player -> player.position().subtract(home).horizontalDistance() < 19);
        if (boss == null && (kind == DungeonKind.YETI || close)) summon(level, inside, home);
        var body = boss == null ? null : level.getEntity(boss);
        if (body == null) {
            // Removed by a command, or gone because nobody could fight it.
            if (boss != null) restBoss(level);
            return;
        }
        if (!awake && close) {
            awake = true;
            bar(level, plan.gate, true);
            sound(level, plan.gate.pos(), SoundEvents.IRON_DOOR_CLOSE, 2, .5F);
        }
        if (awake) admit(level, players.stream().filter(player -> player.getX() - origin.getX() < plan.hallEntry.getX() - 4).toList(), plan.gate, plan.hallEntry);
    }

    private void summon(ServerLevel level, List<ServerPlayer> players, Vec3 home) {
        Mob mob;
        int companions = Math.max(0, players.size() - 1);
        if (kind == DungeonKind.YETI) {
            var yeti = ArcaneEntities.HORNED_YETI.create(level);
            if (yeti == null) return;
            yeti.moveTo(home.x, home.y, home.z, 90, 0);
            yeti.finalizeSpawn(level, level.getCurrentDifficultyAt(at(plan.boss)), MobSpawnType.STRUCTURE, null);
            yeti.guardLair(at(plan.boss));
            yeti.getAttribute(Attributes.MAX_HEALTH).setBaseValue(250 + 90 * companions);
            yeti.setHealth(yeti.getMaxHealth());
            mob = yeti;
        } else {
            mob = kind.beast != null ? BeastCall.raise(level, kind.beast, home, 90) : HeraldCall.raise(level, home, 90);
        }
        if (mob == null) return;
        boss = mob.getUUID();
        if (!join(level, mob, new HashSet<>())) boss = null;
    }

    private void restBoss(ServerLevel level) {
        if (boss != null) dismiss(level, Set.of(boss));
        boss = null;
        bossAlone = 0;
        if (awake) bar(level, plan.gate, false);
        awake = false;
    }

    /** Its boss has fallen: the spoils, the way home, and a while to enjoy them. */
    void win(ServerLevel level) {
        if (won || plan == null) return;
        won = true;
        closeAt = now(level) + Dungeons.FAREWELL_TICKS;
        boss = null;
        awake = false;
        bar(level, plan.gate, false);
        portal(level, plan.exit, 3);
        sound(level, plan.exit, SoundEvents.END_PORTAL_SPAWN, 3, 1.1F);
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, feet(plan.exit).x, feet(plan.exit).y + 1.5, feet(plan.exit).z, 150, .6, 1.2, .6, .5);
        var ledger = DungeonLedger.of(level.getServer());
        for (var player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || Dungeons.runAt(level, player.blockPosition()) != this) continue;
            Dungeons.title(player, Dungeons.text("victory").withStyle(style -> style.withColor(kind.color)), Dungeons.text("victory.sub"));
            player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1, 1);
            if (!kind.common() && player.getX() - origin.getX() > plan.hallEntry.getX() - 12) DungeonGear.award(player, kind, ledger);
        }
        ledger.setDirty();
    }

    private void sound(ServerLevel level, BlockPos local, SoundEvent event, float volume, float pitch) { level.playSound(null, at(local), event, SoundSource.HOSTILE, volume, pitch); }

    // ---------- for testing ----------

    Blueprint plan() { return plan; }

    /** Opens every seal at once. */
    void unseal(ServerLevel level) {
        for (var room : plan.rooms) if (room.sealed() && (cleared & 1 << room.id()) == 0) {
            if (fights.get(room.id()) == null) fights.put(room.id(), new Fight());
            win(level, room, level.players());
        }
    }

    void goTo(ServerLevel level, ServerPlayer player, Role role) {
        if (role == Role.BOSS) Dungeons.move(player, level, feet(plan.hallEntry), -90);
        else if (plan.room(role) != null) Dungeons.move(player, level, feet(plan.room(role).middle()), -90);
    }
}