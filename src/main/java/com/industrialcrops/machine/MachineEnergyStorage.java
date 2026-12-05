package com.industrialcrops.machine;

import net.neoforged.neoforge.energy.EnergyStorage;
import org.jetbrains.annotations.Nullable;

/** Shared machine FE buffer with optional dirty callback and internal mutation helpers. */
public final class MachineEnergyStorage extends EnergyStorage {
    private final @Nullable Runnable onChanged;

    public MachineEnergyStorage(int capacity, int maxReceive, @Nullable Runnable onChanged) {
        this(capacity, maxReceive, 0, onChanged);
    }

    public MachineEnergyStorage(int capacity, int maxReceive, int maxExtract, @Nullable Runnable onChanged) {
        super(capacity, maxReceive, maxExtract);
        this.onChanged = onChanged;
    }

    public void setStored(int value) {
        this.energy = Math.max(0, Math.min(this.capacity, value));
    }

    public void consume(int amount) {
        if (amount > 0) {
            this.energy = Math.max(0, this.energy - amount);
        }
    }

    public void consumeAndMark(int amount) {
        if (amount > 0) {
            this.energy = Math.max(0, this.energy - amount);
            markChanged();
        }
    }

    public void receiveInternal(int amount) {
        if (amount > 0) {
            this.energy = Math.min(this.capacity, this.energy + amount);
        }
    }

    public int maxExtractRate() {
        return Math.max(this.maxExtract, 1);
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        if (maxReceive <= 0) {
            return 0;
        }
        int accepted = super.receiveEnergy(maxReceive, simulate);
        if (!simulate && accepted > 0) {
            markChanged();
        }
        return accepted;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        if (maxExtract <= 0) {
            return 0;
        }
        int extracted = super.extractEnergy(maxExtract, simulate);
        if (!simulate && extracted > 0) {
            markChanged();
        }
        return extracted;
    }

    private void markChanged() {
        if (this.onChanged != null) {
            this.onChanged.run();
        }
    }
}
