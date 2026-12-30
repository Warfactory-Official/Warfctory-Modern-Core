package com.norwood.wfcore.reactor.pwr;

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

/** Pattern of one machine, cut to the vessel that stands round its core. */
// TODO one class with RbmkPattern
final class PwrPattern implements IBlockPattern {

    private final OriginOffset offset = new OriginOffset();
    @Nullable
    private PwrShape shape;
    @Nullable
    private IBlockPattern cut;

    /** The vessel last checked, null = none. */
    @Nullable
    PwrShape shape() {
        return shape;
    }

    @Override
    public void checkPatternFastAt(Level level, PatternState state, BlockPos controller, Direction front, Direction up, boolean flips) {
        List<BlockPos> seen = new ArrayList<>();
        String[] refused = new String[1];
        PwrShape found = PwrShape.find(level, controller, front, seen::add, reason -> refused[0] = reason);
        if (found == null) {
            shape = null;
            state.getCache().clear();
            state.resetContext(true).updateLevel(level);
            state.setError(PatternStringError.translatable("wfcore.reactor.pwr.refused." + refused[0], PwrShape.LEAST, PwrShape.MOST));
            state.setState(PatternState.CheckState.INVALID_UNCACHED);
        } else {
            if (!found.equals(shape)) {
                shape = found;
                cut = PwrContent.pattern(found);
                state.getCache().clear();
            }
            cut.checkPatternFastAt(level, state, controller, front, up, false);
        }
        if (state.getState().isValid()) return;
        // a change anywhere in the core may be what mends it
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
