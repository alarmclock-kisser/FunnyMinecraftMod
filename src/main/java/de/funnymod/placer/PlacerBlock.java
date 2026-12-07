package de.funnymod.placer;

import com.mojang.serialization.MapCodec;
import de.funnymod.FunnyMod;
import de.funnymod.item.FunnyItems;
import de.funnymod.machine.DirectionalMachine;
import eu.pb4.polymer.core.api.block.PolymerBlockUtils;
import eu.pb4.polymer.core.api.item.PolymerBlockItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;

public final class PlacerBlock extends DirectionalMachine {
    private static final MapCodec<PlacerBlock> CODEC=simpleCodec(PlacerBlock::new);
    static BlockEntityType<PlacerEntity> entityType;
    private PlacerBlock(Properties p){super(p,"placer");}
    public static void initialize(){
        var id=FunnyMod.id("placer");var key=ResourceKey.create(Registries.BLOCK,id);
        var block=Registry.register(BuiltInRegistries.BLOCK,key,new PlacerBlock(Properties.ofFullCopy(Blocks.DROPPER).setId(key)));
        entityType=Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,id,FabricBlockEntityTypeBuilder.create(PlacerEntity::new,block).build());
        PolymerBlockUtils.registerBlockEntity(entityType);
        var item=FunnyItems.register("placer",p->new PolymerBlockItem(block,p,Items.DROPPER,true),new Item.Properties().useBlockDescriptionPrefix());
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.REDSTONE_BLOCKS).register(tab->tab.accept(item));
    }
    @Override public MapCodec<PlacerBlock> codec(){return CODEC;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState s){return new PlacerEntity(pos,s);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){return l.isClientSide()?null:createTickerHelper(t,entityType,PlacerEntity::tick);}
}
