package com.arcanegrimoires.magic;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

public final class SpellEffects {
    private static final String SUMMON_OWNER = "arcane_grimoires.summon.";
    private static final String REWIND_GRIMOIRE = "eternal_clock";
    static final int REWIND_TICKS = 100;
    public static final String REDIRECTED_PROJECTILE = "arcane_grimoires.redirected";

    static void ownSummon(ServerPlayer caster, LivingEntity summon) {
        summon.addTag(SUMMON_OWNER + caster.getUUID());
    }

    static boolean otherSummon(ServerPlayer victim, net.minecraft.world.entity.Entity entity) {
        for (String tag:entity.getTags())
            if (tag.startsWith(SUMMON_OWNER) && !tag.equals(SUMMON_OWNER+victim.getUUID())) return true;
        return false;
    }

    static boolean alliedSummon(ServerPlayer caster, LivingEntity target) {
        return target.getTags().contains(SUMMON_OWNER + caster.getUUID())
                || target instanceof ShadowEcho echo && echo.ownedBy(caster)
                || target instanceof com.arcanegrimoires.experimental.WyvernEntity wyvern && wyvern.isOwnedBy(caster);
    }

    public static boolean validTarget(ServerPlayer caster, LivingEntity target) {
        return target.isAlive() && target.level() == caster.level() && canHarm(caster, target);
    }

    static boolean canHarm(ServerPlayer caster, LivingEntity target) {
        // The colossus is hit through its parts.
        return target != caster && !DomainParty.teammates(target,caster) && !(target instanceof com.arcanegrimoires.coliseum.ColossusEntity) && !target.isSpectator() && !alliedSummon(caster, target)
                && (!(target instanceof ServerPlayer other)
                        || caster.serverLevel().getServer().isPvpAllowed() && caster.canHarmPlayer(other));
    }
    /** Anything an area spell may fight. The parts of the colossus are living entities, but not mobs. */
    static boolean combatant(LivingEntity target) {
        return target instanceof Mob || target instanceof com.arcanegrimoires.coliseum.ColossusPartEntity
                || target instanceof net.minecraft.world.entity.player.Player player && !player.isCreative();
    }

    public enum Mark { FROZEN, CONCEALED, HASTE, ECLIPSE, ETHEREAL, GRAVITY, DAZED, MAGMA_STUN, NOVA_FALL, GRAVITY_FALL,
        AGING_RAY, FORESIGHT_GRACE, FORESIGHT_FALL, LANCE_FALL, DELUGE_FALL, DUELIST_EDGE, ROOT_GRIP, NETTED, NET_GRACE }
    public enum Ward { STASIS, IMMUNE, FORESIGHT, NIGHT_MANTLE, ICE_MIRROR, WATER_SHELL,
        PRESSURE_SHIELDS, TWIN_BLADES, SPECTRAL_SWORDS, STATIC_FIELD, MIST, TEMPEST }
    private record Guard(long end, DamageGuard callback) {}
    private record BasicAttack(long end, BiConsumer<LivingEntity, Float> effect) {}
    private record Retaliation(long end, BiConsumer<DamageSource, Float> effect) {}
    private record Injury(long tick, float amount) {}
    record Snapshot(long tick, Vec3 position, float health, float absorption, int mana, float yaw, float pitch,
            CompoundTag food, List<CompoundTag> activeEffects, List<ItemStack> inventory, int selectedSlot) {}
    private record RewindDrop(UUID owner, long afterTick, int count) {}

    @FunctionalInterface
    public interface DamageGuard {
        boolean allow(DamageSource source, float amount);
    }

    private static final class Effects {
        final Map<UUID, EnumMap<Mark, Long>> marks = new HashMap<>();
        final Map<UUID, EnumMap<Ward, Guard>> wards = new HashMap<>();
        final Map<UUID, BasicAttack> attacks = new HashMap<>();
        final Map<UUID, Retaliation> retaliations = new HashMap<>();
        final Map<UUID, ArrayDeque<Snapshot>> history = new HashMap<>();
        final Map<UUID, RewindDrop> rewindDrops = new HashMap<>();
        final Map<UUID, ArrayDeque<Injury>> injuries = new HashMap<>();
        final Map<UUID, Long> lastMovement = new HashMap<>();
    }

