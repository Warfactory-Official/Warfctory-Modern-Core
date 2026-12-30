package com.norwood.wfcore.reactor.pile;

import com.gregtechceu.gtceu.api.multiblock.MultiPredicate;
import com.gregtechceu.gtceu.api.multiblock.OriginOffset;
import com.gregtechceu.gtceu.api.multiblock.error.PatternStringError;
import com.gregtechceu.gtceu.api.multiblock.pattern.IBlockPattern;
import com.gregtechceu.gtceu.api.multiblock.pattern.PatternState;
import com.gregtechceu.gtceu.api.multiblock.util.BlockInfo;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import it.unimi.dsi.fastutil.chars.Char2ObjectMap;
import it.unimi.dsi.fastutil.chars.Char2ObjectMaps;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Pattern of one machine, cut to the pile it stands in. */
final class PilePattern implements IBlockPattern {

    private final OriginOffset offset = new OriginOffset();
    @Nullable
    private PileShape shape;
    @Nullable
    private IBlockPattern cut;

    /** The pile last checked, null = none. */
    @Nullable
    PileShape shape() {
        return shape;
    }

    @Override
    public void checkPatternFastAt(Level level, PatternState state, BlockPos controller, Direction front, Direction up, boolean flips) {
        List<BlockPos> seen = new ArrayList<>();
        PileShape.Refusal[] refused = new PileShape.Refusal[1];
        PileShape found = PileShape.find(level, controller, front, seen::add, reason -> refused[0] = reason);
        if (found == null) {
            shape = null;
            state.getCache().clear();
            state.resetContext(true).updateLevel(level);
            BlockPos at = refused[0].at();
            state.setError(PatternStringError.translatable("wfcore.reactor.pile.refused." + refused[0].key(), PileShape.LEAST, PileShape.MOST,
                    at == null ? "" : at.toShortString()));
            state.setState(PatternState.CheckState.INVALID_UNCACHED);
        } else {
            if (!found.equals(shape)) {
                shape = found;
                cut = PileContent.pattern(found);
                state.getCache().clear();
            }
            cut.checkPatternFastAt(level, state, controller, front, up, false);
        }
        if (state.getState().isValid()) return;
        // a change in any wall may be what mends it
        for (BlockPos pos : seen) {
            state.getCache().putIfAbsent(pos.asLong(), new BlockInfo(level.getBlockState(pos), level.getBlockEntity(pos)));
        }
    }

    @Override
    public boolean checkPatternAt(Level level, PatternState state, BlockPos controller, Direction front, Direction up, boolean flipped) {
        checkPatternFastAt(level, state, controller, front, up, false);
        return state.getState().isValid();
    }

    @Override
    public Char2ObjectMap<MultiPredicate> getPredicates() {
        return cut == null ? Char2ObjectMaps.emptyMap() : cut.getPredicates();
    }

    @Override
    public OriginOffset getOffset() {
        return offset;
    }
}
