package de.funnymod.client.skylands;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

/**
 * Ein Slider für eine Skylands-Einstellung. Der Slider arbeitet intern mit
 * 0..1 und rechnet auf den gewünschten Wertebereich um.
 */
public final class SkylandsSettingSlider extends AbstractSliderButton {

    private final Component label;
    private final double min;
    private final double max;
    private final double step;
    private final double defaultValue;
    private final DoubleConsumer onChange;
    private final DoubleFunction<Component> formatter;

    public SkylandsSettingSlider(Component label,
                                 double min, double max, double step,
                                 double value, double defaultValue,
                                 DoubleConsumer onChange,
                                 DoubleFunction<Component> formatter) {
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
        if (max <= min) {
            return 0.0;
        }
        return Mth.clamp((value - min) / (max - min), 0.0, 1.0);
    }

    private double actualValue() {
        double raw = min + value * (max - min);
        if (step > 0.0) {
            raw = Math.round(raw / step) * step;
        }
        return Mth.clamp(raw, min, max);
    }

    @Override
    protected void updateMessage() {
        setMessage(Component.empty()
                .append(label)
                .append(": ")
                .append(formatter.apply(actualValue())));
    }

    @Override
    protected void applyValue() {
        onChange.accept(actualValue());
    }

    public void reset() {
        this.value = normalize(defaultValue, min, max);
        applyValue();
        updateMessage();
    }
}
