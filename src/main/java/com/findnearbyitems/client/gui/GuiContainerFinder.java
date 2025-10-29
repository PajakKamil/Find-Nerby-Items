package com.findnearbyitems.client.gui;

import com.findnearbyitems.FindNearbyItems;
import com.findnearbyitems.client.render.ContainerHighlighter;
import com.findnearbyitems.config.ModConfig;
import com.findnearbyitems.network.ItemLocationData;
import com.findnearbyitems.network.PacketHandler;
import com.findnearbyitems.network.PacketRequestScan;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.*;

public class GuiContainerFinder extends GuiScreen {
    private static final int GUI_WIDTH = 360;
    private static final int GUI_HEIGHT = 220;
    private static final int ITEM_SIZE = 18;
    private static final int ITEM_SPACING = 2;
    private static final int ITEMS_PER_ROW = 12;

    // Visual indicator color for items present in the player's Ender Chest
    private static final int ENDER_BORDER_COLOR = 0xFF7E3FF2; // Ender-themed purple

    private int guiLeft;
    private int guiTop;

    private Map<ItemStack, List<ItemLocationData>> rawItemMap; // Raw data from server
    private Map<DisplayItem, List<ItemLocationData>> itemMap; // Separated by location type
    private List<DisplayItem> sortedItems;
    private boolean waitingForScan = false;

    /**
     * Wrapper class to separate items by location type (World vs Ender Chest)
     */
    private static class DisplayItem {
        final ItemStack stack;
        final boolean isEnderChest;

