package com.norwood.wfcore.sensor;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.norwood.wfcore.WFCore;
import com.wf.wflib.probe.api.ProbeActions;
import com.wf.wflib.recon.api.GridNode;

/** Passes links on. More reach takes more power. */
public class RelayMastMachine extends NetworkStationMachine {

    /** Front to back, then up, then along the front's clockwise. */
    public static final String[][] SLICES = {
            { "B         B", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ",
                    "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           " },
            { "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ",
                    "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           " },
            { "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ",
                    "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           " },
            { "   BBBBB   ", "   GAAAG   ", "   GAASG   ", "   GAAAG   ", "           ", "           ", "           ", "           ", "           ", "           ",
                    "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           " },
            { "   BBBBB   ", "   KaaaK   ", "   KaaaK   ", "   AAAAA   ", "           ", "           ", "           ", "           ", "           ", "           ",
                    "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           " },
            { "   BBBBB   ", "   KaaaK   ", "   KaaaK   ", "   AAAAA   ", "     F     ", "     F     ", "     F     ", "     F     ", "     F     ", "     F     ",
                    "     F     ", "     F     ", "     F     ", "     F     ", "     F     ", "     F     ", "     F     ", "     F     ", "     F     " },
            { "   BBBBB   ", "   GKKKG   ", "   GKKKG   ", "   GAAAG   ", "           ", "           ", "           ", "           ", "           ", "           ",
                    "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           " },
            { "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ",
                    "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           " },
            { "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ",
                    "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           " },
            { "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ",
                    "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           " },
            { "B         B", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ",
                    "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           ", "           " },
    };
    /** Place of the controller. */
    public static final int COLUMN = 6, LAYER = 2;

    /** Argument: blocks wanted. */
    public static final ResourceLocation TUNE = WFCore.id("relay_mast/reach");
    public static final int STEP = 100;

    private static final double MAST = 20;
    private static final int START = 60;

    /** Blocks above the cheapest reach. */
    @SaveField
    @SyncToClient
    private int extra;

    public RelayMastMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    /** Both sides, mod construction. */
    public static void registerControls() {
        ProbeActions.registerBlock(TUNE, (player, level, pos, state, reach) -> {
            if (!(level.getBlockEntity(pos) instanceof RelayMastMachine mast) || !mast.mayTune(player, level)) {
                return false;
            }
            mast.tune(reach);
            return true;
        });
    }

    /** Probe actions fire no interaction event. */
    private boolean mayTune(ServerPlayer player, ServerLevel level) {
        return isFormed() && !player.isSpectator() && level.mayInteract(player, getBlockPos()) &&
                !CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, getBlockPos(),
                        new BlockHitResult(Vec3.atCenterOf(getBlockPos()), getFrontFacing(), getBlockPos(), false)).isCanceled();
    }

    void tune(int reach) {
        extra = Mth.clamp(reach, shortest(), longest()) - shortest();
        syncDataHolder.markClientSyncFieldDirty("extra");
        setChanged();
    }

    public static int shortest() {
        return SensorConfig.RELAY_RANGE.get();
    }

    public static int longest() {
        return Math.max(shortest(), SensorConfig.RELAY_LONGEST.get());
    }

    /** EU a tick at a reach of {@code blocks}. */
    public static long draw(double blocks) {
        return (long) Math.ceil(SensorConfig.RELAY_DRAW.get() * Math.pow(blocks / shortest(), SensorConfig.RELAY_GROWTH.get()) - 0.01);
    }

    @Override
    public String kind() {
        return "relay";
    }

    @Override
    public double getRange() {
        return Math.min(longest(), shortest() + extra);
    }

    @Override
    public long getDraw() {
        return draw(getRange());
    }

    @Override
    public int getStartTicks() {
        return START;
    }

    @Override
    protected double linkRange() {
        return getRange();
    }

    @Override
    protected double linkMast() {
        return MAST;
    }

    /** Its way to the hub, and what comes in through it. */
    @Override
    protected boolean shows(GridNode self, GridNode other) {
        return other.id() == self.uplink() || other.uplink() == self.id();
    }
}
