package dev.imabad.theatrical.blockentities.interfaces;

import dev.architectury.networking.NetworkManager;
import dev.imabad.theatrical.TheatricalClient;
import dev.imabad.theatrical.api.dmx.BelongsToNetwork;
import dev.imabad.theatrical.blockentities.BlockEntities;
import dev.imabad.theatrical.blockentities.ClientSyncBlockEntity;
import dev.imabad.theatrical.client.dmx.ArtNetManager;
import dev.imabad.theatrical.client.dmx.TheatricalArtNetClient;
import dev.imabad.theatrical.config.TheatricalConfig;
import dev.imabad.theatrical.net.artnet.SendArtNetData;
import dev.imabad.theatrical.networks.TheatricalNetworkData;
import dev.imabad.theatrical.util.UUIDUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

public class ArtNetInterfaceBlockEntity extends ClientSyncBlockEntity implements BelongsToNetwork {
    private int subnet;
    private int universe;
    private String ip = "127.0.0.1";
    private UUID networkId = UUIDUtil.NULL;
    @Nullable
    private UUID ownerUUID;

    private byte[] lastSentDmx;
    private long lastCheckedPacketMs = 0;

    public ArtNetInterfaceBlockEntity(BlockPos blockPos, BlockState blockState) {
        super(BlockEntities.ART_NET_INTERFACE.get(), blockPos, blockState);
    }

    public static <T extends BlockEntity> void tick(Level level, BlockPos pos, BlockState state, T be) {
        if (!level.isClientSide || !(be instanceof ArtNetInterfaceBlockEntity tile)) {
            return;
        }
        tile.clientTick();
    }

    private void clientTick() {
        if (!isOwnedByCurrentClient()) {
            return;
        }
        if (networkId == null || UUIDUtil.NULL.equals(networkId)) {
            return;
        }
        if (Minecraft.getInstance().getConnection() == null) {
            return;
        }
        ArtNetManager manager = TheatricalClient.getArtNetManager();
        if (manager == null) {
            return;
        }
        TheatricalArtNetClient client = manager.getClient(this.ip);
        if (client == null || !client.isRunning() || !client.hasReceivedPacket()) {
            return;
        }
        // Avoid duplicate forwarding if the global Art-Net client already forwards this exact universe to the same network.
        if (client == manager.getDefaultClientIfRunning()
                && TheatricalConfig.INSTANCE.CLIENT.artnetEnabled
                && Objects.equals(this.networkId, manager.getNetworkId())
                && client.getNetworkUniverse(this.subnet, this.universe) == this.universe) {
            return;
        }
        long packetMs = client.getLastPacketMS();
        if (packetMs == lastCheckedPacketMs) {
            return;
        }
        lastCheckedPacketMs = packetMs;
        byte[] data = client.readDmxData(this.subnet, this.universe);
        if (data == null || data.length == 0) {
            return;
        }
        if (lastSentDmx != null && Arrays.equals(lastSentDmx, data)) {
            return;
        }
        byte[] copy = Arrays.copyOf(data, data.length);
        lastSentDmx = copy;
        NetworkManager.sendToServer(new SendArtNetData(this.networkId, this.universe, copy));
    }

    @Override
    public void write(CompoundTag compoundTag) {
        compoundTag.putString("ip", ip != null ? ip : "127.0.0.1");
        compoundTag.putInt("subnet", subnet);
        compoundTag.putInt("universe", universe);
        if (networkId != null) {
            compoundTag.putUUID("networkId", networkId);
        }
        if (ownerUUID != null) {
            compoundTag.putUUID("ownerUUID", ownerUUID);
        }
    }

    @Override
    public void read(CompoundTag compoundTag) {
        if (compoundTag.contains("ip")) {
            this.ip = compoundTag.getString("ip");
        }
        this.subnet = compoundTag.getInt("subnet");
        this.universe = compoundTag.getInt("universe");
        if (compoundTag.contains("networkId")) {
            this.networkId = compoundTag.getUUID("networkId");
        }
        if (compoundTag.contains("ownerUUID")) {
            this.ownerUUID = compoundTag.getUUID("ownerUUID");
        }
    }

    public void update(byte[] data) {
        if (level != null && level.getServer() != null) {
            var dmxData = TheatricalNetworkData.getInstance(level.getServer().overworld()).getNetwork(networkId);
            if (dmxData != null) {
                dmxData.dmx().getConsumersInRange(universe, getBlockPos(), TheatricalConfig.INSTANCE.COMMON.wirelessDMXRadius)
                        .forEach(dmxConsumer -> dmxConsumer.consume(data));
            }
        }
    }

    public boolean isOwnedByCurrentClient() {
        if (level == null || !level.isClientSide) {
            return false;
        }
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        return ownerUUID == null || ownerUUID.equals(player.getUUID());
    }

    public boolean hasReceivedPacket() {
        if (level != null && level.isClientSide) {
            ArtNetManager manager = TheatricalClient.getArtNetManager();
            if (manager == null) {
                return false;
            }
            TheatricalArtNetClient client = manager.getClient(this.ip);
            return client != null && client.hasReceivedPacket();
        }
        return false;
    }

    public long getLastReceivedPacket() {
        if (level != null && level.isClientSide) {
            ArtNetManager manager = TheatricalClient.getArtNetManager();
            if (manager == null) {
                return 0;
            }
            TheatricalArtNetClient client = manager.getClient(this.ip);
            return client != null ? client.getLastPacketMS() : 0;
        }
        return 0;
    }

    public int getSubnet() {
        return subnet;
    }

    public int getUniverse() {
        return universe;
    }

    public String getIp() {
        return ip;
    }

    @Nullable
    public UUID getOwnerUUID() {
        return ownerUUID;
    }

    public void setOwnerUUID(@Nullable UUID ownerUUID) {
        this.ownerUUID = ownerUUID;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public UUID getNetworkId() {
        return networkId;
    }

    @Override
    public void setNetworkId(UUID newNetworkId) {
        UUID safeId = newNetworkId != null ? newNetworkId : UUIDUtil.NULL;
        if (Objects.equals(safeId, this.networkId)) {
            return;
        }
        this.networkId = safeId;
        this.lastSentDmx = null;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public void updateConfig(String ipAddress, int dmxUniverse) {
        this.ip = ipAddress;
        this.universe = dmxUniverse;
        this.lastSentDmx = null;
        this.lastCheckedPacketMs = 0;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }
}
