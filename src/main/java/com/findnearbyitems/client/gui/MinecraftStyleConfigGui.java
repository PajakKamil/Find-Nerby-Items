package com.findnearbyitems.client.gui;

import com.findnearbyitems.config.ModConfig;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.io.IOException;

public class MinecraftStyleConfigGui extends GuiScreen {
    private final GuiScreen parentScreen;

    private GuiTextField searchRangeField;
    private GuiTextField highlightDurationField;
    private GuiTextField highlightRedField;
    private GuiTextField highlightGreenField;
    private GuiTextField highlightBlueField;
    private GuiTextField highlightAlphaField;
    private GuiTextField highlightHexField;
    private GuiTextField guiAlphaField;

    private GuiButton debugModeButton;
    private GuiButton doneButton;
    private GuiButton cancelButton;

    private float scrollDistance = 0.0F;
    private int scrollHeight = 0;
    private boolean scrolling = false;

    private static final int CONTENT_WIDTH = 300;
    private static final int ENTRY_HEIGHT = 30;

    public MinecraftStyleConfigGui(GuiScreen parentScreen) {
        this.parentScreen = parentScreen;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        this.buttonList.clear();

        int centerX = this.width / 2;

        // Calculate scrollable content height
        scrollHeight = calculateContentHeight();

        // Initialize text fields (positions will be set in drawScreen based on scroll)
        searchRangeField = new GuiTextField(0, this.fontRenderer, 0, 0, 60, 18);
        searchRangeField.setText(String.valueOf(ModConfig.searchRange));
        searchRangeField.setMaxStringLength(2);

        highlightDurationField = new GuiTextField(1, this.fontRenderer, 0, 0, 60, 18);
        highlightDurationField.setText(String.valueOf(ModConfig.highlightDuration));
        highlightDurationField.setMaxStringLength(3);

        highlightRedField = new GuiTextField(2, this.fontRenderer, 0, 0, 60, 18);
        highlightRedField.setText(String.valueOf(ModConfig.highlightColorR));
        highlightRedField.setMaxStringLength(3);

        highlightGreenField = new GuiTextField(3, this.fontRenderer, 0, 0, 60, 18);
        highlightGreenField.setText(String.valueOf(ModConfig.highlightColorG));
        highlightGreenField.setMaxStringLength(3);

        highlightBlueField = new GuiTextField(4, this.fontRenderer, 0, 0, 60, 18);
        highlightBlueField.setText(String.valueOf(ModConfig.highlightColorB));
        highlightBlueField.setMaxStringLength(3);

        highlightAlphaField = new GuiTextField(5, this.fontRenderer, 0, 0, 60, 18);
        highlightAlphaField.setText(String.valueOf(ModConfig.highlightColorAlpha));
        highlightAlphaField.setMaxStringLength(3);

        highlightHexField = new GuiTextField(6, this.fontRenderer, 0, 0, 80, 18);
        int color = (ModConfig.highlightColorR << 16) | (ModConfig.highlightColorG << 8) | ModConfig.highlightColorB;
        highlightHexField.setText(String.format("%06X", color));
        highlightHexField.setMaxStringLength(6);

        guiAlphaField = new GuiTextField(7, this.fontRenderer, 0, 0, 60, 18);
        guiAlphaField.setText(String.valueOf(ModConfig.guiBackgroundAlpha));
        guiAlphaField.setMaxStringLength(3);


        // Debug mode button
        debugModeButton = new GuiButton(10, centerX - 75, this.height - 52, 150, 20,
            "Debug Mode: " + (ModConfig.debugMode ? "ON" : "OFF"));
        this.buttonList.add(debugModeButton);

        // Bottom buttons
        doneButton = new GuiButton(0, centerX - 100, this.height - 28, 95, 20, "Done");
        cancelButton = new GuiButton(1, centerX + 5, this.height - 28, 95, 20, "Cancel");
        this.buttonList.add(doneButton);
        this.buttonList.add(cancelButton);
    }

