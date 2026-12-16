package cn.nansai.mtrfreight;

import cn.nansai.mtrfreight.client.ClientFreightNetwork;
import cn.nansai.mtrfreight.client.ClientFreightState;
import cn.nansai.mtrfreight.client.screen.FreightContainerScreen;
import cn.nansai.mtrfreight.client.screen.PackingTableScreen;
import cn.nansai.mtrfreight.platform.Platform;
import cn.nansai.mtrfreight.registry.ModMenus;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public final class MtrFreightClient {
    private static boolean cargoChordDown;
    private static boolean initialized;

    private MtrFreightClient() {
    }

    public static void initClient() {
        if (initialized) {
            return;
        }
        initialized = true;
        ClientFreightNetwork.registerClient();
        Platform.registerScreen(ModMenus.FREIGHT_CONTAINER.get(), FreightContainerScreen::new);
        Platform.registerScreen(ModMenus.PACKING_TABLE.get(), PackingTableScreen::new);
        Platform.registerClientEvents();
        MtrFreight.LOGGER.info("MTR Freight client initialized");
    }

    public static void onClientTick(Minecraft client) {
        if (client.player == null) {
            cargoChordDown = false;
            if (client.level == null) {
                ClientFreightState.clear();
            }
            return;
        }
        if (client.screen != null) {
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
    }
}
