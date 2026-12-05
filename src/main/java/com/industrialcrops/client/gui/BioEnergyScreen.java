package com.industrialcrops.client.gui;

import com.industrialcrops.block.entity.BioEnergyMachineBlockEntity;
import com.industrialcrops.screen.BioEnergyMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class BioEnergyScreen extends UpgradeableMachineScreen<BioEnergyMenu> {
    private final EnergySideConfigPanel sideConfig = new EnergySideConfigPanel();

    public BioEnergyScreen(BioEnergyMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 166;
        inventoryLabelY = 72;
    }

    @Override protected void init() {
        super.init();
        titleLabelX = Math.max(8, (imageWidth - font.width(title)) / 2);
        if (menu.kind() != BioEnergyMachineBlockEntity.Kind.BATTERY) return;
        sideConfig.init(leftPos, topPos, this::addRenderableWidget,
                sideConfig::refreshVisibility, this::toggleSide, this::setAllSides);
        sideConfig.refreshVisibility();
    }

    @Override protected void containerTick() {
        super.containerTick();
        sideConfig.refreshVisibility();
    }

    @Override protected boolean supportsUpgradeDrawer() {
        return menu.kind() == BioEnergyMachineBlockEntity.Kind.GENERATOR;
    }

    private static final int REACTOR_PANEL_X = 70;
    private static final int REACTOR_PANEL_Y = 22;
    private static final int REACTOR_PANEL_W = 98;
    private static final int REACTOR_PANEL_H = 46;
    private static final int LANE_TRACK = 0xFF454953;
    private static final int LANE_GLOW = 0x5578C8FF;

    /** Six fuel lanes in a 3x2 grid; each slot has its own burn bar in the gap beneath it. */
    private void drawReactorLanes(GuiGraphics graphics) {
        for (int lane = 0; lane < menu.fuelSlots(); lane++) {
            int sx = leftPos + BioEnergyMenu.laneX(lane);
            int sy = topPos + BioEnergyMenu.laneY(lane);
            CrystalGuiStyle.drawSlot(graphics, sx - 1, sy - 1);
            int progress = menu.laneProgress(lane);
            if (progress > 0) graphics.fill(sx, sy, sx + 16, sy + 16, LANE_GLOW);
            graphics.fill(sx, sy + 18, sx + 16, sy + 20, LANE_TRACK);
            int fill = Math.max(0, Math.min(16, (progress * 16 + 999) / 1000));
            if (fill > 0) graphics.fill(sx, sy + 18, sx + fill, sy + 20, CrystalGuiStyle.ENERGY_BLUE);
        }
    }

    private int activeLanes() {
        int active = 0;
        for (int lane = 0; lane < menu.fuelSlots(); lane++) if (menu.laneProgress(lane) > 0) active++;
        return active;
    }

    private boolean crystalPalette() {
        return menu.isReactor();
    }

    private int textColor() {
        return crystalPalette() ? CrystalGuiStyle.TEXT : IndustrialGuiStyle.TEXT;
    }

    private int mutedTextColor() {
        return crystalPalette() ? CrystalGuiStyle.MUTED_TEXT : IndustrialGuiStyle.MUTED_TEXT;
    }

    private void drawContainer(GuiGraphics graphics) {
        if (crystalPalette()) CrystalGuiStyle.drawContainer(graphics, leftPos, topPos, imageWidth, imageHeight);
        else IndustrialGuiStyle.drawContainer(graphics, leftPos, topPos, imageWidth, imageHeight);
    }

    private void drawPlayerInventory(GuiGraphics graphics) {
        if (crystalPalette()) CrystalGuiStyle.drawPlayerInventory(graphics, leftPos, topPos, 8, 84, 142);
        else IndustrialGuiStyle.drawPlayerInventory(graphics, leftPos, topPos, 8, 84, 142);
    }

    private void drawWorkPanel(GuiGraphics graphics, int x, int y, int width, int height) {
        if (crystalPalette()) CrystalGuiStyle.drawWorkPanel(graphics, x, y, width, height);
        else IndustrialGuiStyle.drawWorkPanel(graphics, x, y, width, height);
    }

    private void drawInsetPanel(GuiGraphics graphics, int x, int y, int width, int height) {
        if (crystalPalette()) CrystalGuiStyle.drawInsetPanel(graphics, x, y, width, height);
        else IndustrialGuiStyle.drawInsetPanel(graphics, x, y, width, height);
    }

    private void drawMachineWell(GuiGraphics graphics, int x, int y) {
        if (crystalPalette()) CrystalGuiStyle.drawMachineWell(graphics, x, y);
        else IndustrialGuiStyle.drawMachineWell(graphics, x, y);
    }

    private void drawCommonPanel(GuiGraphics graphics, int x, int y, int width, int height) {
        if (crystalPalette()) CrystalGuiStyle.drawCommonPanel(graphics, x, y, width, height);
        else IndustrialGuiStyle.drawCommonPanel(graphics, x, y, width, height);
    }

    @Override protected void renderBg(GuiGraphics graphics, float tick, int mouseX, int mouseY) {
        drawContainer(graphics);
        drawPlayerInventory(graphics);
        if (menu.kind() != BioEnergyMachineBlockEntity.Kind.BATTERY && !menu.isReactor()) {
            drawMachineWell(graphics, leftPos + 17, topPos + 34);
        }
        if (menu.isReactor()) {
            drawReactorLanes(graphics);
            drawWorkPanel(graphics, leftPos + REACTOR_PANEL_X, topPos + REACTOR_PANEL_Y, REACTOR_PANEL_W, REACTOR_PANEL_H);
            drawInsetPanel(graphics, leftPos + REACTOR_PANEL_X + 4, topPos + REACTOR_PANEL_Y + 4,
                    REACTOR_PANEL_W - 8, REACTOR_PANEL_H - 8);
        } else {
            drawWorkPanel(graphics, leftPos + 44, topPos + 21, 88, 42);
            drawInsetPanel(graphics, leftPos + 48, topPos + 25, 80, 34);
        }
        if (sideConfig.isOpen()) drawCommonPanel(graphics, leftPos - 80, topPos + 19,
                EnergySideConfigPanel.PANEL_WIDTH, EnergySideConfigPanel.PANEL_HEIGHT);
        int firstMeterX = leftPos + imageWidth + 2;
        int secondMeterX = firstMeterX + IndustrialGuiStyle.VERTICAL_METER_WIDTH + 2;
        drawCommonPanel(graphics, firstMeterX - 2, topPos + 10,
                menu.kind() == BioEnergyMachineBlockEntity.Kind.BATTERY ? 22 : 42, 62);
        int energyColor = crystalPalette() ? CrystalGuiStyle.ENERGY_BLUE : IndustrialGuiStyle.ENERGY_RED;
        int residueColor = crystalPalette() ? CrystalGuiStyle.RESIDUE_BLUE : IndustrialGuiStyle.RESIDUE_BROWN;
        if (menu.kind() == BioEnergyMachineBlockEntity.Kind.GENERATOR) {
            IndustrialGuiStyle.drawVerticalMeter(graphics, firstMeterX, topPos + 12, 58,
                    menu.energy(), menu.energyCapacity(), energyColor, false);
            IndustrialGuiStyle.drawVerticalMeter(graphics, secondMeterX, topPos + 12, 58,
                    menu.residue(), menu.residueCapacity(), residueColor, false);
            if (!menu.isReactor()) {
                IndustrialGuiStyle.drawMekanismSmallRight(graphics, leftPos + 74, topPos + 64, menu.scaledProgress(28));
            }
            drawUpgradeDrawer(graphics, BioEnergyMenu.UPGRADE_X, BioEnergyMenu.UPGRADE_Y);
        } else if (menu.kind() == BioEnergyMachineBlockEntity.Kind.BATTERY) {
            IndustrialGuiStyle.drawVerticalMeter(graphics, firstMeterX, topPos + 12, 58,
                    menu.energy(), menu.energyCapacity(), energyColor, false);
        } else {
            IndustrialGuiStyle.drawVerticalMeter(graphics, firstMeterX, topPos + 12, 58,
                    menu.burnTime(), menu.burnTimeTotal(), 0xFFFFFFFF, true);
            IndustrialGuiStyle.drawVerticalMeter(graphics, secondMeterX, topPos + 12, 58,
                    menu.residue(), menu.residueCapacity(), residueColor, false);
        }
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        IndustrialGuiStyle.drawFittedString(graphics, font, title.getString(), 8, titleLabelY,
                imageWidth - 16, textColor(), true);
        graphics.drawString(font, playerInventoryTitle, 8, inventoryLabelY, mutedTextColor(), false);
        if (menu.isReactor()) {
            int tx = REACTOR_PANEL_X + 7;
            int tw = REACTOR_PANEL_W - 14;
            IndustrialGuiStyle.drawFittedString(graphics, font,
                    Component.translatable("gui.industrialcrops.bio_generator.output", String.format("%,d", menu.currentYield())).getString(),
                    tx, REACTOR_PANEL_Y + 8, tw, textColor(), false);
            IndustrialGuiStyle.drawFittedString(graphics, font,
                    Component.translatable("gui.industrialcrops.bio_generator.residue",
                            percent(menu.residue(), menu.residueCapacity())).getString(),
                    tx, REACTOR_PANEL_Y + 19, tw, textColor(), false);
            IndustrialGuiStyle.drawFittedString(graphics, font,
                    Component.translatable("gui.industrialcrops.bio_reactor.lanes", activeLanes(), menu.fuelSlots()).getString(),
                    tx, REACTOR_PANEL_Y + 30, tw, mutedTextColor(), false);
        } else if (menu.kind() == BioEnergyMachineBlockEntity.Kind.GENERATOR) {
            IndustrialGuiStyle.drawFittedString(graphics, font,
                    Component.translatable("gui.industrialcrops.bio_generator.output", String.format("%,d", menu.currentYield())).getString(),
                    51, 29, 74, textColor(), false);
            IndustrialGuiStyle.drawFittedString(graphics, font,
                    Component.translatable("gui.industrialcrops.bio_generator.residue",
                            percent(menu.residue(), menu.residueCapacity())).getString(),
                    51, 44, 74, textColor(), false);
        } else if (menu.kind() == BioEnergyMachineBlockEntity.Kind.BATTERY) {
            IndustrialGuiStyle.drawFittedString(graphics, font, String.format("%,d FE", menu.energy()), 51, 29, 74,
                    textColor(), false);
            IndustrialGuiStyle.drawFittedString(graphics, font, String.format("/ %,d FE", menu.energyCapacity()), 51, 44, 74,
                    textColor(), false);
        } else {
            Component burning = Component.translatable(menu.burnTime() > 0
                    ? "gui.industrialcrops.incinerator.burning"
                    : "gui.industrialcrops.incinerator.waiting");
            IndustrialGuiStyle.drawFittedString(graphics, font, burning.getString(), 51, 29, 74,
                    textColor(), false);
            IndustrialGuiStyle.drawFittedString(graphics, font,
                    Component.translatable("gui.industrialcrops.incinerator.fuel", menu.burnTime()).getString(),
                    51, 44, 74, textColor(), false);
        }
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float tick) {
        renderBackground(graphics, mouseX, mouseY, tick);
        super.render(graphics, mouseX, mouseY, tick);
        renderUpgradeTab(graphics, mouseX, mouseY);
        sideConfig.renderTabAndButtons(graphics, side -> switch (menu.relativeEnergySideMode(side)) {
            case OUTPUT -> 0xFF9B2535;
            case INPUT -> 0xFF285F9B;
            case NONE -> 0xFF3A3D40;
        });
        if (menu.kind() == BioEnergyMachineBlockEntity.Kind.INCINERATOR
                && mouseX >= leftPos + imageWidth + 2
                && mouseX < leftPos + imageWidth + 2 + IndustrialGuiStyle.VERTICAL_METER_WIDTH
                && mouseY >= topPos + 12 && mouseY < topPos + 70) {
            graphics.renderComponentTooltip(font, List.of(Component.translatable(
                    "gui.industrialcrops.incinerator.fuel", menu.burnTime())), mouseX, mouseY);
        }
        if (menu.kind() != BioEnergyMachineBlockEntity.Kind.INCINERATOR
                && mouseX >= leftPos + imageWidth + 2
                && mouseX < leftPos + imageWidth + 2 + IndustrialGuiStyle.VERTICAL_METER_WIDTH
                && mouseY >= topPos + 12 && mouseY < topPos + 70) {
            graphics.renderComponentTooltip(font, List.of(Component.translatable("gui.industrialcrops.energy",
                    menu.energy(), menu.energyCapacity())), mouseX, mouseY);
        }
        int residueBarX = leftPos + imageWidth + 4 + IndustrialGuiStyle.VERTICAL_METER_WIDTH;
        if (menu.kind() != BioEnergyMachineBlockEntity.Kind.BATTERY
                && mouseX >= residueBarX && mouseX < residueBarX + IndustrialGuiStyle.VERTICAL_METER_WIDTH
                && mouseY >= topPos + 12 && mouseY < topPos + 70) {
            graphics.renderComponentTooltip(font, List.of(Component.translatable("gui.industrialcrops.bio_generator.residue_amount",
                    menu.residue(), menu.residueCapacity())), mouseX, mouseY);
        }
        renderTooltip(graphics, mouseX, mouseY);
        if (!sideConfig.renderTabTooltip(graphics, font, mouseX, mouseY)) {
            sideConfig.renderPanelTooltips(graphics, font, mouseX, mouseY, side -> switch (menu.relativeEnergySideMode(side)) {
                case OUTPUT -> "gui.industrialcrops.energy_side.output";
                case INPUT -> "gui.industrialcrops.energy_side.input";
                case NONE -> "gui.industrialcrops.energy_side.disabled";
            }, menu::worldDirectionForRelative);
        }
    }

    private void toggleSide(int relativeSide) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(
                menu.containerId, BioEnergyMenu.BUTTON_SIDE_BASE + relativeSide);
    }

    private void setAllSides(boolean enabled) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(
                menu.containerId, enabled ? BioEnergyMenu.BUTTON_ALL_SIDES_ON : BioEnergyMenu.BUTTON_ALL_SIDES_OFF);
    }

    private static int percent(int value, int capacity) {
        return capacity <= 0 ? 0 : Math.max(0, Math.min(100, value * 100 / capacity));
    }
}
