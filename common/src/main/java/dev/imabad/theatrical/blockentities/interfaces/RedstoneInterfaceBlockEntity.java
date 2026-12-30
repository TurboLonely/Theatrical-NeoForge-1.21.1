package dev.imabad.theatrical.blockentities.interfaces;

import ch.bildspur.artnet.rdm.RDMDeviceId;
import dev.imabad.theatrical.Constants;
import dev.imabad.theatrical.api.dmx.DMXConsumer;
import dev.imabad.theatrical.blockentities.BlockEntities;
import dev.imabad.theatrical.blockentities.ClientSyncBlockEntity;
import dev.imabad.theatrical.networks.TheatricalNetworkData;
import dev.imabad.theatrical.fixtures.Fixtures;
import dev.imabad.theatrical.util.RndUtils;
import dev.imabad.theatrical.util.UUIDUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Objects;
import java.util.Random;
import java.util.UUID;

public class RedstoneInterfaceBlockEntity extends ClientSyncBlockEntity implements DMXConsumer {

    private int channelStartPoint, dmxUniverse = 0;
    private int redstoneOutput = 0;
    private RDMDeviceId deviceId;
    private UUID networkId = UUIDUtil.NULL;

    public RedstoneInterfaceBlockEntity(BlockPos blockPos, BlockState blockState) {
        super(BlockEntities.REDSTONE_INTERFACE.get(), blockPos, blockState);
    }

    @Override
    public void write(CompoundTag compoundTag) {
        compoundTag.putInt("channelCount", 1);
        compoundTag.putInt("channelStartPoint", channelStartPoint);
        compoundTag.putInt("dmxUniverse", dmxUniverse);
        if(deviceId != null) {
            compoundTag.putByteArray("deviceId", deviceId.toBytes());
        }
        if(networkId != null){
            compoundTag.putUUID("network", networkId);
        }
    }

    @Override
    public void read(CompoundTag compoundTag) {
        UUID oldNetwork = this.networkId;
        int oldUniverse = this.dmxUniverse;
        boolean attachedServer = level != null && !level.isClientSide && level.getServer() != null;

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

    @Override
    public int getChannelCount() {
        return 1;
    }

    @Override
    public int getChannelStart() {
        return channelStartPoint;
    }

    @Override
    public int getUniverse() {
        return dmxUniverse;
    }

    public int getRedstoneOutput() {
        return redstoneOutput;
    }

    @Override
    public RDMDeviceId getDeviceId() {
        return deviceId;
    }

    @Override
    public int getDeviceTypeId() {
        return 0x04;
    }

    @Override
    public String getModelName() {
        return "Redstone Interface";
    }

    @Override
    public ResourceLocation getFixtureId() {
        return Fixtures.REDSTONE_INTERFACE.getId();
    }

    @Override
    public int getActivePersonality() {
        return 0;
    }

    @Override
    public UUID getNetworkId() {
        return networkId;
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
    public void consume(byte[] dmxValues) {
        int start = this.getChannelStart() > 0 ? this.getChannelStart() - 1 : 0;
        if (dmxValues == null || start < 0 || start + 1 > dmxValues.length) {
            return;
        }
        int newOutput = (int) Math.round(Mth.map((double) convertByteToInt(dmxValues[start]), 0, 255, 0, 15));
        if (newOutput != redstoneOutput) {
            redstoneOutput = newOutput;
            if (level != null) {
                level.updateNeighborsAt(getBlockPos(), getBlockState().getBlock());
            }
        }
    }
    public int convertByteToInt(byte val) {
        return Byte.toUnsignedInt(val);
    }

    public void setChannelStartPoint(int channelStartPoint) {
        this.channelStartPoint = channelStartPoint;
        this.setChanged();
        updateConsumer();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public void setUniverse(int universe) {
        if (this.dmxUniverse == universe) {
            return;
        }
        removeConsumer();
        this.dmxUniverse = universe;
        addConsumer();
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

    private void removeConsumer(){
        if (level == null || level.isClientSide || level.getServer() == null) return;
        var network = TheatricalNetworkData.getInstance(level.getServer().overworld()).getNetwork(networkId);
        if (network != null) {
            network.dmx().removeConsumer(this, getBlockPos());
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

    @Override
    public String getTranslationKey() {
        return "block.theatrical.redstone_interface";
    }

}
