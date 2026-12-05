package com.industrialcrops.registry;

import com.industrialcrops.crop.CropGenetics;
import com.industrialcrops.curios.CarroteCuriosItems;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.CreativeModeTab.Output;
import net.minecraft.world.level.ItemLike;

public final class CreativeSectionCatalog {
   private static volatile List<CreativeSectionCatalog.Section> cachedCombined;

   private CreativeSectionCatalog() {
   }

   public static List<CreativeSectionCatalog.Section> combinedSections() {
      List<CreativeSectionCatalog.Section> cached = cachedCombined;
      if (cached != null) {
         return cached;
      }
      cached = List.of(
         section(
            "itemGroup.industrialcrops.section.industrial_crops",
            "industrialcrops",
            "industrial_crops",
            // Guide
            item(ModItems.FIELD_GUIDE),

            // Crops and seeds; keep the genetics-aware creative factories.
            crop(ModItems.INDUSTRIAL_CARROT),
            crop(ModItems.BAGGED_INDUSTRIAL_CARROT),
            crop(ModItems.INDUSTRIAL_POTATO),
            crop(ModItems.BAGGED_INDUSTRIAL_POTATO),
            crop(ModItems.INDUSTRIAL_WHEAT),
            crop(ModItems.BAGGED_INDUSTRIAL_WHEAT_SEEDS),
            crop(ModItems.BAGGED_INDUSTRIAL_MELON_SEEDS),
            crop(ModItems.BAGGED_INDUSTRIAL_PUMPKIN_SEEDS),
            crop(ModItems.INDUSTRIAL_MELON),
            crop(ModItems.INDUSTRIAL_PUMPKIN),
            crop(ModItems.PRISM_POD_SEEDS),
            crop(ModItems.BAGGED_PRISM_POD_SEEDS),
            crop(ModItems.PRISM_POD),
            crop(ModItems.EMBERCOIL_SEEDS),
            crop(ModItems.BAGGED_EMBERCOIL_SEEDS),
            crop(ModItems.EMBERCOIL),
            crop(ModItems.STARBLOOM_SEEDS),
            crop(ModItems.BAGGED_STARBLOOM_SEEDS),
            crop(ModItems.STARBLOOM),
            crop(ModItems.NEONBULB_SEEDS),
            crop(ModItems.BAGGED_NEONBULB_SEEDS),
            crop(ModItems.NEONBULB),
            crop(ModItems.FLUXSTALK_SEEDS),
            crop(ModItems.BAGGED_FLUXSTALK_SEEDS),
            crop(ModItems.FLUXSTALK),

            // Crop derivatives, growing supplies, animal supplies and comet wood.
            item(ModItems.EMPTY_BAG),
            item(ModItems.FERTILIZER_FAST_GROWTH),
            item(ModItems.FERTILIZER_FERTILE_SOIL),
            item(ModItems.STRANGE_FERTILIZER),
            item(ModItems.COMET_SOIL),
            item(ModItems.FERTILE_FARMLAND),
            item(ModItems.REDSTONE_BONEMEAL),
            item(ModItems.FEED_BAG_BASIC),
            item(ModItems.FEED_BAG_HEALING),
            item(ModItems.FEED_BAG_GROWTH),
            item(ModItems.FEED_BAG_FAST_BREEDING),
            item(ModItems.FEED_BAG_RESISTANCE),
            item(ModItems.INDUSTRIAL_CARROT_BLOCK),
            item(ModItems.INDUSTRIAL_POTATO_BLOCK),
            item(ModItems.INDUSTRIAL_WHEAT_BLOCK),
            item(ModItems.EXPLOSIVE_POTATO),
            item(ModItems.BROWN_CREATE_SLIME_SPAWN_EGG),
            item(ModItems.GRAY_GEAR_SLIME_SPAWN_EGG),
            item(ModItems.GOLDEN_REDSTONE_LAMP_SLIME_SPAWN_EGG),
            item(ModItems.BLUE_COMPONENT_SUBSTRATE_SLIME_SPAWN_EGG),
            item(ModItems.FLUX_SLIME_SPAWN_EGG),
            item(ModItems.FLUX_ORE_GEL),
            item(ModItems.COMET_SAPLING),
            item(ModItems.COMET_LEAVES),
            item(ModItems.COMET_LOG),
            item(ModItems.COMET_WOOD),
            item(ModItems.STRIPPED_COMET_LOG),
            item(ModItems.STRIPPED_COMET_WOOD),
            item(ModItems.COMET_PLANKS),
            item(ModItems.COMET_STAIRS),
            item(ModItems.COMET_SLAB),
            item(ModItems.COMET_FENCE),
            item(ModItems.COMET_FENCE_GATE),
            item(ModItems.COMET_DOOR),
            item(ModItems.COMET_TRAPDOOR),
            item(ModItems.COMET_PRESSURE_PLATE),
            item(ModItems.COMET_BUTTON),
            item(ModItems.COMET_SIGN),
            item(ModItems.COMET_HANGING_SIGN),

            // Materials: biomass and fluids, minerals, crystal steel, fusion and AP steel.
            item(ModItems.COMET_FRUIT),
            item(ModItems.PLASMA_BERRY),
            item(ModItems.CONCENTRATED_PLASMA_JUICE_BUCKET),
            item(ModItems.FUSION_MELON),
            item(ModItems.BLACK_NEBULA_CARROT),
            item(ModItems.PURPLE_DRAGON_CARROT),
            item(ModItems.OMNI_CARROT),
            item(ModItems.TIDEGLASS_CARROT),
            item(ModItems.DEEPVEIN_CARROT),
            item(ModItems.CINDERHEART_CARROT),
            item(ModItems.CLOUDSTEP_CARROT),
            item(ModItems.OMNI_POTION),
            item(ModItems.OMNI_BUCKET),
            item(ModItems.COMPRESSED_POTATO_10K),
            item(ModItems.COMPRESSED_CARROT_10K),
            item(ModItems.COMPRESSED_WHEAT_10K),
            item(ModItems.GREEN_IRON_ORE),
            item(ModItems.GREEN_IRON_INGOT),
            item(ModItems.INV_ORE),
            item(ModItems.INV_INGOT),
            item(ModItems.TYCON_ORE),
            item(ModItems.TYCON_INGOT),
            item(ModItems.ENERGY_CRYSTAL),
            item(ModItems.CRYSTAL_INGOT),
            item(ModItems.FUSION_INGOT),
            item(ModItems.TYCON_PRESSURIZED_INGOT),
            item(ModItems.AP_STRUCTURAL_STEEL_PLATE),

            // Tools
            item(ModItems.FUSION_INGOT_PICKAXE),

            // Material storage blocks; separate from machine casings and devices.
            item(ModItems.GREEN_IRON_BLOCK),
            item(ModItems.INV_BLOCK),
            item(ModItems.TYCON_BLOCK),
            item(ModItems.AP_STRUCTURAL_STEEL_BLOCK),

            // Programming components: substrates first; each graded family stays together.
            item(ModItems.COMPONENT_SUBSTRATE),
            item(ModItems.UPGRADE_KIT_SUBSTRATE),
            item(ModItems.GUIDANCE_COMPONENT),
            item(ModItems.RAPID_FIRE_COMPONENT),
            item(ModItems.POWER_COMPONENT),
            item(ModItems.AUTOMATIC_COMPONENT),
            item(ModItems.GOLD_UPGRADE_KIT),
            item(ModItems.CRYSTAL_STEEL_UPGRADE_KIT),
            item(ModItems.SPEED_COMPONENT_1),
            item(ModItems.SPEED_COMPONENT_2),
            item(ModItems.SPEED_COMPONENT_3),
            item(ModItems.SPEED_COMPONENT_4),
            item(ModItems.INDUSTRIAL_STORAGE_COMPONENT_1),
            item(ModItems.INDUSTRIAL_STORAGE_COMPONENT_2),
            item(ModItems.INDUSTRIAL_STORAGE_COMPONENT_3),
            item(ModItems.INDUSTRIAL_STORAGE_COMPONENT_4),
            item(ModItems.DIMENSION_UPGRADE_COMPONENT),
            item(ModItems.INFINITE_DIMENSION_UPGRADE_COMPONENT),
            item(ModItems.MINING_UPGRADE_COMPONENT),
            item(ModItems.AP_EXPANSION_COMPONENT_1),
            item(ModItems.AP_EXPANSION_COMPONENT_2),
            item(ModItems.AP_EXPANSION_COMPONENT_3),
            item(ModItems.STORAGE_COMPONENT_10K),

            // Copper machines, storage blocks and transport.
            item(ModItems.COPPER_DEVICE_CASING),
            item(ModItems.ROOT_ORE_EXTRACTOR),
            item(ModItems.CROP_COMPRESSOR),
            item(ModItems.MIXER),
            item(ModItems.IRON_MIXER),
            item(ModItems.BASIC_MANIPULATOR),
            item(ModItems.GOLDEN_LAUNCH_SILO),
            item(ModItems.COPPER_FLUID_STORAGE_CABINET),
            item(ModItems.CARROT_CONTROL_DEVICE),
            item(ModItems.INDUSTRIAL_CROP_STORAGE_ARRAY),
            item(ModItems.PIPE),
            item(ModItems.INPUT_PIPE),
            item(ModItems.OUTPUT_PIPE),
            item(ModItems.BASIC_ENERGY_CABLE),

            // Iron machines, storage blocks and transport.
            item(ModItems.IRON_DEVICE_CASING),
            item(ModItems.CROP_ANALYSIS_DEVICE),
            item(ModItems.MELON_MODIFICATION_DEVICE),
            item(ModItems.INCUBATOR),
            item(ModItems.SLIME_INCUBATOR),
            item(ModItems.REINFORCED_CONTROL_DEVICE),
            item(ModItems.REINFORCED_INDUSTRIAL_STORAGE_ARRAY),
            item(ModItems.REINFORCED_PIPE),
            item(ModItems.REINFORCED_INPUT_PIPE),
            item(ModItems.REINFORCED_OUTPUT_PIPE),

            // Processor-gold machines and transport.
            item(ModItems.PROCESSOR_GOLD_DEVICE_CASING),
            item(ModItems.ADVANCED_MANIPULATOR),
            item(ModItems.AUTOMATIC_PLANTER),
            item(ModItems.PROCESSOR_PROGRAMMER),
            item(ModItems.MATTER_DIGITIZER),
            item(ModItems.DIGITIZED_ITEM_COPIER),
            item(ModItems.MATTER_RECONSTRUCTOR),
            item(ModItems.BIO_ENERGY_GENERATOR),
            item(ModItems.RESIDUE_INCINERATOR),
            item(ModItems.ELECTRIC_FURNACE),
            item(ModItems.ENERGY_BATTERY),
            item(ModItems.ADVANCED_ENERGY_CABLE),
            item(ModItems.GOLD_PLASMA_EXTRACTOR),
            item(ModItems.GOLD_FLUID_PIPE),
            item(ModItems.DIGITAL_MINIATURE_FOREST),
            item(ModItems.ADVANCED_INDUSTRIAL_STORAGE_DEVICE),
            item(ModItems.ITEM_NETWORK_TERMINAL),
            item(ModItems.REMOTE_ACCESS_DEVICE),
            item(ModItems.ADVANCED_PIPE),
            item(ModItems.ADVANCED_INPUT_PIPE),
            item(ModItems.ADVANCED_OUTPUT_PIPE),
            item(ModItems.PIPE_SORTER),

            // Crystal-steel machines, satellite equipment and rocket blocks.
            item(ModItems.CRYSTAL_STEEL_DEVICE_CASING),
            item(ModItems.CRYSTAL_STEEL_WORKBENCH),
            item(ModItems.CRAFTING_PROCESSOR),
            item(ModItems.TERRAIN_PROCESSOR),
            item(ModItems.ANIMAL_BREEDER),
            item(ModItems.SUPER_CROP_CULTIVATOR),
            item(ModItems.BIO_ENERGY_REACTOR),
            item(ModItems.CRYSTAL_LOGISTICS),
            item(ModItems.WIRELESS_ENERGY_TRANSMITTER),
            item(ModItems.SATELLITE_RECEIVER),
            item(ModItems.SATELLITE_CONTROL_DEVICE),
            item(ModItems.LAUNCH_SITE),
            item(ModItems.LAUNCH_PAD),
            item(ModItems.LAUNCH_GANTRY_FRAME),
            item(ModItems.SMALL_SATELLITE_ROCKET),
            item(ModItems.MEDIUM_SATELLITE_ROCKET),
            item(ModItems.LARGE_SATELLITE_ROCKET),

            // The Inv forge bridges crystal steel to AP steel.
            item(ModItems.ULTRA_HIGH_PRESSURE_INV_FORGE),

            // AP-steel casings, frames and machines.
            item(ModItems.AP_STEEL_CASING),
            item(ModItems.AP_STEEL_FRAME),
            item(ModItems.STRUCTURE_BUILDER),
            item(ModItems.AP_AGRICULTURE_CONTROLLER),
            item(ModItems.AP_LIVESTOCK_CONTROLLER),
            item(ModItems.AP_SLIME_FARM),
            item(ModItems.AP_CONDUIT),
            item(ModItems.AP_INPUT_CONDUIT),
            item(ModItems.AP_OUTPUT_CONDUIT),
            item(ModItems.AP_ENERGY_CABLE),
            item(ModItems.ORE_VEIN_DATA_COLLECTOR),
            item(ModItems.SUPER_COMPRESSOR),
            item(ModItems.INTEGRATED_SMELTING_FURNACE),
            item(ModItems.EXPANDABLE_STORAGE_DEVICE)
         ),
         section(
            "itemGroup.industrialcrops.section.carrote",
            "carrote",
            "carrote",
            item(CarroteItems.CARROTE_STEEL_DEVICE_CASING),
            item(CarroteItems.CARROTE),
            item(CarroteItems.CARROTE_STEEL_INGOT),
            item(CarroteItems.CARROTE_STEEL_BLOCK),
            item(CarroteItems.CARROTE_STEEL_FORGE),
            item(CarroteItems.MATERIAL_HARDENING_DEVICE),
            item(CarroteItems.UNIVERSAL_REPLICATION_DEVICE),
            item(CarroteItems.STABLE_MATTER_INGOT),
            item(CarroteItems.STABLE_MATTER_BLOCK),
            item(CarroteItems.MIMIC_BLOCK)
         ),
         section(
            "itemGroup.carrote_curios.section",
            "carrote_curios",
            "carrote_curios",
            item(CarroteCuriosItems.HARD),
            item(CarroteCuriosItems.STRENGTH),
            item(CarroteCuriosItems.AIRBORNE),
            item(CarroteCuriosItems.LUCK),
            item(CarroteCuriosItems.SMELTING),
            item(CarroteCuriosItems.TASTY),
            item(CarroteCuriosItems.PEACE),
            item(CarroteCuriosItems.NIGHT_VISION),
            item(CarroteCuriosItems.ENCHANTING),
            item(CarroteCuriosItems.ARCANE),
            item(CarroteCuriosItems.STEEL),
            item(CarroteCuriosItems.FALL),
            item(CarroteCuriosItems.FIRE_PROTECTION),
            item(CarroteCuriosItems.SWIFT),
            item(CarroteCuriosItems.HASTE),
            item(CarroteCuriosItems.SUBSTITUTE),
            item(CarroteCuriosItems.GREED),
            item(CarroteCuriosItems.FLIGHT),
            item(CarroteCuriosItems.MAGNET),
            item(CarroteCuriosItems.REACH),
            item(CarroteCuriosItems.UNBREAKABLE),
            item(CarroteCuriosItems.RESISTANCE),
            item(CarroteCuriosItems.POWER),
            item(CarroteCuriosItems.BLAST),
            item(CarroteCuriosItems.HELMET),
            item(CarroteCuriosItems.AMMO),
            item(CarroteCuriosItems.BREACH),
            item(CarroteCuriosItems.VAMPIRE),
            item(CarroteCuriosItems.PURIFY),
            item(CarroteCuriosItems.ARMOR_PIERCING),
            item(CarroteCuriosItems.THIEF),
            item(CarroteCuriosItems.EXPEL),
            item(CarroteCuriosItems.ULTIMATE)
         )
      );
      cachedCombined = cached;
      return cached;
   }

