package dev.imabad.theatrical.client.dmx;

import ch.bildspur.artnet.*;
import ch.bildspur.artnet.events.ArtNetServerEventAdapter;
import ch.bildspur.artnet.packets.*;
import ch.bildspur.artnet.rdm.RDMCommandClass;
import ch.bildspur.artnet.rdm.RDMDeviceId;
import ch.bildspur.artnet.rdm.RDMPacket;
import ch.bildspur.artnet.rdm.RDMParameter;
import dev.architectury.networking.NetworkManager;
import dev.imabad.theatrical.Constants;
import dev.imabad.theatrical.Theatrical;
import dev.imabad.theatrical.TheatricalExpectPlatform;
import dev.imabad.theatrical.api.Fixture;
import dev.imabad.theatrical.api.dmx.DMXPersonality;
import dev.imabad.theatrical.api.dmx.DMXSlot;
import dev.imabad.theatrical.config.TheatricalConfig;
import dev.imabad.theatrical.config.UniverseConfig;
import dev.imabad.theatrical.dmx.DMXDevice;
import dev.imabad.theatrical.fixtures.Fixtures;
import dev.imabad.theatrical.net.artnet.RDMUpdateConsumer;
import dev.imabad.theatrical.net.artnet.RequestConsumers;
import dev.imabad.theatrical.net.artnet.SendArtNetData;
import dev.imabad.theatrical.util.ByteUtils;
import dev.imabad.theatrical.util.UUIDUtil;
import net.minecraft.client.Minecraft;

