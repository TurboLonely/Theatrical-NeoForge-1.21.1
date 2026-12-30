package dev.imabad.theatrical.blocks.light;

import com.mojang.serialization.MapCodec;
import dev.imabad.theatrical.api.FocusableFixture;
import dev.imabad.theatrical.items.DataComponents;
import dev.imabad.theatrical.items.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public abstract class BaseFocusableLightBlock extends BaseLightBlock {
    protected BaseFocusableLightBlock(Properties properties, MapCodec<? extends HorizontalDirectionalBlock> codec) {
        super(properties, codec);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        ItemInteractionResult superResult = super.useItemOn(stack, state, level, pos, player, hand, hitResult);
        if (superResult == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION && stack.is(Items.FIXTURE_FOCUSER.get())) {
            if (!level.isClientSide()) {
                if (level.getBlockEntity(pos) instanceof FocusableFixture focusableFixture) {
                    GlobalPos currentTarget = stack.get(DataComponents.FIXTURE_FOCUSER_TARGET.get());
                    // Auto-clear stale target if the previously focused fixture was broken/removed.
                    if (currentTarget != null && currentTarget.dimension().equals(level.dimension())
                            && level.isLoaded(currentTarget.pos())
                            && !(level.getBlockEntity(currentTarget.pos()) instanceof FocusableFixture)) {
                        stack.remove(DataComponents.FIXTURE_FOCUSER_TARGET.get());
                        currentTarget = null;
                    }
                    if (currentTarget == null && focusableFixture.getTrackingEntity() == null) {
                        focusableFixture.setTrackingEntity(player);
                        stack.set(DataComponents.FIXTURE_FOCUSER_TARGET.get(), GlobalPos.of(level.dimension(), pos));
                    } else if (focusableFixture.getTrackingEntity() == player) {
                        focusableFixture.setTrackingEntity(null);
                        if (currentTarget != null && currentTarget.pos().equals(pos) && currentTarget.dimension().equals(level.dimension())) {
                            stack.remove(DataComponents.FIXTURE_FOCUSER_TARGET.get());
                        }
                    }
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        return superResult;
    }
}