   public static void acceptFlat(List<CreativeSectionCatalog.Section> var0, Output var1) {
      for (CreativeSectionCatalog.Section var3 : var0) {
         for (Supplier var5 : var3.items()) {
            ItemStack var6 = (ItemStack)var5.get();
            if (!var6.isEmpty()) {
               var1.accept(var6);
            }
         }
      }
   }

   @SafeVarargs
   private static CreativeSectionCatalog.Section section(String var0, String var1, String var2, Supplier<ItemStack>... var3) {
      return new CreativeSectionCatalog.Section(
         // Forge 1.20.1 blits a texture file directly, rather than a GUI atlas sprite.
         Component.translatable(var0), new ResourceLocation(var1, "textures/gui/sprites/creative_sections/" + var2 + ".png"), List.of(var3)
      );
   }

   private static Supplier<ItemStack> item(Supplier<? extends ItemLike> var0) {
      return () -> new ItemStack((ItemLike)var0.get());
   }

   private static Supplier<ItemStack> crop(Supplier<? extends ItemLike> var0) {
      return () -> CropGenetics.createCreativeTemplate(new ItemStack((ItemLike)var0.get()), RandomSource.create());
   }

   public static record Section(Component title, ResourceLocation banner, List<Supplier<ItemStack>> items) {
   }
}
