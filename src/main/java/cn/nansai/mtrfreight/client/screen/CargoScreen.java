package cn.nansai.mtrfreight.client.screen;

import cn.nansai.mtrfreight.util.ComponentCompat;

import cn.nansai.mtrfreight.freight.CargoEntry;
import net.minecraft.client.Minecraft;
//#if MC_VERSION >= 12000
import net.minecraft.client.gui.GuiGraphics;
//#else
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

/** Read-only status panel opened by /mtrcargo or the Ctrl+F chord. */
public class CargoScreen extends Screen {
    private static final int ROW_IDLE = 0x33000000;
    private static final int ROW_HOVER = 0x44FFFFFF;
    private static final int LIST_WIDTH = 380;
    private static final int ROW_WIDTH = 360;

    private final List<CargoEntry> entries;
    private CargoList list;

    public CargoScreen(List<CargoEntry> entries) {
        super(ComponentCompat.translatable("gui.mtr-freight.cargo_title"));
        this.entries = entries;
    }

    public static void open(List<CargoEntry> entries) {
        Minecraft.getInstance().setScreen(new CargoScreen(entries));
    }

    @Override
    protected void init() {
        final int listTop = 44;
        final int listBottom = Math.max(listTop + 44, height - 40);
        list = new CargoList(minecraft, LIST_WIDTH, listTop, listBottom, 34);
//#if MC_VERSION >= 12004
        list.setX(width / 2 - LIST_WIDTH / 2);
//#else
        list.setLeftPos(width / 2 - LIST_WIDTH / 2);
//#endif
        list.setRenderBackground(false);
//#if MC_VERSION < 12004
        list.setRenderTopAndBottom(false);
//#endif
        addRenderableWidget(list);
        addRenderableWidget(ScreenUtil.button(width / 2 - 50, height - 32, 100, 20,
                ComponentCompat.translatable("gui.mtr-freight.close"), button -> onClose()));
        for (CargoEntry entry : entries) {
            list.add(new CargoRow(entry));
        }
    }

    @Override
//#if MC_VERSION >= 12000
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
//#else
    public void render(PoseStack graphics, int mouseX, int mouseY, float partialTick) {
//#endif
        // MTRFares-style translucent gradient instead of the dirt/panorama backdrop.
        GuiCompat.fillGradient(graphics, 0, 0, width, height, 0xC0101010, 0xD0101010);
        super.render(graphics, mouseX, mouseY, partialTick);
        GuiCompat.drawCenteredString(graphics, font, title, width / 2, 10, 0xFFFFFF);
        GuiCompat.drawCenteredString(graphics, font,
                ComponentCompat.translatable("gui.mtr-freight.cargo.count", entries.size()),
                width / 2, 24, 0xA0A0A0);
        if (entries.isEmpty()) {
            GuiCompat.drawCenteredString(graphics, font, ComponentCompat.translatable("gui.mtr-freight.cargo.empty"),
                    width / 2, height / 2, 0x808080);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private String fit(String text, int width) {
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, width - 6) + "...";
    }

    private final class CargoList extends ObjectSelectionList<CargoRow> {
        CargoList(Minecraft minecraft, int width, int top, int bottom, int itemHeight) {
//#if MC_VERSION >= 12004
            super(minecraft, width, bottom - top, top, itemHeight);
//#else
            super(minecraft, width, CargoScreen.this.height, top, bottom, itemHeight);
//#endif
        }

        void add(CargoRow row) {
            addEntry(row);
        }

        @Override
        public int getRowWidth() {
            return ROW_WIDTH;
        }

        @Override
        protected int getScrollbarPosition() {
//#if MC_VERSION >= 12004
            return getX() + getWidth() - 6;
//#else
            return x0 + width - 6;
//#endif
        }
    }

    private final class CargoRow extends ObjectSelectionList.Entry<CargoRow> {
        private final CargoEntry entry;

        private CargoRow(CargoEntry entry) {
            this.entry = entry;
        }

        @Override
//#if MC_VERSION >= 12000
        public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean hovered, float delta) {
//#else
        public void render(PoseStack graphics, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean hovered, float delta) {
//#endif
            GuiCompat.fill(graphics, left - 2, top, left + width + 2, top + height - 2, hovered ? ROW_HOVER : ROW_IDLE);
            final String sender = entry.ownerName().isEmpty() ? "?" : entry.ownerName();
            final String route = (entry.originName().isEmpty() ? "?" : entry.originName())
                    + " -> " + (entry.destinationName().isEmpty() ? "?" : entry.destinationName());
            GuiCompat.drawString(graphics, font,
                    fit(ComponentCompat.translatable("gui.mtr-freight.cargo.sender", sender).getString(), width - 8),
                    left + 4, top + 3, 0xFFFFFF, false);
            GuiCompat.drawString(graphics, font, fit(route, width - 8), left + 4, top + 13, 0xA0A0A0, false);

            final String state = ComponentCompat.translatable(
                    "gui.mtr-freight.cargo.state." + entry.state().toLowerCase(Locale.ROOT)).getString();
            String location;
            if ("IN_TRANSIT".equals(entry.state())) {
                location = ComponentCompat.translatable("gui.mtr-freight.cargo.in_transit").getString();
            } else {
                location = entry.currentStationName().isEmpty()
                        ? ComponentCompat.translatable("gui.mtr-freight.cargo.unknown_location").getString()
                        : ComponentCompat.translatable("gui.mtr-freight.cargo.location", entry.currentStationName()).getString();
            }
            final String leg = entry.planSize() > 0
                    ? ComponentCompat.translatable("gui.mtr-freight.cargo.leg",
                    Math.min(entry.segmentIndex() + 1, entry.planSize()), entry.planSize()).getString()
                    : "";
            final String fare = entry.farePaid() && entry.totalFareCents() > 0
                    ? ComponentCompat.translatable("gui.mtr-freight.cargo.fare",
                    String.format("%.2f", entry.totalFareCents() / 100.0D)).getString()
                    : "";
            final String detail = (state + "  " + location + "  " + leg + "  " + fare).trim();
            GuiCompat.drawString(graphics, font, fit(detail, width - 8), left + 4, top + 23, stateColor(entry.state()), false);
        }

        private int stateColor(String state) {
            return switch (state) {
                case "IN_TRANSIT" -> 0x55FFFF;
                case "DELIVERED" -> 0x55FF55;
                default -> 0xFFFF55;
            };
        }

        @Override
        public Component getNarration() {
            return ComponentCompat.literal(entry.ownerName() + " " + entry.originName() + " -> " + entry.destinationName());
        }
    }
}
