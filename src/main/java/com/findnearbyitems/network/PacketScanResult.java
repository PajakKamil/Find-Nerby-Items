package com.findnearbyitems.network;

import com.findnearbyitems.client.gui.GuiContainerFinder;
import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

import java.util.*;

public class PacketScanResult implements IMessage {
    private Map<ItemStackWrapper, List<ItemLocationData>> itemData;

    public PacketScanResult() {
        this.itemData = new HashMap<>();
    }

    public PacketScanResult(Map<ItemStackWrapper, List<ItemLocationData>> itemData) {
        this.itemData = itemData;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        itemData = new HashMap<>();

        int numItems = buf.readInt();
        for (int i = 0; i < numItems; i++) {
            ItemStackWrapper wrapper = new ItemStackWrapper();
            wrapper.fromBytes(buf);

            int numLocations = buf.readInt();
            List<ItemLocationData> locations = new ArrayList<>();
            for (int j = 0; j < numLocations; j++) {
                ItemLocationData location = new ItemLocationData();
                location.fromBytes(buf);
                locations.add(location);
            }

            itemData.put(wrapper, locations);
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(itemData.size());

        for (Map.Entry<ItemStackWrapper, List<ItemLocationData>> entry : itemData.entrySet()) {
            entry.getKey().toBytes(buf);

            buf.writeInt(entry.getValue().size());
            for (ItemLocationData location : entry.getValue()) {
                location.toBytes(buf);
            }
        }
    }

    public static class Handler implements IMessageHandler<PacketScanResult, IMessage> {
        @Override
        public IMessage onMessage(PacketScanResult message, MessageContext ctx) {
            Minecraft.getMinecraft().addScheduledTask(() -> handlePacket(message));
            return null;
        }

        private void handlePacket(PacketScanResult message) {
            // Convert network data to GUI-usable format (preserve ItemLocationData for counts)
            Map<ItemStack, List<ItemLocationData>> itemMap = new HashMap<>();

            for (Map.Entry<ItemStackWrapper, List<ItemLocationData>> entry : message.itemData.entrySet()) {
                ItemStack stack = entry.getKey().getStack();
                itemMap.put(stack, entry.getValue());
            }

            // Update the GUI if it's open
            if (Minecraft.getMinecraft().currentScreen instanceof GuiContainerFinder) {
                ((GuiContainerFinder) Minecraft.getMinecraft().currentScreen).receiveScanResults(itemMap);
            }
        }
    }
}