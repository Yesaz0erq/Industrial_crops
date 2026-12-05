package com.industrialcrops.basic_pipe;

import com.industrialcrops.registry.ModBlocks;
import com.industrialcrops.block.entity.ConnectedStoragePort;
import com.industrialcrops.block.entity.TransportPipeBlockEntity;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

public final class PipeTransferUtil {
    private static final int BASIC_TRANSFER_RATE = 4;
    private static final int REINFORCED_TRANSFER_RATE = 8;
    private static final int ADVANCED_TRANSFER_RATE = 16;
    private static final long TICK_INTERVAL = 8L;
    private static final AtomicLong TOPOLOGY_VERSION = new AtomicLong();

    private PipeTransferUtil() {
    }

    public static void topologyChanged() {
        TOPOLOGY_VERSION.incrementAndGet();
    }

    public static void tickOutputPipe(Level level, BlockPos basic_pipePos, BlockState basic_pipeState) {
        tickOutputPipe(level, basic_pipePos, basic_pipeState, null);
    }

    public static void tickOutputPipe(Level level, BlockPos basic_pipePos, BlockState basic_pipeState,
            @Nullable TransportPipeBlockEntity pipeEntity) {
        if (isApPipe(basic_pipeState)) {
            tickApOutput(level, basic_pipePos, pipeEntity);
            return;
        }
        long phase = Math.floorMod(basic_pipePos.asLong(), TICK_INTERVAL);
        if (level.getGameTime() % TICK_INTERVAL != phase) {
            return;
        }

        List<HandlerEndpoint> sources = getAdjacentEndpoints(level, basic_pipePos);
        if (sources.isEmpty()) {
            return;
        }

        int transferRate = getTransferRate(basic_pipeState);
        List<HandlerEndpoint> targets = null;

        for (HandlerEndpoint source : sources) {
            IItemHandler sourceHandler = source.handler();
            int slots = sourceHandler.getSlots();
            for (int slot = 0; slot < slots; slot++) {
                if (sourceHandler.getStackInSlot(slot).isEmpty()) {
                    continue;
                }
                ItemStack candidateStack = sourceHandler.extractItem(slot, transferRate, true);
                if (candidateStack.isEmpty()) {
                    continue;
                }
                if (targets == null) {
                    targets = collectInputEndpoints(level, basic_pipePos, pipeEntity);
                    if (targets.isEmpty()) {
                        return;
                    }
                }
                for (HandlerEndpoint target : targets) {
                    if (sameInventory(source, target)) {
                        continue;
                    }

                    int accepted = getInsertableAmount(target.handler(), candidateStack);
                    if (accepted <= 0) {
                        continue;
                    }

                    ItemStack extracted = sourceHandler.extractItem(
                            slot,
                            Math.min(accepted, candidateStack.getCount()),
                            false
                    );
                    if (extracted.isEmpty()) {
                        continue;
                    }

                    ItemStack remainder = insert(target.handler(), extracted);
                    int inserted = extracted.getCount() - remainder.getCount();
                    returnUnaccepted(level, source.pos(), sourceHandler, slot, remainder);
                    if (inserted > 0) {
                        return;
                    }
                }
            }
        }
    }

    // ---- AP conduits ------------------------------------------------------------------------------

    private static final long AP_TICK_INTERVAL = 4L;
    /** Safety valve only: far beyond any real inventory, so no item type is ever capped in practice. */
    private static final int AP_CYCLE_BUDGET = 1 << 24;

