package com.norwood.wfcore.client.render;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.common.data.GTSoundEntries;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.mask.RenderMaskManager;
import com.norwood.wfcore.common.deposit.DepositType;
import com.norwood.wfcore.common.machine.DrillRigMachine;
import com.wf.wflib.fx.api.FlywheelEffectManager;

import java.util.HashMap;
import java.util.Map;

/** {@link DrillFx} and GregTech's miner sound for every on-screen rig that is drilling. */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class DrillParticleHandler {

    /** Don't bother spawning for rigs further than this (blocks) from the camera - the player can't see them. */
    private static final double MAX_DIST_SQR = 48 * 48;
    /** Controller to the block the bit stands on. */
    private static final int PIT_FLOOR = 4;
    /** Controllers (packed pos) that currently have a looping miner sound, so we start exactly one per rig. */
    private static final LongOpenHashSet SOUNDING = new LongOpenHashSet();

    private static final Map<BlockPos, DrillFx> FX = new HashMap<>();

    private DrillParticleHandler() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            SOUNDING.clear(); // left the world - drop stale sound bookkeeping (the sounds are stopped by MC)
            FX.clear();
            return;
        }
        if (mc.player == null || mc.isPaused()) {
            return;
        }
        FX.values().removeIf(fx -> fx.level() != level || fx.isExpired());
        for (BlockPos controllerPos : RenderMaskManager.getMaskedControllers()) {
            if (!(MetaMachine.getMachine(level, controllerPos) instanceof DrillRigMachine drill)) {
                continue;
            }
            if (!drill.isDrilling()) {
                continue;
            }
            BlockPos head = drill.getDrillHeadWorldPos();
            if (head == null || mc.player.distanceToSqr(head.getX() + 0.5, head.getY() + 0.5, head.getZ() + 0.5)
                    > MAX_DIST_SQR) {
                continue;
            }
            startSound(controllerPos.immutable(), head);
            if (FlywheelEffectManager.isAvailable(level)) {
                FX.computeIfAbsent(controllerPos.immutable(), pos -> start(level, drill, pos, head)).keepRunning();
            }
        }
    }

    private static DrillFx start(ClientLevel level, DrillRigMachine drill, BlockPos controller, BlockPos head) {
        DepositType type = drill.getDisplayDepositType();
        DrillFx fx = new DrillFx(level, new BlockPos(head.getX(), controller.getY() - PIT_FLOOR, head.getZ()),
                type != null ? type.effectiveColor() : 0xFFFFFF);
        FlywheelEffectManager.spawn(fx);
        return fx;
    }

    /** Start one looping miner sound at the head; it auto-releases when {@link #shouldStopSound} goes true. */
    private static void startSound(BlockPos controllerPos, BlockPos head) {
        if (SOUNDING.add(controllerPos.asLong())) {
            GTSoundEntries.MINER.value().playAutoReleasedSound(() -> shouldStopSound(controllerPos), head, true, 0,
                    1.0F, 1.0F);
        }
    }

    /** True once the rig should no longer be heard (gone / unformed / idle); also frees it to re-sound later. */
    private static boolean shouldStopSound(BlockPos controllerPos) {
        ClientLevel level = Minecraft.getInstance().level;
        boolean stop = level == null
                || !(MetaMachine.getMachine(level, controllerPos) instanceof DrillRigMachine drill)
                || !drill.isDrilling();
        if (stop) {
            SOUNDING.remove(controllerPos.asLong());
        }
        return stop;
    }
}
