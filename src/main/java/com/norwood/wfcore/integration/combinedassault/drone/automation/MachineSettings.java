package com.norwood.wfcore.integration.combinedassault.drone.automation;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.jetbrains.annotations.Nullable;

import com.gregtechceu.gtceu.api.blockentity.IPaintable;
import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.api.capability.IControllable;
import com.gregtechceu.gtceu.api.capability.ICoverable;
import com.gregtechceu.gtceu.api.cover.CoverBehavior;
import com.gregtechceu.gtceu.api.cover.filter.Filters;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IMufflableMachine;
import com.gregtechceu.gtceu.api.machine.feature.IOverclockMachine;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.machine.feature.IVoidable;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IDistinctPart;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.steam.SteamWorkableMachine;
import com.gregtechceu.gtceu.common.machine.electric.ConverterMachine;
import com.gregtechceu.gtceu.common.machine.electric.TransformerMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ParallelHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.storage.QuantumChestMachine;
import com.gregtechceu.gtceu.common.machine.trait.AutoOutputTrait;
import com.gregtechceu.gtceu.common.machine.trait.ProgrammableCircuitSlotTrait;
import com.gregtechceu.gtceu.utils.GTUtil;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.wf.wflib.build.api.BlueprintFormat.BlueprintException;

/** What a GregTech machine or pipe is set to. Everything {@link #parse} lets through is safe to {@link #apply}. */
record MachineSettings(Map<String, Long> values, Map<Direction, CoverSettings> covers, LockSettings lock,
                       @Nullable FilterSettings filter) {

    static final String OPEN = "open";
    static final String SHUT = "shut";
    static final String UP = "up";
    private static final List<String> SIDES = List.of("itemSide", "fluidSide", "vent");
    private static final List<String> MASKS = List.of(OPEN, SHUT);
    /** Root, covers, side, filter, match; each composite adds a list and a part. */
    private static final int DEPTH = 5 + 2 * FilterSettings.NESTING;

    private static final List<Option<?>> OPTIONS = List.of(
            new Option<>("itemSide", AutoOutputTrait.class, t -> side(t.getItemOutputDirection()), -1, 5, (t, v) -> {
                if (t.supportsAutoOutputItems()) t.setItemOutputDirection(side(v));
            }),
            new Option<>("fluidSide", AutoOutputTrait.class, t -> side(t.getFluidOutputDirection()), -1, 5, (t, v) -> {
                if (t.supportsAutoOutputFluids()) t.setFluidOutputDirection(side(v));
            }),
            Option.flag("itemAuto", AutoOutputTrait.class, AutoOutputTrait::isAutoOutputItems, (t, v) -> {
                if (t.supportsAutoOutputItems()) t.setAllowAutoOutputItems(v);
            }),
            Option.flag("fluidAuto", AutoOutputTrait.class, AutoOutputTrait::isAutoOutputFluids, (t, v) -> {
                if (t.supportsAutoOutputFluids()) t.setAllowAutoOutputFluids(v);
            }),
            Option.flag("itemBack", AutoOutputTrait.class, AutoOutputTrait::allowsItemInputFromOutputSide, AutoOutputTrait::setAllowItemInputFromOutputSide),
            Option.flag("fluidBack", AutoOutputTrait.class, AutoOutputTrait::allowsFluidInputFromOutputSide, AutoOutputTrait::setAllowFluidInputFromOutputSide),
            new Option<>("vent", SteamWorkableMachine.class, m -> side(m.getOutputFacing()), -1, 5, (m, v) -> {
                if (v >= 0) m.setOutputFacing(side(v));
            }),
            new Option<>("circuit", ProgrammableCircuitSlotTrait.class, ProgrammableCircuitSlotTrait::getCurrentCircuit, 0, 32, (t, v) -> {
                if (t.isEnabled()) t.setCurrentCircuit((int) v);
            }),
            new Option<>("recipes", IRecipeLogicMachine.class, IRecipeLogicMachine::getActiveRecipeType, 0, 255, (m, v) -> {
                if (v < m.getRecipeTypes().length) m.setActiveRecipeType((int) v);
            }),
            new Option<>("overclock", IOverclockMachine.class, IOverclockMachine::getOverclockTier, 0, 14, (m, v) -> m.setOverclockTier((int) v)),
            Option.choice("voiding", IVoidable.class, IVoidable.VoidingMode.values(), IVoidable::getVoidingMode, IVoidable::setVoidingMode),
            Option.flag("batch", WorkableElectricMultiblockMachine.class, WorkableElectricMultiblockMachine::isBatchEnabled, WorkableElectricMultiblockMachine::setBatchEnabled),
            Option.flag("distinct", IDistinctPart.class, IDistinctPart::isDistinct, IDistinctPart::setDistinct),
            new Option<>("parallel", ParallelHatchPartMachine.class, ParallelHatchPartMachine::getCurrentParallel, 1, 1 << 20, (m, v) -> m.setCurrentParallel((int) v)),
            Option.flag(UP, TransformerMachine.class, TransformerMachine::isTransformUp, TransformerMachine::setTransformUp),
            Option.flag("fe", ConverterMachine.class, ConverterMachine::isFeToEu, ConverterMachine::setFeToEu),
            Option.flag("trash", QuantumChestMachine.class, QuantumChestMachine::isVoiding, QuantumChestMachine::setVoiding),
            Option.flag("muffled", IMufflableMachine.class, IMufflableMachine::isMuffled, IMufflableMachine::setMuffled),
            new Option<>("paint", IPaintable.class, IPaintable::getPaintingColor, -1, 0xFFFFFF, (m, v) -> m.setPaintingColor((int) v)),
            Option.flag("on", IControllable.class, IControllable::isWorkingEnabled, IControllable::setWorkingEnabled),
            // connect()
            new Option<>(OPEN, PipeBlockEntity.class, PipeBlockEntity::getConnections, 0, 63, (p, v) -> {}),
            new Option<>(SHUT, PipeBlockEntity.class, PipeBlockEntity::getBlockedConnections, 0, 63, (p, v) -> {}));

    private static long side(@Nullable Direction side) {
        return side == null ? -1 : side.get3DDataValue();
    }

    @Nullable
    private static Direction side(long value) {
        return value < 0 ? null : Direction.from3DDataValue((int) value);
    }

    @Nullable
    private static ICoverable holder(BlockEntity block) {
        return block instanceof MetaMachine machine ? machine.getCoverContainer() :
                block instanceof PipeBlockEntity<?, ?> pipe ? pipe.getCoverContainer() : null;
    }

    /** Null: not GregTech's. */
    @Nullable
    static String read(BlockEntity block) {
        ICoverable holder = holder(block);
        if (holder == null) {
            return null;
        }
        CompoundTag tag = new CompoundTag();
        Option.read(OPTIONS, block, tag);
        LockSettings.read(block, tag);
        if (block instanceof ItemBusPartMachine bus && !bus.getFilterHandler().getFilterItem().isEmpty()) {
            tag.put("filter", FilterSettings.read(bus.getFilterHandler().getFilterItem()));
        }
        CompoundTag covers = new CompoundTag();
        for (Direction side : GTUtil.DIRECTIONS) {
            CoverBehavior cover = holder.getCoverAtSide(side);
            CompoundTag its = cover == null ? null : CoverSettings.read(cover);
            if (its != null) {
                covers.put(side.getName(), its);
            }
        }
        if (!covers.isEmpty()) {
            tag.put("covers", covers);
        }
        return tag.toString();
    }

    static MachineSettings parse(String text) throws BlueprintException {
        int depth = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            depth += c == '{' || c == '[' ? 1 : c == '}' || c == ']' ? -1 : 0;
            if (depth > DEPTH) {
                throw new BlueprintException("blueprint has damaged machine settings");
            }
        }
        try {
            CompoundTag tag = TagParser.parseTag(text);
            CompoundTag covers = tag.getCompound("covers");
            Map<Direction, CoverSettings> out = new EnumMap<>(Direction.class);
            for (Direction side : GTUtil.DIRECTIONS) {
                if (covers.contains(side.getName())) {
                    out.put(side, CoverSettings.parse(covers.getCompound(side.getName())));
                }
            }
            FilterSettings filter = tag.contains("filter") ? FilterSettings.parse(tag.getCompound("filter")) : null;
            if (filter != null && !Filters.isValidFilter(ItemStack.class, filter.item())) {
                throw new BlueprintException("blueprint has a bad filter");
            }
            return new MachineSettings(Option.parse(OPTIONS, tag), out, LockSettings.parse(tag), filter);
        } catch (CommandSyntaxException e) {
            throw new BlueprintException("blueprint has damaged machine settings");
        }
    }

    MachineSettings turned(Rotation turn) {
        if (turn == Rotation.NONE) {
            return this;
        }
        Map<String, Long> out = new java.util.LinkedHashMap<>(values);
        for (String key : SIDES) {
            out.computeIfPresent(key, (k, v) -> v < 0 ? v : side(turn.rotate(side(v))));
        }
        for (String key : MASKS) {
            out.computeIfPresent(key, (k, v) -> {
                long mask = 0;
                for (Direction side : GTUtil.DIRECTIONS) {
                    if ((v & 1L << side.ordinal()) != 0) {
                        mask |= 1L << turn.rotate(side).ordinal();
                    }
                }
                return mask;
            });
        }
        Map<Direction, CoverSettings> around = new EnumMap<>(Direction.class);
        covers.forEach((side, cover) -> around.put(turn.rotate(side), cover.turned(turn)));
        return new MachineSettings(out, around, lock, filter);
    }

    int open() {
        return values.getOrDefault(OPEN, 0L).intValue();
    }

    /** All but the connections. False: {@code take} refused what a cover or filter costs; to be tried again. */
    boolean apply(BlockEntity block, Predicate<List<Item>> take) {
        ICoverable holder = holder(block);
        if (holder == null) {
            return true;
        }
        for (var entry : covers.entrySet()) {
            if (!entry.getValue().fit(holder, entry.getKey(), take)) {
                return false;
            }
        }
        if (filter != null && block instanceof ItemBusPartMachine bus && bus.getFilterHandler().getFilterItem().isEmpty()) {
            if (!take.test(filter.cost())) {
                return false;
            }
            bus.getFilterHandler().setFilterItem(filter.stack());
        }
        Option.write(OPTIONS, block, values);
        lock.apply(block);
        block.setChanged();
        return true;
    }

    void connect(PipeBlockEntity<?, ?> pipe) {
        int open = open();
        int shut = values.getOrDefault(SHUT, 0L).intValue();
        for (Direction side : GTUtil.DIRECTIONS) {
            pipe.setConnection(side, (open & 1 << side.ordinal()) != 0, false);
            pipe.setBlocked(side, (shut & 1 << side.ordinal()) != 0);
        }
    }
}
