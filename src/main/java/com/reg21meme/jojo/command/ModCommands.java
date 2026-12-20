package com.reg21meme.jojo.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.registry.ModStands;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandType;
import java.util.Collection;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Every test command lives under /jojo:
 * <pre>
 * /jojo stand give &lt;stand&gt; [players]   e.g. /jojo stand give king_crimson
 * /jojo stand clear [players]
 * </pre>
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class ModCommands {
    private static final DynamicCommandExceptionType UNKNOWN_STAND = new DynamicCommandExceptionType(
            id -> Component.translatable("commands.craftingrequiem.stand.unknown", String.valueOf(id)));

    private static final SuggestionProvider<CommandSourceStack> STAND_SUGGESTIONS = (context, builder) ->
            SharedSuggestionProvider.suggest(ModStands.REGISTRY.keySet().stream().map(ResourceLocation::getPath), builder);

    private ModCommands() {}

    @SubscribeEvent
    static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("jojo")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("stand")
                        .then(Commands.literal("give")
                                .then(Commands.argument("stand", ResourceLocationArgument.id())
                                        .suggests(STAND_SUGGESTIONS)
                                        .executes(ctx -> give(ctx, List.of(ctx.getSource().getPlayerOrException())))
                                        .then(Commands.argument("players", EntityArgument.players())
                                                .executes(ctx -> give(ctx, EntityArgument.getPlayers(ctx, "players"))))))
                        .then(Commands.literal("clear")
                                .executes(ctx -> clear(ctx, List.of(ctx.getSource().getPlayerOrException())))
                                .then(Commands.argument("players", EntityArgument.players())
                                        .executes(ctx -> clear(ctx, EntityArgument.getPlayers(ctx, "players")))))));
    }

    /** Accepts "king_crimson" as well as "craftingrequiem:king_crimson". */
    private static StandType resolveStand(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(ctx, "stand");
        StandType type = ModStands.REGISTRY.get(id);
        if (type == null && id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE)) {
            type = ModStands.REGISTRY.get(CraftingRequiem.id(id.getPath()));
        }
        if (type == null) {
            throw UNKNOWN_STAND.create(id);
        }
        return type;
    }

    private static int give(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players) throws CommandSyntaxException {
        StandType type = resolveStand(ctx);
        for (ServerPlayer player : players) {
            StandManager.giveStand(player, type);
            ctx.getSource().sendSuccess(() -> Component.translatable("commands.craftingrequiem.stand.give.success",
                    type.displayName(), player.getDisplayName()), true);
        }
        return players.size();
    }

    private static int clear(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            StandManager.clearStand(player);
            ctx.getSource().sendSuccess(() -> Component.translatable("commands.craftingrequiem.stand.clear.success",
                    player.getDisplayName()), true);
        }
        return players.size();
    }
}
