package com.findnearbyitems.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.common.network.ByteBufUtils;

public class ItemStackWrapper {
    private ItemStack stack;
    private int cachedHashCode;
    private boolean hashComputed;

    public ItemStackWrapper() {
        this.stack = ItemStack.EMPTY;
        this.hashComputed = false;
    }

    public ItemStackWrapper(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            this.stack = ItemStack.EMPTY;
        } else {
            this.stack = stack.copy();
            this.stack.setCount(1);
        }
        this.hashComputed = false;
    }

    public ItemStack getStack() {
        return stack.copy();
    }

    public boolean isSimilar(ItemStack other) {
        if (other == null || other.isEmpty()) {
            return stack.isEmpty();
        }
        if (stack.isEmpty()) {
            return false;
        }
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
        if (stack == null) {
            stack = ItemStack.EMPTY;
        }
        hashComputed = false; // Invalidate cache when reading new data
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
        // Cache the hash code since NBT hashCode is expensive
        if (!hashComputed) {
            int result = Item.getIdFromItem(stack.getItem());
            result = 31 * result + stack.getMetadata();
            NBTTagCompound nbt = stack.getTagCompound();
            if (nbt != null) {
                result = 31 * result + nbt.hashCode();
            }
            cachedHashCode = result;
            hashComputed = true;
        }
        return cachedHashCode;
    }
}