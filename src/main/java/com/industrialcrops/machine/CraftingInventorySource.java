package com.industrialcrops.machine;

import com.industrialcrops.block.entity.*;
import java.util.*;
import java.util.function.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

/** Slot adapters are restricted to this mod's storage; arbitrary capabilities cannot break the transaction. */
public final class CraftingInventorySource {
    private static final int MAX_SLOTS = 8192;
    private static final Direction[] DIRECTIONS = Direction.values();

    public record Slot(Supplier<ItemStack> read, IntFunction<ItemStack> extract, Consumer<ItemStack> restore) {}

    private enum Mode { EMPTY, ADVANCED, DRIVES, TERMINAL }

    private final Mode mode;
    private final int totalSlots;
    private @Nullable AdvancedIndustrialStorageBlockEntity advancedStorage;
    private @Nullable List<ItemStackHandler> driveHandlers;
    private int @Nullable [] driveSlotOffsets;
    private @Nullable ItemNetworkTerminalBlockEntity terminal;
    private @Nullable List<ItemStack> terminalKeys;

    public static boolean supported(@Nullable BlockEntity be) {
        return be instanceof BasicControlDeviceBlockEntity
                || be instanceof AdvancedIndustrialStorageBlockEntity
                || be instanceof ItemNetworkTerminalBlockEntity;
    }

