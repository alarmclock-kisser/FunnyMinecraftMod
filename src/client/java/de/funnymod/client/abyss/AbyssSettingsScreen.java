package de.funnymod.client.abyss;

import de.funnymod.abyss.AbyssChunkGenerator;
import de.funnymod.abyss.AbyssSettings;
import de.funnymod.abyss.OceanIslandSettings;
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

/** World-creation editor for the Abyss generator, including optional ocean islands. */
public final class AbyssSettingsScreen extends OptionsSubScreen {
    private static final AbyssSettings DEFAULTS = AbyssSettings.DEFAULT;
    private final CreateWorldScreen parent;
    private final List<Runnable> resetActions = new ArrayList<>();
    private final List<AbstractWidget> pending = new ArrayList<>();

    private int maxDepth;
    private int baseRadius;
    private int islandRadius;
    private int wallThickness;
    private double layerTransitionWidth;
    private double surfaceNoise;
    private int ledgeReach;
    private int ledgeThickness;
    private double ledgeConnectivity;
    private final double caveDensity;
    private final boolean enableMobs;
    private boolean enableForceField;
    private boolean enableCurse;
    private boolean enableStructures;
    private boolean generateOceanIslands;
    private int oceanIslandCount;
    private int oceanIslandMinDistance;
    private int oceanIslandMinRadius;
    private int oceanIslandMaxRadius;
    private int oceanIslandSpacing;

    public AbyssSettingsScreen(CreateWorldScreen parent, AbyssSettings settings) {
        super(parent, Minecraft.getInstance().options,
                Component.translatable("funnymod.abyss.settings.title"));
        this.parent = parent;
        this.maxDepth = settings.maxDepth();
        this.baseRadius = settings.baseRadius();
        this.islandRadius = settings.islandRadius();
        this.wallThickness = settings.wallThickness();
        this.layerTransitionWidth = settings.layerTransitionWidth();
        this.surfaceNoise = settings.surfaceNoise();
        this.ledgeReach = settings.ledgeReach();
        this.ledgeThickness = settings.ledgeThickness();
        this.ledgeConnectivity = settings.ledgeConnectivity();
        this.caveDensity = settings.caveDensity();
        this.enableMobs = settings.enableMobs();
        this.enableForceField = settings.enableForceField();
        this.enableCurse = settings.enableCurse();
        this.enableStructures = settings.enableStructures();
        OceanIslandSettings islands = settings.oceanIslands();
        this.generateOceanIslands = islands.enabled();
        this.oceanIslandCount = islands.count();
        this.oceanIslandMinDistance = islands.minDistance();
        this.oceanIslandMinRadius = islands.minRadius();
        this.oceanIslandMaxRadius = islands.maxRadius();
        this.oceanIslandSpacing = islands.spacing();
    }

    @Override
    protected void addOptions() {
        resetActions.clear();
        pending.clear();

        addHeader("funnymod.abyss.settings.island");
        addSlider("funnymod.abyss.option.max_depth", 256, 20000, 16,
                maxDepth, DEFAULTS.maxDepth(), value -> maxDepth = rounded(value), AbyssSettingsScreen::blocks);
        addSlider("funnymod.abyss.option.base_radius", 100, 2000, 32,
                baseRadius, DEFAULTS.baseRadius(), value -> baseRadius = rounded(value), AbyssSettingsScreen::blocks);
        addSlider("funnymod.abyss.option.island_radius", 1000, 32000, 256,
                islandRadius, DEFAULTS.islandRadius(), value -> islandRadius = rounded(value), AbyssSettingsScreen::blocks);
        addSlider("funnymod.abyss.option.wall_thickness", 8, 256, 8,
                wallThickness, DEFAULTS.wallThickness(), value -> wallThickness = rounded(value), AbyssSettingsScreen::blocks);

        addHeader("funnymod.abyss.settings.shape");
        addSlider("funnymod.abyss.option.layer_transition_width", 5, 200, 5,
                layerTransitionWidth, DEFAULTS.layerTransitionWidth(), value -> layerTransitionWidth = value,
                AbyssSettingsScreen::blocks);
        addSlider("funnymod.abyss.option.surface_noise", 0, 1, 0.01,
                surfaceNoise, DEFAULTS.surfaceNoise(), value -> surfaceNoise = value,
                AbyssSettingsScreen::percent);
        addHeader("funnymod.abyss.settings.ledges");
        addSlider("funnymod.abyss.option.ledge_reach", 32, 256, 16,
                ledgeReach, DEFAULTS.ledgeReach(), value -> ledgeReach = rounded(value),
                AbyssSettingsScreen::blocks);
        addSlider("funnymod.abyss.option.ledge_thickness", 8, 64, 4,
                ledgeThickness, DEFAULTS.ledgeThickness(), value -> ledgeThickness = rounded(value),
                AbyssSettingsScreen::blocks);
        addSlider("funnymod.abyss.option.ledge_connectivity", 0, 1, 0.05,
                ledgeConnectivity, DEFAULTS.ledgeConnectivity(), value -> ledgeConnectivity = value,
                AbyssSettingsScreen::percent);
        addToggle("funnymod.abyss.option.structures", enableStructures, DEFAULTS.enableStructures(),
                value -> enableStructures = value);

        addHeader("funnymod.abyss.settings.gameplay");
        addToggle("funnymod.abyss.option.force_field", enableForceField, DEFAULTS.enableForceField(),
                value -> enableForceField = value);
        addToggle("funnymod.abyss.option.curse", enableCurse, DEFAULTS.enableCurse(),
                value -> enableCurse = value);

        addHeader("funnymod.abyss.settings.ocean_islands");
        addToggle("funnymod.abyss.option.ocean_islands", generateOceanIslands,
                DEFAULTS.oceanIslands().enabled(), value -> generateOceanIslands = value);
        addSlider("funnymod.abyss.option.ocean_island_count", 0, 64, 1,
                oceanIslandCount, DEFAULTS.oceanIslands().count(),
                value -> oceanIslandCount = rounded(value), AbyssSettingsScreen::integer);
        addSlider("funnymod.abyss.option.ocean_island_min_distance", 256, 16000, 256,
                oceanIslandMinDistance, DEFAULTS.oceanIslands().minDistance(),
                value -> oceanIslandMinDistance = rounded(value), AbyssSettingsScreen::blocks);
        addSlider("funnymod.abyss.option.ocean_island_min_radius", 32, 1024, 32,
                oceanIslandMinRadius, DEFAULTS.oceanIslands().minRadius(),
                value -> oceanIslandMinRadius = rounded(value), AbyssSettingsScreen::blocks);
        addSlider("funnymod.abyss.option.ocean_island_max_radius", 64, 4096, 64,
                oceanIslandMaxRadius, DEFAULTS.oceanIslands().maxRadius(),
                value -> oceanIslandMaxRadius = rounded(value), AbyssSettingsScreen::blocks);
        addSlider("funnymod.abyss.option.ocean_island_spacing", 128, 4096, 128,
                oceanIslandSpacing, DEFAULTS.oceanIslands().spacing(),
                value -> oceanIslandSpacing = rounded(value), AbyssSettingsScreen::blocks);

        flushPending();
    }

