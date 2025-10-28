package com.findnearbyitems.client.render;

import com.findnearbyitems.config.ModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.util.Map;
import java.util.Set;

/**
 * Highlights specific slots in container GUIs when the container is marked as highlighted
 */
@Mod.EventBusSubscriber(Side.CLIENT)
public class GuiContainerSlotHighlight {

    private static BlockPos lastLookedAtContainer = null;
    private static long lastLookupTime = 0;

    @SubscribeEvent
    public static void onGuiRenderPost(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (!(event.getGui() instanceof GuiContainer)) {
            return;
        }

        GuiContainer guiContainer = (GuiContainer) event.getGui();
        Minecraft mc = Minecraft.getMinecraft();

        if (mc.player == null || mc.world == null) {
            return;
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
        renderSlotHighlights(guiContainer, allSlots);
    }

    /**
     * Gets the BlockPos of the container that's currently open
     */
    private static BlockPos getOpenContainerPosition(Minecraft mc, GuiContainer guiContainer) {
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
            if (te != null && te instanceof net.minecraft.inventory.IInventory) {
                // Normalize for double chests
                BlockPos normalizedPos = normalizeDoubleChestPosition(mc, pos);
                lastLookedAtContainer = normalizedPos;
                lastLookupTime = currentTime;
                return normalizedPos;
            }
        }

        // Fallback: Search nearby tile entities
        BlockPos playerPos = mc.player.getPosition();
        for (int x = -8; x <= 8; x++) {
            for (int y = -8; y <= 8; y++) {
                for (int z = -8; z <= 8; z++) {
                    BlockPos checkPos = playerPos.add(x, y, z);
                    TileEntity te = mc.world.getTileEntity(checkPos);
                    if (te != null && te instanceof net.minecraft.inventory.IInventory) {
                        // Check if this could be the right container by comparing inventory sizes
                        net.minecraft.inventory.IInventory inv = (net.minecraft.inventory.IInventory) te;
                        if (guiContainer.inventorySlots != null) {
                            int containerSlots = guiContainer.inventorySlots.inventorySlots.size();
                            // Container slots include player inventory, so check if it's reasonable
                            if (containerSlots >= inv.getSizeInventory()) {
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
     * Renders glowing overlay on specific slots
     */
    private static void renderSlotHighlights(GuiContainer guiContainer, Set<Integer> slotsToHighlight) {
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
        float time = (System.currentTimeMillis() % 2000) / 2000.0f;
        float pulse = (float) Math.sin(time * Math.PI * 2) * 0.5f + 0.5f; // Normalize to 0-1
        float pulseAlpha = 0.15f + pulse * 0.25f; // Range: 0.15 to 0.4 (subtle glow)

        for (Slot slot : container.inventorySlots) {
            // Only highlight slots that belong to the container (not player inventory)
            // Player inventory slots typically start after container slots
            if (slotsToHighlight.contains(slot.slotNumber)) {
                int slotX = guiLeft + slot.xPos;
                int slotY = guiTop + slot.yPos;

                // Draw glowing border
                drawGlowingBorder(slotX, slotY, 16, 16, r, g, b, pulseAlpha);

                // Draw semi-transparent overlay
                drawRect(slotX, slotY, slotX + 16, slotY + 16,
                    toColor(r, g, b, pulseAlpha * 0.3f));
            }
        }

        GlStateManager.enableDepth();
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }

    /**
     * Draws a glowing border around a slot
     */
    private static void drawGlowingBorder(int x, int y, int width, int height, float r, float g, float b, float alpha) {
        int borderThickness = 2;

        // Outer glow (softer)
        float outerAlpha = alpha * 0.5f;
        drawRect(x - borderThickness, y - borderThickness,
                x + width + borderThickness, y,
                toColor(r, g, b, outerAlpha));
        drawRect(x - borderThickness, y + height,
                x + width + borderThickness, y + height + borderThickness,
                toColor(r, g, b, outerAlpha));
        drawRect(x - borderThickness, y,
                x, y + height,
                toColor(r, g, b, outerAlpha));
        drawRect(x + width, y,
                x + width + borderThickness, y + height,
                toColor(r, g, b, outerAlpha));

        // Inner border (brighter)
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
     * Clear cached position when GUI is closed
     */
    @SubscribeEvent
    public static void onGuiClosed(net.minecraftforge.client.event.GuiOpenEvent event) {
        if (event.getGui() == null || !(event.getGui() instanceof GuiContainer)) {
            lastLookedAtContainer = null;
        }
    }
}