package com.industrialcrops.block;

import com.industrialcrops.IndustrialCrops;
import com.industrialcrops.block.entity.UniversalReplicationDeviceBlockEntity;
import com.industrialcrops.block.entity.BasicControlDeviceBlockEntity;
import com.industrialcrops.block.entity.ReinforcedControlDeviceBlockEntity;
import com.industrialcrops.block.entity.ItemNetworkTerminalBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.Tag;
import com.industrialcrops.network.payload.UniversalReplicaSyncPayload;
import com.industrialcrops.replication.UniversalReplicaData;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.Collections;
import java.util.IdentityHashMap;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * A permanent Carrote-steel shell that runs an independent copy of the block
 * on its right. The world block, model and loot never become the copied block.
 */
public final class UniversalReplicationDeviceBlock extends BaseEntityBlock {
    public static final MapCodec<UniversalReplicationDeviceBlock> CODEC =
            simpleCodec(UniversalReplicationDeviceBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public UniversalReplicationDeviceBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new UniversalReplicationDeviceBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
            ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        BlockPos sourcePos = sourcePosition(pos, state.getValue(FACING));
        BlockState sourceState = level.getBlockState(sourcePos);
        boolean copied = initializeReplica(serverLevel, pos, sourcePos);
        if (placer instanceof Player player) {
            player.displayClientMessage(Component.translatable(copied
                    ? "message.industrialcrops.universal_replication_device.copied"
                    : "message.industrialcrops.universal_replication_device.failed",
                    sourceState.getBlock().getName()), true);
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState shellState, Level level,
            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        var previousMenu = player.containerMenu;
        ItemInteractionResult result = UniversalReplicaData.getMirroredState(level, entity)
                .map(mirrored -> UniversalReplicaData.call(level, pos, entity, mirrored,
                        () -> mirrored.useItemOn(stack, level, player, hand, hit)))
                .orElse(ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION);
        if (!level.isClientSide() && player.containerMenu != previousMenu) {
            UniversalReplicaData.registerMenu(player.containerMenu, level, pos, entity);
        }
        return result;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState shellState, Level level, BlockPos pos,
            Player player, BlockHitResult hit) {
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity == null) {
            return InteractionResult.PASS;
        }
        if (UniversalReplicaData.getMirroredState(level, entity).isEmpty()
                && level instanceof ServerLevel serverLevel) {
            boolean copied = initializeReplica(serverLevel, pos,
                    sourcePosition(pos, shellState.getValue(FACING)));
            player.displayClientMessage(Component.translatable(copied
                    ? "message.industrialcrops.universal_replication_device.retry_success"
                    : "message.industrialcrops.universal_replication_device.failed"), true);
            return InteractionResult.SUCCESS;
        }
        var previousMenu = player.containerMenu;
        InteractionResult result = UniversalReplicaData.getMirroredState(level, entity)
                .map(mirrored -> UniversalReplicaData.call(level, pos, entity, mirrored,
                        () -> mirrored.useWithoutItem(level, player, hit)))
                .orElse(InteractionResult.PASS);
        if (!level.isClientSide() && player.containerMenu != previousMenu) {
            UniversalReplicaData.registerMenu(player.containerMenu, level, pos, entity);
        }
        return result;
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        if (type == com.industrialcrops.registry.CarroteBlockEntities.UNIVERSAL_REPLICATION_DEVICE.get()) {
            return null;
        }
        return new BlockEntityTicker<>() {
            private @Nullable BlockState cachedMirrored;
            private @Nullable BlockEntityTicker<T> cachedTargetTicker;

            @Override
            public void tick(Level tickerLevel, BlockPos pos, BlockState ignoredShellState, T entity) {
                BlockState mirrored = UniversalReplicaData.getMirroredStateOrNull(tickerLevel, entity);
                if (mirrored == null) {
                    return;
                }
                if (mirrored != cachedMirrored) {
                    cachedMirrored = mirrored;
                    if (mirrored.is(com.industrialcrops.registry.CarroteBlocks.UNIVERSAL_REPLICATION_DEVICE.get())) {
                        cachedTargetTicker = null;
                    } else {
                        @SuppressWarnings("unchecked")
                        BlockEntityTicker<T> resolved = mirrored.getTicker(tickerLevel, type);
                        cachedTargetTicker = resolved;
                    }
                }
                BlockEntityTicker<T> targetTicker = cachedTargetTicker;
                if (targetTicker != null) {
                    UniversalReplicaData.run(tickerLevel, pos, entity, mirrored,
                            () -> targetTicker.tick(tickerLevel, pos, mirrored, entity));
                }
            }
        };
    }

