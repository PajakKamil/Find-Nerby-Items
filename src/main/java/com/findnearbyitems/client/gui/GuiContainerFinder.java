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

    private int guiLeft;
    private int guiTop;

    private Map<ItemStack, List<ItemLocationData>> itemMap;
    private List<ItemStack> sortedItems;
    private boolean waitingForScan = false;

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
        closeButton = new GuiButton(0, guiLeft + GUI_WIDTH - 20, guiTop + 6, 14, 14, "X");
        this.buttonList.add(closeButton);

        refreshItems();
    }

    private void refreshItems() {
        // Request scan from server via network
        PacketHandler.INSTANCE.sendToServer(new PacketRequestScan());
        waitingForScan = true;

        // Don't clear sortedItems to prevent flickering
        if (itemMap == null) {
            itemMap = new HashMap<>();
            sortedItems = new ArrayList<>();
        }
    }

    public void receiveScanResults(Map<ItemStack, List<ItemLocationData>> results) {
        itemMap = results;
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

        // Sort by item name
        sortedItems.sort((a, b) -> a.getDisplayName().compareTo(b.getDisplayName()));

        // Filter by search text
        if (!searchText.isEmpty()) {
            String searchLower = searchText.toLowerCase();

            sortedItems.removeIf(stack -> {
                // Check if searching by Item ID (with '&' prefix)
                if (searchLower.startsWith("&")) {
                    String idSearch = searchLower.substring(1); // Remove '&' prefix
                    if (idSearch.isEmpty()) {
                        return false; // Show all if only '&' is typed
                    }
                    String itemId = stack.getItem().getRegistryName().toString();
                    return !itemId.toLowerCase().contains(idSearch);
                } else {
                    // Normal search: only display name
                    return !stack.getDisplayName().toLowerCase().contains(searchLower);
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

        // Draw GUI background with gradient
        drawRect(guiLeft, guiTop, guiLeft + GUI_WIDTH, guiTop + GUI_HEIGHT, 0xE0101010);

        // Draw border
        drawRect(guiLeft, guiTop, guiLeft + GUI_WIDTH, guiTop + 2, 0xFF00CCCC); // Top border (cyan)
        drawRect(guiLeft, guiTop + GUI_HEIGHT - 2, guiLeft + GUI_WIDTH, guiTop + GUI_HEIGHT, 0xFF00CCCC); // Bottom border
        drawRect(guiLeft, guiTop, guiLeft + 2, guiTop + GUI_HEIGHT, 0xFF00CCCC); // Left border
        drawRect(guiLeft + GUI_WIDTH - 2, guiTop, guiLeft + GUI_WIDTH, guiTop + GUI_HEIGHT, 0xFF00CCCC); // Right border

        // Draw inner background
        drawRect(guiLeft + 2, guiTop + 2, guiLeft + GUI_WIDTH - 2, guiTop + GUI_HEIGHT - 2, 0xFF2B2B2B);

        // Draw title
        String title = "Nearby Items (Range: " + ModConfig.searchRange + " blocks)";
        fontRenderer.drawString(title, guiLeft + 8, guiTop - 12, 0xFFFFFF);

        // Draw search field label (inside the GUI)
        fontRenderer.drawString("Search:", guiLeft + 8, guiTop + 11, 0xFFFFFF);

        // Draw items grid
        int startY = guiTop + 35;
        int startX = guiLeft + 12;

        if (sortedItems.isEmpty() && !waitingForScan) {
            // Show message when no items found (but not while waiting for scan)
            int centerY = guiTop + GUI_HEIGHT / 2;
            String noItemsMsg = "No items found";

            if (!searchText.isEmpty()) {
                fontRenderer.drawString(noItemsMsg, guiLeft + (GUI_WIDTH - fontRenderer.getStringWidth(noItemsMsg)) / 2, centerY - 10, 0xFFFFFF);
                String searchHint = "Try different search terms";
                fontRenderer.drawString(searchHint, guiLeft + (GUI_WIDTH - fontRenderer.getStringWidth(searchHint)) / 2, centerY + 5, 0xAAAAAA);
            } else {
                String tipMsg1 = "No containers with items nearby";
                String tipMsg2 = "Try opening chests in multiplayer";
                fontRenderer.drawString(noItemsMsg, guiLeft + (GUI_WIDTH - fontRenderer.getStringWidth(noItemsMsg)) / 2, centerY - 10, 0xFFFFFF);
                fontRenderer.drawString(tipMsg1, guiLeft + (GUI_WIDTH - fontRenderer.getStringWidth(tipMsg1)) / 2, centerY + 5, 0xAAAAAA);
                fontRenderer.drawString(tipMsg2, guiLeft + (GUI_WIDTH - fontRenderer.getStringWidth(tipMsg2)) / 2, centerY + 20, 0xAAAAAA);
            }
        } else if (!sortedItems.isEmpty()) {
            RenderHelper.enableGUIStandardItemLighting();
            GlStateManager.enableDepth();

            int visibleRows = 8;
            int startIndex = scrollOffset * ITEMS_PER_ROW;
            int endIndex = Math.min(sortedItems.size(), startIndex + (visibleRows * ITEMS_PER_ROW));

            for (int i = startIndex; i < endIndex; i++) {
                ItemStack stack = sortedItems.get(i);
                int row = (i - startIndex) / ITEMS_PER_ROW;
                int col = (i - startIndex) % ITEMS_PER_ROW;

                int x = startX + col * (ITEM_SIZE + ITEM_SPACING);
                int y = startY + row * (ITEM_SIZE + ITEM_SPACING);

                // Draw item slot background with better styling
                drawRect(x - 1, y - 1, x + 17, y + 17, 0xFF555555); // Outer border
                drawRect(x, y, x + 16, y + 16, 0xFF1E1E1E); // Inner background

                // Draw subtle highlight on hover
                if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
                    drawRect(x, y, x + 16, y + 16, 0x40FFFFFF); // White overlay
                }

                // Draw item
                this.itemRender.renderItemAndEffectIntoGUI(stack, x, y);

                // Draw count (total sum of items)
                List<ItemLocationData> locations = itemMap.get(stack);
                int totalCount = 0;
                if (locations != null) {
                    for (ItemLocationData location : locations) {
                        totalCount += location.getCount();
                    }
                }

                String countStr = String.valueOf(totalCount);
                if (totalCount >= 1000) {
                    countStr = (totalCount / 1000) + "k";
                } else if (totalCount >= 10000) {
                    countStr = (totalCount / 1000) + "." + ((totalCount % 1000) / 100) + "k";
                }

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
            String scrollInfo = "Scroll: " + (scrollOffset + 1) + "/" + (maxScroll + 1);
            int scrollWidth = fontRenderer.getStringWidth(scrollInfo);
            fontRenderer.drawString(scrollInfo, guiLeft + GUI_WIDTH - scrollWidth - 8, guiTop + GUI_HEIGHT - 12, 0xAAAAAA);
        }

        // Draw tooltips (only if items exist)
        if (!sortedItems.isEmpty()) {
            int visibleRows = 8;
            int startIndex = scrollOffset * ITEMS_PER_ROW;
            int endIndex = Math.min(sortedItems.size(), startIndex + (visibleRows * ITEMS_PER_ROW));

            for (int i = startIndex; i < endIndex; i++) {
                ItemStack stack = sortedItems.get(i);
                int row = (i - startIndex) / ITEMS_PER_ROW;
                int col = (i - startIndex) % ITEMS_PER_ROW;

                int x = startX + col * (ITEM_SIZE + ITEM_SPACING);
                int y = startY + row * (ITEM_SIZE + ITEM_SPACING);

                if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
                    List<String> tooltip = new ArrayList<>();
                    tooltip.add(stack.getDisplayName());

                    List<ItemLocationData> locations = itemMap.get(stack);
                    int totalCount = 0;
                    if (locations != null) {
                        for (ItemLocationData location : locations) {
                            totalCount += location.getCount();
                        }

                        // Normalize double chest positions for accurate container count
                        Map<BlockPos, Integer> containerTotals = new HashMap<>();
                        for (ItemLocationData location : locations) {
                            BlockPos pos = normalizeDoubleChestPosition(location.getPos());
                            containerTotals.put(pos, containerTotals.getOrDefault(pos, 0) + location.getCount());
                        }

                        tooltip.add("Total: " + totalCount + " item(s)");
                        tooltip.add("Found in " + containerTotals.size() + " container(s):");
                        tooltip.add("");

                        // Show up to 5 container locations
                        int count = 0;
                        for (Map.Entry<BlockPos, Integer> entry : containerTotals.entrySet()) {
                            if (count >= 5) {
                                tooltip.add("... and " + (containerTotals.size() - 5) + " more");
                                break;
                            }
                            BlockPos pos = entry.getKey();
                            int qty = entry.getValue();
                            tooltip.add("  [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "] x" + qty);
                            count++;
                        }

                        tooltip.add("");
                        tooltip.add("Click to highlight containers");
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
                ItemStack stack = sortedItems.get(i);
                int row = (i - startIndex) / ITEMS_PER_ROW;
                int col = (i - startIndex) % ITEMS_PER_ROW;

                int x = startX + col * (ITEM_SIZE + ITEM_SPACING);
                int y = startY + row * (ITEM_SIZE + ITEM_SPACING);

                if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
                    handleItemClick(stack);
                    break;
                }
            }
        }
    }

    private void handleItemClick(ItemStack clickedStack) {
        List<ItemLocationData> locations = itemMap.get(clickedStack);

        if (locations != null && !locations.isEmpty()) {
            // Normalize double chest positions before highlighting
            Set<BlockPos> uniquePositions = new HashSet<>();
            for (ItemLocationData location : locations) {
                BlockPos pos = location.getPos();
                BlockPos normalized = normalizeDoubleChestPosition(pos);
                uniquePositions.add(normalized);
            }

            for (BlockPos pos : uniquePositions) {
                ContainerHighlighter.highlightContainer(pos, clickedStack.getDisplayName());
            }

            mc.player.sendMessage(new net.minecraft.util.text.TextComponentString(
                "Highlighting " + uniquePositions.size() + " container(s) with " + clickedStack.getDisplayName()
            ));
        }
    }

    /**
     * Normalizes double chest positions so both halves map to the same position.
     * This prevents highlighting the same double chest twice.
     */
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
}