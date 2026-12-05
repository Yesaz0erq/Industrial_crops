package com.industrialcrops.client.model;

import com.industrialcrops.IndustrialCrops;
import com.industrialcrops.block.entity.WirelessEnergyTransmitterBlockEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public final class WirelessEnergyTransmitterModel extends GeoModel<WirelessEnergyTransmitterBlockEntity> {
    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(IndustrialCrops.MOD_ID, "geo/block/wireless_crystal_transmitter.geo.json");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(IndustrialCrops.MOD_ID, "textures/block/wireless_crystal_transmitter.png");
    private static final ResourceLocation ANIMATION = ResourceLocation.fromNamespaceAndPath(IndustrialCrops.MOD_ID, "animations/block/wireless_crystal_transmitter.animation.json");

    @Override public ResourceLocation getModelResource(WirelessEnergyTransmitterBlockEntity machine) {
        return MODEL;
    }
    @Override public ResourceLocation getTextureResource(WirelessEnergyTransmitterBlockEntity machine) {
        return TEXTURE;
    }
    @Override public ResourceLocation getAnimationResource(WirelessEnergyTransmitterBlockEntity machine) {
        return ANIMATION;
    }
}
