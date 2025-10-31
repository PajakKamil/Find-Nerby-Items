package com.findnearbyitems.client.gui;

import com.findnearbyitems.FindNearbyItems;
import com.findnearbyitems.config.ModConfig;
import com.findnearbyitems.network.ItemLocationData;
import com.findnearbyitems.util.PositionUtils;
import com.findnearbyitems.util.ScanConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.fml.client.config.GuiUtils;

import java.util.*;

/**
 * Utility class for rendering item tooltips with location information.
 * Uses Forge's GuiUtils for proper screen boundary handling.
 */
public final class TooltipRenderer {
    private TooltipRenderer() {
        // Utility class - no instantiation
    }

    // Debug logging throttle
    private static long lastTooltipDebugLogTime = 0;
    private static String lastLoggedItemName = "";
    private static final long TOOLTIP_DEBUG_LOG_COOLDOWN_MS = ScanConstants.TOOLTIP_DEBUG_LOG_COOLDOWN_MS;

    /**
     * Draws a tooltip for an item showing its locations in containers.
     * Uses Forge's GuiUtils.drawHoveringText for proper screen boundary handling.
     *
     * @param stack The ItemStack to show tooltip for
     * @param locations List of locations where this item is found
     * @param mouseX Mouse X position
     * @param mouseY Mouse Y position
     * @param screenWidth Screen width for boundary checking
     * @param screenHeight Screen height for boundary checking
     * @param fontRenderer Font renderer to use
     * @param mc Minecraft instance
     */
    public static void drawItemTooltip(ItemStack stack, List<ItemLocationData> locations,
                                       int mouseX, int mouseY, int screenWidth, int screenHeight,
                                       FontRenderer fontRenderer, Minecraft mc) {
        if (stack.isEmpty()) {
            return;
        }

        // Throttle debug logging to prevent spam (only log once per second per item)
        long currentTime = System.currentTimeMillis();
        String itemName = stack.getDisplayName();
        boolean shouldLog = ModConfig.debugMode &&
            (currentTime - lastTooltipDebugLogTime > TOOLTIP_DEBUG_LOG_COOLDOWN_MS ||
             !itemName.equals(lastLoggedItemName));

        if (shouldLog) {
            FindNearbyItems.logger.info("========== TOOLTIP RENDER START ==========");
            FindNearbyItems.logger.info("[TooltipRenderer] Rendering tooltip for: " + itemName);
            FindNearbyItems.logger.info("[TooltipRenderer] Item: " + stack.getItem().getRegistryName());
            FindNearbyItems.logger.info("[TooltipRenderer] Item rarity: " + stack.getRarity());
            FindNearbyItems.logger.info("[TooltipRenderer] Stack size: " + stack.getCount());
            FindNearbyItems.logger.info("[TooltipRenderer] Has NBT: " + stack.hasTagCompound());
            FindNearbyItems.logger.info("[TooltipRenderer] Mouse position: (" + mouseX + ", " + mouseY + ")");
            FindNearbyItems.logger.info("[TooltipRenderer] Screen dimensions (params): " + screenWidth + "x" + screenHeight);
            lastTooltipDebugLogTime = currentTime;
            lastLoggedItemName = itemName;
        }

        // Build tooltip lines
        List<String> tooltip = buildTooltipLines(stack, locations, mc, shouldLog);

        if (shouldLog) {
            FindNearbyItems.logger.info("[TooltipRenderer] Built " + tooltip.size() + " tooltip lines:");
            for (int i = 0; i < tooltip.size(); i++) {
                String line = tooltip.get(i);
                FindNearbyItems.logger.info("  Line " + i + ": \"" + line + "\" (length: " + line.length() + ")");
                // Log the raw character codes to see formatting codes
                StringBuilder hexDump = new StringBuilder("    Hex: ");
                for (int j = 0; j < Math.min(line.length(), 50); j++) {
                    char c = line.charAt(j);
                    if (c == '§') {
                        hexDump.append("[§]");
                        if (j + 1 < line.length()) {
                            hexDump.append("[").append(line.charAt(j + 1)).append("]");
                            j++; // Skip the next char since we already printed it
                        }
                    } else if (c < 32 || c > 126) {
                        hexDump.append(String.format("[0x%02X]", (int)c));
                    } else {
                        hexDump.append(c);
                    }
                }
                if (line.length() > 50) hexDump.append("...");
                FindNearbyItems.logger.info(hexDump.toString());
            }
        }

        // Calculate screen dimensions
        ScaledResolution scaledResolution = new ScaledResolution(mc);
        int actualScreenWidth = scaledResolution.getScaledWidth();
        int actualScreenHeight = scaledResolution.getScaledHeight();

        if (shouldLog) {
            FindNearbyItems.logger.info("[TooltipRenderer] Scaled resolution: " + actualScreenWidth + "x" + actualScreenHeight);
            FindNearbyItems.logger.info("[TooltipRenderer] Scale factor: " + scaledResolution.getScaleFactor());
            FindNearbyItems.logger.info("[TooltipRenderer] FontRenderer: " + fontRenderer.getClass().getName());

            // Use Forge's GuiUtils for better tooltip rendering with proper screen boundary handling
            FindNearbyItems.logger.info("[TooltipRenderer] Calling GuiUtils.drawHoveringText with:");
            FindNearbyItems.logger.info("  - stack: " + itemName);
            FindNearbyItems.logger.info("  - tooltip lines: " + tooltip.size());
            FindNearbyItems.logger.info("  - mouseX: " + mouseX + ", mouseY: " + mouseY);
            FindNearbyItems.logger.info("  - screenWidth: " + actualScreenWidth + ", screenHeight: " + actualScreenHeight);
            FindNearbyItems.logger.info("  - maxTextWidth: -1 (auto)");
            FindNearbyItems.logger.info("  - font: " + fontRenderer);
        }

        GuiUtils.drawHoveringText(stack, tooltip, mouseX, mouseY, actualScreenWidth, actualScreenHeight, -1, fontRenderer);

        if (shouldLog) {
            FindNearbyItems.logger.info("[TooltipRenderer] GuiUtils.drawHoveringText completed");
            FindNearbyItems.logger.info("========== TOOLTIP RENDER END ==========");
        }
    }

