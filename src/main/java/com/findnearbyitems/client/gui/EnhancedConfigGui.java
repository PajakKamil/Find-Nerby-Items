package com.findnearbyitems.client.gui;

import com.findnearbyitems.config.ModConfig;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;

public class EnhancedConfigGui extends GuiScreen {
    private final GuiScreen parentScreen;

    private GuiTextField searchRangeField;
    private GuiTextField highlightDurationField;
    private GuiTextField highlightColorHexField;
    private GuiTextField highlightAlphaField;
    private GuiTextField guiAlphaField;

    private GuiButton doneButton;
    private GuiButton cancelButton;
    private GuiButton debugModeButton;

    private int highlightColor;
    private int highlightAlpha;
    private int guiAlpha;

    private int scrollOffset = 0;
    private int maxScrollOffset = 0;

    public EnhancedConfigGui(GuiScreen parentScreen) {
        this.parentScreen = parentScreen;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);

        int centerX = this.width / 2;
        int startY = 50;
        int fieldX = centerX - 20;  // Position input fields to the right of center

        // Load current config values
        highlightColor = (ModConfig.highlightColorR << 16) | (ModConfig.highlightColorG << 8) | ModConfig.highlightColorB;
        highlightAlpha = ModConfig.highlightColorAlpha;
        guiAlpha = ModConfig.guiBackgroundAlpha;

        // Calculate max scroll if content is too tall
        int contentHeight = 240; // Total height of all settings
        int availableHeight = this.height - 100; // Screen height minus margins
        maxScrollOffset = Math.max(0, contentHeight - availableHeight);

        // Search Range
        searchRangeField = new GuiTextField(0, this.fontRenderer, fieldX, startY - scrollOffset, 80, 18);
        searchRangeField.setText(String.valueOf(ModConfig.searchRange));
        searchRangeField.setMaxStringLength(2);

        // Highlight Duration
        highlightDurationField = new GuiTextField(1, this.fontRenderer, fieldX, startY + 35 - scrollOffset, 80, 18);
        highlightDurationField.setText(String.valueOf(ModConfig.highlightDuration));
        highlightDurationField.setMaxStringLength(3);

        // Highlight Color (HEX)
        highlightColorHexField = new GuiTextField(2, this.fontRenderer, fieldX, startY + 70 - scrollOffset, 80, 18);
        highlightColorHexField.setText(String.format("%06X", highlightColor));
        highlightColorHexField.setMaxStringLength(6);

        // Highlight Alpha
        highlightAlphaField = new GuiTextField(3, this.fontRenderer, fieldX, startY + 105 - scrollOffset, 80, 18);
        highlightAlphaField.setText(String.valueOf(highlightAlpha));
        highlightAlphaField.setMaxStringLength(3);

        // GUI Alpha
        guiAlphaField = new GuiTextField(4, this.fontRenderer, fieldX, startY + 140 - scrollOffset, 80, 18);
        guiAlphaField.setText(String.valueOf(guiAlpha));
        guiAlphaField.setMaxStringLength(3);

        // Debug Mode Button
        debugModeButton = new GuiButton(10, centerX - 75, startY + 180 - scrollOffset, 150, 20,
            "Debug Mode: " + (ModConfig.debugMode ? "ON" : "OFF"));
        this.buttonList.add(debugModeButton);

        // Done and Cancel buttons (fixed at bottom)
        doneButton = new GuiButton(0, centerX - 100, this.height - 35, 95, 20, "Done");
        cancelButton = new GuiButton(1, centerX + 5, this.height - 35, 95, 20, "Cancel");
        this.buttonList.add(doneButton);
        this.buttonList.add(cancelButton);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.drawDefaultBackground();

        int centerX = this.width / 2;
        int startY = 50;
        int labelX = centerX - 160;  // Labels on the left
        int fieldX = centerX - 20;   // Fields in center-right
        int previewX = centerX + 70; // Previews on the right

        // Title
        this.drawCenteredString(this.fontRenderer, "Find Nearby Items Configuration", centerX, 15, 0xFFFFFF);

        // Enable scissor test for clipping scrollable content
        GlStateManager.pushMatrix();

        // Labels (with scroll offset)
        this.drawString(this.fontRenderer, "Search Range (1-64):", labelX, startY + 4 - scrollOffset, 0xAAAAAA);
        this.drawString(this.fontRenderer, "Highlight Duration (1-300s):", labelX, startY + 39 - scrollOffset, 0xAAAAAA);
        this.drawString(this.fontRenderer, "Highlight Color (HEX):", labelX, startY + 74 - scrollOffset, 0xAAAAAA);
        this.drawString(this.fontRenderer, "Highlight Alpha (0-255):", labelX, startY + 109 - scrollOffset, 0xAAAAAA);
        this.drawString(this.fontRenderer, "GUI Alpha (0-255):", labelX, startY + 144 - scrollOffset, 0xAAAAAA);

        // Draw text fields
        searchRangeField.drawTextBox();
        highlightDurationField.drawTextBox();
        highlightColorHexField.drawTextBox();
        highlightAlphaField.drawTextBox();
        guiAlphaField.drawTextBox();

