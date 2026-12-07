package de.funnymod.miner;

import com.mojang.serialization.MapCodec;
import de.funnymod.FunnyMod;
import de.funnymod.item.FunnyItems;
import eu.pb4.polymer.core.api.block.*;
import eu.pb4.polymer.core.api.item.PolymerBlockItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;

public final class AutoMiner extends de.funnymod.machine.DirectionalMachine {
    static final MapCodec<AutoMiner> CODEC=simpleCodec(AutoMiner::new);
    static final AutoMiner BLOCK=new AutoMiner(Properties.ofFullCopy(Blocks.DISPENSER).setId(ResourceKey.create(Registries.BLOCK,FunnyMod.id("auto_miner"))));
    static BlockEntityType<MinerEntity> ENTITY;
    private AutoMiner(Properties p){super(p,"auto_miner");}
    public static void initialize(){
        WorkerLavaRefill.initialize();
        var id=FunnyMod.id("auto_miner");Registry.register(BuiltInRegistries.BLOCK,id,BLOCK);
        ENTITY=Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,id,FabricBlockEntityTypeBuilder.create(MinerEntity::new,BLOCK).build());
        PolymerBlockUtils.registerBlockEntity(ENTITY);
        var item=FunnyItems.register("auto_miner",p->new PolymerBlockItem(BLOCK,p,Items.DISPENSER,true),new Item.Properties().useBlockDescriptionPrefix());
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.REDSTONE_BLOCKS).register(tab->tab.accept(item));
    }
    @Override public MapCodec<AutoMiner> codec(){return CODEC;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new MinerEntity(pos,state);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){return l.isClientSide()?null:createTickerHelper(t,ENTITY,MinerEntity::tick);}
}
