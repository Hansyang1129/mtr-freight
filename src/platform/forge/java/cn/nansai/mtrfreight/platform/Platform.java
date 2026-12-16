package cn.nansai.mtrfreight.platform;

import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.MtrFreightClient;
import cn.nansai.mtrfreight.command.MtrFreightCommands;
import cn.nansai.mtrfreight.forge.ForgeClientHooks;
import cn.nansai.mtrfreight.mtr.ServerCompat;
import io.netty.buffer.Unpooled;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.core.Registry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
//#if MC_VERSION < 12004
import net.minecraftforge.network.NetworkHooks;
//#endif
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;
//#if MC_VERSION >= 12004
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;
//#else
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
//#endif
import net.minecraftforge.registries.DeferredRegister;

import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Supplier;

/** Forge implementation of loader-specific registration, networking and events. */
public final class Platform {
    private static DeferredRegister<Block> blocks;
    private static DeferredRegister<Item> items;
    private static DeferredRegister<BlockEntityType<?>> blockEntities;
    private static DeferredRegister<MenuType<?>> menus;
//#if MC_VERSION >= 12000
    private static DeferredRegister<CreativeModeTab> creativeTabs;
//#endif
    private static boolean initialized;
    private static ClientPayloadHandler clientHandler;
    private static MinecraftServer currentServer;

//#if MC_VERSION >= 12004
    private static SimpleChannel channel;
//#else
    private static SimpleChannel channel;
//#endif

    private Platform() {
    }

    @SuppressWarnings("unchecked")
    private static <T> DeferredRegister<T> createRegister(String registryName) {
        final ResourceKey<Registry<T>> key =
                (ResourceKey<Registry<T>>) (ResourceKey<?>) ResourceKey.createRegistryKey(
                        new ResourceLocation("minecraft", registryName));
        return DeferredRegister.create(key, MtrFreight.MOD_ID);
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        final IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        blocks = createRegister("block");
        items = createRegister("item");
        blockEntities = createRegister("block_entity_type");
        menus = createRegister("menu");
        blocks.register(modBus);
        items.register(modBus);
        blockEntities.register(modBus);
        menus.register(modBus);
//#if MC_VERSION >= 12000
        creativeTabs = createRegister("creative_mode_tab");
        creativeTabs.register(modBus);
//#endif
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ForgeClientHooks.init(modBus));
    }

    public static Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    public static void registerBlock(ResourceLocation id, Supplier<? extends Block> supplier) {
        blocks.register(id.getPath(), supplier);
    }

    public static void registerItem(ResourceLocation id, Supplier<? extends Item> supplier) {
        items.register(id.getPath(), supplier);
    }

    public static void registerBlockEntity(ResourceLocation id, Supplier<? extends BlockEntityType<?>> supplier) {
        blockEntities.register(id.getPath(), supplier);
    }

    public static void registerMenu(ResourceLocation id, Supplier<? extends MenuType<?>> supplier) {
        menus.register(id.getPath(), supplier);
    }

    public static void registerCreativeTab(ResourceLocation id, Supplier<? extends CreativeModeTab> supplier) {
//#if MC_VERSION >= 12000
        creativeTabs.register(id.getPath(), supplier);
//#endif
    }

    public static <T extends AbstractContainerMenu> MenuType<T> createMenuType(MenuFactory<T> factory) {
        return IForgeMenuType.create((windowId, inventory, buf) -> factory.create(windowId, inventory, buf));
    }

    public static void openMenu(ServerPlayer player, FreightMenuProvider provider) {
//#if MC_VERSION >= 12004
        player.openMenu(provider, buf -> provider.writeOpeningData(player, buf));
//#elseif MC_VERSION >= 11902
        NetworkHooks.openScreen(player, provider, buf -> provider.writeOpeningData(player, buf));
//#else
        NetworkHooks.openGui(player, provider, buf -> provider.writeOpeningData(player, buf));
//#endif
    }

    public static void registerServerReceiver(ResourceLocation channelId, ServerPayloadHandler handler) {
//#if MC_VERSION >= 12004
        channel = ChannelBuilder.named(channelId)
                .networkProtocolVersion(1)
                .acceptedVersions(Channel.VersionTest.exact(1))
                .simpleChannel();
        channel.messageBuilder(C2SMessage.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SMessage::encode)
                .decoder(C2SMessage::decode)
                .consumerMainThread((message, context) -> handleServer(message, context, handler))
                .add();
        channel.messageBuilder(S2CMessage.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CMessage::encode)
                .decoder(S2CMessage::decode)
                .consumerMainThread(Platform::handleClient)
                .add();
//#else
        channel = NetworkRegistry.newSimpleChannel(channelId, () -> "1", "1"::equals, "1"::equals);
        channel.registerMessage(0, C2SMessage.class, C2SMessage::encode, C2SMessage::decode,
                (message, contextSupplier) -> {
                    final NetworkEvent.Context context = contextSupplier.get();
                    context.enqueueWork(() -> {
                        final ServerPlayer sender = context.getSender();
                        if (sender != null) {
                            final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(message.data));
                            try {
                                handler.handle(ServerCompat.level(sender).getServer(), sender, buf);
                            } finally {
                                buf.release();
                            }
                        }
                    });
                    context.setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        channel.registerMessage(1, S2CMessage.class, S2CMessage::encode, S2CMessage::decode,
                (message, contextSupplier) -> {
                    final NetworkEvent.Context context = contextSupplier.get();
                    context.enqueueWork(() -> {
                        final ClientPayloadHandler current = clientHandler;
                        if (current != null) {
                            final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(message.data));
                            try {
                                current.handle(buf);
                            } finally {
                                buf.release();
                            }
                        }
                    });
                    context.setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
//#endif
    }

//#if MC_VERSION >= 12004
    private static void handleServer(C2SMessage message, CustomPayloadEvent.Context context,
                                     ServerPayloadHandler handler) {
        final ServerPlayer sender = context.getSender();
        if (sender != null) {
            final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(message.data));
            try {
                handler.handle(ServerCompat.level(sender).getServer(), sender, buf);
            } finally {
                buf.release();
            }
        }
        context.setPacketHandled(true);
    }

    private static void handleClient(S2CMessage message, CustomPayloadEvent.Context context) {
        final ClientPayloadHandler current = clientHandler;
        if (current != null) {
            final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(message.data));
            try {
                current.handle(buf);
            } finally {
                buf.release();
            }
        }
        context.setPacketHandled(true);
    }
