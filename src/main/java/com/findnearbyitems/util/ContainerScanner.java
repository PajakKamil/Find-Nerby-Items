package com.findnearbyitems.util;

import com.findnearbyitems.FindNearbyItems;
import com.findnearbyitems.config.ModConfig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.*;

public class ContainerScanner {

    public static class ItemLocation {
        public final ItemStack stack;
        public final BlockPos pos;
        public final IInventory inventory;
        public final int slot;

        public ItemLocation(ItemStack stack, BlockPos pos, IInventory inventory, int slot) {
            this.stack = stack;
            this.pos = pos;
            this.inventory = inventory;
            this.slot = slot;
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

        // Scan all blocks in range
        for (int x = -range; x <= range; x++) {
            for (int y = -range; y <= range; y++) {
                for (int z = -range; z <= range; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    blocksScanned++;
                    TileEntity te = world.getTileEntity(pos);

                    if (te != null) {
                        FindNearbyItems.logger.debug("Found TileEntity at " + pos + ": " + te.getClass().getName());
                    }

                    if (te instanceof IInventory) {
                        IInventory inventory = (IInventory) te;
                        containersFound++;
                        if (ModConfig.debugMode) {
                            FindNearbyItems.logger.info("Found container at " + pos + ": " + te.getClass().getSimpleName() + " with " + inventory.getSizeInventory() + " slots");
                        }
                        scanInventory(inventory, pos, itemMap);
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

            itemMap.get(key).add(new ItemLocation(stack.copy(), pos, inventory, i));
        }

        if (ModConfig.debugMode) {
            if (itemsInContainer > 0) {
                FindNearbyItems.logger.info("  Found " + itemsInContainer + " items in this container");
            } else {
                FindNearbyItems.logger.info("  Container appears empty (items: " + itemsInContainer + ", empty slots: " + emptySlots + ", null stacks: " + nullStacks + ")");
            }
        }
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