    private void addHeader(String key) {
        flushPending();
        list.addHeader(Component.translatable(key));
    }

    private void addSlider(String key, double min, double max, double step, double value, double defaultValue,
                           DoubleConsumer setter, DoubleFunction<Component> formatter) {
        AbyssSettingSlider slider = new AbyssSettingSlider(Component.translatable(key), min, max, step,
                value, defaultValue, setter, formatter);
        slider.setTooltip(Tooltip.create(Component.translatable(key + ".tooltip")));
        resetActions.add(slider::reset);
        pending.add(slider);
        flushIfFull();
    }

    private void addToggle(String key, boolean value, boolean defaultValue, Consumer<Boolean> setter) {
        CycleButton<Boolean> button = CycleButton.onOffBuilder(value).create(0, 0, 150, 20,
                Component.translatable(key), (cycleButton, newValue) -> setter.accept(newValue));
        button.setTooltip(Tooltip.create(Component.translatable(key + ".tooltip")));
        resetActions.add(() -> {
            button.setValue(defaultValue);
            setter.accept(defaultValue);
        });
        pending.add(button);
        flushIfFull();
    }

    private void flushIfFull() {
        if (pending.size() >= 2) list.addSmall(pending.remove(0), pending.remove(0));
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
        Button reset = Button.builder(Component.translatable("controls.reset"), button -> resetAll())
                .width(150).build();
        Button done = Button.builder(CommonComponents.GUI_DONE, button -> applyAndClose())
                .width(150).build();
        LinearLayout row = LinearLayout.horizontal().spacing(8);
        row.addChild(reset);
        row.addChild(done);
        layout.addToFooter(row);
    }

    private void resetAll() {
        for (Runnable action : resetActions) action.run();
    }

    private void applyAndClose() {
        applySettings();
        super.onClose();
    }

    private void applySettings() {
        OceanIslandSettings islands = new OceanIslandSettings(generateOceanIslands, oceanIslandCount,
                oceanIslandMinDistance, oceanIslandMinRadius, oceanIslandMaxRadius, oceanIslandSpacing);
        AbyssSettings settings = new AbyssSettings(maxDepth, baseRadius, islandRadius, wallThickness,
                enableForceField, enableCurse, layerTransitionWidth, surfaceNoise,
                caveDensity, ledgeReach, ledgeThickness, ledgeConnectivity,
                enableStructures, enableMobs, islands);

        parent.getUiState().updateDimensions((registryAccess, dimensions) -> {
            if (dimensions.overworld() instanceof AbyssChunkGenerator abyss) {
                return dimensions.replaceOverworldGenerator(registryAccess, abyss.withSettings(settings));
            }
            return dimensions;
        });
    }

    private static int rounded(double value) { return (int) Math.round(value); }
    private static Component integer(double value) { return Component.literal(Integer.toString(rounded(value))); }
    private static Component blocks(double value) {
        return Component.translatable("funnymod.abyss.value.blocks", rounded(value));
    }
    private static Component percent(double value) {
        return Component.literal(Math.round(value * 100.0) + "%");
    }
}
