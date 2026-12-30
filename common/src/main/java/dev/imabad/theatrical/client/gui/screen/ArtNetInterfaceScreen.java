package dev.imabad.theatrical.client.gui.screen;

import dev.architectury.networking.NetworkManager;
import dev.imabad.theatrical.Theatrical;
import dev.imabad.theatrical.blockentities.interfaces.ArtNetInterfaceBlockEntity;
import dev.imabad.theatrical.net.UpdateArtNetInterface;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

public class ArtNetInterfaceScreen extends Screen {
    private static final ResourceLocation GUI = Theatrical.location("textures/gui/blank.png");

    private final int imageWidth;
    private final int imageHeight;
    private int xCenter;
    private int yCenter;
    private EditBox dmxUniverse, ipAddress;
    private final ArtNetInterfaceBlockEntity be;

    public ArtNetInterfaceScreen(ArtNetInterfaceBlockEntity be) {
        super(Component.translatable("screen.artnetinterface"));
        this.imageWidth = 176;
        this.imageHeight = 126;
        this.be = be;
    }

    @Override
    protected void init() {
        super.init();
        xCenter = (this.width - this.imageWidth) / 2;
        yCenter = (this.height - this.imageHeight) / 2;
        boolean canEdit = be.isOwnedByCurrentClient();
        this.dmxUniverse = new EditBox(this.font, xCenter + 62, yCenter + 25, 50, 12, Component.translatable("artneti.dmxUniverse"));
        this.dmxUniverse.setValue(Integer.toString(this.be.getUniverse()));
        this.dmxUniverse.setEditable(canEdit);
        this.addWidget(this.dmxUniverse);
        this.ipAddress = new EditBox(this.font, xCenter + 38, yCenter + 50, 100, 16, Component.translatable("artneti.ipAddress"));
        this.ipAddress.setValue(this.be.getIp() != null ? this.be.getIp() : "127.0.0.1");
        this.ipAddress.setEditable(canEdit);
        this.addWidget(this.ipAddress);
        if (canEdit) {
            this.addRenderableWidget(
                    new Button.Builder(Component.translatable("artneti.save"), button -> this.update())
                            .pos(xCenter + 38, yCenter + 96)
                            .size(100, 20)
                            .build()
            );
        }
    }

    private void update() {
        try {
            int dmx = Integer.parseInt(this.dmxUniverse.getValue().trim());
            if (dmx < 0 || dmx > 32767) {
                return;
            }
            String ip = this.ipAddress.getValue().trim();
            if (ip.isEmpty()) {
                return;
            }
            NetworkManager.sendToServer(new UpdateArtNetInterface(be.getBlockPos(), ip, dmx));
            this.onClose();
        } catch (NumberFormatException ignored) {
        }
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        this.renderWindow(guiGraphics);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.dmxUniverse.render(guiGraphics, mouseX, mouseY, partialTick);
        this.ipAddress.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderLabels(guiGraphics);
    }

    private void renderWindow(GuiGraphics guiGraphics) {
        int relX = (this.width - this.imageWidth) / 2;
        int relY = (this.height - this.imageHeight) / 2;
        guiGraphics.blit(GUI, relX, relY, 0, 0, this.imageWidth, this.imageHeight);
    }

    private void renderLabels(GuiGraphics guiGraphics) {
        renderLabel(guiGraphics, "block.theatrical.artnet_interface", 0, 5);
        renderLabel(guiGraphics, "artneti.dmxUniverse", 0, 15);
        renderLabel(guiGraphics, "artneti.ipAddress", 0, 40);
        if (!this.be.isOwnedByCurrentClient()) {
            renderLabel(guiGraphics, "artneti.notAuthorized", 0, 75);
        } else if (this.be.hasReceivedPacket()) {
            long inSeconds = Math.max(0, Math.round((float) (System.currentTimeMillis() - this.be.getLastReceivedPacket()) / 1000));
            renderLabel(guiGraphics, "artneti.lastReceived", 0, 75, inSeconds);
        } else {
            renderLabel(guiGraphics, "artneti.notConnected", 0, 75);
        }
    }

    private void renderLabel(GuiGraphics guiGraphics, String translationKey, int offSetX, int offSetY, Object... replacements) {
        MutableComponent translatable = Component.translatable(translationKey, replacements);
        guiGraphics.drawString(font, translatable, xCenter + (this.imageWidth / 2) - (this.font.width(translatable) / 2) + offSetX, yCenter + offSetY, 0x404040, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
