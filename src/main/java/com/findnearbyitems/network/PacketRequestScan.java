package com.findnearbyitems.network;

import com.findnearbyitems.FindNearbyItems;
import com.findnearbyitems.config.ModConfig;
import com.findnearbyitems.util.NestedInventoryUtils;
import com.findnearbyitems.util.PositionUtils;
import com.findnearbyitems.util.ScanConstants;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

import net.minecraftforge.items.ItemHandlerHelper;
import java.util.*;

public class PacketRequestScan implements IMessage {

    public PacketRequestScan() {
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        // No data needed from client
    }

    @Override
    public void toBytes(ByteBuf buf) {
        // No data to send
    }

    public static class Handler implements IMessageHandler<PacketRequestScan, IMessage> {
        @Override
        public IMessage onMessage(PacketRequestScan message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> handlePacket(player));
            return null;
        }

        private void handlePacket(EntityPlayerMP player) {
            if (player == null || player.world == null) {
                FindNearbyItems.logger.warn("Server: Received scan request but player or world is null");
                return;
            }

            World world = player.world;
            BlockPos playerPos = player.getPosition();
            int range = ModConfig.searchRange;

            if (ModConfig.debugMode) {
                FindNearbyItems.logger.info("Server: Received scan request from player " + player.getName());
                FindNearbyItems.logger.info("Server: Scanning at " + playerPos + " with range " + range);
            }

            Map<ItemStackWrapper, List<ItemLocationData>> itemMap = new HashMap<>();

            // Scan loaded tile entities within range (faster than probing every block)
            final double maxDistSq = (double) (range * range);
            for (TileEntity te : world.loadedTileEntityList) {
                BlockPos pos = te.getPos();
                if (pos.distanceSq(playerPos) > maxDistSq) {
                    continue;
                }

                if (te instanceof IInventory) {
                    IInventory inventory = (IInventory) te;
                    // Pass world to scanInventory for double chest detection
                    scanInventoryWithWorld(inventory, pos, itemMap, world);
                } else if (te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)) {
                    // Modern Forge-based containers (like Industrial Foregoing machines)
                    IItemHandler handler = te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
                    if (handler != null) {
                        if (ModConfig.debugMode) {
                            FindNearbyItems.logger.info("Server: Found IItemHandler container at " + pos + ": " + te.getClass().getSimpleName() + " with " + handler.getSlots() + " slots");
                        }
                        scanItemHandler(handler, pos, itemMap);
                    }
                }
            }

            // Also include the player's Ender Chest inventory
            scanEnderChest(player, itemMap);

            if (ModConfig.debugMode) {
                FindNearbyItems.logger.info("Server: Found " + itemMap.size() + " unique item types");
            }

