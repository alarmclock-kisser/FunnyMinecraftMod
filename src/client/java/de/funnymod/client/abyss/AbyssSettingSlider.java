package de.funnymod.client.abyss;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

/** Range-aware slider used by the Abyss world creation editor. */
final class AbyssSettingSlider extends AbstractSliderButton {
    private final Component label;
    private final double min;
    private final double max;
    private final double step;
    private final double defaultValue;
    private final DoubleConsumer onChange;
    private final DoubleFunction<Component> formatter;

    AbyssSettingSlider(Component label, double min, double max, double step,
                       double value, double defaultValue,
                       DoubleConsumer onChange, DoubleFunction<Component> formatter) {
        super(0, 0, 150, 20, Component.empty(), normalize(value, min, max));
        this.label = label;
        this.min = min;
        this.max = max;
        this.step = step;
        this.defaultValue = defaultValue;
        this.onChange = onChange;
        this.formatter = formatter;
        updateMessage();
    }

    private static double normalize(double value, double min, double max) {
        return max <= min ? 0.0 : Mth.clamp((value - min) / (max - min), 0.0, 1.0);
    }

    private double actualValue() {
        double result = min + value * (max - min);
        if (step > 0.0) result = Math.round(result / step) * step;
        return Mth.clamp(result, min, max);
    }

    @Override
    protected void updateMessage() {
        setMessage(Component.empty().append(label).append(": ").append(formatter.apply(actualValue())));
    }

    @Override
    protected void applyValue() {
        onChange.accept(actualValue());
    }

    void reset() {
        value = normalize(defaultValue, min, max);
        applyValue();
        updateMessage();
    }
}
