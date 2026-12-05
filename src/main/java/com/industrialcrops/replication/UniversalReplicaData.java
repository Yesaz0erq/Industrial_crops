package com.industrialcrops.replication;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Persistent mirrored-state data and the short-lived virtual-world context. */
public final class UniversalReplicaData {
    private static final String MARKER = "IndustrialCropsUniversalReplica";
    private static final String MIRRORED_STATE = "IndustrialCropsMirroredState";
    private static final String FE_VALIDATED = "IndustrialCropsFeValidated";
    private static final AtomicInteger ACTIVE_DEPTH = new AtomicInteger();
    private static final ThreadLocal<Frame> ACTIVE = new ThreadLocal<>();
    private static final Map<AbstractContainerMenu, MenuFrame> REPLICA_MENUS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile boolean hasReplicaMenus;
    private static final Map<BlockEntity, CachedMirroredState> MIRRORED_STATE_CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final java.util.concurrent.ConcurrentLinkedQueue<BlockEntity> PENDING_CLIENT_MIRRORS =
            new java.util.concurrent.ConcurrentLinkedQueue<>();
    private static final WeakHashMap<BlockEntity, Boolean> CLIENT_RENDER_MIRRORS = new WeakHashMap<>();
    private static volatile boolean hasClientMirrors;

    private UniversalReplicaData() {
    }

    public static void registerClientMirror(BlockEntity entity) {
        PENDING_CLIENT_MIRRORS.add(entity);
        hasClientMirrors = true;
    }

    /** Render-thread-only lock-free lookup for synced client replica BlockEntities. */
    public static boolean isTrackedClientMirror(BlockEntity entity) {
        if (!hasClientMirrors) {
            return false;
        }
        BlockEntity pending;
        while ((pending = PENDING_CLIENT_MIRRORS.poll()) != null) {
            CLIENT_RENDER_MIRRORS.put(pending, Boolean.TRUE);
        }
        return CLIENT_RENDER_MIRRORS.containsKey(entity);
    }

    public static void setMirroredState(BlockEntity entity, BlockState state) {
        CompoundTag data = entity.getPersistentData();
        CompoundTag stateTag = NbtUtils.writeBlockState(state);
        data.putBoolean(MARKER, true);
        data.put(MIRRORED_STATE, stateTag);
        MIRRORED_STATE_CACHE.put(entity, new CachedMirroredState(stateTag, state));
        Level level = entity.getLevel();
        if (level != null && level.isClientSide()) {
            registerClientMirror(entity);
        }
        setEntityStateWhenValid(entity, state);
        entity.setChanged();
    }

    public static void markFeValidated(BlockEntity entity) {
        entity.getPersistentData().putBoolean(FE_VALIDATED, true);
        entity.setChanged();
    }

