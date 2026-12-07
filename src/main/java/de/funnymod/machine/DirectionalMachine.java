package de.funnymod.machine;

import de.funnymod.FunnyMod;
import eu.pb4.polymer.blocks.api.*;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import java.util.EnumMap;
import java.util.Objects;

public abstract class DirectionalMachine extends BaseEntityBlock implements PolymerTexturedBlock {
    private final EnumMap<Direction,BlockState> models=new EnumMap<>(Direction.class);

    protected DirectionalMachine(Properties properties,String name){
        super(properties);
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.FACING,Direction.NORTH));
        for(var face:Direction.values()){
            int x=face==Direction.UP?270:face==Direction.DOWN?90:0;
            int y=switch(face){case EAST->90;case SOUTH->180;case WEST->270;default->0;};
            models.put(face,Objects.requireNonNull(PolymerBlockResourceUtils.requestBlock(BlockModelType.FULL_BLOCK,
                    PolymerBlockModel.of(FunnyMod.id("block/"+name),x,y)),"Missing machine model slot: "+name));
        }
    }
    @Override public BlockState getPolymerBlockState(BlockState state,PacketContext ctx){return models.get(state.getValue(BlockStateProperties.FACING));}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(BlockStateProperties.FACING);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(BlockStateProperties.FACING,c.getNearestLookingDirection().getOpposite());}
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos pos,Player p,BlockHitResult hit){
        if(!l.isClientSide() && l.getBlockEntity(pos) instanceof MenuProvider provider)p.openMenu(provider);
        return InteractionResult.SUCCESS;
    }
}
