package com.norwood.wfcore.mixin;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapability;
import com.gregtechceu.gtceu.api.capability.ICoverable;
import com.gregtechceu.gtceu.api.cover.CoverBehavior;
import com.gregtechceu.gtceu.api.transfer.fluid.CustomFluidTank;
import com.gregtechceu.gtceu.api.transfer.fluid.IFluidHandlerModifiable;
import com.gregtechceu.gtceu.common.blockentity.FluidPipeBlockEntity;
import com.gregtechceu.gtceu.utils.GTUtil;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import com.norwood.wfcore.pipeline.GtPipeEnd;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/** GT pipe hosting span ends ({@link GtPipeEnd}): run faces = neighbours; bare pipes untouched. */
@Mixin(value = FluidPipeBlockEntity.class, remap = false)
public abstract class FluidPipeSpanMixin {

    @Shadow
    public byte lastReceivedFrom;

    @Shadow
    private boolean checkForPumpCover(CoverBehavior cover) {
        throw new AssertionError();
    }

    @Shadow
    public abstract int getCapacityPerTank();

    /** GT {@code distributeFluid}; a face holding a run targets the run's first node. Must track GT upstream. */
    @Inject(method = "distributeFluid", at = @At("HEAD"), cancellable = true)
    private void wfcore$distributeWithSpans(int channel, CustomFluidTank tank, FluidStack fluid, CallbackInfo ci) {
        FluidPipeBlockEntity self = (FluidPipeBlockEntity) (Object) this;
        GtPipeEnd end = GtPipeEnd.at(self);
        if (end == null) return;
        ci.cancel();
        Level level = self.getLevel();
        List<IFluidHandler> targets = new ArrayList<>();
        List<IFluidHandler> sources = new ArrayList<>();
        List<int[]> amounts = new ArrayList<>();
        int amount = fluid.getAmount();
        FluidStack maxFluid = fluid.copy();
        double availableCapacity = 0;

        for (byte i = 0, j = (byte) GTValues.RNG.nextInt(6); i < 6; i++) {
            byte side = (byte) ((i + j) % 6);
            Direction facing = GTUtil.DIRECTIONS[side];
            if (!self.isConnected(facing) || (lastReceivedFrom & (1 << side)) != 0) continue;
            boolean run = end.hasRun(facing);
            IFluidHandler fluidHandler = run ? end.runTarget(facing)
                    : level.getCapability(Capabilities.FluidHandler.BLOCK, self.getBlockPos().relative(facing),
                            facing.getOpposite());
            if (fluidHandler == null) continue;
            IFluidHandlerModifiable pipeTank = tank;
            CoverBehavior cover = self.getCoverContainer().getCoverAtSide(facing);
            if (cover != null) {
                pipeTank = cover.getFluidHandlerCap(pipeTank);
                if (pipeTank == null || checkForPumpCover(cover)) continue;
            } else if (!run) {
                ICoverable coverable = level.getCapability(GTCapability.CAPABILITY_COVERABLE,
                        self.getBlockPos().relative(facing), facing.getOpposite());
                if (coverable != null) {
                    cover = coverable.getCoverAtSide(facing.getOpposite());
                    if (checkForPumpCover(cover)) continue;
                }
            }
            FluidStack drainable = pipeTank.drain(maxFluid, IFluidHandler.FluidAction.SIMULATE);
            if (drainable.isEmpty() || drainable.getAmount() <= 0) continue;
            int filled = Math.min(fluidHandler.fill(maxFluid, IFluidHandler.FluidAction.SIMULATE), drainable.getAmount());
            if (filled > 0) {
                targets.add(fluidHandler);
                sources.add(pipeTank);
                amounts.add(new int[] { filled });
                availableCapacity += filled;
            }
            maxFluid.setAmount(amount);
        }

        if (availableCapacity <= 0) return;
        final double maxAmount = Math.min(getCapacityPerTank() / 2, fluid.getAmount());
        for (int t = 0; t < targets.size(); t++) {
            int[] tx = amounts.get(t);
            if (availableCapacity > maxAmount) tx[0] = Mth.floor(tx[0] * maxAmount / availableCapacity);
            if (tx[0] == 0) {
                if (tank.getFluidAmount() <= 0) break;
                tx[0] = 1;
            } else if (tx[0] < 0) {
                continue;
            }
            FluidStack toInsert = fluid.copy();
            if (toInsert.isEmpty()) continue;
            toInsert.setAmount(tx[0]);
            int inserted = targets.get(t).fill(toInsert, IFluidHandler.FluidAction.EXECUTE);
            if (inserted > 0) sources.get(t).drain(inserted, IFluidHandler.FluidAction.EXECUTE);
        }
    }

    @Inject(method = "update", at = @At("TAIL"))
    private void wfcore$tickSpans(CallbackInfo ci) {
        FluidPipeBlockEntity self = (FluidPipeBlockEntity) (Object) this;
        if (!self.getLevel().isClientSide) GtPipeEnd.tick(self);
    }

    @Inject(method = "onLoad", at = @At("TAIL"))
    private void wfcore$indexSpans(CallbackInfo ci) {
        GtPipeEnd.loaded((FluidPipeBlockEntity) (Object) this);
    }

    @Inject(method = "onChunkUnloaded", at = @At("TAIL"))
    private void wfcore$unindexSpans(CallbackInfo ci) {
        GtPipeEnd.unloaded((FluidPipeBlockEntity) (Object) this);
    }
}
