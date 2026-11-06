package com.baronwu.fantasticworld;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.command.CommandSource;
import net.minecraft.command.Commands;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.StringTextComponent;

public final class BfwCommands {
    private BfwCommands() {
    }

    public static void register(final CommandDispatcher<CommandSource> dispatcher) {
        dispatcher.register(Commands.literal("bfw")
                .then(Commands.literal("climate")
                        .executes(context -> reportCurrentClimate(context.getSource())))
                .then(Commands.literal("profile")
                        .then(Commands.argument("y", IntegerArgumentType.integer(
                                        WorldProfile.MIN_Y,
                                        WorldProfile.MAX_Y_EXCLUSIVE - 1))
                                .executes(context -> reportClimate(
                                        context.getSource(),
                                        IntegerArgumentType.getInteger(context, "y"))))));
    }

    private static int reportCurrentClimate(final CommandSource source) throws CommandSyntaxException {
        BlockPos position = source.getPlayerOrException().blockPosition();
        return reportClimate(source, position.getY());
    }

    private static int reportClimate(final CommandSource source, final int y) {
        VerticalClimate.Layer layer = VerticalClimate.sample(y);
        source.sendSuccess(new StringTextComponent(
                "Baron's Fantastic World: Y=" + y + " -> " + layer.getDisplayName()), false);
        return 1;
    }
}
