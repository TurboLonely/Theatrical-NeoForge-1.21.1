package dev.imabad.theatrical.net;

import dev.architectury.networking.NetworkManager;
import dev.imabad.theatrical.Theatrical;
import dev.imabad.theatrical.blockentities.interfaces.ArtNetInterfaceBlockEntity;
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

public record UpdateArtNetInterface(BlockPos pos, String ipAddress, int dmxUniverse) implements CustomPacketPayload {

    public static final Type<UpdateArtNetInterface> TYPE =
            new Type<>(Theatrical.location("update_artnet_interface"));

    public static final StreamCodec<RegistryFriendlyByteBuf, UpdateArtNetInterface> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            UpdateArtNetInterface::pos,
            ByteBufCodecs.STRING_UTF8,
            UpdateArtNetInterface::ipAddress,
            ByteBufCodecs.INT,
            UpdateArtNetInterface::dmxUniverse,
            UpdateArtNetInterface::new
    );

    public void handle(NetworkManager.PacketContext context) {
        context.queue(() -> {
            Player player = context.getPlayer();
            if (player == null) {
                return;
            }
            Level level = player.level();
            if (level.getServer() == null || !level.isLoaded(pos)) {
                return;
            }
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64.0 * 64.0) {
                return;
            }
            BlockEntity be = level.getBlockEntity(pos);
            if (!(be instanceof ArtNetInterfaceBlockEntity interfaceBE)) {
                return;
            }
            boolean isOwner = interfaceBE.getOwnerUUID() == null || interfaceBE.getOwnerUUID().equals(player.getUUID());
            boolean isOp = player.hasPermissions(level.getServer().getOperatorUserPermissionLevel());
            boolean isNetAdmin = false;
            if (interfaceBE.getNetworkId() != null && !UUIDUtil.NULL.equals(interfaceBE.getNetworkId())) {
                TheatricalNetwork network = TheatricalNetworkData.getInstance(level.getServer().overworld())
                        .getNetwork(interfaceBE.getNetworkId());
                if (network != null) {
                    isNetAdmin = network.members().isAdmin(player.getUUID());
                }
            }
            if (!isOwner && !isOp && !isNetAdmin) {
                return;
            }
            String trimmedIp = ipAddress == null ? "" : ipAddress.trim();
            if (trimmedIp.isEmpty() || trimmedIp.length() > 255) {
                return;
            }
            int clampedUniverse = Math.max(0, Math.min(dmxUniverse, 32767));
            interfaceBE.updateConfig(trimmedIp, clampedUniverse);
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
