package cn.nansai.mtrfreight.platform;

import net.minecraft.network.FriendlyByteBuf;

/** Handles a decoded S2C packet on the client network thread. */
@FunctionalInterface
public interface ClientPayloadHandler {
    void handle(FriendlyByteBuf buf);
}
