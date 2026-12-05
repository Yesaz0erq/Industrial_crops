package com.industrialcrops.curios;

import java.util.List;
import java.util.ArrayList;
import java.util.function.Function;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Complete item state is stored independently of the visible menu page. */
public final class UltimateCarroteStorage {
    private static final String CONTENTS = "CarroteBagContents";
    public static final int MAX_SLOTS = 54;
    private UltimateCarroteStorage() {}

    public static boolean accepts(ItemStack stack) {
        return !stack.isEmpty() && CarroteCuriosItems.isAccessory(stack)
                && !stack.is(CarroteCuriosItems.ULTIMATE.get());
    }

    public static boolean containsItem(ItemStack bag, Item accessory) {
        if (!bag.is(CarroteCuriosItems.ULTIMATE.get()) || accessory == CarroteCuriosItems.ULTIMATE.get()) return false;
        CompoundTag data = bag.getTag();
        if (data == null || !data.contains(CONTENTS, Tag.TAG_LIST)) return false;
        ListTag list = data.getList(CONTENTS, Tag.TAG_COMPOUND);
        if (list.isEmpty()) return false;
        String expectedId = BuiltInRegistries.ITEM.getKey(accessory).toString();
        int limit = Math.min(MAX_SLOTS, list.size());
        for (int i = 0; i < limit; i++) {
            CompoundTag entry = list.getCompound(i);
            if (entry.getInt("Count") > 0 && expectedId.equals(entry.getString("id"))) return true;
        }
        return false;
    }

    public static boolean containsSpent(ItemStack bag, Item accessory) {
        if (!bag.is(CarroteCuriosItems.ULTIMATE.get())) return false;
        CompoundTag data = bag.getTag();
        if (data == null || !data.contains(CONTENTS, Tag.TAG_LIST)) return false;
        ListTag list = data.getList(CONTENTS, Tag.TAG_COMPOUND);
        if (list.isEmpty()) return false;
        String expectedId = BuiltInRegistries.ITEM.getKey(accessory).toString();
        int limit = Math.min(MAX_SLOTS, list.size());
        for (int i = 0; i < limit; i++) {
            CompoundTag entry = list.getCompound(i);
            if (entry.getInt("Count") > 0 && expectedId.equals(entry.getString("id"))
                    && entry.contains("tag", Tag.TAG_COMPOUND)
                    && entry.getCompound("tag").getBoolean(CarroteCuriosEffects.SPENT)) {
                return true;
            }
        }
        return false;
    }

    public static ItemStack findFirst(ItemStack bag, RegistryAccess registries, Function<ItemStack, ItemStack> selector) {
        if (!bag.is(CarroteCuriosItems.ULTIMATE.get())) return ItemStack.EMPTY;
        CompoundTag data = bag.getTag();
        if (data == null || !data.contains(CONTENTS, Tag.TAG_LIST)) return ItemStack.EMPTY;
        ListTag list = data.getList(CONTENTS, Tag.TAG_COMPOUND);
        int limit = Math.min(MAX_SLOTS, list.size());
        for (int i = 0; i < limit; i++) {
            CompoundTag entry = list.getCompound(i);
            if (entry.getInt("Count") <= 0) continue;
            ItemStack parsed = ItemStack.of(entry);
            if (!accepts(parsed)) continue;
            ItemStack chosen = selector.apply(parsed);
            if (!chosen.isEmpty()) return chosen;
        }
        return ItemStack.EMPTY;
    }

    public static List<ItemStack> contents(ItemStack bag, RegistryAccess registries) {
        if (!bag.is(CarroteCuriosItems.ULTIMATE.get())) return List.of();
        CompoundTag data = bag.getTag();
        if (data == null || !data.contains(CONTENTS, Tag.TAG_LIST)) return List.of();
        var list = data.getList(CONTENTS, Tag.TAG_COMPOUND);
        if (list.isEmpty()) return List.of();
        int limit = Math.min(MAX_SLOTS, list.size());
        var result = new ArrayList<ItemStack>(limit);
        for (int i = 0; i < limit; i++) {
            result.add(ItemStack.of(list.getCompound(i)));
        }
        return result;
    }

    public static void save(ItemStack bag, List<ItemStack> contents, RegistryAccess registries) {
        var list = new ListTag();
        int last = contents.size() - 1;
        while (last >= 0 && contents.get(last).isEmpty()) last--;
        for (int i = 0; i <= last && i < MAX_SLOTS; i++) list.add(contents.get(i).isEmpty() ? new CompoundTag() : contents.get(i).save(new CompoundTag()));
        CompoundTag tag = bag.getOrCreateTag();
            if (list.isEmpty()) tag.remove(CONTENTS);
            else tag.put(CONTENTS, list);

    }

    public static void replace(ItemStack bag, int index, ItemStack stack, RegistryAccess registries) {
        var items = new ArrayList<>(contents(bag, registries));
        if (index < 0 || index >= items.size()) return;
        items.set(index, stack.copy());
        save(bag, items, registries);
    }

    public static Tag rawContentsTag(ItemStack bag) {
        CompoundTag data = bag.getTag();
        return data == null ? null : data.get(CONTENTS);
    }

    public static int rows(List<ItemStack> contents) {
        int count = 0;
        for (int i = 0, n = contents.size(); i < n; i++) {
            if (!contents.get(i).isEmpty()) count++;
        }
        return Math.min(6, Math.max(2, (Math.min(MAX_SLOTS, count) / 9) + 2));
    }
}
