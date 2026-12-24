package com.arcanegrimoires.ritual;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import java.util.Collection;
import java.util.List;

public final class GrimoireCommands {
    private GrimoireCommands() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> dispatcher.register(commands()));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> commands() {
        var reroll = Commands.literal("reroll")
                .executes(ctx -> reroll(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                .then(Commands.argument("jugador", EntityArgument.player())
                        .executes(ctx -> reroll(ctx.getSource(), EntityArgument.getPlayer(ctx, "jugador"))));
        var bind = Commands.literal("vincular")
                .then(Commands.argument("primero", StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                Grimoires.ALL.stream().map(book -> book.id), builder))
                        .executes(ctx -> bind(ctx, ""))
                        .then(Commands.argument("segundo", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(Grimoires.ALL.stream()
                                        .map(book -> book.id)
                                        .filter(id -> !id.equals(StringArgumentType.getString(ctx, "primero"))), builder))
                                .executes(ctx -> bind(ctx, StringArgumentType.getString(ctx, "segundo")))));
        var experience = Commands.literal("experiencia")
                .then(Commands.argument("jugador", EntityArgument.player())
                        .then(Commands.argument("cantidad", IntegerArgumentType.integer(1, 1000000))
                                .executes(GrimoireCommands::awardExperience)));
        return Commands.literal("grimorios")
                .requires(source -> source.hasPermission(2))
                .then(reroll)
                .then(bind)
                .then(experience)
                .then(Commands.literal("enfriamientos")
                        .then(cooldownAction("omitir", CooldownAction.OMIT))
                        .then(cooldownAction("restaurar", CooldownAction.RESTORE))
                        .then(cooldownAction("reiniciar", CooldownAction.RESET))
                        .then(cooldownAction("estado", CooldownAction.STATUS)));
    }

    private enum CooldownAction { OMIT, RESTORE, RESET, STATUS }

    private static LiteralArgumentBuilder<CommandSourceStack> cooldownAction(String name, CooldownAction action) {
        return Commands.literal(name)
                .executes(ctx -> cooldowns(ctx.getSource(), List.of(ctx.getSource().getPlayerOrException()), action))
                .then(Commands.argument("jugadores", EntityArgument.players())
                        .executes(ctx -> cooldowns(ctx.getSource(), EntityArgument.getPlayers(ctx, "jugadores"), action)));
    }

    private static int cooldowns(CommandSourceStack source, Collection<ServerPlayer> players, CooldownAction action) {
        if (action == CooldownAction.STATUS) {
            for (var player : players) {
                boolean bypass = GrimoireHolder.of(player).cooldownBypass;
                source.sendSuccess(() -> Component.literal("Enfriamientos de ").append(player.getDisplayName())
                        .append(bypass ? ": omitidos." : ": normales."), false);
            }
            return players.size();
        }
        for (var player : players) {
            if (action != CooldownAction.RESET) { GrimoireHolder.of(player).cooldownBypass = action == CooldownAction.OMIT; }
            if (action == CooldownAction.RESTORE) { ArcaneNetwork.send(player); } else { ArcaneNetwork.clearCooldowns(player); }
        }
        String verb = switch (action) {
            case OMIT -> "Enfriamientos omitidos para ";
            case RESTORE -> "Enfriamientos restaurados para ";
            default -> "Enfriamientos reiniciados para ";
        };
        Component target = players.size() == 1 ? players.iterator().next().getDisplayName()
                : Component.literal(players.size() + " jugadores");
        source.sendSuccess(() -> Component.literal(verb).append(target).append("."), true);
        return players.size();
    }

    private static int reroll(CommandSourceStack source, ServerPlayer player) {
        return start(source, player, Grimoires.select(player.getRandom()));
    }

    private static int bind(CommandContext<CommandSourceStack> ctx, String secondId) throws CommandSyntaxException {
        var first = Grimoires.get(StringArgumentType.getString(ctx, "primero"));
        var second = Grimoires.get(secondId);
        var source = ctx.getSource();
        if (first == null || (!secondId.isEmpty() && (second == null || first == second))) {
            source.sendFailure(Component.literal("Elegí uno o dos grimorios distintos del catálogo. Usá Tab para ver sus identificadores."));
            return 0;
        }
        return start(source, source.getPlayerOrException(), new Grimoires.Selection(first, second));
    }

    private static int start(CommandSourceStack source, ServerPlayer player, Grimoires.Selection selection) {
        if (GrimoireHolder.of(player).binding) {
            source.sendFailure(Component.literal("Esperá a que termine el ritual actual."));
            return 0;
        }
        if (!Rituals.rebind(player, selection)) {
            source.sendFailure(Component.literal("El jugador debe estar vivo, fuera del modo espectador y sin montar para iniciar el ritual."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Ritual iniciado para ").append(player.getDisplayName()).append("."), false);
        return 1;
    }

    private static int awardExperience(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var player = EntityArgument.getPlayer(ctx, "jugador");
        GrimoireHolder.of(player).award(IntegerArgumentType.getInteger(ctx, "cantidad"));
        ArcaneNetwork.send(player);
        ctx.getSource().sendSuccess(() -> Component.literal("Experiencia de grimorio aplicada."), false);
        return 1;
    }
}
