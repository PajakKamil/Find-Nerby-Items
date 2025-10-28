package com.findnearbyitems.network;

import com.findnearbyitems.FindNearbyItems;
import com.findnearbyitems.config.ModConfig;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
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
                            scanInventory(inventory, pos, itemMap);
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
            for (int i = 0; i < inventory.getSizeInventory(); i++) {
                ItemStack stack = inventory.getStackInSlot(i);

                if (!stack.isEmpty()) {
                    ItemStackWrapper key = findSimilarStack(itemMap.keySet(), stack);

                    if (key == null) {
                        key = new ItemStackWrapper(stack);
                        itemMap.put(key, new ArrayList<>());
                    }

                    itemMap.get(key).add(new ItemLocationData(stack.getCount(), pos));
                }
            }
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
                    itemMap.get(key).add(new ItemLocationData(stack.getCount(), BlockPos.ORIGIN, true));
                }
            }
        }
    }
}