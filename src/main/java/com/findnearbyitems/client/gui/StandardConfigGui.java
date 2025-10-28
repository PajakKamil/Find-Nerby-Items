package com.findnearbyitems.client.gui;

import com.findnearbyitems.config.ModConfig;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;

public class StandardConfigGui extends GuiScreen {
    private final GuiScreen parentScreen;

    // General settings
    private ColorSlider searchRangeSlider;
    private ColorSlider highlightDurationSlider;

    // Highlight color sliders
    private ColorSlider highlightRedSlider;
    private ColorSlider highlightGreenSlider;
    private ColorSlider highlightBlueSlider;
    private ColorSlider highlightAlphaSlider;
    private GuiTextField highlightHexField;

    // GUI alpha slider
    private ColorSlider guiAlphaSlider;

    // Buttons
    private GuiButton debugModeButton;
    private GuiButton doneButton;
    private GuiButton cancelButton;

    private int scrollOffset = 0;
    private static final int BUTTON_HEIGHT = 24;
    private static final int SPACING = 4;

    public StandardConfigGui(GuiScreen parentScreen) {
        this.parentScreen = parentScreen;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        this.buttonList.clear();

        int centerX = this.width / 2;
        int yPos = 40 - scrollOffset;
        int buttonWidth = 200;
        int halfWidth = 98;

        // Title area is 30px, content starts at y=40
        int contentStartY = 40;

        // General Settings
        searchRangeSlider = new ColorSlider(1, centerX - buttonWidth / 2, yPos, buttonWidth,
            "Search Range", ModConfig.searchRange, 1, 64);
        this.buttonList.add(searchRangeSlider);
        yPos += BUTTON_HEIGHT + SPACING;

        highlightDurationSlider = new ColorSlider(2, centerX - buttonWidth / 2, yPos, buttonWidth,
            "Highlight Duration (s)", ModConfig.highlightDuration, 1, 300);
        this.buttonList.add(highlightDurationSlider);
        yPos += BUTTON_HEIGHT + SPACING + 10;

        // Highlight Color Section
        yPos += 10; // Extra space for section

        highlightRedSlider = new ColorSlider(3, centerX - buttonWidth / 2, yPos, buttonWidth,
            "Highlight Red", ModConfig.highlightColorR, 0, 255);
        this.buttonList.add(highlightRedSlider);
        yPos += BUTTON_HEIGHT + SPACING;

        highlightGreenSlider = new ColorSlider(4, centerX - buttonWidth / 2, yPos, buttonWidth,
            "Highlight Green", ModConfig.highlightColorG, 0, 255);
        this.buttonList.add(highlightGreenSlider);
        yPos += BUTTON_HEIGHT + SPACING;

        highlightBlueSlider = new ColorSlider(5, centerX - buttonWidth / 2, yPos, buttonWidth,
            "Highlight Blue", ModConfig.highlightColorB, 0, 255);
        this.buttonList.add(highlightBlueSlider);
        yPos += BUTTON_HEIGHT + SPACING;

        highlightAlphaSlider = new ColorSlider(6, centerX - buttonWidth / 2, yPos, buttonWidth,
            "Highlight Alpha", ModConfig.highlightColorAlpha, 0, 255);
        this.buttonList.add(highlightAlphaSlider);
        yPos += BUTTON_HEIGHT + SPACING;

        // Hex input field
        highlightHexField = new GuiTextField(0, this.fontRenderer, centerX - halfWidth, yPos,
            halfWidth * 2, 20);
        highlightHexField.setMaxStringLength(6);
        updateHexField();
        yPos += BUTTON_HEIGHT + SPACING + 10;

        // GUI Alpha
        guiAlphaSlider = new ColorSlider(7, centerX - buttonWidth / 2, yPos, buttonWidth,
            "GUI Background Alpha", ModConfig.guiBackgroundAlpha, 0, 255);
        this.buttonList.add(guiAlphaSlider);
        yPos += BUTTON_HEIGHT + SPACING + 10;

        // Debug Mode
        debugModeButton = new GuiButton(10, centerX - buttonWidth / 2, yPos, buttonWidth, 20,
            "Debug Mode: " + (ModConfig.debugMode ? "ON" : "OFF"));
        this.buttonList.add(debugModeButton);

        // Bottom buttons (fixed position)
        doneButton = new GuiButton(100, centerX - 100, this.height - 30, 98, 20, "Done");
        cancelButton = new GuiButton(101, centerX + 2, this.height - 30, 98, 20, "Cancel");
        this.buttonList.add(doneButton);
        this.buttonList.add(cancelButton);
    }

    private void updateHexField() {
        int r = highlightRedSlider.getValueInt();
        int g = highlightGreenSlider.getValueInt();
        int b = highlightBlueSlider.getValueInt();
        int color = (r << 16) | (g << 8) | b;
        highlightHexField.setText(String.format("%06X", color));
    }

