package com.arcanegrimoires.dungeon;

import com.arcanegrimoires.dungeon.Blueprint.Role;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/** Only in development: walks through a dungeon without earning it. */
public final class DungeonTests {
    private DungeonTests() {}

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        var root = Commands.literal("mazmorra");
        for (var role : Role.values()) root.then(Commands.literal(role.name().toLowerCase(Locale.ROOT)).executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            var run = Dungeons.inside(player.level()) ? Dungeons.runAt(player.serverLevel(), player.blockPosition()) : null;
            if (run == null || !run.ready()) return 0;
            run.goTo(player.serverLevel(), player, role);
            return 1;
        }));
        root.then(Commands.literal("sellos").executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            var run = Dungeons.inside(player.level()) ? Dungeons.runAt(player.serverLevel(), player.blockPosition()) : null;
            if (run == null || !run.ready()) return 0;
            run.unseal(player.serverLevel());
            return 1;
        }));
        return root;
    }
}