package cn.nansai.mtrfreight.client;

import cn.nansai.mtrfreight.util.ComponentCompat;

import cn.nansai.mtrfreight.fare.FreightPricing;
import cn.nansai.mtrfreight.network.FreightNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.CheckboxWidgetExtension;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Client-only cache for route flags and the currently open route editor. */
public final class ClientFreightState {
    private static final Map<Long, Boolean> ROUTE_STATES = new ConcurrentHashMap<>();
    private static final Map<Long, Boolean> ROUTE_CUSTOM_PRICING = new ConcurrentHashMap<>();
    private static final Map<Long, FreightPricing.RoutePricing> ROUTE_PRICING = new ConcurrentHashMap<>();
    private static volatile CheckboxWidgetExtension activeCheckbox;
    private static volatile CheckboxWidgetExtension activePricingCheckbox;
    private static volatile ButtonWidgetExtension activePricingButton;
    private static volatile long activeRouteId;

    private ClientFreightState() {
    }

    public static boolean isFreightRoute(long routeId) {
        return ROUTE_STATES.getOrDefault(routeId, false);
    }

    public static boolean isCustomPricing(long routeId) {
        return ROUTE_CUSTOM_PRICING.getOrDefault(routeId, true);
    }

    public static FreightPricing.RoutePricing routePricing(long routeId) {
        return ROUTE_PRICING.getOrDefault(routeId, FreightPricing.defaultPricing());
    }

    public static void applyRouteState(long routeId, boolean enabled, boolean customPricing,
                                       FreightPricing.RoutePricing pricing) {
        ROUTE_STATES.put(routeId, enabled);
        ROUTE_CUSTOM_PRICING.put(routeId, customPricing);
        ROUTE_PRICING.put(routeId, pricing);
        if (activeRouteId == routeId) {
            if (activeCheckbox != null) {
                activeCheckbox.setChecked(enabled);
            }
            if (activePricingCheckbox != null) {
                activePricingCheckbox.setChecked(customPricing);
            }
            if (activePricingButton != null) {
                activePricingButton.visible = customPricing;
            }
        }
    }

    public static void setActiveCheckboxes(long routeId, CheckboxWidgetExtension freightCheckbox,
                                           CheckboxWidgetExtension pricingCheckbox) {
        activeRouteId = routeId;
        activeCheckbox = freightCheckbox;
        activePricingCheckbox = pricingCheckbox;
        if (freightCheckbox != null) {
            freightCheckbox.setChecked(isFreightRoute(routeId));
        }
        if (pricingCheckbox != null) {
            pricingCheckbox.setChecked(isCustomPricing(routeId));
        }
    }

    public static void setActivePricingButton(long routeId, ButtonWidgetExtension button) {
        activePricingButton = button;
        if (button != null) {
            button.visible = isCustomPricing(routeId);
        }
    }

    public static void clearActiveCheckbox() {
        activeCheckbox = null;
        activePricingCheckbox = null;
        activePricingButton = null;
        activeRouteId = 0;
    }

    public static void clear() {
        ROUTE_STATES.clear();
        ROUTE_CUSTOM_PRICING.clear();
        ROUTE_PRICING.clear();
        clearActiveCheckbox();
    }

    public static void message(String key, String arg) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        final Component component = arg == null || arg.isEmpty()
                ? ComponentCompat.translatable(key)
                : ComponentCompat.translatable(key, arg);
        minecraft.player.displayClientMessage(component, false);
    }
}
