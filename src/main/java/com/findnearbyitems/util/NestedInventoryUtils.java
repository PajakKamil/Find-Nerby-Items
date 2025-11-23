package com.findnearbyitems.util;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import java.util.*;

/**
 * Utility class for handling nested inventories (shulker boxes, backpacks, etc.)
 * Consolidates logic previously duplicated across multiple classes.
 */
public final class NestedInventoryUtils {

    private NestedInventoryUtils() {
        // Utility class - no instantiation
    }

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

    /**
     * Checks if an item contains a nested inventory (shulker box, backpack, etc.)
     *
     * @param stack The ItemStack to check
     * @return true if the item contains a nested inventory
     */
    public static boolean hasNestedInventory(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }

        // Prefer Forge capability first – many modded containers expose IItemHandler
        if (stack.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)) {
            return true;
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
        return nbt.hasKey("Items", Constants.NBT.TAG_LIST) || nbt.hasKey("Inventory", Constants.NBT.TAG_LIST);
    }

    /**
     * Extracts items from a nested inventory (shulker box, backpack, etc.)
     * Returns a list of ItemStacks (may contain nulls/empties)
     *
     * @param stack The ItemStack containing the nested inventory
     * @return List of items in the nested inventory (empty list if none found)
     */
    public static List<ItemStack> extractNestedItems(ItemStack stack) {
        List<ItemStack> items = new ArrayList<>();

        if (stack == null || stack.isEmpty()) {
            return items;
        }

        // Capability-first: many modded containers/backpacks expose an IItemHandler on the stack
        IItemHandler cap = stack.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        if (cap != null) {
            for (int i = 0; i < cap.getSlots(); i++) {
                ItemStack s = cap.getStackInSlot(i);
                items.add(s.isEmpty() ? ItemStack.EMPTY : s.copy());
            }
            return items;
        }

        // Fallback to common NBT patterns (vanilla shulker, classic Items/Inventory lists)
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
}
