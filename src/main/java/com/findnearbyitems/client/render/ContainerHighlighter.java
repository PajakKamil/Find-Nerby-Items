package com.findnearbyitems.client.render;

import com.findnearbyitems.config.ModConfig;
import com.findnearbyitems.util.PositionUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;

import java.util.*;

@Mod.EventBusSubscriber(Side.CLIENT)
public class ContainerHighlighter {
    private static class HighlightInfo {
        long expireTime;
        final List<String> itemNames;
        final Map<String, Set<Integer>> itemSlots; // Map of item name -> set of slot numbers
        final Map<String, Integer> itemCounts; // Map of item name -> total count
        boolean frozen; // Whether the timer is frozen (container is open)
        long frozenTimeLeft; // Time remaining when frozen (in milliseconds)

        HighlightInfo(long expireTime, String itemName, Set<Integer> slots, int itemCount) {
            this.expireTime = expireTime;
            this.itemNames = new ArrayList<>();
            this.itemNames.add(itemName);
            this.itemSlots = new HashMap<>();
            this.itemSlots.put(itemName, new HashSet<>(slots));
            this.itemCounts = new HashMap<>();
            this.itemCounts.put(itemName, itemCount);
            this.frozen = false;
            this.frozenTimeLeft = 0;
        }

        void addItem(String itemName, Set<Integer> slots, int itemCount) {
            if (!itemNames.contains(itemName)) {
                itemNames.add(itemName);
            }
            if (itemSlots.containsKey(itemName)) {
                itemSlots.get(itemName).addAll(slots);
                itemCounts.put(itemName, itemCounts.getOrDefault(itemName, 0) + itemCount);
            } else {
                itemSlots.put(itemName, new HashSet<>(slots));
                itemCounts.put(itemName, itemCount);
            }
        }
    }

    private static final Map<BlockPos, HighlightInfo> highlightedContainers = new HashMap<>();

    /**
     * Get highlight color from config as float array [R, G, B, A] in range 0.0-1.0
     */
    private static float[] getHighlightColor() {
        return new float[] {
            ModConfig.highlightColorR / 255.0f,
            ModConfig.highlightColorG / 255.0f,
            ModConfig.highlightColorB / 255.0f,
            ModConfig.highlightColorAlpha / 255.0f
        };
    }

    public static void highlightContainer(BlockPos pos, String itemName) {
        highlightContainer(pos, itemName, new HashSet<>(), 0);
    }

    public static void highlightContainer(BlockPos pos, String itemName, Set<Integer> slots) {
        highlightContainer(pos, itemName, slots, 0);
    }

    public static void highlightContainer(BlockPos pos, String itemName, Set<Integer> slots, int itemCount) {
        long expireTime = System.currentTimeMillis() + (ModConfig.highlightDuration * 1000L);

        // Highlight only the exact position provided (do not auto-extend to adjacent chests)
        if (highlightedContainers.containsKey(pos)) {
            // Merge item names and reset the timer by creating a new entry with updated expire time
            HighlightInfo existing = highlightedContainers.get(pos);
            String firstName = existing.itemNames.get(0);
            HighlightInfo updated = new HighlightInfo(expireTime, firstName,
                existing.itemSlots.getOrDefault(firstName, new HashSet<>()),
                existing.itemCounts.getOrDefault(firstName, 0));
            // Preserve all previously highlighted item names
            for (int i = 1; i < existing.itemNames.size(); i++) {
                String name = existing.itemNames.get(i);
                updated.addItem(name, existing.itemSlots.getOrDefault(name, new HashSet<>()),
                    existing.itemCounts.getOrDefault(name, 0));
            }
            // Ensure the new item name is included as well
            updated.addItem(itemName, slots, itemCount);
            highlightedContainers.put(pos, updated);
        } else {
            highlightedContainers.put(pos, new HighlightInfo(expireTime, itemName, slots, itemCount));
        }
    }

    /**
     * Freezes the highlight timer for a container (when GUI is opened)
     */
    public static void freezeTimer(BlockPos pos) {
        HighlightInfo info = highlightedContainers.get(pos);
        if (info != null && !info.frozen) {
            long currentTime = System.currentTimeMillis();
            info.frozenTimeLeft = info.expireTime - currentTime;
            info.frozen = true;
        }
    }

    /**
     * Freezes all highlight timers (when any container is opened)
     */
    public static void freezeAllTimers() {
        long currentTime = System.currentTimeMillis();
        for (HighlightInfo info : highlightedContainers.values()) {
            if (!info.frozen) {
                info.frozenTimeLeft = info.expireTime - currentTime;
                info.frozen = true;
            }
        }
    }

