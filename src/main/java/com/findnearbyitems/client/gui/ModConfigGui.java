package com.findnearbyitems.client.gui;

import com.findnearbyitems.FindNearbyItems;
import com.findnearbyitems.config.ModConfig;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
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
                I18n.format("config.findnearbyitems.title"));
    }

    private static List<IConfigElement> getConfigElements() {
        List<IConfigElement> list = new ArrayList<>();

        // Add all categories from the config file
        list.addAll(new ConfigElement(ModConfig.getConfig().getCategory("general")).getChildElements());
        list.addAll(new ConfigElement(ModConfig.getConfig().getCategory("appearance")).getChildElements());

        return list;
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        // Save and sync config when GUI is closed
        // super.onGuiClosed() already saves to Configuration object
        // Now we need to read those values into our static fields
        ModConfig.syncFromConfig();
    }
}