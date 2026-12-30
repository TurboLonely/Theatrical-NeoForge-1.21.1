package dev.imabad.theatrical.blockentities.interfaces;

import dev.imabad.theatrical.api.dmx.BelongsToNetwork;
import dev.imabad.theatrical.blockentities.BlockEntities;
import dev.imabad.theatrical.blockentities.ClientSyncBlockEntity;
import dev.imabad.theatrical.config.TheatricalConfig;
import dev.imabad.theatrical.networks.TheatricalNetworkData;
import dev.imabad.theatrical.util.UUIDUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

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
        dev.imabad.theatrical.client.dmx.ArtNetInterfaceClientHelper.clientTick(tile);
    }

    public byte[] getLastSentDmx() {
        return lastSentDmx;
    }

    public void setLastSentDmx(byte[] lastSentDmx) {
        this.lastSentDmx = lastSentDmx;
    }

    public long getLastCheckedPacketMs() {
        return lastCheckedPacketMs;
    }

    public void setLastCheckedPacketMs(long lastCheckedPacketMs) {
        this.lastCheckedPacketMs = lastCheckedPacketMs;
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
                dmxData.dmx().getConsumersInRange(universe, level.dimension(), getBlockPos(), TheatricalConfig.INSTANCE.COMMON.wirelessDMXRadius)
                        .forEach(dmxConsumer -> dmxConsumer.consume(data));
            }
        }
    }

    public boolean isOwnedByCurrentClient() {
        if (level == null || !level.isClientSide) {
            return false;
        }
        return dev.imabad.theatrical.client.dmx.ArtNetInterfaceClientHelper.isOwnedByCurrentClient(ownerUUID);
    }

    public boolean hasReceivedPacket() {
        if (level != null && level.isClientSide) {
            return dev.imabad.theatrical.client.dmx.ArtNetInterfaceClientHelper.hasReceivedPacket(this.ip);
        }
        return false;
    }

    public long getLastReceivedPacket() {
        if (level != null && level.isClientSide) {
            return dev.imabad.theatrical.client.dmx.ArtNetInterfaceClientHelper.getLastReceivedPacket(this.ip);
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
        this.subnet = (dmxUniverse >> 4) & 0x0F;
        this.lastSentDmx = null;
        this.lastCheckedPacketMs = 0;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }
}
