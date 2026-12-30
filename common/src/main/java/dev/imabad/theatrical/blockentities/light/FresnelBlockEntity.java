package dev.imabad.theatrical.blockentities.light;

import dev.imabad.theatrical.api.Fixture;
import dev.imabad.theatrical.api.FocusableFixture;
import dev.imabad.theatrical.blockentities.BlockEntities;
import dev.imabad.theatrical.blocks.light.BaseLightBlock;
import dev.imabad.theatrical.fixtures.Fixtures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class FresnelBlockEntity extends BaseDMXConsumerLightBlockEntity implements FocusableFixture {

    @Nullable
    private Entity trackingEntity;

    public FresnelBlockEntity(BlockPos pos, BlockState state) {
        super(BlockEntities.LED_FRESNEL.get(), pos, state);
        setChannelCount(4);
    }

    @Override
    public Fixture getFixture() {
        return Fixtures.LED_FRESNEL.get();
    }

    @Override
    public void tick() {
        if (trackingEntity == null || level == null || level.isClientSide()) {
            return;
        }
        if (!trackingEntity.isAlive() || trackingEntity.isRemoved() || trackingEntity.level() != this.level) {
            trackingEntity = null;
            return;
        }
        double cx = getOwnerPos().getX() + 0.5;
        double cy = getOwnerPos().getY() + 0.5;
        double cz = getOwnerPos().getZ() + 0.5;
        double dx = cx - trackingEntity.getX();
        double dz = cz - trackingEntity.getZ();
        double horizDist = Math.hypot(dx, dz);
        double height = cy - trackingEntity.getEyeY();
        int calculatedTilt = -(int) Math.round(Math.toDegrees(Math.atan2(height, horizDist)));

        Direction facing = getBlockState().getValue(BaseLightBlock.FACING);
        int baseRot = (int) (facing.getAxis() == Direction.Axis.X
                ? facing.toYRot()
                : facing.getOpposite().toYRot());
        int targetPan = baseRot - (int) Math.round(Math.toDegrees(Math.atan2(dx, dz)));
        while (targetPan < -180) targetPan += 360;
        while (targetPan > 180) targetPan -= 360;

        if (this.pan != targetPan || this.tilt != calculatedTilt) {
            setPan(targetPan);
            setTilt(calculatedTilt);
            markAsDirty();
        }
    }

    @Override
    public int getFocus() {
        return 1;
    }

    @Override
    public void consume(byte[] dmxValues) {
        int start = this.getChannelStart() > 0 ? this.getChannelStart() - 1 : 0;
        if (dmxValues == null || start < 0 || start + 4 > dmxValues.length) {
            return;
        }
        int newIntensity = convertByteToInt(dmxValues[start]);
        int newRed = convertByteToInt(dmxValues[start + 1]);
        int newGreen = convertByteToInt(dmxValues[start + 2]);
        int newBlue = convertByteToInt(dmxValues[start + 3]);
        if (intensity != newIntensity || red != newRed || green != newGreen || blue != newBlue) {
            this.storePrev();
            intensity = newIntensity;
            red = newRed;
            green = newGreen;
            blue = newBlue;
            if (level != null) {
                level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
            setChanged();
        }
    }

    @Override
    public int getDeviceTypeId() {
        return 0x02;
    }

    @Override
    public String getModelName() {
        return "LED Fresnel";
    }

    @Override
    public ResourceLocation getFixtureId() {
        return Fixtures.LED_FRESNEL.getId();
    }

    @Override
    public int getActivePersonality() {
        return 0;
    }

    @Override
    public String getTranslationKey() {
        return "block.theatrical.led_fresnel";
    }

    public int convertByteToInt(byte val) {
        return Byte.toUnsignedInt(val);
    }

    @Override
    public void setTrackingEntity(@Nullable Entity entity) {
        this.trackingEntity = entity;
    }

    @Override
    public @Nullable Entity getTrackingEntity() {
        return trackingEntity;
    }
}