    /**
     * Builds the complete tooltip text lines for an item.
     * Separated from rendering for better modularity.
     *
     * @param stack The ItemStack to build tooltip for
     * @param locations List of locations where this item is found
     * @param mc Minecraft instance
     * @param shouldLog Whether debug logging should occur (throttled in caller)
     * @return List of tooltip lines
     */
    private static List<String> buildTooltipLines(ItemStack stack, List<ItemLocationData> locations, Minecraft mc, boolean shouldLog) {
        if (shouldLog) {
            FindNearbyItems.logger.info("[buildTooltipLines] Building tooltip for: " + stack.getDisplayName());
            FindNearbyItems.logger.info("[buildTooltipLines] Advanced tooltips: " + mc.gameSettings.advancedItemTooltips);
        }

        // Get full vanilla tooltip (includes name, enchantments, lore, durability, etc.)
        List<String> tooltip = stack.getTooltip(mc.player,
            mc.gameSettings.advancedItemTooltips ?
            net.minecraft.client.util.ITooltipFlag.TooltipFlags.ADVANCED :
            net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL);

        if (shouldLog) {
            FindNearbyItems.logger.info("[buildTooltipLines] Vanilla tooltip returned " + tooltip.size() + " lines:");
            for (int i = 0; i < tooltip.size(); i++) {
                FindNearbyItems.logger.info("  Vanilla line " + i + ": \"" + tooltip.get(i) + "\"");
            }
        }

        // Ensure first line preserves rarity color formatting
        if (!tooltip.isEmpty()) {
            String originalFirstLine = tooltip.get(0);
            String coloredName = getColoredItemName(stack, mc, shouldLog);
            tooltip.set(0, coloredName);
            if (shouldLog) {
                FindNearbyItems.logger.info("[buildTooltipLines] Replaced first line:");
                FindNearbyItems.logger.info("  Original: \"" + originalFirstLine + "\"");
                FindNearbyItems.logger.info("  New:      \"" + coloredName + "\"");
                FindNearbyItems.logger.info("  Same? " + originalFirstLine.equals(coloredName));
            }
        }

        // Add location information if available
        if (locations != null && !locations.isEmpty()) {
            if (shouldLog) {
                int linesBefore = tooltip.size();
                addLocationInfo(tooltip, locations);
                FindNearbyItems.logger.info("[buildTooltipLines] Added " + (tooltip.size() - linesBefore) + " location info lines");
            } else {
                addLocationInfo(tooltip, locations);
            }
        } else if (shouldLog) {
            FindNearbyItems.logger.info("[buildTooltipLines] No locations to add");
        }

        if (shouldLog) {
            FindNearbyItems.logger.info("[buildTooltipLines] Final tooltip has " + tooltip.size() + " lines");
        }
        return tooltip;
    }

