package com.norwood.wfcore.integration.combinedassault.rail;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.value.sync.PanelSyncManager;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.multiblock.pattern.BasicSliceStrategy;
import com.gregtechceu.gtceu.api.multiblock.pattern.PatternState;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.utils.ExtendedUseOnContext;
import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.wf.combinedassault.rail.station.Lifting;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.AABB;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/** Gantry over the track and the pad beside it, a post every {@link Lifting#BAY} blocks; the hook is {@link Lifting}. */
public class RailCraneMachine extends RailStationMachine implements Lifting.Machine {

    static final int MOST_BAYS = 4;
    private static final int BAY = Lifting.BAY, MIDDLE = BAY / 2, LAST = 14;
    /** Slices of the pattern that further bays repeat: post, bay. */
    private static final int REPEATED = BAY;
    /** Share of the full speed on the hand chain. */
    private static final float BY_HAND = 0.25F;

    static final String[][] SLICES = slices(1);

    @SaveField
    private final Lifting lifting = new Lifting();

    public RailCraneMachine(BlockEntityCreationInfo info) {
        super(info, SLICES, "AGP", IO.NONE);
    }

    /** '#': air, tells a post along the runway from the last one; a beam there would stop the rope. No hatch in it: a failed match keeps its counts. */
    static String[][] slices(int bays) {
        String[][] slices = new String[bays * BAY + 1][];
        for (int z = 0; z < slices.length; z++) {
            int off = z % BAY, near = Math.min(off, BAY - off);
            boolean end = z == 0 || z == bays * BAY, post = off == 0;
            char[][] rows = new char[12][LAST + 1];
            for (char[] row : rows) {
                Arrays.fill(row, ' ');
            }
            if (post) {
                Arrays.fill(rows[9], end ? 'T' : '#');
            } else {
                rows[4][0] = 'F';
            }
            for (int side = 0; side <= LAST; side += LAST) {
                int in = side == 0 ? 1 : -1;
                for (int y = 0; y < 8; y++) {
                    if (post || y == 7 && near <= 2 || y == 6 && near == 1) {
                        rows[y][side] = y > 0 ? 'F' : end ? 'S' : 'T';
                    }
                }
                rows[8][side] = rows[9][side] = 'T';
                if (end) {
                    rows[7][side + in] = rows[8][side + in] = rows[8][side + 2 * in] = 'F';
                }
            }
            if (z == 0) {
                rows[1][LAST] = 'C';
            }
            if (z == MIDDLE - 1 || z == MIDDLE + 1) {
                Arrays.fill(rows[10], 'A');
                rows[11][6] = rows[11][7] = 'G';
            } else if (z == MIDDLE) {
                rows[10][0] = rows[10][LAST] = rows[11][6] = rows[11][7] = 'G';
                rows[10][6] = 'P';
            }
            slices[z] = Arrays.stream(rows).map(String::new).toArray(String[]::new);
        }
        return slices;
    }

    /** Repeated slices count as absent in {@link #slices(int) slices(2)} by default: previews show the shortest crane. */
    static boolean repeated(int slice) {
        return slice >= REPEATED && slice < REPEATED + BAY;
    }

    static final class Bays extends BasicSliceStrategy {

        Bays() {
            multiSlice(0, MOST_BAYS - 1, REPEATED, REPEATED + BAY);
        }

        @Override
        protected int checkRepeatSlice(PatternState state, int index, int offset, boolean flip) {
            if (!repeated(index)) {
                return super.checkRepeatSlice(state, index, offset, flip);
            }
            state.getContext().pushSlice();
            if (!checkSlice(state, index, offset, flip)) {
                return -1;
            }
            state.getContext().clearErrors();
            return 1;
        }
    }

    @Override
    public Lifting lifting() {
        return lifting;
    }

    @Override
    protected int track() {
        return 4;
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        if (!isRemote() && isFormed()) {
            int bays = 1;
            while (bays < MOST_BAYS && getLevel().isEmptyBlock(cell(LAST / 2, 9, bays * BAY))) {
                bays++;
            }
            lifting.bays(bays);
        }
    }

    @Override
    protected void work(int tier) {
        powered = tier >= GTValues.MV && stored(GTValues.MV, 1);
        lifting.tick((ServerLevel) getLevel(), middle(), lift(), powered ? 1 : BY_HAND);
        if (lifting.moving()) {
            if (powered) {
                spend(GTValues.MV, 1);
            }
            setChanged();
        }
    }

    /** Also on unload: what hangs is found again, unless it fell out of reach. */
    @Override
    protected void stop() {
        lifting.unload();
    }

    @Override
    public void onUnload() {
        super.onUnload();
        lifting.unload();
    }

    @Override
    public void onMachineDestroyed() {
        super.onMachineDestroyed();
        lifting.drop(getLevel());
    }

    @Override
    public InteractionResult onUse(ExtendedUseOnContext context) {
        if (isFormed() && !context.getPlayer().isShiftKeyDown() && context.getItemInHand().isEmpty()) {
            if (isRemote()) {
                Lifting.steer.accept(this);
            }
            return InteractionResult.sidedSuccess(isRemote());
        }
        return super.onUse(context);
    }

    @Override
    public AABB getRenderBounds() {
        return new AABB(cell(0, 0, 0)).minmax(new AABB(cell(LAST, 13, lifting.bays() * BAY))).inflate(1);
    }

    @Override
    protected boolean takeChanged() {
        boolean changed = lifting.takeChanged();
        if (changed) {
            setChanged();
        }
        return changed;
    }

    @Override
    protected CompoundTag show() {
        return lifting.save(getLevel().registryAccess());
    }

    @Override
    protected void show(CompoundTag tag) {
        lifting.load(tag, getLevel().registryAccess());
    }

    @Override
    protected void tickModel() {
        lifting.tickClient(getLevel(), middle(), lift());
    }

    @Override
    protected void lines(List<IWidget> widgets, String key, BooleanSupplier formed, PanelSyncManager syncManager) {
        widgets.add(WFMuiWidgets.conditionalLine(formed, () -> Component.translatable(key + "runway", lifting.bays() * BAY + 1)));
        widgets.add(WFMuiWidgets.conditionalLine(formed, () -> Component.translatable(key + "load",
                String.format("%.1f", lifting.mass() / 1000), (int) (Lifting.CAPACITY / 1000))));
        widgets.add(WFMuiWidgets.conditionalLine(formed, () -> Component.translatable("ui.combinedassault.crane.mode." + lifting.mode().name().toLowerCase(Locale.ROOT))));
        widgets.add(WFMuiWidgets.conditionalLine(() -> formed.getAsBoolean() && lifting.mode() != Lifting.Mode.HAND,
                () -> Component.translatable("rail.combinedassault.crane.report." + lifting.report().name().toLowerCase(Locale.ROOT))));
        widgets.add(WFMuiWidgets.conditionalLine(formed, () -> Component.translatable(key + "controls")));
    }
}
