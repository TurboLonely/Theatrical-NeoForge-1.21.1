package dev.imabad.theatrical.client.gui.screen;

import dev.imabad.theatrical.TheatricalClient;
import dev.imabad.theatrical.client.dmx.TheatricalArtNetClient;
import dev.imabad.theatrical.client.gui.widgets.ArtNetUniverseConfigurationList;
import dev.imabad.theatrical.client.gui.widgets.LabeledEditBox;
import dev.imabad.theatrical.config.ConfigHandler;
import dev.imabad.theatrical.config.TheatricalConfig;
import dev.imabad.theatrical.config.UniverseConfig;
import dev.imabad.theatrical.util.UUIDUtil;
import io.netty.util.collection.IntObjectHashMap;
import io.netty.util.collection.IntObjectMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.LayoutSettings;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class ArtNetConfigurationScreen extends Screen {

    private int xCenter, yCenter;
    private EditBox ipAddressBox, networkUniverse, subnet, universe;
    private Checkbox universeEnabled;
    private Button deleteConfig;
    private IntObjectMap<UniverseConfig> universeConfigs = new IntObjectHashMap<>();
    private String ipAddress;
    private boolean enabled;
    private UUID networkId;
    private final Screen lastScreen;
    private GridLayout layout;
    private ArtNetUniverseConfigurationList configList;

    public ArtNetConfigurationScreen(Screen lastScreen) {
        super(Component.translatable("button.artnetconfig"));
        this.ipAddress = TheatricalConfig.INSTANCE.CLIENT.artNetIP;
        this.enabled = TheatricalConfig.INSTANCE.CLIENT.artnetEnabled;
        this.universeConfigs = new IntObjectHashMap<>();
        TheatricalConfig.INSTANCE.CLIENT.universes.forEach((integer, universeConfig) -> {
            universeConfigs.put(integer, new UniverseConfig(universeConfig.subnet, universeConfig.universe, universeConfig.enabled));
        });
        this.networkId = TheatricalClient.getArtNetManager().getNetworkId();
        this.lastScreen = lastScreen;
    }

    @Override
    protected void init() {
        if (this.ipAddressBox != null) {
            this.ipAddress = this.ipAddressBox.getValue();
        }
        if (this.configList != null) {
            saveCurrentSelection();
        }
        super.init();
        layout = new GridLayout();
//        layout = LinearLayout.vertical();
        layout.defaultCellSetting().alignHorizontallyCenter().padding(5);
        xCenter = (this.width / 2);
        yCenter = (this.height / 2);
        this.ipAddressBox = new LabeledEditBox(this.font, xCenter, yCenter, 100, 20, Component.translatable("artneti.ipAddress")).color(0xffffff).shadow(true);
        this.ipAddressBox.setValue(ipAddress);
        layout.addChild(this.ipAddressBox, 1, 1, 1, 2);
        configList = new ArtNetUniverseConfigurationList(Minecraft.getInstance(), this, 150, 100, Component.literal("test"));
        layout.addChild(configList, 2, 1, 2, 1, LayoutSettings.defaults().alignHorizontallyCenter().paddingBottom(0));
        configList.setEntries(universeConfigs);
        layout.addChild(new Button.Builder(Component.literal("Add"), (b) -> {
            int nextId = 1;
            while (universeConfigs.containsKey(nextId)) {
                nextId++;
            }
            universeConfigs.put(nextId, new UniverseConfig(0, 0, false));
            refresh();
        }).width(150).build(), 4, 1, LayoutSettings.defaults().paddingTop(0).alignHorizontallyCenter());
        deleteConfig = new Button.Builder(Component.literal("Delete"), (b) -> {
            if(configList.getSelected() != null) {
                universeConfigs.remove(configList.getSelected().getNetworkUniverse());
                setSelected(null);
            }
            refresh();
        }).width(150).build();
        deleteConfig.active = false;
        deleteConfig.visible = false;
        layout.addChild(deleteConfig, 4, 3, LayoutSettings.defaults().paddingTop(0).alignHorizontallyCenter());
        networkUniverse = new LabeledEditBox(this.font, xCenter, yCenter, 100, 20, Component.translatable("screen.artnetconfig.networkUniverse")).color(0xffffff).textOffsetY(-5).shadow(true);
        networkUniverse.visible = false;
        networkUniverse.active = false;
        layout.addChild(networkUniverse, 2, 2);
        universeEnabled = Checkbox.builder(Component.translatable("screen.artnetconfig.networkEnabled"), font)
                .pos(xCenter, yCenter)
                .build();
        universeEnabled.visible = false;
        universeEnabled.active = false;
        layout.addChild(this.universeEnabled, 2, 3);
        subnet = new LabeledEditBox(this.font, xCenter, yCenter, 100, 20, Component.translatable("screen.artnetconfig.subnet")).color(0xffffff).textOffsetY(-5).shadow(true);
        subnet.visible = false;
        subnet.active = false;
        layout.addChild(subnet, 3, 2);
        universe = new LabeledEditBox(this.font, xCenter, yCenter, 100, 20, Component.translatable("screen.artnetconfig.universe")).color(0xffffff).textOffsetY(-5).shadow(true);
        universe.visible = false;
        universe.active = false;
        layout.addChild(universe, 3, 3);
        layout.addChild(new CycleButton.Builder<Boolean>((enabled) ->
            Component.translatable("screen.artnetconfig.enabled", enabled ? "Yes" : "No")
        ).withValues(List.of(true, false)).displayOnlyValue().withInitialValue(enabled).create(xCenter, yCenter, 150, 20, Component.translatable("screen.artnetconfig.enabled"), (obj, val) -> {
            this.enabled = val;
        }), 5, 1);
        layout.addChild(new CycleButton.Builder<UUID>((networkId) ->
        {
            if (TheatricalClient.getArtNetManager().getKnownNetworks().containsKey(networkId)) {
                return Component.literal(TheatricalClient.getArtNetManager().getKnownNetworks().get(networkId));
            }
            return Component.literal("Unknown");
        }
        ).withValues(CycleButton.ValueListSupplier.create(Stream.concat(Stream.of(UUIDUtil.NULL),
                        TheatricalClient.getArtNetManager().getKnownNetworks().keySet().stream()).collect(Collectors.toList())))
                .displayOnlyValue().withInitialValue(networkId)
                .create(xCenter, yCenter, 150, 20,
                        Component.translatable("screen.artnetconfig.network"), (obj, val) -> {
                            this.networkId = val;
                        }), 5, 3);
//        layout.addChild(new Button.Builder(
//                ,
//                button -> {
//                    enabled = !enabled;
//                }).pos(xCenter + 40, yCenter + 150)
//                .size(100, 20)
//                .build()
//        );
        layout.addChild(
                new Button.Builder(Component.translatable("artneti.save"), button -> this.update())
                        .pos(xCenter + 40, yCenter + 200)
                        .size(150, 20)
                        .build(),
                6, 3
        );
        layout.addChild(
                new Button.Builder(Component.translatable("gui.back"), button -> {
                    this.minecraft.setScreen(this.lastScreen);
                })
                        .pos(xCenter + 40, yCenter + 200)
                        .size(150, 20)
                        .build(),
                6, 1
        );
        layout.arrangeElements();
        this.repositionElements();
        this.addRenderableWidget(configList);
        layout.visitWidgets(this::addRenderableWidget);
    }


    protected void repositionElements() {
        FrameLayout.alignInRectangle(this.layout, 0, this.height / 6 - 12, this.width, this.height, 0.5F, 0.0F);
    }

    protected void refresh(){
        configList.setEntries(universeConfigs);
    }

    private boolean saveCurrentSelection(){
        if(this.configList.getSelected() != null) {
            try {
                int newSubnet = Math.max(0, Math.min(Integer.parseInt(subnet.getValue().trim()), 15));
                int newUniverse = Math.max(0, Math.min(Integer.parseInt(universe.getValue().trim()), 15));
                int newAddress = Math.max(0, Integer.parseInt(networkUniverse.getValue().trim()));
                this.configList.getSelected().getConfig().subnet = newSubnet;
                this.configList.getSelected().getConfig().universe = newUniverse;
                this.configList.getSelected().getConfig().enabled = universeEnabled.selected();
                if (this.configList.getSelected().getNetworkUniverse() != newAddress) {
                    if (universeConfigs.containsKey(newAddress)) {
                        return false;
                    }
                    int oldAddress = this.configList.getSelected().getNetworkUniverse();
                    universeConfigs.put(newAddress, this.configList.getSelected().getConfig());
                    universeConfigs.remove(oldAddress);
                    refresh();
                    return true;
                } else {
                    universeConfigs.put(this.configList.getSelected().getNetworkUniverse(), this.configList.getSelected().getConfig());
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return false;
    }

    public void setSelected(ArtNetUniverseConfigurationList.Entry entry){
        int targetUniverse = entry != null ? entry.getNetworkUniverse() : -1;
        if(entry != null) {
            boolean refreshed = saveCurrentSelection();
            if (refreshed) {
                entry = this.configList.children().stream()
                        .filter(e -> e.getNetworkUniverse() == targetUniverse)
                        .findFirst()
                        .orElse(null);
            }
        }
        this.configList.setSelected(entry);
        if(entry != null) {
            networkUniverse.visible = true;
            networkUniverse.active = true;
            networkUniverse.setValue(Integer.toString(entry.getNetworkUniverse()));

            universe.visible = true;
            universe.active = true;
            universe.setValue(Integer.toString(entry.getConfig().getUniverse()));

            subnet.visible = true;
            subnet.active = true;
            subnet.setValue(Integer.toString(entry.getConfig().getSubnet()));

            universeEnabled.visible = true;
            universeEnabled.active = true;
            if (!universeEnabled.selected() && entry.getConfig().isEnabled()) {
                universeEnabled.onPress();
            } else if (universeEnabled.selected() && !entry.getConfig().isEnabled()) {
                universeEnabled.onPress();
            }
            deleteConfig.active = true;
            deleteConfig.visible = true;
        } else {
            networkUniverse.visible = false;
            networkUniverse.active = false;

            universe.visible = false;
            universe.active = false;

            subnet.visible = false;
            subnet.active = false;

            universeEnabled.visible = false;
            universeEnabled.active = false;
            deleteConfig.active = false;
            deleteConfig.visible = false;
        }
    }

    private void update(){
        try {
            saveCurrentSelection();
//            int[] oldUniverses = Arrays.copyOf(universe, 4);
//            for(int i = 0; i < universe.length; i++){
//                int val = getValueFor(i + 1);
//                universe[i] = val;
//                setValueFor(i + 1, val);
//            }
            String trimmedIp = ipAddressBox.getValue().trim();
            String prevIp = TheatricalConfig.INSTANCE.CLIENT.artNetIP != null
                    ? TheatricalConfig.INSTANCE.CLIENT.artNetIP.trim()
                    : "";
            boolean hasChangedIP = !Objects.equals(prevIp, trimmedIp);
            this.ipAddress = trimmedIp;
            TheatricalConfig.INSTANCE.CLIENT.artNetIP = trimmedIp;
            TheatricalConfig.INSTANCE.CLIENT.artnetEnabled = enabled;
            if(!Objects.equals(networkId, TheatricalClient.getArtNetManager().getNetworkId())) {
                TheatricalClient.getArtNetManager().setNetworkId(networkId);
            }
            TheatricalConfig.INSTANCE.CLIENT.universes = new ConcurrentHashMap<>(universeConfigs);
            ConfigHandler.INSTANCE.saveConfig(ConfigHandler.ConfigSide.CLIENT);
            boolean isInGame = Minecraft.getInstance().level != null;
            if(isInGame) {
                if (!enabled) {
                    TheatricalClient.getArtNetManager().shutdownClients();
                } else {
                    if (hasChangedIP) {
                        TheatricalClient.getArtNetManager().shutdownClients();
                    }
                    TheatricalArtNetClient client = TheatricalClient.getArtNetManager().getClient();
                    if (client != null) {
                        client.refreshSubscriptions();
                    }
                }
            }
            this.minecraft.setScreen(this.lastScreen);
//            new UpdateArtNetInterface(be.getBlockPos(), ipAddressBox.getValue(), universe).sendToServer();
        } catch(NumberFormatException ignored) {
            //We need a nicer way to show that this is invalid?
        }
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderLabels(guiGraphics);
    }


    private void renderLabels(GuiGraphics guiGraphics) {
//        renderLabel(guiGraphics, "screen.artnetconfig.universe", 0,15, 1);
//        renderLabel(guiGraphics, "screen.artnetconfig.universe", 0,15, 2);
//        renderLabel(guiGraphics, "screen.artnetconfig.universe", 0,15, 3);
//        renderLabel(guiGraphics, "screen.artnetconfig.universe", 0,15, 4);
//        renderLabel(guiGraphics, "artneti.ipAddress", 5,10);
//        if(!this.be.isOwnedByCurrentClient()){
//            renderLabel(guiGraphics, "artneti.notAuthorized", 5,75);
//        } else {
        if(TheatricalConfig.INSTANCE.CLIENT.artnetEnabled) {
            TheatricalArtNetClient client = TheatricalClient.getArtNetManager().getDefaultClientIfRunning();
            if (client != null && client.hasReceivedPacket()) {
                long inSeconds = Math.round((float) (System.currentTimeMillis() - client.getLastPacketMS()) / 1000);
                renderLabel(guiGraphics, "artneti.lastReceived", 80, ipAddressBox.getY() + 5, inSeconds);
            } else {
                renderLabel(guiGraphics, "artneti.notConnected", 80, ipAddressBox.getY() + 5);
            }
        }
//        }
    }

    private void renderLabel(GuiGraphics guiGraphics, String translationKey, int offSetX, int offSetY, Object... replacements){
        MutableComponent translatable = Component.translatable(translationKey, replacements);
        int centeredX = xCenter - (this.font.width(translatable) / 2) + offSetX;
        int minX = ipAddressBox != null ? ipAddressBox.getX() + ipAddressBox.getWidth() + 10 : centeredX;
        guiGraphics.drawString(font, translatable, Math.max(centeredX, minX), offSetY, 0xffffff, false);
    }

    @Override
    public void tick() {
//        this.dmxUniverse.tick();
//        this.ipAddress.tick();
    }
}