    /**
     * Adds location information to the tooltip.
     *
     * @param tooltip The tooltip list to add to
     * @param locations List of item locations
     */
    private static void addLocationInfo(List<String> tooltip, List<ItemLocationData> locations) {
        int totalCount = 0;
        int enderCount = 0;
        int nestedCount = 0;
        Map<BlockPos, Integer> directContainerTotals = new HashMap<>();
        List<String> nestedLocations = new ArrayList<>();

        // Calculate totals and categorize locations
        for (ItemLocationData location : locations) {
            totalCount += location.getCount();

            if (location.isEnderChest()) {
                enderCount += location.getCount();
                if (location.isNested()) {
                    nestedLocations.add("  " + location.getNestedPath() + " x" + location.getCount());
                }
            } else if (location.isNested()) {
                nestedCount += location.getCount();
                BlockPos pos = location.getPos();
                String locStr = "[" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "] " +
                               location.getNestedPath() + " x" + location.getCount();
                nestedLocations.add("  " + locStr);
            } else {
                BlockPos pos = PositionUtils.normalizeDoubleChestPosition(location.getPos());
                directContainerTotals.put(pos, directContainerTotals.getOrDefault(pos, 0) + location.getCount());
            }
        }

        // Add total count
        tooltip.add("");
        tooltip.add(I18n.format("gui.findnearbyitems.tooltip.total", formatNumberWithSeparator(totalCount)));

        // Show direct containers
        if (!directContainerTotals.isEmpty()) {
            tooltip.add(I18n.format("gui.findnearbyitems.tooltip.foundin", directContainerTotals.size()));

            // Show up to MAX_CONTAINERS direct container locations
            int count = 0;
            for (Map.Entry<BlockPos, Integer> entry : directContainerTotals.entrySet()) {
                if (count >= ScanConstants.TOOLTIP_MAX_CONTAINERS) {
                    tooltip.add(I18n.format("gui.findnearbyitems.tooltip.andmore", (directContainerTotals.size() - ScanConstants.TOOLTIP_MAX_CONTAINERS)));
                    break;
                }
                BlockPos pos = entry.getKey();
                int qty = entry.getValue();
                tooltip.add("  [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "] x" + qty);
                count++;
            }
        }

        // Show nested locations
        if (!nestedLocations.isEmpty()) {
            tooltip.add("");
            tooltip.add(I18n.format("gui.findnearbyitems.tooltip.nested"));
            int shown = 0;
            for (String nestedLoc : nestedLocations) {
                if (shown >= ScanConstants.TOOLTIP_MAX_NESTED_LOCATIONS) {
                    tooltip.add(I18n.format("gui.findnearbyitems.tooltip.andmore", (nestedLocations.size() - ScanConstants.TOOLTIP_MAX_NESTED_LOCATIONS)));
                    break;
                }
                tooltip.add(nestedLoc);
                shown++;
            }
        }

        // Show Ender Chest info if present and not already shown in nested
        if (enderCount > 0 && nestedLocations.stream().noneMatch(s -> s.contains("Ender Chest"))) {
            tooltip.add("");
            tooltip.add(I18n.format("gui.findnearbyitems.tooltip.enderchest", enderCount));
        }

        // Add click hint
        if (!directContainerTotals.isEmpty() || nestedCount > 0) {
            tooltip.add("");
            tooltip.add(I18n.format("gui.findnearbyitems.tooltip.clickhint"));
        } else if (enderCount > 0) {
            tooltip.add("");
            tooltip.add(I18n.format("gui.findnearbyitems.tooltip.enderchest.nohighlight"));
        }
    }

