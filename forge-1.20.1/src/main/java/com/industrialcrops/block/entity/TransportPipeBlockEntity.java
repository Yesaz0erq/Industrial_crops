package com.industrialcrops.block.entity;

import com.industrialcrops.basic_pipe.PipeTransferUtil;
import com.industrialcrops.registry.ModBlockEntities;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class TransportPipeBlockEntity extends BlockEntity {
    private long cachedTopologyVersion = Long.MIN_VALUE;
    private @Nullable List<PipeTransferUtil.Endpoint> cachedEndpoints;

    public TransportPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TRANSPORT_PIPE.get(), pos, state);
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        cachedEndpoints = null;
        PipeTransferUtil.topologyChanged();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        cachedEndpoints = null;
        PipeTransferUtil.topologyChanged();
    }

    public @Nullable List<PipeTransferUtil.Endpoint> getCachedEndpoints(long version) {
        return cachedTopologyVersion == version ? cachedEndpoints : null;
    }

    public void setCachedEndpoints(long version, List<PipeTransferUtil.Endpoint> endpoints) {
        cachedTopologyVersion = version;
        cachedEndpoints = endpoints;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, TransportPipeBlockEntity blockEntity) {
        if (!level.isClientSide() && PipeTransferUtil.isOutputPipe(state)) {
            PipeTransferUtil.tickOutputPipe(level, pos, state, blockEntity);
        }
    }
}
