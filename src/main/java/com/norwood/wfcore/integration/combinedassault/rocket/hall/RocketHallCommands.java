package com.norwood.wfcore.integration.combinedassault.rocket.hall;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import java.util.stream.Stream;

/** {@code /wfcore_rocket_hall <controller> put <stand|all> [top] | start} */
final class RocketHallCommands {

    private static final String[] TOPS = {"soyuz_payload", "soyuz_ship"};

    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("wfcore_rocket_hall")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("controller", BlockPosArgument.blockPos())
                        .then(Commands.literal("start").executes(context -> {
                            Component said = hall(context).start();
                            context.getSource().sendSuccess(() -> said, true);
                            return 1;
                        }))
                        .then(Commands.literal("put")
                                .then(Commands.argument("stand", StringArgumentType.word())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                Stream.concat(Stream.of("all"), HallProgram.BUILD.order.stream()), builder))
                                        .executes(context -> put(context, TOPS[0]))
                                        .then(Commands.argument("top", StringArgumentType.word())
                                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(TOPS, builder))
                                                .executes(context -> put(context, StringArgumentType.getString(context, "top"))))))));
    }

    private static RocketHallMachine hall(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        if (context.getSource().getLevel().getBlockEntity(BlockPosArgument.getLoadedBlockPos(context, "controller"))
                instanceof RocketHallMachine hall) {
            return hall;
        }
        throw new CommandSyntaxException(CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownArgument(),
                Component.literal("no rocket hall controller there"));
    }

    private static int put(CommandContext<CommandSourceStack> context, String top) throws CommandSyntaxException {
        RocketHallMachine hall = hall(context);
        String stand = StringArgumentType.getString(context, "stand");
        var stands = stand.equals("all") ? HallProgram.BUILD.order : java.util.List.of(stand);
        try {
            for (String slot : stands) {
                hall.put(slot, switch (slot) {
                    case "core" -> "soyuz_core";
                    case "third" -> "soyuz_third_stage";
                    case HallProgram.TOP -> top;
                    default -> "soyuz_booster";
                });
            }
        } catch (IllegalArgumentException | IllegalStateException refused) {
            context.getSource().sendFailure(Component.literal(refused.getMessage()));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.literal("put " + stand), true);
        return stands.size();
    }
}
