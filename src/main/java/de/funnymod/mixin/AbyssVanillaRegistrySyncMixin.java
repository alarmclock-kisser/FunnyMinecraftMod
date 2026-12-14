package de.funnymod.mixin;

import de.funnymod.abyss.AbyssClientProjection;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistrySynchronization;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.network.config.SynchronizeRegistriesTask;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.List;
import java.util.function.BiConsumer;

@Mixin(SynchronizeRegistriesTask.class)
abstract class AbyssVanillaRegistrySyncMixin {
    @ModifyArg(
            method = "sendRegistries",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/core/RegistrySynchronization;packRegistries(Lcom/mojang/serialization/DynamicOps;Lnet/minecraft/core/RegistryAccess;Ljava/util/Set;Ljava/util/function/BiConsumer;)V"
            ),
            index = 3
    )
    private BiConsumer<ResourceKey<? extends Registry<?>>, List<RegistrySynchronization.PackedRegistryEntry>>
    funnymod$projectAbyssDimensionTypeForVanilla(
            BiConsumer<ResourceKey<? extends Registry<?>>, List<RegistrySynchronization.PackedRegistryEntry>> sink) {
        return (registry, entries) -> sink.accept(registry,
                registry.equals(Registries.DIMENSION_TYPE)
                        ? AbyssClientProjection.projectDimensionTypes(entries)
                        : entries);
    }
}
