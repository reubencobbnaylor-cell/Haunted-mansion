package com.hollowmanor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Places the whole closet (six blocks) in one go. */
public class ClosetItem extends BlockItem {
    public ClosetItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        if (!context.canPlace()) {
            return InteractionResult.FAIL;
        }
        Level level = context.getLevel();
        Direction facing = context.getHorizontalDirection().getOpposite(); // the doors face the player
        BlockPos origin = context.getClickedPos();
        List<BlockPos> cells = ClosetBlock.cells(facing, origin);
        for (BlockPos cell : cells) {
            if (level.isOutsideBuildHeight(cell) || !level.getBlockState(cell).canBeReplaced()) {
                return InteractionResult.FAIL;
            }
        }
        if (!level.getBlockState(origin.below()).isFaceSturdy(level, origin.below(), Direction.UP)) {
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide) {
            for (int i = 0; i < cells.size(); i++) {
                int row = i / 2;
                boolean right = i % 2 == 1;
                BlockState state = Registry.CLOSET.get().defaultBlockState()
                        .setValue(ClosetBlock.FACING, facing)
                        .setValue(ClosetBlock.RIGHT, right)
                        .setValue(ClosetBlock.ROW, row);
                level.setBlock(cells.get(i), state, 3);
            }
        }
        level.playSound(null, origin, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.0F, 0.8F);
        if (context.getPlayer() == null || !context.getPlayer().getAbilities().instabuild) {
            context.getItemInHand().shrink(1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
