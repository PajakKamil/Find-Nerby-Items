package com.findnearbyitems.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.common.network.ByteBufUtils;

public class ItemStackWrapper {
    private ItemStack stack;

    public ItemStackWrapper() {
        this.stack = ItemStack.EMPTY;
    }

    public ItemStackWrapper(ItemStack stack) {
        this.stack = stack.copy();
        this.stack.setCount(1);
    }

    public ItemStack getStack() {
        return stack.copy();
    }

    public boolean isSimilar(ItemStack other) {
        if (stack.getItem() != other.getItem()) {
            return false;
        }
        if (stack.getMetadata() != other.getMetadata()) {
            return false;
        }
        if (!ItemStack.areItemStackTagsEqual(stack, other)) {
            return false;
        }
        return true;
    }

    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeItemStack(buf, stack);
    }

    public void fromBytes(ByteBuf buf) {
        stack = ByteBufUtils.readItemStack(buf);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ItemStackWrapper that = (ItemStackWrapper) o;
        return isSimilar(that.stack);
    }

    @Override
    public int hashCode() {
        int result = Item.getIdFromItem(stack.getItem());
        result = 31 * result + stack.getMetadata();
        NBTTagCompound nbt = stack.getTagCompound();
        if (nbt != null) {
            result = 31 * result + nbt.hashCode();
        }
        return result;
    }
}