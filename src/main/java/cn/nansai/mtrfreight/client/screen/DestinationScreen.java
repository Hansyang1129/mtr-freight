package cn.nansai.mtrfreight.client.screen;

import cn.nansai.mtrfreight.freight.FreightPlanner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public class DestinationScreen extends Screen {
    private final PackingTableScreen parent;
    private final List<FreightPlanner.CatalogEntry> all;
    private final String currency;
    private EditBox search;
    private StationList list;
    private String filter = "";

    public DestinationScreen(PackingTableScreen parent, List<FreightPlanner.CatalogEntry> all, String currency) {
        super(Component.translatable("gui.mtr-freight.destination_title"));
        this.parent = parent;
        this.all = all;
        this.currency = currency == null ? "" : currency;
    }

    @Override
    protected void init() {
        search = new EditBox(font, width / 2 - 150, 28, 300, 20, Component.translatable("gui.mtr-freight.search"));
        search.setResponder(value -> {
            filter = value == null ? "" : value;
            rebuild();
        });
        addRenderableWidget(search);
        final int listTop = 56;
        final int listBottom = Math.max(listTop + 44, height - 40);
        list = new StationList(minecraft, 300, listTop, listBottom, 22);
        list.setLeftPos(width / 2 - 150);
        addRenderableWidget(list);
        addRenderableWidget(Button.builder(Component.translatable("gui.mtr-freight.close"), button -> onClose())
                .bounds(width / 2 - 50, height - 32, 100, 20).build());
        rebuild();
    }

    private void rebuild() {
        if (list == null) {
            return;
        }
        list.clear();
        final String needle = filter.trim().toLowerCase();
        for (FreightPlanner.CatalogEntry entry : all) {
            if (needle.isEmpty() || entry.name().toLowerCase().contains(needle)) {
                list.add(new StationRow(entry));
            }
        }
    }

    private void select(FreightPlanner.CatalogEntry entry) {
        parent.onDestinationSelected(entry.stationId(), entry.name());
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 10, 0xFFFFFF);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private String statusText(FreightPlanner.CatalogEntry entry) {
        return switch (entry.status()) {
            case DIRECT -> Component.translatable("gui.mtr-freight.status.direct").getString();
            case TRANSFER -> Component.translatable("gui.mtr-freight.status.transfer", entry.transfers()).getString();
            case NO_CONTAINER -> Component.translatable("gui.mtr-freight.status.no_container").getString();
            case NO_FREIGHT_ROUTE -> Component.translatable("gui.mtr-freight.status.no_freight_route").getString();
            case UNREACHABLE -> Component.translatable("gui.mtr-freight.status.unreachable").getString();
            case SELF -> Component.translatable("gui.mtr-freight.status.self").getString();
        };
    }

    private String fareText(FreightPlanner.CatalogEntry entry) {
        if (!entry.selectable()) {
            return statusText(entry);
        }
        if (!entry.fareKnown()) {
            return statusText(entry) + " - " + Component.translatable("gui.mtr-freight.fare_unknown").getString();
        }
        return statusText(entry) + " - " + String.format("%.2f %s", entry.minFareCents() / 100.0D, currency);
    }

    private final class StationList extends ObjectSelectionList<StationRow> {
        StationList(Minecraft minecraft, int width, int top, int bottom, int itemHeight) {
            super(minecraft, width, DestinationScreen.this.height, top, bottom, itemHeight);
        }

        void clear() {
            clearEntries();
        }

        void add(StationRow entry) {
            addEntry(entry);
        }

        @Override
        public int getRowWidth() {
            return 280;
        }

        @Override
        protected int getScrollbarPosition() {
            return x0 + width - 6;
        }
    }

    private final class StationRow extends ObjectSelectionList.Entry<StationRow> {
        private final FreightPlanner.CatalogEntry entry;

        private StationRow(FreightPlanner.CatalogEntry entry) {
            this.entry = entry;
        }

        @Override
        public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                           int mouseX, int mouseY, boolean hovered, float delta) {
            if (hovered || entry.selectable()) {
                graphics.fill(left, top, left + width, top + height, entry.selectable() ? 0x30FFFFFF : 0x20000000);
            }
            final int color = entry.selectable() ? 0xFFFFFF : 0x808080;
            graphics.drawString(font, entry.name(), left + 4, top + 7, color, false);
            final String fare = fareText(entry);
            graphics.drawString(font, fare, left + width - font.width(fare) - 4, top + 7, color, false);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == 0 && entry.selectable()) {
                select(entry);
                return true;
            }
            return false;
        }

        @Override
        public Component getNarration() {
            return Component.literal(entry.name());
        }
    }
}
