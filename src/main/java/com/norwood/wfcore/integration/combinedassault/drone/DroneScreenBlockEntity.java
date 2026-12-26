package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import com.wf.wflib.cam.api.CameraChannels;
import com.wf.wflib.cam.api.CameraNet;
import com.wf.wflib.cam.api.FeedTarget;
import com.wf.wflib.drone.api.ControllableDrone;
import com.wf.wflib.drone.api.DroneDispatcher;
import com.wf.wflib.drone.api.DroneDispatchers;
import com.wf.wflib.drone.api.DroneRecall;
import com.wf.wflib.drone.api.DroneState;
import com.wf.wflib.drone.api.DroneTask;
import com.wf.wflib.drone.api.DroneTracker;
import com.wf.wflib.recon.api.ReconOwners;
import org.jetbrains.annotations.Nullable;

/** Every panel keeps the channels; the bottom left one of a whole rectangle runs the picture. */
public class DroneScreenBlockEntity extends BlockEntity {

    /** Untuned => the flights of a Drone Port this near. */
    private static final double STATION_RANGE = 64;
    private static final double MAX_AUDIENCE = 64;
    private static final int INTERVAL = 10;

    /** @param task a {@code flight.*} key; empty = not a drone */
    record Info(int feed, String name, String task, int index, int count) {

        static final Info NONE = new Info(0, "", "", 0, 0);
    }

    @Nullable
    private BlockPos corner;
    private int width = 1, height = 1;
    private CameraChannels channels = CameraChannels.EMPTY;
    private int index;
    private int wait;
    private Info info = Info.NONE;

    public DroneScreenBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Nullable
    BlockPos corner() {
        return corner;
    }

    boolean leads() {
        return worldPosition.equals(corner);
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    CameraChannels channels() {
        return channels;
    }

    Info info() {
        return info;
    }

    /** @param corner null = the panels fill no rectangle */
    void join(@Nullable BlockPos corner, int width, int height, CameraChannels channels) {
        if (leads()) {
            CameraNet.unregisterMonitor((ServerLevel) level, centre());
        }
        this.corner = corner;
        this.width = width;
        this.height = height;
        this.channels = channels;
        info = Info.NONE;
        wait = 0;
        changed();
    }

    private BlockPos centre() {
        return worldPosition.relative(DroneScreenBlock.right(getBlockState()), width / 2).above(height / 2);
    }

    void tune(ServerLevel level, CameraChannels to) {
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                if (level.getBlockEntity(worldPosition.relative(DroneScreenBlock.right(getBlockState()), x).above(y)) instanceof
                        DroneScreenBlockEntity panel) {
                    panel.channels = to;
                    panel.setChanged();
                }
            }
        }
        index = to.selected();
        refresh(level);
    }

    void next(ServerLevel level) {
        index++;
        refresh(level);
    }

    void tick(ServerLevel level) {
        if (leads() && --wait <= 0) {
            refresh(level);
        }
    }

    private void refresh(ServerLevel level) {
        wait = INTERVAL;
        List<FeedTarget> targets = channels.isEmpty() ? station(level) : channels.targets();
        Info next = Info.NONE;
        double audience = Math.min(MAX_AUDIENCE, CameraNet.MONITOR_AUDIENCE + 4 * Math.max(width, height));
        BlockPos centre = centre();
        if (!targets.isEmpty()) {
            index = Math.floorMod(index, targets.size());
            FeedTarget target = targets.get(index);
            int feed = target.resolve(level);
            if (feed == 0 && target.drone().isPresent() &&
                    level.hasNearbyAlivePlayer(centre.getX(), centre.getY(), centre.getZ(), audience)) {
                DroneRecall.recall(level, target.drone().get());
            }
            next = info(level, target, feed, targets.size());
        }
        CameraNet.show(level, centre, next.feed, audience);
        if (!next.equals(info)) {
            info = next;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private List<FeedTarget> station(ServerLevel level) {
        UUID side = ReconOwners.owningAt(level, worldPosition);
        DronePortMachine port = null;
        double best = STATION_RANGE * STATION_RANGE;
        for (DroneDispatcher dispatcher : DroneDispatchers.loaded(level)) {
            double distance = dispatcher.dispatchPos().distSqr(worldPosition);
            if (distance < best && dispatcher instanceof DronePortMachine found && DroneDispatchers.permits(side, dispatcher)) {
                port = found;
                best = distance;
            }
        }
        return port == null ? List.of() : port.cameras(level);
    }

    private Info info(ServerLevel level, FeedTarget target, int feed, int count) {
        ControllableDrone drone = target.drone().map(id -> DroneTracker.byId(level, id)).orElse(null);
        if (drone != null && drone.orders().isClassified()) {
            return new Info(0, "", "", index, count);
        }
        Entity body = feed == 0 ? null : level.getEntity(feed);
        if (body == null) {
            return new Info(feed, "", "", index, count);
        }
        String task = "", name = body.getName().getString();
        if (drone != null) {
            DroneTask now = drone.orders().getProgram().current();
            task = drone.flight().getDroneState() == DroneState.EXFIL || now == null ? "home" : now.kind().id();
            name = drone.callsign();
        }
        return new Info(feed, name, task, index, count);
    }

    private void changed() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    public void setRemoved() {
        if (leads() && level instanceof ServerLevel server) {
            CameraNet.unregisterMonitor(server, centre());
        }
        super.setRemoved();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        shape(tag);
        if (!channels.isEmpty()) {
            tag.put("Channels", CameraChannels.CODEC.encodeStart(NbtOps.INSTANCE, channels).getOrThrow());
        }
        tag.putInt("Index", index);
    }

    private void shape(CompoundTag tag) {
        if (corner != null) {
            tag.put("Corner", NbtUtils.writeBlockPos(corner));
        }
        tag.putInt("Width", width);
        tag.putInt("Height", height);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        corner = NbtUtils.readBlockPos(tag, "Corner").orElse(null);
        width = Math.max(1, tag.getInt("Width"));
        height = Math.max(1, tag.getInt("Height"));
        channels = tag.contains("Channels") ? CameraChannels.CODEC.parse(NbtOps.INSTANCE, tag.get("Channels")).result().orElse(CameraChannels.EMPTY) :
                CameraChannels.EMPTY;
        index = tag.getInt("Index");
        info = tag.contains("Feed") ? new Info(tag.getInt("Feed"), tag.getString("Name"), tag.getString("Task"),
                index, tag.getInt("Count")) : Info.NONE;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        shape(tag);
        tag.putInt("Index", info.index);
        tag.putInt("Feed", info.feed);
        tag.putString("Name", info.name);
        tag.putString("Task", info.task);
        tag.putInt("Count", info.count);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