    /**
     * AP output conduit: every 4 ticks, for each item type in the adjacent inventories, moves everything of
     * that type it can. Targets that already hold the type are filled first, so goods gather by type.
     */
    private static void tickApOutput(Level level, BlockPos pos, @Nullable TransportPipeBlockEntity pipeEntity) {
        if (level.getGameTime() % AP_TICK_INTERVAL != Math.floorMod(pos.asLong(), AP_TICK_INTERVAL)) return;
        List<HandlerEndpoint> sources = getAdjacentEndpoints(level, pos);
        if (sources.isEmpty()) return;

        List<HandlerEndpoint> targets = null;
        List<Set<ItemTypeKey>> targetHeldSets = null;
        int budget = AP_CYCLE_BUDGET;

        for (HandlerEndpoint source : sources) {
            IItemHandler sourceHandler = source.handler();
            int sourceSlots = sourceHandler.getSlots();
            Map<ItemTypeKey, List<Integer>> typeSlots = null;
            for (int slot = 0; slot < sourceSlots; slot++) {
                ItemStack stack = sourceHandler.getStackInSlot(slot);
                if (stack.isEmpty()) continue;
                if (typeSlots == null) typeSlots = new LinkedHashMap<>();
                ItemTypeKey probe = new ItemTypeKey(stack);
                List<Integer> slots = typeSlots.get(probe);
                if (slots == null) {
                    slots = new ArrayList<>();
                    typeSlots.put(new ItemTypeKey(stack.copyWithCount(1)), slots);
                }
                slots.add(slot);
            }
            if (typeSlots == null) continue;

            if (targets == null) {
                targets = collectInputEndpoints(level, pos, pipeEntity);
                if (targets.isEmpty()) return;
                targetHeldSets = new ArrayList<>(targets.size());
                for (int i = 0; i < targets.size(); i++) targetHeldSets.add(null);
            }

            int targetCount = targets.size();
            boolean[] validTarget = new boolean[targetCount];
            boolean anyValidTarget = false;
            for (int i = 0; i < targetCount; i++) {
                if (!sameInventory(source, targets.get(i))) {
                    validTarget[i] = true;
                    anyValidTarget = true;
                    if (targetHeldSets.get(i) == null) {
                        targetHeldSets.set(i, indexHeldTypes(targets.get(i).handler()));
                    }
                }
            }
            if (!anyValidTarget) continue;

            boolean[] preferred = new boolean[targetCount];
            for (var entry : typeSlots.entrySet()) {
                if (budget <= 0) return;
                ItemTypeKey typeKey = entry.getKey();
                List<Integer> slots = entry.getValue();
                for (int i = 0; i < targetCount; i++) {
                    preferred[i] = validTarget[i] && targetHeldSets.get(i).contains(typeKey);
                }
                for (int i = 0; i < targetCount; i++) {
                    if (!preferred[i]) continue;
                    HandlerEndpoint target = targets.get(i);
                    for (int slot : slots) {
                        budget -= drainSlot(level, source, slot, target.handler(), budget);
                        if (budget <= 0) return;
                    }
                }
                for (int i = 0; i < targetCount; i++) {
                    if (!validTarget[i] || preferred[i]) continue;
                    HandlerEndpoint target = targets.get(i);
                    int movedToTarget = 0;
                    for (int slot : slots) {
                        int moved = drainSlot(level, source, slot, target.handler(), budget);
                        movedToTarget += moved;
                        budget -= moved;
                        if (budget <= 0) return;
                    }
                    if (movedToTarget > 0) {
                        targetHeldSets.get(i).add(typeKey);
                    }
                }
            }
        }
    }

