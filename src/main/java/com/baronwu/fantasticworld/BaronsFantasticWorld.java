package com.baronwu.fantasticworld;

import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.world.BiomeLoadingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(BaronsFantasticWorld.MOD_ID)
public final class BaronsFantasticWorld {
    public static final String MOD_ID = "barons_fantastic_world";
    public static final String MOD_NAME = "Baron's Fantastic World";

    private static final Logger LOGGER = LogManager.getLogger(MOD_NAME);

    public BaronsFantasticWorld() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModWorldGeneration.register(modEventBus);
        modEventBus.addListener(this::onCommonSetup);
        MinecraftForge.EVENT_BUS.register(this);
    }

    private void onCommonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(ModWorldGeneration::registerConfiguredFeatures);
        LOGGER.info("{} alpha.3 rift terrain loaded", MOD_NAME);
    }

    @SubscribeEvent
    public void onRegisterCommands(final RegisterCommandsEvent event) {
        BfwCommands.register(event.getDispatcher());
    }

    @SubscribeEvent
    public void onBiomeLoading(final BiomeLoadingEvent event) {
        ModWorldGeneration.addRiftTerrain(event);
    }
}