import java.net.InetAddress;
import java.net.SocketException;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public class TheatricalArtNetClient extends ArtNetClient {
    private ArtNetManager manager;
    private InetAddress address;
    private final boolean forwardGlobally;
    private final Object bufferLock = new Object();

    private final byte[] RDM_DEVICE_ID;
    private volatile boolean isRunning = false;
    private volatile long lastPacketMS = 0;
    private final Map<Integer, Map<RDMDeviceId, DMXDevice>> proxiedDevices;
    private final Map<Integer, byte[]> lastSentDmx = new ConcurrentHashMap<>();
    private final Queue<RDMPacket> queuedMessages;

    public TheatricalArtNetClient(InetAddress address, ArtNetManager manager) {
        this(address, manager, true);
    }

    public TheatricalArtNetClient(InetAddress address, ArtNetManager manager, boolean forwardGlobally) {
        super();
        this.manager = manager;
        this.address = address;
        this.forwardGlobally = forwardGlobally;
        RDM_DEVICE_ID = buildDeviceId();
        proxiedDevices = new ConcurrentHashMap<>();
        queuedMessages = new ConcurrentLinkedQueue<>();
    }

    public void requestSubscribedConsumers() {
        if (manager == null || Minecraft.getInstance().getConnection() == null) {
            return;
        }
        UUID netId = manager.getNetworkId();
        if (netId != null && !UUIDUtil.NULL.equals(netId)) {
            for (Map.Entry<Integer, UniverseConfig> entry : TheatricalConfig.INSTANCE.CLIENT.universes.entrySet()) {
                if (entry.getValue() != null && entry.getValue().enabled) {
                    NetworkManager.sendToServer(new RequestConsumers(netId, entry.getKey()));
                }
            }
        }
    }

    public void networkChange() {
        proxiedDevices.clear();
        queuedMessages.clear();
        lastSentDmx.clear();
        requestSubscribedConsumers();
    }

    public TheatricalArtNetClient(ArtNetBuffer inputBuffer) {
        super(inputBuffer);
        this.forwardGlobally = true;
        RDM_DEVICE_ID = buildDeviceId();
        proxiedDevices = new ConcurrentHashMap<>();
        queuedMessages = new ConcurrentLinkedQueue<>();
    }

    public TheatricalArtNetClient(ArtNetBuffer inputBuffer, int serverPort, int clientPort) {
        super(inputBuffer, serverPort, clientPort);
        this.forwardGlobally = true;
        RDM_DEVICE_ID = buildDeviceId();
        proxiedDevices = new ConcurrentHashMap<>();
        queuedMessages = new ConcurrentLinkedQueue<>();
    }

    @Override
    public byte[] readDmxData(int subnet, int universe) {
        synchronized (bufferLock) {
            return super.readDmxData(subnet, universe);
        }
    }

    private byte[] buildDeviceId() {
        byte[] deviceID = Arrays.copyOfRange(ByteUtils.longToBytes(Minecraft.getInstance().getGameProfile().getId().getLeastSignificantBits()), 0, 4);
        ByteBuffer wrap = ByteBuffer.wrap(new byte[6]);
        wrap.putShort(Constants.MANUFACTURER_ID);
        wrap.put(deviceID);
        return wrap.array();
    }

    public boolean isSubscribedTo(int subnet, int universe) {
        for (UniverseConfig cfg : TheatricalConfig.INSTANCE.CLIENT.universes.values()) {
            if (cfg != null && cfg.enabled && cfg.subnet == subnet && cfg.universe == universe) {
                return true;
            }
        }
        return false;
    }

    public int getNetworkUniverse(int subnet, int universe) {
        for (Map.Entry<Integer, UniverseConfig> entry : TheatricalConfig.INSTANCE.CLIENT.universes.entrySet()) {
            UniverseConfig cfg = entry.getValue();
            if (cfg != null && cfg.enabled && cfg.subnet == subnet && cfg.universe == universe) {
                return entry.getKey();
            }
        }
        return -1;
    }

    public void refreshSubscriptions() {
        lastSentDmx.clear();
        if (isRunning) {
            buildAndSetPollReply();
        }
        requestSubscribedConsumers();
    }

    private Map<RDMDeviceId, DMXDevice> getProxyMap(short subnet, short universe) {
        int key = hashKeyFromPair(subnet, universe);
        return proxiedDevices.computeIfAbsent(key, k -> new ConcurrentHashMap<>());
    }

    public void addDevice(short subnet, short universe, RDMDeviceId deviceId, DMXDevice dmxDevice) {
        if (deviceId == null || dmxDevice == null) {
            return;
        }
        Map<RDMDeviceId, DMXDevice> map = getProxyMap(subnet, universe);
        if (map.putIfAbsent(deviceId, dmxDevice) != null) {
            return;
        }
        sendTOD(subnet, universe);
    }

    public void updateDevice(short subnet, short universe, RDMDeviceId deviceId, DMXDevice dmxDevice) {
        if (deviceId == null || dmxDevice == null) {
            return;
        }
        getProxyMap(subnet, universe).put(deviceId, dmxDevice);
    }

    public void clearDevices() {
        this.proxiedDevices.clear();
    }

    public void removeDevice(short subnet, short universe, RDMDeviceId deviceId) {
        if (deviceId == null) {
            return;
        }
        if (getProxyMap(subnet, universe).remove(deviceId) == null) {
            return;
        }
        sendTOD(subnet, universe);
    }

    private void sendTOD(short subnet, short universe) {
        if (!isRunning || getArtNetServer() == null) {
            return;
        }
        Map<RDMDeviceId, DMXDevice> devices = getProxyMap(subnet, universe);
        ArtTodDataPacket replyPacket = new ArtTodDataPacket();
        replyPacket.setTotalDevices(devices.size());
        replyPacket.setUniverse(subnet, universe);
        for (RDMDeviceId proxiedDevice : devices.keySet()) {
            replyPacket.addDevice(proxiedDevice.toBytes());
        }
        getArtNetServer().broadcastPacket(replyPacket);
    }

    public static int hashKeyFromPair(short a, short b) {
        assert a >= 0;
        assert b >= 0;
        long sum = (long) a + (long) b;
        return (int) (sum * (sum + 1) / 2) + a;
    }

    private void onPacketReceived(InetAddress sourceAddress, final ArtNetPacket packet) {
        switch (packet.getType()) {
            case ART_OUTPUT: {
                if (getInputBuffer() == null) {
                    return;
                }

                ArtDmxPacket dmxPacket = (ArtDmxPacket) packet;
                int subnet = dmxPacket.getSubnetID();
                int universe = dmxPacket.getUniverseID();
                byte[] dmxData = dmxPacket.getDmxData();
                lastPacketMS = System.currentTimeMillis();
                synchronized (bufferLock) {
                    getInputBuffer().setDmxData((short) subnet, (short) universe, dmxData);
                }

                if (!forwardGlobally || manager == null || !TheatricalConfig.INSTANCE.CLIENT.artnetEnabled) {
                    return;
                }
                UUID netId = manager.getNetworkId();
                if (netId == null || UUIDUtil.NULL.equals(netId) || Minecraft.getInstance().getConnection() == null) {
                    return;
                }
                int networkUniverse = getNetworkUniverse(subnet, universe);
                if (networkUniverse != -1) {
                    byte[] prev = lastSentDmx.get(networkUniverse);
                    if (prev != null && Arrays.equals(prev, dmxData)) {
                        return;
                    }
                    byte[] copy = Arrays.copyOf(dmxData, dmxData.length);
                    lastSentDmx.put(networkUniverse, copy);
                    NetworkManager.sendToServer(new SendArtNetData(netId, networkUniverse, copy));
                }
                break;
            }
            case ART_TOD_REQUEST: {
                ArtTodRequestPacket requestPacket = (ArtTodRequestPacket) packet;
                sendTOD((short) requestPacket.getSubnetID(), (short) requestPacket.getUniverseID());
                break;
            }
            case ART_TOD_CONTROL: {
                ArtTodControlPacket controlPacket = (ArtTodControlPacket) packet;
                if (controlPacket.isFlush()) {
                    sendTOD((short) controlPacket.getSubnetID(), (short) controlPacket.getUniverseID());
                }
                break;
            }
            case ART_RDM: {
                ArtRdmPacket artRdmPacket = (ArtRdmPacket) packet;
                RDMPacket rdmPacket = artRdmPacket.getRdmPacket();
                short universe = getUniverseFromPortAddress(artRdmPacket.getAddress());
                short subnet = getSubnetFromPortAddress(artRdmPacket.getAddress());
                RDMDeviceId destinationID = new RDMDeviceId(rdmPacket.getDestinationID());
                Map<RDMDeviceId, DMXDevice> proxyMap = getProxyMap(subnet, universe);
                boolean isRootDevice = Arrays.equals(rdmPacket.getDestinationID(), RDM_DEVICE_ID);
                if (!proxyMap.containsKey(destinationID) && !isRootDevice) {
                    return;
                }
                int replyAddress = ((subnet & 0x0F) << 4) | (universe & 0x0F);
                if (rdmPacket.getCommandClass() != null && rdmPacket.getParameter() != null) {
                    switch (rdmPacket.getCommandClass()) {
                        case GET_COMMAND: {
                            RDMPacket getCommandResponse = new RDMPacket();
                            getCommandResponse.setDestinationID(rdmPacket.getSourceID());
                            getCommandResponse.setSourceID(rdmPacket.getDestinationID());
                            getCommandResponse.setTransactionID(rdmPacket.getTransactionID());
                            getCommandResponse.setPortID(0x00);
                            getCommandResponse.setMessageCount(queuedMessages.size());
                            getCommandResponse.setSubDevice((short) 0);
                            getCommandResponse.setCommandClass(RDMCommandClass.GET_COMMAND_RESPONSE);
                            switch (rdmPacket.getParameter()) {
                                case SUPPORTED_PARAMETERS: {
                                    getCommandResponse.setParameter(RDMParameter.SUPPORTED_PARAMETERS);
                                    RDMParameter[] supportedParameters = RDMParameter.values();
                                    int dataLength = supportedParameters.length * 2;
                                    ByteBuffer supportedParameterIDs = ByteBuffer.wrap(new byte[dataLength]);
                                    for (RDMParameter supportedParameter : supportedParameters) {
                                        supportedParameterIDs.putShort((short) supportedParameter.getId());
                                    }
                                    getCommandResponse.setParameterDataLength(dataLength);
                                    getCommandResponse.setParameterData(supportedParameterIDs.array());
                                    break;
                                }
                                case DEVICE_INFO: {
                                    getCommandResponse.setParameter(RDMParameter.DEVICE_INFO);
                                    ch.bildspur.artnet.packets.ByteUtils deviceInfoData = new ch.bildspur.artnet.packets.ByteUtils(new byte[0x13]);
                                    deviceInfoData.setInt8(0x01, 0);
                                    deviceInfoData.setInt8(0x00, 1);
                                    if (!isRootDevice) {
                                        DMXDevice dmxDevice = proxyMap.get(destinationID);
                                        if (dmxDevice == null) {
                                            return;
                                        }
                                        Fixture fixture = Fixtures.FIXTURES.get(dmxDevice.getFixtureID());
                                        deviceInfoData.setInt16(dmxDevice.getDeviceTypeId(), 2);
                                        deviceInfoData.setInt16(0x01 << 8, 4);
                                        deviceInfoData.setInt16(dmxDevice.getDmxChannelCount(), 10);
                                        deviceInfoData.setInt8(dmxDevice.getActivePersonality() + 1, 12);
                                        deviceInfoData.setInt8(fixture != null ? fixture.getDMXPersonalities().size() : 1, 13);
                                        deviceInfoData.setInt16(dmxDevice.getDmxStartAddress(), 14);
                                    } else {
                                        deviceInfoData.setInt16(0x0, 2);
                                        deviceInfoData.setInt16(0x08 << 8, 4);
                                        deviceInfoData.setInt16(0, 10);
                                        deviceInfoData.setInt16(0xFFFF, 14);
                                    }
                                    ByteBuffer versionId = ByteBuffer.wrap(new byte[4]);
                                    versionId.putInt(1);
                                    deviceInfoData.setByteChunk(versionId.array(), 6);
                                    deviceInfoData.setInt16(0, 16);
                                    deviceInfoData.setInt8(0, 18);
                                    getCommandResponse.setParameterDataLength(0x13);
                                    getCommandResponse.setParameterData(deviceInfoData.getBytes());
                                    break;
                                }
                                case DMX_START_ADDRESS: {
                                    getCommandResponse.setParameter(RDMParameter.DMX_START_ADDRESS);
                                    ch.bildspur.artnet.packets.ByteUtils dmxStartAddress = new ch.bildspur.artnet.packets.ByteUtils(new byte[0x02]);
                                    if (!isRootDevice) {
                                        DMXDevice dmxDevice = proxyMap.get(destinationID);
                                        dmxStartAddress.setInt16(dmxDevice != null ? dmxDevice.getDmxStartAddress() : 0, 0);
                                    } else {
                                        dmxStartAddress.setInt16(0, 0);
                                    }
                                    getCommandResponse.setParameterDataLength(dmxStartAddress.length);
                                    getCommandResponse.setParameterData(dmxStartAddress.getBytes());
                                    break;
                                }
                                case SOFTWARE_VERSION_LABEL: {
                                    getCommandResponse.setParameter(RDMParameter.SOFTWARE_VERSION_LABEL);
                                    String modVersion = TheatricalExpectPlatform.getModVersion();
                                    if (modVersion.length() > 32) {
                                        modVersion = modVersion.substring(0, 32);
                                    }
                                    byte[] modVersionBytes = modVersion.getBytes();
                                    getCommandResponse.setParameterDataLength(modVersionBytes.length);
                                    getCommandResponse.setParameterData(modVersionBytes);
                                    break;
                                }
                                case IDENTIFY_DEVICE: {
                                    getCommandResponse.setParameter(RDMParameter.IDENTIFY_DEVICE);
                                    getCommandResponse.setParameterDataLength(0);
                                    getCommandResponse.setParameterData(new byte[0]);
                                    break;
                                }
                                case MANUFACTURER_LABEL: {
                                    getCommandResponse.setParameter(RDMParameter.MANUFACTURER_LABEL);
                                    byte[] manufacturerLabelBytes = "Theatrical".getBytes();
                                    getCommandResponse.setParameterDataLength(manufacturerLabelBytes.length);
                                    getCommandResponse.setParameterData(manufacturerLabelBytes);
                                    break;
                                }
                                case DEVICE_MODEL_DESCRIPTION: {
                                    getCommandResponse.setParameter(RDMParameter.DEVICE_MODEL_DESCRIPTION);
                                    String deviceModel = "";
                                    if (!isRootDevice) {
                                        DMXDevice dmxDevice = proxyMap.get(destinationID);
                                        if (dmxDevice != null && dmxDevice.getModelName() != null) {
                                            deviceModel = dmxDevice.getModelName();
                                        }
                                    }
                                    if (deviceModel.length() > 32) {
                                        deviceModel = deviceModel.substring(0, 32);
                                    }
                                    byte[] deviceModelBytes = deviceModel.getBytes();
                                    getCommandResponse.setParameterDataLength(deviceModelBytes.length);
                                    getCommandResponse.setParameterData(deviceModelBytes);
                                    break;
                                }
                                case DMX_PERSONALITY: {
                                    getCommandResponse.setParameter(RDMParameter.DMX_PERSONALITY);
                                    ch.bildspur.artnet.packets.ByteUtils byteUtils = new ch.bildspur.artnet.packets.ByteUtils(new byte[2]);
                                    if (!isRootDevice) {
                                        DMXDevice dmxDevice = proxyMap.get(destinationID);
                                        if (dmxDevice != null) {
                                            Fixture fixture = Fixtures.FIXTURES.get(dmxDevice.getFixtureID());
                                            int activePersonality = dmxDevice.getActivePersonality() + 1;
                                            byteUtils.setInt8(activePersonality, 0);
                                            byteUtils.setInt8(fixture != null ? fixture.getDMXPersonalities().size() : 1, 1);
                                        }
                                    }
                                    getCommandResponse.setParameterDataLength(byteUtils.length);
                                    getCommandResponse.setParameterData(byteUtils.getBytes());
                                    break;
                                }
                                case DMX_PERSONALITY_DESCRIPTION: {
                                    getCommandResponse.setParameter(RDMParameter.DMX_PERSONALITY_DESCRIPTION);
                                    String personalityText = "";
                                    int footprint = 0;
                                    byte[] paramData = rdmPacket.getParameterData();
                                    int requestedOneBased = (paramData != null && paramData.length > 0) ? Byte.toUnsignedInt(paramData[0]) : 1;
                                    int requestedIdx = Math.max(0, requestedOneBased - 1);
                                    if (!isRootDevice) {
                                        DMXDevice dmxDevice = proxyMap.get(destinationID);
                                        if (dmxDevice != null) {
                                            Fixture fixture = Fixtures.FIXTURES.get(dmxDevice.getFixtureID());
                                            if (fixture != null && requestedIdx < fixture.getDMXPersonalities().size()) {
                                                DMXPersonality personality = fixture.getDMXPersonalities().get(requestedIdx);
                                                personalityText = personality.getDescription();
                                                footprint = personality.getSlots().size();
                                            } else {
                                                footprint = dmxDevice.getDmxChannelCount();
                                            }
                                        }
                                    }
                                    if (personalityText.length() > 32) {
                                        personalityText = personalityText.substring(0, 32);
                                    }
                                    byte[] personalityBytes = personalityText.getBytes();
                                    ch.bildspur.artnet.packets.ByteUtils byteUtils = new ch.bildspur.artnet.packets.ByteUtils(new byte[personalityBytes.length + 3]);
                                    byteUtils.setInt8(requestedOneBased, 0);
                                    byteUtils.setInt16(footprint, 1);
                                    byteUtils.setByteChunk(personalityBytes, 3);
                                    getCommandResponse.setParameterDataLength(byteUtils.length);
                                    getCommandResponse.setParameterData(byteUtils.getBytes());
                                    break;
                                }
                                case SLOT_INFO: {
                                    getCommandResponse.setParameter(RDMParameter.SLOT_INFO);
                                    ch.bildspur.artnet.packets.ByteUtils byteUtils = new ch.bildspur.artnet.packets.ByteUtils(new byte[0]);
                                    if (!isRootDevice) {
                                        DMXDevice dmxDevice = proxyMap.get(destinationID);
                                        Fixture fixture = dmxDevice != null ? Fixtures.FIXTURES.get(dmxDevice.getFixtureID()) : null;
                                        if (fixture != null && dmxDevice.getActivePersonality() < fixture.getDMXPersonalities().size()) {
                                            DMXPersonality activePersonality = fixture.getDMXPersonalities()
                                                    .get(dmxDevice.getActivePersonality());
                                            byteUtils = new ch.bildspur.artnet.packets.ByteUtils(new byte[activePersonality.getSlots().size() * 5]);
                                            for (int i = 0; i < activePersonality.getSlots().size(); i++) {
                                                DMXSlot dmxSlot = activePersonality.getSlots().get(i);
                                                byteUtils.setInt16(i, (i * 5));
                                                byteUtils.setInt8(dmxSlot.slotType().getId(), (i * 5) + 2);
                                                byteUtils.setInt16(dmxSlot.slotID().getId(), (i * 5) + 3);
                                            }
                                        }
                                    }
                                    getCommandResponse.setParameterDataLength(byteUtils.length);
                                    getCommandResponse.setParameterData(byteUtils.getBytes());
                                    break;
                                }
                                case SLOT_DESCRIPTION: {
                                    getCommandResponse.setParameter(RDMParameter.SLOT_DESCRIPTION);
                                    ch.bildspur.artnet.packets.ByteUtils byteUtils = new ch.bildspur.artnet.packets.ByteUtils(new byte[0]);
                                    if (!isRootDevice) {
                                        DMXDevice dmxDevice = proxyMap.get(destinationID);
                                        Fixture fixture = dmxDevice != null ? Fixtures.FIXTURES.get(dmxDevice.getFixtureID()) : null;
                                        if (fixture != null && dmxDevice.getActivePersonality() < fixture.getDMXPersonalities().size()) {
                                            DMXPersonality activePersonality = fixture.getDMXPersonalities()
                                                    .get(dmxDevice.getActivePersonality());
                                            byte[] slotParamData = rdmPacket.getParameterData();
                                            if (slotParamData != null && slotParamData.length >= 2) {
                                                int slotRequested = new ch.bildspur.artnet.packets.ByteUtils(slotParamData).getInt16(0);
                                                if (slotRequested >= 0 && slotRequested < activePersonality.getSlots().size()) {
                                                    DMXSlot dmxSlot1 = activePersonality.getSlots().get(slotRequested);
                                                    byte[] slotLabelBytes = dmxSlot1.label().getBytes();
                                                    byteUtils = new ch.bildspur.artnet.packets.ByteUtils(new byte[2 + slotLabelBytes.length]);
                                                    byteUtils.setInt16(slotRequested, 0);
                                                    byteUtils.setByteChunk(slotLabelBytes, 2);
                                                }
                                            }
                                        }
                                    }
                                    getCommandResponse.setParameterDataLength(byteUtils.length);
                                    getCommandResponse.setParameterData(byteUtils.getBytes());
                                    break;
                                }
                                case DEFAULT_SLOT_VALUE: {
                                    getCommandResponse.setParameter(RDMParameter.DEFAULT_SLOT_VALUE);
                                    ch.bildspur.artnet.packets.ByteUtils byteUtils = new ch.bildspur.artnet.packets.ByteUtils(new byte[0]);
                                    if (!isRootDevice) {
                                        DMXDevice dmxDevice = proxyMap.get(destinationID);
                                        Fixture fixture = dmxDevice != null ? Fixtures.FIXTURES.get(dmxDevice.getFixtureID()) : null;
                                        if (fixture != null && dmxDevice.getActivePersonality() < fixture.getDMXPersonalities().size()) {
                                            DMXPersonality activePersonality = fixture.getDMXPersonalities()
                                                    .get(dmxDevice.getActivePersonality());
                                            byteUtils = new ch.bildspur.artnet.packets.ByteUtils(new byte[activePersonality.getSlots().size() * 3]);
                                            for (int i = 0; i < activePersonality.getSlots().size(); i++) {
                                                byteUtils.setInt16(i, (i * 3));
                                                byteUtils.setInt8(0, (i * 3) + 2);
                                            }
                                        }
                                    }
                                    getCommandResponse.setParameterDataLength(byteUtils.length);
                                    getCommandResponse.setParameterData(byteUtils.getBytes());
                                    break;
                                }
                                case QUEUED_MESSAGE: {
                                    RDMPacket queuedMessage = queuedMessages.poll();
                                    if (queuedMessage == null) {
                                        getCommandResponse.setParameter(RDMParameter.STATUS_MESSAGES);
                                        getCommandResponse.setParameterDataLength(0);
                                        break;
                                    }
                                    getCommandResponse.setParameter(queuedMessage.getParameter());
                                    getCommandResponse.setParameterDataLength(queuedMessage.getParameterDataLength());
                                    getCommandResponse.setParameterData(queuedMessage.getParameterData());
                                    break;
                                }
                                default:
                                    return;
                            }
                            getCommandResponse.write();
                            ArtRdmPacket sendArtRdmPacket = new ArtRdmPacket();
                            sendArtRdmPacket.setRdmPacket(getCommandResponse);
                            sendArtRdmPacket.setNet(0);
                            sendArtRdmPacket.setAddress(replyAddress);
                            sendArtRdmPacket.write();
                            getArtNetServer().unicastPacket(sendArtRdmPacket, sourceAddress);
                            return;
                        }
                        case SET_COMMAND: {
                            RDMPacket setCommandResponse = new RDMPacket();
                            setCommandResponse.setDestinationID(rdmPacket.getSourceID());
                            setCommandResponse.setSourceID(rdmPacket.getDestinationID());
                            setCommandResponse.setTransactionID(rdmPacket.getTransactionID());
                            setCommandResponse.setPortID(0x00);
                            setCommandResponse.setMessageCount(queuedMessages.size());
                            setCommandResponse.setSubDevice((short) 0);
                            setCommandResponse.setCommandClass(RDMCommandClass.SET_COMMAND_RESPONSE);
                            DMXDevice targetDevice = proxyMap.get(destinationID);
                            if (targetDevice == null) {
                                return;
                            }
                            switch (rdmPacket.getParameter()) {
                                case DMX_START_ADDRESS: {
                                    setCommandResponse.setParameter(RDMParameter.DMX_START_ADDRESS);
                                    byte[] setParamData = rdmPacket.getParameterData();
                                    if (setParamData == null || setParamData.length < 2) {
                                        return;
                                    }
                                    ch.bildspur.artnet.packets.ByteUtils inData = new ch.bildspur.artnet.packets.ByteUtils(setParamData);
                                    int newAddress = inData.getInt16(0);
                                    int netUniverse = getNetworkUniverse(subnet, universe);
                                    if (manager != null && netUniverse != -1 && Minecraft.getInstance().getConnection() != null) {
                                        UUID netId = manager.getNetworkId();
                                        if (netId != null && !UUIDUtil.NULL.equals(netId)) {
                                            NetworkManager.sendToServer(new RDMUpdateConsumer(netId, netUniverse, newAddress, targetDevice.getDeviceId()));
                                        }
                                    }
                                    break;
                                }
                                default:
                                    break;
                            }
                            setCommandResponse.write();
                            ArtRdmPacket sendArtRdmPacket = new ArtRdmPacket();
                            sendArtRdmPacket.setRdmPacket(setCommandResponse);
                            sendArtRdmPacket.setNet(0);
                            sendArtRdmPacket.setAddress(replyAddress);
                            sendArtRdmPacket.write();
                            getArtNetServer().unicastPacket(sendArtRdmPacket, sourceAddress);
                            return;
                        }
                    }
                }
                break;
            }
            default:
                break;
        }
    }

    private short getUniverseFromPortAddress(int portAddress) {
        return (short) (portAddress & 0x0F);
    }

    private short getSubnetFromPortAddress(int portAddress) {
        return (short) ((portAddress >> 4) & 0x0F);
    }

    public boolean hasReceivedPacket() {
        return this.lastPacketMS > 0;
    }

    public long getLastPacketMS() {
        return lastPacketMS;
    }

    public void start(InetAddress networkInterfaceAddress) {
        if (isRunning) {
            return;
        }

        if (getInputBuffer() != null) {
            getInputBuffer().clear();
        }

        try {
            getArtNetServer().addListener(
                    new ArtNetServerEventAdapter() {
                        @Override
                        public void artNetPacketReceived(InetAddress sourceAddress, ArtNetPacket packet) {
                            try {
                                onPacketReceived(sourceAddress, packet);
                            } catch (Exception e) {
                                Theatrical.LOGGER.warn("Error handling Art-Net packet", e);
                            }
                        }
                    });
            buildAndSetPollReply();
            if (networkInterfaceAddress != null && networkInterfaceAddress.isLoopbackAddress()) {
                getArtNetServer().setBroadcastAddress("127.0.0.255");
            }
            getArtNetServer().start(networkInterfaceAddress);
            isRunning = true;
            ArtPollPacket poll = new ArtPollPacket();
            getArtNetServer().broadcastPacket(poll);
        } catch (SocketException | ArtNetException e) {
            isRunning = false;
            try {
                getArtNetServer().stop();
            } catch (Exception ignored) {
            }
            Theatrical.LOGGER.warn("Failed to start Art-Net client on {}: {}", networkInterfaceAddress, e.getMessage());
        }
    }

    private void buildAndSetPollReply() {
        ArtPollReplyPacket defaultReplyPacket = new ArtPollReplyPacket();
        defaultReplyPacket.setIp(address);
        defaultReplyPacket.setLongName("Theatrical - " + Minecraft.getInstance().getGameProfile().getName());
        defaultReplyPacket.setShortName("Theatrical");
        defaultReplyPacket.setNodeStyle(NodeStyle.ST_NODE);
        defaultReplyPacket.setEstaManufacturerCode(0x7ff0);
        byte nodeStatus = (byte) 0;
        nodeStatus |= (byte) (3 << 6);
        nodeStatus |= 3 << 4;
        nodeStatus |= 0b00000010;
        defaultReplyPacket.setNodeStatus(nodeStatus);

        PortDescriptor[] ports = new PortDescriptor[4];
        int portCount = 0;
        int firstSubnet = 0;
        for (UniverseConfig cfg : TheatricalConfig.INSTANCE.CLIENT.universes.values()) {
            if (cfg != null && cfg.enabled && portCount < 4) {
                if (portCount == 0) {
                    firstSubnet = cfg.subnet & 0x0F;
                }
                ports[portCount] = new PortDescriptor(true, false, PortType.DMX512, (byte) 0, (byte) 0, 0, cfg.universe & 0x0F);
                portCount++;
            }
        }
        for (int i = portCount; i < 4; i++) {
            ports[i] = new PortDescriptor(false, false, PortType.DMX512, (byte) 0, (byte) 0, 0, 0);
        }
        defaultReplyPacket.setNumPorts(portCount);
        defaultReplyPacket.setPorts(ports);
        defaultReplyPacket.setVersionInfo(1);
        defaultReplyPacket.setSubSwitch(firstSubnet);
        defaultReplyPacket.setOemCode(0x0007);
        defaultReplyPacket.translateData();
        getArtNetServer().setDefaultReplyPacket(defaultReplyPacket);
    }

    @Override
    public boolean isRunning() {
        return this.isRunning;
    }

    @Override
    public void stop() {
        if (!isRunning) {
            return;
        }
        isRunning = false;
        lastSentDmx.clear();
        getArtNetServer().stop();
    }
}
