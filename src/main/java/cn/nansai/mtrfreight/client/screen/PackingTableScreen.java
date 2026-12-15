package cn.nansai.mtrfreight.client.screen;

import cn.nansai.mtrfreight.util.ComponentCompat;

import cn.nansai.mtrfreight.client.ClientFreightNetwork;
import cn.nansai.mtrfreight.client.ClientFreightState;
import cn.nansai.mtrfreight.freight.FreightPlanner;
import cn.nansai.mtrfreight.freight.PlanSegment;
import cn.nansai.mtrfreight.menu.PackingTableMenu;
import net.minecraft.client.Minecraft;
//#if MC_VERSION >= 12000
import net.minecraft.client.gui.GuiGraphics;
//#else
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

public class PackingTableScreen extends AbstractContainerScreen<PackingTableMenu> {
    private static PackingTableScreen ACTIVE;

    private FreightPlanner.Catalog catalog;
    private int balance = -1;
    private String currency = "";
    private long selectedDestinationId;
    private String selectedDestinationName = "";
    private FreightPlanner.PlanQuote selectedPlan;
    private Button chooseButton;
    private Button packButton;
    private Button unpackButton;
    private boolean openDestinationWhenCatalogArrives;
    private int lastInputCount = -1;

    public PackingTableScreen(PackingTableMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 210;
        this.imageHeight = 200;
        this.inventoryLabelY = 100;
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        ACTIVE = this;
        chooseButton = addRenderableWidget(ScreenUtil.button(leftPos + 116, topPos + 17, 86, 20,
                ComponentCompat.translatable("gui.mtr-freight.choose_destination"), button -> openDestination()));
        packButton = addRenderableWidget(ScreenUtil.button(leftPos + 116, topPos + 41, 86, 20,
                ComponentCompat.translatable("gui.mtr-freight.pack"), button -> pack()));
        unpackButton = addRenderableWidget(ScreenUtil.button(leftPos + 116, topPos + 65, 86, 20,
                ComponentCompat.translatable("gui.mtr-freight.unpack"), button -> unpack()));
        addRenderableWidget(ScreenUtil.button(leftPos + 116, topPos + 89, 86, 20,
                ComponentCompat.translatable("gui.mtr-freight.refresh"), button -> requestCatalog()));
        requestCatalog();
        updateButtons();
    }

    private void requestCatalog() {
        ClientFreightNetwork.requestCatalog(menu.getPos());
    }

    private void openDestination() {
        // Always fetch a fresh catalog so the displayed fares use the current
        // item-count multiplier instead of the multiplier at screen open time.
        openDestinationWhenCatalogArrives = true;
        requestCatalog();
    }

    private void openDestinationNow() {
        if (catalog != null) {
            Minecraft.getInstance().setScreen(new DestinationScreen(this, catalog.entries(), currency));
        }
    }

    void onDestinationSelected(long stationId, String stationName) {
        selectedDestinationId = stationId;
        selectedDestinationName = stationName;
        selectedPlan = null;
        ClientFreightNetwork.requestPlans(menu.getPos(), stationId);
        updateButtons();
    }

    void onPlanSelected(FreightPlanner.PlanQuote plan) {
        selectedPlan = plan;
        updateButtons();
    }

    private void pack() {
        if (selectedPlan != null) {
            ClientFreightNetwork.pack(menu.getPos(), selectedDestinationId, selectedPlan.planId());
        }
    }

    private void unpack() {
        ClientFreightNetwork.unpack(menu.getPos());
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        final int inputCount = inputCount();
        if (lastInputCount >= 0 && inputCount != lastInputCount) {
            // The quantity multiplier changed, so any selected quote is stale.
            selectedPlan = null;
            requestCatalog();
        }
        lastInputCount = inputCount;
        updateButtons();
    }

    private int inputCount() {
        int count = 0;
        for (int i = 0; i < 9 && i < menu.slots.size(); i++) {
            count += menu.slots.get(i).getItem().getCount();
        }
        return count;
    }

    private void updateButtons() {
        if (chooseButton != null) {
            chooseButton.active = catalog != null;
        }
        if (packButton != null) {
            packButton.active = selectedPlan != null && !menu.slots.get(9).hasItem();
        }
        if (unpackButton != null) {
            unpackButton.active = menu.slots.get(10).hasItem();
        }
    }

    @Override
//#if MC_VERSION >= 12000
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
//#else
    protected void renderBg(PoseStack graphics, float partialTick, int mouseX, int mouseY) {
//#endif
        ScreenUtil.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        ScreenUtil.slots(graphics, menu, leftPos, topPos);
    }

