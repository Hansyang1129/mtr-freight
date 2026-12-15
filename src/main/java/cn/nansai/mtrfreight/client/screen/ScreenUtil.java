package cn.nansai.mtrfreight.client.screen;

import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

public final class ScreenUtil {
    private ScreenUtil() {
    }

    public static void panel(Object graphics, int left, int top, int width, int height) {
        GuiCompat.fill(graphics, left - 1, top - 1, left + width + 1, top + height + 1, 0xFF373737);
        GuiCompat.fill(graphics, left, top, left + width, top + height, 0xFFC6C6C6);
    }

    public static void slots(Object graphics, AbstractContainerMenu menu, int left, int top) {
        for (Slot slot : menu.slots) {
            final int x = left + slot.x;
            final int y = top + slot.y;
            GuiCompat.fill(graphics, x - 1, y - 1, x + 17, y + 17, 0xFF8B8B8B);
            GuiCompat.fill(graphics, x, y, x + 16, y + 16, 0xFF373737);
        }
    }

    public static Button button(int x, int y, int width, int height, Component message, Button.OnPress onPress) {
//#if MC_VERSION >= 11904
        return Button.builder(message, onPress).bounds(x, y, width, height).build();
//#else
        return new Button(x, y, width, height, message, onPress);
//#endif
    }
}
