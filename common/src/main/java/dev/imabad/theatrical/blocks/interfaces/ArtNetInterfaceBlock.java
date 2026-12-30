package dev.imabad.theatrical.blocks.interfaces;

import dev.architectury.networking.NetworkManager;
import dev.imabad.theatrical.TheatricalScreen;
import dev.imabad.theatrical.blockentities.BlockEntities;
import dev.imabad.theatrical.blockentities.interfaces.ArtNetInterfaceBlockEntity;
import dev.imabad.theatrical.blocks.Blocks;
import dev.imabad.theatrical.items.ConfigurationCardData;
import dev.imabad.theatrical.items.DataComponents;
import dev.imabad.theatrical.items.Items;
import dev.imabad.theatrical.net.OpenScreen;
import dev.imabad.theatrical.networks.TheatricalNetwork;
import dev.imabad.theatrical.networks.TheatricalNetworkData;
import dev.imabad.theatrical.util.UUIDUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public class ArtNetInterfaceBlock extends Block implements EntityBlock {
    public ArtNetInterfaceBlock() {
        super(Properties.of()
            .requiresCorrectToolForDrops()
            .strength(3, 3)
            .noOcclusion()
            .isValidSpawn(Blocks::neverAllowSpawn)
            .mapColor(MapColor.METAL)
            .sound(SoundType.METAL));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ArtNetInterfaceBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        return level.isClientSide && blockEntityType == BlockEntities.ART_NET_INTERFACE.get()
                ? ArtNetInterfaceBlockEntity::tick
                : null;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (!level.isClientSide()) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof ArtNetInterfaceBlockEntity interfaceBE) {
                if (interfaceBE.getNetworkId() != null && !UUIDUtil.NULL.equals(interfaceBE.getNetworkId())) {
                    TheatricalNetwork network = TheatricalNetworkData.getInstance(level.getServer().overworld()).getNetwork(interfaceBE.getNetworkId());
                    if (network != null && !network.members().isMember(player.getUUID())) {
                        return ItemInteractionResult.FAIL;
                    }
                }
                if (stack.is(Items.CONFIGURATION_CARD.get()) && stack.has(DataComponents.CONFIGURATION_CARD_DATA.get())) {
                    ConfigurationCardData data = stack.get(DataComponents.CONFIGURATION_CARD_DATA.get());
                    if (data != null) {
                        interfaceBE.setNetworkId(data.network());
                        if (data.universeEnabled()) {
                            interfaceBE.updateConfig(interfaceBE.getIp(), data.dmxUniverse());
                        }
                        TheatricalNetworkData instance = TheatricalNetworkData.getInstance(level.getServer().overworld());
                        TheatricalNetwork configuredNet = instance.getNetwork(interfaceBE.getNetworkId());
                        String netName = configuredNet != null ? configuredNet.name() : "Unknown";
                        player.sendSystemMessage(Component.translatable("item.configurationcard.success",
                                netName,
                                Integer.toString(interfaceBE.getUniverse()),
                                "0",
                                Integer.toString(data.dmxAddress())));
                        return ItemInteractionResult.SUCCESS;
                    }
                }
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hitResult);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide) {
            NetworkManager.sendToPlayer((ServerPlayer) player, new OpenScreen(pos, TheatricalScreen.ART_NET_INTERFACE));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && level.getServer() != null) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof ArtNetInterfaceBlockEntity interfaceBlock && placer != null) {
                interfaceBlock.setOwnerUUID(placer.getUUID());
                if (placer instanceof ServerPlayer serverPlayer) {
                    interfaceBlock.setNetworkId(TheatricalNetworkData.getInstance(level.getServer().overworld())
                            .getDefaultNetworkForPlayer(serverPlayer).id());
                }
            }
        }
        super.setPlacedBy(level, pos, state, placer, stack);
    }
}
