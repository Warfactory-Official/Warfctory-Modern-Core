package com.norwood.wfcore.sensor;

import java.util.UUID;

import net.minecraft.server.level.ServerLevel;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.wf.wflib.recon.api.GridNode;
import com.wf.wflib.recon.api.HubIndex;
import com.wf.wflib.recon.api.ReconConfig;
import com.wf.wflib.recon.api.ReconOwners;
import com.wf.wflib.recon.api.SourceIds;

import org.jetbrains.annotations.Nullable;

/** Where the links of a network lead. On claimed ground the claimant's, elsewhere its own. */
public class NetworkHubMachine extends NetworkStationMachine {

    /** Front to back, then up, then along the front's clockwise. */
    public static final String[][] SLICES = {
            { "BBBBBBBBBBBBB", "             ", "             ", "             ", "             ", "             ", "             ", "             ",
                    "             ", "             ", "             ", "             ", "             ", "             ", "             ", "             " },
            { "BBBBBBBBBBBBB", " GAAAAAAAAAG ", " GAAAAAASAAG ", " GAAAAAAAAAG ", " GVVVVVVVVVG ", " GAAAAAAAAAG ", "             ", "             ",
                    "             ", "             ", "             ", "             ", "             ", "             ", "             ", "             " },
            { "BBBBBBBBBBBBB", " KaaaaaaaaaK ", " KaaaaaaaaaK ", " AaaaaaaaaaA ", " VaaaaaaaaaV ", " AAAAAAAAAAA ", "       GGG   ", "             ",
                    "             ", "             ", "             ", "             ", "             ", "             ", "             ", "             " },
            { "BBBBBBBBBBBBB", " KaaaaaaaaaK ", " KaaaaaaaaaK ", " AaaaaaaaaaA ", " VaaaaaaaaaV ", " AAAAAAAAAAA ", "  F F GGGGG  ", "  F F        ",
                    "  F F        ", "  FFF        ", "  F F        ", "  F F        ", "  F F        ", "  F F        ", "  FFF        ", "  NNN        " },
            { "BBBBBBBBBBBBB", " KaaaaaaaaaK ", " KaaaaaaaaaK ", " AaaaaaaaaaA ", " VaaaaaaaaaV ", " AAAAAAAAAAA ", "   C  GGGGG  ", "   C         ",
                    "   C         ", "  FCF        ", "   C         ", "   C         ", "   C         ", "   C         ", "  FCF        ", "  NNN        " },
            { "BBBBBBBBBBBBB", " KCCCCCCCCCK ", " KCCCCCCCCCK ", " ACCCCCCCCCA ", " VCCCCCCCCCV ", " AAAAAAAAAAA ", "  F F GGGGG  ", "  F F        ",
                    "  F F        ", "  FFF        ", "  F F        ", "  F F        ", "  F F        ", "  F F        ", "  FFF        ", "  NNN        " },
            { "BBBBBBBBBBBBB", " KaaaaaaaaaK ", " KaaaaaaaaaK ", " AaaaaaaaaaA ", " VaaaaaaaaaV ", " AAAAAAAAAAA ", "       GGG   ", "             ",
                    "             ", "             ", "             ", "             ", "             ", "             ", "             ", "             " },
            { "BBBBBBBBBBBBB", " GKKKKKKKKKG ", " GKKKKKKKKKG ", " GAAAAAAAAAG ", " GVVVVVVVVVG ", " GAAAAAAAAAG ", "             ", "             ",
                    "             ", "             ", "             ", "             ", "             ", "             ", "             ", "             " },
            { "BBBBBBBBBBBBB", "             ", "             ", "             ", "             ", "             ", "             ", "             ",
                    "             ", "             ", "             ", "             ", "             ", "             ", "             ", "             " },
    };
    /** Place of the controller. */
    public static final int COLUMN = 8, LAYER = 2;

    private static final int START = 200;

    @SaveField
    private String ownId = "";
    @Nullable
    private UUID side;

    public NetworkHubMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    @Override
    public String kind() {
        return "hub";
    }

    @Override
    public double getRange() {
        return ReconConfig.get().hubRange();
    }

    @Override
    public long getDraw() {
        return SensorConfig.HUB_DRAW.get();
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
        return ReconConfig.get().hubMast();
    }

    @Override
    protected boolean isRoot() {
        return true;
    }

    @Override
    protected boolean shows(GridNode self, GridNode other) {
        return true;
    }

    @Override
    protected long findNet(ServerLevel level) {
        side = ReconOwners.owningAt(level, getBlockPos());
        if (side == null && boundNet() == null && ownId.isEmpty()) {
            ownId = UUID.randomUUID().toString();
            setChanged();
        }
        return SourceIds.of(identity());
    }

    @Nullable
    @Override
    public UUID identity() {
        UUID bound = boundNet();
        return bound != null ? bound : side != null ? side : ownId.isEmpty() ? null : UUID.fromString(ownId);
    }

    @Override
    protected void leave(ServerLevel level) {
        super.leave(level);
        HubIndex.unregister(level, getBlockPos());
    }
}
