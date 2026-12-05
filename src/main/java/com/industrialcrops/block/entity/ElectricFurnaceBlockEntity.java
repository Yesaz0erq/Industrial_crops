package com.industrialcrops.block.entity;
import com.industrialcrops.machine.MachineEnergyStorage;

import com.industrialcrops.machine.MachineItemPort;
import com.industrialcrops.machine.PoweredMachineSupport;
import com.industrialcrops.machine.SpeedUpgradeHelper;
import com.industrialcrops.machine.MachineInventoryHelper;
import com.industrialcrops.registry.ModBlockEntities;
import com.industrialcrops.screen.ElectricFurnaceMenu;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

public final class ElectricFurnaceBlockEntity extends BlockEntity implements MenuProvider {
    public static final int CHANNELS = 3;
    public static final int INPUT_START = 0;
    public static final int OUTPUT_START = 3;
    public static final int UPGRADE_START = 6;
    public static final int UPGRADE_COUNT = 4;
    public static final int PROCESS_TICKS = 100;
    public static final int ENERGY_CAPACITY = PoweredMachineSupport.GOLD_CAPACITY;
    /** 5,000 FE per item: 1.25x the Integrated Smelting Furnace's 40 FE per lane-tick. */
    public static final int ENERGY_PER_BASE_TICK = 50;
    private static final int RECEIVE_RATE = PoweredMachineSupport.GOLD_INPUT;

    private static final long RECIPE_REVALIDATE_TICKS = 100L;

