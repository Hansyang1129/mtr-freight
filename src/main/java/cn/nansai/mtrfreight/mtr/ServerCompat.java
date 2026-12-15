package cn.nansai.mtrfreight.mtr;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Hides the 1.20 level accessor renames (serverLevel()/level() vs getLevel()). */
public final class ServerCompat {
    private ServerCompat() {
    }

    public static ServerLevel level(ServerPlayer player) {
//#if MC_VERSION >= 12000
        return player.serverLevel();
//#else
        return player.getLevel();
//#endif
    }

    public static Level playerLevel(Player player) {
//#if MC_VERSION >= 12000
        return player.level();
//#else
        return player.getLevel();
//#endif
    }
}
