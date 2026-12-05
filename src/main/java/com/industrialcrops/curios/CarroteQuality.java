package com.industrialcrops.curios;

import com.industrialcrops.crop.CropQuality;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Accessory quality is independent of crop genetics and never rerolls existing stacks. */
public final class CarroteQuality {
    public static final String TAG = "CarroteQuality";

    private CarroteQuality() {}

    @SuppressWarnings("deprecation")
    public static CropQuality get(ItemStack stack) {
        int defaultQuality = CarroteCuriosItems.defaultQuality(stack.getItem());
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return CropQuality.byTier(defaultQuality);
        var tag = data.getUnsafe();
        return CropQuality.byTier(!tag.contains(TAG)
                ? defaultQuality
                : Math.max(defaultQuality, tag.getInt(TAG)));
    }

    public static void set(ItemStack stack, CropQuality quality) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(TAG, quality.tier()));
    }
}