//#endif

    public static void registerClientReceiver(ResourceLocation channelId, ClientPayloadHandler handler) {
        clientHandler = handler;
    }

    private static byte[] takeBytes(FriendlyByteBuf buf) {
        final byte[] data = new byte[buf.readableBytes()];
        buf.getBytes(buf.readerIndex(), data);
        buf.release();
        return data;
    }

    public static void sendToPlayer(ServerPlayer player, ResourceLocation channelId, FriendlyByteBuf buf) {
        final S2CMessage message = new S2CMessage(takeBytes(buf));
//#if MC_VERSION >= 12004
        channel.send(message, PacketDistributor.PLAYER.with(player));
//#else
        channel.send(PacketDistributor.PLAYER.with(() -> player), message);
//#endif
    }

    public static void sendToServer(ResourceLocation channelId, FriendlyByteBuf buf) {
        final C2SMessage message = new C2SMessage(takeBytes(buf));
//#if MC_VERSION >= 12004
        channel.send(message, PacketDistributor.SERVER.noArg());
//#else
        channel.sendToServer(message);
//#endif
    }

    public static void registerCommandHandler() {
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) ->
                MtrFreightCommands.register(event.getDispatcher()));
    }

    public static void registerCommonEvents() {
        MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            currentServer = event.getServer();
            MtrFreight.onServerStarted(event.getServer());
        });
        MinecraftForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            MtrFreight.onServerStopping(event.getServer());
            currentServer = null;
        });
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END && currentServer != null) {
                MtrFreight.onServerTick(currentServer);
            }
        });
    }

    public static void registerClientEvents() {
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T extends AbstractContainerMenu> void registerScreen(MenuType<T> type, ScreenFactory<T> factory) {
        MenuScreens.register(type, (MenuScreens.ScreenConstructor) (menu, inventory, title) ->
                factory.create((T) menu, inventory, title));
    }

    public static final class C2SMessage {
        private final byte[] data;

        private C2SMessage(byte[] data) {
            this.data = data;
        }

        public static void encode(C2SMessage message, FriendlyByteBuf buf) {
            buf.writeByteArray(message.data);
        }

        public static C2SMessage decode(FriendlyByteBuf buf) {
            return new C2SMessage(buf.readByteArray());
        }
    }

    public static final class S2CMessage {
        private final byte[] data;

        private S2CMessage(byte[] data) {
            this.data = data;
        }

        public static void encode(S2CMessage message, FriendlyByteBuf buf) {
            buf.writeByteArray(message.data);
        }

        public static S2CMessage decode(FriendlyByteBuf buf) {
            return new S2CMessage(buf.readByteArray());
        }
    }
}
