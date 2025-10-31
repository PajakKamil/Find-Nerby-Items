package com.findnearbyitems.util;

import net.minecraft.client.Minecraft;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Utility class for position-related operations, particularly for handling
 * double chest normalization and position-based sorting.
 */
public final class PositionUtils {

    private PositionUtils() {
        // Utility class - no instantiation
    }

    /**
     * Normalizes double chest positions so both halves map to the same position.
     * This prevents showing duplicate information or highlighting the same double chest twice.
     *
     * Algorithm:
     * - Checks if the block at the given position is a chest
     * - Looks at all four adjacent blocks (north, south, west, east)
     * - If an adjacent chest is found, returns the position with the lowest coordinate key
     * - This ensures both halves of a double chest always resolve to the same position
     *
     * @param pos The position to normalize
     * @param mc Minecraft instance (can be null, will use getMinecraft())
     * @return The normalized position (lowest coordinate if part of double chest)
     */
    public static BlockPos normalizeDoubleChestPosition(BlockPos pos, Minecraft mc) {
        if (mc == null) {
            mc = Minecraft.getMinecraft();
        }

        if (mc.world == null) {
            return pos;
        }

        TileEntity te = mc.world.getTileEntity(pos);
        if (!(te instanceof TileEntityChest)) {
            return pos;
        }

        // Check all four adjacent positions for another chest
        BlockPos[] adjacentPositions = {
            pos.north(),  // -Z
            pos.south(),  // +Z
            pos.west(),   // -X
            pos.east()    // +X
        };

        BlockPos minPos = pos;
        long minKey = getPositionKey(pos);

        for (BlockPos adjacentPos : adjacentPositions) {
            TileEntity adjacentTe = mc.world.getTileEntity(adjacentPos);
            if (adjacentTe instanceof TileEntityChest) {
                // Found adjacent chest - use consistent ordering
                long adjKey = getPositionKey(adjacentPos);
                if (adjKey < minKey) {
                    minPos = adjacentPos;
                    minKey = adjKey;
                }
            }
        }

        return minPos;
    }

    /**
     * Overload that uses the default Minecraft instance (client-side).
     *
     * @param pos The position to normalize
     * @return The normalized position
     */
    public static BlockPos normalizeDoubleChestPosition(BlockPos pos) {
        return normalizeDoubleChestPosition(pos, Minecraft.getMinecraft());
    }

    /**
     * Server-side overload that uses World directly (for packet handlers).
     *
     * @param pos The position to normalize
     * @param world The world instance
     * @return The normalized position
     */
    public static BlockPos normalizeDoubleChestPosition(BlockPos pos, World world) {
        if (world == null) {
            return pos;
        }

        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntityChest)) {
            return pos;
        }

        // Check all four adjacent positions for another chest
        BlockPos[] adjacentPositions = {
            pos.north(),  // -Z
            pos.south(),  // +Z
            pos.west(),   // -X
            pos.east()    // +X
        };

        BlockPos minPos = pos;
        long minKey = getPositionKey(pos);

        for (BlockPos adjacentPos : adjacentPositions) {
            TileEntity adjacentTe = world.getTileEntity(adjacentPos);
            if (adjacentTe instanceof TileEntityChest) {
                // Found adjacent chest - use consistent ordering
                long adjKey = getPositionKey(adjacentPos);
                if (adjKey < minKey) {
                    minPos = adjacentPos;
                    minKey = adjKey;
                }
            }
        }

        return minPos;
    }

    /**
     * Creates a unique sorting key for BlockPos to ensure consistent ordering.
     * Lower coordinate values get lower keys.
     *
     * Key format: [X (26 bits)][Z (26 bits)][Y (12 bits)]
     * Y is least significant since double chests are always on the same Y level.
     *
     * This allows for coordinates ranging from:
     * - X: -33,554,432 to 33,554,431 (26-bit signed)
     * - Z: -33,554,432 to 33,554,431 (26-bit signed)
     * - Y: -2,048 to 2,047 (12-bit signed)
     *
     * These ranges are more than sufficient for Minecraft worlds.
     *
     * @param pos The position to generate a key for
     * @return A long value that can be used for consistent sorting
     */
    public static long getPositionKey(BlockPos pos) {
        // Combine X, Y, Z into a single sortable long
        // Y is least significant since double chests are always on same Y level
        long x = (long)(pos.getX() & ScanConstants.POSITION_XZ_MASK);
        long z = (long)(pos.getZ() & ScanConstants.POSITION_XZ_MASK);
        long y = (long)(pos.getY() & ScanConstants.POSITION_Y_MASK);
        return (x << ScanConstants.POSITION_X_SHIFT) | (z << ScanConstants.POSITION_Z_SHIFT) | y;
    }

    /**
     * Compares two BlockPos positions using the position key algorithm.
     * Returns negative if pos1 < pos2, zero if equal, positive if pos1 > pos2.
     *
     * @param pos1 First position
     * @param pos2 Second position
     * @return Comparison result
     */
    public static int comparePositions(BlockPos pos1, BlockPos pos2) {
        long key1 = getPositionKey(pos1);
        long key2 = getPositionKey(pos2);
        return Long.compare(key1, key2);
    }

    /**
     * Checks if two positions represent the same double chest.
     * Both positions must be chests and adjacent to each other.
     *
     * @param pos1 First position
     * @param pos2 Second position
     * @param mc Minecraft instance
     * @return true if both positions are part of the same double chest
     */
    public static boolean isDoubleChest(BlockPos pos1, BlockPos pos2, Minecraft mc) {
        if (mc == null) {
            mc = Minecraft.getMinecraft();
        }

        if (mc.world == null) {
            return false;
        }

        // Check if both are chests
        TileEntity te1 = mc.world.getTileEntity(pos1);
        TileEntity te2 = mc.world.getTileEntity(pos2);

        if (!(te1 instanceof TileEntityChest) || !(te2 instanceof TileEntityChest)) {
            return false;
        }

        // Check if they're adjacent
        int dx = Math.abs(pos1.getX() - pos2.getX());
        int dy = Math.abs(pos1.getY() - pos2.getY());
        int dz = Math.abs(pos1.getZ() - pos2.getZ());

        // Adjacent means one block apart in X or Z, same Y level
        return dy == 0 && ((dx == 1 && dz == 0) || (dx == 0 && dz == 1));
    }

    /**
     * Overload that uses the default Minecraft instance.
     *
     * @param pos1 First position
     * @param pos2 Second position
     * @return true if both positions are part of the same double chest
     */
    public static boolean isDoubleChest(BlockPos pos1, BlockPos pos2) {
        return isDoubleChest(pos1, pos2, null);
    }
}