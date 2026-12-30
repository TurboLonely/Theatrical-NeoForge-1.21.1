package dev.imabad.theatrical.blockentities.control;

import dev.imabad.theatrical.api.dmx.BelongsToNetwork;
import dev.imabad.theatrical.api.dmx.DMXConsumer;
import dev.imabad.theatrical.blockentities.BlockEntities;
import dev.imabad.theatrical.blockentities.ClientSyncBlockEntity;
import dev.imabad.theatrical.networks.TheatricalNetworkData;
import dev.imabad.theatrical.util.UUIDUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

public class BasicLightingDeskBlockEntity extends ClientSyncBlockEntity implements BelongsToNetwork {
    public static class StoredCue {
        private byte[] faders;
        private int fadeInTicks;
        private int fadeOutTicks;

        public StoredCue() {}

        public StoredCue(byte[] faders, int fadeInTicks, int fadeOutTicks) {
            this.faders = faders;
            this.fadeInTicks = fadeInTicks;
            this.fadeOutTicks = fadeOutTicks;
        }

        public CompoundTag toNBT() {
            CompoundTag compoundNBT = new CompoundTag();
            compoundNBT.putByteArray("faders", faders);
            compoundNBT.putInt("fadeIn", fadeInTicks);
            compoundNBT.putInt("fadeOut", fadeOutTicks);
            return compoundNBT;
        }

        public StoredCue fromNBT(CompoundTag nbt) {
            byte[] loaded = nbt.getByteArray("faders");
            this.faders = loaded.length == 12 ? loaded : Arrays.copyOf(loaded, 12);
            this.fadeInTicks = nbt.getInt("fadeIn");
            this.fadeOutTicks = nbt.getInt("fadeOut");
            return this;
        }

        public byte[] getFaders() {
            return faders;
        }

        public int getFadeInTicks() {
            return fadeInTicks;
        }

        public int getFadeOutTicks() {
            return fadeOutTicks;
        }
    }

    /** Reused output buffer; consumers read only the channels they need. */
    private final byte[] dmxOutput = new byte[512];
    private byte[] faders = new byte[12];
    private final float[] fadeAccumulator = new float[12];
    private int currentStep = 0;
    private HashMap<Integer, StoredCue> storedSteps = new HashMap<>();
    private StoredCue activeCue;

    private boolean isRunMode = false;
    private int fadeInTicks = 0;
    private int fadeOutTicks = 0;

    private int fadeInTicksRemaining = 0;
    private int fadeOutTicksRemaining = 0;
    private float[] perTickOut, perTickIn;
    private boolean isFadingOut = false;
    private byte grandMaster = -1;

    private UUID networkId = UUIDUtil.NULL;
    private int universe = 0;

    /** Only broadcast DMX + client NBT sync when desk state actually changed or is actively fading. */
    private boolean dmxDirty = true;
    private boolean clientSyncDirty = false;

    public BasicLightingDeskBlockEntity(BlockPos blockPos, BlockState blockState) {
        super(BlockEntities.BASIC_LIGHTING_DESK.get(), blockPos, blockState);
    }

    public static <T extends BlockEntity> void tick(Level level, BlockPos pos, BlockState state, T be) {
        if (level.isClientSide) {
            return;
        }
        if (be instanceof BasicLightingDeskBlockEntity beL) {
            beL.tick();
        }
    }