    @Override
    protected void neighborChanged(BlockState shellState, Level level, BlockPos pos, Block neighborBlock,
            BlockPos neighborPos, boolean movedByPiston) {
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity == null) {
            return;
        }
        UniversalReplicaData.getMirroredState(level, entity).ifPresent(mirrored ->
                UniversalReplicaData.run(level, pos, entity, mirrored,
                        () -> mirrored.handleNeighborChanged(level, pos, neighborBlock, neighborPos, movedByPiston)));
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        // The mirrored state is stored in the block entity, which this
        // state-only query cannot access. Returning true allows the delegated
        // signal methods below to decide the actual strength.
        return true;
    }

    @Override
    protected int getSignal(BlockState shellState, BlockGetter getter, BlockPos pos, Direction direction) {
        if (!(getter instanceof Level level)) {
            return 0;
        }
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity == null) {
            return 0;
        }
        return UniversalReplicaData.getMirroredState(level, entity)
                .map(mirrored -> UniversalReplicaData.call(level, pos, entity, mirrored,
                        () -> mirrored.getSignal(getter, pos, direction)))
                .orElse(0);
    }

    @Override
    protected int getDirectSignal(BlockState shellState, BlockGetter getter, BlockPos pos,
            Direction direction) {
        if (!(getter instanceof Level level)) {
            return 0;
        }
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity == null) {
            return 0;
        }
        return UniversalReplicaData.getMirroredState(level, entity)
                .map(mirrored -> UniversalReplicaData.call(level, pos, entity, mirrored,
                        () -> mirrored.getDirectSignal(getter, pos, direction)))
                .orElse(0);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState shellState, Level level, BlockPos pos) {
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity == null) {
            return 0;
        }
        return UniversalReplicaData.getMirroredState(level, entity)
                .map(mirrored -> UniversalReplicaData.call(level, pos, entity, mirrored,
                        () -> mirrored.getAnalogOutputSignal(level, pos)))
                .orElse(0);
    }

    public static BlockPos sourcePosition(BlockPos devicePos, Direction front) {
        return devicePos.relative(front.getCounterClockWise());
    }

    public static boolean canCopy(Level level, BlockPos sourcePos) {
        if (!level.hasChunkAt(sourcePos)) {
            return false;
        }
        BlockState sourceState = level.getBlockState(sourcePos);
        if (sourceState.isAir() || sourceState.is(com.industrialcrops.registry.CarroteBlocks.UNIVERSAL_REPLICATION_DEVICE.get())) {
            return false;
        }
        return hasFeCapability(level, sourcePos);
    }

    private static boolean hasFeCapability(Level level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            if (getEnergyCapabilitySafely(level, pos, side) != null) {
                return true;
            }
        }
        return getEnergyCapabilitySafely(level, pos, null) != null;
    }

    private static @Nullable IEnergyStorage getEnergyCapabilitySafely(
            Level level, BlockPos pos, @Nullable Direction side) {
        try {
            return level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, side);
        } catch (Throwable throwable) {
            IndustrialCrops.LOGGER.warn("FE capability probe failed for {} at {} from side {}",
                    level.getBlockState(pos), pos, side, throwable);
            return null;
        }
    }

    private static boolean initializeReplica(ServerLevel level, BlockPos destination, BlockPos sourcePos) {
        if (!canCopy(level, sourcePos)) {
            return false;
        }
        BlockState sourceState = level.getBlockState(sourcePos);
        BlockEntity sourceEntity = level.getBlockEntity(sourcePos);
        try {
            BlockEntity replicaEntity = level.getBlockEntity(destination);
            if (sourceEntity != null) {
                CompoundTag snapshot = sourceEntity.saveWithFullMetadata(level.registryAccess());
                clearLocalInventorySnapshot(sourceEntity, snapshot);
                snapshot.putInt("x", destination.getX());
                snapshot.putInt("y", destination.getY());
                snapshot.putInt("z", destination.getZ());
                replicaEntity = BlockEntity.loadStatic(destination, sourceState, snapshot, level.registryAccess());
                if (replicaEntity == null) {
                    return false;
                }
                level.removeBlockEntity(destination);
                level.setBlockEntity(replicaEntity);
            }
            if (replicaEntity == null) {
                return false;
            }
            UniversalReplicaData.setMirroredState(replicaEntity, sourceState);
            UniversalReplicaData.markFeValidated(replicaEntity);
            level.invalidateCapabilities(destination);
            clearCopiedContents(level, destination, replicaEntity);
            level.invalidateCapabilities(destination);
            UniversalReplicaSyncPayload.sendToTracking(level, replicaEntity);
            return true;
        } catch (Throwable throwable) {
            IndustrialCrops.LOGGER.error("Failed to initialize universal replica of {} from {} at {}",
                    sourceState, sourcePos, destination, throwable);
            restoreShellBlockEntity(level, destination);
            return false;
        }
    }

    /** Input-only and upgrade slots cannot be emptied through an automation capability. */
    private static void clearLocalInventorySnapshot(BlockEntity source, CompoundTag snapshot) {
        String namespace = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(source.getType()).getNamespace();
        if (!namespace.equals("industrialcrops") && !namespace.equals("carrote")) return;
        clearSerializedItems(snapshot);
        clearSerializedItems(snapshot.getCompound("StorageData"));
        if (source instanceof ItemNetworkTerminalBlockEntity) snapshot.remove("Items");
    }

    private static void clearSerializedItems(CompoundTag container) {
        // Keep handler sizes and recipe/filter configuration. Only actual owned stacks are stripped.
        for (String key : java.util.List.of("Inventory", "Items", "Storage", "Cells", "Upgrade", "Upgrades", "DimensionUpgrade", "Buffer")) {
            if (container.contains(key, Tag.TAG_COMPOUND)) container.getCompound(key).remove("Items");
        }
    }

    public static void restoreShellBlockEntity(ServerLevel level, BlockPos pos) {
        BlockState shellState = level.getBlockState(pos);
        if (!shellState.is(com.industrialcrops.registry.CarroteBlocks.UNIVERSAL_REPLICATION_DEVICE.get())) {
            return;
        }
        level.removeBlockEntity(pos);
        level.setBlockEntity(new UniversalReplicationDeviceBlockEntity(pos, shellState));
        level.invalidateCapabilities(pos);
        level.sendBlockUpdated(pos, shellState, shellState, Block.UPDATE_CLIENTS);
    }

    /**
     * Preserve copied energy and configuration, but never duplicate exposed
     * item inventories or fluid tanks. Capability-based clearing covers
     * compatible third-party NeoForge machines as well.
     */
    private static void clearCopiedContents(ServerLevel level, BlockPos pos, BlockEntity replicaEntity) {
        if (replicaEntity instanceof Container container) {
            container.clearContent();
            replicaEntity.setChanged();
        }

        // These controllers expose neighbouring storage. Its contents belong to the original drives.
        boolean externalItems = replicaEntity instanceof BasicControlDeviceBlockEntity
                || replicaEntity instanceof ReinforcedControlDeviceBlockEntity;
        Set<IItemHandler> itemHandlers = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<IFluidHandler> fluidHandlers = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Direction side : Direction.values()) {
            if (!externalItems) clearItemHandler(level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side), itemHandlers);
            clearFluidHandler(level.getCapability(Capabilities.FluidHandler.BLOCK, pos, side), fluidHandlers);
        }
        if (!externalItems) clearItemHandler(level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null), itemHandlers);
        clearFluidHandler(level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null), fluidHandlers);
        replicaEntity.setChanged();
    }

    private static void clearItemHandler(@Nullable IItemHandler handler, Set<IItemHandler> visited) {
        if (handler == null || !visited.add(handler)) {
            return;
        }
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            int attempts = 0;
            while (!handler.getStackInSlot(slot).isEmpty() && attempts++ < 128) {
                int before = handler.getStackInSlot(slot).getCount();
                ItemStack extracted = handler.extractItem(slot, Integer.MAX_VALUE, false);
                int after = handler.getStackInSlot(slot).getCount();
                if (extracted.isEmpty() || after >= before) {
                    break;
                }
            }
        }
    }

    private static void clearFluidHandler(@Nullable IFluidHandler handler, Set<IFluidHandler> visited) {
        if (handler == null || !visited.add(handler)) {
            return;
        }
        int attempts = 0;
        while (attempts++ < 128
                && !handler.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.EXECUTE).isEmpty()) {
            // Continue until every exposed tank is empty.
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }
}
