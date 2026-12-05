package com.industrialcrops.curios;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Complete item state is stored independently of the visible menu page. */
public final class UltimateCarroteStorage {
    private static final String CONTENTS = "CarroteBagContents";
    public static final int MAX_SLOTS = 54;
    private static final Map<CustomData, BagSummary> SUMMARY_CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final BagSummary EMPTY_SUMMARY = new BagSummary(Set.of(), false, false, ItemStack.EMPTY);

    private UltimateCarroteStorage() {}

    public static boolean accepts(ItemStack stack) {
        return !stack.isEmpty() && CarroteCuriosItems.isAccessory(stack)
                && !stack.is(CarroteCuriosItems.ULTIMATE.get());
    }

    public static boolean containsItem(ItemStack bag, Item accessory, HolderLookup.Provider registries) {
        if (!bag.is(CarroteCuriosItems.ULTIMATE.get()) || accessory == CarroteCuriosItems.ULTIMATE.get()) return false;
        return summary(bag, registries).items.contains(accessory);
    }

    public static boolean containsSpent(ItemStack bag, Item accessory, HolderLookup.Provider registries) {
        if (!bag.is(CarroteCuriosItems.ULTIMATE.get())) return false;
        BagSummary summary = summary(bag, registries);
        if (accessory == CarroteCuriosItems.SUBSTITUTE.get()) return summary.substituteSpent;
        if (accessory == CarroteCuriosItems.HELMET.get()) return summary.helmetSpent;
        return false;
    }

    public static ItemStack firstEffectiveCopy(ItemStack bag, HolderLookup.Provider registries) {
        if (!bag.is(CarroteCuriosItems.ULTIMATE.get())) return ItemStack.EMPTY;
        ItemStack found = summary(bag, registries).firstEffectiveCopy;
        return found.isEmpty() ? ItemStack.EMPTY : found.copy();
    }

    private static BagSummary summary(ItemStack bag, HolderLookup.Provider registries) {
        CustomData customData = bag.get(DataComponents.CUSTOM_DATA);
        if (customData == null) return EMPTY_SUMMARY;
        BagSummary cached = SUMMARY_CACHE.get(customData);
        if (cached != null) return cached;
        @SuppressWarnings("deprecation")
        CompoundTag data = customData.getUnsafe();
        if (!data.contains(CONTENTS, Tag.TAG_LIST)) {
            SUMMARY_CACHE.put(customData, EMPTY_SUMMARY);
            return EMPTY_SUMMARY;
        }
        ListTag list = data.getList(CONTENTS, Tag.TAG_COMPOUND);
        if (list.isEmpty()) {
            SUMMARY_CACHE.put(customData, EMPTY_SUMMARY);
            return EMPTY_SUMMARY;
        }
        Set<Item> items = Collections.newSetFromMap(new IdentityHashMap<>());
        boolean substituteSpent = false;
        boolean helmetSpent = false;
        ItemStack firstCopy = ItemStack.EMPTY;
        int limit = Math.min(MAX_SLOTS, list.size());
        for (int i = 0; i < limit; i++) {
            ItemStack parsed = ItemStack.parseOptional(registries, list.getCompound(i));
            if (!accepts(parsed)) continue;
            items.add(parsed.getItem());
            if (!substituteSpent && parsed.is(CarroteCuriosItems.SUBSTITUTE.get()) && CarroteCuriosEffects.isSpent(parsed)) {
                substituteSpent = true;
            }
            if (!helmetSpent && parsed.is(CarroteCuriosItems.HELMET.get()) && CarroteCuriosEffects.isSpent(parsed)) {
                helmetSpent = true;
            }
            if (firstCopy.isEmpty() && CarroteCuriosEffects.isEffectiveCopyItem(parsed.getItem())) {
                firstCopy = parsed;
            }
        }
        BagSummary built = new BagSummary(items, substituteSpent, helmetSpent, firstCopy);
        SUMMARY_CACHE.put(customData, built);
        return built;
    }

    @SuppressWarnings("deprecation")
    public static List<ItemStack> contents(ItemStack bag, HolderLookup.Provider registries) {
        if (!bag.is(CarroteCuriosItems.ULTIMATE.get())) return List.of();
        CustomData customData = bag.get(DataComponents.CUSTOM_DATA);
        if (customData == null) return List.of();
        CompoundTag data = customData.getUnsafe();
        if (!data.contains(CONTENTS, Tag.TAG_LIST)) return List.of();
        var list = data.getList(CONTENTS, Tag.TAG_COMPOUND);
        if (list.isEmpty()) return List.of();
        int limit = Math.min(MAX_SLOTS, list.size());
        var result = new ArrayList<ItemStack>(limit);
        for (int i = 0; i < limit; i++) {
            result.add(ItemStack.parseOptional(registries, list.getCompound(i)));
        }
        return result;
    }

    private record BagSummary(Set<Item> items, boolean substituteSpent, boolean helmetSpent, ItemStack firstEffectiveCopy) {}

    public static void save(ItemStack bag, List<ItemStack> contents, HolderLookup.Provider registries) {
        var list = new ListTag();
        int last = contents.size() - 1;
        while (last >= 0 && contents.get(last).isEmpty()) last--;
        for (int i = 0; i <= last && i < MAX_SLOTS; i++) list.add(contents.get(i).saveOptional(registries));
        CustomData.update(DataComponents.CUSTOM_DATA, bag, tag -> {
            if (list.isEmpty()) tag.remove(CONTENTS);
            else tag.put(CONTENTS, list);
        });
    }

    public static void replace(ItemStack bag, int index, ItemStack stack, HolderLookup.Provider registries) {
        var items = new ArrayList<>(contents(bag, registries));
        if (index < 0 || index >= items.size()) return;
        items.set(index, stack.copy());
        save(bag, items, registries);
    }

    public static int rows(List<ItemStack> contents) {
        int count = 0;
        for (int i = 0, n = contents.size(); i < n; i++) {
            if (!contents.get(i).isEmpty()) count++;
        }
        return Math.min(6, Math.max(2, (Math.min(MAX_SLOTS, count) / 9) + 2));
    }
}