    @Override
//#if MC_VERSION >= 12000
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
//#else
    protected void renderLabels(PoseStack graphics, int mouseX, int mouseY) {
//#endif
        GuiCompat.drawString(graphics, font, title, 8, 6, 0x404040, false);
        GuiCompat.drawString(graphics, font, playerInventoryTitle, 8, inventoryLabelY, 0x404040, false);
    }

    @Override
//#if MC_VERSION >= 12000
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
//#else
    public void render(PoseStack graphics, int mouseX, int mouseY, float partialTick) {
//#endif
        GuiCompat.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        final int x = leftPos + 8;
        int y = topPos + 70;
        final String destination = selectedDestinationName.isEmpty()
                ? ComponentCompat.translatable("gui.mtr-freight.no_destination").getString()
                : selectedDestinationName;
        GuiCompat.drawString(graphics, font,
                fit(ComponentCompat.translatable("gui.mtr-freight.destination", destination).getString()),
                x, y, 0x404040, false);
        y += 9;
        if (selectedPlan == null) {
            GuiCompat.drawString(graphics, font,
                    fit(ComponentCompat.translatable("gui.mtr-freight.no_plan").getString()), x, y, 0x808080, false);
        } else {
            final String fare = selectedPlan.fareKnown()
                    ? String.format("%.2f %s", selectedPlan.totalFareCents() / 100.0D, currency)
                    : ComponentCompat.translatable("gui.mtr-freight.fare_unknown").getString();
            GuiCompat.drawString(graphics, font,
                    fit(ComponentCompat.translatable("gui.mtr-freight.plan_summary",
                            selectedPlan.segments().size(), fare).getString()),
                    x, y, 0x404040, false);
        }
        y += 9;
        final String balanceText = balance < 0
                ? ComponentCompat.translatable("gui.mtr-freight.fares_missing").getString()
                : String.format("%.2f %s", balance / 100.0D, currency);
        GuiCompat.drawString(graphics, font,
                fit(ComponentCompat.translatable("gui.mtr-freight.balance", balanceText).getString()),
                x, y, 0x404040, false);
        renderTooltip(graphics, mouseX, mouseY);
    }

    /** Keeps the left information column clear of the buttons on the right. */
    private String fit(String text) {
        return font.width(text) <= 100 ? text : font.plainSubstrByWidth(text, 96) + "...";
    }

    @Override
    public void onClose() {
        if (ACTIVE == this) {
            ACTIVE = null;
        }
        super.onClose();
    }

    public static void handleCatalog(BlockPos pos, FreightPlanner.Catalog catalog, int balance, String currency) {
        if (ACTIVE != null && Minecraft.getInstance().screen == ACTIVE && ACTIVE.menu.getPos().equals(pos)) {
            ACTIVE.catalog = catalog;
            ACTIVE.balance = balance;
            ACTIVE.currency = currency == null ? "" : currency;
            if (ACTIVE.openDestinationWhenCatalogArrives) {
                ACTIVE.openDestinationWhenCatalogArrives = false;
                ACTIVE.openDestinationNow();
                return;
            }
            ACTIVE.updateButtons();
        }
    }

    public static void handlePlans(BlockPos pos, long destinationId, String destinationName, List<FreightPlanner.PlanQuote> plans) {
        if (ACTIVE != null && Minecraft.getInstance().screen == ACTIVE && ACTIVE.menu.getPos().equals(pos)) {
            ACTIVE.selectedDestinationId = destinationId;
            ACTIVE.selectedDestinationName = destinationName;
            Minecraft.getInstance().setScreen(new PlanScreen(ACTIVE, destinationName, plans));
        }
    }

    public static void handleResult(boolean success, String key, String arg) {
        ClientFreightState.message(key, arg);
        if (ACTIVE != null && Minecraft.getInstance().screen == ACTIVE) {
            if (success) {
                ACTIVE.selectedPlan = null;
                ACTIVE.requestCatalog();
            }
            ACTIVE.updateButtons();
        }
    }

    static String segmentSummary(List<PlanSegment> segments) {
        final StringBuilder builder = new StringBuilder();
        for (int i = 0; i < segments.size(); i++) {
            final PlanSegment segment = segments.get(i);
            if (i > 0) {
                builder.append(" -> ");
            }
            builder.append(segment.routeName).append(' ').append(segment.boardName)
                    .append(" -> ").append(segment.alightName);
        }
        return builder.toString();
    }
}
