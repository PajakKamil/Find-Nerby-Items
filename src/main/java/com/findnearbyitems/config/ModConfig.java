package com.findnearbyitems.config;

import com.findnearbyitems.FindNearbyItems;
import net.minecraftforge.common.config.Configuration;

import java.io.File;

public class ModConfig {
    private static Configuration config;

    public static int searchRange = 8;
    public static int highlightDuration = 10;
    public static boolean debugMode = false;

    // Highlight color (RGB 0-255)
    public static int highlightColorR = 0;
    public static int highlightColorG = 255;
    public static int highlightColorB = 255;
    public static int highlightColorAlpha = 128;  // 0-255

    // GUI transparency (0-255, where 0 is fully transparent and 255 is fully opaque)
    public static int guiBackgroundAlpha = 224;  // Default 0xE0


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
                "The range in blocks to search for containers (forms a cube: range x range x range)",
                "config.findnearbyitems.searchRange"
            );

            highlightDuration = config.getInt(
                "highlightDuration",
                "general",
                10,
                1,
                300,
                "How long containers stay highlighted in seconds",
                "config.findnearbyitems.highlightDuration"
            );

            debugMode = config.getBoolean(
                "debugMode",
                "general",
                false,
                "Enable detailed debug logging to help troubleshoot issues",
                "config.findnearbyitems.debugMode"
            );

            highlightColorR = config.getInt(
                "highlightColorR",
                "appearance",
                0,
                0,
                255,
                "Red component of highlight color (0-255)",
                "config.findnearbyitems.highlightColorR"
            );

            highlightColorG = config.getInt(
                "highlightColorG",
                "appearance",
                255,
                0,
                255,
                "Green component of highlight color (0-255)",
                "config.findnearbyitems.highlightColorG"
            );

            highlightColorB = config.getInt(
                "highlightColorB",
                "appearance",
                255,
                0,
                255,
                "Blue component of highlight color (0-255)",
                "config.findnearbyitems.highlightColorB"
            );

            highlightColorAlpha = config.getInt(
                "highlightColorAlpha",
                "appearance",
                128,
                0,
                255,
                "Alpha (transparency) of highlight color (0-255, where 0 is fully transparent)",
                "config.findnearbyitems.highlightColorAlpha"
            );

            guiBackgroundAlpha = config.getInt(
                "guiBackgroundAlpha",
                "appearance",
                224,
                0,
                255,
                "Transparency of GUI background (0-255, where 0 is fully transparent and 255 is fully opaque)",
                "config.findnearbyitems.guiBackgroundAlpha"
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

        config.get("appearance", "highlightColorR", 0).set(highlightColorR);
        config.get("appearance", "highlightColorG", 255).set(highlightColorG);
        config.get("appearance", "highlightColorB", 255).set(highlightColorB);
        config.get("appearance", "highlightColorAlpha", 128).set(highlightColorAlpha);
        config.get("appearance", "guiBackgroundAlpha", 224).set(guiBackgroundAlpha);

        if (config.hasChanged()) {
            config.save();
        }
    }

    public static Configuration getConfig() {
        return config;
    }

    /**
     * Sync static fields from Configuration object without reloading from disk.
     * Used by config GUI to update values after user changes.
     */
    public static void syncFromConfig() {
        try {
            // Read values from Configuration object (already modified by GUI)
            searchRange = config.get("general", "searchRange", 8).getInt();
            highlightDuration = config.get("general", "highlightDuration", 10).getInt();
            debugMode = config.get("general", "debugMode", false).getBoolean();

            highlightColorR = config.get("appearance", "highlightColorR", 0).getInt();
            highlightColorG = config.get("appearance", "highlightColorG", 255).getInt();
            highlightColorB = config.get("appearance", "highlightColorB", 255).getInt();
            highlightColorAlpha = config.get("appearance", "highlightColorAlpha", 128).getInt();
            guiBackgroundAlpha = config.get("appearance", "guiBackgroundAlpha", 224).getInt();

            // Ensure config is saved to disk
            if (config.hasChanged()) {
                config.save();
            }
        } catch (Exception e) {
            FindNearbyItems.logger.error("Error syncing config", e);
        }
    }
}