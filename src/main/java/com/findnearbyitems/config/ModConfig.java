package com.findnearbyitems.config;

import com.findnearbyitems.FindNearbyItems;
import net.minecraftforge.common.config.Configuration;

import java.io.File;

public class ModConfig {
    private static Configuration config;

    public static int searchRange = 8;
    public static int highlightDuration = 10;
    public static boolean debugMode = false;

    public static void init(File configFile) {
        config = new Configuration(configFile);
        loadConfig();
    }

    public static void loadConfig() {
        try {
            config.load();

            searchRange = config.getInt(
                "searchRange",
                "general",
                8,
                1,
                64,
                "The range in blocks to search for containers (forms a cube: range x range x range)"
            );

            highlightDuration = config.getInt(
                "highlightDuration",
                "general",
                10,
                1,
                300,
                "How long containers stay highlighted in seconds"
            );

            debugMode = config.getBoolean(
                "debugMode",
                "general",
                false,
                "Enable detailed debug logging to help troubleshoot issues"
            );

        } catch (Exception e) {
            FindNearbyItems.logger.error("Error loading config", e);
        } finally {
            if (config.hasChanged()) {
                config.save();
            }
        }
    }

    public static void saveConfig() {
        config.get("general", "searchRange", 8).set(searchRange);
        config.get("general", "highlightDuration", 10).set(highlightDuration);
        config.get("general", "debugMode", false).set(debugMode);

        if (config.hasChanged()) {
            config.save();
        }
    }

    public static Configuration getConfig() {
        return config;
    }
}