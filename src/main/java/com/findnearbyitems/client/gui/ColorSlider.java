package com.findnearbyitems.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.GlStateManager;

public class ColorSlider extends GuiButton {
    private float sliderValue;
    private boolean dragging = false;
    private final String prefix;
    private final int min;
    private final int max;

    public ColorSlider(int buttonId, int x, int y, int width, String prefix, int initialValue, int min, int max) {
        super(buttonId, x, y, width, 20, "");
        this.prefix = prefix;
        this.min = min;
        this.max = max;
        this.sliderValue = (float)(initialValue - min) / (float)(max - min);
        updateDisplayString();
    }

    public int getValueInt() {
        return min + (int)(sliderValue * (max - min));
    }

    public void setValue(int value) {
        this.sliderValue = (float)(value - min) / (float)(max - min);
        updateDisplayString();
    }

    private void updateDisplayString() {
        this.displayString = prefix + ": " + getValueInt();
    }

    @Override
    protected int getHoverState(boolean mouseOver) {
        return 0;
    }

    @Override
    protected void mouseDragged(Minecraft mc, int mouseX, int mouseY) {
        if (this.visible) {
            if (this.dragging) {
                this.sliderValue = (float)(mouseX - (this.x + 4)) / (float)(this.width - 8);
                this.sliderValue = Math.max(0.0F, Math.min(1.0F, this.sliderValue));
                updateDisplayString();
            }

            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            this.drawTexturedModalRect(this.x + (int)(this.sliderValue * (float)(this.width - 8)), this.y, 0, 66, 4, 20);
            this.drawTexturedModalRect(this.x + (int)(this.sliderValue * (float)(this.width - 8)) + 4, this.y, 196, 66, 4, 20);
        }
    }

    @Override
    public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
        if (super.mousePressed(mc, mouseX, mouseY)) {
            this.sliderValue = (float)(mouseX - (this.x + 4)) / (float)(this.width - 8);
            this.sliderValue = Math.max(0.0F, Math.min(1.0F, this.sliderValue));
            updateDisplayString();
            this.dragging = true;
            return true;
        }
        return false;
    }

    @Override
    public void mouseReleased(int mouseX, int mouseY) {
        this.dragging = false;
    }
}