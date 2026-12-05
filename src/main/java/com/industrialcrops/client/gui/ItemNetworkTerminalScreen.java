package com.industrialcrops.client.gui;

import com.industrialcrops.network.payload.ResizeStorageMenuPayload;
import com.industrialcrops.network.payload.StorageSearchPayload;
import com.industrialcrops.screen.ItemNetworkTerminalMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** RS2-style network storage followed directly by the player's inventory. */
public final class ItemNetworkTerminalScreen extends IndustrialContainerScreen<ItemNetworkTerminalMenu> {
    private static final ResourceLocation BACKGROUND = IndustrialGuiStyle.containerTexture("item_network_management_terminal");
    private static final int BOTTOM_HEIGHT = 100;
    private static final int SEARCH_ICON_X = 79;
    private static final int SEARCH_X = 95;
    private static final int SEARCH_Y = 7;
    private static final int SEARCH_WIDTH = 67;
    private static final int SCROLL_X = 175;
    private static final int SCROLL_Y = 22;
    private static final int SCROLLER_HEIGHT = 15;

    private EditBox searchBox;
    private boolean draggingScrollbar;
    private int lastSentOffset = -1;
    private String lastSentQuery = "";

    public ItemNetworkTerminalScreen(ItemNetworkTerminalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 193;
        imageHeight = menu.getImageHeight();
        inventoryLabelY = menu.getPlayerInventoryY() - 13;
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = 8;
        int available = height - 38 - BOTTOM_HEIGHT;
        int desiredRows = Math.max(ItemNetworkTerminalMenu.MIN_ROWS, Math.min(
                ItemNetworkTerminalMenu.MAX_ROWS, available / 18));
        if (desiredRows != menu.getVisibleRows()) {
            PacketDistributor.sendToServer(new ResizeStorageMenuPayload(menu.getBlockPos(), desiredRows, true));
        }
        searchBox = addRenderableWidget(new EditBox(font, leftPos + SEARCH_X, topPos + SEARCH_Y,
                SEARCH_WIDTH, 12, Component.translatable("gui.industrialcrops.storage.search")));
        searchBox.setBordered(false);
        searchBox.setMaxLength(64);
        searchBox.setTextColor(IndustrialGuiStyle.TEXT);
        searchBox.setTextColorUneditable(IndustrialGuiStyle.MUTED_TEXT);
        searchBox.setResponder(value -> {
            String normalized = value == null ? "" : value.strip().toLowerCase(java.util.Locale.ROOT);
            if (normalized.length() > 64) normalized = normalized.substring(0, 64);
            if (normalized.equals(lastSentQuery)) return;
            lastSentQuery = normalized;
            lastSentOffset = 0;
            PacketDistributor.sendToServer(new StorageSearchPayload(normalized));
        });
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        IndustrialGuiStyle.drawRs2TerminalBackground(
                graphics, BACKGROUND, leftPos, topPos, menu.getVisibleRows());
        IndustrialGuiStyle.drawRs2SearchIcon(graphics, leftPos + SEARCH_ICON_X, topPos + 5);
        drawScrollbar(graphics);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        IndustrialGuiStyle.drawMarqueeTitle(graphics, font, title, 8, 7, 70, leftPos, topPos);
        graphics.drawString(font, playerInventoryTitle, 8, inventoryLabelY, IndustrialGuiStyle.MUTED_TEXT, false);
    }

    @Override
    protected void renderSlotContents(GuiGraphics graphics, ItemStack stack, Slot slot, @Nullable String countString) {
        if (slot.index < menu.getVisibleSlotCount()) {
            // Explicitly retain the single-item decoration. The remaining
            // network counts are rendered with the scaled overlay below.
            super.renderSlotContents(graphics, stack, slot, menu.count(slot.index) == 1 ? "1" : "");
            return;
        }
        super.renderSlotContents(graphics, stack, slot, countString);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        drawItemCounts(graphics);
        if (menu.selectedVisible() >= 0) {
            int index = menu.selectedVisible();
            int x = leftPos + 8 + (index % 9) * 18;
            int y = topPos + 20 + (index / 9) * 18;
            drawSelection(graphics, x, y);
        }
        renderTooltip(graphics, mouseX, mouseY);
    }

