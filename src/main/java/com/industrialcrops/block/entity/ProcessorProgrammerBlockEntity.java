package com.industrialcrops.block.entity;

import com.industrialcrops.machine.MachineItemPort;
import com.industrialcrops.recipe.ManipulatorIngredient;
import com.industrialcrops.recipe.ManipulatorRecipeDisplay;
import com.industrialcrops.recipe.ProcessorProgrammingRecipes;
import com.industrialcrops.registry.ModBlockEntities;
import com.industrialcrops.screen.ProcessorProgrammerMenu;
import com.industrialcrops.machine.SpeedUpgradeHelper;
import com.industrialcrops.machine.MachineInventoryHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

public final class ProcessorProgrammerBlockEntity extends BlockEntity implements MenuProvider {
    public static final int INPUT_SLOT_COUNT = 5;
    public static final int OUTPUT_SLOT = INPUT_SLOT_COUNT;
    public static final int SLOT_COUNT = INPUT_SLOT_COUNT + 1;
    public static final int UPGRADE_SLOT_START = SLOT_COUNT, UPGRADE_SLOT_COUNT = 4;
    public static final int MAX_PROGRESS = 160;

    private boolean crafting;
    private int progress;
    private boolean recipeDirty = true;
    private @Nullable ManipulatorRecipeDisplay cachedRecipe;
    private final int[] cachedConsumption = new int[INPUT_SLOT_COUNT];
    private final int[] scratchAvailable = new int[INPUT_SLOT_COUNT];
    private final int[] scratchConsumption = new int[INPUT_SLOT_COUNT];
    private final ItemStackHandler inventory = new ItemStackHandler(SLOT_COUNT + UPGRADE_SLOT_COUNT) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot < INPUT_SLOT_COUNT && ProcessorProgrammingRecipes.isIngredient(stack)
                    || slot >= UPGRADE_SLOT_START && SpeedUpgradeHelper.isSpeedUpgrade(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            if (slot < SLOT_COUNT) {
                recipeDirty = true;
            }
            setChanged();
        }
    };

    public ProcessorProgrammerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PROCESSOR_PROGRAMMER.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, ProcessorProgrammerBlockEntity programmer) {
        if (!level.isClientSide()) {
            programmer.tryProgram();
        }
    }

    private final MachineItemPort automation = MachineItemPort.processing(inventory, INPUT_SLOT_COUNT, 1);

    public MachineItemPort getAutomationHandler() { return automation; }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public ItemStack getStackInSlot(int slot) {
        return inventory.getStackInSlot(slot);
    }

    public int getProgress() {
        return progress;
    }

    private void tryProgram() {
        if (crafting) {
            return;
        }
        if (recipeDirty) {
            refreshCachedRecipe();
        }
        ManipulatorRecipeDisplay recipe = cachedRecipe;
        if (recipe != null) {
            progress += SpeedUpgradeHelper.progressStep(inventory, UPGRADE_SLOT_START, UPGRADE_SLOT_COUNT, MAX_PROGRESS);
            if (progress < MAX_PROGRESS) {
                setChanged();
                return;
            }
            crafting = true;
            try {
                consumeIngredients(cachedConsumption);
                ItemStack output = inventory.getStackInSlot(OUTPUT_SLOT);
                if (output.isEmpty()) {
                    inventory.setStackInSlot(OUTPUT_SLOT, recipe.output().copy());
                } else {
                    output.grow(recipe.output().getCount());
                    inventory.setStackInSlot(OUTPUT_SLOT, output);
                }
                progress = 0;
                recipeDirty = true;
                setChanged();
            } finally {
                crafting = false;
            }
            return;
        }
        if (progress != 0) {
            progress = 0;
            setChanged();
        }
    }

    private void refreshCachedRecipe() {
        recipeDirty = false;
        cachedRecipe = null;
        boolean hasInput = false;
        for (int slot = 0; slot < INPUT_SLOT_COUNT; slot++) {
            if (!inventory.getStackInSlot(slot).isEmpty()) {
                hasInput = true;
                break;
            }
        }
        if (!hasInput) {
            return;
        }
        var recipes = ProcessorProgrammingRecipes.all();
        for (int i = 0, size = recipes.size(); i < size; i++) {
            ManipulatorRecipeDisplay recipe = recipes.get(i);
            if (canAcceptOutput(recipe.output()) && fillIngredientConsumption(recipe)) {
                cachedRecipe = recipe;
                System.arraycopy(scratchConsumption, 0, cachedConsumption, 0, INPUT_SLOT_COUNT);
                return;
            }
        }
    }

    /** Reserve each input once, then consume that exact successful allocation. */
    private boolean fillIngredientConsumption(ManipulatorRecipeDisplay recipe) {
        for (int slot = 0; slot < INPUT_SLOT_COUNT; slot++) {
            scratchAvailable[slot] = inventory.getStackInSlot(slot).getCount();
            scratchConsumption[slot] = 0;
        }
        var ingredients = recipe.ingredients();
        for (int i = 0, size = ingredients.size(); i < size; i++) {
            ManipulatorIngredient ingredient = ingredients.get(i);
            int remaining = ingredient.count();
            for (int slot = 0; slot < INPUT_SLOT_COUNT && remaining > 0; slot++) {
                if (scratchAvailable[slot] <= 0) continue;
                ItemStack stack = inventory.getStackInSlot(slot);
                if (matches(stack, ingredient)) {
                    int reserved = Math.min(remaining, scratchAvailable[slot]);
                    scratchAvailable[slot] -= reserved;
                    scratchConsumption[slot] += reserved;
                    remaining -= reserved;
                }
            }
            if (remaining > 0) {
                return false;
            }
        }
        return true;
    }

    private void consumeIngredients(int[] consumption) {
        for (int slot = 0; slot < INPUT_SLOT_COUNT; slot++) {
            if (consumption[slot] > 0) {
                inventory.extractItem(slot, consumption[slot], false);
            }
        }
    }

    private boolean canAcceptOutput(ItemStack result) {
        ItemStack output = inventory.getStackInSlot(OUTPUT_SLOT);
        return output.isEmpty() || ItemStack.isSameItemSameComponents(output, result)
                && output.getCount() + result.getCount() <= output.getMaxStackSize();
    }

    private static boolean matches(ItemStack stack, ManipulatorIngredient ingredient) {
        if (stack.isEmpty()) return false;
        var accepted = ingredient.acceptedStacks();
        for (int i = 0, size = accepted.size(); i < size; i++) {
            if (ItemStack.isSameItemSameComponents(stack, accepted.get(i))) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Inventory", inventory.serializeNBT(registries));
        tag.putInt("Progress", progress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Inventory")) {
            inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
            MachineInventoryHelper.ensureSize(inventory, SLOT_COUNT + UPGRADE_SLOT_COUNT);
        }
        progress = tag.getInt("Progress");
        recipeDirty = true;
        cachedRecipe = null;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.industrialcrops.component_programming_device");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ProcessorProgrammerMenu(containerId, playerInventory, this, worldPosition);
    }
}
