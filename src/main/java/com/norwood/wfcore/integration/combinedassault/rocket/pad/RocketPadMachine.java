package com.norwood.wfcore.integration.combinedassault.rocket.pad;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.sync_system.annotations.ClientFieldChangeListener;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.utils.ExtendedUseOnContext;
import com.norwood.wfcore.client.render.mask.RenderMaskManager;
import com.wf.combinedassault.rocket.ground.Pad;
import com.wf.combinedassault.rocket.ground.PadContent;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class RocketPadMachine extends MultiblockControllerMachine implements Pad.Machine {

    /** Layout cell whose bottom centre the booster nozzle plane rests on. */
    private static final BlockPos BASE = new BlockPos(0, -3, 0);

    private final Pad pad = new Pad();
    private final IFluidHandler supply = new Supply();
    @SaveField
    @SyncToClient
    private CompoundTag padState = new CompoundTag();
    /** Client. */
    private boolean masked;

    public RocketPadMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!isRemote()) {
            pad.load(padState);
            subscribeServerTick(this::tickPad);
        }
    }

    private void tickPad() {
        pad.tick((ServerLevel) getLevel(), getBlockPos(), this);
        if (!isRemoved() && pad.takeChanged()) {
            padState = pad.save();
            syncDataHolder.markClientSyncFieldDirty("padState");
            setChanged();
        }
    }

    @ClientFieldChangeListener(fieldName = "padState")
    protected void padStateSynced() {
        pad.load(padState);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        pad.tickClient();
        if (masked != isFormed()) {
            masked = isFormed();
            if (masked) {
                RenderMaskManager.requestMask(getBlockPos(), () -> worlds(PadLayout.PAD.cells("masked")));
            } else {
                RenderMaskManager.requestUnmask(getBlockPos());
            }
        }
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (masked) {
            masked = false;
            RenderMaskManager.requestUnmask(getBlockPos());
        }
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        if (getLevel() instanceof ServerLevel level) {
            pad.drop(level);
        }
    }

    @Override
    public void onMachineDestroyed() {
        super.onMachineDestroyed();
        if (getLevel() instanceof ServerLevel level) {
            pad.drop(level);
        }
    }

    /** Empty hand: fill / drain. */
    @Override
    public InteractionResult onUse(ExtendedUseOnContext context) {
        Player player = context.getPlayer();
        if (!isFormed() || player == null || !player.getItemInHand(context.getHand()).isEmpty()) {
            return super.onUse(context);
        }
        if (!isRemote()) {
            pad.drain(!pad.draining());
            player.displayClientMessage(status(), true);
        }
        return InteractionResult.sidedSuccess(isRemote());
    }

    /** Server. */
    Component status() {
        String mode = pad.draining() ? "draining" : "filling";
        return Component.translatable("wfcore.rocket_pad_complex." + (pad.held() == null ? "empty." : "held.") + mode);
    }

    BlockPos world(BlockPos cell) {
        return PadLayout.PAD.world(getBlockPos(), getFrontFacing(), cell);
    }

    private List<BlockPos> worlds(List<BlockPos> cells) {
        List<BlockPos> out = new ArrayList<>(cells.size());
        cells.forEach(cell -> out.add(world(cell)));
        return out;
    }

    AABB bounds() {
        return PadLayout.PAD.bounds(getBlockPos(), getFrontFacing());
    }

    @Override
    public Vec3 base() {
        return Vec3.atBottomCenterOf(world(BASE));
    }

    @Override
    public boolean whole() {
        return isFormed();
    }

    @Override
    public IFluidHandler supply() {
        return supply;
    }

    @Override
    public Pad pad() {
        return pad;
    }

    /** The tower of this pad, where its controller has to stand. */
    @Nullable
    RocketTowerMachine tower() {
        BlockPos at = world(PadLayout.PAD.controller.offset(PadLayout.TOWER.controller.subtract(PadLayout.PAD.controller)));
        return getLevel().getBlockEntity(at) instanceof RocketTowerMachine tower && tower.getFrontFacing() == getFrontFacing() ? tower : null;
    }

    @Override
    public void wrecked() {
        ServerLevel level = (ServerLevel) getLevel();
        RocketTowerMachine tower = tower();
        PadLayout layout = PadLayout.PAD;
        Set<BlockPos> stay = new HashSet<>(worlds(layout.cells(layout.json().getAsJsonObject("wreck").getAsJsonArray("stay"))));
        List<BlockPos> go = worlds(layout.cells(layout.json().getAsJsonObject("wreck").getAsJsonArray("go")));
        if (tower != null) {
            stay.addAll(tower.stay());
        }
        BlastShield.raise(level, base().add(0, 1, 0), stay);
        go.forEach(at -> level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL));
        if (tower != null) {
            tower.wreck(level);
        }
    }

    /** Both propellant hatches as one; each fluid stays in the hatch holding it, else goes to its own. */
    private final class Supply implements IFluidHandler {

        private static final String[] ROLES = {"fluid_hatch_kerosene", "fluid_hatch_liquid_oxygen"};
        private final BlockPos[] cells = {PadLayout.PAD.cells(ROLES[0]).getFirst(), PadLayout.PAD.cells(ROLES[1]).getFirst()};

        @Nullable
        private NotifiableFluidTank hatch(int which) {
            BlockPos at = world(cells[which]);
            for (MultiblockPartMachine part : getParts()) {
                if (part instanceof FluidHatchPartMachine hatch && hatch.getBlockPos().equals(at)) {
                    return hatch.tank;
                }
            }
            return null;
        }

        private static boolean holds(@Nullable NotifiableFluidTank tank, FluidStack stack) {
            if (tank != null) {
                for (int i = 0; i < tank.getTanks(); i++) {
                    if (FluidStack.isSameFluidSameComponents(tank.getFluidInTank(i), stack)) {
                        return true;
                    }
                }
            }
            return false;
        }

        @Override
        public int getTanks() {
            int tanks = 0;
            for (int i = 0; i < cells.length; i++) {
                NotifiableFluidTank hatch = hatch(i);
                tanks += hatch == null ? 0 : hatch.getTanks();
            }
            return tanks;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            for (int i = 0; i < cells.length; i++) {
                NotifiableFluidTank hatch = hatch(i);
                if (hatch == null) {
                    continue;
                }
                if (tank < hatch.getTanks()) {
                    return hatch.getFluidInTank(tank);
                }
                tank -= hatch.getTanks();
            }
            return FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            for (int i = 0; i < cells.length; i++) {
                NotifiableFluidTank hatch = hatch(i);
                if (hatch == null) {
                    continue;
                }
                if (tank < hatch.getTanks()) {
                    return hatch.getTankCapacity(tank);
                }
                tank -= hatch.getTanks();
            }
            return 0;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return stack.is(PadContent.KEROSENE) || stack.is(PadContent.OXIDIZER);
        }

        @Override
        public int fill(FluidStack stack, FluidAction action) {
            Fluid fluid = stack.getFluid();
            for (int i = 0; i < cells.length; i++) {
                if (holds(hatch(i), stack)) {
                    return hatch(i).fillInternal(stack, action);
                }
            }
            int own = fluid.is(PadContent.KEROSENE) ? 0 : fluid.is(PadContent.OXIDIZER) ? 1 : -1;
            NotifiableFluidTank hatch = own < 0 ? null : hatch(own);
            return hatch == null ? 0 : hatch.fillInternal(stack, action);
        }

        @Override
        public FluidStack drain(FluidStack stack, FluidAction action) {
            for (int i = 0; i < cells.length; i++) {
                NotifiableFluidTank hatch = hatch(i);
                if (holds(hatch, stack)) {
                    return hatch.drainInternal(stack, action);
                }
            }
            return FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int most, FluidAction action) {
            for (int i = 0; i < getTanks(); i++) {
                FluidStack in = getFluidInTank(i);
                if (!in.isEmpty()) {
                    return drain(in.copyWithAmount(most), action);
                }
            }
            return FluidStack.EMPTY;
        }
    }
}
