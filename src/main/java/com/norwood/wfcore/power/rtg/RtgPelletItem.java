package com.norwood.wfcore.power.rtg;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import com.norwood.wfcore.reactor.ReactorTuning;

import java.util.List;

public class RtgPelletItem extends Item {

    public RtgPelletItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    /** Loaded ticks this pellet has behind it. */
    public static int used(ItemStack stack) {
        return stack.getOrDefault(RtgContent.USED_TICKS, 0);
    }

    static ReactorTuning.Fuel row(ItemStack stack) {
        ReactorTuning.Fuel row = RtgContent.TUNING.fuel(stack);
        if (row == null) throw new IllegalStateException("No RTG tuning for " + stack);
        return row;
    }

    public static long life(ItemStack stack) {
        return Math.round(row(stack).get(RtgContent.LIFE_DAYS) * RtgMath.TICKS_PER_DAY);
    }

    public static double power(ItemStack stack) {
        ReactorTuning.Fuel row = row(stack);
        return row.get(RtgContent.POWER) * RtgMath.share(used(stack), life(stack), row.get(RtgContent.END_SHARE));
    }

    public static long ticksLeft(ItemStack stack) {
        return Math.max(0, life(stack) - used(stack));
    }

    public static Component time(long seconds) {
        long days = seconds / 86_400, hours = seconds / 3_600 % 24, minutes = seconds / 60 % 60;
        if (days > 0) return Component.translatable("wfcore.rtg.time.days", days, hours);
        if (hours > 0) return Component.translatable("wfcore.rtg.time.hours", hours, minutes);
        return Component.translatable("wfcore.rtg.time.minutes", minutes, seconds % 60);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return used(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return (int) Math.max(0, Math.min(13, Math.round(13.0 * ticksLeft(stack) / life(stack))));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x7CDB4A;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("wfcore.rtg.pellet.power", "%.1f".formatted(power(stack))).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("wfcore.rtg.pellet.left", time(ticksLeft(stack) / 20)).withStyle(ChatFormatting.GRAY));
    }
}
