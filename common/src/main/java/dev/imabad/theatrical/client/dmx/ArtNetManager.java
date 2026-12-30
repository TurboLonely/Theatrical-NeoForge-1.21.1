package dev.imabad.theatrical.client.dmx;

import dev.imabad.theatrical.Theatrical;
import dev.imabad.theatrical.config.TheatricalConfig;
import dev.imabad.theatrical.util.UUIDUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ArtNetManager {

    private static final UUID NULL = UUIDUtil.NULL;
    private static final long RETRY_COOLDOWN_MS = 5_000L;

    private volatile TheatricalArtNetClient artNetClient;
    private final Map<String, TheatricalArtNetClient> interfaceClients = new ConcurrentHashMap<>();
    private final Map<String, Long> failedConnectUntilMs = new ConcurrentHashMap<>();
    private final Map<UUID, String> knownNetworks = new ConcurrentHashMap<>();

    private volatile UUID networkId = NULL;

    public ArtNetManager() {
        Runtime.getRuntime().addShutdownHook(new Thread(this::shutdownClients, "Theatrical-ArtNet-Shutdown"));
    }

    public Map<UUID, String> getKnownNetworks() {
        return knownNetworks;
    }

    public void populateNetworks(Map<UUID, String> networks) {
        knownNetworks.clear();
        if (networks != null) {
            knownNetworks.putAll(networks);
        }
    }

    public void setNetworkId(UUID networkId) {
        UUID safeId = networkId != null ? networkId : NULL;
        this.networkId = safeId;
        TheatricalArtNetClient client = this.artNetClient;
        if (client != null) {
            client.networkChange();
        }
        ServerData currentServer = Minecraft.getInstance().getCurrentServer();
        if (currentServer != null) {
            SavedClientNetworkManager.getInstance().saveNetworkForIP(currentServer.ip, safeId);
        } else {
            MinecraftServer spServer = Minecraft.getInstance().getSingleplayerServer();
            if (spServer != null) {
                spServer.execute(() -> {
                    ArtNetToNetworkClientData instance = ArtNetToNetworkClientData.getInstance(spServer.overworld());
                    instance.setNetworkId(safeId);
                });
            }
        }
    }

    public UUID getNetworkId() {
        return this.networkId;
    }

    public UUID getSavedNetworkID() {
        ServerData currentServer = Minecraft.getInstance().getCurrentServer();
        if (currentServer != null) {
            UUID networkFromIP = SavedClientNetworkManager.getInstance().getNetworkFromIP(currentServer.ip);
            if (networkFromIP != null) {
                return networkFromIP;
            }
        } else {
            MinecraftServer spServer = Minecraft.getInstance().getSingleplayerServer();
            if (spServer != null) {
                ArtNetToNetworkClientData instance = ArtNetToNetworkClientData.getInstance(spServer.overworld());
                return instance.getNetworkId();
            }
        }
        return NULL;
    }

    @Nullable
    public TheatricalArtNetClient getClient() {
        if (this.artNetClient == null || !this.artNetClient.isRunning()) {
            this.artNetClient = newClient(TheatricalConfig.INSTANCE.CLIENT.artNetIP, true);
        }
        return this.artNetClient;
    }

    /** Non-blocking read-only lookup for UI status rendering (never initiates DNS or socket binds). */
    @Nullable
    public TheatricalArtNetClient getDefaultClientIfRunning() {
        TheatricalArtNetClient client = this.artNetClient;
        return (client != null && client.isRunning()) ? client : null;
    }

    /** Non-blocking read-only lookup for ArtNetInterfaceScreen status rendering. */
    @Nullable
    public TheatricalArtNetClient getClientIfRunning(String ip) {
        if (ip == null || ip.isBlank()) {
            return null;
        }
        String trimmed = ip.trim();
        TheatricalArtNetClient mainClient = this.artNetClient;
        if (mainClient != null && mainClient.isRunning()
                && Objects.equals(trimmed, TheatricalConfig.INSTANCE.CLIENT.artNetIP != null ? TheatricalConfig.INSTANCE.CLIENT.artNetIP.trim() : null)) {
            return mainClient;
        }
        TheatricalArtNetClient existing = interfaceClients.get(trimmed);
        return (existing != null && existing.isRunning()) ? existing : null;
    }

    @Nullable
    public TheatricalArtNetClient getClient(String ip) {
        if (ip == null || ip.isBlank()) {
            return null;
        }
        String trimmed = ip.trim();
        TheatricalArtNetClient running = getClientIfRunning(trimmed);
        if (running != null) {
            return running;
        }
        TheatricalArtNetClient created = newClient(trimmed, false);
        if (created != null && created.isRunning()) {
            interfaceClients.put(trimmed, created);
            return created;
        }
        return null;
    }

    @Nullable
    private TheatricalArtNetClient newClient(String ip, boolean isGlobalClient) {
        if (ip == null || ip.isBlank()) {
            return null;
        }
        String trimmed = ip.trim();
        long now = System.currentTimeMillis();
        Long retryAfter = failedConnectUntilMs.get(trimmed);
        if (retryAfter != null && now < retryAfter) {
            return null;
        }
        try {
            InetAddress byName = InetAddress.getByName(trimmed);
            if (isGlobalClient) {
                networkId = getSavedNetworkID();
            }
            TheatricalArtNetClient client = new TheatricalArtNetClient(byName, this, isGlobalClient);
            client.start(byName);
            if (!client.isRunning()) {
                failedConnectUntilMs.put(trimmed, now + RETRY_COOLDOWN_MS);
                return null;
            }
            failedConnectUntilMs.remove(trimmed);
            if (isGlobalClient) {
                client.requestSubscribedConsumers();
            }
            return client;
        } catch (UnknownHostException e) {
            failedConnectUntilMs.put(trimmed, now + RETRY_COOLDOWN_MS);
            Theatrical.LOGGER.warn("Failed to resolve Art-Net IP '{}': {}", trimmed, e.getMessage());
            return null;
        }
    }

    /** Stops UDP clients without clearing known networks (safe when changing IP or toggling Art-Net in-game). */
    public void shutdownClients() {
        failedConnectUntilMs.clear();
        TheatricalArtNetClient mainClient = this.artNetClient;
        this.artNetClient = null;
        if (mainClient != null) {
            mainClient.stop();
        }
        for (TheatricalArtNetClient client : interfaceClients.values()) {
            if (client != null) {
                client.stop();
            }
        }
        interfaceClients.clear();
    }

    /** Stops all clients and clears session network list (call on world unload / disconnect). */
    public void shutdownAll() {
        knownNetworks.clear();
        networkId = NULL;
        shutdownClients();
    }
}
