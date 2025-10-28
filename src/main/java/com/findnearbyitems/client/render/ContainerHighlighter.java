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

        HighlightInfo(long expireTime, String itemName) {
            this.expireTime = expireTime;
            this.itemNames = new ArrayList<>();
            this.itemNames.add(itemName);
        }

        void addItem(String itemName) {
            if (!itemNames.contains(itemName)) {
                itemNames.add(itemName);
            }
        }
    }

    private static final Map<BlockPos, HighlightInfo> highlightedContainers = new HashMap<>();
    private static final float[] HIGHLIGHT_COLOR = {0.0f, 1.0f, 1.0f, 0.5f}; // Cyan with transparency

    public static void highlightContainer(BlockPos pos, String itemName) {
        long expireTime = System.currentTimeMillis() + (ModConfig.highlightDuration * 1000L);

        // Highlight the main position
        if (highlightedContainers.containsKey(pos)) {
            // Container already highlighted, add this item to the list
            highlightedContainers.get(pos).addItem(itemName);
        } else {
            // New highlight
            highlightedContainers.put(pos, new HighlightInfo(expireTime, itemName));
        }

        // Check if this is a double chest and highlight the other half too
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world != null) {
            net.minecraft.tileentity.TileEntity te = mc.world.getTileEntity(pos);
            if (te instanceof net.minecraft.tileentity.TileEntityChest) {
                // Check all four adjacent positions for another chest
                BlockPos[] adjacentPositions = {
                    pos.north(),
                    pos.south(),
                    pos.east(),
                    pos.west()
                };

                for (BlockPos adjacentPos : adjacentPositions) {
                    net.minecraft.tileentity.TileEntity adjacentTe = mc.world.getTileEntity(adjacentPos);
                    if (adjacentTe instanceof net.minecraft.tileentity.TileEntityChest) {
                        // Found the other half of the double chest - highlight it too
                        if (highlightedContainers.containsKey(adjacentPos)) {
                            highlightedContainers.get(adjacentPos).addItem(itemName);
                        } else {
                            highlightedContainers.put(adjacentPos, new HighlightInfo(expireTime, itemName));
                        }
                        break; // Only one adjacent chest can exist
                    }
                }
            }
        }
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

        for (Map.Entry<BlockPos, HighlightInfo> entry : highlightedContainers.entrySet()) {
            BlockPos pos = entry.getKey();
            HighlightInfo info = entry.getValue();

            // Calculate alpha based on remaining time
            float timeLeft = (info.expireTime - currentTime) / 1000.0f;
            float alpha = Math.min(1.0f, timeLeft / 2.0f) * HIGHLIGHT_COLOR[3];

            if (alpha <= 0) {
                continue;
            }

            AxisAlignedBB box = new AxisAlignedBB(
                pos.getX(), pos.getY(), pos.getZ(),
                pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1
            ).grow(0.002);

            // Draw filled box
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            drawFilledBox(buffer, box, HIGHLIGHT_COLOR[0], HIGHLIGHT_COLOR[1], HIGHLIGHT_COLOR[2], alpha * 0.3f);
            tessellator.draw();

            // Draw outline
            GlStateManager.glLineWidth(2.0f);
            buffer.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
            drawOutline(buffer, box, HIGHLIGHT_COLOR[0], HIGHLIGHT_COLOR[1], HIGHLIGHT_COLOR[2], alpha);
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

                // Draw text
                int color = (int)(255 * alpha) << 24 | 0x00FFFF; // Cyan text with alpha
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