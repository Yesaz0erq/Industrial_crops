package com.industrialcrops.curios;

import com.industrialcrops.registry.ModItems;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

/** Loaded only when Curios is present. No optional API types escape this boundary. */
public final class CuriosIntegration {
    private CuriosIntegration() {}

    public static void registerItems() {
        ICurioItem accessory = new ICurioItem() {};
        CarroteCuriosItems.ITEMS.getEntries().forEach(item -> CuriosApi.registerCurio(item.get(), accessory));
        CuriosApi.registerCurio(ModItems.REMOTE_ACCESS_DEVICE.get(), accessory);
    }

    public static boolean isEquipped(LivingEntity entity, Item item) {
        return visitStacks(entity, false, stack -> stack.is(item));
    }

    public static boolean visitStacks(LivingEntity entity, boolean carroteSlotOnly, Predicate<ItemStack> visitor) {
        var inventory = CuriosApi.getCuriosInventory(entity).orElse(null);
        if (inventory == null) return false;
        for (var entry : inventory.getCurios().entrySet()) {
            if (carroteSlotOnly && !entry.getKey().equals("carrote")) continue;
            var slots = entry.getValue().getStacks();
            for (int i = 0; i < slots.getSlots(); i++) {
                ItemStack stack = slots.getStackInSlot(i);
                if (!stack.isEmpty() && visitor.test(stack)) return true;
            }
        }
        return false;
    }

    public static List<ItemStack> stacks(LivingEntity entity, boolean carroteSlotOnly) {
        List<ItemStack> result = new ArrayList<>();
        visitStacks(entity, carroteSlotOnly, stack -> {
            result.add(stack);
            return false;
        });
        return result;
    }
}
