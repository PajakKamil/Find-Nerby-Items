package com.findnearbyitems;

import com.findnearbyitems.config.ModConfig;
import com.findnearbyitems.network.PacketHandler;
import com.findnearbyitems.proxy.CommonProxy;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.Logger;

@Mod(modid = FindNearbyItems.MODID, name = FindNearbyItems.NAME, version = FindNearbyItems.VERSION, guiFactory = "com.findnearbyitems.client.gui.GuiFactory")
public class FindNearbyItems {
    public static final String MODID = "findnearbyitems";
    public static final String NAME = "Find Nearby Items";
    public static final String VERSION = "1.0.0";

    @SidedProxy(clientSide = "com.findnearbyitems.proxy.ClientProxy", serverSide = "com.findnearbyitems.proxy.CommonProxy")
    public static CommonProxy proxy;

    public static Logger logger;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        logger = event.getModLog();
        logger.info("Find Nearby Items mod initializing...");
        ModConfig.init(event.getSuggestedConfigurationFile());
        logger.info("Config loaded: searchRange=" + ModConfig.searchRange + ", highlightDuration=" + ModConfig.highlightDuration);

        // Register network packets
        PacketHandler.init();
        logger.info("Network packets registered");

        // Proxy pre-initialization
        proxy.preInit(event);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        // Proxy initialization (keybindings, etc.)
        proxy.init(event);
        logger.info("Find Nearby Items mod initialization complete!");
    }
}