    public static @Nullable BlockState getMirroredStateOrNull(Level level, BlockEntity entity) {
        CompoundTag data = entity.getPersistentData();
        if (!data.getBoolean(MARKER) || !data.getBoolean(FE_VALIDATED)) {
            return null;
        }
        Tag raw = data.get(MIRRORED_STATE);
        if (!(raw instanceof CompoundTag stateTag)) {
            return null;
        }
        CachedMirroredState cached = MIRRORED_STATE_CACHE.get(entity);
        if (cached != null && cached.stateTag == stateTag) {
            return cached.state;
        }
        BlockState parsed = NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), stateTag);
        MIRRORED_STATE_CACHE.put(entity, new CachedMirroredState(stateTag, parsed));
        return parsed;
    }

    public static Optional<BlockState> getMirroredState(Level level, BlockEntity entity) {
        return Optional.ofNullable(getMirroredStateOrNull(level, entity));
    }

    public static BlockState getMirroredStateFromTag(Level level, CompoundTag entityTag) {
        CompoundTag data = entityTag.getCompound("NeoForgeData");
        return getMirroredState(level, data).orElseThrow(
                () -> new IllegalArgumentException("Missing mirrored block state in universal replica payload"));
    }

    private static Optional<BlockState> getMirroredState(Level level, CompoundTag data) {
        if (!data.getBoolean(MARKER)
                || !data.getBoolean(FE_VALIDATED)
                || !data.contains(MIRRORED_STATE, CompoundTag.TAG_COMPOUND)) {
            return Optional.empty();
        }
        return Optional.of(NbtUtils.readBlockState(
                level.holderLookup(Registries.BLOCK),
                data.getCompound(MIRRORED_STATE)
        ));
    }

    public static boolean isReplica(BlockEntity entity) {
        CompoundTag data = entity.getPersistentData();
        return data.getBoolean(MARKER) && data.getBoolean(FE_VALIDATED);
    }

    public static boolean hasUnvalidatedReplicaMarker(BlockEntity entity) {
        CompoundTag data = entity.getPersistentData();
        return data.getBoolean(MARKER) && !data.getBoolean(FE_VALIDATED);
    }

    public static boolean hasTrackedMenus() {
        return hasReplicaMenus;
    }

    private static void putReplicaMenu(AbstractContainerMenu menu, MenuFrame frame) {
        synchronized (REPLICA_MENUS) {
            REPLICA_MENUS.put(menu, frame);
            hasReplicaMenus = true;
        }
    }

    private static void removeReplicaMenu(AbstractContainerMenu menu) {
        synchronized (REPLICA_MENUS) {
            REPLICA_MENUS.remove(menu);
            if (REPLICA_MENUS.isEmpty()) {
                hasReplicaMenus = false;
            }
        }
    }

    private static @Nullable MenuFrame getReplicaMenu(AbstractContainerMenu menu) {
        if (!hasReplicaMenus) {
            return null;
        }
        synchronized (REPLICA_MENUS) {
            MenuFrame frame = REPLICA_MENUS.get(menu);
            if (frame == null && REPLICA_MENUS.isEmpty()) {
                hasReplicaMenus = false;
            }
            return frame;
        }
    }

    public static void registerMenu(AbstractContainerMenu menu, Level level, BlockPos pos,
            BlockEntity entity) {
        if (menu != null && getMirroredStateOrNull(level, entity) != null) {
            putReplicaMenu(menu, new MenuFrame(level, pos.immutable(), entity));
        }
    }

    public static void registerActiveMenu(AbstractContainerMenu menu) {
        if (menu == null || ACTIVE_DEPTH.get() == 0) {
            return;
        }
        Frame frame = ACTIVE.get();
        if (frame == null) {
            return;
        }
        putReplicaMenu(menu, new MenuFrame(frame.level, frame.pos, frame.entity));
    }

    public static boolean checkMenuValidity(AbstractContainerMenu menu, Player player) {
        return checkMenuValidity(menu, player, () -> menu.stillValid(player));
    }

    /** Preserves other mods' menu checks when no live replica owns this menu. */
    public static boolean checkMenuValidity(AbstractContainerMenu menu, Player player,
            BooleanSupplier original) {
        MenuFrame frame = getReplicaMenu(menu);
        if (frame == null) {
            return original.getAsBoolean();
        }
        if (frame.entity.isRemoved() || frame.level.getBlockEntity(frame.pos) != frame.entity) {
            removeReplicaMenu(menu);
            return original.getAsBoolean();
        }
        boolean valid = player.level() == frame.level
                && frame.level.getBlockState(frame.pos).is(com.industrialcrops.registry.CarroteBlocks.UNIVERSAL_REPLICATION_DEVICE.get())
                && player.distanceToSqr(
                        frame.pos.getX() + 0.5D,
                        frame.pos.getY() + 0.5D,
                        frame.pos.getZ() + 0.5D) <= 64.0D
                && getMirroredStateOrNull(frame.level, frame.entity) != null;
        if (!valid) {
            removeReplicaMenu(menu);
        }
        return valid;
    }

    public static void broadcastMenuChanges(AbstractContainerMenu menu) {
        broadcastMenuChanges(menu, menu::broadcastChanges);
    }

    /** Runs the complete broadcast operation inside the replica's virtual state. */
    public static void broadcastMenuChanges(AbstractContainerMenu menu, Runnable original) {
        MenuFrame frame = getReplicaMenu(menu);
        if (frame == null) {
            original.run();
            return;
        }
        if (frame.entity.isRemoved() || frame.level.getBlockEntity(frame.pos) != frame.entity) {
            removeReplicaMenu(menu);
            original.run();
            return;
        }
        BlockState state = getMirroredStateOrNull(frame.level, frame.entity);
        if (state != null) {
            run(frame.level, frame.pos, frame.entity, state, original);
        } else {
            removeReplicaMenu(menu);
        }
    }

    public static <T> T call(Level level, BlockPos pos, BlockEntity entity, BlockState mirroredState,
            Supplier<T> action) {
        Frame previous = ACTIVE.get();
        Frame frame = new Frame(previous, level, pos.immutable(), entity, mirroredState);
        ACTIVE.set(frame);
        ACTIVE_DEPTH.incrementAndGet();
        setEntityStateWhenValid(entity, mirroredState);
        try {
            return action.get();
        } finally {
            ACTIVE_DEPTH.decrementAndGet();
            if (previous == null) {
                ACTIVE.remove();
            } else {
                ACTIVE.set(previous);
            }
            if (frame.dirty) {
                setMirroredState(entity, frame.mirroredState);
            }
        }
    }

    public static void run(Level level, BlockPos pos, BlockEntity entity, BlockState mirroredState,
            Runnable action) {
        Frame previous = ACTIVE.get();
        Frame frame = new Frame(previous, level, pos.immutable(), entity, mirroredState);
        ACTIVE.set(frame);
        ACTIVE_DEPTH.incrementAndGet();
        setEntityStateWhenValid(entity, mirroredState);
        try {
            action.run();
        } finally {
            ACTIVE_DEPTH.decrementAndGet();
            if (previous == null) {
                ACTIVE.remove();
            } else {
                ACTIVE.set(previous);
            }
            if (frame.dirty) {
                setMirroredState(entity, frame.mirroredState);
            }
        }
    }

    public static @Nullable BlockState virtualStateOrNull(Level level, BlockPos pos) {
        if (ACTIVE_DEPTH.get() == 0) {
            return null;
        }
        Frame frame = ACTIVE.get();
        return frame != null && frame.level == level && frame.pos.equals(pos) ? frame.mirroredState : null;
    }

    public static Optional<BlockState> virtualState(Level level, BlockPos pos) {
        return Optional.ofNullable(virtualStateOrNull(level, pos));
    }

    public static boolean captureStateChange(Level level, BlockPos pos, BlockState newState) {
        if (ACTIVE_DEPTH.get() == 0) {
            return false;
        }
        Frame frame = ACTIVE.get();
        if (frame == null || frame.level != level || !frame.pos.equals(pos)) {
            return false;
        }
        // Keep the outer device in the world. State changes of the emulated
        // machine (for example furnace "lit") are retained as virtual state.
        if (newState.is(frame.mirroredState.getBlock()) && !newState.equals(frame.mirroredState)) {
            frame.mirroredState = newState;
            frame.dirty = true;
            setEntityStateWhenValid(frame.entity, newState);
            frame.entity.setChanged();
        }
        return true;
    }

    private static void setEntityStateWhenValid(BlockEntity entity, BlockState state) {
        // A functional block without a block entity (for example a lever or
        // crafting table) uses our placeholder BE only as storage. Giving that
        // placeholder the mirrored state fails BlockEntity validation and was
        // the cause of the reported server crash.
        if (entity.getBlockState() != state && entity.getType().isValid(state)) {
            entity.setBlockState(state);
        }
    }

    private static final class Frame {
        private final @Nullable Frame parent;
        private final Level level;
        private final BlockPos pos;
        private final BlockEntity entity;
        private BlockState mirroredState;
        private boolean dirty;

        private Frame(@Nullable Frame parent, Level level, BlockPos pos, BlockEntity entity, BlockState mirroredState) {
            this.parent = parent;
            this.level = level;
            this.pos = pos;
            this.entity = entity;
            this.mirroredState = mirroredState;
        }
    }

    private record CachedMirroredState(CompoundTag stateTag, BlockState state) {
    }

    private record MenuFrame(Level level, BlockPos pos, BlockEntity entity) {
    }
}
