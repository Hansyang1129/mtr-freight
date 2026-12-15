package cn.nansai.mtrfreight.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
//#if MC_VERSION >= 12000
import net.minecraft.client.gui.GuiGraphics;
//#else
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiComponent;
//#endif

/** Version-neutral wrappers for the 1.18.2-1.20.4 GUI rendering APIs. */
public final class GuiCompat {
    private GuiCompat() {
    }

    public static void fill(Object graphics, int x1, int y1, int x2, int y2, int color) {
//#if MC_VERSION >= 12000
        ((GuiGraphics) graphics).fill(x1, y1, x2, y2, color);
//#else
        GuiComponent.fill((PoseStack) graphics, x1, y1, x2, y2, color);
//#endif
    }

    public static void fillGradient(Object graphics, int x1, int y1, int x2, int y2, int colorTop, int colorBottom) {
//#if MC_VERSION >= 12000
        ((GuiGraphics) graphics).fillGradient(x1, y1, x2, y2, colorTop, colorBottom);
//#else
        // GuiComponent.fillGradient is protected on 1.19.x; draw a few opaque strips instead.
        final PoseStack pose = (PoseStack) graphics;
        final int height = y2 - y1;
        if (height <= 0) {
            return;
        }
        final int bands = Math.min(32, Math.max(1, height));
        for (int i = 0; i < bands; i++) {
            final int top = y1 + height * i / bands;
            final int bottom = y1 + height * (i + 1) / bands;
            final float t = bands == 1 ? 0.0F : (float) i / (float) (bands - 1);
            GuiComponent.fill(pose, x1, top, x2, bottom, lerpColor(colorTop, colorBottom, t));
        }
//#endif
    }

//#if MC_VERSION < 12000
    private static int lerpColor(int from, int to, float t) {
        final int a = (int) ((from >>> 24) + (((to >>> 24) - (from >>> 24)) * t));
        final int r = (int) (((from >> 16) & 0xFF) + ((((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * t));
        final int g = (int) (((from >> 8) & 0xFF) + ((((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * t));
        final int b = (int) ((from & 0xFF) + (((to & 0xFF) - (from & 0xFF)) * t));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
//#endif

    public static void drawString(Object graphics, Font font, String text, int x, int y, int color, boolean shadow) {
//#if MC_VERSION >= 12000
        ((GuiGraphics) graphics).drawString(font, text, x, y, color, shadow);
//#else
        if (shadow) {
            font.drawShadow((PoseStack) graphics, text, x, y, color);
        } else {
            font.draw((PoseStack) graphics, text, x, y, color);
        }
//#endif
    }

    public static void drawString(Object graphics, Font font, Component text, int x, int y, int color, boolean shadow) {
//#if MC_VERSION >= 12000
        ((GuiGraphics) graphics).drawString(font, text, x, y, color, shadow);
//#else
        if (shadow) {
            font.drawShadow((PoseStack) graphics, text, x, y, color);
        } else {
            font.draw((PoseStack) graphics, text, x, y, color);
        }
//#endif
    }

    public static void drawCenteredString(Object graphics, Font font, String text, int centerX, int y, int color) {
//#if MC_VERSION >= 12000
        ((GuiGraphics) graphics).drawCenteredString(font, text, centerX, y, color);
//#else
        font.drawShadow((PoseStack) graphics, text, centerX - font.width(text) / 2, y, color);
//#endif
    }

    public static void drawCenteredString(Object graphics, Font font, Component text, int centerX, int y, int color) {
//#if MC_VERSION >= 12000
        ((GuiGraphics) graphics).drawCenteredString(font, text, centerX, y, color);
//#else
        final String value = text.getString();
        font.drawShadow((PoseStack) graphics, value, centerX - font.width(value) / 2, y, color);
//#endif
    }

    public static void renderBackground(Screen screen, Object graphics, int mouseX, int mouseY, float partialTick) {
//#if MC_VERSION >= 12002
        screen.renderBackground((GuiGraphics) graphics, mouseX, mouseY, partialTick);
//#elseif MC_VERSION >= 12000
        screen.renderBackground((GuiGraphics) graphics);
//#else
        screen.renderBackground((PoseStack) graphics);
//#endif
    }
}
