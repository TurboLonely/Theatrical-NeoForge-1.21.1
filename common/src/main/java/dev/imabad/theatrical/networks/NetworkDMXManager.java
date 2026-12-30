package dev.imabad.theatrical.networks;

import ch.bildspur.artnet.rdm.RDMDeviceId;
import dev.architectury.networking.NetworkManager;
import dev.imabad.theatrical.Theatrical;
import dev.imabad.theatrical.api.dmx.DMXConsumer;
import dev.imabad.theatrical.dmx.DMXDevice;
import dev.imabad.theatrical.net.artnet.NotifyConsumerChange;
import io.netty.util.collection.IntObjectHashMap;
import io.netty.util.collection.IntObjectMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class NetworkDMXManager {

    private final IntObjectMap<Map<BlockPos, DMXConsumer>> dmxUniverseToNodeMap = new IntObjectHashMap<>();
    private final Set<ServerPlayer> knownSenders = ConcurrentHashMap.newKeySet();

    public void addSender(ServerPlayer player) {
        if (player != null) {
            knownSenders.add(player);
        }
    }

    public void removeSender(ServerPlayer player) {
        if (player != null) {
            knownSenders.remove(player);
        }
    }

    private void broadcastChange(NotifyConsumerChange packet) {
        if (knownSenders.isEmpty()) {
            return;
        }
        knownSenders.removeIf(p -> p.hasDisconnected() || p.isRemoved());
        if (!knownSenders.isEmpty()) {
            NetworkManager.sendToPlayers(knownSenders, packet);
        }
    }

    public void addConsumer(BlockPos pos, DMXConsumer consumer) {
        Map<BlockPos, DMXConsumer> universe = dmxUniverseToNodeMap.computeIfAbsent(consumer.getUniverse(), (uni) -> new ConcurrentHashMap<>());
        universe.put(pos, consumer);
        dmxUniverseToNodeMap.put(consumer.getUniverse(), universe);
        if (!knownSenders.isEmpty() && consumer.getDeviceId() != null) {
            broadcastChange(new NotifyConsumerChange(consumer.getUniverse(),
                    NotifyConsumerChange.ChangeType.ADD,
                    new DMXDevice(
                            consumer.getDeviceId(), consumer.getChannelStart(), consumer.getChannelCount(),
                            consumer.getDeviceTypeId(), consumer.getActivePersonality(), consumer.getModelName(), consumer.getFixtureId())));
        }
    }

    public void updateConsumer(DMXConsumer consumer) {
        if (!knownSenders.isEmpty() && consumer.getDeviceId() != null) {
            broadcastChange(new NotifyConsumerChange(consumer.getUniverse(),
                    NotifyConsumerChange.ChangeType.UPDATE,
                    new DMXDevice(consumer.getDeviceId(), consumer.getChannelStart(), consumer.getChannelCount(),
                            consumer.getDeviceTypeId(), consumer.getActivePersonality(), consumer.getModelName(), consumer.getFixtureId())));
        }
    }

    public void removeConsumer(DMXConsumer consumer, BlockPos pos) {
        Map<BlockPos, DMXConsumer> universe = dmxUniverseToNodeMap.get(consumer.getUniverse());
        if (universe == null) {
            return;
        }
        universe.remove(pos);
        if (!knownSenders.isEmpty() && consumer.getDeviceId() != null) {
            broadcastChange(new NotifyConsumerChange(consumer.getUniverse(), NotifyConsumerChange.ChangeType.REMOVE,
                    new DMXDevice(consumer.getDeviceId(), 0, 0, 0,
                            0, "", Theatrical.location(""))));
        }
    }

    @Nullable
    public Collection<DMXConsumer> getConsumers(int universe) {
        Map<BlockPos, DMXConsumer> map = dmxUniverseToNodeMap.get(universe);
        return map != null ? map.values() : null;
    }

    @Nullable
    public BlockPos getConsumerPos(int universe, RDMDeviceId deviceId) {
        Map<BlockPos, DMXConsumer> map = dmxUniverseToNodeMap.get(universe);
        if (map == null || deviceId == null) {
            return null;
        }
        for (Map.Entry<BlockPos, DMXConsumer> entry : map.entrySet()) {
            if (deviceId.equals(entry.getValue().getDeviceId())) {
                return entry.getKey();
            }
        }
        return null;
    }

    public Collection<DMXConsumer> getConsumersInRange(int universe, BlockPos fromPos, int radius) {
        Collection<DMXConsumer> consumers = new HashSet<>();
        Map<BlockPos, DMXConsumer> map = dmxUniverseToNodeMap.get(universe);
        if (map == null || map.isEmpty()) {
            return consumers;
        }
        double maxDistSq = (double) radius * (double) radius;
        for (Map.Entry<BlockPos, DMXConsumer> entry : map.entrySet()) {
            BlockPos target = entry.getKey();
            if (fromPos.distToCenterSqr(target.getX(), target.getY(), target.getZ()) <= maxDistSq) {
                consumers.add(entry.getValue());
            }
        }
        return consumers;
    }

    public Set<Integer> getUniverses() {
        return dmxUniverseToNodeMap.keySet();
    }
}
