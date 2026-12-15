package cn.nansai.mtrfreight.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

public final class ScreenUtil {
    private ScreenUtil() {
    }

    public static void panel(GuiGraphics graphics, int left, int top, int width, int height) {
        graphics.fill(left - 1, top - 1, left + width + 1, top + height + 1, 0xFF373737);
        graphics.fill(left, top, left + width, top + height, 0xFFC6C6C6);
    }

    public static void slots(GuiGraphics graphics, AbstractContainerMenu menu, int left, int top) {
        for (Slot slot : menu.slots) {
            final int x = left + slot.x;
            final int y = top + slot.y;
            graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF8B8B8B);
            graphics.fill(x, y, x + 16, y + 16, 0xFF373737);
        }
    }
}
