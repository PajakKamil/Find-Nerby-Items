package com.findnearbyitems.network;

import com.findnearbyitems.FindNearbyItems;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

public class PacketHandler {
    public static final SimpleNetworkWrapper INSTANCE = NetworkRegistry.INSTANCE.newSimpleChannel(FindNearbyItems.MODID);

    private static int packetId = 0;

    public static void init() {
        // Client to Server packets
        INSTANCE.registerMessage(PacketRequestScan.Handler.class, PacketRequestScan.class, packetId++, Side.SERVER);
        INSTANCE.registerMessage(PacketHighlightContainer.Handler.class, PacketHighlightContainer.class, packetId++, Side.SERVER);

        // Server to Client packets
        INSTANCE.registerMessage(PacketScanResult.Handler.class, PacketScanResult.class, packetId++, Side.CLIENT);
    }
}