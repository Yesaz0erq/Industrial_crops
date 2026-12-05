package com.industrialcrops.screen;

import com.industrialcrops.block.entity.MixerBlockEntity;
import com.industrialcrops.registry.ModBlocks;
import com.industrialcrops.registry.ModMenus;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public final class IronMixerMenu extends AbstractContainerMenu {
    private final CachedLevelAccess levelAccess = new CachedLevelAccess();
    public static final int INVENTORY_X = 8;
    public static final int INVENTORY_Y = 105;
    public static final int HOTBAR_Y = 163;
    private static final int FIRST_INGREDIENT_X = 26;
    private static final int INGREDIENT_Y = 35;
    private static final int BAG_X = 48;
    private static final int OUTPUT_X = 112;
    private static final int PROCESS_Y = 67;
    private static final int PLAYER_START = MixerBlockEntity.TOTAL_SLOTS;
    private static final int HOTBAR_START = PLAYER_START + 27;
    private static final int PLAYER_END = HOTBAR_START + 9;

    private final @Nullable MixerBlockEntity mixer;
    private final ItemStackHandler inventory;
    private final DataSlot progress;

    public IronMixerMenu(int containerId, Inventory playerInventory) {
        this(containerId, playerInventory, null);
    }

    public IronMixerMenu(int containerId, Inventory playerInventory, @Nullable MixerBlockEntity mixer) {
        super(ModMenus.IRON_MIXER.get(), containerId);
        this.mixer = mixer;
        inventory = mixer == null ? new ItemStackHandler(MixerBlockEntity.TOTAL_SLOTS) : mixer.getInventory();
        progress = mixer == null ? DataSlot.standalone() : new DataSlot() {
            @Override
            public int get() {
                return mixer.getProgress();
            }

            @Override
            public void set(int value) {
            }
        };
        addDataSlot(progress);

        for (int slot = 0; slot < MixerBlockEntity.INGREDIENT_SLOT_COUNT; slot++) {
            addMachineSlot(slot, FIRST_INGREDIENT_X + 18 * slot, INGREDIENT_Y);
        }
        addMachineSlot(MixerBlockEntity.BAG_SLOT, BAG_X, PROCESS_Y);
        addMachineSlot(MixerBlockEntity.OUTPUT_SLOT, OUTPUT_X, PROCESS_Y);

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(playerInventory, 9 + row * 9 + column,
                        INVENTORY_X + 18 * column, INVENTORY_Y + 18 * row));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(playerInventory, column, INVENTORY_X + 18 * column, HOTBAR_Y));
        }
    }

    private void addMachineSlot(int index, int x, int y) {
        addSlot(new SlotItemHandler(inventory, index, x, y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return canPlaceInMachine(index, stack);
            }

            @Override
            public int getMaxStackSize(ItemStack stack) {
                return Math.min(getMaxStackSize(), stack.getMaxStackSize());
            }

            @Override
            public void setChanged() {
                super.setChanged();
                if (mixer != null) {
                    mixer.setChanged();
                }
            }
        });
    }

    private boolean canPlaceInMachine(int slot, ItemStack stack) {
        if (mixer != null) {
            return inventory.isItemValid(slot, stack);
        }
        return progress.get() == 0 && inventory.getStackInSlot(MixerBlockEntity.OUTPUT_SLOT).isEmpty()
                && MixerBlockEntity.acceptsInSlot(slot, stack);
    }

    public int getScaledProgress(int width) {
        return Mth.clamp(progress.get() * width / MixerBlockEntity.IRON_MAX_PROGRESS, 0, width);
    }

    @Override
    public boolean stillValid(Player player) {
        return mixer == null || (!mixer.isRemoved() && mixer.getLevel() == player.level()
                && stillValid(this.levelAccess.get(player.level(), mixer.getBlockPos()),
                        player, ModBlocks.IRON_MIXER.get()));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        Slot slot = getSlot(slotIndex);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved;
        if (slotIndex < PLAYER_START) {
            moved = moveItemStackTo(stack, PLAYER_START, PLAYER_END, slotIndex == MixerBlockEntity.OUTPUT_SLOT);
        } else if (MixerBlockEntity.isAcceptedInput(stack)) {
            int start = MixerBlockEntity.isEmptyBag(stack)
                    ? MixerBlockEntity.BAG_SLOT : MixerBlockEntity.INGREDIENT_SLOT_START;
            int end = start == MixerBlockEntity.BAG_SLOT ? MixerBlockEntity.OUTPUT_SLOT : MixerBlockEntity.BAG_SLOT;
            moved = canPlaceInMachine(start, stack) && moveItemStackTo(stack, start, end, false);
        } else if (slotIndex < HOTBAR_START) {
            moved = moveItemStackTo(stack, HOTBAR_START, PLAYER_END, false);
        } else {
            moved = moveItemStackTo(stack, PLAYER_START, HOTBAR_START, false);
        }

        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        return original;
    }
}
