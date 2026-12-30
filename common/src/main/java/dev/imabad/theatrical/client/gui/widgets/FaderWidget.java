package dev.imabad.theatrical.client.gui.widgets;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.imabad.theatrical.Theatrical;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public class FaderWidget extends AbstractWidget {
    private static final ResourceLocation background = Theatrical.location(
            "textures/gui/lighting_console.png");

    private final int channel;
    private int value;

    private boolean dragging = false;

//    public final IDraggable onDrag;
    public FaderWidget(int x, int y, int channel, int value) {
        super(x, y, 10, 51, Component.empty());
        this.channel = channel;
        this.value = value;
    }

    public int getChannel() {
        return channel;
    }

    @Override
    protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        isHovered = mouseX >= getX() && mouseY >= getY() && mouseX < getX() + width && mouseY < getY() + height;
        RenderSystem.disableDepthTest();
        guiGraphics.blit(background, getX(), getY(), getWidth(), getHeight(), 0, 126, 10, 51, 256, 256);
        int travel = Math.max(1, this.height - 11);
        int knobY = getY() + travel - Math.round((this.value / 255f) * travel);
        guiGraphics.blit(background, getX() + 1, knobY, 8, 11, 10, 126, 8, 11, 256, 256);
        RenderSystem.enableDepthTest();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {

    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        this.value = calculateNewValue(mouseY);
        this.dragging = true;
    }

    @Override
    public void onRelease(double mouseX, double mouseY) {
        this.dragging = false;
    }

    public int getValue() {
        return value;
    }

    public void setValue(int value) {
        this.value = Math.max(0, Math.min(255, value));
    }

    public boolean isDragging() {
        return dragging;
    }
    public int calculateNewValue(double mouseY){
        int raw = (int) (((this.height - (mouseY - this.getY())) / this.height) * 255f);
        return Math.max(0, Math.min(255, raw));
    }

    public int updateValue(double mouseY){
        this.value = calculateNewValue(mouseY);
        return value;
    }
}
