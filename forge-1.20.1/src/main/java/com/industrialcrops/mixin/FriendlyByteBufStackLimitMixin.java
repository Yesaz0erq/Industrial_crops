package com.industrialcrops.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Carry oversized counts in the share tag while retaining the 1.20.1 packet layout. */
@Mixin(FriendlyByteBuf.class)
public abstract class FriendlyByteBufStackLimitMixin {
    @Unique private static final String INDUSTRIALCROPS_COUNT = "industrialcrops:network_count";

    @WrapOperation(method = "writeItemStack", remap = false,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getCount()I", remap = true))
    private int industrialcrops$boundedWireCount(ItemStack stack, Operation<Integer> original) {
        return Math.min(Byte.MAX_VALUE, original.call(stack));
    }

    @WrapOperation(method = "writeItemStack", remap = false,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/FriendlyByteBuf;writeNbt(Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/network/FriendlyByteBuf;", remap = true))
    private FriendlyByteBuf industrialcrops$writeFullCount(FriendlyByteBuf buffer, CompoundTag tag,
                                                           Operation<FriendlyByteBuf> original,
                                                           @Local(argsOnly = true) ItemStack stack) {
        if (stack.getCount() > Byte.MAX_VALUE) {
            tag = tag == null ? new CompoundTag() : tag.copy();
            tag.putInt(INDUSTRIALCROPS_COUNT, stack.getCount());
        }
        return original.call(buffer, tag);
    }

    @WrapOperation(method = "readItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;readShareTag(Lnet/minecraft/nbt/CompoundTag;)V", remap = false))
    private void industrialcrops$readFullCount(ItemStack stack, CompoundTag tag, Operation<Void> original) {
        if (tag != null && tag.contains(INDUSTRIALCROPS_COUNT, Tag.TAG_INT)) {
            stack.setCount(tag.getInt(INDUSTRIALCROPS_COUNT));
            tag.remove(INDUSTRIALCROPS_COUNT);
            if (tag.isEmpty()) tag = null;
        }
        original.call(stack, tag);
    }
}
