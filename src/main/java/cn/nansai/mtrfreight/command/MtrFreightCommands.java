package cn.nansai.mtrfreight.command;

import cn.nansai.mtrfreight.util.ComponentCompat;

import cn.nansai.mtrfreight.network.FreightServerActions;
//#if MC_VERSION >= 11902
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
//#else
import net.fabricmc.fabric.api.command.v1.CommandRegistrationCallback;
//#endif
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class MtrFreightCommands {
    private MtrFreightCommands() {
    }

    public static void register() {
//#if MC_VERSION >= 11902
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
//#else
        CommandRegistrationCallback.EVENT.register((dispatcher, dedicated) ->
//#endif
                dispatcher.register(Commands.literal("mtrcargo").executes(context -> {
//#if MC_VERSION >= 11900
                    final ServerPlayer player = context.getSource().getPlayer();
//#else
                    final ServerPlayer player = context.getSource().getEntity() instanceof ServerPlayer sourcePlayer
                            ? sourcePlayer : null;
//#endif
                    if (player == null) {
                        context.getSource().sendFailure(ComponentCompat.literal("Run /mtrcargo as a player to open the cargo panel."));
                        return 0;
                    }
                    FreightServerActions.requestCargo(player);
                    return 1;
                })));
    }
}