    /**
     * Gets the item name with rarity color codes included.
     * The first line of the tooltip contains the properly colored item name.
     */
    private static String getColoredItemName(ItemStack stack, Minecraft mc, boolean shouldLog) {
        if (stack.isEmpty()) {
            return "";
        }

        if (shouldLog) {
            FindNearbyItems.logger.info("[getColoredItemName] Getting colored name for: " + stack.getDisplayName());
            FindNearbyItems.logger.info("[getColoredItemName] Item rarity: " + stack.getRarity());
            FindNearbyItems.logger.info("[getColoredItemName] Rarity formatting color: " + stack.getRarity().rarityColor);
        }

        // Get the tooltip - first line is always the item name
        List<String> tooltip = stack.getTooltip(mc.player,
            mc.gameSettings.advancedItemTooltips ?
            net.minecraft.client.util.ITooltipFlag.TooltipFlags.ADVANCED :
            net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL);

        if (tooltip.isEmpty()) {
            if (shouldLog) {
                FindNearbyItems.logger.info("[getColoredItemName] Tooltip is empty, returning display name with rarity color");
            }
            return stack.getRarity().rarityColor + stack.getDisplayName();
        }

        String itemName = tooltip.get(0);
        if (shouldLog) {
            FindNearbyItems.logger.info("[getColoredItemName] Vanilla tooltip line 0: \"" + itemName + "\"");
        }

        // Check if the name already starts with a color code
        boolean startsWithColor = itemName.length() >= 2 && itemName.charAt(0) == '§';
        if (shouldLog) {
            FindNearbyItems.logger.info("[getColoredItemName] Starts with color code: " + startsWithColor);
        }

        // If it doesn't start with a color code, prepend the rarity color
        String coloredName;
        if (!startsWithColor) {
            coloredName = stack.getRarity().rarityColor + itemName;
            if (shouldLog) {
                FindNearbyItems.logger.info("[getColoredItemName] Added rarity color prefix");
            }
        } else {
            coloredName = itemName;
            if (shouldLog) {
                FindNearbyItems.logger.info("[getColoredItemName] Already has color code prefix");
            }
        }

        if (shouldLog) {
            FindNearbyItems.logger.info("[getColoredItemName] Returning: \"" + coloredName + "\"");

            // Check for color codes in final result
            boolean hasColorCodes = coloredName.indexOf('§') >= 0;
            FindNearbyItems.logger.info("[getColoredItemName] Has color codes (§): " + hasColorCodes);
            if (hasColorCodes) {
                FindNearbyItems.logger.info("[getColoredItemName] Color code positions:");
                for (int i = 0; i < coloredName.length(); i++) {
                    if (coloredName.charAt(i) == '§' && i + 1 < coloredName.length()) {
                        FindNearbyItems.logger.info("  Position " + i + ": §" + coloredName.charAt(i + 1));
                    }
                }
            }
        }

        return coloredName;
    }

    /**
     * Formats numbers with comma separators for better readability.
     * E.g., 1000 -> "1,000", 1000000 -> "1,000,000"
     */
    private static String formatNumberWithSeparator(int count) {
        return String.format("%,d", count);
    }
}