package com.findnearbyitems.client.render;

import com.findnearbyitems.config.ModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import com.findnearbyitems.FindNearbyItems;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.SlotItemHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Highlights specific slots in container GUIs when the container is marked as highlighted
 */
@Mod.EventBusSubscriber(Side.CLIENT)
public class GuiContainerSlotHighlight {

    private static BlockPos lastLookedAtContainer = null;
    private static long lastLookupTime = 0;
    private static boolean isContainerOpen = false;

    // Reflection fields for SlotItemHandler
    private static Field slotItemHandlerIndexField = null;
    private static boolean slotItemHandlerIndexFieldInitialized = false;

    // Debug logging throttle
    private static long lastDebugLogTime = 0;
    private static String lastLoggedContainerClass = "";
    private static final long DEBUG_LOG_COOLDOWN_MS = 2000; // Log at most once every 2 seconds

    @SubscribeEvent
    public static void onGuiRenderPost(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (!(event.getGui() instanceof GuiContainer)) {
            return;
        }

        GuiContainer guiContainer = (GuiContainer) event.getGui();

        // Exclude player inventory GUIs (survival and creative)
        if (isPlayerInventoryGui(guiContainer)) {
            return;
        }

        Minecraft mc = Minecraft.getMinecraft();

        if (mc.player == null || mc.world == null) {
            return;
        }

        // Freeze all highlights when opening any container
        if (!isContainerOpen) {
            ContainerHighlighter.freezeAllTimers();
            isContainerOpen = true;
        }

        // Try to get the container's position
        BlockPos containerPos = getOpenContainerPosition(mc, guiContainer);
        if (containerPos == null) {
            return;
        }

        // Check if this container is highlighted
        if (!ContainerHighlighter.isHighlighted(containerPos)) {
            return;
        }

        // Get the highlighted slots for this container
        Map<String, Set<Integer>> highlightedSlots = ContainerHighlighter.getHighlightedSlots(containerPos);
        if (highlightedSlots.isEmpty()) {
            return;
        }

        // Collect all slot numbers to highlight
        Set<Integer> allSlots = new java.util.HashSet<>();
        for (Set<Integer> slots : highlightedSlots.values()) {
            allSlots.addAll(slots);
        }

        if (allSlots.isEmpty()) {
            return;
        }

        // Render highlights on the slots
        renderSlotHighlights(guiContainer, containerPos, allSlots);
    }

    /**
     * Checks if the GUI is a player inventory GUI (survival or creative)
     * These should never have slot highlighting as they're not world containers
     */
    private static boolean isPlayerInventoryGui(GuiContainer gui) {
        String className = gui.getClass().getName();
        // Check for vanilla inventory GUIs
        return className.equals("net.minecraft.client.gui.inventory.GuiInventory") ||
               className.equals("net.minecraft.client.gui.inventory.GuiContainerCreative");
    }

    /**
     * Checks if the GUI is an Ender Chest GUI
     */
    private static boolean isEnderChestGui(GuiContainer gui) {
        String className = gui.getClass().getSimpleName().toLowerCase();
        return className.contains("enderchest") ||
               (gui.inventorySlots != null &&
                gui.inventorySlots.getClass().getSimpleName().toLowerCase().contains("enderchest"));
    }

    /**
     * Gets the BlockPos of the container that's currently open
     */
    private static BlockPos getOpenContainerPosition(Minecraft mc, GuiContainer guiContainer) {
        // Check if this is an Ender Chest GUI
        if (isEnderChestGui(guiContainer)) {
            // Use BlockPos.ORIGIN as marker for Ender Chest
            return BlockPos.ORIGIN;
        }

        // Use cached position if we just looked at it (within 500ms)
        long currentTime = System.currentTimeMillis();
        if (lastLookedAtContainer != null && (currentTime - lastLookupTime) < 500) {
            return lastLookedAtContainer;
        }

        // Try ray tracing from where the player is looking
        RayTraceResult result = mc.objectMouseOver;
        if (result != null && result.typeOfHit == RayTraceResult.Type.BLOCK) {
            BlockPos pos = result.getBlockPos();
            TileEntity te = mc.world.getTileEntity(pos);
            if (te != null) {
                // Check for IInventory (vanilla containers) or IItemHandler capability (modern modded containers)
                if (te instanceof net.minecraft.inventory.IInventory || te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)) {
                    // Normalize for double chests
                    BlockPos normalizedPos = normalizeDoubleChestPosition(mc, pos);
                    lastLookedAtContainer = normalizedPos;
                    lastLookupTime = currentTime;
                    return normalizedPos;
                }
            }
        }

