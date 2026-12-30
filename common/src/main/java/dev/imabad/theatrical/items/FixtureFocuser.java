package dev.imabad.theatrical.items;

import dev.imabad.theatrical.Theatrical;
import dev.imabad.theatrical.api.FocusableFixture;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public class FixtureFocuser extends Item {
    public FixtureFocuser() {
        super(new Item.Properties().stacksTo(1).arch$tab(Theatrical.TAB));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand usedHand) {
        ItemStack itemInHand = player.getItemInHand(usedHand);
        if (player.isShiftKeyDown() && itemInHand.has(DataComponents.FIXTURE_FOCUSER_TARGET.get())) {
            if (!level.isClientSide) {
                GlobalPos target = itemInHand.get(DataComponents.FIXTURE_FOCUSER_TARGET.get());
                if (target != null && target.dimension().equals(level.dimension()) && level.isLoaded(target.pos())) {
                    BlockEntity blockEntity = level.getBlockEntity(target.pos());
                    if (blockEntity instanceof FocusableFixture focusableFixture && focusableFixture.getTrackingEntity() == player) {
                        focusableFixture.setTrackingEntity(null);
                    }
                }
                itemInHand.remove(DataComponents.FIXTURE_FOCUSER_TARGET.get());
            }
            return InteractionResultHolder.sidedSuccess(itemInHand, level.isClientSide);
        }
        return super.use(level, player, usedHand);
    }
}
