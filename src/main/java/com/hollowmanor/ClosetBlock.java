package com.hollowmanor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayList;
import java.util.List;

/**
 * A closet: two blocks wide and three tall, one block deep. Every cell is one block of this type; "right" and "row"
 * say which cell it is. Two players can hide inside (sneak + right click).
 */
public class ClosetBlock extends HorizontalDirectionalBlock {
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");
    public static final IntegerProperty ROW = IntegerProperty.create("row", 0, 2);

    public ClosetBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(RIGHT, false).setValue(ROW, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, RIGHT, ROW);
    }

    /** The bottom-left cell, seen from the front. */
    public static BlockPos origin(BlockState state, BlockPos pos) {
        BlockPos p = pos.below(state.getValue(ROW));
        if (state.getValue(RIGHT)) {
            p = p.relative(state.getValue(FACING).getClockWise());
        }
        return p;
    }

    public static List<BlockPos> cells(Direction facing, BlockPos origin) {
        List<BlockPos> list = new ArrayList<>();
        Direction right = facing.getCounterClockWise();
        for (int row = 0; row < 3; row++) {
            for (int side = 0; side < 2; side++) {
                list.add(origin.above(row).relative(right, side));
            }
        }
        return list;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        level.playSound(player, pos, SoundEvents.WOODEN_DOOR_OPEN, SoundSource.BLOCKS, 0.5F, 0.6F);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock())) {
            for (BlockPos cell : cells(state.getValue(FACING), origin(state, pos))) {
                if (!cell.equals(pos) && level.getBlockState(cell).is(this)) {
                    level.removeBlock(cell, false);
                }
            }
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && !player.isCreative()) {
            BlockPos o = origin(state, pos);
            Block.popResource(level, o, new ItemStack(Registry.CLOSET_ITEM.get()));
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public PushReaction getPistonPushReaction(BlockState state) {
        return PushReaction.BLOCK;
    }
}
