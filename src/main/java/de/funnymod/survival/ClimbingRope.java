package de.funnymod.survival;

import de.funnymod.FunnyMod;
import de.funnymod.item.FunnyItems;
import eu.pb4.polymer.blocks.api.*;
import eu.pb4.polymer.core.api.item.PolymerBlockItem;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.shapes.*;

// Keep the reserved rope model state when Polymer maps blocks for vanilla clients.
public final class ClimbingRope extends Block implements PolymerTexturedBlock {
    private static final VoxelShape OUTLINE = Block.box(6,0,6,10,16,10);
    private final BlockState clientState;
    private ClimbingRope(Properties properties) {
        super(properties);
        clientState = PolymerBlockResourceUtils.requestBlock(BlockModelType.VINES,
                PolymerBlockModel.of(FunnyMod.id("block/climbing_rope")));
        if (clientState == null) throw new IllegalStateException("No vine model slot available for climbing rope");
    }
    public static void initialize() {
        PolymerResourcePackUtils.addModAssets(FunnyMod.MOD_ID);
        PolymerResourcePackUtils.markAsRequired();
        var id = FunnyMod.id("climbing_rope");
        var key = ResourceKey.create(Registries.BLOCK,id);
        var rope = Registry.register(BuiltInRegistries.BLOCK,key,new ClimbingRope(Properties.of()
                .setId(key).noCollision().strength(0.35f).sound(SoundType.WOOL)));
        var item = FunnyItems.register(id.getPath(), props -> new RopeItem(rope,props),new Item.Properties().useBlockDescriptionPrefix());
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS)
                .register(output -> output.accept(item));
    }
    @Override public BlockState getPolymerBlockState(BlockState state, PacketContext context) { return clientState; }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return OUTLINE; }
    @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (level.getBlockState(pos.above()).is(this)) return true;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            var support = pos.relative(side);
            if (level.getBlockState(support).isFaceSturdy(level,support,side.getOpposite())) return true;
        }
        return false;
    }
    @Override protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
            Direction side, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        if (!canSurvive(state,level,pos)) ticks.scheduleTick(pos,this,1);
        return state;
    }
    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!canSurvive(state,level,pos)) level.destroyBlock(pos,true);
    }
    private static final class RopeItem extends PolymerBlockItem {
        RopeItem(Block block, Properties props) { super(block, props, Items.STRING, true); }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var level = ctx.getLevel(); var hit = ctx.getClickedPos(); var face = ctx.getClickedFace();
            var target = hit.relative(face);
            if (level.getBlockState(hit).is(getBlock())) {
                target = hit.below();
                while (target.getY() >= level.getMinY() && level.getBlockState(target).is(getBlock())) target = target.below();
                face = Direction.DOWN;
            } else if (!face.getAxis().isHorizontal() || !level.getBlockState(hit).isFaceSturdy(level,hit,face)) return InteractionResult.FAIL;
            var player = ctx.getPlayer();
            if (target.getY() < level.getMinY() || !level.isEmptyBlock(target) || !level.getWorldBorder().isWithinBounds(target)
                    || player == null || !level.mayInteract(player,target) || !player.mayUseItemAt(target,face,ctx.getItemInHand())) return InteractionResult.FAIL;
            return place(BlockPlaceContext.at(new BlockPlaceContext(ctx),target,face));
        }
    }
}
