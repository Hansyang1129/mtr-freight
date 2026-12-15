package cn.nansai.mtrfreight.client.screen;

import cn.nansai.mtrfreight.util.ComponentCompat;

import cn.nansai.mtrfreight.menu.FreightContainerMenu;
//#if MC_VERSION >= 12000
import net.minecraft.client.gui.GuiGraphics;
//#else
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class FreightContainerScreen extends AbstractContainerScreen<FreightContainerMenu> {
    public FreightContainerScreen(FreightContainerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 184;
        this.inventoryLabelY = 84;
    }

    @Override
    protected void init() {
        super.init();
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
        final Component pending = ComponentCompat.translatable("gui.mtr-freight.pending", menu.getPending());
        GuiCompat.drawString(graphics, font, pending, 8, 74, 0x404040, false);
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
        renderTooltip(graphics, mouseX, mouseY);
    }
}
