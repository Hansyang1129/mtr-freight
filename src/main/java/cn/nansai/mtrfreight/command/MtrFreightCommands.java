package cn.nansai.mtrfreight.command;

import cn.nansai.mtrfreight.network.FreightServerActions;
import cn.nansai.mtrfreight.util.ComponentCompat;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;

public final class MtrFreightCommands {
    private MtrFreightCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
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
        }));
    }
}
