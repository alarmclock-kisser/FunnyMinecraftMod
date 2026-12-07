package de.funnymod.tree;

import com.mojang.serialization.MapCodec;
import de.funnymod.FunnyMod;
import de.funnymod.item.FunnyItems;
import eu.pb4.polymer.blocks.api.BlockModelType;
import eu.pb4.polymer.blocks.api.PolymerBlockModel;
import eu.pb4.polymer.blocks.api.PolymerBlockResourceUtils;
import eu.pb4.polymer.blocks.api.PolymerTexturedBlock;
import eu.pb4.polymer.core.api.item.PolymerBlockItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/** Custom server-side sapling, displayed as a plant to unmodified clients. */
public final class GoldenSaplingBlock extends SaplingBlock implements PolymerTexturedBlock {
    private static final MapCodec<GoldenSaplingBlock> OAK_CODEC = simpleCodec(p -> new GoldenSaplingBlock(false, p));
    private static final MapCodec<GoldenSaplingBlock> BIRCH_CODEC = simpleCodec(p -> new GoldenSaplingBlock(true, p));
    private final boolean birch;
    private final BlockState clientState;

    private GoldenSaplingBlock(boolean birch, BlockBehaviour.Properties properties) {
        super(birch ? TreeGrower.BIRCH : TreeGrower.OAK, properties);
        this.birch = birch;
        String name = birch ? "golden_birch_sapling" : "golden_oak_sapling";
        clientState = java.util.Objects.requireNonNull(PolymerBlockResourceUtils.requestBlock(
                BlockModelType.PLANT, PolymerBlockModel.of(FunnyMod.id("block/" + name))),
                "No plant model slot for " + name);
    }

    public static void initialize() {
        register("golden_oak_sapling", false);
        register("golden_birch_sapling", true);
    }

    private static void register(String name, boolean birch) {
        var id = FunnyMod.id(name);
        var key = ResourceKey.create(Registries.BLOCK, id);
        var block = Registry.register(BuiltInRegistries.BLOCK, key,
                new GoldenSaplingBlock(birch, BlockBehaviour.Properties.ofFullCopy(
                        birch ? Blocks.BIRCH_SAPLING : Blocks.OAK_SAPLING).setId(key)));
        var item = FunnyItems.register(name, p -> new PolymerBlockItem(block, p,
                birch ? Items.BIRCH_SAPLING : Items.OAK_SAPLING, true),
                new Item.Properties().useBlockDescriptionPrefix());
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(tab -> tab.accept(item));
    }

    @Override public MapCodec<? extends SaplingBlock> codec() { return birch ? BIRCH_CODEC : OAK_CODEC; }
    @Override public BlockState getPolymerBlockState(BlockState state, PacketContext context) { return clientState; }

    @Override public void advanceTree(ServerLevel world, BlockPos pos, BlockState state, RandomSource random) {
        if (state.getValue(STAGE) == 0) {
            world.setBlock(pos, state.cycle(STAGE), 4);
        } else {
            BigTreeGrowth.growGolden(world, pos, state, random, birch);
        }
    }
}
