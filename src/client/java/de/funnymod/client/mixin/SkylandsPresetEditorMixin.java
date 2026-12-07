package de.funnymod.client.mixin;

import de.funnymod.client.skylands.SkylandsSettingsScreen;
import de.funnymod.skyblock.world.SkylandsChunkGenerator;
import de.funnymod.skyblock.world.SkylandsSettings;
import de.funnymod.skyblock.world.SkylandsWorldType;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * Liefert für den Skylands-Welttyp einen eigenen "Anpassen"-Editor.
 * Vanilla kennt nur die Editoren für Flachland und einzelne Biome.
 */
@Mixin(WorldCreationUiState.class)
public class SkylandsPresetEditorMixin {

    @Inject(method = "getPresetEditor", at = @At("HEAD"), cancellable = true)
    private void funnymod$skylandsPresetEditor(CallbackInfoReturnable<PresetEditor> cir) {
        WorldCreationUiState state = (WorldCreationUiState) (Object) this;
        WorldCreationUiState.WorldTypeEntry entry = state.getWorldType();
        if (entry == null || entry.preset() == null) {
            return;
        }

        Optional<?> key = entry.preset().unwrapKey();
        if (key.isEmpty() || !key.get().equals(SkylandsWorldType.SKYLANDS_PRESET_KEY)) {
            return;
        }

        cir.setReturnValue((parent, context) -> {
            ChunkGenerator generator = context.selectedDimensions().overworld();
            SkylandsSettings settings = generator instanceof SkylandsChunkGenerator skylands
                    ? skylands.settings()
                    : SkylandsSettings.DEFAULT;
            return new SkylandsSettingsScreen(parent, settings);
        });
    }
}
