package com.findnearbyitems.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.BlockPos;

public class ItemLocationData {
    private int count;
    private BlockPos pos;

    public ItemLocationData() {
        this.count = 0;
        this.pos = BlockPos.ORIGIN;
    }

    public ItemLocationData(int count, BlockPos pos) {
        this.count = count;
        this.pos = pos;
    }

    public int getCount() {
        return count;
    }

    public BlockPos getPos() {
        return pos;
    }

    public void toBytes(ByteBuf buf) {
        buf.writeInt(count);
        buf.writeLong(pos.toLong());
    }

    public void fromBytes(ByteBuf buf) {
        count = buf.readInt();
        pos = BlockPos.fromLong(buf.readLong());
    }
}