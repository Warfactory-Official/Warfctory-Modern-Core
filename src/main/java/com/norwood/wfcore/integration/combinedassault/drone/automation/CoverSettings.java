package com.norwood.wfcore.integration.combinedassault.drone.automation;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Rotation;

import org.jetbrains.annotations.Nullable;

import com.gregtechceu.gtceu.api.capability.ICoverable;
import com.gregtechceu.gtceu.api.capability.IControllable;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.cover.CoverBehavior;
import com.gregtechceu.gtceu.api.cover.CoverDefinition;
import com.gregtechceu.gtceu.api.item.IComponentItem;
import com.gregtechceu.gtceu.common.cover.ConveyorCover;
import com.gregtechceu.gtceu.common.cover.FluidFilterCover;
import com.gregtechceu.gtceu.common.cover.FluidRegulatorCover;
import com.gregtechceu.gtceu.common.cover.ItemFilterCover;
import com.gregtechceu.gtceu.common.cover.MachineControllerCover;
import com.gregtechceu.gtceu.common.cover.PumpCover;
import com.gregtechceu.gtceu.common.cover.RobotArmCover;
import com.gregtechceu.gtceu.common.cover.data.BucketMode;
import com.gregtechceu.gtceu.common.cover.data.ControllerMode;
import com.gregtechceu.gtceu.common.cover.data.DistributionMode;
import com.gregtechceu.gtceu.common.cover.data.FilterMode;
import com.gregtechceu.gtceu.common.cover.data.ManualIOMode;
import com.gregtechceu.gtceu.common.cover.data.TransferMode;
import com.gregtechceu.gtceu.common.cover.data.VoidingMode;
import com.gregtechceu.gtceu.common.cover.detector.AdvancedEnergyDetectorCover;
import com.gregtechceu.gtceu.common.cover.detector.AdvancedFluidDetectorCover;
import com.gregtechceu.gtceu.common.cover.detector.AdvancedItemDetectorCover;
import com.gregtechceu.gtceu.common.cover.detector.DetectorCover;
import com.gregtechceu.gtceu.common.cover.ender.AbstractEnderLinkCover;
import com.gregtechceu.gtceu.common.cover.voiding.AdvancedFluidVoidingCover;
import com.gregtechceu.gtceu.common.cover.voiding.AdvancedItemVoidingCover;
import com.gregtechceu.gtceu.common.item.behavior.CoverPlaceBehavior;
import com.wf.wflib.build.api.BlueprintFormat.BlueprintException;

/** A cover by its item: what that item places is the only cover it can become. */
record CoverSettings(Item item, CoverDefinition definition, Map<String, Long> values, @Nullable FilterSettings filter) {

    private static final IO[] WAYS = {IO.IN, IO.OUT};

