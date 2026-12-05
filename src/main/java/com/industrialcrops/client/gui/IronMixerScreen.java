package com.industrialcrops.client.gui;

import com.industrialcrops.block.entity.MixerBlockEntity;
import com.industrialcrops.screen.IronMixerMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

public final class IronMixerScreen extends AbstractContainerScreen<IronMixerMenu> {
    private static final Component INGREDIENTS = Component.translatable("screen.industrialcrops.iron_mixer.ingredients");
    private static final Component BAG = Component.translatable("item.industrialcrops.empty_bag");
    private static final Component OUTPUT = Component.translatable("screen.industrialcrops.iron_mixer.output");
    private static final int ARROW_X = 74;
    private static final int ARROW_Y = 71;
    private static final int ARROW_WIDTH = 28;

    public IronMixerScreen(IronMixerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 187;
        inventoryLabelY = 93;
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = (imageWidth - font.width(title)) / 2;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        IndustrialGuiStyle.drawContainer(graphics, leftPos, topPos, imageWidth, imageHeight);
        IndustrialGuiStyle.drawWorkPanel(graphics, leftPos + 17, topPos + 19, 142, 68);
        for (int index = 0; index < MixerBlockEntity.TOTAL_SLOTS; index++) {
            Slot slot = menu.getSlot(index);
            IndustrialGuiStyle.drawMachineWell(graphics, leftPos + slot.x - 1, topPos + slot.y - 1);
        }
        IndustrialGuiStyle.drawMekanismSmallRight(graphics, leftPos + ARROW_X, topPos + ARROW_Y,
                menu.getScaledProgress(ARROW_WIDTH));
        IndustrialGuiStyle.drawPlayerInventory(graphics, leftPos, topPos,
                IronMixerMenu.INVENTORY_X, IronMixerMenu.INVENTORY_Y, IronMixerMenu.HOTBAR_Y);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        drawLabel(graphics, INGREDIENTS, imageWidth / 2, 23);
        Slot bag = menu.getSlot(MixerBlockEntity.BAG_SLOT);
        Slot output = menu.getSlot(MixerBlockEntity.OUTPUT_SLOT);
        drawLabel(graphics, BAG, bag.x + 8, bag.y - 11);
        drawLabel(graphics, OUTPUT, output.x + 8, output.y - 11);
    }

    private void drawLabel(GuiGraphics graphics, Component label, int center, int y) {
        graphics.drawString(font, label, center - font.width(label) / 2, y, IndustrialGuiStyle.TEXT, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (isHovering(ARROW_X, ARROW_Y, ARROW_WIDTH, 8, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable(
                    "screen.industrialcrops.iron_mixer.progress", menu.getScaledProgress(100)), mouseX, mouseY);
        }
    }
}
