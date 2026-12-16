package cn.nansai.mtrfreight.registry;

import net.minecraft.resources.ResourceLocation;

import java.util.function.Supplier;

/**
 * Lazy registry entry shared by Fabric and Forge.
 *
 * <p>Fabric resolves it as soon as the platform registers the object during mod init.
 * Forge resolves it inside the registry event, because Forge block/block-item constructors
 * attach intrusive holders and therefore must not run during the mod constructor.</p>
 */
public final class RegistryEntry<T> implements Supplier<T> {
    private final ResourceLocation id;
    private final Supplier<T> factory;
    private volatile T value;

    public RegistryEntry(ResourceLocation id, Supplier<T> factory) {
        this.id = id;
        this.factory = factory;
    }

    public ResourceLocation id() {
        return id;
    }

    @Override
    public T get() {
        T current = value;
        if (current == null) {
            synchronized (this) {
                current = value;
                if (current == null) {
                    current = factory.get();
                    value = current;
                }
            }
        }
        return current;
    }
}
