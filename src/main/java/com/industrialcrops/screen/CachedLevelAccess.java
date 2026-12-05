package com.industrialcrops.screen;

import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;

/** Caches a menu's {@link ContainerLevelAccess} across per-tick {@code stillValid} calls. */
final class CachedLevelAccess {
    private Level level;
    private BlockPos pos;
    private ContainerLevelAccess access;

    ContainerLevelAccess get(Level level, BlockPos pos) {
        if (this.access == null || this.level != level || !pos.equals(this.pos)) {
            this.level = level;
            this.pos = pos.immutable();
            this.access = ContainerLevelAccess.create(level, this.pos);
        }
        return this.access;
    }
}