    /** Finds the nearest supported storage block entity within radius by scanning loaded chunks' BE maps. */
    public static @Nullable BlockEntity findNearestSupported(Level level, BlockPos origin, int radius) {
        int minCx = (origin.getX() - radius) >> 4;
        int maxCx = (origin.getX() + radius) >> 4;
        int minCz = (origin.getZ() - radius) >> 4;
        int maxCz = (origin.getZ() + radius) >> 4;
        double maxDistSqr = (double) radius * radius;
        BlockEntity nearest = null;
        double best = maxDistSqr + 1.0D;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!supported(be)) continue;
                    double d = be.getBlockPos().distSqr(origin);
                    if (d <= maxDistSqr && d < best) {
                        nearest = be;
                        best = d;
                    }
                }
            }
        }
        return nearest;
    }

    /** Directly extracts up to maxAmount of the first stack matching predicate without building a full snapshot. */
    public static ItemStack extractFirstMatching(BlockEntity be, Predicate<ItemStack> predicate, int maxAmount) {
        if (be == null || maxAmount <= 0) return ItemStack.EMPTY;
        if (be instanceof ReinforcedControlDeviceBlockEntity) {
            List<ItemStackHandler> drives = collectDriveHandlers(be, true);
            if (!drives.isEmpty()) return extractFromDrives(drives, predicate, maxAmount);
        }
        if (be instanceof AdvancedIndustrialStorageBlockEntity storage) {
            int unlocked = Math.min(MAX_SLOTS, storage.getUnlockedStorageSlots());
            for (int i = 0; i < unlocked; i++) {
                ItemStack stack = storage.getStorageStack(i);
                if (!stack.isEmpty() && predicate.test(stack)) {
                    ItemStack extracted = storage.extractFromStorageSlot(i, Math.min(maxAmount, stack.getCount()));
                    if (!extracted.isEmpty()) return extracted;
                }
            }
            return ItemStack.EMPTY;
        }
        if (be instanceof BasicControlDeviceBlockEntity basic && basic.getLevel() != null) {
            List<ItemStackHandler> drives = collectDriveHandlers(basic, false);
            return extractFromDrives(drives, predicate, maxAmount);
        }
        if (be instanceof ItemNetworkTerminalBlockEntity term) {
            int count = Math.min(MAX_SLOTS, term.size());
            for (int i = 0; i < count; i++) {
                ItemStack display = term.displayStack(i);
                if (!display.isEmpty() && predicate.test(display)) {
                    ItemStack extracted = term.craftingExtract(display, maxAmount);
                    if (!extracted.isEmpty()) return extracted;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack extractFromDrives(List<ItemStackHandler> drives, Predicate<ItemStack> predicate, int maxAmount) {
        int remainingSlots = MAX_SLOTS;
        for (int d = 0, size = drives.size(); d < size && remainingSlots > 0; d++) {
            ItemStackHandler handler = drives.get(d);
            int limit = Math.min(handler.getSlots(), remainingSlots);
            for (int i = 0; i < limit; i++) {
                ItemStack stack = handler.getStackInSlot(i);
                if (!stack.isEmpty() && predicate.test(stack)) {
                    ItemStack extracted = handler.extractItem(i, Math.min(maxAmount, stack.getCount()), false);
                    if (!extracted.isEmpty()) return extracted;
                }
            }
            remainingSlots -= limit;
        }
        return ItemStack.EMPTY;
    }

    public CraftingInventorySource(BlockEntity be) {
        if (be instanceof ReinforcedControlDeviceBlockEntity) {
            List<ItemStackHandler> drives = collectDriveHandlers(be, true);
            if (!drives.isEmpty()) {
                this.mode = Mode.DRIVES;
                this.driveHandlers = drives;
                this.driveSlotOffsets = buildDriveOffsets(drives);
                this.totalSlots = this.driveSlotOffsets[drives.size()];
                return;
            }
        }
        if (be instanceof AdvancedIndustrialStorageBlockEntity storage) {
            this.mode = Mode.ADVANCED;
            this.advancedStorage = storage;
            this.totalSlots = Math.min(MAX_SLOTS, storage.getUnlockedStorageSlots());
        } else if (be instanceof BasicControlDeviceBlockEntity basic && basic.getLevel() != null) {
            List<ItemStackHandler> drives = collectDriveHandlers(basic, false);
            if (!drives.isEmpty()) {
                this.mode = Mode.DRIVES;
                this.driveHandlers = drives;
                this.driveSlotOffsets = buildDriveOffsets(drives);
                this.totalSlots = this.driveSlotOffsets[drives.size()];
            } else {
                this.mode = Mode.EMPTY;
                this.totalSlots = 0;
            }
        } else if (be instanceof ItemNetworkTerminalBlockEntity term) {
            this.mode = Mode.TERMINAL;
            this.terminal = term;
            int count = Math.min(MAX_SLOTS, term.size());
            List<ItemStack> keys = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                keys.add(term.displayStack(i).copy());
            }
            this.terminalKeys = keys;
            this.totalSlots = count;
        } else {
            this.mode = Mode.EMPTY;
            this.totalSlots = 0;
        }
    }

    private static int[] buildDriveOffsets(List<ItemStackHandler> drives) {
        int[] offsets = new int[drives.size() + 1];
        int total = 0;
        for (int i = 0; i < drives.size(); i++) {
            int add = Math.min(drives.get(i).getSlots(), MAX_SLOTS - total);
            total += Math.max(0, add);
            offsets[i + 1] = total;
        }
        return offsets;
    }

    private static List<ItemStackHandler> collectDriveHandlers(BlockEntity controller, boolean reinforced) {
        Level level = controller.getLevel();
        if (level == null) return List.of();
        List<ItemStackHandler> result = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        queue.add(controller.getBlockPos());
        visited.add(controller.getBlockPos());
        int totalSlots = 0;
        while (!queue.isEmpty() && visited.size() < 4096 && totalSlots < MAX_SLOTS) {
            BlockPos pos = queue.removeFirst();
            for (Direction direction : DIRECTIONS) {
                BlockPos next = pos.relative(direction);
                if (!visited.add(next) || !level.hasChunkAt(next)) continue;
                BlockState state = level.getBlockState(next);
                if (!state.hasBlockEntity()) continue;
                BlockEntity drive = level.getBlockEntity(next);
                ItemStackHandler inventory = null;
                if (reinforced && drive instanceof ReinforcedIndustrialStorageArrayBlockEntity array) inventory = array.getInventory();
                if (!reinforced && drive instanceof BasicCropStorageArrayBlockEntity array) inventory = array.getInventory();
                if (inventory == null) continue;
                queue.add(next);
                result.add(inventory);
                totalSlots += inventory.getSlots();
                if (totalSlots >= MAX_SLOTS) break;
            }
        }
        return result;
    }

    private ItemStack readSlot(int index) {
        return switch (mode) {
            case EMPTY -> ItemStack.EMPTY;
            case ADVANCED -> advancedStorage.getStorageStack(index);
            case TERMINAL -> terminal.craftingStored(terminalKeys.get(index));
            case DRIVES -> {
                int driveIdx = findDrive(index);
                yield driveHandlers.get(driveIdx).getStackInSlot(index - driveSlotOffsets[driveIdx]);
            }
        };
    }

    private ItemStack extractSlot(int index, int amount) {
        return switch (mode) {
            case EMPTY -> ItemStack.EMPTY;
            case ADVANCED -> advancedStorage.extractFromStorageSlot(index, amount);
            case TERMINAL -> terminal.craftingExtract(terminalKeys.get(index), amount);
            case DRIVES -> {
                int driveIdx = findDrive(index);
                yield driveHandlers.get(driveIdx).extractItem(index - driveSlotOffsets[driveIdx], amount, false);
            }
        };
    }

    private void restoreSlot(int index, ItemStack stack) {
        switch (mode) {
            case EMPTY -> { }
            case ADVANCED -> advancedStorage.insertIntoStorageSlot(index, stack);
            case TERMINAL -> terminal.addGenerated(stack, stack.getCount());
            case DRIVES -> {
                int driveIdx = findDrive(index);
                driveHandlers.get(driveIdx).insertItem(index - driveSlotOffsets[driveIdx], stack, false);
            }
        }
    }

    private int findDrive(int slotIndex) {
        int low = 0, high = driveHandlers.size() - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            if (slotIndex < driveSlotOffsets[mid]) high = mid - 1;
            else if (slotIndex >= driveSlotOffsets[mid + 1]) low = mid + 1;
            else return mid;
        }
        return 0;
    }

    public List<ItemStack> snapshot() {
        if (totalSlots == 0) return List.of();
        List<ItemStack> result = new ArrayList<>(totalSlots);
        switch (mode) {
            case EMPTY -> { }
            case ADVANCED -> {
                for (int i = 0; i < totalSlots; i++) {
                    ItemStack stack = advancedStorage.getStorageStack(i);
                    result.add(stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
                }
            }
            case DRIVES -> {
                for (int d = 0; d < driveHandlers.size(); d++) {
                    ItemStackHandler h = driveHandlers.get(d);
                    int count = driveSlotOffsets[d + 1] - driveSlotOffsets[d];
                    for (int s = 0; s < count; s++) {
                        ItemStack stack = h.getStackInSlot(s);
                        result.add(stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
                    }
                }
            }
            case TERMINAL -> {
                for (int i = 0; i < totalSlots; i++) {
                    ItemStack stack = terminal.craftingStored(terminalKeys.get(i));
                    result.add(stack.isEmpty() ? ItemStack.EMPTY : stack.copy());
                }
            }
        }
        return result;
    }

    public boolean commit(List<ItemStack> items) {
        if (items.size() != totalSlots) return false;
        for (int i = 0; i < totalSlots; i++) {
            ItemStack required = items.get(i);
            if (required.isEmpty()) continue;
            ItemStack current = readSlot(i);
            if (!ItemStack.isSameItemSameComponents(required, current) || current.getCount() < required.getCount()) return false;
        }
        List<ItemStack> taken = new ArrayList<>(totalSlots);
        for (int i = 0; i < totalSlots; i++) {
            ItemStack required = items.get(i);
            if (required.isEmpty()) {
                taken.add(ItemStack.EMPTY);
                continue;
            }
            ItemStack extracted = ItemStack.EMPTY;
            int remaining = required.getCount();
            while (remaining > 0) {
                ItemStack part = extractSlot(i, remaining);
                if (part.isEmpty()) break;
                if (extracted.isEmpty()) extracted = part.copy(); else extracted.grow(part.getCount());
                remaining -= part.getCount();
            }
            taken.add(extracted);
            if (!ItemStack.isSameItemSameComponents(required, extracted) || required.getCount() != extracted.getCount()) {
                for (int j = 0; j < taken.size(); j++) {
                    if (!taken.get(j).isEmpty()) restoreSlot(j, taken.get(j));
                }
                return false;
            }
        }
        return true;
    }
}
