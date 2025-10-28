package com.findnearbyitems.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.BlockPos;

public class ItemLocationData {
    private int count;
    private BlockPos pos;
    private boolean enderChest;

    public ItemLocationData() {
        this.count = 0;
        this.pos = BlockPos.ORIGIN;
        this.enderChest = false;
    }

    public ItemLocationData(int count, BlockPos pos) {
        this(count, pos, false);
    }

    public ItemLocationData(int count, BlockPos pos, boolean enderChest) {
        this.count = count;
        this.pos = pos;
        this.enderChest = enderChest;
    }

    public int getCount() {
        return count;
    }

    public BlockPos getPos() {
        return pos;
    }

    public boolean isEnderChest() {
        return enderChest;
    }

    public void toBytes(ByteBuf buf) {
        buf.writeInt(count);
        buf.writeLong(pos.toLong());
        buf.writeBoolean(enderChest);
    }

    public void fromBytes(ByteBuf buf) {
        count = buf.readInt();
        pos = BlockPos.fromLong(buf.readLong());
        enderChest = buf.readBoolean();
    }
}