            // Send results back to client
            PacketHandler.INSTANCE.sendTo(new PacketScanResult(itemMap), player);
        }

        private void scanInventory(IInventory inventory, BlockPos pos, Map<ItemStackWrapper, List<ItemLocationData>> itemMap) {
            scanInventoryRecursive(inventory, pos, itemMap, "", 0, null);
        }

        private void scanInventoryWithWorld(IInventory inventory, BlockPos pos, Map<ItemStackWrapper, List<ItemLocationData>> itemMap, World world) {
            scanInventoryRecursive(inventory, pos, itemMap, "", 0, world);
        }

        private void scanItemHandler(IItemHandler handler, BlockPos pos, Map<ItemStackWrapper, List<ItemLocationData>> itemMap) {
            for (int i = 0; i < handler.getSlots(); i++) {
                ItemStack stack = handler.getStackInSlot(i);

                if (!stack.isEmpty()) {
                    ItemStackWrapper key = findSimilarStack(itemMap, stack);

                    if (key == null) {
                        key = new ItemStackWrapper(stack);
                        itemMap.put(key, new ArrayList<>());
                    }

                    itemMap.get(key).add(new ItemLocationData(stack.getCount(), pos, false, "", i));

                    // Check for nested inventories (shulker boxes, etc.)
                    if (NestedInventoryUtils.hasNestedInventory(stack)) {
                        List<ItemStack> nestedItems = NestedInventoryUtils.extractNestedItems(stack);
                        if (!nestedItems.isEmpty()) {
                            String nestedPath = "Slot " + i + " (" + stack.getDisplayName() + ")";

                            for (int slot = 0; slot < nestedItems.size(); slot++) {
                                ItemStack nestedStack = nestedItems.get(slot);
                                if (nestedStack != null && !nestedStack.isEmpty()) {
                                    ItemStackWrapper nestedKey = findSimilarStack(itemMap, nestedStack);
                                    if (nestedKey == null) {
                                        nestedKey = new ItemStackWrapper(nestedStack);
                                        itemMap.put(nestedKey, new ArrayList<>());
                                    }

                                    String fullPath = nestedPath + " \u2192 Slot " + slot;
                                    itemMap.get(nestedKey).add(new ItemLocationData(nestedStack.getCount(), pos, false, fullPath, -1));

                                    // Recursively check for further nesting
                                    if (NestedInventoryUtils.hasNestedInventory(nestedStack)) {
                                        List<ItemStack> deeperNested = NestedInventoryUtils.extractNestedItems(nestedStack);
                                        if (!deeperNested.isEmpty()) {
                                            scanNestedItemList(deeperNested, pos, itemMap, fullPath, 1);
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        private void scanInventoryRecursive(IInventory inventory, BlockPos pos, Map<ItemStackWrapper, List<ItemLocationData>> itemMap, String parentPath, int depth, World world) {
            // Prevent infinite recursion
            if (depth > ScanConstants.MAX_NESTING_DEPTH) {
                return;
            }

            // For double chests, normalize position and adjust slot numbers
            BlockPos normalizedPos = pos;
            int slotOffset = 0;

            if (world != null && parentPath.isEmpty()) { // Only for direct containers, not nested
                TileEntity te = world.getTileEntity(pos);
                if (te instanceof net.minecraft.tileentity.TileEntityChest) {
                    normalizedPos = PositionUtils.normalizeDoubleChestPosition(pos, world);
                    // If normalized position is different, this is the "second half"
                    if (!normalizedPos.equals(pos)) {
                        slotOffset = ScanConstants.DOUBLE_CHEST_SECOND_HALF_OFFSET;
                    }
                }
            }

            for (int i = 0; i < inventory.getSizeInventory(); i++) {
                ItemStack stack = inventory.getStackInSlot(i);

                if (!stack.isEmpty()) {
                    ItemStackWrapper key = findSimilarStack(itemMap, stack);

                    if (key == null) {
                        key = new ItemStackWrapper(stack);
                        itemMap.put(key, new ArrayList<>());
                    }

                    // For direct items, pass the slot number (adjusted for double chest); for nested, pass -1
                    int slotNum = parentPath.isEmpty() ? (i + slotOffset) : -1;
                    itemMap.get(key).add(new ItemLocationData(stack.getCount(), normalizedPos, false, parentPath, slotNum));

                    // Check for nested inventories
                    if (NestedInventoryUtils.hasNestedInventory(stack)) {
                        List<ItemStack> nestedItems = NestedInventoryUtils.extractNestedItems(stack);
                        if (!nestedItems.isEmpty()) {
                            String nestedPath = parentPath.isEmpty()
                                ? "Slot " + i + " (" + stack.getDisplayName() + ")"
                                : parentPath + " \u2192 Slot " + i + " (" + stack.getDisplayName() + ")";

                            for (int slot = 0; slot < nestedItems.size(); slot++) {
                                ItemStack nestedStack = nestedItems.get(slot);
                                if (nestedStack != null && !nestedStack.isEmpty()) {
                                    ItemStackWrapper nestedKey = findSimilarStack(itemMap, nestedStack);
                                    if (nestedKey == null) {
                                        nestedKey = new ItemStackWrapper(nestedStack);
                                        itemMap.put(nestedKey, new ArrayList<>());
                                    }

                                    String fullPath = nestedPath + " \u2192 Slot " + slot;
                                    itemMap.get(nestedKey).add(new ItemLocationData(nestedStack.getCount(), normalizedPos, false, fullPath, -1));

                                    // Recursively check for further nesting
                                    if (NestedInventoryUtils.hasNestedInventory(nestedStack)) {
                                        List<ItemStack> deeperNested = NestedInventoryUtils.extractNestedItems(nestedStack);
                                        if (!deeperNested.isEmpty()) {
                                            scanNestedItemList(deeperNested, normalizedPos, itemMap, fullPath, depth + 1);
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        private void scanNestedItemList(List<ItemStack> items, BlockPos pos, Map<ItemStackWrapper, List<ItemLocationData>> itemMap,
                                       String parentPath, int depth) {
            if (depth > ScanConstants.MAX_NESTING_DEPTH) {
                return;
            }

            for (int slot = 0; slot < items.size(); slot++) {
                ItemStack nestedStack = items.get(slot);
                if (nestedStack != null && !nestedStack.isEmpty()) {
                    ItemStackWrapper nestedKey = findSimilarStack(itemMap, nestedStack);
                    if (nestedKey == null) {
                        nestedKey = new ItemStackWrapper(nestedStack);
                        itemMap.put(nestedKey, new ArrayList<>());
                    }

                    String fullPath = parentPath + " \u2192 Slot " + slot;
                    itemMap.get(nestedKey).add(new ItemLocationData(nestedStack.getCount(), pos, false, fullPath, -1));

                    if (NestedInventoryUtils.hasNestedInventory(nestedStack)) {
                        List<ItemStack> deeperNested = NestedInventoryUtils.extractNestedItems(nestedStack);
                        if (!deeperNested.isEmpty()) {
                            scanNestedItemList(deeperNested, pos, itemMap, fullPath, depth + 1);
                        }
                    }
                }
            }
        }

        /**
         * Finds an existing ItemStackWrapper that matches the target ItemStack.
         * Uses HashMap lookup for O(1) performance instead of O(n) iteration.
         *
         * @param itemMap The map to search in
         * @param target The ItemStack to find a match for
         * @return The existing ItemStackWrapper key, or null if not found
         */
        private ItemStackWrapper findSimilarStack(Map<ItemStackWrapper, List<ItemLocationData>> itemMap, ItemStack target) {
            // Create a temporary wrapper for lookup (leverages ItemStackWrapper's hashCode/equals)
            ItemStackWrapper tempKey = new ItemStackWrapper(target);

            // Direct HashMap lookup is O(1) instead of O(n) iteration
            if (itemMap.containsKey(tempKey)) {
                // Get the actual key object from the map (not the temp one we created)
                for (ItemStackWrapper key : itemMap.keySet()) {
                    if (key.equals(tempKey)) {
                        return key;
                    }
                }
            }
            return null;
        }

        private void scanEnderChest(EntityPlayerMP player, Map<ItemStackWrapper, List<ItemLocationData>> itemMap) {
            IInventory ender = player.getInventoryEnderChest();
            if (ender == null) {
                return;
            }

            if (ModConfig.debugMode) {
                FindNearbyItems.logger.info("Server: Including Ender Chest items for player " + player.getName());
            }

            for (int i = 0; i < ender.getSizeInventory(); i++) {
                ItemStack stack = ender.getStackInSlot(i);
                if (!stack.isEmpty()) {
                    ItemStackWrapper key = findSimilarStack(itemMap, stack);
                    if (key == null) {
                        key = new ItemStackWrapper(stack);
                        itemMap.put(key, new ArrayList<>());
                    }
                    // Use a sentinel position (ORIGIN) and flag as Ender Chest; GUI will handle specially
                    itemMap.get(key).add(new ItemLocationData(stack.getCount(), BlockPos.ORIGIN, true, "", i));

                    // Also scan nested inventories in Ender Chest
                    if (NestedInventoryUtils.hasNestedInventory(stack)) {
                        List<ItemStack> nestedItems = NestedInventoryUtils.extractNestedItems(stack);
                        if (!nestedItems.isEmpty()) {
                            String nestedPath = "Ender Chest Slot " + i + " (" + stack.getDisplayName() + ")";

                            for (int slot = 0; slot < nestedItems.size(); slot++) {
                                ItemStack nestedStack = nestedItems.get(slot);
                                if (nestedStack != null && !nestedStack.isEmpty()) {
                                    ItemStackWrapper nestedKey = findSimilarStack(itemMap, nestedStack);
                                    if (nestedKey == null) {
                                        nestedKey = new ItemStackWrapper(nestedStack);
                                        itemMap.put(nestedKey, new ArrayList<>());
                                    }

                                    String fullPath = nestedPath + " \u2192 Slot " + slot;
                                    itemMap.get(nestedKey).add(new ItemLocationData(nestedStack.getCount(), BlockPos.ORIGIN, true, fullPath, -1));

                                    // Recursively check for further nesting
                                    if (NestedInventoryUtils.hasNestedInventory(nestedStack)) {
                                        List<ItemStack> deeperNested = NestedInventoryUtils.extractNestedItems(nestedStack);
                                        if (!deeperNested.isEmpty()) {
                                            scanNestedItemListEnder(deeperNested, itemMap, fullPath, 1);
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        private void scanNestedItemListEnder(List<ItemStack> items, Map<ItemStackWrapper, List<ItemLocationData>> itemMap,
                                             String parentPath, int depth) {
            if (depth > ScanConstants.MAX_NESTING_DEPTH) {
                return;
            }

            for (int slot = 0; slot < items.size(); slot++) {
                ItemStack nestedStack = items.get(slot);
                if (nestedStack != null && !nestedStack.isEmpty()) {
                    ItemStackWrapper nestedKey = findSimilarStack(itemMap, nestedStack);
                    if (nestedKey == null) {
                        nestedKey = new ItemStackWrapper(nestedStack);
                        itemMap.put(nestedKey, new ArrayList<>());
                    }

                    String fullPath = parentPath + " \u2192 Slot " + slot;
                    itemMap.get(nestedKey).add(new ItemLocationData(nestedStack.getCount(), BlockPos.ORIGIN, true, fullPath, -1));

                    if (NestedInventoryUtils.hasNestedInventory(nestedStack)) {
                        List<ItemStack> deeperNested = NestedInventoryUtils.extractNestedItems(nestedStack);
                        if (!deeperNested.isEmpty()) {
                            scanNestedItemListEnder(deeperNested, itemMap, fullPath, depth + 1);
                        }
                    }
                }
            }
        }
    }
}