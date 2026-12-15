package cn.nansai.mtrfreight.client.screen;

import cn.nansai.mtrfreight.util.ComponentCompat;

import cn.nansai.mtrfreight.client.ClientFreightNetwork;
import cn.nansai.mtrfreight.fare.FreightPricing;
//#if MC_VERSION >= 12000
import net.minecraft.client.gui.GuiGraphics;
//#else
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Per-route independent freight pricing editor. */
public class FreightPricingScreen extends Screen {
    private static final int MAX_CENTS = 1_000_000;

    private final Screen parent;
    private final long routeId;
    private final String routeName;
    private final FreightPricing.RoutePricing initial;
    private EditBox baseField;
    private EditBox perKmField;
    private EditBox minField;
    private EditBox maxField;
    private Component status;
    private boolean statusError;

    public FreightPricingScreen(Screen parent, long routeId, String routeName, FreightPricing.RoutePricing initial) {
        super(ComponentCompat.translatable("gui.mtr-freight.pricing_title", routeName));
        this.parent = parent;
        this.routeId = routeId;
        this.routeName = routeName == null ? "" : routeName;
        this.initial = initial == null ? FreightPricing.defaultPricing() : initial;
    }

    @Override
    protected void init() {
        final int labelX = width / 2 - 170;
        final int fieldX = width / 2 + 10;
        final int fieldWidth = 120;
        baseField = addField(fieldX, 56, fieldWidth, initial.baseFareCents());
        perKmField = addField(fieldX, 84, fieldWidth, initial.perKmCents());
        minField = addField(fieldX, 112, fieldWidth, initial.minFareCents());
        maxField = addField(fieldX, 140, fieldWidth, initial.maxFareCents());

        final int buttonY = height - 40;
        final int buttonWidth = 70;
        final int gap = 6;
        final int rowWidth = buttonWidth * 4 + gap * 3;
        final int startX = width / 2 - rowWidth / 2;
        addRenderableWidget(ScreenUtil.button(startX, buttonY, buttonWidth, 20,
                ComponentCompat.translatable("gui.mtr-freight.pricing_copy"), button -> copyPricing()));
        addRenderableWidget(ScreenUtil.button(startX + buttonWidth + gap, buttonY, buttonWidth, 20,
                ComponentCompat.translatable("gui.mtr-freight.pricing_paste"), button -> pastePricing()));
        addRenderableWidget(ScreenUtil.button(startX + (buttonWidth + gap) * 2, buttonY, buttonWidth, 20,
                ComponentCompat.translatable("gui.mtr-freight.pricing_save"), button -> save()));
        addRenderableWidget(ScreenUtil.button(startX + (buttonWidth + gap) * 3, buttonY, buttonWidth, 20,
                ComponentCompat.translatable("gui.mtr-freight.pricing_cancel"), button -> onClose()));
    }

    private EditBox addField(int x, int y, int width, int value) {
        final EditBox field = new EditBox(font, x, y, width, 20, ComponentCompat.literal(""));
        field.setMaxLength(7);
        field.setFilter(text -> text == null || text.matches("\\d{0,7}"));
        field.setValue(Integer.toString(Math.max(0, value)));
        addRenderableWidget(field);
        return field;
    }

    private int parse(EditBox field) {
        final String text = field.getValue();
        if (text == null || text.isEmpty()) {
            return 0;
        }
        try {
            return Math.min(MAX_CENTS, Integer.parseInt(text));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private void save() {
        final int base = parse(baseField);
        final int perKm = parse(perKmField);
        final int min = parse(minField);
        final int max = parse(maxField);
        if (max > 0 && min > max) {
            status = ComponentCompat.translatable("gui.mtr-freight.error.pricing_range");
            statusError = true;
            return;
        }
        ClientFreightNetwork.setRoutePricingValues(routeId, base, perKm, min, max);
        onClose();
    }

    private void copyPricing() {
        final String text = parse(baseField) + "," + parse(perKmField) + ","
                + parse(minField) + "," + parse(maxField);
        minecraft.keyboardHandler.setClipboard(text);
        status = ComponentCompat.translatable("gui.mtr-freight.pricing_copied");
        statusError = false;
    }

    private void pastePricing() {
        final String text = minecraft.keyboardHandler.getClipboard();
        final String[] parts = text == null || text.trim().isEmpty()
                ? new String[0] : text.trim().split("[,;\\s]+");
        if (parts.length != 4) {
            status = ComponentCompat.translatable("gui.mtr-freight.pricing_clipboard_invalid");
            statusError = true;
            return;
        }
        try {
            final int base = Integer.parseInt(parts[0]);
            final int perKm = Integer.parseInt(parts[1]);
            final int min = Integer.parseInt(parts[2]);
            final int max = Integer.parseInt(parts[3]);
            if (base < 0 || perKm < 0 || min < 0 || max < 0
                    || base > MAX_CENTS || perKm > MAX_CENTS || min > MAX_CENTS || max > MAX_CENTS
                    || (max > 0 && min > max)) {
                status = ComponentCompat.translatable("gui.mtr-freight.pricing_clipboard_invalid");
                statusError = true;
                return;
            }
            baseField.setValue(Integer.toString(base));
            perKmField.setValue(Integer.toString(perKm));
            minField.setValue(Integer.toString(min));
            maxField.setValue(Integer.toString(max));
            status = ComponentCompat.translatable("gui.mtr-freight.pricing_pasted");
            statusError = false;
        } catch (NumberFormatException ignored) {
            status = ComponentCompat.translatable("gui.mtr-freight.pricing_clipboard_invalid");
            statusError = true;
        }
    }

    @Override
//#if MC_VERSION >= 12000
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
//#else
    public void render(PoseStack graphics, int mouseX, int mouseY, float partialTick) {
//#endif
        GuiCompat.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        GuiCompat.drawCenteredString(graphics, font, title, width / 2, 18, 0xFFFFFF);

        final int labelX = width / 2 - 170;
        GuiCompat.drawString(graphics, font, ComponentCompat.translatable("gui.mtr-freight.pricing_base"), labelX, 62, 0xFFFFFF, false);
        GuiCompat.drawString(graphics, font, ComponentCompat.translatable("gui.mtr-freight.pricing_per_km"), labelX, 90, 0xFFFFFF, false);
        GuiCompat.drawString(graphics, font, ComponentCompat.translatable("gui.mtr-freight.pricing_min"), labelX, 118, 0xFFFFFF, false);
        GuiCompat.drawString(graphics, font, ComponentCompat.translatable("gui.mtr-freight.pricing_max"), labelX, 146, 0xFFFFFF, false);

        final int noteY = Math.max(164, height - 86);
        GuiCompat.drawCenteredString(graphics, font, ComponentCompat.translatable("gui.mtr-freight.pricing_note"),
                width / 2, noteY, 0x808080);

        if (status != null) {
            GuiCompat.drawCenteredString(graphics, font, status, width / 2, noteY + 16,
                    statusError ? 0xFF5555 : 0x55FF55);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            save();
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
}
