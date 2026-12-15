package cn.nansai.mtrfreight.client.screen;

import cn.nansai.mtrfreight.freight.FreightPlanner;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public class PlanScreen extends Screen {
    private final PackingTableScreen parent;
    private final String destinationName;
    private final List<FreightPlanner.PlanQuote> plans;

    public PlanScreen(PackingTableScreen parent, String destinationName, List<FreightPlanner.PlanQuote> plans) {
        super(Component.translatable("gui.mtr-freight.plan_title", destinationName));
        this.parent = parent;
        this.destinationName = destinationName;
        this.plans = plans;
    }

    @Override
    protected void init() {
        for (int i = 0; i < plans.size(); i++) {
            final FreightPlanner.PlanQuote plan = plans.get(i);
            final String fare = plan.fareKnown()
                    ? String.format("%.2f", plan.totalFareCents() / 100.0D)
                    : Component.translatable("gui.mtr-freight.fare_unknown").getString();
            final String label = Component.translatable("gui.mtr-freight.plan_option", i + 1,
                    plan.segments().size(), fare).getString();
            addRenderableWidget(Button.builder(Component.literal(label), button -> select(plan))
                    .bounds(width / 2 - 150, 48 + i * 54, 300, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.mtr-freight.close"), button -> onClose())
                .bounds(width / 2 - 50, height - 32, 100, 20).build());
    }

    private void select(FreightPlanner.PlanQuote plan) {
        parent.onPlanSelected(plan);
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
        for (int i = 0; i < plans.size(); i++) {
            final FreightPlanner.PlanQuote plan = plans.get(i);
            final int y = 72 + i * 54;
            final String summary = PackingTableScreen.segmentSummary(plan.segments());
            graphics.drawString(font, summary, width / 2 - 146, y, 0xA0A0A0, false);
        }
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
}