        // Draw color preview for highlight color
        try {
            int previewColor = Integer.parseInt(highlightColorHexField.getText(), 16);
            int previewAlpha = Integer.parseInt(highlightAlphaField.getText());
            previewAlpha = Math.max(0, Math.min(255, previewAlpha));

            int colorWithAlpha = (previewAlpha << 24) | (previewColor & 0xFFFFFF);

            // Draw checkerboard background for transparency visibility
            int py = startY + 70 - scrollOffset;
            drawRect(previewX, py, previewX + 50, py + 30, 0xFFFFFFFF);
            // Checkerboard pattern
            for (int i = 0; i < 5; i++) {
                for (int j = 0; j < 3; j++) {
                    if ((i + j) % 2 == 0) {
                        drawRect(previewX + i * 10, py + j * 10, previewX + (i + 1) * 10, py + (j + 1) * 10, 0xFFC0C0C0);
                    }
                }
            }
            // Draw actual color with alpha
            drawRect(previewX, py, previewX + 50, py + 30, colorWithAlpha);

            this.drawString(this.fontRenderer, "Highlight", previewX + 55, py + 4, 0xAAAAAA);
            this.drawString(this.fontRenderer, "Preview", previewX + 55, py + 14, 0xAAAAAA);
        } catch (NumberFormatException ignored) {
            // Invalid values, don't draw preview
        }

        // Draw GUI alpha preview
        try {
            int guiAlphaPreview = Integer.parseInt(guiAlphaField.getText());
            guiAlphaPreview = Math.max(0, Math.min(255, guiAlphaPreview));

            int guiPreviewColor = (guiAlphaPreview << 24) | 0x2B2B2B;

            int py = startY + 140 - scrollOffset;
            drawRect(previewX, py, previewX + 50, py + 30, 0xFFFFFFFF);
            // Checkerboard pattern
            for (int i = 0; i < 5; i++) {
                for (int j = 0; j < 3; j++) {
                    if ((i + j) % 2 == 0) {
                        drawRect(previewX + i * 10, py + j * 10, previewX + (i + 1) * 10, py + (j + 1) * 10, 0xFFC0C0C0);
                    }
                }
            }
            drawRect(previewX, py, previewX + 50, py + 30, guiPreviewColor);

            this.drawString(this.fontRenderer, "GUI BG", previewX + 55, py + 4, 0xAAAAAA);
            this.drawString(this.fontRenderer, "Preview", previewX + 55, py + 14, 0xAAAAAA);
        } catch (NumberFormatException ignored) {
            // Invalid number, don't draw preview
        }

        GlStateManager.popMatrix();

        // Scroll indicator
        if (maxScrollOffset > 0) {
            String scrollText = "Scroll for more...";
            this.drawCenteredString(this.fontRenderer, scrollText, centerX, this.height - 55, 0x888888);
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();

        int scroll = Mouse.getEventDWheel();
        if (scroll != 0) {
            if (scroll > 0) {
                scrollOffset = Math.max(0, scrollOffset - 15);
            } else {
                scrollOffset = Math.min(maxScrollOffset, scrollOffset + 15);
            }
            // Reinitialize to update positions
            initGui();
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        searchRangeField.mouseClicked(mouseX, mouseY, mouseButton);
        highlightDurationField.mouseClicked(mouseX, mouseY, mouseButton);
        highlightColorHexField.mouseClicked(mouseX, mouseY, mouseButton);
        highlightAlphaField.mouseClicked(mouseX, mouseY, mouseButton);
        guiAlphaField.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            this.mc.displayGuiScreen(parentScreen);
            return;
        }

        searchRangeField.textboxKeyTyped(typedChar, keyCode);
        highlightDurationField.textboxKeyTyped(typedChar, keyCode);
        highlightColorHexField.textboxKeyTyped(typedChar, keyCode);
        highlightAlphaField.textboxKeyTyped(typedChar, keyCode);
        guiAlphaField.textboxKeyTyped(typedChar, keyCode);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) { // Done
            if (saveConfig()) {
                this.mc.displayGuiScreen(parentScreen);
            }
        } else if (button.id == 1) { // Cancel
            this.mc.displayGuiScreen(parentScreen);
        } else if (button.id == 10) { // Debug Mode Toggle
            ModConfig.debugMode = !ModConfig.debugMode;
            button.displayString = "Debug Mode: " + (ModConfig.debugMode ? "ON" : "OFF");
        }
    }

    private boolean saveConfig() {
        try {
            // Parse and validate search range
            int searchRange = Integer.parseInt(searchRangeField.getText());
            if (searchRange < 1 || searchRange > 64) {
                return false;
            }

            // Parse and validate highlight duration
            int highlightDuration = Integer.parseInt(highlightDurationField.getText());
            if (highlightDuration < 1 || highlightDuration > 300) {
                return false;
            }

            // Parse hex color
            int color = Integer.parseInt(highlightColorHexField.getText(), 16);
            int r = (color >> 16) & 0xFF;
            int g = (color >> 8) & 0xFF;
            int b = color & 0xFF;

            // Parse highlight alpha
            int hAlpha = Integer.parseInt(highlightAlphaField.getText());
            if (hAlpha < 0 || hAlpha > 255) {
                return false;
            }

            // Parse GUI alpha
            int gAlpha = Integer.parseInt(guiAlphaField.getText());
            if (gAlpha < 0 || gAlpha > 255) {
                return false;
            }

            // Save to config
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
    public boolean doesGuiPauseGame() {
        return true;
    }
}