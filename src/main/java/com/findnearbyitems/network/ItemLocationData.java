package com.findnearbyitems.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.ByteBufUtils;

public class ItemLocationData {
    private int count;
    private BlockPos pos;
    private boolean enderChest;
    private String nestedPath; // Path for items inside nested containers (e.g., "Slot 5 (Shulker Box)")

    public ItemLocationData() {
        this.count = 0;
        this.pos = BlockPos.ORIGIN;
        this.enderChest = false;
        this.nestedPath = "";
    }

    public ItemLocationData(int count, BlockPos pos) {
        this(count, pos, false, "");
    }

    public ItemLocationData(int count, BlockPos pos, boolean enderChest) {
        this(count, pos, enderChest, "");
    }

    public ItemLocationData(int count, BlockPos pos, boolean enderChest, String nestedPath) {
        this.count = count;
        this.pos = pos;
        this.enderChest = enderChest;
        this.nestedPath = nestedPath != null ? nestedPath : "";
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

    public String getNestedPath() {
        return nestedPath;
    }

    public boolean isNested() {
        return nestedPath != null && !nestedPath.isEmpty();
    }

    public void toBytes(ByteBuf buf) {
        buf.writeInt(count);
        buf.writeLong(pos.toLong());
        buf.writeBoolean(enderChest);
        ByteBufUtils.writeUTF8String(buf, nestedPath);
    }

    public void fromBytes(ByteBuf buf) {
        count = buf.readInt();
        pos = BlockPos.fromLong(buf.readLong());
        enderChest = buf.readBoolean();
        nestedPath = ByteBufUtils.readUTF8String(buf);
    }
}