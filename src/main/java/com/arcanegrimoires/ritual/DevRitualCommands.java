package com.arcanegrimoires.ritual;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

public final class DevRitualCommands {
    private DevRitualCommands() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
                dispatcher.register(Commands.literal("grimorios-prueba").requires(source -> source.hasPermission(2))
                        .then(Commands.literal("reiniciar").executes(ctx -> {
                            var player = ctx.getSource().getPlayerOrException();
                            Rituals.leave(player);
                            com.arcanegrimoires.magic.SpellEffects.releaseFlight(player);
                            GrimoireHolder.of(player).load(new CompoundTag());
                            Rituals.join(player);
                            return 1;
                        }))
                        .then(Commands.literal("lanzar")
                                .then(Commands.argument("nivel", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 8))
                                        .executes(ctx -> ArcaneNetwork.cast(ctx.getSource().getPlayerOrException(),
                                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "nivel") - 1) ? 1 : 0)))
                        .then(com.arcanegrimoires.dungeon.DungeonTests.command())
                        .then(Commands.literal("vincular").then(Commands.argument("primero", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                        Grimoires.ALL.stream().map(book -> book.id), builder))
                                .executes(ctx -> bind(ctx, ""))
                                .then(Commands.argument("segundo", StringArgumentType.word())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                Grimoires.ALL.stream().map(book -> book.id), builder))
                                        .executes(ctx -> bind(ctx, StringArgumentType.getString(ctx, "segundo"))))))));
    }

    private static int bind(CommandContext<CommandSourceStack> ctx, String secondId) throws CommandSyntaxException {
        var player = ctx.getSource().getPlayerOrException();
        var first = Grimoires.get(StringArgumentType.getString(ctx, "primero"));
        var second = Grimoires.get(secondId);
        if (first == null || (!secondId.isEmpty() && (second == null || second == first))) {
            ctx.getSource().sendFailure(Component.translatable("message.arcane_grimoires.ritual.choose"));
            return 0;
        }
        Rituals.leave(player);
        com.arcanegrimoires.magic.SpellEffects.releaseFlight(player);
        var progression = GrimoireHolder.of(player);
        progression.load(new CompoundTag());
        progression.choose(new Grimoires.Selection(first, second));
        ArcaneNetwork.send(player);
        Rituals.tick(player);
        return 1;
    }
}