        DisplayItem(ItemStack stack, boolean isEnderChest) {
            this.stack = stack;
            this.isEnderChest = isEnderChest;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof DisplayItem)) return false;
            DisplayItem that = (DisplayItem) o;
            return isEnderChest == that.isEnderChest &&
                   ItemStack.areItemStacksEqual(stack, that.stack) &&
                   ItemStack.areItemStackTagsEqual(stack, that.stack);
        }

        @Override
        public int hashCode() {
            return stack.getItem().hashCode() * 31 + (isEnderChest ? 1 : 0);
        }
    }

    private int scrollOffset = 0;
    private int maxScroll = 0;

    private GuiTextField searchField;
    private String searchText = "";
    private GuiButton closeButton;

    @Override
    public void initGui() {
        super.initGui();

        guiLeft = (this.width - GUI_WIDTH) / 2;
        guiTop = (this.height - GUI_HEIGHT) / 2;

        // Search field (leave space for close button)
        searchField = new GuiTextField(0, this.fontRenderer, guiLeft + 55, guiTop + 8, GUI_WIDTH - 90, 16);
        searchField.setMaxStringLength(50);
        searchField.setFocused(true);

        // Close button (X in top-right corner)
        closeButton = new GuiButton(0, guiLeft + GUI_WIDTH - 20, guiTop + 6, 14, 14, I18n.format("gui.findnearbyitems.button.close"));
        this.buttonList.add(closeButton);

        refreshItems();
    }

    private void refreshItems() {
        // Request scan from server via network
        PacketHandler.INSTANCE.sendToServer(new PacketRequestScan());
        waitingForScan = true;

        // Don't clear sortedItems to prevent flickering
        if (rawItemMap == null) {
            rawItemMap = new HashMap<>();
            itemMap = new HashMap<>();
            sortedItems = new ArrayList<>();
        }
    }

    public void receiveScanResults(Map<ItemStack, List<ItemLocationData>> results) {
        rawItemMap = results;

        // Separate items by location type (World vs Ender Chest)
        itemMap = new HashMap<>();
        for (Map.Entry<ItemStack, List<ItemLocationData>> entry : results.entrySet()) {
            ItemStack stack = entry.getKey();
            List<ItemLocationData> locations = entry.getValue();

            // Separate into world and ender chest locations
            List<ItemLocationData> worldLocations = new ArrayList<>();
            List<ItemLocationData> enderLocations = new ArrayList<>();

            for (ItemLocationData loc : locations) {
                if (loc.isEnderChest()) {
                    enderLocations.add(loc);
                } else {
                    worldLocations.add(loc);
                }
            }

            // Create separate display items if both exist
            if (!worldLocations.isEmpty()) {
                DisplayItem worldItem = new DisplayItem(stack.copy(), false);
                itemMap.put(worldItem, worldLocations);
            }
            if (!enderLocations.isEmpty()) {
                DisplayItem enderItem = new DisplayItem(stack.copy(), true);
                itemMap.put(enderItem, enderLocations);
            }
        }

        waitingForScan = false;

        // Apply filtering
        applySearchFilter();
    }

    private void applySearchFilter() {
        if (itemMap == null) {
            sortedItems = new ArrayList<>();
            return;
        }

        sortedItems = new ArrayList<>(itemMap.keySet());

        // Sort by item name (strip color codes for proper sorting), then by location type (world first, then ender)
        sortedItems.sort((a, b) -> {
            String nameA = stripColorCodes(a.stack.getDisplayName());
            String nameB = stripColorCodes(b.stack.getDisplayName());
            int nameCompare = nameA.compareTo(nameB);
            if (nameCompare != 0) return nameCompare;
            // World items before Ender Chest items
            return Boolean.compare(a.isEnderChest, b.isEnderChest);
        });

        // Filter by search text with JEI-style prefixes
        if (!searchText.isEmpty()) {
            String searchLower = searchText.toLowerCase();

            sortedItems.removeIf(displayItem -> {
                ItemStack stack = displayItem.stack;
                // @ prefix: Search by mod name
                if (searchLower.startsWith("@")) {
                    String modSearch = searchLower.substring(1);
                    if (modSearch.isEmpty()) {
                        return false; // Show all if only '@' is typed
                    }
                    String modId = stack.getItem().getRegistryName().getResourceDomain();
                    return !modId.toLowerCase().contains(modSearch);
                }
                // & prefix: Search by registry ID (full)
                else if (searchLower.startsWith("&")) {
                    String idSearch = searchLower.substring(1);
                    if (idSearch.isEmpty()) {
                        return false; // Show all if only '&' is typed
                    }
                    String itemId = stack.getItem().getRegistryName().toString();
                    return !itemId.toLowerCase().contains(idSearch);
                }
                // $ prefix: Search by ore dictionary
                else if (searchLower.startsWith("$")) {
                    String oreSearch = searchLower.substring(1);
                    if (oreSearch.isEmpty()) {
                        return false; // Show all if only '$' is typed
                    }
                    int[] oreIds = net.minecraftforge.oredict.OreDictionary.getOreIDs(stack);
                    for (int oreId : oreIds) {
                        String oreName = net.minecraftforge.oredict.OreDictionary.getOreName(oreId);
                        if (oreName.toLowerCase().contains(oreSearch)) {
                            return false; // Keep this item
                        }
                    }
                    return true; // Remove if no ore dict match
                }
                // # prefix: Search in tooltip text
                else if (searchLower.startsWith("#")) {
                    String tooltipSearch = searchLower.substring(1);
                    if (tooltipSearch.isEmpty()) {
                        return false; // Show all if only '#' is typed
                    }
                    List<String> tooltip = stack.getTooltip(mc.player,
                        mc.gameSettings.advancedItemTooltips ?
                        net.minecraft.client.util.ITooltipFlag.TooltipFlags.ADVANCED :
                        net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL);
                    for (String line : tooltip) {
                        // Strip color codes before searching tooltip lines
                        String cleanLine = stripColorCodes(line).toLowerCase();
                        if (cleanLine.contains(tooltipSearch)) {
                            return false; // Keep this item
                        }
                    }
                    return true; // Remove if no tooltip match
                }
                // No prefix: Normal search by display name
                else {
                    // Strip color formatting codes before searching
                    String displayName = stripColorCodes(stack.getDisplayName()).toLowerCase();
                    return !displayName.contains(searchLower);
                }
            });
        }

        // Calculate max scroll
        int rows = (sortedItems.size() + ITEMS_PER_ROW - 1) / ITEMS_PER_ROW;
        int visibleRows = 8;
        maxScroll = Math.max(0, rows - visibleRows);
        scrollOffset = Math.min(scrollOffset, maxScroll);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.drawDefaultBackground();

        // Draw GUI background with configurable transparency
        int alpha = ModConfig.guiBackgroundAlpha;
        int outerBgColor = (alpha << 24) | 0x101010;
        int innerBgColor = (alpha << 24) | 0x2B2B2B;

        drawRect(guiLeft, guiTop, guiLeft + GUI_WIDTH, guiTop + GUI_HEIGHT, outerBgColor);

        // Draw border using highlight color and GUI background alpha
        int borderColor = (ModConfig.guiBackgroundAlpha << 24) |
                         (ModConfig.highlightColorR << 16) |
                         (ModConfig.highlightColorG << 8) |
                         ModConfig.highlightColorB;

        drawRect(guiLeft, guiTop, guiLeft + GUI_WIDTH, guiTop + 2, borderColor); // Top border
        drawRect(guiLeft, guiTop + GUI_HEIGHT - 2, guiLeft + GUI_WIDTH, guiTop + GUI_HEIGHT, borderColor); // Bottom border
        drawRect(guiLeft, guiTop, guiLeft + 2, guiTop + GUI_HEIGHT, borderColor); // Left border
        drawRect(guiLeft + GUI_WIDTH - 2, guiTop, guiLeft + GUI_WIDTH, guiTop + GUI_HEIGHT, borderColor); // Right border

        // Draw inner background with same alpha
        drawRect(guiLeft + 2, guiTop + 2, guiLeft + GUI_WIDTH - 2, guiTop + GUI_HEIGHT - 2, innerBgColor);

        // Draw title
        String title = I18n.format("gui.findnearbyitems.title", ModConfig.searchRange);
        fontRenderer.drawString(title, guiLeft + 8, guiTop - 12, 0xFFFFFF);

        // Draw search field label (inside the GUI)
        fontRenderer.drawString(I18n.format("gui.findnearbyitems.search"), guiLeft + 8, guiTop + 11, 0xFFFFFF);
        // Always-visible hint about search prefixes to help discoverability
        String hint = I18n.format("gui.findnearbyitems.search.hint");
        int hintColor = 0xAAAAAA; // subtle gray
        fontRenderer.drawString(hint, guiLeft + 8, guiTop + 26, hintColor);

        // Draw items grid
        int startY = guiTop + 35;
        int startX = guiLeft + 12;

        if (sortedItems.isEmpty() && !waitingForScan) {
            // Show message when no items found (but not while waiting for scan)
            int centerY = guiTop + GUI_HEIGHT / 2;
            String noItemsMsg = I18n.format("gui.findnearbyitems.noitems");

            if (!searchText.isEmpty()) {
                fontRenderer.drawString(noItemsMsg, guiLeft + (GUI_WIDTH - fontRenderer.getStringWidth(noItemsMsg)) / 2, centerY - 20, 0xFFFFFF);
                String searchHint1 = I18n.format("gui.findnearbyitems.search.try");
                String searchHint2 = I18n.format("gui.findnearbyitems.search.different");
                fontRenderer.drawString(searchHint1, guiLeft + (GUI_WIDTH - fontRenderer.getStringWidth(searchHint1)) / 2, centerY, 0xAAAAAA);
                fontRenderer.drawString(searchHint2, guiLeft + (GUI_WIDTH - fontRenderer.getStringWidth(searchHint2)) / 2, centerY + 12, 0xAAAAAA);
            } else {
                String tipMsg1 = I18n.format("gui.findnearbyitems.nocontainers");
                String tipMsg2 = I18n.format("gui.findnearbyitems.multiplayer.tip");
                String tipMsg3 = I18n.format("gui.findnearbyitems.search.prefixes");
                fontRenderer.drawString(noItemsMsg, guiLeft + (GUI_WIDTH - fontRenderer.getStringWidth(noItemsMsg)) / 2, centerY - 15, 0xFFFFFF);
                fontRenderer.drawString(tipMsg1, guiLeft + (GUI_WIDTH - fontRenderer.getStringWidth(tipMsg1)) / 2, centerY + 5, 0xAAAAAA);
                fontRenderer.drawString(tipMsg2, guiLeft + (GUI_WIDTH - fontRenderer.getStringWidth(tipMsg2)) / 2, centerY + 20, 0xAAAAAA);
                fontRenderer.drawString(tipMsg3, guiLeft + (GUI_WIDTH - fontRenderer.getStringWidth(tipMsg3)) / 2, centerY + 35, 0x888888);
            }
        } else if (!sortedItems.isEmpty()) {
            RenderHelper.enableGUIStandardItemLighting();
            GlStateManager.enableDepth();

            int visibleRows = 8;
            int startIndex = scrollOffset * ITEMS_PER_ROW;
            int endIndex = Math.min(sortedItems.size(), startIndex + (visibleRows * ITEMS_PER_ROW));

            for (int i = startIndex; i < endIndex; i++) {
                DisplayItem displayItem = sortedItems.get(i);
                ItemStack stack = displayItem.stack;
                int row = (i - startIndex) / ITEMS_PER_ROW;
                int col = (i - startIndex) % ITEMS_PER_ROW;

                int x = startX + col * (ITEM_SIZE + ITEM_SPACING);
                int y = startY + row * (ITEM_SIZE + ITEM_SPACING);

                // Use purple border for Ender Chest items
                int outerColor = displayItem.isEnderChest ? ENDER_BORDER_COLOR : 0xFF555555;
                drawRect(x - 1, y - 1, x + 17, y + 17, outerColor); // Outer border
                drawRect(x, y, x + 16, y + 16, 0xFF1E1E1E); // Inner background

                // Draw subtle highlight on hover
                if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
                    drawRect(x, y, x + 16, y + 16, 0x40FFFFFF); // White overlay
                }

                // Render the item and its effects normally
                GlStateManager.pushMatrix();
                this.itemRender.renderItemAndEffectIntoGUI(stack, x, y);
                // Draw durability bar (if item has durability)
                this.itemRender.renderItemOverlayIntoGUI(this.fontRenderer, stack, x, y, "");
                GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
                GlStateManager.popMatrix();

                // Draw count (total sum of items for this location type)
                List<ItemLocationData> locations = itemMap.get(displayItem);
                int totalCount = 0;
                if (locations != null) {
                    for (ItemLocationData location : locations) {
                        totalCount += location.getCount();
                    }
                }

                String countStr = formatNumber(totalCount);

                GlStateManager.disableDepth();
                GlStateManager.disableBlend();
                fontRenderer.drawStringWithShadow(countStr, x + 17 - fontRenderer.getStringWidth(countStr), y + 9, 0xFFFFFF);
                GlStateManager.enableDepth();
                GlStateManager.enableBlend();
            }

            RenderHelper.disableStandardItemLighting();
        }

        // Draw scroll indicator
        if (maxScroll > 0) {
            String scrollInfo = I18n.format("gui.findnearbyitems.scroll", (scrollOffset + 1), (maxScroll + 1));
            int scrollWidth = fontRenderer.getStringWidth(scrollInfo);
            fontRenderer.drawString(scrollInfo, guiLeft + GUI_WIDTH - scrollWidth - 8, guiTop + GUI_HEIGHT - 12, 0xAAAAAA);
        }

        // Draw tooltips (only if items exist)
        if (!sortedItems.isEmpty()) {
            int visibleRows = 8;
            int startIndex = scrollOffset * ITEMS_PER_ROW;
            int endIndex = Math.min(sortedItems.size(), startIndex + (visibleRows * ITEMS_PER_ROW));

            for (int i = startIndex; i < endIndex; i++) {
                DisplayItem displayItem = sortedItems.get(i);
                ItemStack stack = displayItem.stack;
                int row = (i - startIndex) / ITEMS_PER_ROW;
                int col = (i - startIndex) % ITEMS_PER_ROW;

                int x = startX + col * (ITEM_SIZE + ITEM_SPACING);
                int y = startY + row * (ITEM_SIZE + ITEM_SPACING);

                if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
                    // Get full vanilla tooltip (includes name, enchantments, lore, durability, etc.)
                    List<String> tooltip = stack.getTooltip(mc.player, mc.gameSettings.advancedItemTooltips ? net.minecraft.client.util.ITooltipFlag.TooltipFlags.ADVANCED : net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL);

                    List<ItemLocationData> locations = itemMap.get(displayItem);
                    int totalCount = 0;
                    if (locations != null) {
                        for (ItemLocationData location : locations) {
                            totalCount += location.getCount();
                        }

                        // Split entries: direct container, nested, and Ender Chest
                        int enderCount = 0;
                        int nestedCount = 0;
                        Map<BlockPos, Integer> directContainerTotals = new HashMap<>();
                        List<String> nestedLocations = new ArrayList<>();

                        for (ItemLocationData location : locations) {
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
                                BlockPos pos = normalizeDoubleChestPosition(location.getPos());
                                directContainerTotals.put(pos, directContainerTotals.getOrDefault(pos, 0) + location.getCount());
                            }
                        }

                        // Add our custom location info after the vanilla tooltip
                        tooltip.add("");
                        tooltip.add(I18n.format("gui.findnearbyitems.tooltip.total", formatNumberWithSeparator(totalCount)));

                        // Show direct containers first
                        if (!directContainerTotals.isEmpty()) {
                            tooltip.add(I18n.format("gui.findnearbyitems.tooltip.foundin", directContainerTotals.size()));

                            // Show up to 3 direct container locations
                            int count = 0;
                            for (Map.Entry<BlockPos, Integer> entry : directContainerTotals.entrySet()) {
                                if (count >= 3) {
                                    tooltip.add(I18n.format("gui.findnearbyitems.tooltip.andmore", (directContainerTotals.size() - 3)));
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
                                if (shown >= 5) {
                                    tooltip.add(I18n.format("gui.findnearbyitems.tooltip.andmore", (nestedLocations.size() - 5)));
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

                    this.drawHoveringText(tooltip, mouseX, mouseY);
                    break;
                }
            }
        }

        // Draw text field
        searchField.drawTextBox();

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);

        searchField.mouseClicked(mouseX, mouseY, mouseButton);

        if (mouseButton == 0) {
            int startY = guiTop + 35;
            int startX = guiLeft + 12;

            int visibleRows = 8;
            int startIndex = scrollOffset * ITEMS_PER_ROW;
            int endIndex = Math.min(sortedItems.size(), startIndex + (visibleRows * ITEMS_PER_ROW));

            for (int i = startIndex; i < endIndex; i++) {
                DisplayItem displayItem = sortedItems.get(i);
                int row = (i - startIndex) / ITEMS_PER_ROW;
                int col = (i - startIndex) % ITEMS_PER_ROW;

                int x = startX + col * (ITEM_SIZE + ITEM_SPACING);
                int y = startY + row * (ITEM_SIZE + ITEM_SPACING);

                if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
                    handleItemClick(displayItem);
                    break;
                }
            }
        }
    }

    private void handleItemClick(DisplayItem clickedItem) {
        List<ItemLocationData> locations = itemMap.get(clickedItem);
        ItemStack clickedStack = clickedItem.stack;

        if (locations != null && !locations.isEmpty()) {
            // Separate world containers from Ender Chest
            Map<BlockPos, Set<Integer>> worldContainerSlots = new HashMap<>();
            Map<BlockPos, List<String>> worldNestedPaths = new HashMap<>();
            List<String> enderDirectSlots = new ArrayList<>();
            List<String> enderNestedPaths = new ArrayList<>();

            for (ItemLocationData location : locations) {
                if (location.isEnderChest()) {
                    // Ender Chest items
                    if (location.isNested()) {
                        enderNestedPaths.add(location.getNestedPath() + " x" + location.getCount());
                    } else {
                        if (location.getSlot() >= 0) {
                            enderDirectSlots.add(I18n.format("gui.findnearbyitems.slot", location.getSlot()) + " x" + location.getCount());
                        } else {
                            enderDirectSlots.add("x" + location.getCount());
                        }
                    }
                } else {
                    // World container items
                    BlockPos pos = location.getPos();

                    if (!worldContainerSlots.containsKey(pos)) {
                        worldContainerSlots.put(pos, new HashSet<>());
                        worldNestedPaths.put(pos, new ArrayList<>());
                    }

                    if (location.isNested()) {
                        worldNestedPaths.get(pos).add(location.getNestedPath() + " (" + location.getCount() + ")");
                    } else {
                        if (location.getSlot() >= 0) {
                            worldContainerSlots.get(pos).add(location.getSlot());
                        }
                    }
                }
            }

            // Use colored name for chat message too
            String coloredName = getColoredItemName(clickedStack);
            StringBuilder message = new StringBuilder(I18n.format("gui.findnearbyitems.chat.found", coloredName) + "\n");
            boolean hasWorldContainers = !worldContainerSlots.isEmpty();
            boolean hasEnderChest = !enderDirectSlots.isEmpty() || !enderNestedPaths.isEmpty();

            // Handle world containers
            if (hasWorldContainers) {
                message.append("\n").append(I18n.format("gui.findnearbyitems.chat.worldcontainers")).append("\n");
                int containerCount = 0;

                for (BlockPos pos : worldContainerSlots.keySet()) {
                    Set<Integer> directSlots = worldContainerSlots.get(pos);
                    List<String> nestedPaths = worldNestedPaths.get(pos);

                    // Highlight the container with slot numbers
                    Set<Integer> allSlotsToHighlight = new HashSet<>(directSlots);
                    for (String nestedPath : nestedPaths) {
                        Integer parentSlot = extractParentSlot(nestedPath);
                        if (parentSlot != null) {
                            allSlotsToHighlight.add(parentSlot);
                        }
                    }

                    // Collect details and calculate total count first
                    List<String> allDetails = new ArrayList<>();
                    int totalInContainer = 0;

                    for (ItemLocationData location : locations) {
                        if (location.getPos().equals(pos) && !location.isEnderChest() && !location.isNested()) {
                            if (location.getSlot() >= 0) {
                                allDetails.add(I18n.format("gui.findnearbyitems.slot", location.getSlot()) + " x" + location.getCount());
                            } else {
                                allDetails.add("x" + location.getCount());
                            }
                            totalInContainer += location.getCount();
                        }
                    }

                    allDetails.addAll(nestedPaths);
                    for (ItemLocationData location : locations) {
                        if (location.getPos().equals(pos) && !location.isEnderChest() && location.isNested()) {
                            totalInContainer += location.getCount();
                        }
                    }

                    // Highlight with item count (use colored name from above)
                    ContainerHighlighter.highlightContainer(pos, coloredName, allSlotsToHighlight, totalInContainer);

                    message.append("  [").append(pos.getX()).append(", ")
                           .append(pos.getY()).append(", ").append(pos.getZ()).append("]: ");

                    if (allDetails.size() <= 3) {
                        message.append(String.join(", ", allDetails));
                    } else {
                        message.append(I18n.format("gui.findnearbyitems.chat.totalin", totalInContainer, allDetails.size()));
                    }
                    message.append("\n");

                    containerCount++;
                    if (containerCount >= 5) {
                        int remaining = worldContainerSlots.size() - 5;
                        if (remaining > 0) {
                            message.append(I18n.format("gui.findnearbyitems.chat.andmore", remaining)).append("\n");
                        }
                        break;
                    }
                }
            }

            // Handle Ender Chest separately
            if (hasEnderChest) {
                if (hasWorldContainers) {
                    message.append("\n");
                }
                message.append(I18n.format("gui.findnearbyitems.chat.enderchest")).append("\n");

                // Show direct items
                for (String slot : enderDirectSlots) {
                    message.append("  ").append(slot).append("\n");
                }

                // Show nested items
                for (String nestedPath : enderNestedPaths) {
                    message.append("  ").append(nestedPath).append("\n");
                }
            }

            if (!hasWorldContainers && !hasEnderChest) {
                message.append(I18n.format("gui.findnearbyitems.chat.nolocations"));
            }

            mc.player.sendMessage(new net.minecraft.util.text.TextComponentString(message.toString().trim()));
        }
    }

    /**
     * Normalizes double chest positions so both halves map to the same position.
     * This prevents highlighting the same double chest twice.
     */
    /**
     * Extracts the parent slot number from a nested path
     * E.g., "Slot 5 (Shulker Box) → Slot 12" returns 5
     * E.g., "Ender Chest Slot 3 (Shulker Box) → Slot 7" returns 3
     */
    private Integer extractParentSlot(String nestedPath) {
        if (nestedPath == null || nestedPath.isEmpty()) {
            return null;
        }

        // Look for pattern "Slot X (" at the beginning or after "Ender Chest "
        String pattern = "Slot ";
        int slotIndex = nestedPath.indexOf(pattern);
        if (slotIndex == -1) {
            return null;
        }

        // Extract the number after "Slot "
        int startIndex = slotIndex + pattern.length();
        int endIndex = startIndex;
        while (endIndex < nestedPath.length() && Character.isDigit(nestedPath.charAt(endIndex))) {
            endIndex++;
        }

        if (endIndex > startIndex) {
            try {
                return (Integer) Integer.parseInt(nestedPath.substring(startIndex, endIndex));
            } catch (NumberFormatException e) {
                return null;
            }
        }

        return null;
    }

    private BlockPos normalizeDoubleChestPosition(BlockPos pos) {
        if (mc.world == null) {
            return pos;
        }

        net.minecraft.tileentity.TileEntity te = mc.world.getTileEntity(pos);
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
            net.minecraft.tileentity.TileEntity adjacentTe = mc.world.getTileEntity(adjacentPos);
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
     * Creates a unique sorting key for BlockPos to ensure consistent ordering.
     * Lower coordinate values get lower keys.
     */
    private long getPositionKey(BlockPos pos) {
        // Combine X, Y, Z into a single sortable long
        // Y is least significant since double chests are always on same Y level
        long x = (long)(pos.getX() & 0x3FFFFFF);
        long z = (long)(pos.getZ() & 0x3FFFFFF);
        long y = (long)(pos.getY() & 0xFFF);
        return (x << 38) | (z << 12) | y;
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        // Always allow escape key to close GUI, even when search field is focused
        if (keyCode == 1) { // ESC key
            this.mc.displayGuiScreen(null);
            if (this.mc.currentScreen == null) {
                this.mc.setIngameFocus();
            }
            return;
        }

        if (searchField.isFocused()) {
            String oldText = searchField.getText();
            searchField.textboxKeyTyped(typedChar, keyCode);
            String newText = searchField.getText();

            if (!oldText.equals(newText)) {
                searchText = newText;
                scrollOffset = 0;
                // Don't send network request - just filter locally to prevent flickering
                applySearchFilter();
            }
        } else {
            super.keyTyped(typedChar, keyCode);
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (button.id == 0) { // Close button
            this.mc.displayGuiScreen(null);
            if (this.mc.currentScreen == null) {
                this.mc.setIngameFocus();
            }
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();

        int scrollDirection = Mouse.getEventDWheel();
        if (scrollDirection != 0) {
            if (scrollDirection > 0) {
                scrollOffset = Math.max(0, scrollOffset - 1);
            } else {
                scrollOffset = Math.min(maxScroll, scrollOffset + 1);
            }
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        searchField.updateCursorCounter();
    }

    /**
     * Formats numbers with K (thousand), M (million), and B (billion) suffixes
     */
    private String formatNumber(int count) {
        if (count >= 1_000_000_000) {
            // Billion
            double billions = count / 1_000_000_000.0;
            if (billions >= 10) {
                return String.format("%.0fB", billions);
            } else {
                return String.format("%.1fB", billions);
            }
        } else if (count >= 1_000_000) {
            // Million
            double millions = count / 1_000_000.0;
            if (millions >= 10) {
                return String.format("%.0fM", millions);
            } else {
                return String.format("%.1fM", millions);
            }
        } else if (count >= 10_000) {
            // Thousands (10k+): no decimal
            return String.format("%.0fk", count / 1_000.0);
        } else if (count >= 1_000) {
            // Thousands (1k-10k): one decimal
            return String.format("%.1fk", count / 1_000.0);
        } else {
            return String.valueOf(count);
        }
    }

    /**
     * Formats numbers with comma separators for better readability
     * E.g., 1000 -> "1,000", 1000000 -> "1,000,000"
     */
    private String formatNumberWithSeparator(int count) {
        return String.format("%,d", count);
    }

    /**
     * Strips Minecraft color and formatting codes (§ followed by any character)
     * from a string to allow proper text searching
     */
    private String stripColorCodes(String text) {
        if (text == null) {
            return "";
        }
        // Remove all § followed by any character
        return text.replaceAll("§.", "");
    }

    /**
     * Gets the item name with rarity color codes included.
     * The first line of the tooltip contains the properly colored item name.
     */
    private String getColoredItemName(ItemStack stack) {
        if (stack.isEmpty()) {
            return "";
        }
        // Get the tooltip - first line is always the colored item name
        List<String> tooltip = stack.getTooltip(mc.player,
            mc.gameSettings.advancedItemTooltips ?
            net.minecraft.client.util.ITooltipFlag.TooltipFlags.ADVANCED :
            net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL);

        if (tooltip.isEmpty()) {
            return stack.getDisplayName();
        }

        return tooltip.get(0);
    }
}