    private final int[] progress = new int[CHANNELS];
    @SuppressWarnings("unchecked")
    private final RecipeManager.CachedCheck<SingleRecipeInput, SmeltingRecipe>[] quickChecks = new RecipeManager.CachedCheck[CHANNELS];
    private final ItemStack[] cachedInputs = new ItemStack[CHANNELS];
    private final ItemStack[] cachedResults = new ItemStack[CHANNELS];
    private final long[] recipeCheckedTick = new long[CHANNELS];
    private final MachineEnergyStorage energy = new MachineEnergyStorage(ENERGY_CAPACITY, RECEIVE_RATE, this::setChanged);
    private final ItemStackHandler inventory = new ItemStackHandler(UPGRADE_START + UPGRADE_COUNT) {
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            if (slot >= UPGRADE_START) return SpeedUpgradeHelper.isSpeedUpgrade(stack);
            return slot >= INPUT_START && slot < OUTPUT_START;
        }
        @Override protected void onContentsChanged(int slot) { setChanged(); }
    };
    private final ContainerData data = new ContainerData() {
        @Override public int get(int index) {
            return switch (index) {
                case 0 -> energy.getEnergyStored() & 0xFFFF;
                case 1 -> energy.getEnergyStored() >>> 16;
                case 2, 3, 4 -> progress[index - 2];
                case 5 -> PROCESS_TICKS;
                case 6 -> SpeedUpgradeHelper.tier(inventory, UPGRADE_START, UPGRADE_COUNT);
                default -> 0;
            };
        }
        @Override public void set(int index, int value) {
            if (index == 0) energy.setStored((energy.getEnergyStored() & 0xFFFF0000) | (value & 0xFFFF));
            else if (index == 1) energy.setStored((energy.getEnergyStored() & 0xFFFF) | ((value & 0xFFFF) << 16));
            else if (index >= 2 && index <= 4) progress[index - 2] = value;
        }
        @Override public int getCount() { return 7; }
    };

    public ElectricFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ELECTRIC_FURNACE.get(), pos, state);
        for (int i = 0; i < CHANNELS; i++) {
            quickChecks[i] = RecipeManager.createCheck(RecipeType.SMELTING);
            cachedInputs[i] = ItemStack.EMPTY;
            cachedResults[i] = ItemStack.EMPTY;
            recipeCheckedTick[i] = Long.MIN_VALUE;
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, ElectricFurnaceBlockEntity furnace) {
        if (level.isClientSide()) return;
        PoweredMachineSupport.pullEnergy(level, pos, furnace.energy, RECEIVE_RATE);
        int step = SpeedUpgradeHelper.progressStep(furnace.inventory, UPGRADE_START, UPGRADE_COUNT, PROCESS_TICKS);
        boolean changed = false;
        boolean working = false;
        for (int channel = 0; channel < CHANNELS; channel++) {
            ItemStack result = furnace.recipeResult(channel);
            if (result == null || !furnace.canOutput(channel, result)) {
                if (furnace.progress[channel] != 0) { furnace.progress[channel] = 0; changed = true; }
                continue;
            }
            int advance = Math.min(step, PROCESS_TICKS - furnace.progress[channel]);
            int cost = ENERGY_PER_BASE_TICK * advance;
            if (furnace.energy.getEnergyStored() < cost) continue;
            furnace.energy.consume(cost);
            working = true;
            furnace.progress[channel] += advance;
            changed = true;
            if (furnace.progress[channel] >= PROCESS_TICKS) {
                furnace.inventory.extractItem(INPUT_START + channel, 1, false);
                furnace.insertOutput(channel, result);
                furnace.progress[channel] = 0;
            }
        }
        if (changed) furnace.setChanged();
        var lit = com.industrialcrops.block.ElectricFurnaceBlock.LIT;
        if (state.getValue(lit) != working) level.setBlock(pos, state.setValue(lit, working), 3);
    }

    private @Nullable ItemStack recipeResult(int channel) {
        if (level == null) return null;
        ItemStack input = inventory.getStackInSlot(INPUT_START + channel);
        if (input.isEmpty()) {
            cachedInputs[channel] = ItemStack.EMPTY;
            cachedResults[channel] = ItemStack.EMPTY;
            recipeCheckedTick[channel] = Long.MIN_VALUE;
            return null;
        }
        long now = level.getGameTime();
        if (!cachedInputs[channel].isEmpty()
                && ItemStack.isSameItemSameComponents(cachedInputs[channel], input)
                && now - recipeCheckedTick[channel] < RECIPE_REVALIDATE_TICKS) {
            return cachedResults[channel].isEmpty() ? null : cachedResults[channel];
        }
        cachedInputs[channel] = input.copyWithCount(1);
        recipeCheckedTick[channel] = now;
        SingleRecipeInput recipeInput = new SingleRecipeInput(input);
        RecipeHolder<SmeltingRecipe> holder = quickChecks[channel].getRecipeFor(recipeInput, level).orElse(null);
        ItemStack result = holder == null ? ItemStack.EMPTY : holder.value().assemble(recipeInput, level.registryAccess());
        cachedResults[channel] = result.isEmpty() ? ItemStack.EMPTY : result;
        return cachedResults[channel].isEmpty() ? null : cachedResults[channel];
    }

    private boolean canOutput(int channel, ItemStack result) {
        ItemStack output = inventory.getStackInSlot(OUTPUT_START + channel);
        return output.isEmpty() || ItemStack.isSameItemSameComponents(output, result)
                && output.getCount() + result.getCount() <= output.getMaxStackSize();
    }
    private void insertOutput(int channel, ItemStack result) {
        int slot = OUTPUT_START + channel;
        ItemStack output = inventory.getStackInSlot(slot);
        if (output.isEmpty()) inventory.setStackInSlot(slot, result.copy());
        else { output.grow(result.getCount()); inventory.setStackInSlot(slot, output); }
    }

    private final MachineItemPort automation = MachineItemPort.processing(inventory, OUTPUT_START, CHANNELS);

    public MachineItemPort getAutomationHandler() { return automation; }

    public ItemStackHandler getInventory() { return inventory; }
    public EnergyStorage getEnergyStorage(@Nullable Direction side) { return energy; }
    public ContainerData getData() { return data; }
    @Override public Component getDisplayName() { return Component.translatable("block.industrialcrops.electric_furnace"); }
    @Override public @Nullable AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new ElectricFurnaceMenu(id, inv, this, worldPosition);
    }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries); tag.put("Inventory", inventory.serializeNBT(registries));
        tag.putInt("Energy", energy.getEnergyStored()); tag.putIntArray("Progress", progress);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries); if (tag.contains("Inventory")) inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
        MachineInventoryHelper.ensureSize(inventory, UPGRADE_START + UPGRADE_COUNT);
        energy.setStored(tag.getInt("Energy")); int[] loaded = tag.getIntArray("Progress");
        System.arraycopy(loaded, 0, progress, 0, Math.min(progress.length, loaded.length));
        Arrays.fill(cachedInputs, ItemStack.EMPTY);
        Arrays.fill(cachedResults, ItemStack.EMPTY);
        Arrays.fill(recipeCheckedTick, Long.MIN_VALUE);
    }
}
