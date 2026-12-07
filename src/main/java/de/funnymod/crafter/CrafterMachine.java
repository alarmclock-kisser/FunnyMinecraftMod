package de.funnymod.crafter;

import com.mojang.serialization.MapCodec;
import de.funnymod.FunnyMod;
import de.funnymod.item.FunnyItems;
import de.funnymod.machine.DirectionalMachine;
import eu.pb4.polymer.core.api.block.PolymerBlockUtils;
import eu.pb4.polymer.core.api.item.PolymerBlockItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public final class CrafterMachine extends DirectionalMachine {
    private static final MapCodec<CrafterMachine> CODEC=simpleCodec(CrafterMachine::new);
    static BlockEntityType<CrafterEntity> ENTITY;
    private CrafterMachine(BlockBehaviour.Properties properties){super(properties,"crafter_v1");}
    public static void initialize(){
        var id=FunnyMod.id("crafter_v1");var key=ResourceKey.create(Registries.BLOCK,id);
        var block=Registry.register(BuiltInRegistries.BLOCK,key,new CrafterMachine(BlockBehaviour.Properties.ofFullCopy(Blocks.DROPPER).setId(key)));
        ENTITY=Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,id,FabricBlockEntityTypeBuilder.create(CrafterEntity::new,block).build());
        PolymerBlockUtils.registerBlockEntity(ENTITY);
        var item=FunnyItems.register("crafter_v1",p->new PolymerBlockItem(block,p,Items.DROPPER,true),new Item.Properties().useBlockDescriptionPrefix());
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.REDSTONE_BLOCKS).register(tab->tab.accept(item));
    }
    @Override public MapCodec<CrafterMachine> codec(){return CODEC;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new CrafterEntity(pos,state);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){
        return level.isClientSide()?null:createTickerHelper(type,ENTITY,CrafterEntity::tick);
    }
}
