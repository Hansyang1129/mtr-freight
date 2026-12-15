package cn.nansai.mtrfreight.util;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
//#if MC_VERSION < 11900
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
//#endif

/** Hides the 1.19 static Component.translatable/literal factories. */
public final class ComponentCompat {
    private ComponentCompat() {
    }

    public static MutableComponent translatable(String key, Object... args) {
//#if MC_VERSION >= 11900
        return Component.translatable(key, args);
//#else
        return args.length == 0 ? new TranslatableComponent(key) : new TranslatableComponent(key, args);
//#endif
    }

    public static MutableComponent literal(String text) {
//#if MC_VERSION >= 11900
        return Component.literal(text);
//#else
        return new TextComponent(text);
//#endif
    }
}
