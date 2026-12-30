package com.norwood.wfcore.power.rtg;

import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.multiblock.MultiPredicate;
import com.gregtechceu.gtceu.api.multiblock.PredicateContext;
import com.gregtechceu.gtceu.api.multiblock.pattern.IBlockPattern;
import com.gregtechceu.gtceu.api.multiblock.predicates.BasePredicate;
import com.gregtechceu.gtceu.api.multiblock.predicates.TestType;
import com.gregtechceu.gtceu.api.multiblock.util.BlockInfo;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;

import it.unimi.dsi.fastutil.chars.Char2ObjectMap;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Widens a pattern: wherever it takes energy input hatches it also takes one RTG hatch, which then also satisfies a
 * required energy hatch.
 */
public final class RtgPatterns {

    private RtgPatterns() {}

    public static synchronized void widen(IBlockPattern pattern) {
        BasePredicate rtg = com.gregtechceu.gtceu.api.multiblock.Predicates.abilities(RtgContent.RTG_ENERGY)
                .predicates().get(0).withSettings(settings -> settings.withMaxCount(1));
        for (Char2ObjectMap.Entry<MultiPredicate> entry : pattern.getPredicates().char2ObjectEntrySet()) {
            entry.setValue(widen(entry.getValue(), rtg));
        }
    }

    private static MultiPredicate widen(MultiPredicate node, BasePredicate rtg) {
        boolean changed = false;
        List<BasePredicate> predicates = new ArrayList<>(node.predicates().size() + 1);
        boolean energy = false;
        for (BasePredicate predicate : node.predicates()) {
            if (predicate instanceof Energy) return node;
            if (takesEnergy(predicate)) {
                predicates.add(new Energy(predicate, rtg));
                energy = true;
            } else {
                predicates.add(predicate);
            }
        }
        if (energy) {
            predicates.add(rtg);
            changed = true;
        }
        List<MultiPredicate> children = new ArrayList<>(node.children().size());
        for (MultiPredicate child : node.children()) {
            MultiPredicate next = widen(child, rtg);
            changed |= next != child;
            children.add(next);
        }
        return changed ? node.withContents(children, predicates) : node;
    }

    private static boolean takesEnergy(BasePredicate predicate) {
        List<BlockInfo> candidates = predicate.getCandidates();
        if (candidates.isEmpty()) return false;
        Collection<Block> hatches = PartAbility.INPUT_ENERGY.getAllBlocks();
        for (BlockInfo candidate : candidates) {
            if (!hatches.contains(candidate.getBlockState().getBlock())) return false;
        }
        return true;
    }

    /** An energy hatch requirement an RTG hatch also meets. */
    private static final class Energy extends BasePredicate {

        private final BasePredicate energy, rtg;

        Energy(BasePredicate energy, BasePredicate rtg) {
            this.energy = energy;
            this.rtg = rtg;
            setSettings(energy.getSettings().copy());
            energy.getAdditionalTooltips().forEach(this::addTooltips);
        }

        @Override
        public boolean testGlobalMin(PredicateContext context) {
            return context.getGlobalCount(rtg) > 0 || TestType.GLOBAL_MIN.testWithError(this, context);
        }

        @Override
        public boolean test(PredicateContext context) {
            return energy.test(context);
        }

        @Override
        public void onError(PredicateContext context) {
            energy.onError(context);
        }

        @Override
        public List<Component> getRecipeViewerTooltips(MultiPredicate parent) {
            return energy.getRecipeViewerTooltips(parent);
        }

        @Override
        public List<BlockInfo> getCandidates() {
            return energy.getCandidates();
        }

        @Override
        public String getTypeName() {
            return energy.getTypeName();
        }

        @Override
        public BasePredicate copy() {
            Energy copy = new Energy(energy, rtg);
            copyTo(copy);
            return copy;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Energy that && energy.equals(that.energy);
        }

        @Override
        public int hashCode() {
            return energy.hashCode();
        }
    }
}
