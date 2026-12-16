package cn.nansai.mtrfreight.platform;

import cn.nansai.mtrfreight.MtrFreight;
import cn.nansai.mtrfreight.MtrFreightClient;
import cn.nansai.mtrfreight.command.MtrFreightCommands;
import cn.nansai.mtrfreight.fabric.RegistryCompat;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
//#if MC_VERSION >= 11902
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
//#else
import net.fabricmc.fabric.api.command.v1.CommandRegistrationCallback;
//#endif
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.nio.file.Path;
import java.util.function.Supplier;

/** Fabric implementation of loader-specific registration, networking and events. */
public final class Platform {
    private Platform() {
    }

    public static void init() {
    }

    public static Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    public static void registerBlock(ResourceLocation id, Supplier<? extends Block> supplier) {
        RegistryCompat.registerBlock(id, supplier.get());
    }

    public static void registerItem(ResourceLocation id, Supplier<? extends Item> supplier) {
        RegistryCompat.registerItem(id, supplier.get());
    }

    public static void registerBlockEntity(ResourceLocation id, Supplier<? extends BlockEntityType<?>> supplier) {
        RegistryCompat.registerBlockEntity(id, supplier.get());
    }

    public static void registerMenu(ResourceLocation id, Supplier<? extends MenuType<?>> supplier) {
        RegistryCompat.registerMenu(id, supplier.get());
    }

    public static <T extends AbstractContainerMenu> MenuType<T> createMenuType(MenuFactory<T> factory) {
        return new ExtendedScreenHandlerType<T>((syncId, inventory, buf) -> factory.create(syncId, inventory, buf));
    }

    public static void openMenu(ServerPlayer player, FreightMenuProvider provider) {
        player.openMenu(new ExtendedScreenHandlerFactory() {
            @Override
            public Component getDisplayName() {
                return provider.getDisplayName();
            }

            @Override
            public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player p) {
                return provider.createMenu(syncId, inventory, p);
            }

            @Override
            public void writeScreenOpeningData(ServerPlayer p, FriendlyByteBuf buf) {
                provider.writeOpeningData(p, buf);
            }
        });
    }

    public static void registerServerReceiver(ResourceLocation channel, ServerPayloadHandler handler) {
        ServerPlayNetworking.registerGlobalReceiver(channel,
                (server, player, networkHandler, buf, responseSender) -> handler.handle(server, player, buf));
    }

    public static void registerClientReceiver(ResourceLocation channel, ClientPayloadHandler handler) {
        ClientPlayNetworking.registerGlobalReceiver(channel,
                (client, networkHandler, buf, responseSender) -> handler.handle(buf));
    }

    public static void sendToPlayer(ServerPlayer player, ResourceLocation channel, FriendlyByteBuf buf) {
        ServerPlayNetworking.send(player, channel, buf);
    }

    public static void sendToServer(ResourceLocation channel, FriendlyByteBuf buf) {
        ClientPlayNetworking.send(channel, buf);
    }

    public static void registerCommandHandler() {
//#if MC_VERSION >= 11902
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                MtrFreightCommands.register(dispatcher));
//#else
        CommandRegistrationCallback.EVENT.register((dispatcher, dedicated) ->
                MtrFreightCommands.register(dispatcher));
//#endif
    }

    public static void registerCommonEvents() {
        ServerLifecycleEvents.SERVER_STARTED.register(MtrFreight::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(MtrFreight::onServerStopping);
        ServerTickEvents.END_SERVER_TICK.register(MtrFreight::onServerTick);
    }

    public static void registerClientEvents() {
        ClientTickEvents.END_CLIENT_TICK.register(MtrFreightClient::onClientTick);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T extends AbstractContainerMenu> void registerScreen(MenuType<T> type, ScreenFactory<T> factory) {
        MenuScreens.register(type, (MenuScreens.ScreenConstructor) (menu, inventory, title) ->
                factory.create((T) menu, inventory, title));
    }
}
