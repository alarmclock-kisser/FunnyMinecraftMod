package de.funnymod.client.skylands;

import de.funnymod.skyblock.world.SkylandsChunkGenerator;
import de.funnymod.skyblock.world.SkylandsSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

/**
 * Anpassungsbildschirm für den Skylands-Welttyp. Wird über den
 * "Anpassen"-Knopf im Welt-Erstellungsmenü geöffnet.
 */
public final class SkylandsSettingsScreen extends OptionsSubScreen {

    private static final SkylandsSettings DEFAULTS = SkylandsSettings.DEFAULT;

    private final CreateWorldScreen parent;
    private final List<Runnable> resetActions = new ArrayList<>();
    private final List<AbstractWidget> pending = new ArrayList<>();

    private double landmassSize;
    private double density;
    private double connectivity;
    private double heightAmplitude;
    private double heightBandStrength;
    private double thickness;
    private double overhang;
    private double layerVariation;
    private int layers;
    private int layerSpacing;
    private boolean structurePlatforms;
    private boolean caveHoles;
    private boolean forceDifferentBiome;
    private int biomeSizeChunks;

    public SkylandsSettingsScreen(CreateWorldScreen parent, SkylandsSettings settings) {
        super(parent, Minecraft.getInstance().options,
                Component.translatable("funnymod.skylands.settings.title"));
        this.parent = parent;
        this.landmassSize = settings.landmassSize();
        this.density = settings.density();
        this.connectivity = settings.connectivity();
        this.heightAmplitude = settings.heightAmplitude();
        this.heightBandStrength = settings.heightBandStrength();
        this.thickness = settings.thickness();
        this.overhang = settings.overhang();
        this.layers = settings.layers();
        this.layerSpacing = settings.layerSpacing();
        this.layerVariation = settings.layerVariation();
        this.structurePlatforms = settings.structurePlatforms();
        this.caveHoles = settings.caveHoles();
        this.forceDifferentBiome = settings.forceDifferentBiome();
        this.biomeSizeChunks = settings.biomeSizeChunks();
    }

    @Override
    protected void addOptions() {
        resetActions.clear();
        pending.clear();

        addHeader("funnymod.skylands.settings.land");
        addSlider("funnymod.skylands.option.landmass_size",
                0.2, 2.0, 0.05, landmassSize, DEFAULTS.landmassSize(),
                value -> landmassSize = value, SkylandsSettingsScreen::multiplier);
        addSlider("funnymod.skylands.option.density",
                0.0, 1.0, 0.01, density, DEFAULTS.density(),
                value -> density = value, SkylandsSettingsScreen::percent);
        addSlider("funnymod.skylands.option.connectivity",
                0.0, 1.0, 0.01, connectivity, DEFAULTS.connectivity(),
                value -> connectivity = value, SkylandsSettingsScreen::percent);
        addSlider("funnymod.skylands.option.biome_size",
                2, 64, 2, biomeSizeChunks, DEFAULTS.biomeSizeChunks(),
                value -> biomeSizeChunks = (int) Math.round(value), SkylandsSettingsScreen::chunks);
        addSlider("funnymod.skylands.option.thickness",
                0.5, 2.0, 0.05, thickness, DEFAULTS.thickness(),
                value -> thickness = value, SkylandsSettingsScreen::multiplier);
        addToggle("funnymod.skylands.option.force_different_biome",
                forceDifferentBiome, DEFAULTS.forceDifferentBiome(),
                value -> forceDifferentBiome = value);

        addHeader("funnymod.skylands.settings.height");
        addSlider("funnymod.skylands.option.height_amplitude",
                0.2, 2.0, 0.05, heightAmplitude, DEFAULTS.heightAmplitude(),
                value -> heightAmplitude = value, SkylandsSettingsScreen::multiplier);
        addSlider("funnymod.skylands.option.height_band_strength",
                0.0, 1.0, 0.01, heightBandStrength, DEFAULTS.heightBandStrength(),
                value -> heightBandStrength = value, SkylandsSettingsScreen::percent);
        addSlider("funnymod.skylands.option.overhang",
                0.0, 2.0, 0.05, overhang, DEFAULTS.overhang(),
                value -> overhang = value, SkylandsSettingsScreen::multiplier);
        addToggle("funnymod.skylands.option.cave_holes",
                caveHoles, DEFAULTS.caveHoles(), value -> caveHoles = value);

        addHeader("funnymod.skylands.settings.layers");
        addSlider("funnymod.skylands.option.layers",
                1, 4, 1, layers, DEFAULTS.layers(),
                value -> layers = (int) Math.round(value), SkylandsSettingsScreen::integer);
        addSlider("funnymod.skylands.option.layer_spacing",
                40, 160, 4, layerSpacing, DEFAULTS.layerSpacing(),
                value -> layerSpacing = (int) Math.round(value), SkylandsSettingsScreen::blocks);
        addSlider("funnymod.skylands.option.layer_variation",
                0.0, 1.0, 0.01, layerVariation, DEFAULTS.layerVariation(),
                value -> layerVariation = value, SkylandsSettingsScreen::percent);
        addToggle("funnymod.skylands.option.structure_platforms",
                structurePlatforms, DEFAULTS.structurePlatforms(),
                value -> structurePlatforms = value);

        flushPending();
    }