    private void drawItemCounts(GuiGraphics graphics) {
        for (int index = 0; index < menu.getVisibleSlotCount(); index++) {
            int count = menu.count(index);
            if (count <= 1) continue;
            String text = format(count);
            int x = leftPos + 8 + (index % 9) * 18;
            int y = topPos + 20 + (index / 9) * 18;
            drawNetworkCount(graphics, text, x, y);
        }
    }

    private void drawNetworkCount(GuiGraphics graphics, String text, int x, int y) {
        int textWidth = font.width(text);
        float scale = Math.min(1.0F, 15.0F / Math.max(1, textWidth));
        graphics.pose().pushPose();
        graphics.pose().translate(x + 16.0F, y + 16.0F, 300.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(font, text, -textWidth, -8, 0xFFFFFFFF, true);
        graphics.pose().popPose();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (!insideStorageArea(mouseX, mouseY) && !insideScrollbar(mouseX, mouseY)) {
            return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        }
        if (verticalAmount > 0) setOffset(menu.page() - 1);
        else if (verticalAmount < 0) setOffset(menu.page() + 1);
        else return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && insideScrollbar(mouseX, mouseY)) {
            draggingScrollbar = true;
            setOffsetFromMouse(mouseY);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScrollbar && button == 0) {
            setOffsetFromMouse(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        boolean handled = draggingScrollbar;
        draggingScrollbar = false;
        lastSentOffset = -1;
        return handled || super.mouseReleased(mouseX, mouseY, button);
    }

    private void drawScrollbar(GuiGraphics graphics) {
        int positions = Math.max(1, menu.totalPages());
        boolean enabled = positions > 1;
        int travel = scrollbarHeight() - SCROLLER_HEIGHT;
        int y = topPos + SCROLL_Y + (enabled ? travel * menu.page() / (positions - 1) : 0);
        IndustrialGuiStyle.drawRs2Scrollbar(graphics, leftPos + SCROLL_X, y, draggingScrollbar, enabled);
    }

    private int scrollbarHeight() {
        return menu.getVisibleRows() * 18 - 6;
    }

    private boolean insideScrollbar(double mouseX, double mouseY) {
        return mouseX >= leftPos + SCROLL_X && mouseX < leftPos + SCROLL_X + 12
                && mouseY >= topPos + SCROLL_Y && mouseY < topPos + SCROLL_Y + scrollbarHeight();
    }

    private boolean insideStorageArea(double mouseX, double mouseY) {
        return mouseX >= leftPos + 7 && mouseX < leftPos + 169
                && mouseY >= topPos + 19 && mouseY < topPos + 19 + menu.getVisibleRows() * 18;
    }

    private void setOffsetFromMouse(double mouseY) {
        int positions = Math.max(1, menu.totalPages());
        int travel = scrollbarHeight() - SCROLLER_HEIGHT;
        if (positions <= 1 || travel <= 0) {
            setOffset(0);
            return;
        }
        double fraction = (mouseY - SCROLLER_HEIGHT / 2.0 - (topPos + SCROLL_Y)) / travel;
        setOffset((int) Math.floor(Math.max(0, Math.min(1, fraction)) * (positions - 1)));
    }

    private void setOffset(int offset) {
        if (minecraft == null || minecraft.gameMode == null) return;
        int target = Math.max(0, Math.min(menu.totalPages() - 1, offset));
        if (target == lastSentOffset || (lastSentOffset < 0 && target == menu.page())) return;
        lastSentOffset = target;
        minecraft.gameMode.handleInventoryButtonClick(
                menu.containerId, ItemNetworkTerminalMenu.BUTTON_SET_PAGE_BASE + target);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (!draggingScrollbar) lastSentOffset = -1;
    }

    private static void drawSelection(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 16, y + 1, 0x80FFFFFF);
        graphics.fill(x, y + 15, x + 16, y + 16, 0x80FFFFFF);
        graphics.fill(x, y, x + 1, y + 16, 0x80FFFFFF);
        graphics.fill(x + 15, y, x + 16, y + 16, 0x80FFFFFF);
    }

    private static String format(int count) {
        return IndustrialContainerScreen.formatCount(count);
    }
}
