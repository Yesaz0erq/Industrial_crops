package com.industrialcrops.block.entity;

import com.industrialcrops.block.EnergyCableBlock;
import com.industrialcrops.registry.ModBlockEntities;
import com.industrialcrops.registry.ModBlocks;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

public final class EnergyCableBlockEntity extends BlockEntity {
    private static final int MAX_NETWORK_SIZE = 1024;
    private static final AtomicLong TOPOLOGY_VERSION = new AtomicLong();
    public static final int BASIC_RATE = 10_000;
    public static final int ADVANCED_RATE = 100_000;
    /** One 10K compressed crop of energy (500,000 FE) moved per tick and stored per segment. */
    public static final int AP_RATE = BioEnergyMachineBlockEntity.TEN_K_ENERGY;
    private final CableEnergyStorage energy;
    private @Nullable CachedNetwork cachedNetwork;

    public EnergyCableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ENERGY_CABLE.get(), pos, state);
        int rate = rateFor(state);
        // One segment stores exactly its tier value: 10 kFE for copper and
        // 100 kFE for gold. Previously this was incorrectly multiplied by four.
        energy = new CableEnergyStorage(rate);
    }

    public static void topologyChanged() {
        TOPOLOGY_VERSION.incrementAndGet();
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        cachedNetwork = null;
        topologyChanged();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        cachedNetwork = null;
        topologyChanged();
    }

    public static void tick(Level level, BlockPos pos, BlockState state, EnergyCableBlockEntity cable) {
        if (level.isClientSide()) return;
        CachedNetwork network = cable.getOrBuildNetwork();
        if (network.cables.isEmpty()) return;
        long gameTime = level.getGameTime();
        if (network.lastTickedGameTime == gameTime) return;
        network.lastTickedGameTime = gameTime;
        network.leader.transferNetwork(network);
    }

    private CachedNetwork getOrBuildNetwork() {
        long version = TOPOLOGY_VERSION.get();
        CachedNetwork current = cachedNetwork;
        if (current != null && current.version == version && current.level == level) {
            return current;
        }
        CachedNetwork built = buildNetwork(version);
        for (EnergyCableBlockEntity member : built.cables) {
            member.cachedNetwork = built;
        }
        return built;
    }

    private CachedNetwork buildNetwork(long version) {
        List<EnergyCableBlockEntity> result = new ArrayList<>();
        if (level == null) return new CachedNetwork(null, version, this, result, List.of(), transferRate(), energy.rawCapacity());
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        BlockPos start = worldPosition.immutable();
        queue.add(start);
        visited.add(start);
        EnergyCableBlockEntity leader = this;
        long minPosLong = start.asLong();
        int minRate = Integer.MAX_VALUE;
        long totalCapacity = 0L;
        while (!queue.isEmpty() && visited.size() <= MAX_NETWORK_SIZE) {
            BlockPos current = queue.removeFirst();
            if (level.getBlockEntity(current) instanceof EnergyCableBlockEntity cable && !cable.isRemoved()) {
                result.add(cable);
                long posLong = cable.worldPosition.asLong();
                if (posLong < minPosLong) {
                    minPosLong = posLong;
                    leader = cable;
                }
                int r = cable.transferRate();
                if (r < minRate) minRate = r;
                totalCapacity += cable.energy.rawCapacity();
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction);
                if (visited.contains(next) || !level.hasChunkAt(next)) continue;
                if (level.getBlockState(next).getBlock() instanceof EnergyCableBlock) {
                    BlockPos immutableNext = next.immutable();
                    visited.add(immutableNext);
                    queue.addLast(immutableNext);
                }
            }
        }
        int rate = minRate == Integer.MAX_VALUE ? BASIC_RATE : minRate;
        int capacity = (int) Math.min(Integer.MAX_VALUE, totalCapacity);
        ServerLevel serverLevel = level instanceof ServerLevel sl ? sl : null;
        List<NeighborFace> neighborFaces = new ArrayList<>();
        Set<FaceKey> seenFaces = new HashSet<>();
        for (EnergyCableBlockEntity cable : result) {
            for (Direction direction : Direction.values()) {
                BlockPos endpointPos = cable.worldPosition.relative(direction);
                if (visited.contains(endpointPos)) continue;
                if (level.hasChunkAt(endpointPos) && level.getBlockState(endpointPos).getBlock() instanceof EnergyCableBlock) continue;
                BlockPos immutablePos = endpointPos.immutable();
                Direction side = direction.getOpposite();
                if (seenFaces.add(new FaceKey(immutablePos, side))) {
                    BlockCapabilityCache<IEnergyStorage, @Nullable Direction> cache = serverLevel != null
                            ? BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, serverLevel, immutablePos, side)
                            : null;
                    neighborFaces.add(new NeighborFace(immutablePos, side, cache));
                }
            }
        }
        return new CachedNetwork(level, version, leader, result, neighborFaces, rate, capacity);
    }

    private void transferNetwork(CachedNetwork network) {
        if (level == null) return;
        List<EnergyCableBlockEntity> cables = network.cables;
        int rate = network.rate;
        int pooled = 0;
        for (EnergyCableBlockEntity cable : cables) {
            pooled += cable.energy.extractInternal(rate - pooled);
            if (pooled >= rate) break;
        }

        List<Endpoint> endpoints = new ArrayList<>();
        for (NeighborFace face : network.neighborFaces) {
            if (!level.hasChunkAt(face.pos)) continue;
            IEnergyStorage storage = face.cache != null
                    ? face.cache.getCapability()
                    : level.getCapability(Capabilities.EnergyStorage.BLOCK, face.pos, face.side);
            if (storage != null) endpoints.add(new Endpoint(face.pos, face.side, storage));
        }

        Set<Endpoint> activeSources = new HashSet<>();
        for (Endpoint endpoint : endpoints) {
            if (pooled >= rate || !endpoint.storage.canExtract()) continue;
            int available = endpoint.storage.extractEnergy(rate - pooled, true);
            if (available > 0) {
                int extracted = endpoint.storage.extractEnergy(available, false);
                pooled += extracted;
                if (extracted > 0) activeSources.add(endpoint);
            }
        }
        for (Endpoint endpoint : endpoints) {
            if (pooled <= 0) break;
            if (activeSources.contains(endpoint) || !endpoint.storage.canReceive()) continue;
            pooled -= endpoint.storage.receiveEnergy(pooled, false);
        }
        // Keep the shared cable capacity distributed across all segments instead
        // of concentrating it in whichever segment happens to be the controller.
        if (pooled <= 0) return;
        List<EnergyCableBlockEntity> writable = new ArrayList<>(cables);
        while (pooled > 0 && !writable.isEmpty()) {
            int share = Math.max(1, (pooled + writable.size() - 1) / writable.size());
            boolean movedAny = false;
            for (int i = writable.size() - 1; i >= 0 && pooled > 0; i--) {
                EnergyCableBlockEntity cable = writable.get(i);
                int moved = cable.energy.receiveInternal(Math.min(share, pooled));
                pooled -= moved;
                movedAny |= moved > 0;
                if (cable.energy.rawStored() >= cable.energy.rawCapacity()) writable.remove(i);
            }
            if (!movedAny) break;
        }
    }

    private int transferRate() { return rateFor(getBlockState()); }

    public static int rateFor(BlockState state) {
        if (state.is(ModBlocks.AP_ENERGY_CABLE.get())) return AP_RATE;
        return state.is(ModBlocks.ADVANCED_ENERGY_CABLE.get()) ? ADVANCED_RATE : BASIC_RATE;
    }
    public IEnergyStorage getEnergyStorage() { return energy; }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries); tag.putInt("Energy", energy.getEnergyStored());
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries); energy.setStored(tag.getInt("Energy"));
    }

    private int networkEnergyStored() {
        if (level == null) return energy.rawStored();
        long total = 0L;
        for (EnergyCableBlockEntity cable : getOrBuildNetwork().cables) total += cable.energy.rawStored();
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    private int networkCapacity() {
        if (level == null) return energy.rawCapacity();
        return getOrBuildNetwork().capacity;
    }

    private int extractFromNetwork(int requested, boolean simulate) {
        int remaining = Math.min(Math.max(0, requested), transferRate());
        int extracted = 0;
        for (EnergyCableBlockEntity cable : getOrBuildNetwork().cables) {
            int available = Math.min(remaining, cable.energy.rawStored());
            if (!simulate && available > 0) cable.energy.extractInternal(available);
            extracted += available;
            remaining -= available;
            if (remaining <= 0) break;
        }
        return extracted;
    }

    private record FaceKey(BlockPos pos, Direction side) {}
    private record NeighborFace(BlockPos pos, Direction side, @Nullable BlockCapabilityCache<IEnergyStorage, @Nullable Direction> cache) {}
    private record Endpoint(BlockPos pos, Direction side, IEnergyStorage storage) {}

    private static final class CachedNetwork {
        private final @Nullable Level level;
        private final long version;
        private final EnergyCableBlockEntity leader;
        private final List<EnergyCableBlockEntity> cables;
        private final List<NeighborFace> neighborFaces;
        private final int rate;
        private final int capacity;
        private long lastTickedGameTime = Long.MIN_VALUE;

        private CachedNetwork(@Nullable Level level, long version, EnergyCableBlockEntity leader,
                List<EnergyCableBlockEntity> cables, List<NeighborFace> neighborFaces, int rate, int capacity) {
            this.level = level;
            this.version = version;
            this.leader = leader;
            this.cables = cables;
            this.neighborFaces = neighborFaces;
            this.rate = rate;
            this.capacity = capacity;
        }
    }

    private final class CableEnergyStorage extends EnergyStorage {
        CableEnergyStorage(int capacity) { super(capacity, Math.max(capacity, ADVANCED_RATE), Math.max(capacity, ADVANCED_RATE)); }
        int extractInternal(int amount) {
            int moved = super.extractEnergy(Math.max(0, amount), false);
            if (moved > 0) setChanged();
            return moved;
        }
        int receiveInternal(int amount) {
            int moved = super.receiveEnergy(Math.max(0, amount), false);
            if (moved > 0) setChanged();
            return moved;
        }
        int rawStored() { return super.getEnergyStored(); }
        int rawCapacity() { return capacity; }
        void setStored(int amount) { energy = Math.max(0, Math.min(capacity, amount)); }
        @Override public int receiveEnergy(int amount, boolean simulate) {
            int moved = super.receiveEnergy(Math.min(amount, transferRate()), simulate);
            if (moved > 0 && !simulate) setChanged(); return moved;
        }
        @Override public int extractEnergy(int amount, boolean simulate) {
            int moved = extractFromNetwork(amount, simulate);
            if (moved > 0 && !simulate) setChanged(); return moved;
        }
        @Override public int getEnergyStored() { return networkEnergyStored(); }
        @Override public int getMaxEnergyStored() { return networkCapacity(); }
    }
}
