package dev.imabad.theatrical.blockentities.light;

import dev.imabad.theatrical.api.Fixture;
import dev.imabad.theatrical.blockentities.BlockEntities;
import dev.imabad.theatrical.blocks.light.MovingWashBlock;
import dev.imabad.theatrical.fixtures.Fixtures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;

public class MovingWashBlockEntity extends BaseDMXConsumerLightBlockEntity {
    public MovingWashBlockEntity(BlockEntityType<?> blockEntityType, BlockPos blockPos, BlockState blockState) {
        super(blockEntityType, blockPos, blockState);
        setChannelCount(7);
    }

    public MovingWashBlockEntity(BlockPos pos, BlockState state) {
        this(BlockEntities.MOVING_WASH.get(), pos, state);
    }
    @Override
    public Fixture getFixture() {
        return Fixtures.MOVING_WASH.get();
    }

    @Override
    public void consume(byte[] dmxValues) {
        int start = this.getChannelStart() > 0 ? this.getChannelStart() - 1 : 0;
        if (dmxValues == null || start < 0 || start + 7 > dmxValues.length) {
            return;
        }
        int newIntensity = convertByteToInt(dmxValues[start]);
        int newRed = convertByteToInt(dmxValues[start + 1]);
        int newGreen = convertByteToInt(dmxValues[start + 2]);
        int newBlue = convertByteToInt(dmxValues[start + 3]);
        int newFocus = convertByteToInt(dmxValues[start + 4]);
        int newPan = (int) ((convertByteToInt(dmxValues[start + 5]) * 360) / 255f) - 180;
        int newTilt = (int) ((convertByteToInt(dmxValues[start + 6]) * 270) / 255F) - 225;
        if (intensity != newIntensity || red != newRed || green != newGreen || blue != newBlue
                || focus != newFocus || pan != newPan || tilt != newTilt) {
            this.storePrev();
            intensity = newIntensity;
            red = newRed;
            green = newGreen;
            blue = newBlue;
            focus = newFocus;
            pan = newPan;
            tilt = newTilt;
            if (level != null) {
                level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
            setChanged();
        }
    }

    @Override
    public int getDeviceTypeId() {
        return 0x01;
    }

    @Override
    public String getModelName() {
        return "Moving Wash";
    }

    @Override
    public ResourceLocation getFixtureId() {
        return Fixtures.MOVING_WASH.getId();
    }

    @Override
    public int getActivePersonality() {
        return 0;
    }

    public int convertByteToInt(byte val) {
        return Byte.toUnsignedInt(val);
    }
    @Override
    public boolean isUpsideDown() {
        return getBlockState().getValue(MovingWashBlock.HANGING) && getBlockState().getValue(MovingWashBlock.HANG_DIRECTION) == Direction.UP;
    }

    @Override
    public int getBasePan() {
        return 0;
    }

    @Override
    public String getTranslationKey() {
        return "block.theatrical.moving_wash";
    }
}
