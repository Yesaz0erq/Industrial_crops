package com.industrialcrops.block.entity;

import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.IItemHandler;

/** A stable capability reference backed by the same loaded storage pages as the controller menu. */
public final class ConnectedStoragePort<T extends BlockEntity> implements IItemHandler {
    private static final AtomicLong TOPOLOGY = new AtomicLong();
    private static final IItemHandler[] EMPTY_HANDLERS = new IItemHandler[0];
    private final BlockEntity owner;
    private final int pageSize;
    private final Supplier<List<T>> findDrives;
    private final Function<T, IItemHandler> inventory;
    private final IItemHandler fallback;
    private final IntSupplier fallbackSlots;
    private long version = -1;
    private long lastChunkCheck = Long.MIN_VALUE;
    private long[] watchedChunkKeys = new long[8];
    private boolean[] watchedChunkLoaded = new boolean[8];
    private int watchedChunkCount;
    private List<T> drives = List.of();
    private IItemHandler[] driveHandlers = EMPTY_HANDLERS;
    private final Set<IItemHandler> backings = Collections.newSetFromMap(new IdentityHashMap<>());

    ConnectedStoragePort(BlockEntity owner, int pageSize, Supplier<List<T>> findDrives,
                         Function<T, IItemHandler> inventory, IItemHandler fallback, IntSupplier fallbackSlots) {
        this.owner = owner;
        this.pageSize = pageSize;
        this.findDrives = findDrives;
        this.inventory = inventory;
        this.fallback = fallback;
        this.fallbackSlots = fallbackSlots;
    }

    // A drive added or removed anywhere in a connected chain can change its available pages.
    static void topologyChanged() { TOPOLOGY.incrementAndGet(); }

    private boolean accessible() {
        Level level = owner.getLevel();
        return !owner.isRemoved() && level != null && level.hasChunkAt(owner.getBlockPos());
    }

    private boolean chunkAvailabilityChanged(Level level) {
        long tick = level.getGameTime();
        if (tick == lastChunkCheck) return false;
        lastChunkCheck = tick;
        for (int i = 0; i < watchedChunkCount; i++) {
            long key = watchedChunkKeys[i];
            if (level.hasChunk(ChunkPos.getX(key), ChunkPos.getZ(key)) != watchedChunkLoaded[i]) return true;
        }
        return false;
    }

    private void watchChunk(Level level, int chunkX, int chunkZ) {
        long key = ChunkPos.asLong(chunkX, chunkZ);
        for (int i = 0; i < watchedChunkCount; i++) {
            if (watchedChunkKeys[i] == key) return;
        }
        if (watchedChunkCount == watchedChunkKeys.length) {
            int nextSize = watchedChunkKeys.length << 1;
            watchedChunkKeys = Arrays.copyOf(watchedChunkKeys, nextSize);
            watchedChunkLoaded = Arrays.copyOf(watchedChunkLoaded, nextSize);
        }
        watchedChunkKeys[watchedChunkCount] = key;
        watchedChunkLoaded[watchedChunkCount] = level.hasChunk(chunkX, chunkZ);
        watchedChunkCount++;
    }

    private void watchAdjacentChunks(Level level, BlockPos pos) {
        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;
        watchChunk(level, chunkX, chunkZ);
        int localX = pos.getX() & 15;
        int localZ = pos.getZ() & 15;
        if (localX == 0) watchChunk(level, chunkX - 1, chunkZ);
        else if (localX == 15) watchChunk(level, chunkX + 1, chunkZ);
        if (localZ == 0) watchChunk(level, chunkX, chunkZ - 1);
        else if (localZ == 15) watchChunk(level, chunkX, chunkZ + 1);
    }

    private void refreshIfNeeded(Level level) {
        long current = TOPOLOGY.get();
        if (version != current || chunkAvailabilityChanged(level)) {
            drives = findDrives.get();
            watchedChunkCount = 0;
            watchAdjacentChunks(level, owner.getBlockPos());
            for (int i = 0, size = drives.size(); i < size; i++) {
                watchAdjacentChunks(level, drives.get(i).getBlockPos());
            }
            lastChunkCheck = level.getGameTime();
            backings.clear();
            if (drives.isEmpty()) {
                driveHandlers = EMPTY_HANDLERS;
                if (fallback != null) backings.add(fallback);
            } else {
                IItemHandler[] handlers = new IItemHandler[drives.size()];
                for (int i = 0; i < handlers.length; i++) {
                    IItemHandler h = inventory.apply(drives.get(i));
                    handlers[i] = h;
                    backings.add(h);
                }
                driveHandlers = handlers;
            }
            version = current;
        }
    }

