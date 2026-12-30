package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneEntities;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;

/** "/grimorios mago acero" calls that corrupted mage in front of whoever asks, and "todos" calls the nine around him. */
public final class MageCommand {
    private static final int AHEAD = 5, RING = 9, NEAREST = 2, UP = 4, DOWN = 8;

    private enum Mage {
        ABISAL(ArcaneEntities.CORRUPTED_MAGE), CENIZA(ArcaneEntities.ASH_MAGE), ROCA(ArcaneEntities.STONE_MAGE),
        RAYO(ArcaneEntities.THUNDER_MAGE), VENDAVAL(ArcaneEntities.GALE_MAGE), ESPINAS(ArcaneEntities.THORN_MAGE),
        ESCARCHA(ArcaneEntities.FROST_MAGE), SOMBRA(ArcaneEntities.SHADOW_MAGE), ACERO(ArcaneEntities.STEEL_MAGE);

        final EntityType<? extends ElementalMageEntity> type;

        Mage(EntityType<? extends ElementalMageEntity> type) { this.type = type; }
    }

    private MageCommand() {}

    public static LiteralArgumentBuilder<CommandSourceStack> branch() {
        var branch = Commands.literal("mago");
        for (var mage : Mage.values()) {
            branch.then(Commands.literal(mage.name().toLowerCase(java.util.Locale.ROOT)).executes(ctx -> one(ctx.getSource(), mage)));
        }
        return branch.then(Commands.literal("todos").executes(ctx -> all(ctx.getSource())));
    }

    private static int one(CommandSourceStack source, Mage mage) {
        if (peaceful(source)) { return 0; }
        if (!call(source, mage, source.getRotation().y, AHEAD)) {
            source.sendFailure(Component.translatable("message.arcane_grimoires.mage.no_space"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("message.arcane_grimoires.mage.summoned", mage.type.getDescription()), true);
        return 1;
    }

    private static int all(CommandSourceStack source) {
        if (peaceful(source)) { return 0; }
        var mages = Mage.values();
        int called = 0;
        for (int i = 0; i < mages.length; i++) {
            if (call(source, mages[i], source.getRotation().y + i * 360F / mages.length, RING)) { called++; }
        }
        if (called == 0) {
            source.sendFailure(Component.translatable("message.arcane_grimoires.mage.no_space"));
            return 0;
        }
        int count = called;
        source.sendSuccess(() -> Component.translatable("message.arcane_grimoires.mage.summoned_all", count, mages.length), true);
        return called;
    }

    /** In peaceful the game would take them away on the next tick. */
    private static boolean peaceful(CommandSourceStack source) {
        if (source.getLevel().getDifficulty() != Difficulty.PEACEFUL) { return false; }
        source.sendFailure(Component.translatable("message.arcane_grimoires.mage.peaceful"));
        return true;
    }

    /** Puts him that way, as far as asked or closer if he doesn't fit, looking at whoever called him. */
    private static boolean call(CommandSourceStack source, Mage mage, float yaw, int far) {
        var level = source.getLevel();
        var from = source.getPosition();
        var way = Vec3.directionFromRotation(0, yaw);
        for (int distance = far; distance >= NEAREST; distance--) {
            var ground = ground(source, mage, BlockPos.containing(from.add(way.scale(distance))));
            if (ground == null) { continue; }
            var mob = mage.type.create(level, null, ground, MobSpawnType.COMMAND, false, false);
            if (mob == null) { return false; }
            float facing = Mth.wrapDegrees(yaw + 180);
            mob.moveTo(ground.getX() + .5, ground.getY(), ground.getZ() + .5, facing, 0);
            mob.setYHeadRot(facing);
            mob.setYBodyRot(facing);
            return level.tryAddFreshEntityWithPassengers(mob);
        }
        return false;
    }

    /** The closest height to the caller's where he stands on something firm and touches no block or liquid. */
    private static BlockPos ground(CommandSourceStack source, Mage mage, BlockPos start) {
        var level = source.getLevel();
        for (int step = 0; step <= DOWN; step++) {
            for (int dy : step == 0 ? new int[]{0} : step <= UP ? new int[]{step, -step} : new int[]{-step}) {
                var pos = start.above(dy);
                var below = pos.below();
                if (level.getBlockState(below).isFaceSturdy(level, below, Direction.UP) && level.getFluidState(pos).isEmpty()
                        && level.noCollision(mage.type.getSpawnAABB(pos.getX() + .5, pos.getY(), pos.getZ() + .5))) { return pos; }
            }
        }
        return null;
    }
}
