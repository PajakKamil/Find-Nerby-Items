package com.findnearbyitems.util;

import com.findnearbyitems.FindNearbyItems;
import com.findnearbyitems.config.ModConfig;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import java.util.*;

public class ContainerScanner {

    // Cache of shulker box blocks for O(1) lookup
    private static final Set<Block> SHULKER_BOXES = new HashSet<>();
    static {
        SHULKER_BOXES.add(Blocks.WHITE_SHULKER_BOX);
        SHULKER_BOXES.add(Blocks.ORANGE_SHULKER_BOX);
        SHULKER_BOXES.add(Blocks.MAGENTA_SHULKER_BOX);
        SHULKER_BOXES.add(Blocks.LIGHT_BLUE_SHULKER_BOX);
        SHULKER_BOXES.add(Blocks.YELLOW_SHULKER_BOX);
        SHULKER_BOXES.add(Blocks.LIME_SHULKER_BOX);
        SHULKER_BOXES.add(Blocks.PINK_SHULKER_BOX);
        SHULKER_BOXES.add(Blocks.GRAY_SHULKER_BOX);
        SHULKER_BOXES.add(Blocks.SILVER_SHULKER_BOX);
        SHULKER_BOXES.add(Blocks.CYAN_SHULKER_BOX);
        SHULKER_BOXES.add(Blocks.PURPLE_SHULKER_BOX);
        SHULKER_BOXES.add(Blocks.BLUE_SHULKER_BOX);
        SHULKER_BOXES.add(Blocks.BROWN_SHULKER_BOX);
        SHULKER_BOXES.add(Blocks.GREEN_SHULKER_BOX);
        SHULKER_BOXES.add(Blocks.RED_SHULKER_BOX);
        SHULKER_BOXES.add(Blocks.BLACK_SHULKER_BOX);
    }

    public static class ItemLocation {
        public final ItemStack stack;
        public final BlockPos pos;
        public final Object container; // Can be IInventory or IItemHandler
        public final int slot;
        public final String nestedPath; // Empty if not nested, otherwise contains path like "Slot 5 (Shulker Box)"

        public ItemLocation(ItemStack stack, BlockPos pos, Object container, int slot) {
            this(stack, pos, container, slot, "");
        }

        public ItemLocation(ItemStack stack, BlockPos pos, Object container, int slot, String nestedPath) {
            this.stack = stack;
            this.pos = pos;
            this.container = container;
            this.slot = slot;
            this.nestedPath = nestedPath != null ? nestedPath : "";
        }
    }

