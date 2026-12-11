package de.funnymod.mixin;

import de.funnymod.FunnyMod;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;
import java.nio.file.Files;

/** Makes an extra runtime dimension read/write the configured save's real overworld chunks. */
@Mixin(LevelStorageSource.LevelStorageAccess.class)
abstract class MultiWorldStorageMixin {
    @Shadow public abstract Path getLevelPath(LevelResource resource);

    @Inject(method = "getDimensionPath", at = @At("HEAD"), cancellable = true)
    private void funnymod$useConfiguredWorldOverworldPath(
            ResourceKey<Level> dimension, CallbackInfoReturnable<Path> cir) {
        var id = dimension.identifier();
        if (!id.getNamespace().equals("funnymod") || !id.getPath().startsWith("multiworld_")) return;

        Path root = getLevelPath(LevelResource.ROOT);
        Path modernOverworld = DimensionType.getStorageFolder(Level.OVERWORLD, root);
        Path legacyRegion = root.resolve("region");
        Path overworldChunks = Files.isDirectory(modernOverworld.resolve("region"))
                ? modernOverworld
                : Files.isDirectory(legacyRegion) ? root : modernOverworld;
        FunnyMod.LOGGER.info("MultiWorld: Mappe Laufzeit-Dimension {} auf die echten Overworld-Chunks unter {}",
                id, overworldChunks);
        cir.setReturnValue(overworldChunks);
    }
}