    private void addHeader(String key) {
        flushPending();
        list.addHeader(Component.translatable(key));
    }

    private void addSlider(String labelKey,
                           double min, double max, double step,
                           double value, double defaultValue,
                           DoubleConsumer setter,
                           DoubleFunction<Component> formatter) {
        SkylandsSettingSlider slider = new SkylandsSettingSlider(
                Component.translatable(labelKey), min, max, step,
                value, defaultValue, setter, formatter);
        slider.setTooltip(Tooltip.create(
                Component.translatable(labelKey + ".tooltip")));
        resetActions.add(slider::reset);
        pending.add(slider);
        flushIfFull();
    }

    private void addToggle(String labelKey, boolean value, boolean defaultValue,
                           Consumer<Boolean> setter) {
        CycleButton<Boolean> button = CycleButton.onOffBuilder(value).create(
                0, 0, 150, 20,
                Component.translatable(labelKey),
                (cycleButton, newValue) -> setter.accept(newValue));
        button.setTooltip(Tooltip.create(
                Component.translatable(labelKey + ".tooltip")));
        resetActions.add(() -> {
            button.setValue(defaultValue);
            setter.accept(defaultValue);
        });
        pending.add(button);
        flushIfFull();
    }

    private void flushIfFull() {
        if (pending.size() >= 2) {
            list.addSmall(pending.remove(0), pending.remove(0));
        }
    }

    private void flushPending() {
        while (!pending.isEmpty()) {
            AbstractWidget first = pending.remove(0);
            AbstractWidget second = pending.isEmpty() ? null : pending.remove(0);
            list.addSmall(first, second);
        }
    }

    @Override
    protected void addFooter() {
        Button reset = Button.builder(
                        Component.translatable("controls.reset"),
                        button -> resetAll())
                .width(150)
                .build();
        Button done = Button.builder(
                        CommonComponents.GUI_DONE,
                        button -> applyAndClose())
                .width(150)
                .build();

        LinearLayout row = LinearLayout.horizontal().spacing(8);
        row.addChild(reset);
        row.addChild(done);
        layout.addToFooter(row);
    }

    private void resetAll() {
        for (Runnable action : resetActions) {
            action.run();
        }
    }

    private void applyAndClose() {
        applySettings();
        super.onClose();
    }

    private void applySettings() {
        SkylandsSettings settings = new SkylandsSettings(
                landmassSize, density, connectivity,
                heightAmplitude, heightBandStrength,
                thickness, overhang,
                layers, layerSpacing, layerVariation,
                structurePlatforms, caveHoles, forceDifferentBiome, biomeSizeChunks
        );

        parent.getUiState().updateDimensions((registryAccess, dimensions) -> {
            if (dimensions.overworld() instanceof SkylandsChunkGenerator skylands) {
                return dimensions.replaceOverworldGenerator(
                        registryAccess, skylands.withSettings(settings));
            }
            return dimensions;
        });
    }

    private static Component multiplier(double value) {
        return Component.literal(String.format(Locale.ROOT, "%.2fx", value));
    }

    private static Component percent(double value) {
        return Component.literal(Math.round(value * 100.0) + "%");
    }

    private static Component integer(double value) {
        return Component.literal(Integer.toString((int) Math.round(value)));
    }

    private static Component blocks(double value) {
        return Component.translatable("funnymod.skylands.value.blocks",
                (int) Math.round(value));
    }

    private static Component chunks(double value) {
        return Component.translatable("funnymod.skylands.value.chunks",
                (int) Math.round(value));
    }
}
