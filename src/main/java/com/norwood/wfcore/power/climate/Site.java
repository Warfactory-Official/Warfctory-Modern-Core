package com.norwood.wfcore.power.climate;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.Level;

/**
 * Weather a machine stands in.
 *
 * @param celsius air temperature
 * @param beyond  degrees above the hot line, negative below the cold line, 0 between
 * @param humid   jungles and swamps
 */
public record Site(double celsius, double beyond, boolean humid) {

    public static Site at(Level level, BlockPos pos) {
        double celsius = Climate.ambient(level, pos);
        return new Site(celsius, ClimateMath.beyond(celsius, ClimateSettings.COLD_BELOW.get(), ClimateSettings.HOT_ABOVE.get()),
                Climate.humidity(level, pos) > ClimateSettings.HUMID_ABOVE.get());
    }

    public double heat() {
        return Math.max(0, beyond);
    }

    public double frost() {
        return Math.max(0, -beyond);
    }

    /** One line per effect that is not 0, each after a line break; {@code tenths} in the order of {@code effects}. */
    public static Component lines(int[] tenths, String... effects) {
        MutableComponent out = Component.empty();
        for (int i = 0; i < effects.length; i++) {
            if (tenths[i] == 0) continue;
            int size = Math.abs(tenths[i]);
            out.append("\n").append(Component.translatable("wfcore.power.climate." + effects[i] + (tenths[i] > 0 ? ".more" : ".less"),
                    size % 10 == 0 ? Integer.toString(size / 10) : size / 10 + "." + size % 10));
        }
        return out;
    }
}
