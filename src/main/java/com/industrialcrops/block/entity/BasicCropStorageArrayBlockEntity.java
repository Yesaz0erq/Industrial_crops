package com.industrialcrops.block.entity;

import com.industrialcrops.registry.ModBlockEntities;
import com.industrialcrops.registry.ModItems;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

public final class BasicCropStorageArrayBlockEntity extends AbstractStorageArrayBlockEntity {
   /** Copper tier (Basic Storage Component) per-slot item limit. */
   public static final int SLOT_LIMIT = 99;

   public BasicCropStorageArrayBlockEntity(BlockPos pos, BlockState state) {
      super((BlockEntityType<?>)ModBlockEntities.INDUSTRIAL_CROP_STORAGE_ARRAY.get(), pos, state, SLOT_LIMIT);
   }

   public IItemHandler getItemHandler() {
      return this.inventory;
   }

   public int getStoredIndustrialCarrots() {
      return this.getStoredCount((Item)ModItems.INDUSTRIAL_CARROT.get());
   }

   public int getStoredIndustrialPotatoes() {
      return this.getStoredCount((Item)ModItems.INDUSTRIAL_POTATO.get());
   }

   public int storeFromInventory(Inventory playerInventory, Item item) {
      int stored = 0;

      for (int i = 0; i < playerInventory.getContainerSize(); i++) {
         ItemStack stack = playerInventory.getItem(i);
         if (stack.is(item)) {
            int inserted = this.insertStack(stack.copy());
            if (inserted > 0) {
               stack.shrink(inserted);
               stored += inserted;
            }
         }
      }

      return stored;
   }

   public int extractToInventory(Inventory playerInventory, Item item, int amount) {
      int remaining = amount;

      for (int i = 0; i < this.inventory.getSlots() && remaining > 0; i++) {
         ItemStack stack = this.inventory.getStackInSlot(i);
         if (stack.is(item)) {
            ItemStack extracted = this.inventory.extractItem(i, Math.min(remaining, stack.getMaxStackSize()), false);
            int before = extracted.getCount();
            if (!playerInventory.add(extracted)) {
               playerInventory.player.drop(extracted, false);
            }

            remaining -= before;
         }
      }

      return amount - remaining;
   }

   public int insert(Item item, int amount) {
      return this.insertStack(new ItemStack(item, amount));
   }

   public int remove(Item item, int amount) {
      int remaining = amount;

      for (int i = 0; i < this.inventory.getSlots() && remaining > 0; i++) {
         if (this.inventory.getStackInSlot(i).is(item)) {
            remaining -= this.inventory.extractItem(i, remaining, false).getCount();
         }
      }

      return amount - remaining;
   }

   public int getStoredCount(Item item) {
      long total = 0L;

      for (int i = 0; i < this.inventory.getSlots(); i++) {
         ItemStack stack = this.inventory.getStackInSlot(i);
         if (stack.is(item)) {
            total += stack.getCount();
         }
      }

      return (int)Math.min(2147483647L, total);
   }

   @Override
   protected void loadStorageTag(CompoundTag tag) {
      if (tag.contains("Items")) {
         super.loadStorageTag(tag);
      } else {
         this.migrateLegacyCrops(tag);
      }
   }

   @Override
   protected void loadLegacyNbt(CompoundTag tag) {
      this.migrateLegacyCrops(tag);
   }

   private void migrateLegacyCrops(CompoundTag tag) {
      this.migrateLegacy(tag, (Item)ModItems.INDUSTRIAL_CARROT.get(), "IndustrialCarrots");
      this.migrateLegacy(tag, (Item)ModItems.INDUSTRIAL_POTATO.get(), "IndustrialPotatoes");
      this.migrateLegacy(tag, (Item)ModItems.INDUSTRIAL_WHEAT.get(), "IndustrialWheat");
      this.migrateLegacy(tag, (Item)ModItems.INDUSTRIAL_MELON.get(), "IndustrialMelons");
      this.migrateLegacy(tag, (Item)ModItems.INDUSTRIAL_PUMPKIN.get(), "IndustrialPumpkins");
   }

   private void migrateLegacy(CompoundTag tag, Item item, String key) {
      int remaining = Math.max(0, tag.getInt(key));

      while (remaining > 0) {
         int amount = Math.min(remaining, item.getDefaultMaxStackSize());
         if (this.insertStack(new ItemStack(item, amount)) <= 0) {
            break;
         }

         remaining -= amount;
      }
   }

   @Nullable
   public static BasicCropStorageArrayBlockEntity findAttached(Level level, BlockPos controllerPos) {
      List<BasicCropStorageArrayBlockEntity> attached = findAllAttached(level, controllerPos);
      return attached.isEmpty() ? null : attached.getFirst();
   }

   public static List<BasicCropStorageArrayBlockEntity> findAllAttached(Level level, BlockPos controllerPos) {
      return AbstractStorageArrayBlockEntity.findAllAttached(level, controllerPos, BasicCropStorageArrayBlockEntity.class);
   }
}
