package com.norwood.wfcore.integration.combinedassault.rocket.hall;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.misc.EnergyContainerList;
import com.gregtechceu.gtceu.api.sync_system.annotations.ClientFieldChangeListener;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.utils.ExtendedUseOnContext;
import com.norwood.wfcore.common.data.WFBlocks;
import com.wf.combinedassault.rocket.RocketVehicle;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class RocketHallMachine extends MultiblockControllerMachine implements RocketVehicle.Holder {

    private static final long DRAW = GTValues.VA[GTValues.LV];

    private final HallBuild build = new HallBuild();
    @Nullable
    private EnergyContainerList energy;
    @Nullable
    private TickableSubscription building;
    private boolean footingDue;
    @SaveField
    private CompoundTag buildState = new CompoundTag();
    @SaveField
    @SyncToClient
    private CompoundTag craneState = new CompoundTag();
    private HallRig.View view = new HallRig.View("", 0, 0, false, Vec3.ZERO, 0, "soyuz_payload");
    private HallProgram.Rig rigBefore = HallProgram.BUILD.idle, rig = HallProgram.BUILD.idle;

    @SaveField
    @SyncToClient
    private int bays = RocketHall.SOYUZ_BAYS;

    public RocketHallMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        if (isRemote() || !isFormed()) {
            return;
        }
        List<IEnergyContainer> hatches = new ArrayList<>();
        for (MultiblockPartMachine part : getParts()) {
            for (var handlers : part.getRecipeHandlers()) {
                if (handlers.isValid(IO.IN)) {
                    handlers.getCapability(EURecipeCapability.CAP).stream().filter(IEnergyContainer.class::isInstance)
                            .map(IEnergyContainer.class::cast).forEach(hatches::add);
                }
            }
        }
        energy = new EnergyContainerList(hatches);
        int found = RocketHall.SOYUZ_BAYS;
        // Last cell checked of a bay: a bay matched in part leaves its others in the cache.
        while (found < RocketHall.MOST_BAYS && getDefaultPatternState().getCache().containsKey(cell((found + 1) * RocketHall.BAY, RocketHall.HEIGHT - 1, RocketHall.WIDTH - 1).asLong())) {
            found++;
        }
        bays = found;
        syncDataHolder.markClientSyncFieldDirty("bays");
        footingDue = true;
        subscribe();
    }

    public int bays() {
        return bays;
    }

    /** Away from the controller's face. */
    public Direction along() {
        return getFrontFacing().getOpposite();
    }

    /** As in {@link RocketHall#slices}. */
    public BlockPos cell(int slice, int row, int column) {
        return getBlockPos().relative(along(), slice).above(row - 1).relative(along().getClockWise(), RocketHall.WIDTH - 1 - column);
    }

    AABB bounds() {
        return new AABB(cell(0, 0, 0)).minmax(new AABB(cell(bays * RocketHall.BAY, RocketHall.HEIGHT - 1, RocketHall.WIDTH - 1)));
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!isRemote()) {
            build.load(buildState);
            subscribe();
        }
    }

    private void subscribe() {
        if ((build.busy() || footingDue) && building == null) {
            building = subscribeServerTick(this::tickBuild);
        }
    }

    private void tickBuild() {
        if (footingDue) {
            footingDue = false;
            if (isFormed()) {
                HallFooting.lay((ServerLevel) getLevel(), HallFrame.of(this), 0);
                HallFooting.lay((ServerLevel) getLevel(), HallFrame.of(this), bays);
            }
        }
        if (build.busy() && isFormed() && energy != null && energy.getEnergyStored() >= DRAW) {
            build.tick((ServerLevel) getLevel(), HallFrame.of(this));
            if (build.takeChanged()) {
                energy.removeEnergy(DRAW);
                publish();
            }
        }
        if (!build.busy() && building != null) {
            building.unsubscribe();
            building = null;
        }
    }

    private void publish() {
        buildState = build.save();
        craneState = build.view((ServerLevel) getLevel()).tag();
        syncDataHolder.markClientSyncFieldDirty("craneState");
        setChanged();
    }

    /** Server: a part onto its stand, unfuelled. */
    public RocketVehicle put(String slot, String vehicle) {
        if (!isFormed()) {
            throw new IllegalStateException("the hall is not formed");
        }
        RocketVehicle part = build.put((ServerLevel) getLevel(), HallFrame.of(this), slot, vehicle);
        build.takeChanged();
        publish();
        return part;
    }

    /** Server: join what is on the stands onto the transporter standing in the hall. */
    public Component start() {
        if (!isFormed()) {
            return Component.translatable("wfcore.rocket_hall.unformed");
        }
        Component said = build.start((ServerLevel) getLevel(), HallFrame.of(this), this);
        if (build.takeChanged()) {
            publish();
        }
        subscribe();
        return said;
    }

    @Override
    public boolean holds(RocketVehicle part) {
        return build.holds(part);
    }

    @ClientFieldChangeListener(fieldName = "craneState")
    protected void craneStateSynced() {
        view = HallRig.View.of(craneState);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        rigBefore = rig;
        rig = view.group().isEmpty() ? HallProgram.BUILD.idle : HallProgram.BUILD.at(view.group(), view.step(), view.tick());
    }

    /** Client. */
    HallProgram.Rig rig(float partialTick) {
        return rigBefore.blend(rig, partialTick);
    }

    HallRig.View view() {
        return view;
    }

    HallBuild build() {
        return build;
    }

    /** Empty hand: start. */
    @Override
    public InteractionResult onUse(ExtendedUseOnContext context) {
        Player player = context.getPlayer();
        if (!isFormed() || player == null || !player.getItemInHand(context.getHand()).isEmpty()) {
            return super.onUse(context);
        }
        if (!isRemote()) {
            player.displayClientMessage(start(), true);
        }
        return InteractionResult.sidedSuccess(isRemote());
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        energy = null;
        abandon();
    }

    @Override
    public void onMachineDestroyed() {
        super.onMachineDestroyed();
        abandon();
    }

    private void abandon() {
        if (getLevel() instanceof ServerLevel level) {
            footingDue = false;
            HallFooting.lay(level, HallFrame.of(this), 0);
            build.abandon(level);
            if (build.takeChanged()) {
                publish();
            }
        }
    }
}
