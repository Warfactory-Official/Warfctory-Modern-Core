package com.norwood.wfcore.reactor;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import com.norwood.wfcore.WFCore;
import com.wf.wflib.carry.api.Carry;
import com.wf.wflib.hazard.HazardConfig;
import com.wf.wflib.hazard.TickPhase;
import com.wf.wflib.hazard.api.HazardRules;
import com.wf.wflib.probe.api.ProbeInventory;

import java.util.function.Predicate;

/** Fuel rods in a player's arms; creative players use the inventory. */
@EventBusSubscriber(modid = WFCore.MOD_ID)
public final class RodHands {

    private RodHands() {}

    /** The rod {@code player} would insert, or {@link ItemStack#EMPTY}. */
    public static ItemStack held(Player player, Predicate<ItemStack> fits) {
        if (Carry.exempt(player)) return ProbeInventory.find(player, fits);
        ItemStack carried = Carry.carried(player);
        return fits.test(carried) ? carried : ItemStack.EMPTY;
    }

    /** Whether {@code player} can take hold of a rod. */
    public static boolean free(Player player) {
        return !Carry.carrying(player);
    }

    /** Takes one rod off {@link #held}. */
    public static ItemStack take(ServerPlayer player, ItemStack held) {
        ItemStack rod = held.copyWithCount(1);
        if (Carry.exempt(player)) {
            held.consume(1, player);
        } else {
            Carry.set(player, ItemStack.EMPTY);
        }
        return rod;
    }

    /** {@code player} must be {@link #free}. */
    public static void give(ServerPlayer player, ItemStack rod) {
        if (Carry.exempt(player)) {
            player.getInventory().placeItemBackInInventory(rod);
        } else {
            Carry.set(player, rod);
        }
    }

    // TODO belongs in WFLib: its hazard pass reads the inventory only
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || !Carry.carrying(player) || !TickPhase.every(player, HazardConfig.get().hazardRate())) return;
        HazardRules.applyHazards(Carry.carried(player), player);
    }
}
