package com.industrialcrops.client.gui;

import com.industrialcrops.block.entity.ElectricFurnaceBlockEntity;
import com.industrialcrops.screen.ElectricFurnaceMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class ElectricFurnaceScreen extends UpgradeableMachineScreen<ElectricFurnaceMenu> {
    public ElectricFurnaceScreen(ElectricFurnaceMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 192;
        inventoryLabelY = 98;
    }

    @Override
    protected void renderBg(GuiGraphics g, float tick, int mx, int my) {
        IndustrialGuiStyle.drawContainer(g, leftPos, topPos, imageWidth, imageHeight);
        for (int row = 0; row < 3; row++) {
            IndustrialGuiStyle.drawSlot(g, leftPos + 28, topPos + 23 + row * 24);
            IndustrialGuiStyle.drawSlot(g, leftPos + 128, topPos + 23 + row * 24);
            IndustrialGuiStyle.drawMekanismSmallRight(g, leftPos + 72, topPos + 28 + row * 24, Math.min(28, menu.progress(row) * 28 / Math.max(1, menu.maxProgress())));
        }
        IndustrialGuiStyle.drawPlayerInventory(g, leftPos, topPos, 8, 110, 168);
        IndustrialGuiStyle.drawVerticalMeter(g, leftPos + imageWidth + 2, topPos + 20, 58, menu.energy(), ElectricFurnaceBlockEntity.ENERGY_CAPACITY, IndustrialGuiStyle.ENERGY_RED, false);
        drawUpgradeDrawer(g, ElectricFurnaceMenu.UPGRADE_X, ElectricFurnaceMenu.UPGRADE_Y);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        IndustrialGuiStyle.drawFittedString(g, font, title.getString(), 8, 6, 160, IndustrialGuiStyle.TEXT, true);
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, IndustrialGuiStyle.MUTED_TEXT, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float tick) {
        renderBackground(g, mx, my, tick);
        super.render(g, mx, my, tick);
        renderUpgradeTab(g, mx, my);
        if (mx >= leftPos + 178 && mx < leftPos + 196 && my >= topPos + 20 && my < topPos + 78) {
            g.renderTooltip(font, Component.translatable("gui.industrialcrops.energy", menu.energy(), ElectricFurnaceBlockEntity.ENERGY_CAPACITY), mx, my);
        }
        renderTooltip(g, mx, my);
    }
}
