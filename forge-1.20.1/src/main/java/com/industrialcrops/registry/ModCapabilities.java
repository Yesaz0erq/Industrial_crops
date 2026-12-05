package com.industrialcrops.registry;

import com.industrialcrops.IndustrialCrops;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/** Forge-native counterpart of the Neo capability catalog, including side filtering and lifecycle. */
@Mod.EventBusSubscriber(modid = IndustrialCrops.MOD_ID)
public final class ModCapabilities {
    private static final ResourceLocation ITEMS_KEY = new ResourceLocation(IndustrialCrops.MOD_ID, "forge_items");
    private static final ResourceLocation ENERGY_KEY = new ResourceLocation(IndustrialCrops.MOD_ID, "forge_energy");
    private static final ResourceLocation FLUID_KEY = new ResourceLocation(IndustrialCrops.MOD_ID, "forge_fluid");
    private static volatile @Nullable Map<BlockEntityType<?>, List<Binding<?, ?>>> bindingsByType;

    private ModCapabilities() { }
    public static void register(RegisterCapabilitiesEvent event) { }

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<BlockEntity> event) {
        List<Binding<?, ?>> bindings = getBindings().get(event.getObject().getType());
        if (bindings == null) return;
        BlockEntity object = event.getObject();
        for (int i = 0; i < bindings.size(); i++) {
            bindings.get(i).attach(event, object);
        }
    }

    private static Map<BlockEntityType<?>, List<Binding<?, ?>>> getBindings() {
        Map<BlockEntityType<?>, List<Binding<?, ?>>> map = bindingsByType;
        if (map != null) return map;
        synchronized (ModCapabilities.class) {
            map = bindingsByType;
            if (map != null) return map;
            Map<BlockEntityType<?>, List<Binding<?, ?>>> built = new IdentityHashMap<>();
            add(built, ModBlockEntities.AP_SLIME_FARM.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.automation());
            add(built, ModBlockEntities.AP_SLIME_FARM.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.ORE_VEIN_DATA_COLLECTOR.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.ORE_VEIN_DATA_COLLECTOR.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.ANIMAL_BREEDER.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.itemCapability());
            add(built, ModBlockEntities.ANIMAL_BREEDER.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.energy());
            add(built, ModBlockEntities.ANIMAL_BREEDER.get(), ForgeCapabilities.FLUID_HANDLER, (machine, side) -> machine.tank());
            add(built, ModBlockEntities.WIRELESS_ENERGY_TRANSMITTER.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.LAUNCH_SITE.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.energy());
            add(built, ModBlockEntities.SATELLITE_CONTROL_DEVICE.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.energy());
            add(built, ModBlockEntities.LAUNCH_SITE.get(), ForgeCapabilities.FLUID_HANDLER, (machine, side) -> machine.tank());
            add(built, ModBlockEntities.SATELLITE_RECEIVER.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.STRUCTURE_BUILDER.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.BASIC_CONTROL_DEVICE.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getPipeItemHandler());
            add(built, CarroteBlockEntities.CARROTE_STEEL_FORGE.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, CarroteBlockEntities.MATERIAL_HARDENING_DEVICE.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.ROOT_ORE_EXTRACTOR.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.CROP_COMPRESSOR.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.CROP_ANALYSIS_DEVICE.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getInventory());
            add(built, ModBlockEntities.MELON_MODIFICATION_DEVICE.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.SLIME_INCUBATOR.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.INCUBATOR.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.INDUSTRIAL_CROP_STORAGE_ARRAY.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getItemHandler());
            add(built, ModBlockEntities.REINFORCED_INDUSTRIAL_STORAGE_ARRAY.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getInventory());
            add(built, ModBlockEntities.ADVANCED_INDUSTRIAL_STORAGE_DEVICE.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getPipeItemHandler());
            add(built, ModBlockEntities.REINFORCED_CONTROL_DEVICE.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getPipeItemHandler());
            add(built, ModBlockEntities.GOLDEN_LAUNCH_SILO.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAmmunitionInventory());
            add(built, ModBlockEntities.PROCESSOR_PROGRAMMER.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.AUTOMATIC_PLANTER.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.AUTOMATIC_PLANTER.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.TERRAIN_PROCESSOR.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.itemCapability());
            add(built, ModBlockEntities.CRAFTING_PROCESSOR.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.outputCapability());
            add(built, ModBlockEntities.CRYSTAL_LOGISTICS.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.itemCapability());
            add(built, ModBlockEntities.CRYSTAL_LOGISTICS.get(), ForgeCapabilities.FLUID_HANDLER, (machine, side) -> machine.fluidCapability());
            add(built, ModBlockEntities.ENERGY_CABLE.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage());
            add(built, ModBlockEntities.ELECTRIC_FURNACE.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.ELECTRIC_FURNACE.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.AP_AGRICULTURE.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.automation());
            add(built, ModBlockEntities.AP_AGRICULTURE.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.AP_LIVESTOCK.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.automation());
            add(built, ModBlockEntities.AP_LIVESTOCK.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.ULTRA_HIGH_PRESSURE_INV_FORGE.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.EXPANDABLE_STORAGE_DEVICE.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getPipeItemHandler());
            add(built, ModBlockEntities.SUPER_COMPRESSOR.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.INTEGRATED_SMELTING_FURNACE.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.INTEGRATED_SMELTING_FURNACE.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.SUPER_CROP_CULTIVATOR.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.ULTRA_HIGH_PRESSURE_INV_FORGE.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.DIGITAL_MINIATURE_FOREST.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.DIGITAL_MINIATURE_FOREST.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.MIXER.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.PIPE_SORTER.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getInputHandler());
            add(built, ModBlockEntities.GOLD_PLASMA_EXTRACTOR.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.GOLD_PLASMA_EXTRACTOR.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.GOLD_PLASMA_EXTRACTOR.get(), ForgeCapabilities.FLUID_HANDLER, (machine, side) -> machine.getOutputHandler());
            add(built, ModBlockEntities.CRYSTAL_STEEL_WORKBENCH.get(), ForgeCapabilities.FLUID_HANDLER, (machine, side) -> machine.getTank());
            add(built, ModBlockEntities.ADVANCED_INDUSTRIAL_STORAGE_DEVICE.get(), ForgeCapabilities.FLUID_HANDLER, (machine, side) -> machine.getTank());
            add(built, ModBlockEntities.COPPER_FLUID_STORAGE_CABINET.get(), ForgeCapabilities.FLUID_HANDLER, (machine, side) -> machine.getTank());
            add(built, ModBlockEntities.MATTER_DIGITIZER.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.MATTER_DIGITIZER.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.DIGITIZED_ITEM_COPIER.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.DIGITIZED_ITEM_COPIER.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.MATTER_RECONSTRUCTOR.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.MATTER_RECONSTRUCTOR.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.BIO_ENERGY_GENERATOR.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.BIO_ENERGY_GENERATOR.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.ENERGY_BATTERY.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.ENERGY_BATTERY.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            add(built, ModBlockEntities.RESIDUE_INCINERATOR.get(), ForgeCapabilities.ITEM_HANDLER, (machine, side) -> machine.getAutomationHandler());
            add(built, ModBlockEntities.RESIDUE_INCINERATOR.get(), ForgeCapabilities.ENERGY, (machine, side) -> machine.getEnergyStorage(side));
            bindingsByType = built;
            return built;
        }
    }

    private static <B extends BlockEntity, T> void add(Map<BlockEntityType<?>, List<Binding<?, ?>>> map,
            BlockEntityType<B> type, Capability<T> capability, BiFunction<B, Direction, T> factory) {
        ResourceLocation key = capability == ForgeCapabilities.ITEM_HANDLER ? ITEMS_KEY
                : capability == ForgeCapabilities.ENERGY ? ENERGY_KEY : FLUID_KEY;
        map.computeIfAbsent(type, ignored -> new ArrayList<>(2)).add(new Binding<>(key, capability, factory));
    }

    private record Binding<B extends BlockEntity, T>(ResourceLocation key, Capability<T> capability,
            BiFunction<B, Direction, T> factory) {
        @SuppressWarnings("unchecked")
        private void attach(AttachCapabilitiesEvent<BlockEntity> event, BlockEntity object) {
            Provider<B, T> provider = new Provider<>((B) object, capability, factory);
            event.addCapability(key, provider);
            event.addListener(provider::invalidate);
        }
    }

    private static final class Provider<B extends BlockEntity, T> implements ICapabilityProvider {
        private final B entity;
        private final Capability<T> capability;
        private final BiFunction<B, Direction, T> factory;
        @SuppressWarnings("unchecked")
        private final LazyOptional<T>[] values = new LazyOptional[7];
        private Provider(B entity, Capability<T> capability, BiFunction<B, Direction, T> factory) {
            this.entity = entity; this.capability = capability; this.factory = factory;
        }
        @Override
        public <R> LazyOptional<R> getCapability(Capability<R> requested, @Nullable Direction side) {
            if (requested != capability) return LazyOptional.empty();
            T value = factory.apply(entity, side);
            if (value == null) return LazyOptional.empty();
            int index = side == null ? 6 : side.ordinal();
            LazyOptional<T> existing = values[index];
            if (existing == null || !existing.isPresent()) {
                existing = LazyOptional.of(() -> value);
                values[index] = existing;
            }
            return existing.cast();
        }
        private void invalidate() {
            for (int i = 0; i < values.length; i++) {
                if (values[i] != null) {
                    values[i].invalidate();
                    values[i] = null;
                }
            }
        }
    }
}