    private static Set<ItemTypeKey> indexHeldTypes(IItemHandler handler) {
        Set<ItemTypeKey> held = new HashSet<>();
        int slots = handler.getSlots();
        for (int slot = 0; slot < slots; slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                ItemTypeKey probe = new ItemTypeKey(stack);
                if (!held.contains(probe)) {
                    held.add(new ItemTypeKey(stack.copyWithCount(1)));
                }
            }
        }
        return held;
    }

    /** Moves as much of one source slot into the target as both allow; returns the number moved. */
    private static int drainSlot(Level level, HandlerEndpoint endpoint, int slot, IItemHandler target, int limit) {
        IItemHandler source = endpoint.handler();
        int moved = 0;
        while (moved < limit) {
            ItemStack offered = source.extractItem(slot, limit - moved, true);
            if (offered.isEmpty()) break;
            int accepted = getInsertableAmount(target, offered);
            if (accepted <= 0) break;
            int stockBefore = source.getStackInSlot(slot).getCount();
            ItemStack taken = source.extractItem(slot, accepted, false);
            if (taken.isEmpty()) break;
            ItemStack remainder = insert(target, taken);
            moved += taken.getCount() - remainder.getCount();
            if (!remainder.isEmpty()) {
                returnUnaccepted(level, endpoint.pos(), source, slot, remainder);
                break;
            }
            // Two faces of an external multiblock can wrap the same slots in different handlers.
            if (slot >= source.getSlots() || source.getStackInSlot(slot).getCount() >= stockBefore) break;
        }
        return moved;
    }

    public static boolean isApPipe(BlockState state) {
        return state.is(ModBlocks.AP_CONDUIT.get()) || state.is(ModBlocks.AP_INPUT_CONDUIT.get())
                || state.is(ModBlocks.AP_OUTPUT_CONDUIT.get());
    }

    public static boolean isPipe(BlockState state) {
        return isBasicPipe(state) || isReinforcedPipe(state) || isAdvancedPipe(state) || isApPipe(state)
                || state.is(ModBlocks.PIPE_SORTER.get());
    }

    public static boolean isInputPipe(BlockState state) {
        return state.is(ModBlocks.INPUT_PIPE.get())
                || state.is(ModBlocks.REINFORCED_INPUT_PIPE.get())
                || state.is(ModBlocks.ADVANCED_INPUT_PIPE.get())
                || state.is(ModBlocks.AP_INPUT_CONDUIT.get());
    }

    public static boolean isOutputPipe(BlockState state) {
        return state.is(ModBlocks.OUTPUT_PIPE.get())
                || state.is(ModBlocks.REINFORCED_OUTPUT_PIPE.get())
                || state.is(ModBlocks.ADVANCED_OUTPUT_PIPE.get())
                || state.is(ModBlocks.AP_OUTPUT_CONDUIT.get());
    }

    public static boolean canConnectEndpoint(LevelAccessor level, BlockPos pos, @Nullable Direction side) {
        if (!(level instanceof Level realLevel)) {
            return false;
        }
        return com.industrialcrops.util.ForgeCapabilityUtil.find(realLevel, ForgeCapabilities.ITEM_HANDLER, pos, side) != null;
    }

    private static List<HandlerEndpoint> collectInputEndpoints(Level level, BlockPos startPos,
            @Nullable TransportPipeBlockEntity pipeEntity) {
        List<Endpoint> endpoints;
        if (pipeEntity != null) {
            long version = TOPOLOGY_VERSION.get();
            List<Endpoint> cached = pipeEntity.getCachedEndpoints(version);
            if (cached != null) {
                endpoints = cached;
            } else {
                endpoints = discoverInputEndpoints(level, startPos);
                pipeEntity.setCachedEndpoints(version, endpoints);
            }
        } else {
            endpoints = discoverInputEndpoints(level, startPos);
        }

        List<HandlerEndpoint> handlers = new ArrayList<>(endpoints.size());
        for (Endpoint endpoint : endpoints) {
            if (!level.hasChunkAt(endpoint.pos())) {
                continue;
            }
            IItemHandler handler = com.industrialcrops.util.ForgeCapabilityUtil.find(level, ForgeCapabilities.ITEM_HANDLER, endpoint.pos(), endpoint.side());
            if (handler != null) {
                handlers.add(new HandlerEndpoint(endpoint.pos(), endpoint.side(), handler));
            }
        }
        return handlers;
    }

    private static List<Endpoint> discoverInputEndpoints(Level level, BlockPos startPos) {
        Set<Endpoint> endpoints = new LinkedHashSet<>();
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        BlockPos immutableStart = startPos.immutable();
        queue.add(immutableStart);
        visited.add(immutableStart);

        while (!queue.isEmpty()) {
            BlockPos current = queue.removeFirst();
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction).immutable();
                if (!visited.add(next) || !level.hasChunkAt(next)) {
                    continue;
                }

                BlockState nextState = level.getBlockState(next);
                if (nextState.is(ModBlocks.PIPE_SORTER.get())) {
                    endpoints.add(new Endpoint(next, direction.getOpposite()));
                    continue;
                }
                if (!isPipe(nextState)) {
                    continue;
                }

                queue.add(next);
                if (isInputPipe(nextState)) {
                    collectAdjacentEndpointKeys(level, next, endpoints);
                }
            }
        }
        return List.copyOf(endpoints);
    }

    private static List<HandlerEndpoint> getAdjacentEndpoints(Level level, BlockPos basic_pipePos) {
        List<HandlerEndpoint> endpoints = new ArrayList<>(Direction.values().length);
        for (Direction direction : Direction.values()) {
            BlockPos neighborPos = basic_pipePos.relative(direction);
            if (!level.hasChunkAt(neighborPos) || isPipe(level.getBlockState(neighborPos))) {
                continue;
            }
            Direction side = direction.getOpposite();
            IItemHandler handler = com.industrialcrops.util.ForgeCapabilityUtil.find(level, ForgeCapabilities.ITEM_HANDLER, neighborPos, side);
            if (handler != null) {
                endpoints.add(new HandlerEndpoint(neighborPos.immutable(), side, handler));
            }
        }
        return endpoints;
    }

    private static void collectAdjacentEndpointKeys(Level level, BlockPos basic_pipePos, Set<Endpoint> endpoints) {
        for (Direction direction : Direction.values()) {
            BlockPos neighborPos = basic_pipePos.relative(direction);
            if (level.hasChunkAt(neighborPos) && !isPipe(level.getBlockState(neighborPos))) {
                endpoints.add(new Endpoint(neighborPos.immutable(), direction.getOpposite()));
            }
        }
    }

    private static int getInsertableAmount(IItemHandler handler, ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }

        int original = stack.getCount();
        ItemStack remaining = stack;
        for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++) {
            remaining = handler.insertItem(slot, remaining, true);
        }
        return original - remaining.getCount();
    }

    private static ItemStack insert(IItemHandler handler, ItemStack stack) {
        ItemStack remaining = stack;
        for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++) {
            remaining = handler.insertItem(slot, remaining, false);
        }
        return remaining;
    }

    private static boolean sameInventory(HandlerEndpoint source, HandlerEndpoint target) {
        return source.pos().equals(target.pos()) || ConnectedStoragePort.sharesStorage(source.handler(), target.handler());
    }

    /** An output-only source can refuse a return if a target changes capacity after simulation. */
    public static void returnUnaccepted(Level level, BlockPos pos, IItemHandler source, int slot, ItemStack remainder) {
        if (remainder.isEmpty()) return;
        ItemStack unreturned = slot < source.getSlots() ? source.insertItem(slot, remainder, false) : remainder;
        if (!unreturned.isEmpty()) {
            net.minecraft.world.Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, unreturned);
        }
    }

    private static boolean isBasicPipe(BlockState state) {
        return state.is(ModBlocks.PIPE.get()) || state.is(ModBlocks.INPUT_PIPE.get()) || state.is(ModBlocks.OUTPUT_PIPE.get());
    }

    private static boolean isReinforcedPipe(BlockState state) {
        return state.is(ModBlocks.REINFORCED_PIPE.get()) || state.is(ModBlocks.REINFORCED_INPUT_PIPE.get()) || state.is(ModBlocks.REINFORCED_OUTPUT_PIPE.get());
    }

    private static boolean isAdvancedPipe(BlockState state) {
        return state.is(ModBlocks.ADVANCED_PIPE.get())
                || state.is(ModBlocks.ADVANCED_INPUT_PIPE.get())
                || state.is(ModBlocks.ADVANCED_OUTPUT_PIPE.get());
    }

    private static int getTransferRate(BlockState state) {
        if (isAdvancedPipe(state)) {
            return ADVANCED_TRANSFER_RATE;
        }
        return isReinforcedPipe(state) ? REINFORCED_TRANSFER_RATE : BASIC_TRANSFER_RATE;
    }

    public record Endpoint(BlockPos pos, @Nullable Direction side) {
    }

    private record HandlerEndpoint(BlockPos pos, @Nullable Direction side, IItemHandler handler) {
    }

    private static final class ItemTypeKey {
        private final ItemStack sample;
        private final int hash;

        private ItemTypeKey(ItemStack sample) {
            this.sample = sample;
            this.hash = 31 * System.identityHashCode(sample.getItem()) + Objects.hashCode(sample.getTag());
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object obj) {
            return this == obj || (obj instanceof ItemTypeKey other && ItemStack.isSameItemSameTags(sample, other.sample));
        }
    }
}
