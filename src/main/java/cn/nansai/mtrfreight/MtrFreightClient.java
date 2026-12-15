package cn.nansai.mtrfreight;

import cn.nansai.mtrfreight.client.ClientFreightNetwork;
import cn.nansai.mtrfreight.client.ClientFreightState;
import cn.nansai.mtrfreight.client.screen.FreightContainerScreen;
import cn.nansai.mtrfreight.client.screen.PackingTableScreen;
import cn.nansai.mtrfreight.registry.ModMenus;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.gui.screens.MenuScreens;
import org.lwjgl.glfw.GLFW;

public final class MtrFreightClient implements ClientModInitializer {
    private static boolean cargoChordDown;

    @Override
    public void onInitializeClient() {
        ClientFreightNetwork.registerClient();
        MenuScreens.register(ModMenus.FREIGHT_CONTAINER, FreightContainerScreen::new);
        MenuScreens.register(ModMenus.PACKING_TABLE, PackingTableScreen::new);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientFreightState.clear());
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.screen != null) {
                cargoChordDown = false;
                return;
            }
            final long window = client.getWindow().getWindow();
            final boolean control = InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL)
                    || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_CONTROL);
            final boolean c = InputConstants.isKeyDown(window, GLFW.GLFW_KEY_C);
            final boolean f = InputConstants.isKeyDown(window, GLFW.GLFW_KEY_F);
            final boolean down = f && (control || c);
            if (down && !cargoChordDown) {
                ClientFreightNetwork.requestCargo();
            }
            cargoChordDown = down;
        });
        MtrFreight.LOGGER.info("MTR Freight client initialized");
    }
}
