package dev.imabad.theatrical.blocks.rigging;

import dev.imabad.theatrical.blocks.Blocks;
import dev.imabad.theatrical.items.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class TankTrapBlock extends Block {

    public static final BooleanProperty HAS_PIPE = BooleanProperty.create("has_pipe");
    private static final VoxelShape SIMPLE_BOX = Shapes.create(new AABB(0, 0, 0, 1, 0.2, 1));
    private static final VoxelShape PIPE = Shapes.create(new AABB(0.4, 0, 0.4, 0.6, 1, 0.6));
    private static final VoxelShape WITH_PIPE_BOX = Shapes.or(SIMPLE_BOX, PIPE);
    public TankTrapBlock() {
        super(Properties.of()
                .requiresCorrectToolForDrops()
                .strength(3, 3)
                .noOcclusion()
                .isValidSpawn(Blocks::neverAllowSpawn)
                .mapColor(MapColor.METAL)
                .sound(SoundType.METAL));
        this.registerDefaultState(this.getStateDefinition().any().setValue(HAS_PIPE, false));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(HAS_PIPE) ? WITH_PIPE_BOX : SIMPLE_BOX;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HAS_PIPE);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (stack.is(Items.PIPE.get()) && !state.getValue(HAS_PIPE)) {
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(HAS_PIPE, true), Block.UPDATE_ALL);
                if (!player.isCreative()) {
                    stack.shrink(1);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hitResult);
    }
}
