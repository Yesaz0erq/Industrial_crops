package com.industrialcrops.block.entity;

import com.industrialcrops.registry.ModBlockEntities;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class ReinforcedIndustrialStorageArrayBlockEntity extends AbstractStorageArrayBlockEntity {
   public ReinforcedIndustrialStorageArrayBlockEntity(BlockPos pos, BlockState state) {
      super((BlockEntityType<?>)ModBlockEntities.REINFORCED_INDUSTRIAL_STORAGE_ARRAY.get(), pos, state, Integer.MAX_VALUE);
   }

   @Nullable
   public static ReinforcedIndustrialStorageArrayBlockEntity findAttached(Level level, BlockPos controllerPos) {
      List<ReinforcedIndustrialStorageArrayBlockEntity> attached = findAllAttached(level, controllerPos);
      return attached.isEmpty() ? null : attached.get(0);
   }

   public static List<ReinforcedIndustrialStorageArrayBlockEntity> findAllAttached(Level level, BlockPos controllerPos) {
      return AbstractStorageArrayBlockEntity.findAllAttached(level, controllerPos, ReinforcedIndustrialStorageArrayBlockEntity.class);
   }
}
