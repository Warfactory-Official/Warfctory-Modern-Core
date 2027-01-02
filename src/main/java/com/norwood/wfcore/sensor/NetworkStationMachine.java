package com.norwood.wfcore.sensor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.wf.wflib.recon.api.GridNode;
import com.wf.wflib.recon.api.ReconGrid;
import com.wf.wflib.recon.api.ReconNet;

/** Carries a network and shows its layout. */
public abstract class NetworkStationMachine extends GridStationMachine {

    private static final int LOOK = 20, MOST = 32;
    /** {@link #links} stride: blocks east, blocks south, {@link #ONLINE} | {@link #ROOT} | place of the node it goes through << 2; 0 = this one. */
    public static final int STRIDE = 3, ONLINE = 1, ROOT = 2;

    @SyncToClient
    private int[] links = {};
    /** Nodes that lose their route without this one. */
    @SyncToClient
    private int carried;
    @SyncToClient
    private int known;

    protected NetworkStationMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    /** Whether the screen shows {@code other}. */
    protected abstract boolean shows(GridNode self, GridNode other);

    public final int[] getLinks() {
        return links;
    }

    public final int getCarried() {
        return carried;
    }

    /** Nodes of the network without this one. */
    public final int getKnown() {
        return known;
    }

    @Override
    protected void tickOnline(ServerLevel level) {
        if (level.getGameTime() % LOOK != 0) {
            return;
        }
        ReconGrid grid = ReconNet.grid(level, netId());
        GridNode self = node();
        if (grid == null || self == null) {
            return;
        }
        BlockPos at = getBlockPos();
        List<GridNode> shown = new ArrayList<>(grid.nodes());
        shown.removeIf(node -> node == self || !shows(self, node));
        shown.sort(Comparator.comparingDouble(node -> node.pos().distSqr(at)));
        if (shown.size() > MOST) {
            shown.subList(MOST, shown.size()).clear();
        }
        int[] packed = new int[shown.size() * STRIDE];
        for (int i = 0; i < shown.size(); i++) {
            GridNode node = shown.get(i);
            int through = 0;
            for (int k = 0; k < shown.size(); k++) {
                through = shown.get(k).id() == node.uplink() ? k + 1 : through;
            }
            packed[i * STRIDE] = node.pos().getX() - at.getX();
            packed[i * STRIDE + 1] = node.pos().getZ() - at.getZ();
            packed[i * STRIDE + 2] = (node.online() ? ONLINE : 0) | (node.root() ? ROOT : 0) | through << 2;
        }
        show(packed, self.downstream(), grid.nodeCount() - 1);
    }

    @Override
    protected void tickBlind() {
        show(new int[0], 0, 0);
    }

    private void show(int[] packed, int behind, int all) {
        if (!Arrays.equals(links, packed)) {
            links = packed;
            syncDataHolder.markClientSyncFieldDirty("links");
        }
        if (carried != behind) {
            carried = behind;
            syncDataHolder.markClientSyncFieldDirty("carried");
        }
        if (known != all) {
            known = all;
            syncDataHolder.markClientSyncFieldDirty("known");
        }
    }
}
