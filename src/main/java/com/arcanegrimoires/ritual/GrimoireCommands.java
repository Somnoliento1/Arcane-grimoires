package com.arcanegrimoires.ritual;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.page.ForbiddenPage;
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
                .then(Commands.literal("pagina")
                        .then(Commands.literal("dominar").executes(ctx -> page(ctx, true)))
                        .then(Commands.literal("olvidar").executes(ctx -> page(ctx, false))))
                .then(Commands.literal("novena")
                        .then(Commands.literal("aprender").executes(ctx -> secret(ctx, true)))
                        .then(Commands.literal("olvidar").executes(ctx -> secret(ctx, false))))
                .then(Commands.literal("duelo")
                        .executes(ctx -> duel(ctx, ""))
                        .then(Commands.argument("grimorio", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                        java.util.Arrays.stream(com.arcanegrimoires.duel.Guardian.values()).map(guardian -> guardian.book), builder))
                                .executes(ctx -> duel(ctx, StringArgumentType.getString(ctx, "grimorio")))))
                .then(com.arcanegrimoires.magic.MageCommand.branch())
                .then(Commands.literal("heraldo")
                        .executes(GrimoireCommands::herald)
                        .then(Commands.argument("ataque", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(com.arcanegrimoires.duel.HeraldCall.moves(), builder))
                                .executes(GrimoireCommands::heraldMove)))
                .then(Commands.literal("escriba")
                        .executes(GrimoireCommands::scribe)
                        .then(Commands.argument("ataque", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(com.arcanegrimoires.duel.ScribeCall.moves(), builder))
                                .executes(GrimoireCommands::scribeMove)))
                .then(Commands.literal("bestia")
                        .then(Commands.argument("bestia", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(com.arcanegrimoires.duel.Beast.values()).map(beast -> beast.id), builder))
                                .executes(GrimoireCommands::beast)
                                .then(Commands.argument("ataque", StringArgumentType.word())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(com.arcanegrimoires.duel.BeastCall.moves(StringArgumentType.getString(ctx, "bestia")), builder))
                                        .executes(GrimoireCommands::beastMove))))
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
                source.sendSuccess(() -> Component.translatable(bypass ? "message.arcane_grimoires.cooldown.status" : "message.arcane_grimoires.cooldown.normal", player.getDisplayName()), false);
            }
            return players.size();
        }
        for (var player : players) {
            if (action != CooldownAction.RESET) { GrimoireHolder.of(player).cooldownBypass = action == CooldownAction.OMIT; }
            if (action == CooldownAction.RESTORE) { ArcaneNetwork.send(player); } else { ArcaneNetwork.clearCooldowns(player); }
        }
        String verb = switch (action) {
            case OMIT -> "message.arcane_grimoires.cooldown.disable";
            case RESTORE -> "message.arcane_grimoires.cooldown.restore";
            default -> "message.arcane_grimoires.cooldown.reset";
        };
        Component target = players.size() == 1 ? players.iterator().next().getDisplayName()
                : Component.translatable("message.arcane_grimoires.players", players.size());
        source.sendSuccess(() -> Component.translatable(verb, target), true);
        return players.size();
    }

    private static int reroll(CommandSourceStack source, ServerPlayer player) {
        return start(source, player, Grimoires.select(player.getRandom()), true);
    }

    private static int bind(CommandContext<CommandSourceStack> ctx, String secondId) throws CommandSyntaxException {
        var first = Grimoires.get(StringArgumentType.getString(ctx, "primero"));
        var second = Grimoires.get(secondId);
        var source = ctx.getSource();
        if (first == null || (!secondId.isEmpty() && (second == null || first == second))) {
            source.sendFailure(Component.translatable("message.arcane_grimoires.ritual.help"));
            return 0;
        }
        return start(source, source.getPlayerOrException(), new Grimoires.Selection(first, second), false);
    }

    private static int start(CommandSourceStack source, ServerPlayer player, Grimoires.Selection selection, boolean reroll) {
        if (GrimoireHolder.of(player).binding) {
            source.sendFailure(Component.translatable("message.arcane_grimoires.ritual.wait"));
            return 0;
        }
        if (!Rituals.rebind(player, selection, reroll)) {
            source.sendFailure(Component.translatable("message.arcane_grimoires.ritual.invalid"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("message.arcane_grimoires.ritual.started", player.getDisplayName()), false);
        return 1;
    }

    /** For testing: masters or forgets the forbidden page of the active grimoire. */
    private static int page(CommandContext<CommandSourceStack> ctx, boolean master) throws CommandSyntaxException {
        var player = ctx.getSource().getPlayerOrException();
        var data = GrimoireHolder.of(player);
        var page = ForbiddenPage.of(data.activeBook());
        if (page == null || data.binding) {
            ctx.getSource().sendFailure(Component.translatable("message.arcane_grimoires.page.unbound"));
            return 0;
        }
        data.pages.forget(page);
        if (master) {
            data.pages.open(page);
            data.pages.advance(page, page.feats);
        }
        ArcaneNetwork.send(player);
        ctx.getSource().sendSuccess(() -> Component.translatable(master ? "message.arcane_grimoires.page.mastered"
                : "message.arcane_grimoires.page.forgotten", page.title()), false);
        return 1;
    }

    /** For testing: teaches or forgets the ninth technique of the active grimoire, with its page. */
    private static int secret(CommandContext<CommandSourceStack> ctx, boolean learn) throws CommandSyntaxException {
        var player = ctx.getSource().getPlayerOrException();
        var data = GrimoireHolder.of(player);
        var secret = com.arcanegrimoires.secret.Secret.of(data.activeBook());
        if (secret == null || data.binding) {
            ctx.getSource().sendFailure(Component.translatable("message.arcane_grimoires.page.unbound"));
            return 0;
        }
        data.secrets.forget(secret);
        if (learn) {
            data.secrets.open(secret);
            data.secrets.learn(secret);
        }
        if (secret == com.arcanegrimoires.secret.Secret.STELLAR_VOID) { data.realityRift = learn; }
        ArcaneNetwork.send(player);
        ctx.getSource().sendSuccess(() -> Component.translatable(learn ? "message.arcane_grimoires.secret.learned"
                : "message.arcane_grimoires.secret.forgotten", secret.title(), Component.keybind("key.arcane_grimoires.secret")), false);
        return 1;
    }

    /** For testing: calls a guardian at any level and without its altar. Saber keeps her own command. */
    private static int duel(CommandContext<CommandSourceStack> ctx, String book) throws CommandSyntaxException {
        var player = ctx.getSource().getPlayerOrException();
        var guardian = com.arcanegrimoires.duel.Guardian.of(book.isEmpty() ? GrimoireHolder.of(player).activeBook() : Grimoires.get(book));
        if (guardian == null || com.arcanegrimoires.duel.Duels.busy(player) || !com.arcanegrimoires.duel.Duels.summon(player, guardian)) {
            ctx.getSource().sendFailure(Component.translatable(guardian == null ? "message.arcane_grimoires.duel.unknown"
                    : com.arcanegrimoires.duel.Duels.busy(player) ? "message.arcane_grimoires.duel.busy" : "message.arcane_grimoires.duel.no_space",
                    guardian == null ? "" : guardian.shortName()));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("message.arcane_grimoires.duel.summoned", guardian.title()), false);
        return 1;
    }

    /** For testing: calls the Herald of the Rupture without its horn. */
    private static int herald(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String trouble = com.arcanegrimoires.duel.HeraldCall.summon(ctx.getSource().getPlayerOrException());
        if (trouble != null) {
            ctx.getSource().sendFailure(Component.translatable("message.arcane_grimoires.herald." + trouble));
            return 0;
        }
        return 1;
    }

    /** For testing: makes the Herald in front start one of its attacks. */
    private static int heraldMove(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        if (com.arcanegrimoires.duel.HeraldCall.perform(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "ataque"))) { return 1; }
        ctx.getSource().sendFailure(Component.translatable("message.arcane_grimoires.herald.not_now"));
        return 0;
    }

    /** For testing: calls the corrupted scribe, who has no place in the world yet. */
    private static int scribe(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String trouble = com.arcanegrimoires.duel.ScribeCall.summon(ctx.getSource().getPlayerOrException());
        if (trouble == null) { return 1; }
        ctx.getSource().sendFailure(Component.translatable("scribe.arcane_grimoires." + trouble));
        return 0;
    }

    /** For testing: makes the scribe in front start one of her attacks, even for somebody in creative mode. */
    private static int scribeMove(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        if (com.arcanegrimoires.duel.ScribeCall.perform(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "ataque"))) { return 1; }
        ctx.getSource().sendFailure(Component.translatable("scribe.arcane_grimoires.not_now"));
        return 0;
    }

    /** For testing: calls a beast without its dungeon. */
    private static int beast(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        if (com.arcanegrimoires.duel.BeastCall.summon(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "bestia"))) { return 1; }
        ctx.getSource().sendFailure(Component.translatable("message.arcane_grimoires.herald.no_space"));
        return 0;
    }

    /** For testing: makes the beast in front start one of its attacks. */
    private static int beastMove(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        if (com.arcanegrimoires.duel.BeastCall.perform(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "ataque"))) { return 1; }
        ctx.getSource().sendFailure(Component.translatable("beast.arcane_grimoires.not_now"));
        return 0;
    }

    private static int awardExperience(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var player = EntityArgument.getPlayer(ctx, "jugador");
        GrimoireHolder.of(player).award(IntegerArgumentType.getInteger(ctx, "cantidad"));
        ArcaneNetwork.send(player);
        ctx.getSource().sendSuccess(() -> Component.translatable("message.arcane_grimoires.xp.granted"), false);
        return 1;
    }
}
