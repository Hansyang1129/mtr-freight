package cn.nansai.mtrfreight.platform;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Handles a decoded C2S packet on the network thread. */
@FunctionalInterface
public interface ServerPayloadHandler {
    void handle(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf);
}
