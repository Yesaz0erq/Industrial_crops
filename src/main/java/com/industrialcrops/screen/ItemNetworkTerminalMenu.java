package com.industrialcrops.screen;

import com.industrialcrops.block.entity.ItemNetworkTerminalBlockEntity;
import com.industrialcrops.registry.ModBlocks;
import com.industrialcrops.registry.ModMenus;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class ItemNetworkTerminalMenu extends AbstractContainerMenu {
    private final CachedLevelAccess levelAccess = new CachedLevelAccess();
    public static final int MIN_ROWS = 3;
    public static final int MAX_ROWS = 6;
    public static final int BUTTON_PREVIOUS = 0;
    public static final int BUTTON_NEXT = 1;
    public static final int BUTTON_COPY = 2;
    public static final int BUTTON_RECONSTRUCT = 3;
    public static final int BUTTON_SET_PAGE_BASE = 100;

    private final ItemNetworkTerminalBlockEntity terminal;
    private final BlockPos pos;
    private boolean remoteAccess;
    private final int visibleRows;
    private final int visibleSlots;
    private final int[] counts;
    private final int playerInventoryStart;
    private final int playerInventoryEnd;
    private final int playerHotbarStart;
    private final int playerHotbarEnd;
    private int page;
    private int syncedPage;
    private int totalPages = 1;
    private int selected = -1;
    private int syncedSelected = -1;
    private String searchQuery = "";
    private String normalizedQuery = "";
    private int cachedMatchesVersion = Integer.MIN_VALUE;
    private List<Integer> cachedMatches = List.of();

    public ItemNetworkTerminalMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, readOpenData(inventory, buffer));
    }

    private ItemNetworkTerminalMenu(int id, Inventory inventory, OpenData data) {
        this(id, inventory, data.terminal(), data.terminal().getBlockPos(), data.rows(), data.remote());
    }

    public ItemNetworkTerminalMenu(int id, Inventory inventory, ItemNetworkTerminalBlockEntity terminal, BlockPos pos) {
        this(id, inventory, terminal, pos, MIN_ROWS);
    }

    public ItemNetworkTerminalMenu(int id,Inventory inventory,ItemNetworkTerminalBlockEntity terminal,BlockPos pos,int rows,boolean remote) {
        this(id,inventory,terminal,pos,rows); remoteAccess=remote;
    }
    public ItemNetworkTerminalMenu(
            int id,
            Inventory inventory,
            ItemNetworkTerminalBlockEntity terminal,
            BlockPos pos,
            int requestedRows
    ) {
        super(ModMenus.ITEM_NETWORK_TERMINAL.get(), id);
        this.terminal = terminal;
        this.pos = pos;
        this.visibleRows = Math.max(MIN_ROWS, Math.min(MAX_ROWS, requestedRows));
        this.visibleSlots = visibleRows * 9;
        this.counts = new int[visibleSlots];

        SimpleContainer placeholder = new SimpleContainer(visibleSlots);
        for (int row = 0; row < visibleRows; row++) {
            for (int col = 0; col < 9; col++) {
                int index = col + row * 9;
                addSlot(new NetworkSlot(placeholder, index, 8 + col * 18, 20 + row * 18));
            }
        }

        playerInventoryStart = visibleSlots;
        playerInventoryEnd = playerInventoryStart + 27;
        playerHotbarStart = playerInventoryEnd;
        playerHotbarEnd = playerHotbarStart + 9;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9,
                        8 + col * 18, getPlayerInventoryY() + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, getPlayerHotbarY()));
        }

        addDataSlot(new DataSlot() {
            @Override public int get() {
                page = Math.max(0, Math.min(page, getServerPageCount() - 1));
                return page;
            }
            @Override public void set(int value) { syncedPage = value; }
        });
        addDataSlot(new DataSlot() {
            @Override public int get() { return getServerPageCount(); }
            @Override public void set(int value) { totalPages = Math.max(1, value); }
        });
        addDataSlot(new DataSlot() {
            @Override public int get() { return selectedVisibleIndex(); }
            @Override public void set(int value) { syncedSelected = value; }
        });
        for (int index = 0; index < visibleSlots; index++) {
            final int slot = index;
            addDataSlot(new DataSlot() {
                @Override public int get() {
                    return (int) Math.min(Integer.MAX_VALUE, terminal.count(toAbsoluteIndex(slot)));
                }
                @Override public void set(int value) { counts[slot] = value; }
            });
        }
    }

    public int getVisibleRows() { return visibleRows; }
    public int getVisibleSlotCount() { return visibleSlots; }
    public int getPlayerInventoryY() { return 36 + visibleRows * 18; }
    public int getPlayerHotbarY() { return getPlayerInventoryY() + 58; }
    public int getImageHeight() { return getPlayerHotbarY() + 24; }
    public BlockPos getBlockPos() { return pos; }
    public ItemNetworkTerminalBlockEntity terminal() { return terminal; }
    public boolean isRemoteAccess() { return remoteAccess; }
    public int page() { return syncedPage; }
    public int totalPages() { return totalPages; }
    public int selectedVisible() { return syncedSelected; }
    public int count(int slot) { return slot >= 0 && slot < visibleSlots ? counts[slot] : 0; }

    public void setSearchQuery(String query) {
        String raw = query == null ? "" : query;
        String nextNormalized = raw.strip().toLowerCase(Locale.ROOT);
        searchQuery = raw;
        if (nextNormalized.equals(normalizedQuery)) {
            return;
        }
        normalizedQuery = nextNormalized;
        cachedMatchesVersion = Integer.MIN_VALUE;
        page = 0;
        selected = -1;
        broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_PREVIOUS && page > 0) {
            page--;
            selected = -1;
            broadcastChanges();
            return true;
        }
        int pages = getServerPageCount();
        if (id == BUTTON_NEXT && page < pages - 1) {
            page++;
            selected = -1;
            broadcastChanges();
            return true;
        }
        if (id == BUTTON_COPY && selected >= 0) {
            boolean copied = terminal.copySelected(selected);
            broadcastChanges();
            return copied;
        }
        if (id == BUTTON_RECONSTRUCT && selected >= 0) {
            boolean reconstructed = terminal.reconstructSelected(selected, player);
            if (selected >= terminal.size()) selected = -1;
            broadcastChanges();
            return reconstructed;
        }
        if (id >= BUTTON_SET_PAGE_BASE) {
            page = Math.max(0, Math.min(pages - 1, id - BUTTON_SET_PAGE_BASE));
            selected = -1;
            broadcastChanges();
            return true;
        }
        return false;
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (slot >= 0 && slot < visibleSlots) {
            int absolute = toAbsoluteIndex(slot);
            if (absolute >= 0) {
                selected = absolute;
                terminal.setSelectedIndex(absolute);
                broadcastChanges();
            }
            return;
        }
        super.clicked(slot, button, type, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < playerInventoryStart || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < playerInventoryEnd) {
            if (!moveItemStackTo(stack, playerHotbarStart, playerHotbarEnd, false)) return ItemStack.EMPTY;
        } else if (index < playerHotbarEnd) {
            if (!moveItemStackTo(stack, playerInventoryStart, playerInventoryEnd, false)) return ItemStack.EMPTY;
        } else {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
        if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        if (remoteAccess) return player.level().isClientSide || !terminal.isRemoved() && terminal.getLevel()!=null && terminal.getLevel().hasChunkAt(pos) && terminal.getLevel().getBlockEntity(pos)==terminal &&
                com.industrialcrops.machine.DimensionUpgradeHelper.canRemoteAccess(player,terminal.getLevel(),pos,ItemStack.EMPTY);
        return stillValid(this.levelAccess.get(player.level(), pos), player,
                ModBlocks.ITEM_NETWORK_TERMINAL.get());
    }

    private static OpenData readOpenData(Inventory inventory, RegistryFriendlyByteBuf buffer) {
        BlockPos pos = buffer.readBlockPos();
        int rows = buffer.readableBytes() > 0 ? buffer.readVarInt() : MIN_ROWS;
        boolean remote=buffer.readableBytes()>0 && buffer.readBoolean();
        if(remote) {
            var placeholder=new ItemNetworkTerminalBlockEntity(pos,ModBlocks.ITEM_NETWORK_TERMINAL.get().defaultBlockState());
            placeholder.setLevel(inventory.player.level());
            return new OpenData(placeholder,Math.max(MIN_ROWS,Math.min(MAX_ROWS,rows)),true);
        }
        BlockEntity blockEntity = inventory.player.level().getBlockEntity(pos);
        if (blockEntity instanceof ItemNetworkTerminalBlockEntity terminal) {
            return new OpenData(terminal, Math.max(MIN_ROWS, Math.min(MAX_ROWS, rows)),false);
        }
        throw new IllegalStateException("Missing item network terminal at " + pos);
    }

    private List<Integer> getFilteredMatches() {
        int version = terminal.contentVersion();
        if (cachedMatchesVersion != version) {
            cachedMatches = terminal.matchingIndices(normalizedQuery);
            cachedMatchesVersion = version;
        }
        return cachedMatches;
    }

    private int getServerPageCount() {
        int size = normalizedQuery.isEmpty() ? terminal.size() : getFilteredMatches().size();
        int totalRows = (size + 8) / 9;
        return Math.max(1, totalRows - visibleRows + 1);
    }

    private int toAbsoluteIndex(int visibleIndex) {
        int filtered = page * 9 + visibleIndex;
        if (filtered < 0) return -1;
        if (normalizedQuery.isEmpty()) {
            return filtered < terminal.size() ? filtered : -1;
        }
        List<Integer> matches = getFilteredMatches();
        return filtered < matches.size() ? matches.get(filtered) : -1;
    }

    private int selectedVisibleIndex() {
        if (selected < 0) return -1;
        int filtered;
        if (normalizedQuery.isEmpty()) {
            if (selected >= terminal.size()) return -1;
            filtered = selected;
        } else {
            filtered = getFilteredMatches().indexOf(selected);
        }
        int firstVisible = page * 9;
        return filtered < firstVisible || filtered >= firstVisible + visibleSlots
                ? -1 : filtered - firstVisible;
    }

    private final class NetworkSlot extends Slot {
        private NetworkSlot(SimpleContainer container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public ItemStack getItem() {
            return terminal.getLevel() != null && !terminal.getLevel().isClientSide()
                    ? terminal.displayStack(toAbsoluteIndex(getSlotIndex()))
                    : super.getItem();
        }

        @Override public boolean mayPlace(ItemStack stack) { return false; }
        @Override public boolean mayPickup(Player player) { return false; }
    }

    private record OpenData(ItemNetworkTerminalBlockEntity terminal, int rows, boolean remote) {}
}