    public void tick() {
        boolean fading = false;
        if (isFadingOut) {
            if (fadeOutTicksRemaining > 0) {
                fadeOutTicksRemaining--;
                this.doFadeTickOut();
                fading = true;
                if (fadeOutTicksRemaining == 0) {
                    isFadingOut = false;
                    if (fadeInTicksRemaining > 0) {
                        Arrays.fill(fadeAccumulator, 0f);
                    } else if (activeCue != null) {
                        System.arraycopy(activeCue.getFaders(), 0, this.faders, 0, Math.min(this.faders.length, activeCue.getFaders().length));
                        setChanged();
                    }
                }
            } else {
                isFadingOut = false;
            }
        } else if (fadeInTicksRemaining > 0) {
            fadeInTicksRemaining--;
            this.doFadeTickIn();
            fading = true;
            if (fadeInTicksRemaining == 0 && activeCue != null) {
                System.arraycopy(activeCue.getFaders(), 0, this.faders, 0, Math.min(this.faders.length, activeCue.getFaders().length));
                setChanged();
            }
        }

        if (fading) {
            dmxDirty = true;
            clientSyncDirty = true;
        }

        if (dmxDirty) {
            dmxDirty = false;
            byte[] dmx = dmxOutput;
            Arrays.fill(dmx, 0, faders.length, (byte) 0);
            float gmScale = convertByteToInt(grandMaster) / 255F;
            for (int i = 0; i < faders.length; i++) {
                dmx[i] = (byte) Math.round(convertByteToInt(faders[i]) * gmScale);
            }
            update(dmx);
        }

        if (clientSyncDirty && level != null) {
            clientSyncDirty = false;
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public void update(byte[] data) {
        if (level != null && level.getServer() != null && networkId != null && !UUIDUtil.NULL.equals(networkId)) {
            var network = TheatricalNetworkData.getInstance(level.getServer().overworld()).getNetwork(networkId);
            if (network != null) {
                Collection<DMXConsumer> consumers = network.dmx().getConsumers(universe);
                if (consumers != null) {
                    for (DMXConsumer consumer : consumers) {
                        consumer.consume(data);
                    }
                }
            }
        }
    }

    public float convertByteToInt(byte val) {
        return Byte.toUnsignedInt(val);
    }

    public byte[] getFaders() {
        return this.faders;
    }

    @Override
    public void write(CompoundTag compoundTag) {
        if (compoundTag == null) {
            compoundTag = new CompoundTag();
        }
        compoundTag.putByteArray("faders", faders);
        CompoundTag compoundNBT = new CompoundTag();
        for (Map.Entry<Integer, StoredCue> entry : storedSteps.entrySet()) {
            compoundNBT.put(Integer.toString(entry.getKey()), entry.getValue().toNBT());
        }
        compoundTag.put("storedSteps", compoundNBT);
        compoundTag.putInt("currentStep", currentStep);
        compoundTag.putByte("grandMaster", grandMaster);
        compoundTag.putBoolean("isRunMode", isRunMode);
        compoundTag.putInt("fadeInTicks", fadeInTicks);
        compoundTag.putInt("fadeOutTicks", fadeOutTicks);
        if (networkId != null) {
            compoundTag.putUUID("network", networkId);
        }
        compoundTag.putInt("universe", universe);
    }

    @Override
    public void read(CompoundTag compoundTag) {
        if (compoundTag.contains("faders")) {
            byte[] loaded = compoundTag.getByteArray("faders");
            faders = loaded.length == 12 ? loaded : Arrays.copyOf(loaded, 12);
        }
        if (compoundTag.contains("storedSteps")) {
            storedSteps = new HashMap<>();
            CompoundTag compoundNBT = compoundTag.getCompound("storedSteps");
            for (String key : compoundNBT.getAllKeys()) {
                try {
                    int stepNumber = Integer.parseInt(key);
                    storedSteps.put(stepNumber, new StoredCue().fromNBT(compoundNBT.getCompound(key)));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (compoundTag.contains("currentStep")) {
            currentStep = compoundTag.getInt("currentStep");
        }
        if (compoundTag.contains("grandMaster")) {
            grandMaster = compoundTag.getByte("grandMaster");
        }
        if (compoundTag.contains("isRunMode")) {
            isRunMode = compoundTag.getBoolean("isRunMode");
        }
        if (compoundTag.contains("fadeInTicks")) {
            fadeInTicks = compoundTag.getInt("fadeInTicks");
        }
        if (compoundTag.contains("fadeOutTicks")) {
            fadeOutTicks = compoundTag.getInt("fadeOutTicks");
        }
        if (compoundTag.contains("network")) {
            networkId = compoundTag.getUUID("network");
        }
        if (compoundTag.contains("universe")) {
            universe = compoundTag.getInt("universe");
        }
        dmxDirty = true;
    }

    private void markDeskChanged(boolean affectsDmx) {
        setChanged();
        if (affectsDmx) {
            dmxDirty = true;
        }
        clientSyncDirty = true;
    }

    public void setFaders(byte[] faders) {
        this.faders = faders.length == 12 ? Arrays.copyOf(faders, 12) : Arrays.copyOf(faders, 12);
        markDeskChanged(true);
    }

    public void setFader(int fader, int value) {
        int clamped = Mth.clamp(value, 0, 255);
        if (fader == -1) {
            this.grandMaster = (byte) clamped;
            markDeskChanged(true);
        } else if (fader >= 0 && fader < this.faders.length) {
            this.faders[fader] = (byte) clamped;
            markDeskChanged(true);
        }
    }

    public int getCurrentStep() {
        return currentStep;
    }

    public byte getGrandMaster() {
        return grandMaster;
    }

    public boolean isRunMode() {
        return isRunMode;
    }

    public void toggleMode() {
        this.isRunMode = !this.isRunMode;
        if (this.isRunMode && !this.storedSteps.isEmpty() && !this.storedSteps.containsKey(this.currentStep)) {
            this.currentStep = this.getFirst();
        }
        markDeskChanged(false);
    }

    public void clickButton() {
        if (isRunMode()) {
            this.recallNextStep();
        } else {
            this.storeCurrentFaders();
        }
    }

    public void moveForward() {
        if (isRunMode) {
            this.currentStep = this.getNextStep();
            markDeskChanged(false);
        } else {
            this.currentStep++;
            if (this.storedSteps.containsKey(this.currentStep)) {
                setFaders(storedSteps.get(this.currentStep).getFaders());
            } else {
                markDeskChanged(false);
            }
        }
    }

    public void moveBack() {
        if (this.isRunMode) {
            this.currentStep = this.getPreviousStep();
            markDeskChanged(false);
        } else {
            if (this.currentStep - 1 < 0) {
                return;
            }
            this.currentStep--;
            if (this.storedSteps.containsKey(this.currentStep)) {
                setFaders(storedSteps.get(this.currentStep).getFaders());
            } else {
                markDeskChanged(false);
            }
        }
    }

    public HashMap<Integer, StoredCue> getStoredSteps() {
        return storedSteps;
    }

    private void doFadeTickIn() {
        for (int i = 0; i < faders.length; i++) {
            fadeAccumulator[i] = Mth.clamp(fadeAccumulator[i] - perTickIn[i], 0f, 255f);
            this.faders[i] = (byte) Math.round(fadeAccumulator[i]);
        }
    }

    private void doFadeTickOut() {
        for (int i = 0; i < faders.length; i++) {
            fadeAccumulator[i] = Mth.clamp(fadeAccumulator[i] - perTickOut[i], 0f, 255f);
            this.faders[i] = (byte) Math.round(fadeAccumulator[i]);
        }
    }

    private void recallNextStep() {
        if (this.storedSteps.isEmpty() || !this.storedSteps.containsKey(this.currentStep)) {
            return;
        }
        StoredCue previousCue = activeCue;
        StoredCue storedCue = storedSteps.get(this.currentStep);
        this.isFadingOut = false;
        this.fadeOutTicksRemaining = 0;
        this.fadeInTicksRemaining = 0;

        for (int i = 0; i < faders.length; i++) {
            fadeAccumulator[i] = convertByteToInt(faders[i]);
        }

        if (previousCue != null && previousCue.fadeOutTicks > 0) {
            this.isFadingOut = true;
            this.fadeOutTicksRemaining = previousCue.getFadeOutTicks();
            this.perTickOut = new float[faders.length];
            for (int i = 0; i < faders.length; i++) {
                this.perTickOut[i] = convertByteToInt(faders[i]) / fadeOutTicksRemaining;
            }
        }
        if (storedCue.fadeInTicks > 0) {
            this.fadeInTicksRemaining = storedCue.getFadeInTicks();
            this.perTickIn = new float[faders.length];
            for (int i = 0; i < faders.length; i++) {
                float target = convertByteToInt(storedCue.getFaders()[i]);
                if (isFadingOut) {
                    this.perTickIn[i] = -target / fadeInTicksRemaining;
                } else {
                    this.perTickIn[i] = (convertByteToInt(faders[i]) - target) / fadeInTicksRemaining;
                }
            }
        } else if (!isFadingOut) {
            setFaders(storedCue.getFaders());
        }
        activeCue = storedCue;
        this.currentStep = getNextStep();
        markDeskChanged(true);
    }

    private Integer getFirst() {
        return this.storedSteps.keySet().stream().min(Integer::compareTo).orElse(0);
    }

    private Integer getNextStep() {
        if (!this.storedSteps.isEmpty()) {
            Optional<Integer> nextSteps = this.storedSteps.keySet().stream().filter(integer -> integer > this.currentStep).min(Integer::compareTo);
            return nextSteps.orElseGet(this::getFirst);
        }
        return currentStep;
    }

    private Integer getPreviousStep() {
        if (!this.storedSteps.isEmpty()) {
            Optional<Integer> prevSteps = this.storedSteps.keySet().stream().filter(integer -> integer < this.currentStep).max(Comparator.naturalOrder());
            return prevSteps.orElseGet(() -> this.storedSteps.keySet().stream().max(Comparator.naturalOrder()).orElse(currentStep));
        }
        return currentStep;
    }

    private void storeCurrentFaders() {
        StoredCue storedCue = new StoredCue(Arrays.copyOf(faders, faders.length), this.fadeInTicks, this.fadeOutTicks);
        storedSteps.put(this.currentStep, storedCue);
        this.currentStep++;
        markDeskChanged(false);
    }

    public int getFadeInTicks() {
        return fadeInTicks;
    }

    public void setFadeInTicks(int fadeInTicks) {
        this.fadeInTicks = Math.max(0, fadeInTicks);
        markDeskChanged(false);
    }

    public int getFadeOutTicks() {
        return fadeOutTicks;
    }

    public void setFadeOutTicks(int fadeOutTicks) {
        this.fadeOutTicks = Math.max(0, fadeOutTicks);
        markDeskChanged(false);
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
        markDeskChanged(true);
    }
}
