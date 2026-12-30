package dev.imabad.theatrical.blockentities.light;

import ch.bildspur.artnet.rdm.RDMDeviceId;
import dev.imabad.theatrical.Constants;
import dev.imabad.theatrical.api.dmx.DMXConsumer;
import dev.imabad.theatrical.networks.TheatricalNetworkData;
import dev.imabad.theatrical.util.RndUtils;
import dev.imabad.theatrical.util.UUIDUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Objects;
import java.util.Random;
import java.util.UUID;

public abstract class BaseDMXConsumerLightBlockEntity extends BaseLightBlockEntity implements DMXConsumer {

    private int channelCount, channelStartPoint, dmxUniverse;
    private RDMDeviceId deviceId;
    private UUID networkId = UUIDUtil.NULL;

    public BaseDMXConsumerLightBlockEntity(BlockEntityType<?> blockEntityType, BlockPos blockPos, BlockState blockState) {
        super(blockEntityType, blockPos, blockState);
    }

    @Override
    public void write(CompoundTag compoundTag) {
        super.write(compoundTag);
        compoundTag.putInt("channelCount", channelCount);
        compoundTag.putInt("channelStartPoint", channelStartPoint);
        compoundTag.putInt("dmxUniverse", dmxUniverse);
        if(deviceId != null) {
            compoundTag.putByteArray("deviceId", deviceId.toBytes());
        }
        if (networkId != null) {
            compoundTag.putUUID("network", networkId);
        }
    }

    @Override
    public void read(CompoundTag compoundTag) {
        UUID oldNetwork = this.networkId;
        int oldUniverse = this.dmxUniverse;
        boolean attachedServer = level != null && !level.isClientSide && level.getServer() != null;

        super.read(compoundTag);
        if (compoundTag.contains("channelCount")) {
            channelCount = compoundTag.getInt("channelCount");
        }
        if (compoundTag.contains("channelStartPoint")) {
            channelStartPoint = compoundTag.getInt("channelStartPoint");
        }
        if(compoundTag.contains("dmxUniverse")){
            dmxUniverse = compoundTag.getInt("dmxUniverse");
        }
        if(compoundTag.contains("deviceId")){
            deviceId = new RDMDeviceId(compoundTag.getByteArray("deviceId"));
        }
        if(compoundTag.contains("network")){
            networkId = compoundTag.getUUID("network");
        }

        if (attachedServer && (!Objects.equals(oldNetwork, this.networkId) || oldUniverse != this.dmxUniverse)) {
            var oldNet = TheatricalNetworkData.getInstance(level.getServer().overworld()).getNetwork(oldNetwork);
            if (oldNet != null) {
                int newUniverse = this.dmxUniverse;
                this.dmxUniverse = oldUniverse;
                oldNet.dmx().removeConsumer(this, getBlockPos());
                this.dmxUniverse = newUniverse;
            }
            addConsumer();
        }
    }

    private void generateDeviceId(){
        byte[] bytes = new byte[4];
        if(level != null) {
            RndUtils.nextBytes(level.getRandom(), bytes);
        } else {
            new Random().nextBytes(bytes);
        }
        deviceId = new RDMDeviceId(Constants.MANUFACTURER_ID, bytes);
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public int getChannelCount() {
        return channelCount;
    }

    @Override
    public int getChannelStart() {
        return channelStartPoint;
    }

    @Override
    public int getUniverse() {
        return dmxUniverse;
    }

    @Override
    public RDMDeviceId getDeviceId() {
        return deviceId;
    }

    public UUID getNetworkId() {
        return networkId;
    }

    public void setUniverse(int dmxUniverse) {
        if(this.dmxUniverse == dmxUniverse){
            return;
        }
        removeConsumer();
        this.dmxUniverse = dmxUniverse;
        addConsumer();
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public void setChannelCount(int channelCount) {
        this.channelCount = channelCount;
    }

    public void setChannelStartPoint(int channelStartPoint) {
        if(this.channelStartPoint == channelStartPoint){
            return;
        }
        this.channelStartPoint = channelStartPoint;
        updateConsumer();
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }
    private void updateConsumer(){
        if (level == null || level.isClientSide || level.getServer() == null) return;
        var network = TheatricalNetworkData.getInstance(level.getServer().overworld()).getNetwork(networkId);
        if (network != null) {
            network.dmx().updateConsumer(this);
        }
    }
    private void removeConsumer(){
        if (level == null || level.isClientSide || level.getServer() == null) return;
        var network = TheatricalNetworkData.getInstance(level.getServer().overworld()).getNetwork(networkId);
        if (network != null) {
            network.dmx().removeConsumer(this, getBlockPos());
        }
    }
    private void addConsumer(){
        if (level == null || level.isClientSide || level.getServer() == null) return;
        var network = TheatricalNetworkData.getInstance(level.getServer().overworld()).getNetwork(networkId);
        if (network != null) {
            if(deviceId == null){
                generateDeviceId();
            }
            network.dmx().addConsumer(getBlockPos(), this);
        }
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        if(level != null && !level.isClientSide) {
            addConsumer();
        }
    }

    @Override
    public void setRemoved() {
        if(level != null && !level.isClientSide) {
            removeConsumer();
        }
        super.setRemoved();
    }

    public void setNetworkId(UUID networkId) {
        UUID safeId = networkId != null ? networkId : UUIDUtil.NULL;
        if (Objects.equals(safeId, this.networkId)) {
            return;
        }
        removeConsumer();
        this.networkId = safeId;
        addConsumer();
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }
}
