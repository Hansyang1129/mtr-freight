package cn.nansai.mtrfreight.client.screen;

import cn.nansai.mtrfreight.util.ComponentCompat;

import cn.nansai.mtrfreight.freight.FreightPlanner;
import net.minecraft.client.Minecraft;
//#if MC_VERSION >= 12000
import net.minecraft.client.gui.GuiGraphics;
//#else
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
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
        super(ComponentCompat.translatable("gui.mtr-freight.destination_title"));
        this.parent = parent;
        this.all = all;
        this.currency = currency == null ? "" : currency;
    }

    @Override
    protected void init() {
        search = new EditBox(font, width / 2 - 150, 28, 300, 20, ComponentCompat.translatable("gui.mtr-freight.search"));
        search.setResponder(value -> {
            filter = value == null ? "" : value;
            rebuild();
        });
        addRenderableWidget(search);
        final int listTop = 56;
        final int listBottom = Math.max(listTop + 44, height - 40);
        list = new StationList(minecraft, 300, listTop, listBottom, 22);
//#if MC_VERSION >= 12004
        list.setX(width / 2 - 150);
//#else
        list.setLeftPos(width / 2 - 150);
//#endif
        addRenderableWidget(list);
        addRenderableWidget(ScreenUtil.button(width / 2 - 50, height - 32, 100, 20,
                ComponentCompat.translatable("gui.mtr-freight.close"), button -> onClose()));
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
//#if MC_VERSION >= 12000
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
//#else
    public void render(PoseStack graphics, int mouseX, int mouseY, float partialTick) {
//#endif
        GuiCompat.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        GuiCompat.drawCenteredString(graphics, font, title, width / 2, 10, 0xFFFFFF);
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
            case DIRECT -> ComponentCompat.translatable("gui.mtr-freight.status.direct").getString();
            case TRANSFER -> ComponentCompat.translatable("gui.mtr-freight.status.transfer", entry.transfers()).getString();
            case NO_CONTAINER -> ComponentCompat.translatable("gui.mtr-freight.status.no_container").getString();
            case NO_FREIGHT_ROUTE -> ComponentCompat.translatable("gui.mtr-freight.status.no_freight_route").getString();
            case UNREACHABLE -> ComponentCompat.translatable("gui.mtr-freight.status.unreachable").getString();
            case SELF -> ComponentCompat.translatable("gui.mtr-freight.status.self").getString();
        };
    }

    private String fareText(FreightPlanner.CatalogEntry entry) {
        if (!entry.selectable()) {
            return statusText(entry);
        }
        if (!entry.fareKnown()) {
            return statusText(entry) + " - " + ComponentCompat.translatable("gui.mtr-freight.fare_unknown").getString();
        }
        return statusText(entry) + " - " + String.format("%.2f %s", entry.minFareCents() / 100.0D, currency);
    }

    private final class StationList extends ObjectSelectionList<StationRow> {
        StationList(Minecraft minecraft, int width, int top, int bottom, int itemHeight) {
//#if MC_VERSION >= 12004
            super(minecraft, width, bottom - top, top, itemHeight);
//#else
            super(minecraft, width, DestinationScreen.this.height, top, bottom, itemHeight);
//#endif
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
//#if MC_VERSION >= 12004
            return getX() + getWidth() - 6;
//#else
            return x0 + width - 6;
//#endif
        }
    }

    private final class StationRow extends ObjectSelectionList.Entry<StationRow> {
        private final FreightPlanner.CatalogEntry entry;

        private StationRow(FreightPlanner.CatalogEntry entry) {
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
            if (hovered || entry.selectable()) {
                GuiCompat.fill(graphics, left, top, left + width, top + height,
                        entry.selectable() ? 0x30FFFFFF : 0x20000000);
            }
            final int color = entry.selectable() ? 0xFFFFFF : 0x808080;
            GuiCompat.drawString(graphics, font, entry.name(), left + 4, top + 7, color, false);
            final String fare = fareText(entry);
            GuiCompat.drawString(graphics, font, fare, left + width - font.width(fare) - 4, top + 7, color, false);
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
            return ComponentCompat.literal(entry.name());
        }
    }
}