    private static final Map<ServerLevel, Effects> LEVELS = new IdentityHashMap<>();

    private SpellEffects() {}

    private static Effects effects(ServerLevel level) {
        return LEVELS.computeIfAbsent(level, ignored -> new Effects());
    }

    public static void mark(Entity entity, Mark effect, int ticks) {
        if (entity.level() instanceof ServerLevel level) {
            effects(level).marks.computeIfAbsent(entity.getUUID(), ignored -> new EnumMap<>(Mark.class))
                    .merge(effect, level.getGameTime() + ticks, Math::max);
            if (entity instanceof LivingEntity living && (effect == Mark.MAGMA_STUN
                    || effect == Mark.FROZEN && entity instanceof ServerPlayer)) {
                living.stopUsingItem();
                living.setDeltaMovement(Vec3.ZERO);
            }
        }
    }

    public static void unmark(Entity entity, Mark effect) {
        if (entity.level() instanceof ServerLevel level) {
            var data = LEVELS.get(level);
            var marks = data == null ? null : data.marks.get(entity.getUUID());
            if (marks != null) { marks.remove(effect); }
        }
    }

    public static boolean has(Entity entity, Mark effect) {
        return remaining(entity, effect) > 0;
    }

    public static boolean frozenBeforeAction(Entity entity) {
        return entity != null && entity.level() instanceof ServerLevel
                && (has(entity, Mark.FROZEN) || Chronostasis.freezeOnEntry(entity));
    }

    public static int remaining(Entity entity, Mark effect) {
        int remaining = ownMarkRemaining(entity, effect);
        return effect == Mark.FROZEN ? Math.max(remaining, Chronostasis.remaining(entity)) : remaining;
    }

