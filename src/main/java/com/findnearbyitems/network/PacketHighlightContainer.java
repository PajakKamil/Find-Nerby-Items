package com.findnearbyitems.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

public class PacketHighlightContainer implements IMessage {
    private BlockPos pos;
    private String itemName;

    public PacketHighlightContainer() {
        this.pos = BlockPos.ORIGIN;
        this.itemName = "";
    }

    public PacketHighlightContainer(BlockPos pos, String itemName) {
        this.pos = pos;
        this.itemName = itemName;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        pos = BlockPos.fromLong(buf.readLong());
        itemName = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(pos.toLong());
        ByteBufUtils.writeUTF8String(buf, itemName);
    }

    public static class Handler implements IMessageHandler<PacketHighlightContainer, IMessage> {
        @Override
        public IMessage onMessage(PacketHighlightContainer message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> handlePacket(message, player));
            return null;
        }

        private void handlePacket(PacketHighlightContainer message, EntityPlayerMP player) {
            // Server doesn't need to do anything - highlighting is client-side only
            // Just send confirmation message to player
            player.sendMessage(new TextComponentString(
                "Highlighting container with " + message.itemName
            ));
        }
    }
}