    public static Map<ItemStack, List<ItemLocation>> scanNearbyContainers(EntityPlayer player) {
        World world = player.world;
        BlockPos playerPos = player.getPosition();
        int range = ModConfig.searchRange;

        if (ModConfig.debugMode) {
            FindNearbyItems.logger.info("=== Starting container scan ===");
            FindNearbyItems.logger.info("Player position: " + playerPos);
            FindNearbyItems.logger.info("Search range: " + range);
            FindNearbyItems.logger.info("World side (player.world): " + (world.isRemote ? "CLIENT" : "SERVER"));
        }

        // In singleplayer, we need to access the integrated server's world for accurate inventory data
        if (world.isRemote) {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
            net.minecraft.server.integrated.IntegratedServer server = mc.getIntegratedServer();

            if (server != null) {
                // We're in singleplayer with integrated server - use server world for accurate data
                if (ModConfig.debugMode) {
                    FindNearbyItems.logger.info("Detected integrated server - switching to server world for accurate inventory data");
                }
                World serverWorld = server.getWorld(player.dimension);
                if (serverWorld != null) {
                    world = serverWorld;
                    if (ModConfig.debugMode) {
                        FindNearbyItems.logger.info("Successfully switched to server world");
                    }
                } else {
                    FindNearbyItems.logger.warn("Could not get server world for dimension " + player.dimension);
                }
            } else {
                if (ModConfig.debugMode) {
                    FindNearbyItems.logger.info("No integrated server - this is multiplayer, inventory data may be limited");
                }
            }
        }

        if (ModConfig.debugMode) {
            FindNearbyItems.logger.info("Scanning world: " + world.getClass().getName() + " (isRemote: " + world.isRemote + ")");
        }

        Map<ItemStack, List<ItemLocation>> itemMap = new HashMap<>();
        int containersFound = 0;
        int blocksScanned = 0;

        // Use MutableBlockPos to avoid creating thousands of BlockPos objects
        BlockPos.MutableBlockPos mutablePos = new BlockPos.MutableBlockPos();

        // Scan all blocks in range
        for (int x = -range; x <= range; x++) {
            for (int y = -range; y <= range; y++) {
                for (int z = -range; z <= range; z++) {
                    mutablePos.setPos(playerPos.getX() + x, playerPos.getY() + y, playerPos.getZ() + z);
                    blocksScanned++;

                    // Skip air blocks early to avoid unnecessary TileEntity lookups
                    if (world.isAirBlock(mutablePos)) {
                        continue;
                    }

                    TileEntity te = world.getTileEntity(mutablePos);

                    if (te != null && ModConfig.debugMode) {
                        FindNearbyItems.logger.debug("Found TileEntity at " + mutablePos + ": " + te.getClass().getName());
                    }

                    if (te instanceof IInventory) {
                        IInventory inventory = (IInventory) te;
                        containersFound++;
                        if (ModConfig.debugMode) {
                            FindNearbyItems.logger.info("Found container at " + mutablePos + ": " + te.getClass().getSimpleName() + " with " + inventory.getSizeInventory() + " slots");
                        }
                        // Create immutable BlockPos for storage
                        scanInventory(inventory, mutablePos.toImmutable(), itemMap);
                    } else if (te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)) {
                        // Modern Forge-based containers (like Industrial Foregoing machines)
                        IItemHandler handler = te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
                        if (handler != null) {
                            containersFound++;
                            if (ModConfig.debugMode) {
                                FindNearbyItems.logger.info("Found IItemHandler container at " + mutablePos + ": " + te.getClass().getSimpleName() + " with " + handler.getSlots() + " slots");
                            }
                            // Create immutable BlockPos for storage
                            scanItemHandler(handler, mutablePos.toImmutable(), itemMap);
                        }
                    }
                }
            }
        }

        if (ModConfig.debugMode) {
            FindNearbyItems.logger.info("Scanned " + blocksScanned + " blocks, found " + containersFound + " containers");
            FindNearbyItems.logger.info("Found " + itemMap.size() + " unique item types");
            int totalItems = 0;
            for (List<ItemLocation> locs : itemMap.values()) {
                totalItems += getTotalCount(locs);
            }
            FindNearbyItems.logger.info("Total items: " + totalItems);
            FindNearbyItems.logger.info("=== Scan complete ===");
        }

