package com.hollowmanor;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** Looks exactly like dark oak planks. The mansion uses two of them to tell the mod where the front door and the crying room are. */
public class ManorMarkerBlock extends Block {
    public static final IntegerProperty KIND = IntegerProperty.create("kind", 0, 1);

    public ManorMarkerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(KIND, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(KIND);
    }
}
