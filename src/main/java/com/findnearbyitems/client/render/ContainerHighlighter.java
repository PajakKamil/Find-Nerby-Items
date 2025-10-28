package com.findnearbyitems.client.render;

import com.findnearbyitems.config.ModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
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
        final long expireTime;
        final List<String> itemNames;
        final Map<String, Set<Integer>> itemSlots; // Map of item name -> set of slot numbers

        HighlightInfo(long expireTime, String itemName, Set<Integer> slots) {
            this.expireTime = expireTime;
            this.itemNames = new ArrayList<>();
            this.itemNames.add(itemName);
            this.itemSlots = new HashMap<>();
            this.itemSlots.put(itemName, new HashSet<>(slots));
        }

        void addItem(String itemName, Set<Integer> slots) {
            if (!itemNames.contains(itemName)) {
                itemNames.add(itemName);
            }
            if (itemSlots.containsKey(itemName)) {
                itemSlots.get(itemName).addAll(slots);
            } else {
                itemSlots.put(itemName, new HashSet<>(slots));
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
        highlightContainer(pos, itemName, new HashSet<>());
    }

    public static void highlightContainer(BlockPos pos, String itemName, Set<Integer> slots) {
        long expireTime = System.currentTimeMillis() + (ModConfig.highlightDuration * 1000L);

        // Highlight only the exact position provided (do not auto-extend to adjacent chests)
        if (highlightedContainers.containsKey(pos)) {
            // Merge item names and reset the timer by creating a new entry with updated expire time
            HighlightInfo existing = highlightedContainers.get(pos);
            HighlightInfo updated = new HighlightInfo(expireTime, existing.itemNames.get(0),
                existing.itemSlots.getOrDefault(existing.itemNames.get(0), new HashSet<>()));
            // Preserve all previously highlighted item names
            for (int i = 1; i < existing.itemNames.size(); i++) {
                String name = existing.itemNames.get(i);
                updated.addItem(name, existing.itemSlots.getOrDefault(name, new HashSet<>()));
            }
            // Ensure the new item name is included as well
            updated.addItem(itemName, slots);
            highlightedContainers.put(pos, updated);
        } else {
            highlightedContainers.put(pos, new HighlightInfo(expireTime, itemName, slots));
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
            highlightedContainers.entrySet().removeIf(entry -> entry.getValue().expireTime < currentTime);
        }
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

            // Calculate alpha based on remaining time
            float timeLeft = (info.expireTime - currentTime) / 1000.0f;
            float alpha = Math.min(1.0f, timeLeft / 2.0f) * highlightColor[3];

            if (alpha <= 0) {
                continue;
            }

            AxisAlignedBB box = new AxisAlignedBB(
                pos.getX(), pos.getY(), pos.getZ(),
                pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1
            ).grow(0.002);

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
        GlStateManager.enableDepth();
        GlStateManager.depthMask(false);

        for (Map.Entry<BlockPos, HighlightInfo> entry : highlightedContainers.entrySet()) {
            BlockPos pos = entry.getKey();
            HighlightInfo info = entry.getValue();

            float timeLeft = (info.expireTime - currentTime) / 1000.0f;
            float alpha = Math.min(1.0f, timeLeft / 2.0f);

            if (alpha <= 0) {
                continue;
            }

            // Render item names above the container
            double textX = pos.getX() + 0.5;
            double textY = pos.getY() + 1.3;
            double textZ = pos.getZ() + 0.5;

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
                int textWidth = mc.fontRenderer.getStringWidth(itemName);

                // Draw background
                GlStateManager.disableTexture2D();
                buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
                buffer.pos(-textWidth / 2.0 - 1, yOffset - 1, 0).color(0.0f, 0.0f, 0.0f, 0.6f * alpha).endVertex();
                buffer.pos(-textWidth / 2.0 - 1, yOffset + 9, 0).color(0.0f, 0.0f, 0.0f, 0.6f * alpha).endVertex();
                buffer.pos(textWidth / 2.0 + 1, yOffset + 9, 0).color(0.0f, 0.0f, 0.0f, 0.6f * alpha).endVertex();
                buffer.pos(textWidth / 2.0 + 1, yOffset - 1, 0).color(0.0f, 0.0f, 0.0f, 0.6f * alpha).endVertex();
                tessellator.draw();
                GlStateManager.enableTexture2D();

                // Draw text using configured highlight color
                int color = (int)(255 * alpha) << 24 |
                           (ModConfig.highlightColorR << 16) |
                           (ModConfig.highlightColorG << 8) |
                           ModConfig.highlightColorB;
                mc.fontRenderer.drawString(itemName, -textWidth / 2, yOffset, color);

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