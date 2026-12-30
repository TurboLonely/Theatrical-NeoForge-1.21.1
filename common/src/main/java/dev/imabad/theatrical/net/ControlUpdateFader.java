package dev.imabad.theatrical.net;

import dev.architectury.networking.NetworkManager;
import dev.imabad.theatrical.Theatrical;
import dev.imabad.theatrical.blockentities.control.BasicLightingDeskBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.block.entity.BlockEntity;

public record ControlUpdateFader(BlockPos pos, int fader, int value) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ControlUpdateFader> TYPE
            = new CustomPacketPayload.Type<>(Theatrical.location("control_update_fader"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ControlUpdateFader> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            ControlUpdateFader::pos,
            ByteBufCodecs.INT,
            ControlUpdateFader::fader,
            ByteBufCodecs.INT,
            ControlUpdateFader::value,
            ControlUpdateFader::new
    );

    public void handle(NetworkManager.PacketContext context) {
        context.queue(() -> {
            var player = context.getPlayer();
            if (player == null) {
                return;
            }
            var level = player.level();
            if (!level.isLoaded(pos)) {
                return;
            }
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof BasicLightingDeskBlockEntity lightingDeskBlock) {
                if (!UpdateDMXFixture.canConfigure(player, level, pos, lightingDeskBlock.getNetworkId())) {
                    return;
                }
                lightingDeskBlock.setFader(fader, Math.max(0, Math.min(value, 255)));
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
