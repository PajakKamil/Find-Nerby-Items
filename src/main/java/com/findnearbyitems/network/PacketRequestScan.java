package com.findnearbyitems.network;

import com.findnearbyitems.FindNearbyItems;
import com.findnearbyitems.config.ModConfig;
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
            World world = player.world;
            BlockPos playerPos = player.getPosition();
            int range = ModConfig.searchRange;

            if (ModConfig.debugMode) {
                FindNearbyItems.logger.info("Server: Received scan request from player " + player.getName());
                FindNearbyItems.logger.info("Server: Scanning at " + playerPos + " with range " + range);
            }

            Map<ItemStackWrapper, List<ItemLocationData>> itemMap = new HashMap<>();

            // Scan all blocks in range
            for (int x = -range; x <= range; x++) {
                for (int y = -range; y <= range; y++) {
                    for (int z = -range; z <= range; z++) {
                        BlockPos pos = playerPos.add(x, y, z);
                        TileEntity te = world.getTileEntity(pos);

                        if (te instanceof IInventory) {
                            IInventory inventory = (IInventory) te;
                            // Pass world to scanInventory for double chest detection
                            scanInventoryWithWorld(inventory, pos, itemMap, world);
                        } else if (te != null && te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)) {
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
                    ItemStackWrapper key = findSimilarStack(itemMap.keySet(), stack);

                    if (key == null) {
                        key = new ItemStackWrapper(stack);
                        itemMap.put(key, new ArrayList<>());
                    }

                    itemMap.get(key).add(new ItemLocationData(stack.getCount(), pos, false, "", i));

                    // Check for nested inventories (shulker boxes, etc.)
                    if (hasNestedInventory(stack)) {
                        List<ItemStack> nestedItems = extractNestedItems(stack);
                        if (!nestedItems.isEmpty()) {
                            String nestedPath = "Slot " + i + " (" + stack.getDisplayName() + ")";

                            for (int slot = 0; slot < nestedItems.size(); slot++) {
                                ItemStack nestedStack = nestedItems.get(slot);
                                if (nestedStack != null && !nestedStack.isEmpty()) {
                                    ItemStackWrapper nestedKey = findSimilarStack(itemMap.keySet(), nestedStack);
                                    if (nestedKey == null) {
                                        nestedKey = new ItemStackWrapper(nestedStack);
                                        itemMap.put(nestedKey, new ArrayList<>());
                                    }

                                    String fullPath = nestedPath + " \u2192 Slot " + slot;
                                    itemMap.get(nestedKey).add(new ItemLocationData(nestedStack.getCount(), pos, false, fullPath, -1));

                                    // Recursively check for further nesting
                                    if (hasNestedInventory(nestedStack)) {
                                        List<ItemStack> deeperNested = extractNestedItems(nestedStack);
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
            // Prevent infinite recursion (max 5 levels of nesting)
            if (depth > 5) {
                return;
            }

            // For double chests, normalize position and adjust slot numbers
            BlockPos normalizedPos = pos;
            int slotOffset = 0;

            if (world != null && parentPath.isEmpty()) { // Only for direct containers, not nested
                TileEntity te = world.getTileEntity(pos);
                if (te instanceof net.minecraft.tileentity.TileEntityChest) {
                    normalizedPos = normalizeDoubleChestPosition(world, pos);
                    // If normalized position is different, this is the "second half"
                    if (!normalizedPos.equals(pos)) {
                        slotOffset = 27; // Offset for second half of double chest
                    }
                }
            }

            for (int i = 0; i < inventory.getSizeInventory(); i++) {
                ItemStack stack = inventory.getStackInSlot(i);

                if (!stack.isEmpty()) {
                    ItemStackWrapper key = findSimilarStack(itemMap.keySet(), stack);

                    if (key == null) {
                        key = new ItemStackWrapper(stack);
                        itemMap.put(key, new ArrayList<>());
                    }

                    // For direct items, pass the slot number (adjusted for double chest); for nested, pass -1
                    int slotNum = parentPath.isEmpty() ? (i + slotOffset) : -1;
                    itemMap.get(key).add(new ItemLocationData(stack.getCount(), normalizedPos, false, parentPath, slotNum));

                    // Check for nested inventories
                    if (hasNestedInventory(stack)) {
                        List<ItemStack> nestedItems = extractNestedItems(stack);
                        if (!nestedItems.isEmpty()) {
                            String nestedPath = parentPath.isEmpty()
                                ? "Slot " + i + " (" + stack.getDisplayName() + ")"
                                : parentPath + " \u2192 Slot " + i + " (" + stack.getDisplayName() + ")";

                            for (int slot = 0; slot < nestedItems.size(); slot++) {
                                ItemStack nestedStack = nestedItems.get(slot);
                                if (nestedStack != null && !nestedStack.isEmpty()) {
                                    ItemStackWrapper nestedKey = findSimilarStack(itemMap.keySet(), nestedStack);
                                    if (nestedKey == null) {
                                        nestedKey = new ItemStackWrapper(nestedStack);
                                        itemMap.put(nestedKey, new ArrayList<>());
                                    }

                                    String fullPath = nestedPath + " \u2192 Slot " + slot;
                                    itemMap.get(nestedKey).add(new ItemLocationData(nestedStack.getCount(), normalizedPos, false, fullPath, -1));

                                    // Recursively check for further nesting
                                    if (hasNestedInventory(nestedStack)) {
                                        List<ItemStack> deeperNested = extractNestedItems(nestedStack);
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
            if (depth > 5) {
                return;
            }

            for (int slot = 0; slot < items.size(); slot++) {
                ItemStack nestedStack = items.get(slot);
                if (nestedStack != null && !nestedStack.isEmpty()) {
                    ItemStackWrapper nestedKey = findSimilarStack(itemMap.keySet(), nestedStack);
                    if (nestedKey == null) {
                        nestedKey = new ItemStackWrapper(nestedStack);
                        itemMap.put(nestedKey, new ArrayList<>());
                    }

                    String fullPath = parentPath + " \u2192 Slot " + slot;
                    itemMap.get(nestedKey).add(new ItemLocationData(nestedStack.getCount(), pos, false, fullPath, -1));

                    if (hasNestedInventory(nestedStack)) {
                        List<ItemStack> deeperNested = extractNestedItems(nestedStack);
                        if (!deeperNested.isEmpty()) {
                            scanNestedItemList(deeperNested, pos, itemMap, fullPath, depth + 1);
                        }
                    }
                }
            }
        }

        private boolean hasNestedInventory(ItemStack stack) {
            if (stack == null || stack.isEmpty()) {
                return false;
            }

            // Check for shulker boxes
            Block block = Block.getBlockFromItem(stack.getItem());
            if (block == Blocks.WHITE_SHULKER_BOX || block == Blocks.ORANGE_SHULKER_BOX ||
                block == Blocks.MAGENTA_SHULKER_BOX || block == Blocks.LIGHT_BLUE_SHULKER_BOX ||
                block == Blocks.YELLOW_SHULKER_BOX || block == Blocks.LIME_SHULKER_BOX ||
                block == Blocks.PINK_SHULKER_BOX || block == Blocks.GRAY_SHULKER_BOX ||
                block == Blocks.SILVER_SHULKER_BOX || block == Blocks.CYAN_SHULKER_BOX ||
                block == Blocks.PURPLE_SHULKER_BOX || block == Blocks.BLUE_SHULKER_BOX ||
                block == Blocks.BROWN_SHULKER_BOX || block == Blocks.GREEN_SHULKER_BOX ||
                block == Blocks.RED_SHULKER_BOX || block == Blocks.BLACK_SHULKER_BOX) {
                return true;
            }

            if (!stack.hasTagCompound()) {
                return false;
            }

            NBTTagCompound nbt = stack.getTagCompound();

            // Check for BlockEntityTag
            if (nbt.hasKey("BlockEntityTag", Constants.NBT.TAG_COMPOUND)) {
                NBTTagCompound blockTag = nbt.getCompoundTag("BlockEntityTag");
                if (blockTag.hasKey("Items", Constants.NBT.TAG_LIST)) {
                    return true;
                }
            }

            // Check for common backpack patterns
            if (nbt.hasKey("Items", Constants.NBT.TAG_LIST) || nbt.hasKey("Inventory", Constants.NBT.TAG_LIST)) {
                return true;
            }

            return false;
        }

        private List<ItemStack> extractNestedItems(ItemStack stack) {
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
            // Try direct Items tag
            else if (nbt.hasKey("Items", Constants.NBT.TAG_LIST)) {
                itemList = nbt.getTagList("Items", Constants.NBT.TAG_LIST);
            }
            // Try Inventory tag
            else if (nbt.hasKey("Inventory", Constants.NBT.TAG_LIST)) {
                itemList = nbt.getTagList("Inventory", Constants.NBT.TAG_LIST);
            }

            if (itemList != null) {
                int maxSlot = 0;
                Map<Integer, ItemStack> slottedItems = new HashMap<>();

                for (int i = 0; i < itemList.tagCount(); i++) {
                    NBTTagCompound itemTag = itemList.getCompoundTagAt(i);
                    ItemStack itemStack = new ItemStack(itemTag);

                    if (!itemStack.isEmpty()) {
                        int slot = itemTag.getByte("Slot") & 255;
                        slottedItems.put(slot, itemStack);
                        maxSlot = Math.max(maxSlot, slot);
                    }
                }

                for (int i = 0; i <= maxSlot; i++) {
                    items.add(slottedItems.getOrDefault(i, ItemStack.EMPTY));
                }
            }

            return items;
        }

        private ItemStackWrapper findSimilarStack(Set<ItemStackWrapper> stacks, ItemStack target) {
            for (ItemStackWrapper wrapper : stacks) {
                if (wrapper.isSimilar(target)) {
                    return wrapper;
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
                    ItemStackWrapper key = findSimilarStack(itemMap.keySet(), stack);
                    if (key == null) {
                        key = new ItemStackWrapper(stack);
                        itemMap.put(key, new ArrayList<>());
                    }
                    // Use a sentinel position (ORIGIN) and flag as Ender Chest; GUI will handle specially
                    itemMap.get(key).add(new ItemLocationData(stack.getCount(), BlockPos.ORIGIN, true, "", i));

                    // Also scan nested inventories in Ender Chest
                    if (hasNestedInventory(stack)) {
                        List<ItemStack> nestedItems = extractNestedItems(stack);
                        if (!nestedItems.isEmpty()) {
                            String nestedPath = "Ender Chest Slot " + i + " (" + stack.getDisplayName() + ")";

                            for (int slot = 0; slot < nestedItems.size(); slot++) {
                                ItemStack nestedStack = nestedItems.get(slot);
                                if (nestedStack != null && !nestedStack.isEmpty()) {
                                    ItemStackWrapper nestedKey = findSimilarStack(itemMap.keySet(), nestedStack);
                                    if (nestedKey == null) {
                                        nestedKey = new ItemStackWrapper(nestedStack);
                                        itemMap.put(nestedKey, new ArrayList<>());
                                    }

                                    String fullPath = nestedPath + " \u2192 Slot " + slot;
                                    itemMap.get(nestedKey).add(new ItemLocationData(nestedStack.getCount(), BlockPos.ORIGIN, true, fullPath, -1));

                                    // Recursively check for further nesting
                                    if (hasNestedInventory(nestedStack)) {
                                        List<ItemStack> deeperNested = extractNestedItems(nestedStack);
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
            if (depth > 5) {
                return;
            }

            for (int slot = 0; slot < items.size(); slot++) {
                ItemStack nestedStack = items.get(slot);
                if (nestedStack != null && !nestedStack.isEmpty()) {
                    ItemStackWrapper nestedKey = findSimilarStack(itemMap.keySet(), nestedStack);
                    if (nestedKey == null) {
                        nestedKey = new ItemStackWrapper(nestedStack);
                        itemMap.put(nestedKey, new ArrayList<>());
                    }

                    String fullPath = parentPath + " \u2192 Slot " + slot;
                    itemMap.get(nestedKey).add(new ItemLocationData(nestedStack.getCount(), BlockPos.ORIGIN, true, fullPath, -1));

                    if (hasNestedInventory(nestedStack)) {
                        List<ItemStack> deeperNested = extractNestedItems(nestedStack);
                        if (!deeperNested.isEmpty()) {
                            scanNestedItemListEnder(deeperNested, itemMap, fullPath, depth + 1);
                        }
                    }
                }
            }
        }

        /**
         * Normalizes double chest positions so both halves map to the same position
         */
        private BlockPos normalizeDoubleChestPosition(World world, BlockPos pos) {
            TileEntity te = world.getTileEntity(pos);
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
                TileEntity adjacentTe = world.getTileEntity(adjacentPos);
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
        private long getPositionKey(BlockPos pos) {
            long x = (long)(pos.getX() & 0x3FFFFFF);
            long z = (long)(pos.getZ() & 0x3FFFFFF);
            long y = (long)(pos.getY() & 0xFFF);
            return (x << 38) | (z << 12) | y;
        }
    }
}