    /**
     * Unfreezes the highlight timer and extends it (when GUI is closed)
     * If less than 3s left, extends by 3s. Otherwise extends by 1s.
     */
    public static void unfreezeTimer(BlockPos pos) {
        HighlightInfo info = highlightedContainers.get(pos);
        if (info != null && info.frozen) {
            long extension;
            if (info.frozenTimeLeft < 3000) {
                extension = 3000; // 3 seconds
            } else {
                extension = info.frozenTimeLeft + 1000; // Add 1 second to remaining time
            }
            info.expireTime = System.currentTimeMillis() + extension;
            info.frozen = false;
        }
    }

    /**
     * Unfreezes all highlight timers and extends them (when any container is closed)
     * If less than 3s left, extends by 3s. Otherwise extends by 1s.
     */
    public static void unfreezeAllTimers() {
        long currentTime = System.currentTimeMillis();
        for (HighlightInfo info : highlightedContainers.values()) {
            if (info.frozen) {
                long extension;
                if (info.frozenTimeLeft < 3000) {
                    extension = 3000; // 3 seconds
                } else {
                    extension = info.frozenTimeLeft + 1000; // Add 1 second to remaining time
                }
                info.expireTime = currentTime + extension;
                info.frozen = false;
            }
        }
    }

    /**
     * Gets the highlighted slots for a specific container position
     * Returns a map of item name -> set of slot indices
     */
    public static Map<String, Set<Integer>> getHighlightedSlots(BlockPos pos) {
        HighlightInfo info = highlightedContainers.get(pos);
        if (info != null) {
            return new HashMap<>(info.itemSlots);
        }
        return new HashMap<>();
    }

