package com.industrialcrops.client.model;

import com.industrialcrops.block.entity.SatelliteReceiverBlockEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public final class SatelliteReceiverModel extends GeoModel<SatelliteReceiverBlockEntity> {
   private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath("industrialcrops", "geo/block/satellite_receiver.geo.json");
   private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("industrialcrops", "textures/block/satellite_receiver.png");
   private static final ResourceLocation ANIMATION = ResourceLocation.fromNamespaceAndPath("industrialcrops", "animations/block/satellite_receiver.animation.json");

   public ResourceLocation getModelResource(SatelliteReceiverBlockEntity machine) {
      return MODEL;
   }

   public ResourceLocation getTextureResource(SatelliteReceiverBlockEntity machine) {
      return TEXTURE;
   }

   public ResourceLocation getAnimationResource(SatelliteReceiverBlockEntity machine) {
      return ANIMATION;
   }
}
