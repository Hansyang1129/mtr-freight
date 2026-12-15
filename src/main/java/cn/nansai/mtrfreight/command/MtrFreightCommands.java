package cn.nansai.mtrfreight.command;

import cn.nansai.mtrfreight.network.FreightServerActions;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class MtrFreightCommands {
    private MtrFreightCommands() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("mtrcargo").executes(context -> {
                    final ServerPlayer player = context.getSource().getPlayer();
                    if (player == null) {
                        context.getSource().sendFailure(Component.literal("Run /mtrcargo as a player to open the cargo panel."));
                        return 0;
                    }
                    FreightServerActions.requestCargo(player);
                    return 1;
                })));
    }
}
