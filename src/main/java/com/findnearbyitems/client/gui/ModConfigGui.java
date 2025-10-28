package com.findnearbyitems.client.gui;

import com.findnearbyitems.FindNearbyItems;
import com.findnearbyitems.config.ModConfig;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.fml.client.config.GuiConfig;
import net.minecraftforge.fml.client.config.IConfigElement;

import java.util.ArrayList;
import java.util.List;

public class ModConfigGui extends GuiConfig {

    public ModConfigGui(GuiScreen parentScreen) {
        super(parentScreen,
                getConfigElements(),
                FindNearbyItems.MODID,
                false,
                false,
                "Find Nearby Items Configuration");
    }

    private static List<IConfigElement> getConfigElements() {
        List<IConfigElement> list = new ArrayList<>();

        // Add all categories from the config file
        list.addAll(new ConfigElement(ModConfig.getConfig().getCategory("general")).getChildElements());

        return list;
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        // Reload config when GUI is closed
        ModConfig.loadConfig();
    }
}