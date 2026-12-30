package com.norwood.wfcore.power.storage;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.event.GrindstoneEvent;
import net.neoforged.neoforge.event.ItemStackedOnOtherEvent;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;

import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.item.IGTTool;
import com.gregtechceu.gtceu.api.item.capability.ElectricItem;
import com.gregtechceu.gtceu.api.item.datacomponents.SimpleEnergyContent;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;

import com.norwood.wfcore.power.climate.Climate;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The swappable battery of an electric tool. No component: GT's built in cell. Component present: the tool's
 * {@code ENERGY_CONTENT} is the only charge, the stored stack is held at 0 and gets the charge back on removal.
 */
public final class ToolBattery {

    private ToolBattery() {}

    public static boolean electricTool(ItemStack stack) {
        return stack.getItem() instanceof IGTTool tool && tool.isElectric();
    }

    /** True once the built in cell has been replaced, with or without a battery in place. */
    public static boolean swappable(ItemStack stack) {
        return stack.has(StorageContent.TOOL_BATTERY.get());
    }

    public static boolean installed(ItemStack stack) {
        ItemContainerContents held = stack.get(StorageContent.TOOL_BATTERY.get());
        return held != null && held.nonEmptyStream().findAny().isPresent();
    }

    /** Copy of the installed battery, its charge left on the tool; empty if none. */
    public static ItemStack battery(ItemStack tool) {
        ItemContainerContents held = tool.get(StorageContent.TOOL_BATTERY.get());
        return held == null ? ItemStack.EMPTY : held.copyOne();
    }

    public static boolean singleUse(ItemStack tool) {
        ItemStack battery = battery(tool);
        return !battery.isEmpty() && !cell(battery).chargeable();
    }

    public static boolean accepts(ItemStack tool, ItemStack battery) {
        return electricTool(tool) && battery.getCount() == 1 && !Cells.dead(battery) &&
                GTCapabilityHelper.getElectricItem(battery) instanceof ElectricItem cell &&
                cell.canProvideChargeExternally() && cell.getTier() == ((IGTTool) tool.getItem()).getElectricTier();
    }

    private static ElectricItem cell(ItemStack battery) {
        return (ElectricItem) GTCapabilityHelper.getElectricItem(battery);
    }

    private static void install(ItemStack tool, ItemStack battery) {
        ElectricItem cell = cell(battery);
        SimpleEnergyContent content = battery.get(GTDataComponents.ENERGY_CONTENT);
        tool.set(GTDataComponents.ENERGY_CONTENT,
                new SimpleEnergyContent(cell.getMaxCharge(), cell.getCharge(), content.infinite(), false));
        ItemStack stored = battery.copy();
        stored.set(GTDataComponents.ENERGY_CONTENT, content.withCharge(0));
        tool.set(StorageContent.TOOL_BATTERY.get(), ItemContainerContents.fromItems(List.of(stored)));
    }

    /** Takes the battery out, holding the tool's charge. Empty, and no change, if there is none. */
    public static ItemStack remove(ItemStack tool) {
        ItemStack battery = battery(tool);
        if (battery.isEmpty()) return battery;
        battery.set(GTDataComponents.ENERGY_CONTENT, battery.get(GTDataComponents.ENERGY_CONTENT)
                .withCharge(tool.get(GTDataComponents.ENERGY_CONTENT).charge()));
        empty(tool);
        return battery;
    }

    private static void empty(ItemStack tool) {
        tool.set(StorageContent.TOOL_BATTERY.get(), ItemContainerContents.EMPTY);
        tool.set(GTDataComponents.ENERGY_CONTENT, new SimpleEnergyContent(0, 0));
    }

    /** Wears the installed battery for {@code eu} drawn while the tool held {@code before}. */
    public static void drawn(ItemStack tool, long eu, long before, @Nullable LivingEntity user) {
        ItemStack battery = battery(tool);
        if (battery.isEmpty()) return;
        ElectricItem cell = cell(battery);
        SimpleEnergyContent content = tool.get(GTDataComponents.ENERGY_CONTENT);
        if (content.infinite() || !cell.chargeable()) return;
        double weighted = eu * StorageTuning.stress((double) before / content.maxCharge());
        if (user != null) {
            weighted *= StorageTuning.heatWear(Climate.ambient(user.level(), user.blockPosition()));
        }
        long nominal = Cells.nominal(battery, battery.get(GTDataComponents.ENERGY_CONTENT).maxCharge(),
                cell.getTier(), true);
        battery.set(StorageContent.WEAR.get(), Cells.wear(battery).plus(
                Wear.added(weighted, StorageTuning.wearRate(battery), nominal, StorageTuning.LIFE.get())));
        long max = Cells.dead(battery) ? 0 : cell.getMaxCharge();
        tool.set(StorageContent.TOOL_BATTERY.get(), ItemContainerContents.fromItems(List.of(battery)));
        tool.set(GTDataComponents.ENERGY_CONTENT,
                content.withMaxCharge(max).withCharge(Math.min(content.charge(), max)));
    }

    static void onStackedOn(ItemStackedOnOtherEvent event) {
        if (event.getClickAction() != ClickAction.SECONDARY) return;
        Slot slot = event.getSlot();
        Player player = event.getPlayer();
        ItemStack tool = slot.getItem().copy();
        if (!electricTool(tool) || !slot.allowModification(player)) return;
        ItemStack cursor = event.getCarriedSlotAccess().get();
        ItemStack out;
        if (cursor.isEmpty()) {
            out = remove(tool);
            if (out.isEmpty()) return;
        } else {
            if (!accepts(tool, cursor)) return;
            out = remove(tool);
            install(tool, cursor);
        }
        slot.setByPlayer(tool);
        event.getCarriedSlotAccess().set(out);
        event.setCanceled(true);
    }

    /**
     * {@code original} is a copy from before the breaking use, the battery itself has already been handed back: without
     * this GT moves its charge and capacity on to the power unit.
     */
    static void onDestroy(PlayerDestroyItemEvent event) {
        if (installed(event.getOriginal())) empty(event.getOriginal());
    }

    static void onGrindstone(GrindstoneEvent.OnPlaceItem event) {
        if (!event.getTopItem().isEmpty() && installed(event.getBottomItem())) event.setCanceled(true);
    }
}
