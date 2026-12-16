package cn.nansai.mtrfreight.platform;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;

/** Menu provider that can append opening data for the extended menu factory. */
public interface FreightMenuProvider extends MenuProvider {
    void writeOpeningData(ServerPlayer player, FriendlyByteBuf buf);
}