    private static final List<Option<?>> OPTIONS = List.of(
            new Option<>("rate", ConveyorCover.class, ConveyorCover::getTransferRate, 0, Integer.MAX_VALUE, (c, v) -> c.setTransferRate((int) v)),
            Option.choice("io", ConveyorCover.class, WAYS, ConveyorCover::getIo, ConveyorCover::setIo),
            Option.choice("spread", ConveyorCover.class, DistributionMode.values(), ConveyorCover::getDistributionMode, ConveyorCover::setDistributionMode),
            Option.choice("manual", ConveyorCover.class, ManualIOMode.values(), ConveyorCover::getManualIOMode, ConveyorCover::setManualIOMode),
            Option.choice("mode", RobotArmCover.class, TransferMode.values(), RobotArmCover::getTransferMode, RobotArmCover::setTransferMode),
            new Option<>("limit", RobotArmCover.class, RobotArmCover::getGlobalTransferLimit, 0, Integer.MAX_VALUE, (c, v) -> c.setGlobalTransferLimit((int) v)),
            Option.choice("voiding", AdvancedItemVoidingCover.class, VoidingMode.values(), AdvancedItemVoidingCover::getVoidingMode, AdvancedItemVoidingCover::setVoidingMode),
            new Option<>("limit", AdvancedItemVoidingCover.class, AdvancedItemVoidingCover::getGlobalVoidingLimit, 0, Integer.MAX_VALUE, (c, v) -> c.setGlobalVoidingLimit((int) v)),
            new Option<>("rate", PumpCover.class, PumpCover::getTransferRate, 0, Integer.MAX_VALUE, (c, v) -> c.setTransferRate((int) v)),
            Option.choice("io", PumpCover.class, WAYS, PumpCover::getIo, PumpCover::setIo),
            Option.choice("bucket", PumpCover.class, BucketMode.values(), PumpCover::getBucketMode, PumpCover::setBucketMode),
            Option.choice("manual", PumpCover.class, ManualIOMode.values(), PumpCover::getManualIOMode, PumpCover::setManualIOMode),
            // Private setters, both in finish()
            Option.choice("mode", FluidRegulatorCover.class, TransferMode.values(), FluidRegulatorCover::getTransferMode, (c, v) -> {}),
            Option.choice("unit", FluidRegulatorCover.class, BucketMode.values(), FluidRegulatorCover::getTransferBucketMode, FluidRegulatorCover::setTransferBucketMode),
            new Option<>("limit", FluidRegulatorCover.class, FluidRegulatorCover::getGlobalTransferLimit, 0, Integer.MAX_VALUE, (c, v) -> c.setGlobalTransferLimit((int) v)),
            Option.choice("voiding", AdvancedFluidVoidingCover.class, VoidingMode.values(), AdvancedFluidVoidingCover::getVoidingMode, AdvancedFluidVoidingCover::setVoidingMode),
            new Option<>("limit", AdvancedFluidVoidingCover.class, AdvancedFluidVoidingCover::getGlobalTransferSizeMillibuckets, 0, Integer.MAX_VALUE,
                    (c, v) -> c.setGlobalTransferSizeMillibuckets((int) v)),
            Option.choice("filtering", ItemFilterCover.class, FilterMode.values(), ItemFilterCover::getFilterMode, ItemFilterCover::setFilterMode),
            Option.choice("manual", ItemFilterCover.class, ManualIOMode.values(), ItemFilterCover::getAllowFlow, ItemFilterCover::setAllowFlow),
            Option.choice("filtering", FluidFilterCover.class, FilterMode.values(), FluidFilterCover::getFilterMode, FluidFilterCover::setFilterMode),
            Option.choice("manual", FluidFilterCover.class, ManualIOMode.values(), FluidFilterCover::getAllowFlow, FluidFilterCover::setAllowFlow),
            Option.flag("inverted", DetectorCover.class, DetectorCover::isInverted, DetectorCover::setInverted),
            Option.flag("percent", AdvancedEnergyDetectorCover.class, AdvancedEnergyDetectorCover::isUsePercent, AdvancedEnergyDetectorCover::setUsePercent),
            new Option<>("max", AdvancedEnergyDetectorCover.class, AdvancedEnergyDetectorCover::getMaxValue, 0, Long.MAX_VALUE, AdvancedEnergyDetectorCover::setMaxValue),
            new Option<>("min", AdvancedEnergyDetectorCover.class, AdvancedEnergyDetectorCover::getMinValue, 0, Long.MAX_VALUE, AdvancedEnergyDetectorCover::setMinValue),
            new Option<>("max", AdvancedItemDetectorCover.class, AdvancedItemDetectorCover::getMaxValue, 0, Integer.MAX_VALUE, (c, v) -> c.setMaxValue((int) v)),
            new Option<>("min", AdvancedItemDetectorCover.class, AdvancedItemDetectorCover::getMinValue, 0, Integer.MAX_VALUE, (c, v) -> c.setMinValue((int) v)),
            Option.flag("latched", AdvancedItemDetectorCover.class, AdvancedItemDetectorCover::isLatched, AdvancedItemDetectorCover::setLatched),
            new Option<>("max", AdvancedFluidDetectorCover.class, AdvancedFluidDetectorCover::getMaxValue, 0, Integer.MAX_VALUE, (c, v) -> c.setMaxValue((int) v)),
            new Option<>("min", AdvancedFluidDetectorCover.class, AdvancedFluidDetectorCover::getMinValue, 0, Integer.MAX_VALUE, (c, v) -> c.setMinValue((int) v)),
            Option.flag("latched", AdvancedFluidDetectorCover.class, AdvancedFluidDetectorCover::isLatched, AdvancedFluidDetectorCover::setLatched),
            Option.flag("inverted", MachineControllerCover.class, MachineControllerCover::isInverted, MachineControllerCover::setInverted),
            new Option<>("redstone", MachineControllerCover.class, MachineControllerCover::getMinRedstoneStrength, 0, 15, (c, v) -> c.setMinRedstoneStrength((int) v)),
            Option.flag("powerfail", MachineControllerCover.class, MachineControllerCover::preventPowerFail, (c, v) -> {}),
            new Option<>("part", MachineControllerCover.class, c -> c.getControllerMode() == null ? -1 : c.getControllerMode().ordinal(), -1,
                    ControllerMode.values().length - 1, (c, v) -> c.setControllerMode(v < 0 ? null : ControllerMode.values()[(int) v])),
            Option.flag("on", IControllable.class, IControllable::isWorkingEnabled, IControllable::setWorkingEnabled));

