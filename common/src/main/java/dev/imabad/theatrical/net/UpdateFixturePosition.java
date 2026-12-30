package dev.imabad.theatrical.net;

import dev.architectury.networking.NetworkManager;
import dev.imabad.theatrical.Theatrical;
import dev.imabad.theatrical.api.dmx.BelongsToNetwork;
import dev.imabad.theatrical.blockentities.light.BaseLightBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

public record UpdateFixturePosition(BlockPos pos, int tilt, int pan) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<UpdateFixturePosition> TYPE
            = new CustomPacketPayload.Type<>(Theatrical.location("update_fixture_position"));

    public static final StreamCodec<RegistryFriendlyByteBuf, UpdateFixturePosition> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            UpdateFixturePosition::pos,
            ByteBufCodecs.INT,
            UpdateFixturePosition::tilt,
            ByteBufCodecs.INT,
            UpdateFixturePosition::pan,
            UpdateFixturePosition::new
    );

    public void handle(NetworkManager.PacketContext context) {
        context.queue(() -> {
            Player player = context.getPlayer();
            if (player == null) {
                return;
            }
            Level level = player.level();
            if (!level.isLoaded(pos)) {
                return;
            }
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof BaseLightBlockEntity baseLightBlockEntity) {
                var netId = be instanceof BelongsToNetwork belongs ? belongs.getNetworkId() : null;
                if (!UpdateDMXFixture.canConfigure(player, level, pos, netId)) {
                    return;
                }
                baseLightBlockEntity.setPan(Math.max(-360, Math.min(pan, 360)));
                baseLightBlockEntity.setTilt(Math.max(-360, Math.min(tilt, 360)));
                baseLightBlockEntity.setChanged();
                level.sendBlockUpdated(pos, baseLightBlockEntity.getBlockState(), baseLightBlockEntity.getBlockState(), Block.UPDATE_CLIENTS);
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
