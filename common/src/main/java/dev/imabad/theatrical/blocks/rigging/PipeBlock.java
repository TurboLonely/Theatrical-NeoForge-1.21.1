package dev.imabad.theatrical.blocks.rigging;

import com.mojang.serialization.MapCodec;
import dev.imabad.theatrical.api.FixtureProvider;
import dev.imabad.theatrical.api.HangType;
import dev.imabad.theatrical.api.Support;
import dev.imabad.theatrical.blocks.Blocks;
import dev.imabad.theatrical.blocks.HangableBlock;
import dev.imabad.theatrical.blocks.light.BaseLightBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class PipeBlock extends DirectionalBlock implements Support {

    private static final MapCodec<PipeBlock> CODEC = simpleCodec(PipeBlock::new);

    public static final DirectionProperty FACING = DirectionalBlock.FACING;
    private static final VoxelShape Z_BOX = Shapes.create(new AABB(0.35, 0.4, 0, 0.65, 0.6, 1));
    private static final VoxelShape Z_BOX_DOWN = Shapes.or(Z_BOX, Shapes.create(new AABB(0, 0, 0, 1, 0.6, 1)));
    private static final VoxelShape Z_BOX_UP = Shapes.or(Z_BOX, Shapes.create(new AABB(0, 0.4, 0, 1, 1, 1)));
    private static final VoxelShape X_BOX = Shapes.create(new AABB(0, 0.4, 0.4, 1, 0.6, 0.6));
    private static final VoxelShape X_BOX_DOWN = Shapes.or(X_BOX, Shapes.create(new AABB(0, 0, 0, 1, 0.6, 1)));
    private static final VoxelShape X_BOX_UP = Shapes.or(X_BOX, Shapes.create(new AABB(0, 0.4, 0, 1, 1, 1)));
    private static final VoxelShape Y_BOX = Shapes.create(new AABB(0.4, 0, 0.4, 0.6, 1, 0.6));
    private static final VoxelShape Y_BOX_NORTH = Shapes.create(new AABB(0, 0, 0, 1, 1, 0.6));
    private static final VoxelShape Y_BOX_SOUTH = Shapes.create(new AABB(0, 0, 0.4, 1, 1, 1));
    private static final VoxelShape Y_BOX_WEST = Shapes.create(new AABB(0, 0, 0, 0.6, 1, 1));
    private static final VoxelShape Y_BOX_EAST = Shapes.create(new AABB(0.4, 0, 0, 1, 1, 1));

    // Bitmask: 1=NORTH, 2=SOUTH, 4=WEST, 8=EAST
    private static final VoxelShape[] Y_SHAPES = new VoxelShape[16];
    static {
        for (int mask = 0; mask < 16; mask++) {
            VoxelShape s = Y_BOX;
            if ((mask & 1) != 0) s = Shapes.or(s, Y_BOX_NORTH);
            if ((mask & 2) != 0) s = Shapes.or(s, Y_BOX_SOUTH);
            if ((mask & 4) != 0) s = Shapes.or(s, Y_BOX_WEST);
            if ((mask & 8) != 0) s = Shapes.or(s, Y_BOX_EAST);
            Y_SHAPES[mask] = s;
        }
    }

    private static final float[] HOOK_UP = new float[]{0, 0.5F, 0};
    private static final float[] HOOK_BRACE_BAR = new float[]{0, -0.35F, 0};
    private static final float[] HOOK_ZERO = new float[]{0, 0F, 0};

    public PipeBlock(BlockBehaviour.Properties properties) {
        super(properties
            .requiresCorrectToolForDrops()
            .strength(3, 3)
            .noOcclusion()
            .isValidSpawn(Blocks::neverAllowSpawn)
            .mapColor(MapColor.METAL)
            .sound(SoundType.METAL));
        this.registerDefaultState(this.getStateDefinition().any().setValue(FACING, Direction.NORTH));
    }

    public PipeBlock() {
        this(Properties.of());
    }

    @Override
    protected MapCodec<? extends DirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    public float[] getHookTransforms(LevelReader levelReader, BlockPos pos, Direction facing) {
        if (levelReader.getBlockState(pos).getValue(BaseLightBlock.HANG_DIRECTION) == Direction.UP) {
            return HOOK_UP;
        }
        if (levelReader.getBlockEntity(pos) instanceof FixtureProvider fixtureProvider) {
            if (fixtureProvider.getFixture().getHangType() == HangType.BRACE_BAR) {
                return HOOK_BRACE_BAR;
            } else {
                return HOOK_UP;
            }
        }
        return HOOK_ZERO;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Direction.Axis axis = state.getValue(FACING).getAxis();
        if (axis == Direction.Axis.Y) {
            int mask = 0;
            if (isHangingFrom(level, pos.north(), Direction.SOUTH)) mask |= 1;
            if (isHangingFrom(level, pos.south(), Direction.NORTH)) mask |= 2;
            if (isHangingFrom(level, pos.west(), Direction.EAST)) mask |= 4;
            if (isHangingFrom(level, pos.east(), Direction.WEST)) mask |= 8;
            return Y_SHAPES[mask];
        }
        boolean isZ = axis == Direction.Axis.Z;
        if (level.getBlockState(pos.below()).getBlock() instanceof HangableBlock) {
            return isZ ? Z_BOX_DOWN : X_BOX_DOWN;
        }
        if (level.getBlockState(pos.above()).getBlock() instanceof HangableBlock) {
            return isZ ? Z_BOX_UP : X_BOX_UP;
        }
        return isZ ? Z_BOX : X_BOX;
    }

    private static boolean isHangingFrom(BlockGetter level, BlockPos neighborPos, Direction expectedHangDir) {
        BlockState neighbor = level.getBlockState(neighborPos);
        return neighbor.getBlock() instanceof HangableBlock && neighbor.getValue(HangableBlock.HANG_DIRECTION) == expectedHangDir;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getNearestLookingDirection().getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        Item item = stack.getItem();
        if (item instanceof BlockItem blockItem && blockItem.getBlock() instanceof HangableBlock hangableBlock) {
            BlockPos offset;
            if (state.getValue(FACING).getAxis() == Direction.Axis.Y) {
                offset = pos.relative(player.getDirection().getOpposite());
            } else if (hitResult.getDirection() == Direction.UP) {
                offset = pos.relative(Direction.UP);
            } else {
                offset = pos.relative(Direction.DOWN);
            }
            if (!level.isInWorldBounds(offset) || !level.mayInteract(player, offset) || !level.getBlockState(offset).isAir()) {
                return ItemInteractionResult.FAIL;
            }
            if (!level.isClientSide) {
                Direction hangDirection = Direction.UP;
                if (state.getValue(FACING).getAxis() == Direction.Axis.Y) {
                    hangDirection = player.getDirection();
                } else if (hitResult.getDirection() == Direction.UP) {
                    hangDirection = Direction.DOWN;
                }
                Direction facingDirection = hangableBlock.getLightFacing(hangDirection, player);
                BlockState hangableBlockState = hangableBlock.defaultBlockState()
                        .setValue(HangableBlock.FACING, facingDirection)
                        .setValue(HangableBlock.HANGING, true)
                        .setValue(HangableBlock.HANG_DIRECTION, hangDirection);
                level.setBlock(offset, hangableBlockState, Block.UPDATE_ALL);
                hangableBlock.setPlacedBy(level, offset, hangableBlockState, player, stack);
                if (!player.isCreative()) {
                    stack.shrink(1);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hitResult);
    }
}
