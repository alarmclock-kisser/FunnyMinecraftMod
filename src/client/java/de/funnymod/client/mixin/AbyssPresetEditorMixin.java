package de.funnymod.client.mixin;

import de.funnymod.abyss.AbyssChunkGenerator;
import de.funnymod.abyss.AbyssSettings;
import de.funnymod.abyss.AbyssWorldType;
import de.funnymod.client.abyss.AbyssSettingsScreen;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/** Supplies the Abyss-specific "Customize" screen in the create-world flow. */
@Mixin(WorldCreationUiState.class)
public class AbyssPresetEditorMixin {
    @Inject(method = "getPresetEditor", at = @At("HEAD"), cancellable = true)
    private void funnymod$abyssPresetEditor(CallbackInfoReturnable<PresetEditor> cir) {
        WorldCreationUiState state = (WorldCreationUiState) (Object) this;
        WorldCreationUiState.WorldTypeEntry entry = state.getWorldType();
        if (entry == null || entry.preset() == null) return;

        Optional<?> key = entry.preset().unwrapKey();
        if (key.isEmpty() || !key.get().equals(AbyssWorldType.ABYSS_PRESET_KEY)) return;

        cir.setReturnValue((parent, context) -> {
            ChunkGenerator generator = context.selectedDimensions().overworld();
            AbyssSettings settings = generator instanceof AbyssChunkGenerator abyss
                    ? abyss.settings() : AbyssSettings.DEFAULT;
            return new AbyssSettingsScreen(parent, settings);
        });
    }
}