    /** Standalone marks (e.g. Estasis Localizada) are not removed by a Chronostasis exemption. */
    static int ownMarkRemaining(Entity entity, Mark effect) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return 0;
        }
        var data = LEVELS.get(level);
        var marks = data == null ? null : data.marks.get(entity.getUUID());
        long now = level.getGameTime();
        return marks == null ? 0 : (int) Math.max(0, marks.getOrDefault(effect, now) - now);
    }

    public static void ward(LivingEntity entity, Ward key, int ticks, DamageGuard callback) {
        if (entity.level() instanceof ServerLevel level) {
            effects(level).wards.computeIfAbsent(entity.getUUID(), ignored -> new EnumMap<>(Ward.class))
                    .put(key, new Guard(level.getGameTime() + ticks, callback));
        }
    }

    private static Guard guard(Entity entity, Ward key) {
        if (!(entity.level() instanceof ServerLevel level)) { return null; }
        var data = LEVELS.get(level);
        var wards = data == null ? null : data.wards.get(entity.getUUID());
        return wards == null ? null : wards.get(key);
    }

    static boolean wardRegistered(Entity entity, Ward key) { return guard(entity, key) != null; }

    public static int remainingWard(Entity entity, Ward key) {
        var ward = guard(entity, key);
        return ward == null ? 0 : (int) Math.max(0, ward.end - entity.level().getGameTime());
    }

    public static int foresightCharges(ServerPlayer player) {
        var ward = guard(player, Ward.FORESIGHT);
        return ward == null || player.serverLevel().getGameTime() >= ward.end ? 0 : Foresight.charges(ward.callback);
    }

    public static void clearWard(LivingEntity entity, Ward key) {
        if (entity.level() instanceof ServerLevel level) {
            var data = LEVELS.get(level);
            var wards = data == null ? null : data.wards.get(entity.getUUID());
            if (wards != null) { wards.remove(key); }
        }
    }

    public static void onBasicAttack(ServerPlayer player, int ticks, BiConsumer<LivingEntity, Float> effect) {
        var level = player.serverLevel();
        effects(level).attacks.put(player.getUUID(), new BasicAttack(level.getGameTime() + ticks, effect));
    }

    public static void onDamageTaken(ServerPlayer player, int ticks, BiConsumer<DamageSource, Float> effect) {
        var level = player.serverLevel();
        effects(level).retaliations.put(player.getUUID(), new Retaliation(level.getGameTime() + ticks, effect));
    }

    public static boolean allowDamage(LivingEntity entity, DamageSource source, float amount) {
        if (!(entity.level() instanceof ServerLevel level) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return true;
        }
        if (source.is(DamageTypes.PLAYER_ATTACK) && source.getEntity() instanceof LivingEntity attacker
                && !canAttack(attacker)) {
            return false;
        }
        if (has(entity, Mark.FORESIGHT_GRACE)) { return false; }
        var data = LEVELS.get(level);
        if (data == null) { return true; }
        var wards = data.wards.get(entity.getUUID());
        if (wards == null) { return true; }
        long now = level.getGameTime();
        for (Ward type : Ward.values()) {
            Guard ward = wards.get(type);
            if (ward != null && now < ward.end && !ward.callback.allow(source, amount)) {
                return false;
            }
        }
        return true;
    }

    public static void afterDamage(LivingEntity target, DamageSource source, float base, float damage, boolean blocked) {
        if (!(target.level() instanceof ServerLevel level) || blocked || damage <= 0) { return; }
        var data = effects(level);
        long now = level.getGameTime();
        var retaliation = data.retaliations.get(target.getUUID());
        if (retaliation != null && retaliation.end > now) {
            retaliation.effect.accept(source, damage);
        }
        if (source.is(DamageTypes.PLAYER_ATTACK) && source.getEntity() instanceof ServerPlayer player) {
            unmark(player, Mark.DUELIST_EDGE);
            BasicAttack attack = data.attacks.get(player.getUUID());
            if (attack != null && attack.end > now) {
                attack.effect.accept(target, damage);
            }
        }
    }

    public static void recordPlayerInjury(ServerPlayer player, float lostHealth) {
        if (lostHealth <= 0) { return; }
        var level = player.serverLevel();
        effects(level).injuries.computeIfAbsent(player.getUUID(), ignored -> new ArrayDeque<>())
                .addLast(new Injury(level.getGameTime(), lostHealth));
    }

    public static float critical(DamageSource source, float amount) {
        if (!source.is(DamageTypes.PLAYER_ATTACK) || !(source.getEntity() instanceof ServerPlayer player)) { return amount; }
        float base = has(player, Mark.ECLIPSE) ? amount * 1.5F : amount;
        return has(player, Mark.DUELIST_EDGE) ? base + SwordStepHook.DUELIST_DAMAGE : base;
    }

    public static int cooldown(ServerPlayer player, int ticks) {
        if (ticks > 0 && com.arcanegrimoires.metallurgy.WyvernArmor.tempered(player))
            ticks = Math.max(1, Math.round(ticks * .85F));
        ticks = com.arcanegrimoires.charm.Charm.cooldown(GrimoireHolder.of(player).charms(), ticks);
        if (GrimoireHolder.of(player).fullBond("eternal_clock"))
            ticks = com.arcanegrimoires.data.SpiritBond.discount(100,ticks);
        return has(player, Mark.HASTE) ? Math.max(1, (ticks + 1) / 2) : ticks;
    }

    public static boolean movementPulse(ServerPlayer player, int period) {
        long now = player.serverLevel().getGameTime();
        var times = effects(player.serverLevel()).lastMovement;
        Long previous = times.get(player.getUUID());
        if (previous != null && now - previous < period) { return false; }
        times.put(player.getUUID(), now);
        return true;
    }

    public static boolean canAttack(LivingEntity entity) {
        return !MagicRuntime.actionsBlocked(entity);
    }

    public static void grantFlight(ServerPlayer player) {
        if (!player.getAbilities().mayfly) {
            GrimoireHolder.of(player).flightLease = true;
            player.getAbilities().mayfly = true;
            player.onUpdateAbilities();
        }
    }

    public static void releaseFlight(ServerPlayer player) {
        var progression = GrimoireHolder.of(player);
        if (!progression.flightLease) { return; }
        progression.flightLease = false;
        if (!player.isCreative() && !player.isSpectator()) {
            player.getAbilities().mayfly = false;
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }
    }

    public static int movementFlags(ServerPlayer player) {
        return (has(player, Mark.ETHEREAL) ? 1 : 0) | (has(player, Mark.GRAVITY) ? 2 : 0)
                | (has(player, Mark.ECLIPSE) ? 4 : 0) | (has(player, Mark.GRAVITY_FALL) ? 8 : 0);
    }

    public static void invalidateRewindInventory(ServerPlayer player) {
        var data = LEVELS.get(player.serverLevel());
        if (data != null) {
            data.history.remove(player.getUUID());
            data.rewindDrops.values().removeIf(drop -> drop.owner.equals(player.getUUID()));
        }
    }

    public static void track(ServerPlayer player) {
        if (player.containerMenu instanceof com.arcanegrimoires.storage.DimensionalStorageMenu) return;
        if (!canRecordRewind(player)) { return; }
        var level = player.serverLevel();
        var history = effects(level).history.computeIfAbsent(player.getUUID(), ignored -> new ArrayDeque<>());
        long now = level.getGameTime();
        var previous = history.peekLast();
        if (previous != null && previous.tick != now - 1) {
            history.clear();
            previous = null;
        }
        var food = new CompoundTag();
        player.getFoodData().addAdditionalSaveData(food);
        var potions = player.getActiveEffects().stream().map(effect -> (CompoundTag) effect.save()).toList();
        var inventory = player.getInventory();
        var stacks = new ArrayList<ItemStack>(inventory.getContainerSize());
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var current = inventory.getItem(slot);
            var saved = previous == null ? ItemStack.EMPTY : previous.inventory.get(slot);
            stacks.add(ItemStack.matches(current, saved) ? saved : current.copy());
        }
        history.addLast(new Snapshot(now, player.position(), player.getHealth(), player.getAbsorptionAmount(),
                GrimoireHolder.of(player).mana, player.getYRot(), player.getXRot(), food, potions, stacks, inventory.selected));
        while (history.getFirst().tick < now - REWIND_TICKS) {
            history.removeFirst();
        }
    }

    static Snapshot rewindSnapshot(ServerPlayer player) {
        var history = effects(player.serverLevel()).history.get(player.getUUID());
        if (history == null || history.isEmpty()) { return null; }
        long now = player.serverLevel().getGameTime();
        if (history.getLast().tick < now - 1) { return null; }
        long wanted = now - REWIND_TICKS;
        for (var snapshot : history) {
            if (snapshot.tick >= wanted) { return snapshot.tick == wanted ? snapshot : null; }
        }
        return null;
    }

    private static boolean canRecordRewind(ServerPlayer player) {
        var book = GrimoireHolder.of(player);
        return !book.binding && (REWIND_GRIMOIRE.equals(book.first) || REWIND_GRIMOIRE.equals(book.second));
    }

    public static void recordRewindDrop(ServerPlayer player, ItemEntity item) {
        if (item == null || !player.isAlive() || !canRecordRewind(player)) { return; }
        var level = player.serverLevel();
        var data = effects(level);
        var history = data.history.get(player.getUUID());
        if (history == null || history.isEmpty() || level.getEntity(item.getUUID()) != item) { return; }
        // History is sampled at the end of the server tick, which may already have run at the time of the drop.
        data.rewindDrops.put(item.getUUID(), new RewindDrop(player.getUUID(), history.getLast().tick, item.getItem().getCount()));
    }

    public static boolean isRewindDrop(ItemEntity item) {
        if (!(item.level() instanceof ServerLevel level)) { return false; }
        var data = LEVELS.get(level);
        var drop = data == null ? null : data.rewindDrops.get(item.getUUID());
        return drop != null && drop.afterTick >= level.getGameTime() - REWIND_TICKS;
    }

    public static void rewindDropPickedUp(ItemEntity item, Player picker, int originalCount) {
        if (!(item.level() instanceof ServerLevel level)) { return; }
        var data = LEVELS.get(level);
        var drop = data == null ? null : data.rewindDrops.get(item.getUUID());
        if (drop == null || !drop.owner.equals(picker.getUUID()) || originalCount != drop.count) { return; }
        // The pickup hook runs after Inventory.add and before vanilla resets the count of a fully collected stack.
        int remaining = item.getItem().getCount();
        if (remaining == 0) { data.rewindDrops.remove(item.getUUID()); }
        else { data.rewindDrops.put(item.getUUID(), new RewindDrop(drop.owner, drop.afterTick, remaining)); }
    }

    static boolean collectRewindDrops(ServerPlayer player, Snapshot snapshot) {
        var level = player.serverLevel();
        var drops = effects(level).rewindDrops;
        var remove = new ArrayList<ItemEntity>();
        for (var entry : drops.entrySet()) {
            var drop = entry.getValue();
            if (!drop.owner.equals(player.getUUID()) || drop.afterTick < snapshot.tick) { continue; }
            if (!(level.getEntity(entry.getKey()) instanceof ItemEntity item) || item.isRemoved()
                    || item.getItem().getCount() != drop.count) {
                return false;
            }
            remove.add(item);
        }
        for (var item : remove) {
            drops.remove(item.getUUID());
            item.discard();
        }
        return true;
    }

    static void restoreRewindState(ServerPlayer player, Snapshot snapshot) {
        player.stopUsingItem();
        player.removeAllEffects();
        for (var tag : snapshot.activeEffects) {
            player.forceAddEffect(MobEffectInstance.load(tag), null);
        }
        player.setHealth(snapshot.health);
        player.setAbsorptionAmount(snapshot.absorption);
        player.getFoodData().readAdditionalSaveData(snapshot.food);
        var inventory = player.getInventory();
        for (int slot = 0; slot < snapshot.inventory.size(); slot++) {
            inventory.setItem(slot, snapshot.inventory.get(slot).copy());
        }
        inventory.selected = snapshot.selectedSlot;
        inventory.setChanged();
        player.connection.send(new ClientboundSetCarriedItemPacket(inventory.selected));
        player.inventoryMenu.broadcastChanges();
        if (player.containerMenu != player.inventoryMenu) { player.containerMenu.broadcastChanges(); }
    }

    public static float recentInjury(LivingEntity entity, int ticks, boolean consume) {
        if (!(entity.level() instanceof ServerLevel level)) { return 0; }
        var list = effects(level).injuries.get(entity.getUUID());
        if (list == null) { return 0; }
        long earliest = level.getGameTime() - ticks;
        float total = 0;
        for (var entry : list) {
            if (entry.tick >= earliest) { total += entry.amount; }
        }
        if (consume) { list.removeIf(injury -> injury.tick >= earliest); }
        return total;
    }

    public static void tick(ServerLevel level) {
        var data = LEVELS.get(level);
        if (data == null || level.getGameTime() % 20 != 0) { return; }
        long now = level.getGameTime();
        data.marks.values().removeIf(marks -> {
            marks.values().removeIf(end -> end <= now);
            return marks.isEmpty();
        });
        data.wards.values().removeIf(wards -> {
            wards.values().removeIf(ward -> ward.end <= now);
            return wards.isEmpty();
        });
        data.attacks.values().removeIf(attack -> attack.end <= now);
        data.retaliations.values().removeIf(retaliation -> retaliation.end <= now);
        data.lastMovement.values().removeIf(time -> time < now - 40);
        data.history.values().removeIf(snapshots -> snapshots.isEmpty() || snapshots.getLast().tick < now - REWIND_TICKS);
        data.rewindDrops.values().removeIf(drop -> drop.afterTick < now - REWIND_TICKS);
        data.injuries.values().removeIf(injuries -> {
            injuries.removeIf(injury -> injury.tick < now - 100);
            return injuries.isEmpty();
        });
    }

    public static void clear(ServerPlayer player) {
        LEVELS.values().forEach(data -> {
            data.marks.remove(player.getUUID());
            data.wards.remove(player.getUUID());
            data.attacks.remove(player.getUUID());
            data.retaliations.remove(player.getUUID());
            data.history.remove(player.getUUID());
            data.rewindDrops.values().removeIf(drop -> drop.owner.equals(player.getUUID()));
            data.injuries.remove(player.getUUID());
            data.lastMovement.remove(player.getUUID());
        });
    }

    public static void stop(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(SpellEffects::releaseFlight);
        LEVELS.keySet().removeIf(level -> level.getServer() == server);
    }

    public static void conceal(Cast cast, int duration) {
        mark(cast.caster, Mark.CONCEALED, duration);
        cast.later(duration, age -> {
            if (age % 5 == 0) {
                for (var hit : cast.enemies(cast.caster.position(), 30)) {
                    if (hit instanceof Mob mob && mob.getTarget() == cast.caster) {
                        mob.setTarget(null);
                        mob.getNavigation().stop();
                    }
                }
            }
            return true;
        });
    }

    public static void refundMana(ServerPlayer player, int amount) {
        var progression = GrimoireHolder.of(player);
        progression.restoreMana(amount);
        ArcaneNetwork.send(player);
    }
}
