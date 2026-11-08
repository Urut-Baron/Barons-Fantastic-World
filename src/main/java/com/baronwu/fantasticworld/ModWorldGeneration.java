package com.baronwu.fantasticworld;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.registry.WorldGenRegistries;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.GenerationStage;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.NoFeatureConfig;
import net.minecraftforge.common.world.BiomeGenerationSettingsBuilder;
import net.minecraftforge.event.world.BiomeLoadingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModWorldGeneration {
    public static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(ForgeRegistries.FEATURES, BaronsFantasticWorld.MOD_ID);

    public static final RegistryObject<RiftValleyFeature> RIFT_VALLEY = FEATURES.register(
            "rift_valley",
            () -> new RiftValleyFeature(NoFeatureConfig.CODEC));

    private static ConfiguredFeature<?, ?> configuredRiftValley;

    private ModWorldGeneration() {
    }

    public static void register(final IEventBus modEventBus) {
        FEATURES.register(modEventBus);
    }

    public static void registerConfiguredFeatures() {
        configuredRiftValley = Registry.register(
                WorldGenRegistries.CONFIGURED_FEATURE,
                new ResourceLocation(BaronsFantasticWorld.MOD_ID, "rift_valley"),
                RIFT_VALLEY.get().configured(NoFeatureConfig.INSTANCE));
    }

    public static void addRiftTerrain(final BiomeLoadingEvent event) {
        if (configuredRiftValley == null || event.getName() == null) {
            return;
        }

        Biome.Category category = event.getCategory();
        if (category == Biome.Category.NETHER || category == Biome.Category.THEEND) {
            return;
        }

        BiomeGenerationSettingsBuilder generation = event.getGeneration();
        generation.addFeature(GenerationStage.Decoration.RAW_GENERATION, configuredRiftValley);
    }
}
