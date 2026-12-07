package de.funnymod.mixin;

import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Erlaubt es dem SkyBlock-Generator, das geschützte BiomeSource-Feld des
 * ChunkGenerators durch die inselbewusste Biom-Sicht zu ersetzen.
 *
 * <p>Vanilla prüft bei der Strukturgenerierung gegen dieses Feld, nicht
 * gegen {@link ChunkGenerator#getBiomeSource()}. Ohne den Tausch würden
 * Dörfer, Strongholds usw. gegen die normalen Overworld-Biome geprüft und
 * deshalb auf den Inseln meist verworfen oder an falschen Stellen gebaut.</p>
 */
@Mixin(ChunkGenerator.class)
public interface ChunkGeneratorAccessor {

    @Mutable
    @Accessor("biomeSource")
    void funnymod$setBiomeSource(BiomeSource biomeSource);
}
