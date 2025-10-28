package com.findnearbyitems.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.ByteBufUtils;

public class ItemLocationData {
    private int count;
    private BlockPos pos;
    private boolean enderChest;
    private String nestedPath; // Path for items inside nested containers (e.g., "Slot 5 (Shulker Box)")
    private int slot; // Slot number in the container (-1 if nested)

    public ItemLocationData() {
        this.count = 0;
        this.pos = BlockPos.ORIGIN;
        this.enderChest = false;
        this.nestedPath = "";
        this.slot = -1;
    }

    public ItemLocationData(int count, BlockPos pos) {
        this(count, pos, false, "", -1);
    }

    public ItemLocationData(int count, BlockPos pos, boolean enderChest) {
        this(count, pos, enderChest, "", -1);
    }

    public ItemLocationData(int count, BlockPos pos, boolean enderChest, String nestedPath) {
        this(count, pos, enderChest, nestedPath, -1);
    }

    public ItemLocationData(int count, BlockPos pos, boolean enderChest, String nestedPath, int slot) {
        this.count = count;
        this.pos = pos;
        this.enderChest = enderChest;
        this.nestedPath = nestedPath != null ? nestedPath : "";
        this.slot = slot;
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

    public int getSlot() {
        return slot;
    }

    public void toBytes(ByteBuf buf) {
        buf.writeInt(count);
        buf.writeLong(pos.toLong());
        buf.writeBoolean(enderChest);
        ByteBufUtils.writeUTF8String(buf, nestedPath);
        buf.writeInt(slot);
    }

    public void fromBytes(ByteBuf buf) {
        count = buf.readInt();
        pos = BlockPos.fromLong(buf.readLong());
        enderChest = buf.readBoolean();
        nestedPath = ByteBufUtils.readUTF8String(buf);
        slot = buf.readInt();
    }
}