        // Fallback: Search nearby tile entities
        BlockPos playerPos = mc.player.getPosition();
        for (int x = -8; x <= 8; x++) {
            for (int y = -8; y <= 8; y++) {
                for (int z = -8; z <= 8; z++) {
                    BlockPos checkPos = playerPos.add(x, y, z);
                    TileEntity te = mc.world.getTileEntity(checkPos);
                    if (te != null) {
                        int teSlots = -1;

                        // Get slot count for IInventory
                        if (te instanceof net.minecraft.inventory.IInventory) {
                            teSlots = ((net.minecraft.inventory.IInventory) te).getSizeInventory();
                        }
                        // Get slot count for IItemHandler capability
                        else if (te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)) {
                            net.minecraftforge.items.IItemHandler handler = te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
                            if (handler != null) {
                                teSlots = handler.getSlots();
                            }
                        }

                        // Check if this could be the right container by comparing inventory sizes
                        if (teSlots > 0 && guiContainer.inventorySlots != null) {
                            int containerSlots = guiContainer.inventorySlots.inventorySlots.size();
                            // Container slots include player inventory, so check if it's reasonable
                            if (containerSlots >= teSlots) {
                                // Normalize for double chests
                                BlockPos normalizedPos = normalizeDoubleChestPosition(mc, checkPos);
                                lastLookedAtContainer = normalizedPos;
                                lastLookupTime = currentTime;
                                return normalizedPos;
                            }
                        }
                    }
                }
            }
        }

        return null;
    }

    /**
     * Normalizes double chest positions so both halves map to the same position
     */
    private static BlockPos normalizeDoubleChestPosition(Minecraft mc, BlockPos pos) {
        TileEntity te = mc.world.getTileEntity(pos);
        if (!(te instanceof net.minecraft.tileentity.TileEntityChest)) {
            return pos;
        }

        // Check all four adjacent positions for another chest
        BlockPos[] adjacentPositions = {
            pos.north(),  // -Z
            pos.south(),  // +Z
            pos.west(),   // -X
            pos.east()    // +X
        };

        BlockPos minPos = pos;
        long minKey = getPositionKey(pos);

        for (BlockPos adjacentPos : adjacentPositions) {
            TileEntity adjacentTe = mc.world.getTileEntity(adjacentPos);
            if (adjacentTe instanceof net.minecraft.tileentity.TileEntityChest) {
                // Found adjacent chest - use consistent ordering
                long adjKey = getPositionKey(adjacentPos);
                if (adjKey < minKey) {
                    minPos = adjacentPos;
                    minKey = adjKey;
                }
            }
        }

        return minPos;
    }

    /**
     * Creates a unique sorting key for BlockPos to ensure consistent ordering
     */
    private static long getPositionKey(BlockPos pos) {
        long x = (long)(pos.getX() & 0x3FFFFFF);
        long z = (long)(pos.getZ() & 0x3FFFFFF);
        long y = (long)(pos.getY() & 0xFFF);
        return (x << 38) | (z << 12) | y;
    }

    /**
     * Gets the actual handler index for a SlotItemHandler using reflection
     */
    private static int getSlotItemHandlerIndex(Slot slot) {
        if (!(slot instanceof SlotItemHandler)) {
            return slot.getSlotIndex(); // Fall back to regular slot index
        }

        try {
            // Try to get the index using reflection
            if (!slotItemHandlerIndexFieldInitialized) {
                try {
                    // Try direct field name first
                    slotItemHandlerIndexField = SlotItemHandler.class.getDeclaredField("index");
                    slotItemHandlerIndexField.setAccessible(true);
                } catch (NoSuchFieldException e) {
                    // Field not found, will use getSlotIndex() fallback
                }
                slotItemHandlerIndexFieldInitialized = true;
            }

            if (slotItemHandlerIndexField != null) {
                return slotItemHandlerIndexField.getInt(slot);
            }
        } catch (Exception e) {
            // Reflection failed, fall through to fallback
        }

        // Fallback: use getSlotIndex() which should work for most cases
        return slot.getSlotIndex();
    }

    /**
     * Builds a mapping from handler slot indices to GUI slot positions
     * This handles cases where slots are wrapped (like FilteredSlot) and slotIndex doesn't match position
     */
    private static Map<Integer, Integer> buildHandlerToGuiSlotMapping(Container container, BlockPos containerPos) {
        Map<Integer, Integer> mapping = new HashMap<>();

        // Get the TileEntity at the container position
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) {
            return mapping;
        }

        TileEntity te = mc.world.getTileEntity(containerPos);
        if (te == null) {
            return mapping;
        }

        // Get the IItemHandler for this container
        net.minecraftforge.items.IItemHandler targetHandler = null;
        if (te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)) {
            targetHandler = te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        }

        if (targetHandler == null) {
            // No IItemHandler, use traditional slot index matching
            return mapping;
        }

        // Build mapping by comparing items
        for (int guiSlotPos = 0; guiSlotPos < container.inventorySlots.size(); guiSlotPos++) {
            Slot slot = container.inventorySlots.get(guiSlotPos);

            // Skip player inventory slots
            if (slot.inventory instanceof net.minecraft.entity.player.InventoryPlayer) {
                continue;
            }

            // For each handler slot, check if this GUI slot's item matches
            for (int handlerIndex = 0; handlerIndex < targetHandler.getSlots(); handlerIndex++) {
                ItemStack handlerStack = targetHandler.getStackInSlot(handlerIndex);
                ItemStack guiStack = slot.getStack();

                // Compare items (both empty, or same item in same position)
                if (handlerStack.isEmpty() && guiStack.isEmpty()) {
                    // Both empty - can't reliably match, skip
                    continue;
                }

                if (!handlerStack.isEmpty() && !guiStack.isEmpty()) {
                    // Both have items - check if they're the same
                    if (ItemStack.areItemsEqual(handlerStack, guiStack) &&
                        ItemStack.areItemStackTagsEqual(handlerStack, guiStack) &&
                        handlerStack.getCount() == guiStack.getCount()) {
                        // Found a match!
                        mapping.put(handlerIndex, guiSlotPos);
                        break;
                    }
                }
            }
        }

        return mapping;
    }

    /**
     * Renders glowing overlay on specific slots
     */
    private static void renderSlotHighlights(GuiContainer guiContainer, BlockPos containerPos, Set<Integer> slotsToHighlight) {
        Container container = guiContainer.inventorySlots;

        // Calculate GUI coordinates
        int guiLeft = getGuiLeft(guiContainer);
        int guiTop = getGuiTop(guiContainer);

        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 300); // Render above items but below mouse hover
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);

        // Get highlight color from config
        float r = ModConfig.highlightColorR / 255.0f;
        float g = ModConfig.highlightColorG / 255.0f;
        float b = ModConfig.highlightColorB / 255.0f;

        // Calculate pulsing alpha based on time (smooth 0 to 1 range)
        float time = (System.currentTimeMillis() % 1500) / 1500.0f;
        float pulse = (float) Math.sin(time * Math.PI * 2) * 0.5f + 0.5f; // Normalize to 0-1
        float pulseAlpha = 0.3f + pulse * 0.35f; // Range: 0.3 to 0.65 (more prominent)

        // Throttle debug logging to prevent spam (only log every 2 seconds OR when container changes)
        long currentTime = System.currentTimeMillis();
        String containerClass = container.getClass().getSimpleName();
        boolean shouldLog = ModConfig.debugMode &&
            (currentTime - lastDebugLogTime > DEBUG_LOG_COOLDOWN_MS ||
             !containerClass.equals(lastLoggedContainerClass));

        // Build mapping from handler indices to GUI slot positions
        // This handles modded containers where slot wrappers don't match handler indices
        Map<Integer, Integer> handlerToGuiMapping = buildHandlerToGuiSlotMapping(container, containerPos);

        // Convert handler indices to GUI slot positions
        Set<Integer> guiSlotsToHighlight = new HashSet<>();
        for (Integer handlerIndex : slotsToHighlight) {
            if (handlerToGuiMapping.containsKey(handlerIndex)) {
                // We have a mapping - use the GUI position
                guiSlotsToHighlight.add(handlerToGuiMapping.get(handlerIndex));
            } else {
                // No mapping found - assume handler index = GUI position (works for vanilla containers)
                guiSlotsToHighlight.add(handlerIndex);
            }
        }

        if (shouldLog) {
            FindNearbyItems.logger.info("=== Slot Highlighting Debug ===");
            FindNearbyItems.logger.info("Container: " + containerClass);
            FindNearbyItems.logger.info("Handler slots to highlight: " + slotsToHighlight);
            FindNearbyItems.logger.info("GUI positions to highlight: " + guiSlotsToHighlight);
            FindNearbyItems.logger.info("Handler->GUI mapping: " + handlerToGuiMapping);
            FindNearbyItems.logger.info("Total slots in container: " + container.inventorySlots.size());
            lastDebugLogTime = currentTime;
            lastLoggedContainerClass = containerClass;
        }

        int highlightedCount = 0;
        for (int guiSlotPos = 0; guiSlotPos < container.inventorySlots.size(); guiSlotPos++) {
            Slot slot = container.inventorySlots.get(guiSlotPos);

            // Only highlight slots that belong to the open container (exclude player inventory)
            if (!(slot.inventory instanceof net.minecraft.entity.player.InventoryPlayer)) {
                if (shouldLog && guiSlotPos < 20) { // Log first 20 slots to avoid spam
                    FindNearbyItems.logger.info("  GUI slot " + guiSlotPos + ": type=" + slot.getClass().getSimpleName() +
                        ", slotIndex=" + slot.getSlotIndex() + ", shouldHighlight=" + guiSlotsToHighlight.contains(guiSlotPos) +
                        ", item=" + (!slot.getStack().isEmpty() ? slot.getStack().getDisplayName() : "empty"));
                }

                if (guiSlotsToHighlight.contains(guiSlotPos)) {
                    highlightedCount++;
                    int slotX = guiLeft + slot.xPos;
                    int slotY = guiTop + slot.yPos;

                    // Draw outer glow (larger, softer)
                    drawGlowEffect(slotX, slotY, 16, 16, r, g, b, pulseAlpha * 0.5f, 4);

                    // Draw bright border
                    drawGlowingBorder(slotX, slotY, 16, 16, r, g, b, pulseAlpha);

                    // Draw semi-transparent overlay with more opacity
                    drawRect(slotX, slotY, slotX + 16, slotY + 16,
                        toColor(r, g, b, pulseAlpha * 0.4f));
                }
            }
        }

        if (shouldLog) {
            FindNearbyItems.logger.info("Highlighted " + highlightedCount + " slots");
            FindNearbyItems.logger.info("===============================");
        }

        GlStateManager.enableDepth();
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }

    /**
     * Draws a soft glow effect around a slot
     */
    private static void drawGlowEffect(int x, int y, int width, int height, float r, float g, float b, float alpha, int glowSize) {
        for (int i = glowSize; i > 0; i--) {
            float layerAlpha = alpha * (1.0f - (float)i / glowSize) * 0.5f;
            int offset = i;

            // Top
            drawRect(x - offset, y - offset, x + width + offset, y - offset + 1,
                    toColor(r, g, b, layerAlpha));
            // Bottom
            drawRect(x - offset, y + height + offset - 1, x + width + offset, y + height + offset,
                    toColor(r, g, b, layerAlpha));
            // Left
            drawRect(x - offset, y - offset, x - offset + 1, y + height + offset,
                    toColor(r, g, b, layerAlpha));
            // Right
            drawRect(x + width + offset - 1, y - offset, x + width + offset, y + height + offset,
                    toColor(r, g, b, layerAlpha));
        }
    }

    /**
     * Draws a glowing border around a slot
     */
    private static void drawGlowingBorder(int x, int y, int width, int height, float r, float g, float b, float alpha) {
        // Bright inner border (2 pixels thick for more prominence)
        drawRect(x - 2, y - 2, x + width + 2, y - 1, toColor(r, g, b, alpha * 0.8f));
        drawRect(x - 2, y + height + 1, x + width + 2, y + height + 2, toColor(r, g, b, alpha * 0.8f));
        drawRect(x - 2, y - 1, x - 1, y + height + 1, toColor(r, g, b, alpha * 0.8f));
        drawRect(x + width + 1, y - 1, x + width + 2, y + height + 1, toColor(r, g, b, alpha * 0.8f));

        // Very bright inner line
        drawRect(x - 1, y - 1, x + width + 1, y, toColor(r, g, b, alpha));
        drawRect(x - 1, y + height, x + width + 1, y + height + 1, toColor(r, g, b, alpha));
        drawRect(x - 1, y, x, y + height, toColor(r, g, b, alpha));
        drawRect(x + width, y, x + width + 1, y + height, toColor(r, g, b, alpha));
    }

    private static void drawRect(int left, int top, int right, int bottom, int color) {
        net.minecraft.client.renderer.Tessellator tessellator = net.minecraft.client.renderer.Tessellator.getInstance();
        net.minecraft.client.renderer.BufferBuilder buffer = tessellator.getBuffer();

        float a = (color >> 24 & 255) / 255.0F;
        float r = (color >> 16 & 255) / 255.0F;
        float g = (color >> 8 & 255) / 255.0F;
        float b = (color & 255) / 255.0F;

        GlStateManager.disableTexture2D();
        buffer.begin(7, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_COLOR);

        buffer.pos(left, bottom, 0).color(r, g, b, a).endVertex();
        buffer.pos(right, bottom, 0).color(r, g, b, a).endVertex();
        buffer.pos(right, top, 0).color(r, g, b, a).endVertex();
        buffer.pos(left, top, 0).color(r, g, b, a).endVertex();

        tessellator.draw();
        GlStateManager.enableTexture2D();
    }

    private static int toColor(float r, float g, float b, float a) {
        int ia = (int) (a * 255) & 255;
        int ir = (int) (r * 255) & 255;
        int ig = (int) (g * 255) & 255;
        int ib = (int) (b * 255) & 255;
        return (ia << 24) | (ir << 16) | (ig << 8) | ib;
    }

    /**
     * Access guiLeft using reflection/accessor pattern
     */
    private static int getGuiLeft(GuiContainer gui) {
        try {
            java.lang.reflect.Field field = GuiContainer.class.getDeclaredField("field_147003_i"); // guiLeft SRG name
            field.setAccessible(true);
            return field.getInt(gui);
        } catch (Exception e) {
            try {
                java.lang.reflect.Field field = GuiContainer.class.getDeclaredField("guiLeft");
                field.setAccessible(true);
                return field.getInt(gui);
            } catch (Exception ex) {
                return 0;
            }
        }
    }

    /**
     * Access guiTop using reflection/accessor pattern
     */
    private static int getGuiTop(GuiContainer gui) {
        try {
            java.lang.reflect.Field field = GuiContainer.class.getDeclaredField("field_147009_r"); // guiTop SRG name
            field.setAccessible(true);
            return field.getInt(gui);
        } catch (Exception e) {
            try {
                java.lang.reflect.Field field = GuiContainer.class.getDeclaredField("guiTop");
                field.setAccessible(true);
                return field.getInt(gui);
            } catch (Exception ex) {
                return 0;
            }
        }
    }

    /**
     * Clear cached position when GUI is closed and unfreeze/extend all timers
     */
    @SubscribeEvent
    public static void onGuiClosed(net.minecraftforge.client.event.GuiOpenEvent event) {
        // Always clear cache when GUI changes to force re-detection for the new GUI
        // This prevents using stale position data from a previously opened container
        lastLookedAtContainer = null;

        if (event.getGui() == null || !(event.getGui() instanceof GuiContainer)) {
            // Unfreeze and extend all timers when closing any container
            if (isContainerOpen) {
                ContainerHighlighter.unfreezeAllTimers();
                isContainerOpen = false;
            }
        }
    }
}