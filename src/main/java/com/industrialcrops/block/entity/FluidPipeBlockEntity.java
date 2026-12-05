package com.industrialcrops.block.entity;

import com.industrialcrops.basic_pipe.FluidPipeTransferUtil;
import com.industrialcrops.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class FluidPipeBlockEntity extends BlockEntity {
    private @Nullable FluidPipeTransferUtil.CachedNetwork cachedNetwork;

    public FluidPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FLUID_PIPE.get(), pos, state);
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        cachedNetwork = null;
        FluidPipeTransferUtil.topologyChanged();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        cachedNetwork = null;
        FluidPipeTransferUtil.topologyChanged();
    }

    public @Nullable FluidPipeTransferUtil.CachedNetwork getCachedNetwork() {
        return cachedNetwork;
    }

    public void setCachedNetwork(@Nullable FluidPipeTransferUtil.CachedNetwork network) {
        cachedNetwork = network;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, FluidPipeBlockEntity entity) {
        FluidPipeTransferUtil.tick(level, pos, entity);
    }
}
