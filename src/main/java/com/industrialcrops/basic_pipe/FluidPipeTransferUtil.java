package com.industrialcrops.basic_pipe;

import com.industrialcrops.block.entity.FluidPipeBlockEntity;
import com.industrialcrops.registry.ModBlocks;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/** Small, directional fluid network used by the gold fluid pipe. */
public final class FluidPipeTransferUtil {
    private static final int TRANSFER_RATE = 1_000;
    private static final long TICK_INTERVAL = 4L;
    private static final AtomicLong TOPOLOGY_VERSION = new AtomicLong();

    private FluidPipeTransferUtil() {
    }

    public static void topologyChanged() {
        TOPOLOGY_VERSION.incrementAndGet();
    }

    public static boolean isPipe(BlockState state) {
        return state.is(ModBlocks.GOLD_FLUID_PIPE.get());
    }

    public static boolean canConnectEndpoint(LevelAccessor level, BlockPos pos, @Nullable Direction side) {
        if (!(level instanceof Level realLevel) || !realLevel.hasChunkAt(pos)) return false;
        var blockEntity = realLevel.getBlockEntity(pos);
        return blockEntity != null && blockEntity.getCapability(ForgeCapabilities.FLUID_HANDLER, side).isPresent();
    }

    public static void tick(Level level, BlockPos startPos) {
        tick(level, startPos, null);
    }

    public static void tick(Level level, BlockPos startPos, @Nullable FluidPipeBlockEntity pipeEntity) {
        if (level.isClientSide() || level.getGameTime() % TICK_INTERVAL != Math.floorMod(startPos.asLong(), TICK_INTERVAL)) return;
        List<Endpoint> endpoints = collectEndpoints(level, startPos, pipeEntity);
        for (Endpoint source : endpoints) {
            if (source.handler().getTanks() == 0 || source.handler().getFluidInTank(0).isEmpty()) continue;
            for (Endpoint target : endpoints) {
                if (source.pos().equals(target.pos()) || source.handler() == target.handler()) continue;
                if (!FluidUtil.tryFluidTransfer(target.handler(), source.handler(), TRANSFER_RATE, true).isEmpty()) return;
            }
        }
    }

    private static List<Endpoint> collectEndpoints(Level level, BlockPos startPos, @Nullable FluidPipeBlockEntity pipeEntity) {
        List<EndpointKey> keys;
        if (pipeEntity != null) {
            long version = TOPOLOGY_VERSION.get();
            CachedNetwork cached = pipeEntity.getCachedNetwork();
            if (cached != null && cached.version == version && cached.level == level) {
                keys = cached.keys;
            } else {
                CachedNetwork built = buildNetwork(level, startPos, version);
                keys = built.keys;
            }
        } else {
            keys = buildNetwork(level, startPos, TOPOLOGY_VERSION.get()).keys;
        }
        List<Endpoint> result = new ArrayList<>(keys.size());
        for (EndpointKey key : keys) {
            if (!level.hasChunkAt(key.pos())) continue;
            var blockEntity = level.getBlockEntity(key.pos());
            if (blockEntity != null) blockEntity.getCapability(ForgeCapabilities.FLUID_HANDLER, key.side())
                    .ifPresent(handler -> result.add(new Endpoint(key.pos(), handler)));
        }
        return result;
    }

    private static CachedNetwork buildNetwork(Level level, BlockPos startPos, long version) {
        Set<BlockPos> visited = new HashSet<>();
        Set<EndpointKey> keys = new LinkedHashSet<>();
        List<FluidPipeBlockEntity> pipes = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        BlockPos start = startPos.immutable();
        queue.add(start);
        visited.add(start);
        while (!queue.isEmpty()) {
            BlockPos current = queue.removeFirst();
            if (level.getBlockEntity(current) instanceof FluidPipeBlockEntity pipe && !pipe.isRemoved()) {
                pipes.add(pipe);
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction).immutable();
                if (!level.hasChunkAt(next)) continue;
                BlockState nextState = level.getBlockState(next);
                if (isPipe(nextState)) {
                    if (visited.add(next)) queue.addLast(next);
                    continue;
                }
                keys.add(new EndpointKey(next, direction.getOpposite()));
            }
        }
        CachedNetwork network = new CachedNetwork(level, version, List.copyOf(keys));
        for (FluidPipeBlockEntity pipe : pipes) {
            pipe.setCachedNetwork(network);
        }
        return network;
    }

    public static final class CachedNetwork {
        private final Level level;
        private final long version;
        private final List<EndpointKey> keys;

        private CachedNetwork(Level level, long version, List<EndpointKey> keys) {
            this.level = level;
            this.version = version;
            this.keys = keys;
        }
    }

    private record EndpointKey(BlockPos pos, Direction side) { }
    private record Endpoint(BlockPos pos, IFluidHandler handler) { }
}
