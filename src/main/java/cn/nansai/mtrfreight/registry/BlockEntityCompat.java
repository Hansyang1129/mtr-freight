package cn.nansai.mtrfreight.registry;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.function.BiFunction;

/** Bridges BlockEntityType.Builder.of across the 1.18.2 private supplier type. */
public final class BlockEntityCompat {
    private BlockEntityCompat() {
    }

    @SuppressWarnings("unchecked")
    public static <T extends BlockEntity> BlockEntityType<T> create(
            BiFunction<BlockPos, BlockState, T> factory, Block... blocks) {
//#if MC_VERSION >= 11902
        return BlockEntityType.Builder.of(factory::apply, blocks).build(null);
//#else
        try {
            final Class<?> supplierClass = Class.forName(
                    "net.minecraft.world.level.block.entity.BlockEntityType$BlockEntitySupplier");
            final Object supplier = Proxy.newProxyInstance(supplierClass.getClassLoader(),
                    new Class<?>[]{supplierClass}, (proxy, method, args) -> {
                        if ("create".equals(method.getName()) && args != null && args.length == 2) {
                            return factory.apply((BlockPos) args[0], (BlockState) args[1]);
                        }
                        if ("toString".equals(method.getName())) {
                            return "mtr-freight block entity supplier";
                        }
                        if ("hashCode".equals(method.getName())) {
                            return System.identityHashCode(proxy);
                        }
                        if ("equals".equals(method.getName())) {
                            return proxy == args[0];
                        }
                        return null;
                    });
            final Method of = BlockEntityType.Builder.class.getMethod("of", supplierClass, Block[].class);
            final BlockEntityType.Builder<T> builder =
                    (BlockEntityType.Builder<T>) of.invoke(null, supplier, (Object) blocks);
            return builder.build(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to create block entity type", e);
        }
//#endif
    }
}
