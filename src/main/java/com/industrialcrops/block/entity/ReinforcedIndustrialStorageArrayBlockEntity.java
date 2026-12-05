package com.industrialcrops.block.entity;

import com.industrialcrops.registry.ModBlockEntities;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class ReinforcedIndustrialStorageArrayBlockEntity extends AbstractStorageArrayBlockEntity {
   /** Iron tier (Reinforced Storage Component) per-slot item limit. */
   public static final int SLOT_LIMIT = 99;

   public ReinforcedIndustrialStorageArrayBlockEntity(BlockPos pos, BlockState state) {
      super((BlockEntityType<?>)ModBlockEntities.REINFORCED_INDUSTRIAL_STORAGE_ARRAY.get(), pos, state, SLOT_LIMIT);
   }

   @Nullable
   public static ReinforcedIndustrialStorageArrayBlockEntity findAttached(Level level, BlockPos controllerPos) {
      List<ReinforcedIndustrialStorageArrayBlockEntity> attached = findAllAttached(level, controllerPos);
      return attached.isEmpty() ? null : attached.getFirst();
   }

   public static List<ReinforcedIndustrialStorageArrayBlockEntity> findAllAttached(Level level, BlockPos controllerPos) {
      return AbstractStorageArrayBlockEntity.findAllAttached(level, controllerPos, ReinforcedIndustrialStorageArrayBlockEntity.class);
   }
}
