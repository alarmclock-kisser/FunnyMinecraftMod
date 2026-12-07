package de.funnymod.miner;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import java.util.List;

/** Use the crop's own ripeness, seed and age-zero state, not a wheat-only lookup table. */
record CropHarvest(Item seed,BlockState planted,BlockState afterPicking,List<ItemStack> picked) {
    private static CropHarvest annual(Item seed,BlockState young){return new CropHarvest(seed,young,null,null);}
    static CropHarvest ripe(ServerLevel world,BlockPos pos,BlockState s){
        Block b=s.getBlock();
        if(b instanceof CropBlock crop){
            // A ripe torchflower is a different block, not the last intermediate crop stage.
            if(b==Blocks.TORCHFLOWER_CROP || !crop.isMaxAge(s))return null;
            return annual(s.getCloneItemStack(world,pos,false).getItem(),crop.getStateForAge(0));
        }
        if(b==Blocks.TORCHFLOWER)return annual(Items.TORCHFLOWER_SEEDS,Blocks.TORCHFLOWER_CROP.defaultBlockState());
        if(b==Blocks.MELON || b==Blocks.PUMPKIN)return new CropHarvest(null,null,null,null); // stem remains
        if(b instanceof SweetBerryBushBlock && s.getValue(SweetBerryBushBlock.AGE)==3)
            return new CropHarvest(null,null,s.setValue(SweetBerryBushBlock.AGE,1),List.of(new ItemStack(Items.SWEET_BERRIES,2+world.getRandom().nextInt(2))));
        if(b instanceof CaveVines && CaveVines.hasGlowBerries(s))return new CropHarvest(null,null,s.setValue(CaveVines.BERRIES,false),List.of(new ItemStack(Items.GLOW_BERRIES)));
        if(b instanceof StemBlock || b instanceof AttachedStemBlock)return null;
        if(b==Blocks.PITCHER_CROP && s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)!=DoubleBlockHalf.LOWER)return null;
        if((s.is(BlockTags.CROPS)||b==Blocks.COCOA||b==Blocks.NETHER_WART) && b.getStateDefinition().getProperty("age") instanceof IntegerProperty age){
            var ages=age.getPossibleValues(); if(!s.getValue(age).equals(ages.getLast()))return null;
            return annual(b==Blocks.PITCHER_CROP?Items.PITCHER_POD:s.getCloneItemStack(world,pos,false).getItem(),s.setValue(age,ages.getFirst()));
        }
        // Tall crops have no ripe age. Harvest a grown top segment, never the root.
        if((b==Blocks.SUGAR_CANE||b==Blocks.CACTUS||b==Blocks.BAMBOO||b==Blocks.KELP) &&
                (world.getBlockState(pos.below()).is(b)||(b==Blocks.KELP && world.getBlockState(pos.below()).is(Blocks.KELP_PLANT))) && !world.getBlockState(pos.above()).is(b))return new CropHarvest(null,null,null,null);
        return null;
    }
}
