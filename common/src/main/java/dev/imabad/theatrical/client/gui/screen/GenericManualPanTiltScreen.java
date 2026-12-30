package dev.imabad.theatrical.client.gui.screen;

import dev.architectury.networking.NetworkManager;
import dev.imabad.theatrical.blockentities.light.BaseDMXConsumerLightBlockEntity;
import dev.imabad.theatrical.client.gui.widgets.BasicSlider;
import dev.imabad.theatrical.net.UpdateFixturePosition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.LayoutSettings;
import net.minecraft.network.chat.Component;

public class GenericManualPanTiltScreen extends GenericDMXConfigurationScreen<BaseDMXConsumerLightBlockEntity> {
    private BasicSlider tiltSlider, panSlider;
    private final BaseDMXConsumerLightBlockEntity be;
    private int pendingTilt;
    private int pendingPan;

    public GenericManualPanTiltScreen(BaseDMXConsumerLightBlockEntity be, String translationKey) {
        super(be, be.getBlockPos(), translationKey);
        this.be = be;
        this.pendingTilt = be.getTilt();
        this.pendingPan = be.getPan();
    }

    @Override
    public void addExtraWidgetsToUI() {
        this.tiltSlider = new BasicSlider(xCenter + 13, yCenter + 45, 150, 20, Component.empty(), pendingTilt, -90, 90, (newTilt) -> {
            pendingTilt = newTilt.intValue();
        });
        this.panSlider = new BasicSlider(xCenter, yCenter + 75, 150, 20, Component.empty(), pendingPan, -180, 180, (newPan) -> {
            pendingPan = newPan.intValue();
        });
        LayoutSettings layoutSettings = layout.newCellSettings().paddingVertical(2);
        layout.addChild(new StringWidget(Component.translatable("fixture.tilt"), font), layoutSettings);
        layout.addChild(tiltSlider, layoutSettings);
        layout.addChild(new StringWidget(Component.translatable("fixture.pan"), font), layoutSettings);
        layout.addChild(panSlider, layoutSettings);
    }

    @Override
    protected void update() {
        if (saveDMX()) {
            NetworkManager.sendToServer(new UpdateFixturePosition(be.getBlockPos(), pendingTilt, pendingPan));
            Minecraft.getInstance().setScreen(null);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics) {
        super.renderLabels(guiGraphics);
    }
}
