package com.findnearbyitems.client;

import com.findnearbyitems.FindNearbyItems;
import com.findnearbyitems.client.gui.GuiContainerFinder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;

@Mod.EventBusSubscriber(Side.CLIENT)
public class KeyBindings {
    public static final String CATEGORY = "key.categories.findnearbyitems";
    public static KeyBinding openGui;

    public static void init() {
        openGui = new KeyBinding("key.findnearbyitems.open", Keyboard.KEY_H, CATEGORY);
        ClientRegistry.registerKeyBinding(openGui);
        FindNearbyItems.logger.info("Registered keybinding: H key for opening container finder GUI");
    }

    @SubscribeEvent
    public static void onKeyInput(InputEvent.KeyInputEvent event) {
        if (openGui.isPressed()) {
            FindNearbyItems.logger.info("Key pressed! Opening container finder GUI...");
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.player != null && mc.world != null) {
                FindNearbyItems.logger.info("Player and world are valid, opening GUI");
                mc.displayGuiScreen(new GuiContainerFinder());
            } else {
                FindNearbyItems.logger.warn("Cannot open GUI: player=" + mc.player + ", world=" + mc.world);
            }
        }
    }
}