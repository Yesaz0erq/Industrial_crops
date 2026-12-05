package com.industrialcrops.block.entity;

import com.industrialcrops.machine.BulkStorageItemHandler;
import com.industrialcrops.machine.MachineInventoryHelper;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

public abstract class AbstractStorageArrayBlockEntity extends BlockEntity {
   public static final int SLOT_COUNT = 54;
   protected final ItemStackHandler inventory;

   protected AbstractStorageArrayBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int slotLimit) {
      super(type, pos, state);
      this.inventory = new BulkStorageItemHandler(SLOT_COUNT) {
         @Override
         protected int getStackLimit(int slot, ItemStack stack) {
            return slotLimit;
         }

         @Override
         public int getSlotLimit(int slot) {
            return slotLimit;
         }

         @Override
         protected void onContentsChanged(int slot) {
            AbstractStorageArrayBlockEntity.this.setChanged();
         }
      };
   }

   public int getSlots() {
      return this.inventory.getSlots();
   }

   public ItemStackHandler getInventory() {
      return this.inventory;
   }

   public ItemStack getStackInSlot(int slot) {
      return this.inventory.getStackInSlot(slot);
   }

   public int insertStack(ItemStack stack) {
      int original = stack.getCount();
      ItemStack remaining = stack.copy();
      for (int slot = 0; slot < this.inventory.getSlots() && !remaining.isEmpty(); slot++) {
         remaining = this.inventory.insertItem(slot, remaining, false);
      }
      return original - remaining.getCount();
   }

   public ItemStack extractFromSlot(int slot, int amount) {
      return this.inventory.extractItem(slot, amount, false);
   }

   public int insertIntoSlot(int slot, ItemStack stack) {
      if (slot >= 0 && slot < this.inventory.getSlots() && !stack.isEmpty()) {
         int original = stack.getCount();
         ItemStack remainder = this.inventory.insertItem(slot, stack, false);
         return original - remainder.getCount();
      } else {
         return 0;
      }
   }

   public void setStackInSlot(int slot, ItemStack stack) {
      if (slot >= 0 && slot < this.inventory.getSlots()) {
         this.inventory.setStackInSlot(slot, stack);
      }
   }

   public boolean isEmpty() {
      for (int slot = 0; slot < this.inventory.getSlots(); slot++) {
         if (!this.inventory.getStackInSlot(slot).isEmpty()) {
            return false;
         }
      }
      return true;
   }

   public void clear() {
      for (int slot = 0; slot < this.inventory.getSlots(); slot++) {
         this.inventory.setStackInSlot(slot, ItemStack.EMPTY);
      }
   }

   public ItemStack createDroppedStack(Block block) {
      ItemStack stack = new ItemStack(block.asItem());
      CompoundTag storageData = this.inventory.serializeNBT(this.level == null ? null : this.level.registryAccess());
      if (!storageData.isEmpty()) {
         stack.set(DataComponents.CUSTOM_DATA, CustomData.of(storageData));
      }
      return stack;
   }

   public void readStorageFromStack(ItemStack stack) {
      CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
      if (customData != null && this.level != null) {
         this.loadStorageTag(customData.copyTag());
      }
      this.setChanged();
   }

   protected void loadStorageTag(CompoundTag tag) {
      this.inventory.deserializeNBT(this.level.registryAccess(), tag);
   }

   protected void loadLegacyNbt(CompoundTag tag) {
   }

   @Override
   protected void saveAdditional(CompoundTag tag, Provider registries) {
      super.saveAdditional(tag, registries);
      tag.put("Inventory", this.inventory.serializeNBT(registries));
   }

   @Override
   protected void loadAdditional(CompoundTag tag, Provider registries) {
      super.loadAdditional(tag, registries);
      if (tag.contains("Inventory")) {
         this.inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
         MachineInventoryHelper.ensureSize(this.inventory, SLOT_COUNT);
      } else {
         this.loadLegacyNbt(tag);
      }
   }

   @Override
   public void clearRemoved() {
      super.clearRemoved();
      ConnectedStoragePort.topologyChanged();
   }

   @Override
   public void setRemoved() {
      super.setRemoved();
      ConnectedStoragePort.topologyChanged();
   }

   protected static <T extends AbstractStorageArrayBlockEntity> List<T> findAllAttached(
      Level level, BlockPos controllerPos, Class<T> type
   ) {
      List<T> attached = new ArrayList<>();
      ArrayDeque<BlockPos> queue = new ArrayDeque<>();
      Set<BlockPos> visited = new HashSet<>();
      visited.add(controllerPos);
      Direction[] directions = Direction.values();

      for (Direction direction : directions) {
         BlockPos adjacentPos = controllerPos.relative(direction);
         if (!visited.add(adjacentPos) || !level.hasChunkAt(adjacentPos)) continue;
         BlockState adjState = level.getBlockState(adjacentPos);
         if (adjState.hasBlockEntity()) {
            BlockEntity be = level.getBlockEntity(adjacentPos);
            if (type.isInstance(be)) {
               attached.add(type.cast(be));
               queue.add(adjacentPos);
            }
         }
      }

      while (!queue.isEmpty()) {
         BlockPos currentPos = queue.removeFirst();
         for (Direction direction : directions) {
            BlockPos neighborPos = currentPos.relative(direction);
            if (!visited.add(neighborPos) || !level.hasChunkAt(neighborPos)) continue;
            BlockState neighborState = level.getBlockState(neighborPos);
            if (neighborState.hasBlockEntity()) {
               BlockEntity be = level.getBlockEntity(neighborPos);
               if (type.isInstance(be)) {
                  attached.add(type.cast(be));
                  queue.addLast(neighborPos);
               }
            }
         }
      }

      return attached;
   }
}
