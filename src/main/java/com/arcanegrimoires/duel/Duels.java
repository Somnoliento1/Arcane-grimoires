package com.arcanegrimoires.duel;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.net.ArcaneNetwork;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.phys.Vec3;

/** How a duel starts and what it gives. A level 100 bearer calls the guardian of the active grimoire at its altar. */
public final class Duels {
    private static final Map<Guardian, RelicItem> RELICS = new EnumMap<>(Guardian.class);

    private Duels() {}

    public static void register() {
        FabricDefaultAttributeRegistry.register(ArcaneEntities.GUARDIAN, GuardianEntity.createAttributes());
        PayloadTypeRegistry.playS2C().register(DuelCue.ID, DuelCue.CODEC);
        for (Guardian guardian : Guardian.values()) {
            RELICS.put(guardian, Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id(guardian.relic()), new RelicItem(guardian)));
        }
        HeraldCall.register();
        ScribeCall.register();
        BeastCall.register();
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(entries -> RELICS.values().forEach(entries::accept));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(player instanceof ServerPlayer bearer) || hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown()
                    || !player.getMainHandItem().isEmpty()) { return InteractionResult.PASS; }
            Guardian guardian = Guardian.of(GrimoireHolder.of(bearer).activeBook());
            return guardian != null && level.getBlockState(hit.getBlockPos()).is(guardian.altar) ? challenge(bearer, guardian) : InteractionResult.PASS;
        });
    }

    public static RelicItem relic(Guardian guardian) { return RELICS.get(guardian); }

    private static InteractionResult challenge(ServerPlayer player, Guardian guardian) {
        var data = GrimoireHolder.of(player);
        if (!player.isAlive() || player.isSpectator() || player.isCreative() || data.binding || !SpellEffects.canAttack(player)) { return InteractionResult.PASS; }
        if (data.level < Progression.MAX_LEVEL) { return refuse(player, "level", guardian.grimoire().title(), Progression.MAX_LEVEL); }
        if (busy(player)) { return refuse(player, "busy"); }
        return summon(player, guardian) ? InteractionResult.CONSUME : refuse(player, "no_space", guardian.shortName());
    }

    private static InteractionResult refuse(ServerPlayer player, String reason, Object... args) {
        ArcaneNetwork.tell(player, "message.arcane_grimoires.duel." + reason, args);
        return InteractionResult.FAIL;
    }

    /** Whether this player already has a guardian in front. */
    public static boolean busy(ServerPlayer player) {
        return !player.serverLevel().getEntitiesOfClass(GuardianEntity.class, player.getBoundingBox().inflate(96),
                guardian -> guardian.isAlive() && guardian.challenges(player.getUUID())).isEmpty();
    }

    /** The guardian appears in front of the player, or wherever it fits around. */
    public static boolean summon(ServerPlayer player, Guardian kind) {
        ServerLevel level = player.serverLevel();
        GuardianEntity guardian = ArcaneEntities.GUARDIAN.create(level);
        if (guardian == null) { return false; }
        Vec3 ahead = Vec3.directionFromRotation(0, player.getYRot());
        guardian.moveTo(player.getX(), player.getY(), player.getZ(), net.minecraft.util.Mth.wrapDegrees(player.getYRot() + 180), 0);
        guardian.become(kind, player);
        for (double distance : new double[]{7, 5.5, 8.5, 4}) {
            for (int turn = 0; turn < 8; turn++) {
                Vec3 at = guardian.magic.standing(guardian, player.position().add(ahead.yRot((float) (Math.PI / 4 * (turn % 2 == 0 ? turn / 2 : -(turn + 1) / 2))).scale(distance)));
                if (at == null) { continue; }
                guardian.moveTo(at.x, at.y, at.z, guardian.getYRot(), 0);
                guardian.become(kind, player);
                guardian.turn();
                if (!level.addFreshEntity(guardian)) { return false; }
                guardian.magic.cue(DuelCue.Shape.BLINK, at, at, 1, 0, 0, 16);
                guardian.say("enter");
                level.playSound(null, guardian, SoundEvents.END_PORTAL_SPAWN, SoundSource.HOSTILE, .5F, 1.4F);
                level.playSound(null, guardian, guardian.magic.landing(), SoundSource.HOSTILE, 1.6F, .7F);
                return true;
            }
        }
        return false;
    }

    static void won(ServerLevel level, Vec3 at, Guardian guardian, UUID owner, ServerPlayer winner) {
        var relic = RELICS.get(guardian).getDefaultInstance();
        var drop = new ItemEntity(level, at.x, at.y + .4, at.z, relic);
        drop.setTarget(owner);
        drop.setUnlimitedLifetime();
        drop.setInvulnerable(true);
        drop.setGlowingTag(true);
        level.addFreshEntity(drop);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, .9F, 1);
        if (winner == null) { return; }
        record(winner, guardian.book);
        winner.sendSystemMessage(Component.translatable("message.arcane_grimoires.duel.won", guardian.shortName(), relic.getDisplayName()).withStyle(ChatFormatting.GOLD));
        ArcaneNetwork.flash(winner, 20, guardian.color());
    }

    /** Remembers the duel, Saber's included, for the Codex and for whatever comes later. */
    public static void record(ServerPlayer winner, String book) {
        GrimoireHolder.of(winner).duelsWon.add(book);
        ArcaneNetwork.send(winner);
    }
}
