package com.norwood.wfcore.power.storage;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.IElectricItem;
import com.gregtechceu.gtceu.api.item.IGTTool;
import com.gregtechceu.gtceu.common.data.machines.GTMultiMachines;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Wear, as players read it. */
public final class StorageTooltip {

    private StorageTooltip() {}

    static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.is(GTMultiMachines.POWER_SUBSTATION.asItem())) {
            substationItem(event.getToolTip());
            return;
        }
        if (ToolBattery.electricTool(stack)) {
            tool(stack, event.getToolTip());
            return;
        }
        IElectricItem item = GTCapabilityHelper.getElectricItem(stack);
        if (item == null || !item.chargeable() || !item.canProvideChargeExternally()) return;
        List<Component> lines = event.getToolTip();
        BatteryWear wear = Cells.wear(stack);
        lines.add(Component.translatable("wfcore.power.storage.rate",
                String.format(Locale.ROOT, "%.2f", StorageTuning.wearRate(stack))).withStyle(ChatFormatting.GRAY));
        wear(wear, lines);
        if (wear.refurbs() > 0) {
            lines.add(Component.translatable("wfcore.power.storage.refurbs", wear.refurbs(),
                    percent(Math.pow(1 - StorageTuning.REFURBISH_LOSS.get(), wear.refurbs())))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        if (Cells.spentIngredient(stack)) {
            lines.add(Component.translatable("wfcore.power.storage.spent_ingredient").withStyle(ChatFormatting.RED));
        }
    }

    /** GT's passive drain lines give way to the loss and leak settings. */
    private static void substationItem(List<Component> lines) {
        int at = lines.size();
        for (int i = lines.size() - 1; i >= 0; i--) {
            if (lines.get(i).getContents() instanceof TranslatableContents text &&
                    (text.getKey().equals("gtceu.machine.power_substation.tooltip.3") ||
                            text.getKey().equals("gtceu.machine.power_substation.tooltip.4"))) {
                lines.remove(i);
                at = i;
            }
        }
        lines.add(at, substationLosses(percent(StorageTuning.SUBSTATION_LOSS.get()),
                percent(StorageTuning.SUBSTATION_LEAK.get())).copy().withStyle(ChatFormatting.GRAY));
    }

    /** Both substation losses as one line, from {@link #percent} texts. */
    public static Component substationLosses(String loss, String leak) {
        return Component.translatable("wfcore.power.storage.substation.losses", loss, leak);
    }

    private static void tool(ItemStack stack, List<Component> lines) {
        ItemStack battery = ToolBattery.battery(stack);
        Component name = !ToolBattery.swappable(stack)
                ? Component.translatable("wfcore.power.storage.tool.built_in")
                : battery.isEmpty() ? Component.translatable("wfcore.power.storage.tool.none") : battery.getHoverName();
        lines.add(Component.translatable("wfcore.power.storage.tool.battery", name).withStyle(ChatFormatting.GRAY));
        if (!battery.isEmpty()) wear(Cells.wear(battery), lines);
        lines.add(Component.translatable("wfcore.power.storage.tool.hint",
                GTValues.VN[((IGTTool) stack.getItem()).getElectricTier()]).withStyle(ChatFormatting.DARK_GRAY));
    }

    private static void wear(BatteryWear wear, List<Component> lines) {
        if (wear.dead()) {
            lines.add(Component.translatable("wfcore.power.storage.dead").withStyle(ChatFormatting.RED));
        } else if (wear.wear() > 0) {
            lines.add(Component.translatable("wfcore.power.storage.wear", percent(wear.wear()))
                    .withStyle(ChatFormatting.GOLD));
        }
    }

    /** Line of a buffer's charge bar: mean and worst wear of its batteries. */
    public static Component buffer(List<ItemStack> stacks) {
        double sum = 0, worst = 0;
        int count = 0;
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) continue;
            double wear = Cells.wear(stack).wear();
            sum += wear;
            worst = Math.max(worst, wear);
            count++;
        }
        return Component.translatable("wfcore.power.storage.buffer", percent(count == 0 ? 0 : sum / count),
                percent(worst));
    }

    public static String substation(Map<String, BatteryWear> wear) {
        StringBuilder out = new StringBuilder();
        wear.forEach((type, value) -> {
            if (!out.isEmpty()) out.append(", ");
            out.append(type.split("_")[0].toUpperCase(Locale.ROOT)).append(' ');
            out.append(value.dead() ? "dead" : percent(value.wear()));
        });
        return out.toString();
    }

    public static String percent(double share) {
        return String.format(Locale.ROOT, "%.1f%%", share * 100);
    }
}
