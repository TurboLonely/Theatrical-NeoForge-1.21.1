package dev.imabad.theatrical.net;

import dev.architectury.networking.NetworkManager;
import dev.imabad.theatrical.Theatrical;
import dev.imabad.theatrical.blockentities.interfaces.RedstoneInterfaceBlockEntity;
import dev.imabad.theatrical.blockentities.light.BaseDMXConsumerLightBlockEntity;
import dev.imabad.theatrical.networks.TheatricalNetwork;
import dev.imabad.theatrical.networks.TheatricalNetworkData;
import dev.imabad.theatrical.util.UUIDUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.UUID;

public record UpdateDMXFixture(BlockPos pos, int dmxAddress, int dmxUniverse) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<UpdateDMXFixture> TYPE =
            new CustomPacketPayload.Type<>(Theatrical.location("update_dmx_fixture"));

    public static final StreamCodec<RegistryFriendlyByteBuf, UpdateDMXFixture> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            UpdateDMXFixture::pos,
            ByteBufCodecs.INT,
            UpdateDMXFixture::dmxAddress,
            ByteBufCodecs.INT,
            UpdateDMXFixture::dmxUniverse,
            UpdateDMXFixture::new
    );

    static boolean canConfigure(Player player, Level level, BlockPos pos, UUID networkId) {
        if (player == null || level == null || level.getServer() == null || !level.isLoaded(pos)) {
            return false;
        }
        if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64.0 * 64.0) {
            return false;
        }
        if (networkId == null || UUIDUtil.NULL.equals(networkId)) {
            return true;
        }
        if (player.hasPermissions(level.getServer().getOperatorUserPermissionLevel())) {
            return true;
        }
        TheatricalNetwork network = TheatricalNetworkData.getInstance(level.getServer().overworld()).getNetwork(networkId);
        return network == null || network.members().isMember(player.getUUID());
    }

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
            int clampedAddress = Math.max(0, Math.min(dmxAddress, 512));
            int clampedUniverse = Math.max(0, Math.min(dmxUniverse, 32767));
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof BaseDMXConsumerLightBlockEntity dmxConsumerLightBlock) {
                if (!canConfigure(player, level, pos, dmxConsumerLightBlock.getNetworkId())) {
                    return;
                }
                dmxConsumerLightBlock.setChannelStartPoint(clampedAddress);
                dmxConsumerLightBlock.setUniverse(clampedUniverse);
            } else if (be instanceof RedstoneInterfaceBlockEntity redstoneInterfaceBlockEntity) {
                if (!canConfigure(player, level, pos, redstoneInterfaceBlockEntity.getNetworkId())) {
                    return;
                }
                redstoneInterfaceBlockEntity.setChannelStartPoint(clampedAddress);
                redstoneInterfaceBlockEntity.setUniverse(clampedUniverse);
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
