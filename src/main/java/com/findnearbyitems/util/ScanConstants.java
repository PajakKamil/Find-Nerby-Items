package com.findnearbyitems.util;

/**
 * Constants used throughout the mod for scanning, rendering, and other operations.
 * Consolidates magic numbers previously scattered across multiple classes.
 */
public final class ScanConstants {

    private ScanConstants() {
        // Utility class - no instantiation
    }

    // ===== Scanning Constants =====

    /**
     * Maximum depth for recursive nested inventory scanning (shulker box in shulker box, etc.)
     * Prevents infinite recursion and stack overflow.
     */
    public static final int MAX_NESTING_DEPTH = 5;

    /**
     * Slot offset for the second half of a double chest.
     * Double chests have 54 slots total: 0-26 for first half, 27-53 for second half.
     */
    public static final int DOUBLE_CHEST_SECOND_HALF_OFFSET = 27;

    // ===== Position Key Bit Masks and Shifts =====
    // Used in PositionUtils for creating unique sorting keys from BlockPos

    /**
     * Bit mask for X and Z coordinates (26 bits each).
     * Supports coordinates from -33,554,432 to 33,554,431.
     */
    public static final int POSITION_XZ_MASK = 0x3FFFFFF;

    /**
     * Bit mask for Y coordinate (12 bits).
     * Supports coordinates from -2,048 to 2,047.
     */
    public static final int POSITION_Y_MASK = 0xFFF;

    /**
     * Bit shift for X coordinate in position key (most significant).
     */
    public static final int POSITION_X_SHIFT = 38;

    /**
     * Bit shift for Z coordinate in position key (middle).
     */
    public static final int POSITION_Z_SHIFT = 12;

    // ===== Debug Logging Constants =====

    /**
     * Cooldown period for debug logging in slot highlighting (milliseconds).
     * Prevents log spam from high-frequency rendering events.
     */
    public static final long SLOT_HIGHLIGHT_DEBUG_LOG_COOLDOWN_MS = 2000;

    /**
     * Cooldown period for debug logging in tooltip rendering (milliseconds).
     */
    public static final long TOOLTIP_DEBUG_LOG_COOLDOWN_MS = 1000;

    // ===== GUI Constants =====

    /**
     * Cache time-to-live for slot mapping cache in GuiContainerSlotHighlight (milliseconds).
     * Balance between performance (longer cache) and accuracy (shorter cache).
     */
    public static final long SLOT_MAPPING_CACHE_TTL_MS = 500;

    /**
     * Maximum age for container position lookups in GuiContainerSlotHighlight (milliseconds).
     * If player looked at a container within this time, the cached position is used.
     */
    public static final long CONTAINER_POSITION_CACHE_TTL_MS = 500;

    // ===== Network Constants =====

    /**
     * Maximum number of containers to show in tooltip before truncating to "and X more".
     */
    public static final int TOOLTIP_MAX_CONTAINERS = 3;

    /**
     * Maximum number of nested item locations to show in tooltip before truncating.
     */
    public static final int TOOLTIP_MAX_NESTED_LOCATIONS = 5;

    /**
     * Maximum number of containers to detail in chat messages.
     */
    public static final int CHAT_MAX_CONTAINER_DETAILS = 5;

    /**
     * Maximum number of slot details to show per container before summarizing.
     */
    public static final int CHAT_MAX_SLOT_DETAILS = 3;
}
