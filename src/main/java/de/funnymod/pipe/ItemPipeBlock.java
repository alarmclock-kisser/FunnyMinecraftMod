package de.funnymod.pipe;

import com.mojang.serialization.MapCodec;
import de.funnymod.FunnyMod;
import de.funnymod.item.FunnyItems;
import eu.pb4.polymer.blocks.api.*;
import eu.pb4.polymer.core.api.block.PolymerBlockUtils;
import eu.pb4.polymer.core.api.item.PolymerBlockItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;

public final class ItemPipeBlock extends BaseEntityBlock implements PolymerTexturedBlock {
    public static final IntegerProperty LINKS=IntegerProperty.create("links",0,63);
    private static final MapCodec<ItemPipeBlock> CODEC=simpleCodec(p->new ItemPipeBlock(p,false));
    private static final MapCodec<ItemPipeBlock> SELECTIVE_CODEC=simpleCodec(p->new ItemPipeBlock(p,true));
    private static final VoxelShape[] SHAPES=makeShapes();
    private static final Map<BlockState,VoxelShape> POLYMER_HITBOXES=
            Collections.synchronizedMap(new IdentityHashMap<>());
    static BlockEntityType<ItemPipeEntity> ENTITY;
    private final boolean selective;
    private final BlockState[] clientModels=new BlockState[64];
    private ItemPipeBlock(Properties props,boolean selective){
        super(props);this.selective=selective;registerDefaultState(defaultBlockState().setValue(LINKS,0));
        for(int i=0;i<64;i++){
            var model=PolymerBlockModel.of(FunnyMod.id("block/"+(selective?"selective_item_pipe_":"item_pipe_")+i));
            var type=carrierType(i);var carrier=PolymerBlockResourceUtils.requestBlock(type,model);
            // Other server mods may consume the preferred palette. Stay usable
            // with another narrow carrier before falling back to a full block.
            if(carrier==null && type!=BlockModelType.LIGHTNING_ROD_Y)carrier=PolymerBlockResourceUtils.requestBlock(BlockModelType.LIGHTNING_ROD_Y,model);
            if(carrier==null)carrier=PolymerBlockResourceUtils.requestBlock(BlockModelType.LIGHTNING_ROD_X,model);
            if(carrier==null)carrier=PolymerBlockResourceUtils.requestBlock(BlockModelType.LIGHTNING_ROD_Z,model);
            // Avoid client-side skull block entities when the narrow rod palette
            // is exhausted; these fallback carriers render ordinary block models.
            if(carrier==null)carrier=PolymerBlockResourceUtils.requestBlock(BlockModelType.BIOME_PLANT,model);
            if(carrier==null)carrier=PolymerBlockResourceUtils.requestBlock(BlockModelType.PLANT,model);
            if(carrier==null)carrier=PolymerBlockResourceUtils.requestBlock(BlockModelType.LANTERN,model);
            if(carrier==null)carrier=PolymerBlockResourceUtils.requestBlock(BlockModelType.LANTERN_HANGING,model);
            if(carrier==null)carrier=PolymerBlockResourceUtils.requestBlock(BlockModelType.TRAPDOOR_WEST,model);
            if(carrier==null)carrier=PolymerBlockResourceUtils.requestBlock(BlockModelType.HEAD,model);
            if(carrier==null)carrier=PolymerBlockResourceUtils.requestBlock(BlockModelType.BIOME_COLORED_LEAVES,model);
            clientModels[i]=java.util.Objects.requireNonNull(carrier,"No pipe model slot "+i);
            POLYMER_HITBOXES.put(clientModels[i],SHAPES[i]);
        }
    }
    /** Vanilla cannot represent arbitrary six-arm hitboxes; choose narrow carriers. */
    private static BlockModelType carrierType(int mask){
        int horizontal=mask&60,vertical=mask&3;
        if(horizontal==0)return BlockModelType.LIGHTNING_ROD_Y;
        boolean x=(horizontal&48)!=0,z=(horizontal&12)!=0;
        if(vertical==0 && x!=z)return x?BlockModelType.CHAIN_X:BlockModelType.CHAIN_Z;
        if(vertical==3 && x && z)return BlockModelType.LIGHTNING_ROD_Y;
        var sides=java.util.EnumSet.noneOf(Direction.class);
        for(Direction side:Direction.Plane.HORIZONTAL)if((mask&(1<<side.get3DDataValue()))!=0)sides.add(side);
        return BlockModelType.getBars(false,sides);
    }
    public static void initialize(){
        var id=FunnyMod.id("item_pipe");var key=ResourceKey.create(Registries.BLOCK,id);
        var pipe=Registry.register(BuiltInRegistries.BLOCK,key,new ItemPipeBlock(Properties.ofFullCopy(Blocks.IRON_BLOCK).setId(key).strength(2).noOcclusion(),false));
        var selectiveId=FunnyMod.id("selective_item_pipe");var selectiveKey=ResourceKey.create(Registries.BLOCK,selectiveId);
        var filter=Registry.register(BuiltInRegistries.BLOCK,selectiveKey,new ItemPipeBlock(Properties.ofFullCopy(Blocks.IRON_BLOCK).setId(selectiveKey).strength(2).noOcclusion(),true));
        ENTITY=Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,id,FabricBlockEntityTypeBuilder.create(ItemPipeEntity::new,pipe,filter).build());
        PolymerBlockUtils.registerBlockEntity(ENTITY);
        var item=FunnyItems.register("item_pipe",p->new PolymerBlockItem(pipe,p,Items.IRON_INGOT,true),new Item.Properties().useBlockDescriptionPrefix());
        var filterItem=FunnyItems.register("selective_item_pipe",p->new PolymerBlockItem(filter,p,Items.IRON_INGOT,true),new Item.Properties().useBlockDescriptionPrefix());
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.REDSTONE_BLOCKS).register(tab->{tab.accept(item);tab.accept(filterItem);});
    }
    public boolean isSelective(){return selective;}
    /** Client-side outline/collision replacement for Polymer's narrower carrier blocks. */
    public static VoxelShape polymerHitbox(BlockState carrier){return POLYMER_HITBOXES.get(carrier);}
    @Override public MapCodec<ItemPipeBlock> codec(){return selective?SELECTIVE_CODEC:CODEC;}
    private static VoxelShape[] makeShapes(){
        // The generated pipe texture/model uses a 6/16-wide center tube
        // (coordinates 5..11). Give selection and collision one pixel of margin
        // on every side so the outline never cuts inside the visible tube.
        final int min=4,max=12;
        var core=Block.box(min,min,min,max,max,max);
        VoxelShape[] arms={Block.box(min,0,min,max,min,max),Block.box(min,max,min,max,16,max),
                Block.box(min,min,0,max,max,min),Block.box(min,min,max,max,max,16),
                Block.box(0,min,min,min,max,max),Block.box(max,min,min,16,max,max)};
        var result=new VoxelShape[64];
        for(int mask=0;mask<64;mask++){
            VoxelShape shape=core;
            for(int i=0;i<6;i++)if((mask&(1<<i))!=0)shape=Shapes.or(shape,arms[i]);
            result[mask]=shape.optimize();
        }
        return result;
    }
    static VoxelShape shapeForLinks(int mask){return SHAPES[mask&63];}
    @Override protected VoxelShape getShape(BlockState state,BlockGetter world,BlockPos pos,CollisionContext context){return shapeForLinks(state.getValue(LINKS));}
    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter world,BlockPos pos,CollisionContext context){return shapeForLinks(state.getValue(LINKS));}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){builder.add(LINKS);}
    @Override public BlockState getPolymerBlockState(BlockState state,PacketContext ctx){return clientModels[state.getValue(LINKS)];}
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){return defaultBlockState().setValue(LINKS,links(ctx.getLevel(),ctx.getClickedPos(),null,null));}
    @Override protected BlockState updateShape(BlockState state,LevelReader level,ScheduledTickAccess ticks,BlockPos pos,Direction direction,BlockPos neighbor,BlockState neighborState,RandomSource random){
        // A hopper placed after the pipe needs the same automatic connection as
        // a pipe placed after the hopper. Run it on the server after placement.
        if(neighborState.getBlock() instanceof HopperBlock)ticks.scheduleTick(pos,this,1);
        return state.setValue(LINKS,links(level,pos,direction,neighborState));
    }
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving){
        super.onPlace(state,level,pos,old,moving);
        if(level instanceof ServerLevel world && !old.is(this))alignAdjacentHoppers(world,pos);
    }
    @Override protected void tick(BlockState state,ServerLevel world,BlockPos pos,RandomSource random){alignAdjacentHoppers(world,pos);}

    private void alignAdjacentHoppers(ServerLevel world,BlockPos pipePos){
        for(Direction side:Direction.values()){
            var hopperPos=pipePos.relative(side);var towardPipe=side.getOpposite();
            if(towardPipe==Direction.UP || !world.hasChunkAt(hopperPos))continue; // Vanilla hoppers cannot point up.
            var hopper=world.getBlockState(hopperPos);if(!(hopper.getBlock() instanceof HopperBlock))continue;
            var current=hopper.getValue(HopperBlock.FACING);if(current==towardPipe)continue;
            var oldTarget=hopperPos.relative(current);if(!world.hasChunkAt(oldTarget))continue;
            var target=world.getBlockState(oldTarget);
            // Never hijack a working connection, including another pipe or machine.
            if(target.getBlock() instanceof ItemPipeBlock || target.getBlock() instanceof HopperBlock
                    || target.getBlock() instanceof ChestBlock || target.getBlock() instanceof BarrelBlock
                    || world.getBlockEntity(oldTarget) instanceof Container)continue;
            world.setBlockAndUpdate(hopperPos,hopper.setValue(HopperBlock.FACING,towardPipe));
        }
    }
    private int links(LevelReader world,BlockPos pos,Direction changed,BlockState updated){
        int mask=0;for(Direction side:Direction.values()){
            var at=pos.relative(side);var state=side==changed?updated:world.getBlockState(at);
            if(state.getBlock() instanceof ItemPipeBlock || state.getBlock() instanceof HopperBlock || state.getBlock() instanceof ChestBlock
                    || state.getBlock() instanceof BarrelBlock || world.getBlockEntity(at) instanceof Container)mask|=1<<side.get3DDataValue();
        }return mask;
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new ItemPipeEntity(pos,state);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){return l.isClientSide()?null:createTickerHelper(t,ENTITY,ItemPipeEntity::tick);}
    @Override protected InteractionResult useWithoutItem(BlockState s,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(!level.isClientSide() && level.getBlockEntity(pos) instanceof ItemPipeEntity pipe)player.openMenu(pipe);
        return InteractionResult.SUCCESS;
    }
}