        return itemMap;
    }

    private static void scanInventory(IInventory inventory, BlockPos pos, Map<ItemStack, List<ItemLocation>> itemMap) {
        scanInventoryRecursive(inventory, pos, itemMap, "", 0);
    }

    private static void scanItemHandler(IItemHandler handler, BlockPos pos, Map<ItemStack, List<ItemLocation>> itemMap) {
        int itemsInContainer = 0;
        int emptySlots = 0;

        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);

            if (stack == null || stack.isEmpty()) {
                emptySlots++;
                if (ModConfig.debugMode && stack == null) {
                    FindNearbyItems.logger.debug("  Slot " + i + ": null stack");
                } else if (ModConfig.debugMode) {
                    FindNearbyItems.logger.debug("  Slot " + i + ": empty stack");
                }
                continue;
            }

            itemsInContainer++;
            if (ModConfig.debugMode) {
                FindNearbyItems.logger.info("  Slot " + i + ": " + stack.getDisplayName() + " x" + stack.getCount());
            }

            // Find or create entry for this item type
            ItemStack key = findSimilarStack(itemMap.keySet(), stack);

            if (key == null) {
                // Create new entry
                key = stack.copy();
                key.setCount(1);
                itemMap.put(key, new ArrayList<>());
                if (ModConfig.debugMode) {
                    FindNearbyItems.logger.info("  Created new item type: " + key.getDisplayName());
                }
            }

            itemMap.get(key).add(new ItemLocation(stack.copy(), pos, handler, i));

            // Check if this item contains nested inventory (shulker box, backpack, etc.)
            if (hasNestedInventory(stack)) {
                List<ItemStack> nestedItems = extractNestedItems(stack);
                if (!nestedItems.isEmpty()) {
                    String nestedPath = "Slot " + i + " (" + stack.getDisplayName() + ")";

                    if (ModConfig.debugMode) {
                        FindNearbyItems.logger.info("    Found nested inventory in " + stack.getDisplayName() + " with " + nestedItems.size() + " items");
                    }

                    // Add nested items to the map
                    for (int slot = 0; slot < nestedItems.size(); slot++) {
                        ItemStack nestedStack = nestedItems.get(slot);
                        if (nestedStack != null && !nestedStack.isEmpty()) {
                            // Find or create entry for nested item
                            ItemStack nestedKey = findSimilarStack(itemMap.keySet(), nestedStack);
                            if (nestedKey == null) {
                                nestedKey = nestedStack.copy();
                                nestedKey.setCount(1);
                                itemMap.put(nestedKey, new ArrayList<>());
                            }

                            String fullPath = nestedPath + " \u2192 Slot " + slot;
                            itemMap.get(nestedKey).add(new ItemLocation(nestedStack.copy(), pos, handler, i, fullPath));

                            // Recursively check for further nesting (shulker in shulker)
                            if (hasNestedInventory(nestedStack)) {
                                // Create a pseudo-inventory from the nested items of this nested item
                                List<ItemStack> deeperNested = extractNestedItems(nestedStack);
                                if (!deeperNested.isEmpty()) {
                                    scanNestedItemList(deeperNested, pos, itemMap, fullPath, 1, handler);
                                }
                            }
                        }
                    }
                }
            }
        }

        if (ModConfig.debugMode) {
            if (itemsInContainer > 0) {
                FindNearbyItems.logger.info("  Found " + itemsInContainer + " items in this container");
            } else {
                FindNearbyItems.logger.info("  Container appears empty (items: " + itemsInContainer + ", empty slots: " + emptySlots + ")");
            }
        }
    }

    private static void scanInventoryRecursive(IInventory inventory, BlockPos pos, Map<ItemStack, List<ItemLocation>> itemMap, String parentPath, int depth) {
        // Prevent infinite recursion (max 5 levels of nesting)
        if (depth > 5) {
            if (ModConfig.debugMode) {
                FindNearbyItems.logger.warn("  Max nesting depth reached, skipping further nesting");
            }
            return;
        }

        int itemsInContainer = 0;
        int emptySlots = 0;
        int nullStacks = 0;

        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);

            if (stack == null) {
                nullStacks++;
                FindNearbyItems.logger.debug("  Slot " + i + ": null stack");
                continue;
            }

            if (stack.isEmpty()) {
                emptySlots++;
                FindNearbyItems.logger.debug("  Slot " + i + ": empty stack");
                continue;
            }

            itemsInContainer++;
            if (ModConfig.debugMode) {
                StringBuilder prefix = new StringBuilder();
                for (int d = 0; d < depth; d++) {
                    prefix.append("  ");
                }
                FindNearbyItems.logger.info(prefix + "  Slot " + i + ": " + stack.getDisplayName() + " x" + stack.getCount());
            }

            // Find or create entry for this item type
            ItemStack key = findSimilarStack(itemMap.keySet(), stack);

            if (key == null) {
                // Create new entry
                key = stack.copy();
                key.setCount(1);
                itemMap.put(key, new ArrayList<>());
                if (ModConfig.debugMode) {
                    FindNearbyItems.logger.info("  Created new item type: " + key.getDisplayName());
                }
            }

            itemMap.get(key).add(new ItemLocation(stack.copy(), pos, inventory, i, parentPath));

            // Check if this item contains nested inventory (shulker box, backpack, etc.)
            if (hasNestedInventory(stack)) {
                List<ItemStack> nestedItems = extractNestedItems(stack);
                if (!nestedItems.isEmpty()) {
                    String nestedPath = parentPath.isEmpty()
                        ? "Slot " + i + " (" + stack.getDisplayName() + ")"
                        : parentPath + " \u2192 Slot " + i + " (" + stack.getDisplayName() + ")";

                    if (ModConfig.debugMode) {
                        StringBuilder prefix = new StringBuilder();
                        for (int d = 0; d <= depth; d++) {
                            prefix.append("  ");
                        }
                        FindNearbyItems.logger.info(prefix + "Found nested inventory in " + stack.getDisplayName() + " with " + nestedItems.size() + " items");
                    }

                    // Add nested items to the map
                    for (int slot = 0; slot < nestedItems.size(); slot++) {
                        ItemStack nestedStack = nestedItems.get(slot);
                        if (nestedStack != null && !nestedStack.isEmpty()) {
                            // Find or create entry for nested item
                            ItemStack nestedKey = findSimilarStack(itemMap.keySet(), nestedStack);
                            if (nestedKey == null) {
                                nestedKey = nestedStack.copy();
                                nestedKey.setCount(1);
                                itemMap.put(nestedKey, new ArrayList<>());
                            }

                            String fullPath = nestedPath + " \u2192 Slot " + slot;
                            itemMap.get(nestedKey).add(new ItemLocation(nestedStack.copy(), pos, inventory, i, fullPath));

                            // Recursively check for further nesting (shulker in shulker)
                            if (hasNestedInventory(nestedStack)) {
                                // Create a pseudo-inventory from the nested items of this nested item
                                List<ItemStack> deeperNested = extractNestedItems(nestedStack);
                                if (!deeperNested.isEmpty()) {
                                    scanNestedItemList(deeperNested, pos, itemMap, fullPath, depth + 1, inventory);
                                }
                            }
                        }
                    }
                }
            }
        }

        if (ModConfig.debugMode && depth == 0) {
            if (itemsInContainer > 0) {
                FindNearbyItems.logger.info("  Found " + itemsInContainer + " items in this container");
            } else {
                FindNearbyItems.logger.info("  Container appears empty (items: " + itemsInContainer + ", empty slots: " + emptySlots + ", null stacks: " + nullStacks + ")");
            }
        }
    }

    /**
     * Scans a list of nested items (used for recursive nesting like shulker in shulker)
     */
    private static void scanNestedItemList(List<ItemStack> items, BlockPos pos, Map<ItemStack, List<ItemLocation>> itemMap,
                                          String parentPath, int depth, Object originalContainer) {
        if (depth > 5) {
            return;
        }

        for (int slot = 0; slot < items.size(); slot++) {
            ItemStack nestedStack = items.get(slot);
            if (nestedStack != null && !nestedStack.isEmpty()) {
                ItemStack nestedKey = findSimilarStack(itemMap.keySet(), nestedStack);
                if (nestedKey == null) {
                    nestedKey = nestedStack.copy();
                    nestedKey.setCount(1);
                    itemMap.put(nestedKey, new ArrayList<>());
                }

                String fullPath = parentPath + " \u2192 Slot " + slot;
                itemMap.get(nestedKey).add(new ItemLocation(nestedStack.copy(), pos, originalContainer, -1, fullPath));

                // Check for even deeper nesting
                if (hasNestedInventory(nestedStack)) {
                    List<ItemStack> deeperNested = extractNestedItems(nestedStack);
                    if (!deeperNested.isEmpty()) {
                        scanNestedItemList(deeperNested, pos, itemMap, fullPath, depth + 1, originalContainer);
                    }
                }
            }
        }
    }

    /**
     * Checks if an item contains a nested inventory (shulker box, backpack, etc.)
     */
    private static boolean hasNestedInventory(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }

        // Check for shulker boxes using HashSet for O(1) lookup
        Block block = Block.getBlockFromItem(stack.getItem());
        if (SHULKER_BOXES.contains(block)) {
            return true;
        }

        // Check NBT for common backpack/storage patterns
        if (!stack.hasTagCompound()) {
            return false;
        }

        NBTTagCompound nbt = stack.getTagCompound();

        // Check for BlockEntityTag (used by shulker boxes)
        if (nbt.hasKey("BlockEntityTag", Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound blockTag = nbt.getCompoundTag("BlockEntityTag");
            if (blockTag.hasKey("Items", Constants.NBT.TAG_LIST)) {
                return true;
            }
        }

        // Check for common backpack mod patterns
        // Many backpack mods store items under "Items" or "Inventory"
        if (nbt.hasKey("Items", Constants.NBT.TAG_LIST) || nbt.hasKey("Inventory", Constants.NBT.TAG_LIST)) {
            return true;
        }

        return false;
    }

    /**
     * Extracts items from a nested inventory (shulker box, backpack, etc.)
     * Returns a list of ItemStacks (may contain nulls/empties)
     */
    private static List<ItemStack> extractNestedItems(ItemStack stack) {
        List<ItemStack> items = new ArrayList<>();

        if (!stack.hasTagCompound()) {
            return items;
        }

        NBTTagCompound nbt = stack.getTagCompound();
        NBTTagList itemList = null;

        // Try BlockEntityTag first (shulker boxes)
        if (nbt.hasKey("BlockEntityTag", Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound blockTag = nbt.getCompoundTag("BlockEntityTag");
            if (blockTag.hasKey("Items", Constants.NBT.TAG_LIST)) {
                itemList = blockTag.getTagList("Items", Constants.NBT.TAG_COMPOUND);
            }
        }
        // Try direct Items tag (some backpack mods)
        else if (nbt.hasKey("Items", Constants.NBT.TAG_LIST)) {
            itemList = nbt.getTagList("Items", Constants.NBT.TAG_COMPOUND);
        }
        // Try Inventory tag (other backpack mods)
        else if (nbt.hasKey("Inventory", Constants.NBT.TAG_LIST)) {
            itemList = nbt.getTagList("Inventory", Constants.NBT.TAG_COMPOUND);
        }

        if (itemList != null) {
            // Parse the NBT item list
            // Most storage uses slot-based storage with "Slot" byte tag
            int maxSlot = 0;
            Map<Integer, ItemStack> slottedItems = new HashMap<>();

            for (int i = 0; i < itemList.tagCount(); i++) {
                NBTTagCompound itemTag = itemList.getCompoundTagAt(i);
                ItemStack itemStack = new ItemStack(itemTag);

                if (!itemStack.isEmpty()) {
                    int slot = itemTag.getByte("Slot") & 255; // Convert to unsigned
                    slottedItems.put(slot, itemStack);
                    maxSlot = Math.max(maxSlot, slot);
                }
            }

            // Create a list with proper slot ordering
            for (int i = 0; i <= maxSlot; i++) {
                items.add(slottedItems.getOrDefault(i, ItemStack.EMPTY));
            }
        }

        return items;
    }

    private static ItemStack findSimilarStack(Set<ItemStack> stacks, ItemStack target) {
        for (ItemStack stack : stacks) {
            if (areItemsEqual(stack, target)) {
                return stack;
            }
        }
        return null;
    }

    private static boolean areItemsEqual(ItemStack stack1, ItemStack stack2) {
        if (stack1.getItem() != stack2.getItem()) {
            return false;
        }
        if (stack1.getMetadata() != stack2.getMetadata()) {
            return false;
        }
        if (!ItemStack.areItemStackTagsEqual(stack1, stack2)) {
            return false;
        }
        return true;
    }

    public static int getTotalCount(List<ItemLocation> locations) {
        int total = 0;
        for (ItemLocation loc : locations) {
            total += loc.stack.getCount();
        }
        return total;
    }
}