    static Item item(CompoundTag tag) throws BlueprintException {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("item"));
        return (id == null ? java.util.Optional.<Item>empty() : BuiltInRegistries.ITEM.getOptional(id))
                .orElseThrow(() -> new BlueprintException("this server lacks " + tag.getString("item")));
    }

    @Nullable
    private static CoverDefinition definition(Item item) {
        if (item instanceof IComponentItem made) {
            for (var component : made.getComponents()) {
                if (component instanceof CoverPlaceBehavior place) {
                    return place.coverDefinition().value();
                }
            }
        }
        return null;
    }

    /** Null: nothing this can put back, a facade. */
    @Nullable
    static CompoundTag read(CoverBehavior cover) {
        ItemStack item = cover.getAttachItem();
        if (definition(item.getItem()) != cover.coverDefinition) {
            return null;
        }
        CompoundTag tag = new CompoundTag();
        tag.putString("item", BuiltInRegistries.ITEM.getKey(item.getItem()).toString());
        Option.read(OPTIONS, cover, tag);
        // Its channel is not copied, and the default one is everybody's.
        if (cover instanceof AbstractEnderLinkCover<?>) {
            tag.putLong("on", 0);
        }
        ItemStack filter = filter(cover);
        if (!filter.isEmpty()) {
            tag.put("filter", FilterSettings.read(filter));
        }
        return tag;
    }

    private static ItemStack filter(CoverBehavior cover) {
        return switch (cover) {
            case ItemFilterCover self -> self.getAttachItem();
            case FluidFilterCover self -> self.getAttachItem();
            case ConveyorCover conveyor -> conveyor.getFilterHandler().getFilterItem();
            case AdvancedItemDetectorCover detector -> detector.getFilterHandler().getFilterItem();
            case AdvancedFluidDetectorCover detector -> detector.getFilterHandler().getFilterItem();
            case PumpCover pump -> pump.getAdditionalDrops().stream().filter(drop -> FilterSettings.is(drop.getItem())).findFirst().orElse(ItemStack.EMPTY);
            default -> ItemStack.EMPTY;
        };
    }

    static CoverSettings parse(CompoundTag tag) throws BlueprintException {
        Item item = item(tag);
        CoverDefinition definition = definition(item);
        FilterSettings filter = tag.contains("filter") ? FilterSettings.parse(tag.getCompound("filter")) : null;
        if (definition == null || filter != null && FilterSettings.is(item) && filter.item() != item) {
            throw new BlueprintException("blueprint has a bad cover: " + item);
        }
        return new CoverSettings(item, definition, Option.parse(OPTIONS, tag), filter);
    }

    CoverSettings turned(Rotation turn) {
        Long part = values.get("part");
        if (part == null || part < 0 || ControllerMode.values()[part.intValue()].side == null) {
            return this;
        }
        Direction side = turn.rotate(ControllerMode.values()[part.intValue()].side);
        Map<String, Long> out = new java.util.LinkedHashMap<>(values);
        for (ControllerMode mode : ControllerMode.values()) {
            if (mode.side == side) {
                out.put("part", (long) mode.ordinal());
            }
        }
        return new CoverSettings(item, definition, out, filter);
    }

    List<Item> cost() {
        if (filter == null) {
            return List.of(item);
        }
        List<Item> out = filter.cost();
        if (filter.item() != item) {
            out.addFirst(item);
        }
        return out;
    }

    /** False: {@code take} refused {@link #cost}. A cover already there is set but gets no filter: nobody paid for one. */
    boolean fit(ICoverable holder, Direction side, Predicate<List<Item>> take) {
        CoverBehavior there = holder.getCoverAtSide(side);
        boolean fresh = there == null;
        if (fresh) {
            if (!holder.canPlaceCoverOnSide(definition, side) || !definition.createCoverBehavior(holder, side).canAttach()) {
                return true;
            }
            if (!take.test(cost())) {
                return false;
            }
            holder.placeCoverOnSide(side, filter != null && filter.item() == item ? filter.stack() : new ItemStack(item), definition, null);
            there = holder.getCoverAtSide(side);
        }
        if (there != null && there.coverDefinition == definition) {
            if (fresh && filter != null) {
                put(there, filter.stack());
            }
            Option.write(OPTIONS, there, values);
            finish(there);
        }
        return true;
    }

    private void put(CoverBehavior cover, ItemStack stack) {
        switch (cover) {
            case ConveyorCover conveyor when conveyor.getFilterHandler().canInsertFilterItem(stack) -> conveyor.getFilterHandler().setFilterItem(stack);
            case AdvancedItemDetectorCover detector when detector.getFilterHandler().canInsertFilterItem(stack) -> detector.getFilterHandler().setFilterItem(stack);
            case AdvancedFluidDetectorCover detector when detector.getFilterHandler().canInsertFilterItem(stack) -> detector.getFilterHandler().setFilterItem(stack);
            // No way to its filter but its own reader, which wants every value.
            case PumpCover pump when com.gregtechceu.gtceu.api.cover.filter.Filters.isValidFilter(net.neoforged.neoforge.fluids.FluidStack.class, stack.getItem()) ->
                    pump.pasteConfig(null, everything(pump, stack));
            default -> {}
        }
    }

    private void finish(CoverBehavior cover) {
        if (cover instanceof MachineControllerCover controller) {
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("inverted", controller.isInverted());
            tag.putInt("redstoneLvl", controller.getMinRedstoneStrength());
            tag.putBoolean("preventPowerfail", values.getOrDefault("powerfail", 0L) == 1);
            controller.pasteConfig(null, tag);
        } else if (cover instanceof FluidRegulatorCover regulator && values.containsKey("mode") &&
                regulator.getTransferMode().ordinal() != values.get("mode")) {
            regulator.pasteConfig(null, everything(regulator, filter(regulator)));
        }
    }

    private CompoundTag everything(PumpCover pump, ItemStack filter) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("transferRate", pump.getTransferRate());
        tag.putInt("io", pump.getIo().ordinal());
        tag.putInt("manualIO", pump.getManualIOMode().ordinal());
        tag.putInt("bucketMode", pump.getBucketMode().ordinal());
        if (!filter.isEmpty()) {
            tag.put("filter", filter.save(pump.coverHolder.getLevel().registryAccess()));
        }
        if (pump instanceof FluidRegulatorCover regulator) {
            tag.putInt("transferMode", values.getOrDefault("mode", 0L).intValue());
            tag.putInt("transferLimit", regulator.getGlobalTransferLimit());
            tag.putInt("transferBucket", regulator.getTransferBucketMode().ordinal());
        }
        return tag;
    }
}
