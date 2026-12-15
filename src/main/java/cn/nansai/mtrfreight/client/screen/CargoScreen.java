package cn.nansai.mtrfreight.client.screen;

import cn.nansai.mtrfreight.freight.CargoEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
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
        super(Component.translatable("gui.mtr-freight.cargo_title"));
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
        list.setLeftPos(width / 2 - LIST_WIDTH / 2);
        list.setRenderBackground(false);
        list.setRenderTopAndBottom(false);
        addRenderableWidget(list);
        addRenderableWidget(Button.builder(Component.translatable("gui.mtr-freight.close"),
                        button -> onClose())
                .bounds(width / 2 - 50, height - 32, 100, 20).build());
        for (CargoEntry entry : entries) {
            list.add(new CargoRow(entry));
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // MTRFares-style translucent gradient instead of the dirt/panorama backdrop.
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 10, 0xFFFFFF);
        graphics.drawCenteredString(font,
                Component.translatable("gui.mtr-freight.cargo.count", entries.size()),
                width / 2, 24, 0xA0A0A0);
        if (entries.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable("gui.mtr-freight.cargo.empty"),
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
            super(minecraft, width, CargoScreen.this.height, top, bottom, itemHeight);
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
            return x0 + width - 6;
        }
    }

    private final class CargoRow extends ObjectSelectionList.Entry<CargoRow> {
        private final CargoEntry entry;

        private CargoRow(CargoEntry entry) {
            this.entry = entry;
        }

        @Override
        public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean hovered, float delta) {
            graphics.fill(left - 2, top, left + width + 2, top + height - 2, hovered ? ROW_HOVER : ROW_IDLE);
            final String sender = entry.ownerName().isEmpty() ? "?" : entry.ownerName();
            final String route = (entry.originName().isEmpty() ? "?" : entry.originName())
                    + " -> " + (entry.destinationName().isEmpty() ? "?" : entry.destinationName());
            graphics.drawString(font, fit(Component.translatable("gui.mtr-freight.cargo.sender", sender).getString(), width - 8),
                    left + 4, top + 3, 0xFFFFFF, false);
            graphics.drawString(font, fit(route, width - 8), left + 4, top + 13, 0xA0A0A0, false);

            final String state = Component.translatable(
                    "gui.mtr-freight.cargo.state." + entry.state().toLowerCase(Locale.ROOT)).getString();
            String location;
            if ("IN_TRANSIT".equals(entry.state())) {
                location = Component.translatable("gui.mtr-freight.cargo.in_transit").getString();
            } else {
                location = entry.currentStationName().isEmpty()
                        ? Component.translatable("gui.mtr-freight.cargo.unknown_location").getString()
                        : Component.translatable("gui.mtr-freight.cargo.location", entry.currentStationName()).getString();
            }
            final String leg = entry.planSize() > 0
                    ? Component.translatable("gui.mtr-freight.cargo.leg",
                    Math.min(entry.segmentIndex() + 1, entry.planSize()), entry.planSize()).getString()
                    : "";
            final String fare = entry.farePaid() && entry.totalFareCents() > 0
                    ? Component.translatable("gui.mtr-freight.cargo.fare",
                    String.format("%.2f", entry.totalFareCents() / 100.0D)).getString()
                    : "";
            final String detail = (state + "  " + location + "  " + leg + "  " + fare).trim();
            graphics.drawString(font, fit(detail, width - 8), left + 4, top + 23, stateColor(entry.state()), false);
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
            return Component.literal(entry.ownerName() + " " + entry.originName() + " -> " + entry.destinationName());
        }
    }
}
