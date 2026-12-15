package cn.nansai.mtrfreight.mixin;

import cn.nansai.mtrfreight.util.ComponentCompat;

import cn.nansai.mtrfreight.client.ClientFreightNetwork;
import cn.nansai.mtrfreight.client.ClientFreightState;
import cn.nansai.mtrfreight.client.screen.FreightPricingScreen;
import cn.nansai.mtrfreight.fare.FreightPricing;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.mtr.core.data.Route;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.Text;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.CheckboxWidgetExtension;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mod.screen.EditRouteScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = EditRouteScreen.class, remap = false)
public abstract class EditRouteScreenMixin {
    @Unique
    private long mtrfreight$routeId;
    @Unique
    private String mtrfreight$routeName = "";
    @Unique
    private CheckboxWidgetExtension mtrfreight$freightCheckbox;
    @Unique
    private CheckboxWidgetExtension mtrfreight$pricingCheckbox;
    @Unique
    private ButtonWidgetExtension mtrfreight$pricingButton;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void mtrfreight$captureRoute(Route route, ScreenExtension previousScreen, CallbackInfo ci) {
        mtrfreight$routeId = route == null ? 0 : route.getId();
        mtrfreight$routeName = route == null ? "" : route.getName();
    }

    @Inject(method = "init2", at = @At("TAIL"), remap = false)
    private void mtrfreight$addFreightCheckbox(CallbackInfo ci) {
        if (mtrfreight$routeId == 0) {
            return;
        }
        final CheckboxWidgetExtension checkbox = new CheckboxWidgetExtension(20, 204, 160, 20, true,
                checked -> ClientFreightNetwork.toggleRoute(mtrfreight$routeId, checked));
        checkbox.setMessage2(Text.of(ComponentCompat.translatable("screen.mtr-freight.freight_route").getString()));
        ((ScreenExtension) (Object) this).addChild(new ClickableWidget(checkbox));
        mtrfreight$freightCheckbox = checkbox;

        final CheckboxWidgetExtension pricing = new CheckboxWidgetExtension(20, 224, 160, 20, true, checked -> {
            ClientFreightNetwork.setRoutePricing(mtrfreight$routeId, checked);
            if (mtrfreight$pricingButton != null) {
                mtrfreight$pricingButton.visible = checked;
            }
        });
        pricing.setMessage2(Text.of(ComponentCompat.translatable("screen.mtr-freight.custom_pricing").getString()));
        ((ScreenExtension) (Object) this).addChild(new ClickableWidget(pricing));
        mtrfreight$pricingCheckbox = pricing;

        final ButtonWidgetExtension pricingButton = new ButtonWidgetExtension(185, 224, 90, 20,
                ComponentCompat.translatable("screen.mtr-freight.freight_pricing_settings").getString(),
                button -> mtrfreight$openPricingScreen());
        ((ScreenExtension) (Object) this).addChild(new ClickableWidget(pricingButton));
        mtrfreight$pricingButton = pricingButton;

        ClientFreightState.setActiveCheckboxes(mtrfreight$routeId, checkbox, pricing);
        ClientFreightState.setActivePricingButton(mtrfreight$routeId, pricingButton);
        ClientFreightNetwork.queryRoute(mtrfreight$routeId);
    }

    @Unique
    private void mtrfreight$openPricingScreen() {
        final Minecraft minecraft = Minecraft.getInstance();
        final FreightPricing.RoutePricing pricing = ClientFreightState.routePricing(mtrfreight$routeId);
        minecraft.setScreen(new FreightPricingScreen(minecraft.screen, mtrfreight$routeId,
                mtrfreight$routeName, pricing));
    }

    @Inject(method = "saveData", at = @At("TAIL"), remap = false)
    private void mtrfreight$clearActiveCheckbox(CallbackInfo ci) {
        ClientFreightState.clearActiveCheckbox();
    }
}
