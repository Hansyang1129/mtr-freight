package cn.nansai.mtrfreight.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppress the vanilla F (swap offhand) / C (save hotbar) keys while opening the cargo panel. */
@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @Inject(method = "click", at = @At("HEAD"), cancellable = true)
    private static void mtrfreight$cancelCargoChordKeys(InputConstants.Key key, CallbackInfo ci) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null) {
            return;
        }
        final long window = minecraft.getWindow().getWindow();
        final boolean control = InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL)
                || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_CONTROL);
        final boolean c = InputConstants.isKeyDown(window, GLFW.GLFW_KEY_C);
        final boolean f = InputConstants.isKeyDown(window, GLFW.GLFW_KEY_F);
        if (key.getValue() == GLFW.GLFW_KEY_F && (control || c)) {
            ci.cancel();
        } else if (key.getValue() == GLFW.GLFW_KEY_C && f) {
            ci.cancel();
        }
    }
}