    /**
     * Checks if a container at the given position is currently highlighted
     */
    public static boolean isHighlighted(BlockPos pos) {
        return highlightedContainers.containsKey(pos);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            long currentTime = System.currentTimeMillis();
            // Only remove highlights that are expired AND not frozen
            highlightedContainers.entrySet().removeIf(entry ->
                !entry.getValue().frozen && entry.getValue().expireTime < currentTime);
        }
    }

    /**
     * Calculates smart Y offset for container labels to prevent overlapping.
     * Containers within 2 blocks horizontally will have their labels stacked vertically.
     *
     * @param pos The position of the container whose label offset is being calculated
     * @param allContainers All currently highlighted containers
     * @return The Y offset to add to the base label position (y + 1.3)
     */
    private static double calculateLabelYOffset(BlockPos pos, Map<BlockPos, HighlightInfo> allContainers) {
        final double STACK_DISTANCE = 2.0; // Horizontal distance threshold for stacking
        final double STACK_HEIGHT = 0.4;   // Vertical spacing between stacked labels

        int stackLevel = 0;

        // Check all other highlighted containers
        for (BlockPos otherPos : allContainers.keySet()) {
            if (otherPos.equals(pos)) {
                continue; // Skip self
            }

            // Calculate horizontal distance (ignore Y difference)
            double dx = pos.getX() - otherPos.getX();
            double dz = pos.getZ() - otherPos.getZ();
            double horizontalDistance = Math.sqrt(dx * dx + dz * dz);

            // Check if containers are close enough to require stacking
            if (horizontalDistance < STACK_DISTANCE) {
                // Check if Y levels are similar (within 2 blocks vertically)
                int dy = Math.abs(pos.getY() - otherPos.getY());
                if (dy <= 2) {
                    // Use consistent ordering to determine which label goes on top
                    // Container with "higher" position key renders above
                    if (PositionUtils.comparePositions(pos, otherPos) > 0) {
                        stackLevel++;
                    }
                }
            }
        }

        return stackLevel * STACK_HEIGHT;
    }

    @SubscribeEvent
    public static void onRenderWorld(RenderWorldLastEvent event) {
        if (highlightedContainers.isEmpty()) {
            return;
        }

        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;

        if (player == null) {
            return;
        }

        double playerX = player.lastTickPosX + (player.posX - player.lastTickPosX) * event.getPartialTicks();
        double playerY = player.lastTickPosY + (player.posY - player.lastTickPosY) * event.getPartialTicks();
        double playerZ = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * event.getPartialTicks();

        ICamera camera = new Frustum();
        camera.setPosition(playerX, playerY, playerZ);

        GlStateManager.pushMatrix();
        GlStateManager.translate(-playerX, -playerY, -playerZ);

        GlStateManager.disableTexture2D();
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        GlStateManager.disableLighting();

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();

        long currentTime = System.currentTimeMillis();
        float[] highlightColor = getHighlightColor();

        for (Map.Entry<BlockPos, HighlightInfo> entry : highlightedContainers.entrySet()) {
            BlockPos pos = entry.getKey();
            HighlightInfo info = entry.getValue();

            // Calculate alpha based on remaining time (use frozen time if frozen)
            float timeLeft;
            if (info.frozen) {
                timeLeft = info.frozenTimeLeft / 1000.0f;
            } else {
                timeLeft = (info.expireTime - currentTime) / 1000.0f;
            }
            float alpha = Math.min(1.0f, timeLeft / 2.0f) * highlightColor[3];

            if (alpha <= 0) {
                continue;
            }

            AxisAlignedBB box = new AxisAlignedBB(
                pos.getX(), pos.getY(), pos.getZ(),
                pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1
            ).grow(0.002);

            // Frustum culling: skip boxes not in view
            if (!camera.isBoundingBoxInFrustum(box)) {
                continue;
            }

            // Draw filled box
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            drawFilledBox(buffer, box, highlightColor[0], highlightColor[1], highlightColor[2], alpha * 0.3f);
            tessellator.draw();

            // Draw outline
            GlStateManager.glLineWidth(2.0f);
            buffer.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
            drawOutline(buffer, box, highlightColor[0], highlightColor[1], highlightColor[2], alpha);
            tessellator.draw();
        }

        // Render text labels for items
        GlStateManager.enableTexture2D();
        GlStateManager.disableDepth(); // Disable depth testing so labels are always visible
        GlStateManager.depthMask(false);

        for (Map.Entry<BlockPos, HighlightInfo> entry : highlightedContainers.entrySet()) {
            BlockPos pos = entry.getKey();
            HighlightInfo info = entry.getValue();

            // Calculate alpha based on remaining time (use frozen time if frozen)
            float timeLeft;
            if (info.frozen) {
                timeLeft = info.frozenTimeLeft / 1000.0f;
            } else {
                timeLeft = (info.expireTime - currentTime) / 1000.0f;
            }
            float alpha = Math.min(1.0f, timeLeft / 2.0f);

            if (alpha <= 0) {
                continue;
            }

            // Render item names above the container with smart stacking
            double textX = pos.getX() + 0.5;
            double stackOffset = calculateLabelYOffset(pos, highlightedContainers);
            double textY = pos.getY() + 1.3 + stackOffset;
            double textZ = pos.getZ() + 0.5;

            // Frustum culling for labels as well (small box around text position)
            AxisAlignedBB labelBox = new AxisAlignedBB(textX - 0.5, textY - 0.5, textZ - 0.5, textX + 0.5, textY + 0.5, textZ + 0.5);
            if (!camera.isBoundingBoxInFrustum(labelBox)) {
                continue;
            }

            GlStateManager.pushMatrix();
            GlStateManager.translate(textX, textY, textZ);
            GlStateManager.glNormal3f(0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(-mc.getRenderManager().playerViewY, 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(mc.getRenderManager().playerViewX, 1.0F, 0.0F, 0.0F);
            GlStateManager.scale(-0.025F, -0.025F, 0.025F);

            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);

            int yOffset = 0;
            for (String itemName : info.itemNames) {
                // Get the count for this item and create display string
                int count = info.itemCounts.getOrDefault(itemName, 0);
                String displayText = count > 0 ? itemName + " x" + count : itemName;
                int textWidth = mc.fontRenderer.getStringWidth(displayText);

                // Draw background
                GlStateManager.disableTexture2D();
                buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
                buffer.pos(-textWidth / 2.0 - 1, yOffset - 1, 0).color(0.0f, 0.0f, 0.0f, 0.6f * alpha).endVertex();
                buffer.pos(-textWidth / 2.0 - 1, yOffset + 9, 0).color(0.0f, 0.0f, 0.0f, 0.6f * alpha).endVertex();
                buffer.pos(textWidth / 2.0 + 1, yOffset + 9, 0).color(0.0f, 0.0f, 0.0f, 0.6f * alpha).endVertex();
                buffer.pos(textWidth / 2.0 + 1, yOffset - 1, 0).color(0.0f, 0.0f, 0.0f, 0.6f * alpha).endVertex();
                tessellator.draw();
                GlStateManager.enableTexture2D();

                // Draw text with white base color to preserve item rarity colors
                // (color codes in displayText will override the RGB while keeping alpha)
                int color = (int)(255 * alpha) << 24 | 0xFFFFFF;
                mc.fontRenderer.drawString(displayText, -textWidth / 2, yOffset, color);

                yOffset += 10;
            }

            GlStateManager.enableLighting();
            GlStateManager.disableBlend();
            GlStateManager.popMatrix();
        }

        GlStateManager.depthMask(true);
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.enableDepth();
        GlStateManager.enableTexture2D();

        GlStateManager.popMatrix();
    }

    private static void drawFilledBox(BufferBuilder buffer, AxisAlignedBB box, float r, float g, float b, float a) {
        // Bottom
        buffer.pos(box.minX, box.minY, box.minZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.minY, box.minZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.minY, box.maxZ).color(r, g, b, a).endVertex();
        buffer.pos(box.minX, box.minY, box.maxZ).color(r, g, b, a).endVertex();

        // Top
        buffer.pos(box.minX, box.maxY, box.minZ).color(r, g, b, a).endVertex();
        buffer.pos(box.minX, box.maxY, box.maxZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.maxY, box.maxZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.maxY, box.minZ).color(r, g, b, a).endVertex();

        // North
        buffer.pos(box.minX, box.minY, box.minZ).color(r, g, b, a).endVertex();
        buffer.pos(box.minX, box.maxY, box.minZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.maxY, box.minZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.minY, box.minZ).color(r, g, b, a).endVertex();

        // South
        buffer.pos(box.minX, box.minY, box.maxZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.minY, box.maxZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.maxY, box.maxZ).color(r, g, b, a).endVertex();
        buffer.pos(box.minX, box.maxY, box.maxZ).color(r, g, b, a).endVertex();

        // West
        buffer.pos(box.minX, box.minY, box.minZ).color(r, g, b, a).endVertex();
        buffer.pos(box.minX, box.minY, box.maxZ).color(r, g, b, a).endVertex();
        buffer.pos(box.minX, box.maxY, box.maxZ).color(r, g, b, a).endVertex();
        buffer.pos(box.minX, box.maxY, box.minZ).color(r, g, b, a).endVertex();

        // East
        buffer.pos(box.maxX, box.minY, box.minZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.maxY, box.minZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.maxY, box.maxZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.minY, box.maxZ).color(r, g, b, a).endVertex();
    }

    private static void drawOutline(BufferBuilder buffer, AxisAlignedBB box, float r, float g, float b, float a) {
        // Bottom square
        buffer.pos(box.minX, box.minY, box.minZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.minY, box.minZ).color(r, g, b, a).endVertex();

        buffer.pos(box.maxX, box.minY, box.minZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.minY, box.maxZ).color(r, g, b, a).endVertex();

        buffer.pos(box.maxX, box.minY, box.maxZ).color(r, g, b, a).endVertex();
        buffer.pos(box.minX, box.minY, box.maxZ).color(r, g, b, a).endVertex();

        buffer.pos(box.minX, box.minY, box.maxZ).color(r, g, b, a).endVertex();
        buffer.pos(box.minX, box.minY, box.minZ).color(r, g, b, a).endVertex();

        // Top square
        buffer.pos(box.minX, box.maxY, box.minZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.maxY, box.minZ).color(r, g, b, a).endVertex();

        buffer.pos(box.maxX, box.maxY, box.minZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.maxY, box.maxZ).color(r, g, b, a).endVertex();

        buffer.pos(box.maxX, box.maxY, box.maxZ).color(r, g, b, a).endVertex();
        buffer.pos(box.minX, box.maxY, box.maxZ).color(r, g, b, a).endVertex();

        buffer.pos(box.minX, box.maxY, box.maxZ).color(r, g, b, a).endVertex();
        buffer.pos(box.minX, box.maxY, box.minZ).color(r, g, b, a).endVertex();

        // Vertical lines
        buffer.pos(box.minX, box.minY, box.minZ).color(r, g, b, a).endVertex();
        buffer.pos(box.minX, box.maxY, box.minZ).color(r, g, b, a).endVertex();

        buffer.pos(box.maxX, box.minY, box.minZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.maxY, box.minZ).color(r, g, b, a).endVertex();

        buffer.pos(box.maxX, box.minY, box.maxZ).color(r, g, b, a).endVertex();
        buffer.pos(box.maxX, box.maxY, box.maxZ).color(r, g, b, a).endVertex();

        buffer.pos(box.minX, box.minY, box.maxZ).color(r, g, b, a).endVertex();
        buffer.pos(box.minX, box.maxY, box.maxZ).color(r, g, b, a).endVertex();
    }

    public static void clearHighlights() {
        highlightedContainers.clear();
    }
}