    private int calculateContentHeight() {
        // Calculate total height of all content (including previews and Debug button)
        // Entries: 2 (range+duration) + header spacing + 4 RGB + alpha + hex + color preview (approx 50) + GUI alpha + GUI preview (approx 50) + debug button
        // Use an over-estimate to ensure full scroll space across GUI scales
        return ENTRY_HEIGHT * 12 + 140;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.drawDefaultBackground();

        int listTop = 40;
        int listBottom = (debugModeButton != null ? debugModeButton.y - 6 : this.height - 80);
        int listHeight = listBottom - listTop;

        // Clamp scroll distance to current bounds (in case screen resized)
        int maxScrollNow = Math.max(0, scrollHeight - listHeight);
        if (scrollDistance < 0) scrollDistance = 0;
        if (scrollDistance > maxScrollNow) scrollDistance = maxScrollNow;

        int centerX = this.width / 2;
        int contentLeft = centerX - CONTENT_WIDTH / 2;
        int fieldX = contentLeft + 180;

        // Title
        this.drawCenteredString(this.fontRenderer, "Find Nearby Items - Configuration", centerX, 15, 0xFFFFFF);

        // Enable scissor for content clipping (account for non-square GUI scale)
        float scaleX = (float) mc.displayWidth / (float) this.width;
        float scaleY = (float) mc.displayHeight / (float) this.height;
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(0, Math.round(scaleY * (this.height - listBottom)), mc.displayWidth, Math.round(scaleY * listHeight));

        // Calculate scroll offset
        int scrollOffset = (int) scrollDistance;
        int yPos = listTop - scrollOffset;

        // Draw each config entry
        drawConfigEntry("Search Range (1-64):", searchRangeField, contentLeft, fieldX, yPos);
        yPos += ENTRY_HEIGHT;

        drawConfigEntry("Highlight Duration (1-300s):", highlightDurationField, contentLeft, fieldX, yPos);
        yPos += ENTRY_HEIGHT;

        // Section header
        yPos += 5;
        this.drawString(this.fontRenderer, "Highlight Color", contentLeft, yPos, 0xAAAAAA);
        yPos += 15;

        drawConfigEntry("Red (0-255):", highlightRedField, contentLeft, fieldX, yPos);
        yPos += ENTRY_HEIGHT;

        drawConfigEntry("Green (0-255):", highlightGreenField, contentLeft, fieldX, yPos);
        yPos += ENTRY_HEIGHT;

        drawConfigEntry("Blue (0-255):", highlightBlueField, contentLeft, fieldX, yPos);
        yPos += ENTRY_HEIGHT;

        drawConfigEntry("Alpha (0-255):", highlightAlphaField, contentLeft, fieldX, yPos);
        yPos += ENTRY_HEIGHT;

        drawConfigEntry("HEX Color:", highlightHexField, contentLeft, fieldX - 20, yPos);
        yPos += ENTRY_HEIGHT;

        // Color preview
        yPos += 5;
        drawColorPreview(contentLeft, yPos, CONTENT_WIDTH, 40);
        yPos += 50;

        drawConfigEntry("GUI Background Alpha (0-255):", guiAlphaField, contentLeft, fieldX, yPos);
        yPos += ENTRY_HEIGHT;


        // GUI preview
        yPos += 5;
        drawGuiPreview(contentLeft, yPos, CONTENT_WIDTH, 40);

        GL11.glDisable(GL11.GL_SCISSOR_TEST);

        // Draw scrollbar
        drawScrollBar(listTop, listBottom, listHeight);

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void drawConfigEntry(String label, GuiTextField field, int x, int fieldX, int y) {
        this.drawString(this.fontRenderer, label, x, y + 5, 0xFFFFFF);
        field.x = fieldX;
        field.y = y + 2;
        field.drawTextBox();
    }

    private void drawColorPreview(int x, int y, int width, int height) {
        // Checkerboard background
        drawRect(x, y, x + width, y + height, 0xFFFFFFFF);
        for (int i = 0; i < width / 10; i++) {
            for (int j = 0; j < height / 10; j++) {
                if ((i + j) % 2 == 0) {
                    drawRect(x + i * 10, y + j * 10, x + (i + 1) * 10, y + (j + 1) * 10, 0xFFC0C0C0);
                }
            }
        }

        // Get color from fields
        try {
            int r = Integer.parseInt(highlightRedField.getText());
            int g = Integer.parseInt(highlightGreenField.getText());
            int b = Integer.parseInt(highlightBlueField.getText());
            int a = Integer.parseInt(highlightAlphaField.getText());
            r = Math.max(0, Math.min(255, r));
            g = Math.max(0, Math.min(255, g));
            b = Math.max(0, Math.min(255, b));
            a = Math.max(0, Math.min(255, a));

            int color = (a << 24) | (r << 16) | (g << 8) | b;
            drawRect(x, y, x + width, y + height, color);
        } catch (NumberFormatException ignored) {
        }

        // Label
        this.drawString(this.fontRenderer, "Highlight Color Preview", x + 5, y + height / 2 - 4, 0xFFFFFF);
    }

    private void drawGuiPreview(int x, int y, int width, int height) {
        // Checkerboard background
        drawRect(x, y, x + width, y + height, 0xFFFFFFFF);
        for (int i = 0; i < width / 10; i++) {
            for (int j = 0; j < height / 10; j++) {
                if ((i + j) % 2 == 0) {
                    drawRect(x + i * 10, y + j * 10, x + (i + 1) * 10, y + (j + 1) * 10, 0xFFC0C0C0);
                }
            }
        }

        // Get alpha from field
        try {
            int a = Integer.parseInt(guiAlphaField.getText());
            a = Math.max(0, Math.min(255, a));
            int color = (a << 24) | 0x2B2B2B;
            drawRect(x, y, x + width, y + height, color);
        } catch (NumberFormatException ignored) {
        }

        // Label
        this.drawString(this.fontRenderer, "GUI Background Preview", x + 5, y + height / 2 - 4, 0xFFFFFF);
    }

    private void drawScrollBar(int top, int bottom, int listHeight) {
        int maxScroll = Math.max(0, scrollHeight - listHeight);
        if (maxScroll <= 0) return;

        int scrollBarX = this.width / 2 + CONTENT_WIDTH / 2 + 5;
        int scrollBarHeight = bottom - top;
        int barHeight = Math.max(32, scrollBarHeight * scrollBarHeight / scrollHeight);

        int scrollBarY = top + (int) ((scrollBarHeight - barHeight) * (scrollDistance / maxScroll));

        // Background
        drawRect(scrollBarX, top, scrollBarX + 6, bottom, 0xFF000000);

        // Scrollbar
        drawRect(scrollBarX, scrollBarY, scrollBarX + 6, scrollBarY + barHeight, 0xFF808080);
        drawRect(scrollBarX, scrollBarY, scrollBarX + 5, scrollBarY + barHeight - 1, 0xFFC0C0C0);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);

        searchRangeField.mouseClicked(mouseX, mouseY, mouseButton);
        highlightDurationField.mouseClicked(mouseX, mouseY, mouseButton);
        highlightRedField.mouseClicked(mouseX, mouseY, mouseButton);
        highlightGreenField.mouseClicked(mouseX, mouseY, mouseButton);
        highlightBlueField.mouseClicked(mouseX, mouseY, mouseButton);
        highlightAlphaField.mouseClicked(mouseX, mouseY, mouseButton);
        highlightHexField.mouseClicked(mouseX, mouseY, mouseButton);
        guiAlphaField.mouseClicked(mouseX, mouseY, mouseButton);

        // Check if scrollbar was clicked
        int listTop = 40;
        int listBottom = (debugModeButton != null ? debugModeButton.y - 6 : this.height - 80);
        int scrollBarX = this.width / 2 + CONTENT_WIDTH / 2 + 5;

        if (mouseX >= scrollBarX && mouseX <= scrollBarX + 6 && mouseY >= listTop && mouseY <= listBottom) {
            scrolling = true;
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        scrolling = false;
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);

        if (scrolling) {
            int listTop = 40;
            int listBottom = (debugModeButton != null ? debugModeButton.y - 6 : this.height - 80);
            int listHeight = listBottom - listTop;
            int maxScroll = Math.max(0, scrollHeight - listHeight);

            float percentage = (float) (mouseY - listTop) / (listHeight);
            scrollDistance = Math.max(0, Math.min(maxScroll, percentage * maxScroll));
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();

        int mouseX = Mouse.getEventX() * this.width / this.mc.displayWidth;
        int mouseY = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;

        int scroll = Mouse.getEventDWheel();
        if (scroll != 0) {
            int listTop = 40;
            int listBottom = (debugModeButton != null ? debugModeButton.y - 6 : this.height - 80);
            int listHeight = listBottom - listTop;
            int maxScroll = Math.max(0, scrollHeight - listHeight);

            if (maxScroll > 0) {
                if (scroll > 0) {
                    scrollDistance -= 20;
                } else {
                    scrollDistance += 20;
                }
                scrollDistance = Math.max(0, Math.min(maxScroll, scrollDistance));
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            this.mc.displayGuiScreen(parentScreen);
            return;
        }

        // Update hex field when RGB values change
        String oldRed = highlightRedField.getText();
        String oldGreen = highlightGreenField.getText();
        String oldBlue = highlightBlueField.getText();

        searchRangeField.textboxKeyTyped(typedChar, keyCode);
        highlightDurationField.textboxKeyTyped(typedChar, keyCode);
        highlightRedField.textboxKeyTyped(typedChar, keyCode);
        highlightGreenField.textboxKeyTyped(typedChar, keyCode);
        highlightBlueField.textboxKeyTyped(typedChar, keyCode);
        highlightAlphaField.textboxKeyTyped(typedChar, keyCode);
        String oldHex = highlightHexField.getText();
        highlightHexField.textboxKeyTyped(typedChar, keyCode);
        guiAlphaField.textboxKeyTyped(typedChar, keyCode);

        // Update hex if RGB changed
        if (!oldRed.equals(highlightRedField.getText()) ||
            !oldGreen.equals(highlightGreenField.getText()) ||
            !oldBlue.equals(highlightBlueField.getText())) {
            updateHexFromRGB();
        }

        // Update RGB if hex changed
        if (!oldHex.equals(highlightHexField.getText())) {
            updateRGBFromHex();
        }
    }

    private void updateHexFromRGB() {
        try {
            int r = Integer.parseInt(highlightRedField.getText());
            int g = Integer.parseInt(highlightGreenField.getText());
            int b = Integer.parseInt(highlightBlueField.getText());
            r = Math.max(0, Math.min(255, r));
            g = Math.max(0, Math.min(255, g));
            b = Math.max(0, Math.min(255, b));
            int color = (r << 16) | (g << 8) | b;
            highlightHexField.setText(String.format("%06X", color));
        } catch (NumberFormatException ignored) {
        }
    }

    private void updateRGBFromHex() {
        try {
            int color = Integer.parseInt(highlightHexField.getText(), 16);
            int r = (color >> 16) & 0xFF;
            int g = (color >> 8) & 0xFF;
            int b = color & 0xFF;
            highlightRedField.setText(String.valueOf(r));
            highlightGreenField.setText(String.valueOf(g));
            highlightBlueField.setText(String.valueOf(b));
        } catch (NumberFormatException ignored) {
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) { // Done
            if (saveConfig()) {
                this.mc.displayGuiScreen(parentScreen);
            }
        } else if (button.id == 1) { // Cancel
            this.mc.displayGuiScreen(parentScreen);
        } else if (button.id == 10) { // Debug Mode
            ModConfig.debugMode = !ModConfig.debugMode;
            button.displayString = "Debug Mode: " + (ModConfig.debugMode ? "ON" : "OFF");
        }
    }

    private boolean saveConfig() {
        try {
            int searchRange = Integer.parseInt(searchRangeField.getText());
            int highlightDuration = Integer.parseInt(highlightDurationField.getText());
            int r = Integer.parseInt(highlightRedField.getText());
            int g = Integer.parseInt(highlightGreenField.getText());
            int b = Integer.parseInt(highlightBlueField.getText());
            int hAlpha = Integer.parseInt(highlightAlphaField.getText());
            int gAlpha = Integer.parseInt(guiAlphaField.getText());

            // Validate ranges
            if (searchRange < 1 || searchRange > 64) return false;
            if (highlightDuration < 1 || highlightDuration > 300) return false;
            if (r < 0 || r > 255) return false;
            if (g < 0 || g > 255) return false;
            if (b < 0 || b > 255) return false;
            if (hAlpha < 0 || hAlpha > 255) return false;
            if (gAlpha < 0 || gAlpha > 255) return false;

            ModConfig.searchRange = searchRange;
            ModConfig.highlightDuration = highlightDuration;
            ModConfig.highlightColorR = r;
            ModConfig.highlightColorG = g;
            ModConfig.highlightColorB = b;
            ModConfig.highlightColorAlpha = hAlpha;
            ModConfig.guiBackgroundAlpha = gAlpha;

            ModConfig.saveConfig();
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        searchRangeField.updateCursorCounter();
        highlightDurationField.updateCursorCounter();
        highlightRedField.updateCursorCounter();
        highlightGreenField.updateCursorCounter();
        highlightBlueField.updateCursorCounter();
        highlightAlphaField.updateCursorCounter();
        highlightHexField.updateCursorCounter();
        guiAlphaField.updateCursorCounter();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return true;
    }
}