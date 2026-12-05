package com.industrialcrops.client.gui;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

final class EnergySideConfigPanel {
    static final int PANEL_WIDTH = 60;
    static final int PANEL_HEIGHT = 81;
    private static final int SIDE_COUNT = 6;
    private static final int[] GRID_POSITIONS = {1, 7, 4, 6, 3, 5};
    private static final ResourceLocation SIDE_CONFIG_ICON = IndustrialGuiStyle.containerTexture("side_configuration");
    private static final Component SIDE_CONFIG_TIP = Component.translatable("gui.industrialcrops.side_config");
    private static final Component ALL_ON_TIP = Component.translatable("gui.industrialcrops.side_config.all_on");
    private static final Component ALL_OFF_TIP = Component.translatable("gui.industrialcrops.side_config.all_off");

    private final Button[] sideButtons = new Button[SIDE_COUNT];
    private Button configTab;
    private Button allOnButton;
    private Button allOffButton;
    private boolean open;

    void init(
            int leftPos,
            int topPos,
            Function<Button, Button> addButton,
            Runnable onToggleTab,
            IntConsumer onToggleSide,
            Consumer<Boolean> onSetAllSides
    ) {
        configTab = addButton.apply(Button.builder(Component.empty(), ignored -> {
            open = !open;
            onToggleTab.run();
        }).bounds(leftPos - 20, topPos + 19, 20, 20).build());
        int panelX = leftPos - 80;
        int panelY = topPos + 19;
        for (int relativeSide = 0; relativeSide < SIDE_COUNT; relativeSide++) {
            int position = GRID_POSITIONS[relativeSide];
            final int side = relativeSide;
            Button button = addButton.apply(Button.builder(Component.empty(), ignored -> onToggleSide.accept(side))
                    .bounds(panelX + 3 + position % 3 * 18, panelY + 3 + position / 3 * 18, 18, 18).build());
            button.setAlpha(0.0F);
            sideButtons[side] = button;
        }
        allOnButton = addButton.apply(Button.builder(Component.empty(), ignored -> onSetAllSides.accept(true))
                .bounds(panelX + 3, panelY + 58, 27, 18).build());
        allOffButton = addButton.apply(Button.builder(Component.empty(), ignored -> onSetAllSides.accept(false))
                .bounds(panelX + 30, panelY + 58, 27, 18).build());
        allOnButton.setAlpha(0.0F);
        allOffButton.setAlpha(0.0F);
    }

    boolean isOpen() {
        return open;
    }

    void close() {
        open = false;
    }

    void refreshVisibility() {
        for (Button button : sideButtons) {
            if (button != null) button.visible = open;
        }
        if (allOnButton != null) allOnButton.visible = open;
        if (allOffButton != null) allOffButton.visible = open;
    }

    void renderTabAndButtons(GuiGraphics graphics, IntUnaryOperator sideColor) {
        if (configTab != null) {
            graphics.blit(SIDE_CONFIG_ICON, configTab.getX() + 2, configTab.getY() + 2,
                    0, 0, 16, 16, 16, 16);
            if (open) {
                graphics.fill(configTab.getX(), configTab.getY(), configTab.getX() + 20, configTab.getY() + 1, 0xFF62E6A7);
                graphics.fill(configTab.getX(), configTab.getY(), configTab.getX() + 1, configTab.getY() + 20, 0xFF62E6A7);
            }
        }
        if (!open) return;
        for (int side = 0; side < sideButtons.length; side++) {
            Button button = sideButtons[side];
            if (button != null) drawMekanismButton(graphics, button, sideColor.applyAsInt(side));
        }
        if (allOnButton != null) drawMekanismButton(graphics, allOnButton, 0xFF238E4C);
        if (allOffButton != null) drawMekanismButton(graphics, allOffButton, 0xFFA52330);
    }

    boolean renderTabTooltip(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        if (configTab != null && configTab.isMouseOver(mouseX, mouseY)) {
            graphics.renderTooltip(font, SIDE_CONFIG_TIP, mouseX, mouseY);
            return true;
        }
        return false;
    }

    void renderPanelTooltips(
            GuiGraphics graphics,
            Font font,
            int mouseX,
            int mouseY,
            IntFunction<String> modeTooltipKey,
            IntFunction<Direction> worldDirection
    ) {
        if (!open) return;
        for (int side = 0; side < sideButtons.length; side++) {
            Button button = sideButtons[side];
            if (button != null && button.isMouseOver(mouseX, mouseY)) {
                String sideKey = "gui.industrialcrops.world_side." + worldDirection.apply(side).getName();
                graphics.renderTooltip(font, Component.translatable(modeTooltipKey.apply(side),
                        Component.translatable(sideKey)), mouseX, mouseY);
                return;
            }
        }
        if (allOnButton != null && allOnButton.isMouseOver(mouseX, mouseY)) {
            graphics.renderTooltip(font, ALL_ON_TIP, mouseX, mouseY);
        } else if (allOffButton != null && allOffButton.isMouseOver(mouseX, mouseY)) {
            graphics.renderTooltip(font, ALL_OFF_TIP, mouseX, mouseY);
        }
    }

    private static void drawMekanismButton(GuiGraphics graphics, Button button, int color) {
        int x = button.getX();
        int y = button.getY();
        int right = x + button.getWidth();
        int bottom = y + button.getHeight();
        graphics.fill(x, y, right, bottom, 0xFF454747);
        graphics.fill(x + 1, y + 1, right - 1, bottom - 1, 0xFFB4B8B8);
        graphics.fill(x + 2, y + 2, right - 2, bottom - 2, color);
        graphics.fill(x + 2, y + 2, right - 2, y + 3, adjustColor(color, 28));
        graphics.fill(x + 2, y + 3, x + 3, bottom - 2, adjustColor(color, 18));
        graphics.fill(x + 2, bottom - 3, right - 2, bottom - 2, adjustColor(color, -32));
        graphics.fill(right - 3, y + 3, right - 2, bottom - 2, adjustColor(color, -32));
        if (button.isHovered()) {
            graphics.fill(x, y, right, y + 1, 0xFFF3F1EB);
            graphics.fill(x, y, x + 1, bottom, 0xFFF3F1EB);
        }
    }

    private static int adjustColor(int color, int amount) {
        int r = Math.max(0, Math.min(255, (color >> 16 & 255) + amount));
        int g = Math.max(0, Math.min(255, (color >> 8 & 255) + amount));
        int b = Math.max(0, Math.min(255, (color & 255) + amount));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }
}