    List<T> components() {
        if (!accessible()) return List.of();
        refreshIfNeeded(owner.getLevel());
        return drives;
    }

    private IItemHandler[] activeHandlers() {
        if (!accessible()) return null;
        refreshIfNeeded(owner.getLevel());
        return driveHandlers;
    }

    private Set<IItemHandler> backingHandlers() {
        if (!accessible()) return Set.of();
        refreshIfNeeded(owner.getLevel());
        return backings;
    }

    /** Controllers can expose the same physical slots as another controller or one of their drives. */
    public static boolean sharesStorage(IItemHandler first, IItemHandler second) {
        if (first == second) return true;
        if (first instanceof ConnectedStoragePort<?> a) {
            Set<IItemHandler> aBackings = a.backingHandlers();
            if (second instanceof ConnectedStoragePort<?> b) {
                Set<IItemHandler> bBackings = b.backingHandlers();
                return !Collections.disjoint(aBackings, bBackings);
            }
            return aBackings.contains(second);
        }
        return second instanceof ConnectedStoragePort<?> b && b.backingHandlers().contains(first);
    }

    @Override public int getSlots() {
        IItemHandler[] handlers = activeHandlers();
        if (handlers == null) return 0;
        return handlers.length == 0 ? fallbackSlots.getAsInt() : handlers.length * pageSize;
    }

    @Override public ItemStack getStackInSlot(int slot) {
        if (slot < 0) return ItemStack.EMPTY;
        IItemHandler[] handlers = activeHandlers();
        if (handlers == null) return ItemStack.EMPTY;
        if (handlers.length == 0) {
            return fallback != null && slot < fallbackSlots.getAsInt() ? fallback.getStackInSlot(slot) : ItemStack.EMPTY;
        }
        int page = slot / pageSize;
        return page < handlers.length ? handlers[page].getStackInSlot(slot - page * pageSize) : ItemStack.EMPTY;
    }

    @Override public int getSlotLimit(int slot) {
        if (slot < 0) return 0;
        IItemHandler[] handlers = activeHandlers();
        if (handlers == null) return 0;
        if (handlers.length == 0) {
            return fallback != null && slot < fallbackSlots.getAsInt() ? fallback.getSlotLimit(slot) : 0;
        }
        int page = slot / pageSize;
        return page < handlers.length ? handlers[page].getSlotLimit(slot - page * pageSize) : 0;
    }

    @Override public boolean isItemValid(int slot, ItemStack stack) {
        if (slot < 0) return false;
        IItemHandler[] handlers = activeHandlers();
        if (handlers == null) return false;
        if (handlers.length == 0) {
            return fallback != null && slot < fallbackSlots.getAsInt() && fallback.isItemValid(slot, stack);
        }
        int page = slot / pageSize;
        return page < handlers.length && handlers[page].isItemValid(slot - page * pageSize, stack);
    }

    @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (slot < 0) return stack;
        IItemHandler[] handlers = activeHandlers();
        if (handlers == null) return stack;
        if (handlers.length == 0) {
            return fallback != null && slot < fallbackSlots.getAsInt() ? fallback.insertItem(slot, stack, simulate) : stack;
        }
        int page = slot / pageSize;
        return page < handlers.length ? handlers[page].insertItem(slot - page * pageSize, stack, simulate) : stack;
    }

    @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot < 0) return ItemStack.EMPTY;
        IItemHandler[] handlers = activeHandlers();
        if (handlers == null) return ItemStack.EMPTY;
        if (handlers.length == 0) {
            return fallback != null && slot < fallbackSlots.getAsInt() ? fallback.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }
        int page = slot / pageSize;
        return page < handlers.length ? handlers[page].extractItem(slot - page * pageSize, amount, simulate) : ItemStack.EMPTY;
    }
}
