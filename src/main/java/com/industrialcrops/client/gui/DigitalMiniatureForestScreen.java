package com.industrialcrops.client.gui;

import com.industrialcrops.block.entity.DigitalMiniatureForestBlockEntity;
import com.industrialcrops.screen.DigitalMiniatureForestMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class DigitalMiniatureForestScreen extends UpgradeableMachineScreen<DigitalMiniatureForestMenu> {
    public DigitalMiniatureForestScreen(DigitalMiniatureForestMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 166;
        inventoryLabelY = 72;
    }

    @Override
    protected void renderBg(GuiGraphics g, float tick, int mx, int my) {
        IndustrialGuiStyle.drawContainer(g, leftPos, topPos, imageWidth, imageHeight);
        IndustrialGuiStyle.drawInsetPanel(g, leftPos + 22, topPos + 22, 132, 38);
        IndustrialGuiStyle.drawMekanismBar(g, leftPos + 75, topPos + 63, Math.min(25, menu.progress() * 25 / Math.max(1, menu.maxProgress())));
        IndustrialGuiStyle.drawPlayerInventory(g, leftPos, topPos, 8, 84, 142);
        IndustrialGuiStyle.drawVerticalMeter(g, leftPos + 178, topPos + 18, 58, menu.energy(), DigitalMiniatureForestBlockEntity.ENERGY_CAPACITY, IndustrialGuiStyle.ENERGY_RED, false);
        drawUpgradeDrawer(g, DigitalMiniatureForestMenu.UPGRADE_X, DigitalMiniatureForestMenu.UPGRADE_Y);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        IndustrialGuiStyle.drawFittedString(g, font, title.getString(), 8, 6, 160, IndustrialGuiStyle.TEXT, true);
        Component status = Component.translatable(menu.connected()
                ? (menu.treeId() == 0 ? "gui.industrialcrops.digital_forest.waiting" : "gui.industrialcrops.digital_forest.growing")
                : "gui.industrialcrops.storage.disconnected");
        IndustrialGuiStyle.drawFittedString(g, font, status.getString(), 26, 30, 124, menu.connected() ? IndustrialGuiStyle.TEXT : IndustrialGuiStyle.WARNING, true);
        if (menu.treeId() != 0) {
            IndustrialGuiStyle.drawFittedString(g, font, Component.translatable("gui.industrialcrops.digital_forest.tree." + menu.treeId()).getString(), 26, 44, 124, IndustrialGuiStyle.MUTED_TEXT, true);
        }
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, IndustrialGuiStyle.MUTED_TEXT, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float tick) {
        renderBackground(g, mx, my, tick);
        super.render(g, mx, my, tick);
        renderUpgradeTab(g, mx, my);
        if (mx >= leftPos + 178 && mx < leftPos + 196 && my >= topPos + 18 && my < topPos + 76) {
            g.renderTooltip(font, Component.translatable("gui.industrialcrops.energy", menu.energy(), DigitalMiniatureForestBlockEntity.ENERGY_CAPACITY), mx, my);
        }
        renderTooltip(g, mx, my);
    }
}
