package com.industrialcrops.screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Sort a visible storage page without sending bulk stacks through the cursor. */
public final class ControllerStorageSorting {
    public static final int BUTTON_SORT = 90;
    public static final int BUTTON_RESET_LOCKS = 91;
    public static final int BUTTON_LOCK_BASE = 10_000;

    private ControllerStorageSorting() {}

    public static boolean updateLocks(AbstractContainerMenu menu, int id) {
        if (menu.slots.isEmpty() || !(menu.slots.get(0).container instanceof ControllerStorageContainer storage)) return false;
        if (id == BUTTON_RESET_LOCKS) {
            storage.clearSortingLocks();
            return true;
        }
        if (id >= BUTTON_LOCK_BASE && id < BUTTON_LOCK_BASE + storage.getContainerSize()) {
            storage.lockForSorting(id - BUTTON_LOCK_BASE);
            return true;
        }
        return false;
    }

    private record SortEntry(ItemStack stack, String itemId, String displayName) {}

    public static boolean sort(AbstractContainerMenu menu, Player player) {
        if (!menu.getCarried().isEmpty() || !menu.stillValid(player)) return false;
        List<Slot> targets = new ArrayList<>();
        List<ItemStack> stacks = new ArrayList<>();
        Map<Item, List<ItemStack>> byItem = new IdentityHashMap<>();
        int limit = Integer.MAX_VALUE;
        for (Slot slot : menu.slots) {
            if (slot.container instanceof ControllerStorageContainer storage) {
                limit = storage.getSlotLimit();
                break;
            }
        }
        for (Slot slot : menu.slots) {
            if (!(slot instanceof ControllerStorageSlot) || !slot.mayPickup(player)) continue;
            if (((ControllerStorageContainer) slot.container).isSortingLocked(slot.getSlotIndex())) continue;
            targets.add(slot);
            ItemStack remaining = slot.getItem().copy();
            if (remaining.isEmpty()) continue;
            List<ItemStack> bucket = byItem.computeIfAbsent(remaining.getItem(), ignored -> new ArrayList<>());
            for (int i = 0, n = bucket.size(); i < n; i++) {
                ItemStack existing = bucket.get(i);
                if (!ItemStack.isSameItemSameComponents(existing, remaining)) continue;
                int moved = Math.min(limit - existing.getCount(), remaining.getCount());
                if (moved <= 0) continue;
                existing.grow(moved);
                remaining.shrink(moved);
                if (remaining.isEmpty()) break;
            }
            if (!remaining.isEmpty()) {
                bucket.add(remaining);
                stacks.add(remaining);
            }
        }
        // Older saves can hold stacks above the current per-slot limit; never sort them into fewer slots
        // than they need, or items would be lost.
        if (stacks.size() > targets.size()) return false;
        List<SortEntry> sorted = new ArrayList<>(stacks.size());
        for (int i = 0, n = stacks.size(); i < n; i++) {
            ItemStack stack = stacks.get(i);
            sorted.add(new SortEntry(stack, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                    stack.getHoverName().getString()));
        }
        sorted.sort(Comparator.comparing(SortEntry::itemId)
                .thenComparing(SortEntry::displayName)
                .thenComparing(Comparator.comparingInt((SortEntry entry) -> entry.stack().getCount()).reversed()));
        for (int i = 0; i < targets.size(); i++) {
            targets.get(i).set(i < sorted.size() ? sorted.get(i).stack() : ItemStack.EMPTY);
        }
        menu.broadcastChanges();
        return true;
    }
}
