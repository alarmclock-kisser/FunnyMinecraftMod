package de.funnymod.mixin;

import de.funnymod.abyss.AbyssClientProjection;
import de.funnymod.abyss.AbyssClientCompatibility;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistrySynchronization;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.network.config.SynchronizeRegistriesTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.List;
import java.util.function.BiConsumer;

@Mixin(SynchronizeRegistriesTask.class)
abstract class AbyssVanillaRegistrySyncMixin {
    private static final Logger LOGGER = LoggerFactory.getLogger("AbyssVanillaProjection");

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
        return (registry, entries) -> {
            if (registry.equals(Registries.DIMENSION_TYPE)) {
                boolean containsAbyss = entries.stream()
                        .anyMatch(entry -> entry.id().equals(de.funnymod.FunnyMod.id("abyss")));
                boolean vanillaProjection = AbyssClientCompatibility.shouldProjectVanillaClient();
                LOGGER.info("Sending dimension-type registry to client (Abyss entry: {}, vanilla projection: {})",
                        containsAbyss, vanillaProjection);
                sink.accept(registry, vanillaProjection
                        ? AbyssClientProjection.projectDimensionTypes(entries)
                        : entries);
            } else {
                sink.accept(registry, entries);
            }
        };
    }
}
