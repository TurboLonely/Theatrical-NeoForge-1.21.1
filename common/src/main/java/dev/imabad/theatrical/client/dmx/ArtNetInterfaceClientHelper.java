package dev.imabad.theatrical.client.dmx;

import dev.architectury.networking.NetworkManager;
import dev.imabad.theatrical.TheatricalClient;
import dev.imabad.theatrical.blockentities.interfaces.ArtNetInterfaceBlockEntity;
import dev.imabad.theatrical.config.TheatricalConfig;
import dev.imabad.theatrical.net.artnet.SendArtNetData;
import dev.imabad.theatrical.util.UUIDUtil;
import net.minecraft.client.Minecraft;

import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/**
 * Client-only bridge for {@link ArtNetInterfaceBlockEntity} so the common BlockEntity class
 * never directly references {@link Minecraft} or client Art-Net classes on dedicated servers.
 */
public final class ArtNetInterfaceClientHelper {

    private ArtNetInterfaceClientHelper() {
    }

    public static boolean isOwnedByCurrentClient(UUID ownerUUID) {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        return ownerUUID == null || ownerUUID.equals(player.getUUID());
    }

    public static boolean hasReceivedPacket(String ip) {
        ArtNetManager manager = TheatricalClient.getArtNetManager();
        if (manager == null) {
            return false;
        }
        TheatricalArtNetClient client = manager.getClientIfRunning(ip);
        return client != null && client.hasReceivedPacket();
    }

    public static long getLastReceivedPacket(String ip) {
        ArtNetManager manager = TheatricalClient.getArtNetManager();
        if (manager == null) {
            return 0;
        }
        TheatricalArtNetClient client = manager.getClientIfRunning(ip);
        return client != null ? client.getLastPacketMS() : 0;
    }

    public static void clientTick(ArtNetInterfaceBlockEntity tile) {
        if (!isOwnedByCurrentClient(tile.getOwnerUUID())) {
            return;
        }
        UUID networkId = tile.getNetworkId();
        if (networkId == null || UUIDUtil.NULL.equals(networkId)) {
            return;
        }
        if (Minecraft.getInstance().getConnection() == null) {
            return;
        }
        ArtNetManager manager = TheatricalClient.getArtNetManager();
        if (manager == null) {
            return;
        }
        TheatricalArtNetClient client = manager.getClient(tile.getIp());
        if (client == null || !client.isRunning() || !client.hasReceivedPacket()) {
            return;
        }
        // Art-Net port-address encodes 4-bit subnet (bits 4..7) + 4-bit universe (bits 0..3).
        int configuredUniverse = tile.getUniverse();
        int artSubnet = tile.getSubnet() != 0 ? (tile.getSubnet() & 0x0F) : ((configuredUniverse >> 4) & 0x0F);
        int artUni = configuredUniverse & 0x0F;

        // Avoid duplicate forwarding if the global Art-Net client already forwards this exact universe to the same network.
        if (client == manager.getDefaultClientIfRunning()
                && TheatricalConfig.INSTANCE.CLIENT.artnetEnabled
                && Objects.equals(networkId, manager.getNetworkId())
                && client.getNetworkUniverse(artSubnet, artUni) == configuredUniverse) {
            return;
        }
        long packetMs = client.getLastPacketMS();
        if (packetMs == tile.getLastCheckedPacketMs()) {
            return;
        }
        tile.setLastCheckedPacketMs(packetMs);
        byte[] data = client.readDmxData(artSubnet, artUni);
        if (data == null || data.length == 0) {
            return;
        }
        byte[] prev = tile.getLastSentDmx();
        if (prev != null && Arrays.equals(prev, data)) {
            return;
        }
        byte[] copy = Arrays.copyOf(data, data.length);
        tile.setLastSentDmx(copy);
        NetworkManager.sendToServer(new SendArtNetData(networkId, configuredUniverse, copy));
    }
}
