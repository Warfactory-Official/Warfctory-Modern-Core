package com.norwood.wfcore.common.machine;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.TieredPartMachine;

import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.utils.ExtendedUseOnContext;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;

import com.norwood.wfcore.api.capability.IACEnergyContainer;
import com.norwood.wfcore.common.capability.WFCapabilities;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import com.norwood.wfcore.common.data.WFMachines;

/**
 * AC converter hatch of the Large Transformer: an input hatch buffers AC for the transformer to convert, an
 * output hatch pushes converted AC to the line on its front face. Carries the breaker: open => accepts and
 * pushes nothing. Open by its own trip (transformer over {@code T_max}) or by the line behind its front face.
 */
public class ACHatchPartMachine extends TieredPartMachine implements IACEnergyContainer {

    /** Auto-reset delays, ticks; index 0 = manual only. */
    public static final int[] AUTO_RESET = { 0, 100, 600, 2400 };

    private final boolean isOutput;
    private final long capacity;
    @SaveField
    private long stored;
    @SaveField
    @SyncToClient
    private boolean breakerOpen;
    @SaveField
    private int autoReset;
    private int openTicks;

    public ACHatchPartMachine(BlockEntityCreationInfo info, int tier, boolean isOutput) {
        super(info, tier);
        this.isOutput = isOutput;
        this.capacity = GTValues.V[tier] * 64L;
    }

    public boolean isOutput() {
        return isOutput;
    }

    public long getStored() {
        return stored;
    }

    /** INPUT side: the transformer pulls buffered AC out to convert to DC. */
    public long drainBuffer(long max) {
        long drained = Math.min(max, stored);
        stored -= drained;
        return drained;
    }


    public long pushAC(long amount, boolean simulate) {
        if (!isOutput || amount <= 0 || isTripped()) return 0;
        IACEnergyContainer cable = line();
        if (cable == null) return 0;
        return cable.acceptEnergy(getFrontFacing().getOpposite(), amount, simulate);
    }


    public boolean hasDestination() {
        if (!isOutput) return false;
        IACEnergyContainer cable = line();
        return cable != null && cable.hasDestination(getFrontFacing().getOpposite());
    }

    @Nullable
    private IACEnergyContainer line() {
        return getLevel().getCapability(WFCapabilities.CAPABILITY_AC_ENERGY,
                getBlockPos().relative(getFrontFacing()), getFrontFacing().getOpposite());
    }

    public boolean breakerOpen() {
        return breakerOpen;
    }

    /** Own breaker or the line's. */
    public boolean isTripped() {
        if (breakerOpen) return true;
        IACEnergyContainer line = line();
        return line != null && line.tripped(getFrontFacing().getOpposite());
    }

    public void trip() {
        breakerOpen = true;
    }

    /** False while a controller refuses (overheated). */
    public boolean reset() {
        for (MultiblockControllerMachine c : getControllers()) {
            if (c instanceof LargeTransformerMachine t && !t.mayReset()) return false;
        }
        breakerOpen = false;
        IACEnergyContainer line = line();
        if (line != null) line.resetTrip(getFrontFacing().getOpposite());
        return true;
    }

    private void breakerTick() {
        if (!isTripped()) {
            openTicks = 0;
        } else if (autoReset > 0 && ++openTicks >= AUTO_RESET[autoReset]) {
            openTicks = 0;
            reset();
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        subscribeServerTick(this::breakerTick);
    }

    @Override
    public InteractionResult onUse(ExtendedUseOnContext context) {
        InteractionResult result = super.onUse(context);
        if (result != InteractionResult.PASS) return result;
        Player player = context.getPlayer();
        if (isRemote()) return InteractionResult.SUCCESS;
        if (player.isShiftKeyDown()) {
            autoReset = (autoReset + 1) % AUTO_RESET.length;
            player.displayClientMessage(Component.translatable(autoReset == 0 ? "wfcore.ac_hatch.auto_off"
                    : "wfcore.ac_hatch.auto", AUTO_RESET[autoReset] / 20), true);
        } else if (!isTripped()) {
            player.displayClientMessage(Component.translatable("wfcore.ac_hatch.closed"), true);
        } else {
            player.displayClientMessage(Component.translatable(reset() ? "wfcore.ac_hatch.reset"
                    : "wfcore.ac_hatch.too_hot"), true);
        }
        return InteractionResult.CONSUME;
    }

    public int autoResetSetting() {
        return autoReset;
    }

    public void setAutoResetSetting(int setting) {
        autoReset = setting;
    }

    // ------------------------------------------------------------------ IACEnergyContainer

    @Override
    public long acceptEnergy(Direction side, long amount, boolean simulate) {
        if (isOutput || amount <= 0 || isTripped()) return 0;
        long accept = Math.min(amount, capacity - stored);
        if (accept <= 0) return 0;
        if (!simulate) stored += accept;
        return accept;
    }

    @Override
    public long getThroughput() {
        return capacity;
    }

    @Override
    public boolean inputsAC(Direction side) {
        return !isOutput && side == getFrontFacing();
    }

    @Override
    public boolean outputsAC(Direction side) {
        return isOutput && side == getFrontFacing();
    }

    // ------------------------------------------------------------------ part plumbing

    // The 7.5.3 override of shouldOpenUI that used to sit here suppressed a UI this part never had.
    // In 8.0.0 the hook belongs to IMuiMachine, which this part does not implement, so nothing opens.

    @Override
    public boolean canShared(MultiblockControllerMachine controller, String substructureName) {
        return false;
    }

    // GT 8.0.0's sync_system reads @SaveField/@SyncToClient annotations directly, so LDLib's
    // ManagedFieldHolder (and the getFieldHolder override that exposed it) has no counterpart.

    /**
     * Merged in from the former ACHatchBlockEntity, which existed only because GT 7.5.3's
     * MetaMachineBlockEntity hard-coded its capability dispatch to GregTech's own capabilities.
     * On NeoForge the provider is registered against the block instead, from {@link WFMachines}.
     */
    public static void attachCapabilities(RegisterCapabilitiesEvent event, Block block) {
        event.registerBlock(WFCapabilities.CAPABILITY_AC_ENERGY,
                (level, pos, state, blockEntity, side) -> {
                    if (!(blockEntity instanceof ACHatchPartMachine hatch)) return null;
                    // Cables may only tap the hatch's front face (or a side-agnostic query).
                    return side == null || side == hatch.getFrontFacing() ? hatch : null;
                },
                block);
    }
}