    private void updateSlidersFromHex() {
        try {
            int color = Integer.parseInt(highlightHexField.getText(), 16);
            int r = (color >> 16) & 0xFF;
            int g = (color >> 8) & 0xFF;
            int b = color & 0xFF;

            highlightRedSlider.setValue(r);
            highlightGreenSlider.setValue(g);
            highlightBlueSlider.setValue(b);
        } catch (NumberFormatException e) {
            // Invalid hex, ignore
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.drawDefaultBackground();

        int centerX = this.width / 2;

        // Title
        this.drawCenteredString(this.fontRenderer, "Find Nearby Items - Configuration",
            centerX, 10, 0xFFFFFF);

        // Section headers
        int yPos = 40 - scrollOffset;

        // Skip to color section
        yPos += (BUTTON_HEIGHT + SPACING) * 2 + 10;
        this.drawCenteredString(this.fontRenderer, "Highlight Color", centerX, yPos - 8, 0xAAAAAA);

        // Draw color preview box
        int previewY = yPos + (BUTTON_HEIGHT + SPACING) * 4 + 2;
        int previewX = centerX - 100;
        int previewWidth = 200;
        int previewHeight = 20;

        // Checkerboard background
        drawRect(previewX, previewY, previewX + previewWidth, previewY + previewHeight, 0xFFFFFFFF);
        for (int i = 0; i < 20; i++) {
            for (int j = 0; j < 2; j++) {
                if ((i + j) % 2 == 0) {
                    drawRect(previewX + i * 10, previewY + j * 10,
                        previewX + (i + 1) * 10, previewY + (j + 1) * 10, 0xFFC0C0C0);
                }
            }
        }

        // Actual color
        int r = highlightRedSlider.getValueInt();
        int g = highlightGreenSlider.getValueInt();
        int b = highlightBlueSlider.getValueInt();
        int a = highlightAlphaSlider.getValueInt();
        int colorWithAlpha = (a << 24) | (r << 16) | (g << 8) | b;
        drawRect(previewX, previewY, previewX + previewWidth, previewY + previewHeight, colorWithAlpha);

        // GUI alpha preview
        yPos = previewY + previewHeight + SPACING + (BUTTON_HEIGHT + SPACING) + 10;
        this.drawCenteredString(this.fontRenderer, "GUI Background", centerX, yPos - 8 - scrollOffset, 0xAAAAAA);

        int guiPreviewY = yPos + BUTTON_HEIGHT + 2 - scrollOffset;
        drawRect(previewX, guiPreviewY, previewX + previewWidth, guiPreviewY + previewHeight, 0xFFFFFFFF);
        for (int i = 0; i < 20; i++) {
            for (int j = 0; j < 2; j++) {
                if ((i + j) % 2 == 0) {
                    drawRect(previewX + i * 10, guiPreviewY + j * 10,
                        previewX + (i + 1) * 10, guiPreviewY + (j + 1) * 10, 0xFFC0C0C0);
                }
            }
        }
        int guiAlpha = guiAlphaSlider.getValueInt();
        int guiColor = (guiAlpha << 24) | 0x2B2B2B;
        drawRect(previewX, guiPreviewY, previewX + previewWidth, guiPreviewY + previewHeight, guiColor);

        // Draw hex field
        highlightHexField.drawTextBox();

        // Draw HEX label
        String hexLabel = "HEX Color:";
        this.drawString(this.fontRenderer, hexLabel, centerX - 98 - fontRenderer.getStringWidth(hexLabel) - 4,
            highlightHexField.y + 6, 0xAAAAAA);

        super.drawScreen(mouseX, mouseY, partialTicks);

        // Scroll indicator
        if (needsScrolling()) {
            String scrollHint = "Use mouse wheel to scroll";
            this.drawCenteredString(this.fontRenderer, scrollHint, centerX, this.height - 45, 0x808080);
        }
    }

    private boolean needsScrolling() {
        int contentHeight = 40 + (BUTTON_HEIGHT + SPACING) * 8 + 80;
        return contentHeight > (this.height - 60);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 100) { // Done
            saveConfig();
            this.mc.displayGuiScreen(parentScreen);
        } else if (button.id == 101) { // Cancel
            this.mc.displayGuiScreen(parentScreen);
        } else if (button.id == 10) { // Debug Mode
            ModConfig.debugMode = !ModConfig.debugMode;
            button.displayString = "Debug Mode: " + (ModConfig.debugMode ? "ON" : "OFF");
        } else if (button instanceof ColorSlider) {
            // Sliders changed, update hex field
            updateHexField();
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        highlightHexField.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            this.mc.displayGuiScreen(parentScreen);
            return;
        }

        String oldText = highlightHexField.getText();
        highlightHexField.textboxKeyTyped(typedChar, keyCode);
        String newText = highlightHexField.getText();

        // If hex field changed, update sliders
        if (!oldText.equals(newText)) {
            updateSlidersFromHex();
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();

        int scroll = Mouse.getEventDWheel();
        if (scroll != 0 && needsScrolling()) {
            if (scroll > 0) {
                scrollOffset = Math.max(0, scrollOffset - 20);
            } else {
                scrollOffset = Math.min(100, scrollOffset + 20);
            }
            initGui();
        }
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        highlightHexField.updateCursorCounter();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    private void saveConfig() {
        ModConfig.searchRange = searchRangeSlider.getValueInt();
        ModConfig.highlightDuration = highlightDurationSlider.getValueInt();
        ModConfig.highlightColorR = highlightRedSlider.getValueInt();
        ModConfig.highlightColorG = highlightGreenSlider.getValueInt();
        ModConfig.highlightColorB = highlightBlueSlider.getValueInt();
        ModConfig.highlightColorAlpha = highlightAlphaSlider.getValueInt();
        ModConfig.guiBackgroundAlpha = guiAlphaSlider.getValueInt();

        ModConfig.saveConfig();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return true;
    }
}